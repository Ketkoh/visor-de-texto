package io.github.cake.visordetexto

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.cake.visordetexto.android.CorrectorSistema
import io.github.cake.visordetexto.android.DestinoEsOrigenException
import io.github.cake.visordetexto.android.MetadatosArchivo
import io.github.cake.visordetexto.android.ResultadoRevision
import io.github.cake.visordetexto.android.abrirSalidaSegura
import io.github.cake.visordetexto.android.borrarDestinoSaf
import io.github.cake.visordetexto.android.esElOrigen
import io.github.cake.visordetexto.core.analisis.muestraSegura
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.edicion.FormaOriginal
import io.github.cake.visordetexto.core.edicion.MAX_BYTES_EDICION
import io.github.cake.visordetexto.core.edicion.ResultadoCopia
import io.github.cake.visordetexto.core.edicion.ResultadoEdicion
import io.github.cake.visordetexto.core.edicion.lectorAcotado
import io.github.cake.visordetexto.core.edicion.prepararEdicion
import io.github.cake.visordetexto.core.edicion.serializarCopia
import io.github.cake.visordetexto.core.ortografia.ErrorOrtografico
import io.github.cake.visordetexto.core.ortografia.ignorarError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import io.github.cake.visordetexto.core.edicion.hayCambios as hayCambiosNucleo
import io.github.cake.visordetexto.core.ortografia.aplicarSugerencia as aplicarSugerenciaNucleo

/** Estado del editor mínimo (K-24, RF-19). */
sealed interface EstadoEdicion {
    /** No hay edición en curso. */
    data object Inactivo : EstadoEdicion

    /** Leyendo el archivo para editarlo. */
    data object Cargando : EstadoEdicion

    /**
     * Editando. [uri] es el ORIGEN: nunca se escribe en él. [textoGuardado] es el texto con el que se
     * abrió o con el que se guardó la última copia; sirve para saber si hay cambios sin guardar.
     */
    data class Editando(
        val uri: Uri,
        val nombre: String?,
        val formato: FormatoDocumento,
        val textoGuardado: String,
        val forma: FormaOriginal,
        val avisos: List<String>,
    ) : EstadoEdicion

    /** El archivo no se puede editar; [mensaje] ya está en español. */
    class NoEditable(val mensaje: String) : EstadoEdicion
}

/** Estado de la revisión ortográfica (K-25, RF-18). */
sealed interface EstadoOrtografia {
    data object Inactiva : EstadoOrtografia

    data class Revisando(val hechos: Int, val total: Int) : EstadoOrtografia

    /** [errores] con desplazamientos sobre el texto que se revisó. */
    data class Lista(
        val errores: List<ErrorOrtografico>,
        val completa: Boolean,
        val palabrasRevisadas: Int,
    ) : EstadoOrtografia

    data class NoDisponible(val mensaje: String) : EstadoOrtografia
}

/** Orden para el editor: reemplazar solo el rango [inicio, fin) por [nuevo], sin rehacer todo el texto. */
class ReemplazoEnEditor(val inicio: Int, val fin: Int, val nuevo: String)

private const val MENSAJE_NO_LEIDO = "No se pudo leer el archivo."
private const val MENSAJE_TEXTO_CAMBIO = "El texto cambió; vuelve a revisar la ortografía"
private const val MENSAJE_ORIGINAL = "No se puede sobrescribir el archivo original"

/**
 * Editor mínimo de TXT y MD (K-24) con revisión ortográfica del sistema (K-25). Nunca escribe en el
 * archivo de origen: toda copia va a un [Uri] nuevo elegido por el usuario con el selector del
 * sistema y toda salida se abre con [abrirSalidaSegura].
 *
 * El texto que se está editando vive en [textoActual], no en un flujo: el EditText lo actualiza en
 * cada cambio y así la rotación no lo pierde sin forzar una recomposición por tecla.
 */
class EdicionViewModel(application: Application) : AndroidViewModel(application) {

    private val _estado = MutableStateFlow<EstadoEdicion>(EstadoEdicion.Inactivo)
    val estado: StateFlow<EstadoEdicion> = _estado.asStateFlow()

    private val _ortografia = MutableStateFlow<EstadoOrtografia>(EstadoOrtografia.Inactiva)
    val ortografia: StateFlow<EstadoOrtografia> = _ortografia.asStateFlow()

    private val _mensaje = MutableStateFlow<String?>(null)

    /** Texto pendiente para el Snackbar; llamar a [mensajeMostrado] al mostrarlo. */
    val mensaje: StateFlow<String?> = _mensaje.asStateFlow()

    private val _reemplazos = MutableSharedFlow<ReemplazoEnEditor>(extraBufferCapacity = 16)

    /** Eventos de un solo uso: el EditText reemplaza solo ese rango. */
    val reemplazos: SharedFlow<ReemplazoEnEditor> = _reemplazos.asSharedFlow()

    private val _abrirPendiente = MutableStateFlow<Uri?>(null)

    /** Archivo que el usuario quiere abrir mientras hay cambios sin guardar; null = nada pendiente. */
    val abrirPendiente: StateFlow<Uri?> = _abrirPendiente.asStateFlow()

