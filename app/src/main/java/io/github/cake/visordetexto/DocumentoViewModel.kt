package io.github.cake.visordetexto

import android.app.Application
import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.cake.visordetexto.android.MetadatosArchivo
import io.github.cake.visordetexto.android.ResultadoGeneracionPdf
import io.github.cake.visordetexto.android.borrarDestinoSaf
import io.github.cake.visordetexto.android.DestinoEsOrigenException
import io.github.cake.visordetexto.android.abrirSalidaSegura
import io.github.cake.visordetexto.android.esElOrigen
import io.github.cake.visordetexto.android.generarPdf
import io.github.cake.visordetexto.core.reparacion.ReparadorMojibake
import io.github.cake.visordetexto.ui.MensajeGuardado
import io.github.cake.visordetexto.ui.TextosAyuda
import io.github.cake.visordetexto.ui.nombreConSufijo
import io.github.cake.visordetexto.core.analisis.Analizador
import io.github.cake.visordetexto.core.analisis.ResultadoAnalisis
import io.github.cake.visordetexto.core.analisis.detectoresArchivoRegistrados
import io.github.cake.visordetexto.core.analisis.detectoresDocumentoRegistrados
import io.github.cake.visordetexto.core.documento.CodigoError
import io.github.cake.visordetexto.core.documento.Documento
import io.github.cake.visordetexto.core.documento.EscritorDocumento
import io.github.cake.visordetexto.core.documento.EscritorMarkdown
import io.github.cake.visordetexto.core.documento.EscritorTxt
import io.github.cake.visordetexto.core.documento.FilaPreparada
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.prepararFilas
import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.documento.ResultadoLectura
import io.github.cake.visordetexto.core.documento.VistaDestino
import io.github.cake.visordetexto.core.documento.decidirVista
import io.github.cake.visordetexto.core.documento.detectarFormato
import io.github.cake.visordetexto.core.documento.lectorPara
import io.github.cake.visordetexto.core.documento.lectores.detectarFormatoZip
import io.github.cake.visordetexto.core.documento.mensajeParaError
import io.github.cake.visordetexto.core.documento.nombreSalida
import io.github.cake.visordetexto.core.html.AvisosHtmlPagina
import io.github.cake.visordetexto.core.html.HTML_TOPE_VISTA_PAGINA
import io.github.cake.visordetexto.core.html.HtmlPreparado
import io.github.cake.visordetexto.core.html.prepararHtmlParaPagina
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter

/** Qué muestra el área de lectura (K-44). */
sealed interface EstadoDocumento {
    /** Visor de texto de siempre (K-04b); también es el estado inicial. */
    data object Texto : EstadoDocumento

    /** Detectando el formato o leyendo el documento. */
    data object Cargando : EstadoDocumento

    /** El archivo se muestra con el visor de PDF (K-13). */
    data object Pdf : EstadoDocumento

    /** DOCX, ODT o HTML por encima del tope: se ofrece abrirlo como texto. */
    class DemasiadoGrande(val uri: Uri) : EstadoDocumento

    /** La lectura falló. [mensaje] ya está en español. */
    class Error(val codigo: CodigoError?, val mensaje: String) : EstadoDocumento

    /** Documento leído, listo para la vista de bloques. [uri] es el ORIGEN: nunca se escribe en él. */
    class Listo(
        val documento: Documento,
        val formato: FormatoDocumento,
        val nombre: String?,
        val uri: Uri,
        /** Filas de la vista ya preparadas fuera del hilo principal. */
        val filas: List<FilaPreparada>,
    ) : EstadoDocumento
}

/**
 * Archivo abierto, en CUALQUIER ruta (texto, PDF o bloques). [uri] es el ORIGEN: nunca se escribe en él.
 * [formato] es el detectado al clasificar (null si no se reconoce).
 */
data class ArchivoActual(val uri: Uri, val formato: FormatoDocumento?, val nombre: String?)

/** Estado del análisis de riesgo (K-07r). Nunca bloquea mostrar el archivo. */
sealed interface EstadoAnalisis {
    /** No hay archivo para analizar. */
    data object Inactivo : EstadoAnalisis

    /** El análisis está en curso. */
    data object Analizando : EstadoAnalisis

