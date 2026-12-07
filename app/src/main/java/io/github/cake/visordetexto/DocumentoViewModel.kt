package io.github.cake.visordetexto

import android.app.Application
import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.cake.visordetexto.android.MetadatosArchivo
import io.github.cake.visordetexto.android.ResultadoGeneracionPdf
import io.github.cake.visordetexto.android.generarPdf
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

    private val _analisis = MutableStateFlow<EstadoAnalisis>(EstadoAnalisis.Inactivo)

    /** Estado del análisis de riesgo del archivo abierto (K-07r). */
    val analisis: StateFlow<EstadoAnalisis> = _analisis.asStateFlow()

    private var trabajoAnalisis: Job? = null
    private var trabajoApertura: Job? = null
    private var trabajoGuardado: Job? = null

    fun mensajeMostrado() {
        _mensaje.value = null
    }

    /**
     * Abre [uri] y la manda a su pantalla. Cancela la apertura anterior (y suelta su Documento).
     * Los callbacks se llaman en el hilo principal y no se guardan. Al decidir el destino se libera el
     * visor que ya no se usa: [alSalirDePdf] si el destino no es PDF y [alSalirDeTexto] si no es texto.
     * Si clasificar falla por E/S (IOException o SecurityException) el archivo sigue al visor de texto,
     * que informa su propio error; cualquier otro fallo (incluido un Error de la JVM) es DANADO.
     */
    fun abrir(
        uri: Uri?,
        alTexto: (Uri?) -> Unit,
        alPdf: (Uri) -> Unit,
        alSalirDeTexto: () -> Unit = {},
        alSalirDePdf: () -> Unit = {},
    ) {
        trabajoApertura?.cancel()
        cancelarAnalisis()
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
                withContext(Dispatchers.IO) { clasificarYLeer(uri) }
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
    private class Clasificado(val estado: EstadoDocumento?, val formato: FormatoDocumento?)

    /** Devuelve el estado destino (null si el archivo debe ir al visor de texto) y el formato detectado. */
    private fun clasificarYLeer(uri: Uri): Clasificado {
        val resolver = getApplication<Application>().contentResolver
        val meta = MetadatosArchivo.consultar(resolver, uri)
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
        return Clasificado(destino, formato)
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

    /**
     * Guarda el documento abierto en [destino] con el formato [formato] (TXT, MD o PDF).
     * Rechaza un [destino] igual al origen: el archivo original nunca se escribe.
     */
    fun guardar(destino: Uri, formato: FormatoDocumento) {
        val actual = _estado.value as? EstadoDocumento.Listo
        if (actual == null) {
            _mensaje.value = "No hay documento para guardar"
            return
        }
        // K-44 A8: protección del archivo original; va ANTES de abrir cualquier salida.
        if (destino == actual.uri || destino.toString() == actual.uri.toString()) {
            _mensaje.value = "No se puede sobrescribir el archivo original"
            return
        }
        if (trabajoGuardado?.isActive == true) {
            _mensaje.value = "Ya hay un guardado en curso"
            return
        }
        val documento = actual.documento
        val sugerido = nombreSalida(actual.nombre, formato)
        trabajoGuardado = viewModelScope.launch {
            val texto = try {
                withContext(Dispatchers.IO) { escribir(documento, destino, formato, sugerido) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                "No se pudo guardar el archivo"
            }
            _mensaje.value = texto
        }
    }

    /** Fallo después de abrir el destino: se intenta borrar el archivo a medias y se muestra [mensaje]. */
    private class FalloGuardado(val mensaje: String) : Exception(mensaje)

    private fun escribir(documento: Documento, destino: Uri, formato: FormatoDocumento, sugerido: String): String {
        val resolver = getApplication<Application>().contentResolver
        val salida = resolver.openOutputStream(destino, "w") ?: return "No se pudo guardar el archivo"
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
            return (e as? FalloGuardado)?.mensaje ?: "No se pudo guardar el archivo"
        }
        val nombre = MetadatosArchivo.consultar(resolver, destino).nombre ?: sugerido
        return "Guardado: $nombre" + if (conAvisos) " (con avisos)" else ""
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