    /** Texto que hay ahora en el editor. Lo actualiza el EditText con [textoCambiado]. */
    @Volatile
    var textoActual: String = ""
        private set

    private var trabajoApertura: Job? = null
    private var trabajoGuardado: Job? = null
    private var trabajoOrtografia: Job? = null

    fun mensajeMostrado() {
        _mensaje.value = null
    }

    /** Lo llama el EditText (doAfterTextChanged) con el texto completo tras cada cambio. */
    fun textoCambiado(nuevo: String) {
        textoActual = nuevo
    }

    /** true si el texto actual difiere del abierto o del último guardado. */
    fun hayCambios(): Boolean {
        val e = _estado.value as? EstadoEdicion.Editando ?: return false
        return hayCambiosNucleo(e.textoGuardado, textoActual)
    }

    /**
     * Abre [archivo] en el editor. Lee en [Dispatchers.IO], con tope de 1 MB, y no modifica el origen.
     * Si no se puede editar deja el estado en [EstadoEdicion.NoEditable].
     */
    fun abrir(archivo: ArchivoActual) {
        trabajoApertura?.cancel()
        trabajoOrtografia?.cancel()
        _ortografia.value = EstadoOrtografia.Inactiva
        _abrirPendiente.value = null
        textoActual = ""
        val formato = archivo.formato
        if (formato != FormatoDocumento.TXT && formato != FormatoDocumento.MD) {
            _estado.value = EstadoEdicion.NoEditable("Solo se pueden editar archivos TXT y MD.")
            return
        }
        _estado.value = EstadoEdicion.Cargando
        trabajoApertura = viewModelScope.launch {
            val nuevo: EstadoEdicion = try {
                withContext(Dispatchers.IO) { leer(archivo, formato) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                EstadoEdicion.NoEditable(MENSAJE_NO_LEIDO)
            }
            if (nuevo is EstadoEdicion.Editando) textoActual = nuevo.textoGuardado
            _estado.value = nuevo
        }
    }

    private fun leer(archivo: ArchivoActual, formato: FormatoDocumento): EstadoEdicion {
        val resolver = getApplication<Application>().contentResolver
        val tamano = MetadatosArchivo.consultar(resolver, archivo.uri).tamanoProveedor
        if (tamano != null && tamano > MAX_BYTES_EDICION) {
            // El mensaje de "más de 1 MB" es el del núcleo: se obtiene sin leer el archivo.
            return aEstado(prepararEdicion(ByteArray(0), tamano), archivo, formato)
        }
        val entrada = resolver.openInputStream(archivo.uri) ?: throw IOException("sin entrada")
        val bytes = entrada.use { lectorAcotado(it) }
            ?: return aEstado(prepararEdicion(ByteArray(0), MAX_BYTES_EDICION + 1), archivo, formato)
        return aEstado(prepararEdicion(bytes, tamano), archivo, formato)
    }

    private fun aEstado(r: ResultadoEdicion, archivo: ArchivoActual, formato: FormatoDocumento): EstadoEdicion =
        when (r) {
            is ResultadoEdicion.Editable ->
                EstadoEdicion.Editando(archivo.uri, archivo.nombre, formato, r.texto, r.forma, r.avisos)
            is ResultadoEdicion.NoEditable -> EstadoEdicion.NoEditable(r.mensaje)
        }

    /**
     * Guarda el texto actual como una copia en [destino] (un archivo NUEVO elegido con el selector del
     * sistema). Rechaza un destino igual al origen sin borrarlo; si falla, borra el destino a medias.
     */
    fun guardarCopia(destino: Uri) {
        val resolver = getApplication<Application>().contentResolver
        val e = _estado.value as? EstadoEdicion.Editando
        if (e == null) {
            _mensaje.value = "No hay archivo para guardar"
            return
        }
        if (esElOrigen(destino, e.uri)) {
            _mensaje.value = MENSAJE_ORIGINAL // nunca se borra: es el original
            return
        }
        if (trabajoGuardado?.isActive == true) {
            _mensaje.value = "Ya hay un guardado en curso"
            borrarDestinoSaf(resolver, destino)
            return
        }
        val texto = textoActual
        trabajoGuardado = viewModelScope.launch {
            val resultado: Pair<String, Boolean> = try {
                withContext(Dispatchers.IO) { escribirCopia(e, texto, destino) }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Throwable) {
                "No se pudo guardar la copia" to false
            }
            _mensaje.value = resultado.first
            val actual = _estado.value
            if (resultado.second && actual is EstadoEdicion.Editando && actual.uri == e.uri) {
                _estado.value = actual.copy(textoGuardado = texto)
            }
        }
    }

    /** Devuelve (mensaje, éxito). Corre en IO. */
    private fun escribirCopia(e: EstadoEdicion.Editando, texto: String, destino: Uri): Pair<String, Boolean> {
        val resolver = getApplication<Application>().contentResolver
        when (val copia = serializarCopia(texto, e.forma)) {
            is ResultadoCopia.Rechazada -> {
                borrarDestinoVacioSiNoEsOrigen(e.uri, destino)
                return copia.mensaje to false
            }
            is ResultadoCopia.Bytes -> {
                try {
                    val salida = abrirSalidaSegura(resolver, e.uri, destino) ?: throw IOException("sin salida")
                    salida.use { it.write(copia.datos) }
                } catch (ex: DestinoEsOrigenException) {
                    return MENSAJE_ORIGINAL to false // nunca se borra: es el original
                } catch (ex: Throwable) {
                    borrarDestinoSaf(resolver, destino)
                    if (ex is CancellationException) throw ex
                    return "No se pudo guardar la copia" to false
                }
                val nombre = MetadatosArchivo.consultar(resolver, destino).nombre
                    ?: destino.lastPathSegment ?: "copia"
                val base = "Copia guardada: ${muestraSegura(nombre, 80)}"
                return (if (copia.aviso != null) "$base. ${copia.aviso}" else base) to true
            }
        }
    }

    /**
     * Borra el destino vacío solo si no es el original. La comprobación abre la salida con
     * [abrirSalidaSegura], que lanza [DestinoEsOrigenException] sin truncar si coinciden (también
     * cuando llegan por dos URI distintas). Es reducción de riesgo, no garantía.
     */
    private fun borrarDestinoVacioSiNoEsOrigen(origen: Uri, destino: Uri) {
        val resolver = getApplication<Application>().contentResolver
        try {
            abrirSalidaSegura(resolver, origen, destino)?.close()
        } catch (ex: DestinoEsOrigenException) {
            return
        } catch (ex: Exception) {
            // Se sigue: el destino es un archivo nuevo que no se pudo abrir.
        }
        borrarDestinoSaf(resolver, destino)
    }

    /** Vuelve a [EstadoEdicion.Inactivo]. Cancela la apertura y la revisión; un guardado ya iniciado termina. */
    fun cerrar() {
        trabajoApertura?.cancel()
        trabajoOrtografia?.cancel()
        _ortografia.value = EstadoOrtografia.Inactiva
        _abrirPendiente.value = null
        textoActual = ""
        _estado.value = EstadoEdicion.Inactivo
    }

    /** Guarda [uri] como archivo por abrir hasta que el usuario confirme descartar los cambios. */
    fun pedirConfirmacionAbrir(uri: Uri) {
        _abrirPendiente.value = uri
    }

    /** El usuario eligió "Seguir editando". */
    fun cancelarAbrirPendiente() {
        _abrirPendiente.value = null
    }

    // ---- Ortografía (K-25) ----

    /** Revisa [textoActual] con el corrector del sistema, fuera del hilo principal bloqueante. */
    fun revisarOrtografia() {
        if (_estado.value !is EstadoEdicion.Editando) return
        trabajoOrtografia?.cancel()
        val texto = textoActual
        _ortografia.value = EstadoOrtografia.Revisando(0, 0)
        trabajoOrtografia = viewModelScope.launch {
            val nuevo: EstadoOrtografia = try {
                val r = CorrectorSistema(getApplication()).revisar(texto, idioma = null) { hechos, total ->
                    _ortografia.value = EstadoOrtografia.Revisando(hechos, total)
                }
                when (r) {
                    is ResultadoRevision.Hecha -> EstadoOrtografia.Lista(r.errores, r.completa, r.palabrasRevisadas)
                    is ResultadoRevision.NoDisponible -> EstadoOrtografia.NoDisponible(r.mensaje)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                EstadoOrtografia.NoDisponible("No se pudo revisar la ortografía.")
            }
            _ortografia.value = nuevo
        }
    }

    /** Cierra el panel de ortografía y cancela la revisión en curso. */
    fun cerrarOrtografia() {
        trabajoOrtografia?.cancel()
        _ortografia.value = EstadoOrtografia.Inactiva
    }

    /**
     * Aplica [sugerencia] al error [indice]. Si el texto ya no coincide, avisa y no cambia nada. Si no,
     * pide al EditText reemplazar solo ese rango y actualiza la lista (los demás errores se desplazan).
     */
    fun aplicarSugerencia(indice: Int, sugerencia: String) {
        val lista = _ortografia.value as? EstadoOrtografia.Lista ?: return
        val error = lista.errores.getOrNull(indice) ?: return
        val r = aplicarSugerenciaNucleo(textoActual, lista.errores, indice, sugerencia)
        if (r == null) {
            _mensaje.value = MENSAJE_TEXTO_CAMBIO
            _ortografia.value = EstadoOrtografia.Inactiva
            return
        }
        textoActual = r.texto
        _reemplazos.tryEmit(ReemplazoEnEditor(error.inicio, error.fin, sugerencia))
        _ortografia.value = lista.copy(errores = r.errores)
    }

    /** Quita el error [indice] de la lista sin cambiar el texto. */
    fun ignorar(indice: Int) {
        val lista = _ortografia.value as? EstadoOrtografia.Lista ?: return
        val restantes = ignorarError(lista.errores, indice) ?: return
        _ortografia.value = lista.copy(errores = restantes)
    }

    override fun onCleared() {
        trabajoApertura?.cancel()
        trabajoOrtografia?.cancel()
        super.onCleared()
    }
}