    /** El análisis terminó (puede ser parcial: ver [ResultadoAnalisis.completo]). */
    class Listo(val resultado: ResultadoAnalisis) : EstadoAnalisis

    /** No se pudo analizar (falló la clasificación por E/S o el motor). Sin resultado. */
    data object NoDisponible : EstadoAnalisis
}

/** K-ola6: estado de la vista de página de un HTML (K-50). */
sealed interface EstadoPaginaHtml {
    /** No se pidió la vista de página (o se descartó al abrir otro archivo). */
    data object Inactiva : EstadoPaginaHtml

    /** Leyendo y preparando el HTML fuera del hilo principal. */
    data object Preparando : EstadoPaginaHtml

    /** HTML listo para el WebView aislado, con los conteos de lo que no se mostrará. */
    class Lista(val html: String, val avisos: AvisosHtmlPagina) : EstadoPaginaHtml

    /** La vista de página no se ofrece para este archivo; [motivo] es para el usuario. */
    class NoDisponible(val motivo: String) : EstadoPaginaHtml
}

/**
 * Enruta cada archivo que se abre (K-44): lo clasifica leyendo sus metadatos y sus primeros 8 bytes
 * y lo manda al visor de texto, al visor de PDF o a la lectura con formato. También guarda las
 * conversiones. Solo conserva UN [Documento] (el del estado actual).
 *
 * Nunca escribe en el archivo de origen: toda conversión va a un [Uri] nuevo elegido por el usuario.
 */
class DocumentoViewModel(application: Application) : AndroidViewModel(application) {

    private val _estado = MutableStateFlow<EstadoDocumento>(EstadoDocumento.Texto)
    val estado: StateFlow<EstadoDocumento> = _estado.asStateFlow()

    private val _mensaje = MutableStateFlow<String?>(null)

    /** Texto pendiente para mostrar en un Snackbar; llamar a [mensajeMostrado] al mostrarlo. */
    val mensaje: StateFlow<String?> = _mensaje.asStateFlow()

    private val _detalleMensaje = MutableStateFlow<String?>(null)

    /** K-ola5: texto completo del último [mensaje] para la acción "Ver"; null si el mensaje ya lo dice todo. */
    val detalleMensaje: StateFlow<String?> = _detalleMensaje.asStateFlow()

    private fun publicar(m: MensajeGuardado) {
        _detalleMensaje.value = m.detalle
        _mensaje.value = m.texto
    }

    private val _analisis = MutableStateFlow<EstadoAnalisis>(EstadoAnalisis.Inactivo)

    /** Estado del análisis de riesgo del archivo abierto (K-07r). */
    val analisis: StateFlow<EstadoAnalisis> = _analisis.asStateFlow()

    private val _archivo = MutableStateFlow<ArchivoActual?>(null)

    /** Archivo abierto (uri, formato y nombre) en todas las rutas; null sin archivo o mientras carga. */
    val archivo: StateFlow<ArchivoActual?> = _archivo.asStateFlow()

    /** Documento tal como se leyó, guardado al reparar caracteres para poder deshacer (solo uno). */
    private var originalSinReparar: EstadoDocumento.Listo? = null
    private val _hayOriginalReparado = MutableStateFlow(false)

    /** true mientras hay un original guardado: el menú ofrece "Deshacer reparación". */
    val hayOriginalReparado: StateFlow<Boolean> = _hayOriginalReparado.asStateFlow()

    private var trabajoReparacion: Job? = null
    private var trabajoAnalisis: Job? = null
    private var trabajoApertura: Job? = null
    private var trabajoGuardado: Job? = null

    /**
     * K-ola5: nivel de los mensajes de guardado. `false` = "Guardado como X"; `true` = con sus avisos.
     * Lo fija la interfaz según la preferencia "Información detallada"; no cambia lo que se escribe.
     */
    @Volatile
    var informacionDetallada: Boolean = false

    fun mensajeMostrado() {
        _mensaje.value = null
        _detalleMensaje.value = null
    }

    /**
     * Abre [uri] y la manda a su pantalla. Cancela la apertura anterior (y suelta su Documento).
     * Los callbacks se llaman en el hilo principal y no se guardan. Al decidir el destino se libera el
     * visor que ya no se usa: [alSalirDePdf] si el destino no es PDF y [alSalirDeTexto] si no es texto.
     * Si clasificar falla por E/S (IOException o SecurityException) el archivo sigue al visor de texto,
     * que informa su propio error; cualquier otro fallo (incluido un Error de la JVM) es DANADO.
     *
     * K-ola6: [nombre], si no es null, reemplaza al nombre que informa el proveedor. Se usa para los
     * archivos extraídos de un ZIP (un `file://` de la caché no informa nombre): así se detecta el formato
     * y se muestra el nombre que tenía dentro del ZIP.
     */
    fun abrir(
        uri: Uri?,
        alTexto: (Uri?) -> Unit,
        alPdf: (Uri) -> Unit,
        alSalirDeTexto: () -> Unit = {},
        alSalirDePdf: () -> Unit = {},
        nombre: String? = null,
    ) {
        trabajoApertura?.cancel()
        cancelarAnalisis()
        descartarReparacion()
        descartarPagina()
        _archivo.value = null
        if (uri == null) {
            _estado.value = EstadoDocumento.Texto
            alSalirDePdf()
            alTexto(null)
            return
        }
        _estado.value = EstadoDocumento.Cargando
        trabajoApertura = viewModelScope.launch {
            var falloEs = false
            val clasificado: Clasificado = try {
                withContext(Dispatchers.IO) { clasificarYLeer(uri, nombre) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                falloEs = true
                Clasificado(null, null)
            } catch (e: SecurityException) {
                falloEs = true
                Clasificado(null, null)
            } catch (e: OutOfMemoryError) {
                Clasificado(EstadoDocumento.Error(CodigoError.LIMITE_EXCEDIDO, mensajeParaError(CodigoError.LIMITE_EXCEDIDO)), null)
            } catch (e: Throwable) {
                Clasificado(EstadoDocumento.Error(CodigoError.DANADO, mensajeParaError(CodigoError.DANADO)), null)
            }
            if (!isActive) return@launch
            val resultado = clasificado.estado
            if (resultado != EstadoDocumento.Pdf) alSalirDePdf()
            if (resultado != null) alSalirDeTexto()
            formatoSinLeer = if (resultado is EstadoDocumento.DemasiadoGrande) clasificado.formato else null
            // Se publica junto con el estado de la vista; sin enrutar (error o lectura fallida) no hay archivo.
            _archivo.value = if (resultado is EstadoDocumento.Error || (resultado == null && falloEs)) {
                null
            } else {
                ArchivoActual(uri, clasificado.formato, clasificado.nombre)
            }
            when (resultado) {
                null -> {
                    _estado.value = EstadoDocumento.Texto
                    alTexto(uri)
                }
                EstadoDocumento.Pdf -> {
                    _estado.value = EstadoDocumento.Pdf
                    alPdf(uri)
                }
                else -> _estado.value = resultado
            }
            // K-07r: el análisis va DESPUÉS de fijar el estado de la vista y no la bloquea.
            when (resultado) {
                null -> if (falloEs) _analisis.value = EstadoAnalisis.NoDisponible else lanzarAnalisis(uri, clasificado.formato, null)
                EstadoDocumento.Pdf -> lanzarAnalisis(uri, clasificado.formato ?: FormatoDocumento.PDF, null)
                is EstadoDocumento.Listo -> lanzarAnalisis(uri, resultado.formato, resultado.documento)
                else -> Unit
            }
        }
    }
    /** Opción "abrir como texto" del mensaje de archivo demasiado grande. */
    fun abrirComoTexto(uri: Uri, alTexto: (Uri?) -> Unit) {
        trabajoApertura?.cancel()
        _estado.value = EstadoDocumento.Texto
        alTexto(uri)
        lanzarAnalisis(uri, formatoSinLeer, null)
    }

    // ---- K-ola6: vista de página de un HTML (K-50) ----

    private val _pagina = MutableStateFlow<EstadoPaginaHtml>(EstadoPaginaHtml.Inactiva)

    /** Estado de la vista de página del HTML abierto. */
    val pagina: StateFlow<EstadoPaginaHtml> = _pagina.asStateFlow()

    private var trabajoPagina: Job? = null

    /** Uri del HTML al que corresponde [pagina]; solo hilo principal. */
    private var uriPagina: Uri? = null

    /**
     * Prepara la vista de página del HTML mostrado (M3 del revisor de K-50: nunca en el hilo principal).
     * Lee como máximo [HTML_TOPE_VISTA_PAGINA] + 1 bytes del origen, sin escribir en él, y llama a
     * [prepararHtmlParaPagina] en Dispatchers.IO. Si ya está lista o en curso para el mismo archivo, no hace nada.
     */
    fun prepararPagina() {
        val actual = _estado.value as? EstadoDocumento.Listo ?: return
        if (actual.formato != FormatoDocumento.HTML) return
        val p = _pagina.value
        if (uriPagina == actual.uri && (p is EstadoPaginaHtml.Lista || p == EstadoPaginaHtml.Preparando)) return
        trabajoPagina?.cancel()
        uriPagina = actual.uri
        _pagina.value = EstadoPaginaHtml.Preparando
        val resolver = getApplication<Application>().contentResolver
        trabajoPagina = viewModelScope.launch {
            val resultado: EstadoPaginaHtml = try {
                withContext(Dispatchers.IO) {
                    val bytes = resolver.openInputStream(actual.uri)?.use { leerHasta(it, HTML_TOPE_VISTA_PAGINA + 1) }
                    if (bytes == null) {
                        EstadoPaginaHtml.NoDisponible("No se pudo leer el archivo.")
                    } else {
                        when (val r = prepararHtmlParaPagina(bytes)) {
                            is HtmlPreparado.Listo -> EstadoPaginaHtml.Lista(r.html, r.avisos)
                            is HtmlPreparado.NoDisponible -> EstadoPaginaHtml.NoDisponible(r.motivo)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: OutOfMemoryError) {
                EstadoPaginaHtml.NoDisponible("El archivo necesita demasiada memoria para la vista de página.")
            } catch (e: Throwable) {
                EstadoPaginaHtml.NoDisponible("No se pudo leer el archivo.")
            }
            if (isActive && uriPagina == actual.uri) _pagina.value = resultado
        }
    }

    /** Suelta la página preparada (al abrir otro archivo o tras un fallo de la vista de página). */
    fun descartarPagina() {
        trabajoPagina?.cancel()
        trabajoPagina = null
        uriPagina = null
        _pagina.value = EstadoPaginaHtml.Inactiva
    }

    /** Lee como máximo [maximo] bytes de [entrada]. */
    private fun leerHasta(entrada: InputStream, maximo: Int): ByteArray {
        val salida = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (total < maximo) {
            val n = entrada.read(buffer, 0, minOf(buffer.size, maximo - total))
            if (n < 0) break
            salida.write(buffer, 0, n)
            total += n
        }
        return salida.toByteArray()
    }

    /** Formato del archivo "demasiado grande" ofrecido para abrir como texto (solo hilo principal). */
    private var formatoSinLeer: FormatoDocumento? = null

    private fun cancelarAnalisis() {
        trabajoAnalisis?.cancel()
        trabajoAnalisis = null
        _analisis.value = EstadoAnalisis.Inactivo
    }

    /**
     * K-07r: analiza el archivo original en su propio Job (Dispatchers.IO). Si falla o se cancela,
     * la vista del archivo no se ve afectada. Solo lee [uri]; nunca escribe en él.
     */
    private fun lanzarAnalisis(uri: Uri, formato: FormatoDocumento?, documento: Documento?) {
        trabajoAnalisis?.cancel()
        _analisis.value = EstadoAnalisis.Analizando
        val resolver = getApplication<Application>().contentResolver
        trabajoAnalisis = viewModelScope.launch(Dispatchers.IO) {
            val estadoFinal: EstadoAnalisis = try {
                val analizador = Analizador(detectoresDocumentoRegistrados(), detectoresArchivoRegistrados())
                val r = analizador.analizar(
                    formato = formato,
                    documento = documento,
                    abrir = { resolver.openInputStream(uri) },
                    cancelado = { !isActive },
                )
                EstadoAnalisis.Listo(r)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                EstadoAnalisis.NoDisponible
            }
            // Se publica en el hilo principal, el mismo que cancela: así un análisis viejo no pisa al nuevo.
            withContext(Dispatchers.Main.immediate) { if (isActive) _analisis.value = estadoFinal }
        }
    }

    /** Resultado de clasificar: el estado destino (null = visor de texto) y el formato detectado. */
    private class Clasificado(val estado: EstadoDocumento?, val formato: FormatoDocumento?, val nombre: String? = null)

    /** Devuelve el estado destino (null si el archivo debe ir al visor de texto) y el formato detectado. */
    private fun clasificarYLeer(uri: Uri, nombreForzado: String?): Clasificado {
        val resolver = getApplication<Application>().contentResolver
        val consultado = MetadatosArchivo.consultar(resolver, uri)
        val meta = if (nombreForzado != null) {
            MetadatosArchivo(nombreForzado, consultado.tamanoProveedor, consultado.mime)
        } else {
            consultado
        }
        val cabecera = leerCabecera(resolver.openInputStream(uri))
        var formato = detectarFormato(meta.nombre, meta.mime, cabecera)
        if (esZip(cabecera)) {
            // Distingue DOCX de ODT mirando el ZIP; si no se puede, queda lo que dijo la detección.
            val porZip = resolver.openInputStream(uri)?.use { detectarFormatoZip(it, Limites()) }
            if (porZip != null) formato = porZip
        }
        val tamano = meta.tamanoProveedor ?: tamanoPorDescriptor(uri)
        val destino: EstadoDocumento? = when (decidirVista(formato, tamano)) {
            VistaDestino.TEXTO -> null
            VistaDestino.PDF -> EstadoDocumento.Pdf
            VistaDestino.DEMASIADO_GRANDE -> EstadoDocumento.DemasiadoGrande(uri)
            VistaDestino.BLOQUES -> leerDocumento(uri, formato!!, meta.nombre)
        }
        return Clasificado(destino, formato, meta.nombre)
    }

    private fun leerDocumento(uri: Uri, formato: FormatoDocumento, nombre: String?): EstadoDocumento? {
        val lector = lectorPara(formato) ?: return null
        val entrada = getApplication<Application>().contentResolver.openInputStream(uri)
            ?: return EstadoDocumento.Error(CodigoError.DANADO, mensajeParaError(CodigoError.DANADO))
        return try {
            when (val r = entrada.use { lector.leer(it) }) {
                is ResultadoLectura.Exito -> EstadoDocumento.Listo(r.documento, formato, nombre, uri, prepararFilas(r.documento))
                is ResultadoLectura.Error -> EstadoDocumento.Error(r.codigo, mensajeParaError(r.codigo))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: OutOfMemoryError) {
            throw e
        } catch (e: Throwable) {
            EstadoDocumento.Error(CodigoError.DANADO, mensajeParaError(CodigoError.DANADO))
        }
    }

    private fun tamanoPorDescriptor(uri: Uri): Long = try {
        val largo = getApplication<Application>().contentResolver
            .openAssetFileDescriptor(uri, "r")?.use { it.length } ?: 0L
        if (largo >= 0L) largo else 0L
    } catch (e: Exception) {
        0L
    }

    private fun leerCabecera(entrada: InputStream?): ByteArray {
        if (entrada == null) return ByteArray(0)
        entrada.use {
            val buf = ByteArray(8)
            var n = 0
            while (n < buf.size) {
                val leidos = it.read(buf, n, buf.size - n)
                if (leidos < 0) break
                n += leidos
            }
            return buf.copyOf(n)
        }
    }

    private fun esZip(c: ByteArray): Boolean =
        c.size >= 4 && c[0] == 0x50.toByte() && c[1] == 0x4B.toByte() && c[2] == 0x03.toByte() && c[3] == 0x04.toByte()

    private fun descartarReparacion() {
        trabajoReparacion?.cancel()
        originalSinReparar = null
        _hayOriginalReparado.value = false
    }

    /**
     * K-16, vista de bloques: repara los caracteres rotos del documento mostrado. El trabajo corre en IO;
     * el [EstadoDocumento.Listo] se reemplaza (con las filas rehechas) y el original queda en memoria
     * para [deshacerReparacion]. No escribe nada: para guardar la versión reparada se usa Convertir.
     */
    fun repararCaracteres() {
        val actual = _estado.value as? EstadoDocumento.Listo ?: return
        if (originalSinReparar != null) return
        trabajoReparacion?.cancel()
        trabajoReparacion = viewModelScope.launch {
            try {
                val (reparado, cantidad, filas) = withContext(Dispatchers.IO) {
                    val (doc, n) = ReparadorMojibake.repararDocumento(actual.documento)
                    Triple(doc, n, if (n > 0) prepararFilas(doc) else emptyList())
                }
                // Si mientras tanto se abrió otro archivo o se cambió la vista, el resultado se descarta.
                if (_estado.value !== actual) return@launch
                if (cantidad == 0) {
                    _mensaje.value = "No se encontraron caracteres rotos."
                    return@launch
                }
                originalSinReparar = actual
                _hayOriginalReparado.value = true
                _estado.value = EstadoDocumento.Listo(reparado, actual.formato, actual.nombre, actual.uri, filas)
                _mensaje.value = "Se repararon $cantidad fragmentos. El archivo original no cambió; " +
                    "usa Convertir para guardar la versión reparada."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _mensaje.value = "No se pudieron reparar los caracteres"
            }
        }
    }

    /** Vuelve al documento tal como se leyó, si hay un original guardado por [repararCaracteres]. */
    fun deshacerReparacion() {
        val original = originalSinReparar ?: return
        trabajoReparacion?.cancel()
        originalSinReparar = null
        _hayOriginalReparado.value = false
        _estado.value = original
        _mensaje.value = "Reparación deshecha."
    }

    /**
     * K-16, TXT: escribe en [destino] (un archivo NUEVO elegido con el selector del sistema) la versión
     * reparada del TXT abierto. Lee el origen como UTF-8 (los bytes inválidos pasan a U+FFFD) y repara
     * por trozos con [ReparadorMojibake.repararFlujo], sin cargar el archivo entero. Rechaza un destino
     * igual al origen y, si algo falla, borra el destino a medias.
     */
    fun repararTxt(destino: Uri) {
        val origen = _archivo.value
        if (origen == null) {
            _mensaje.value = "No hay archivo para reparar"
            borrarDestino(destino)
            return
        }
        if (esElOrigen(destino, origen.uri)) {
            _mensaje.value = "No se puede sobrescribir el archivo original"
            return
        }
        if (trabajoGuardado?.isActive == true) {
            _mensaje.value = "Ya hay un guardado en curso"
            borrarDestino(destino) // el selector ya creó un archivo vacío
            return
        }
        val sugerido = nombreConSufijo(origen.nombre, FormatoDocumento.TXT, "_reparado")
        trabajoGuardado = viewModelScope.launch {
            val texto = try {
                withContext(Dispatchers.IO) { escribirReparado(origen.uri, destino, sugerido) { !isActive } }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                MensajeGuardado("No se pudo guardar el archivo reparado", null)
            }
            publicar(texto)
        }
    }

    private fun escribirReparado(origen: Uri, destino: Uri, sugerido: String, cancelado: () -> Boolean): MensajeGuardado {
        val resolver = getApplication<Application>().contentResolver
        val cantidad: Int
        try {
            val entrada = resolver.openInputStream(origen) ?: throw IOException("sin entrada")
            val salida = try {
                abrirSalidaSegura(resolver, origen, destino) ?: throw IOException("sin salida")
            } catch (e: Throwable) {
                entrada.close()
                throw e
            }
            cantidad = entrada.use { e ->
                salida.use { s ->
                    // InputStreamReader con UTF-8 reemplaza los bytes inválidos por U+FFFD.
                    val lector = InputStreamReader(e, Charsets.UTF_8)
                    val escritor = OutputStreamWriter(s, Charsets.UTF_8)
                    val n = ReparadorMojibake.repararFlujo(lector, escritor, cancelado)
                    escritor.flush()
                    if (cancelado()) throw CancellationException("reparación cancelada")
                    n
                }
            }
        } catch (e: DestinoEsOrigenException) {
            return MensajeGuardado("No se puede sobrescribir el archivo original", null) // nunca se borra: es el original
        } catch (e: Throwable) {
            borrarDestinoSaf(resolver, destino)
            if (e is CancellationException) throw e
            return MensajeGuardado("No se pudo guardar el archivo reparado", null)
        }
        val nombre = MetadatosArchivo.consultar(resolver, destino).nombre ?: sugerido
        val aviso = if (cantidad == 1) "Se reparó 1 fragmento." else "Se repararon $cantidad fragmentos."
        // Un recuento de fragmentos reparados no es un aviso: en modo básico basta "Guardado como X".
        return TextosAyuda.mensajeGuardado(nombre, aviso, informacionDetallada, importante = false)
    }

    /**
     * Guarda el documento abierto en [destino] con el formato [formato] (TXT, MD o PDF).
     * Rechaza un [destino] igual al origen: el archivo original nunca se escribe.
     */
    fun guardar(destino: Uri, formato: FormatoDocumento) {
        val actual = _estado.value as? EstadoDocumento.Listo
        if (actual == null) {
            _mensaje.value = "No hay documento para guardar"
            borrarDestino(destino)
            return
        }
        // K-44 A8: protección del archivo original; va ANTES de abrir cualquier salida.
        if (destino == actual.uri || destino.toString() == actual.uri.toString()) {
            _mensaje.value = "No se puede sobrescribir el archivo original"
            return
        }
        if (trabajoGuardado?.isActive == true) {
            _mensaje.value = "Ya hay un guardado en curso"
            borrarDestino(destino)
            return
        }
        val documento = actual.documento
        val sugerido = nombreSalida(actual.nombre, formato)
        trabajoGuardado = viewModelScope.launch {
            val texto = try {
                withContext(Dispatchers.IO) { escribir(documento, actual.uri, destino, formato, sugerido) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                MensajeGuardado("No se pudo guardar el archivo", null)
            }
            publicar(texto)
        }
    }

    /** Fallo después de abrir el destino: se intenta borrar el archivo a medias y se muestra [mensaje]. */
    private class FalloGuardado(val mensaje: String) : Exception(mensaje)

    private fun escribir(documento: Documento, origen: Uri, destino: Uri, formato: FormatoDocumento, sugerido: String): MensajeGuardado {
        val resolver = getApplication<Application>().contentResolver
        val salida = try {
            abrirSalidaSegura(resolver, origen, destino)
        } catch (e: DestinoEsOrigenException) {
            return MensajeGuardado("No se puede sobrescribir el archivo original", null) // nunca se borra: es el original
        }
        if (salida == null) {
            borrarDestino(destino)
            return MensajeGuardado("No se pudo guardar el archivo", null)
        }
        var conAvisos = documento.avisos.isNotEmpty()
        try {
            salida.use { out ->
                when (formato) {
                    FormatoDocumento.PDF -> when (val r = generarPdf(documento, out)) {
                        is ResultadoGeneracionPdf.Exito -> conAvisos = r.avisos.isNotEmpty()
                        is ResultadoGeneracionPdf.Fallo -> throw FalloGuardado("No se pudo generar el PDF: ${r.motivo}")
                    }
                    else -> {
                        val escritor: EscritorDocumento = if (formato == FormatoDocumento.MD) EscritorMarkdown() else EscritorTxt()
                        escritor.escribir(documento, out)
                        out.flush()
                    }
                }
            }
        } catch (e: Throwable) {
            borrarDestino(destino)
            if (e is CancellationException) throw e
            return MensajeGuardado((e as? FalloGuardado)?.mensaje ?: "No se pudo guardar el archivo", null)
        }
        val nombre = MetadatosArchivo.consultar(resolver, destino).nombre ?: sugerido
        val aviso = if (conAvisos) "Con avisos: parte del contenido se simplificó al convertir." else null
        return TextosAyuda.mensajeGuardado(nombre, aviso, informacionDetallada)
    }

    /** Borra el archivo de destino a medias, si el proveedor lo permite; si no, se ignora. */
    private fun borrarDestino(destino: Uri) {
        try {
            DocumentsContract.deleteDocument(getApplication<Application>().contentResolver, destino)
        } catch (e: Exception) {
            // Sin permiso o sin soporte: el archivo queda como esté.
        }
    }
}