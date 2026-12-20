package io.github.cake.visordetexto

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.cake.visordetexto.android.RepositorioRecientes
import io.github.cake.visordetexto.core.recientes.Reciente
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * De dónde llegó el archivo que se está abriendo (K-ola5). Solo el selector y los recientes se registran.
 * K-ola6: [ZIP] es un archivo extraído de un ZIP (o la vuelta al ZIP desde él); nunca se registra.
 */
enum class OrigenApertura { SELECTOR, RECIENTE, EXTERNO, ZIP }

/** Posición de lectura que hay que restaurar al abrir [uri] desde recientes. */
data class PosicionPendiente(val uri: Uri, val posicion: Long)

/**
 * Pantalla de inicio y archivos recientes (K-ola5). Es el dueño de la ÚNICA instancia de
 * [RepositorioRecientes] de la app. No abre archivos por sí mismo: decide si una apertura se registra
 * y avisa cuando un reciente ya no se puede abrir. Nunca escribe en los archivos del usuario.
 */
class InicioViewModel(application: Application) : AndroidViewModel(application) {

    private val repositorio = RepositorioRecientes(application)
    private val resolver get() = getApplication<Application>().contentResolver

    private val _recientes = MutableStateFlow<List<Reciente>>(emptyList())

    /** Lista de recientes con permiso vigente, la más reciente primero. */
    val recientes: StateFlow<List<Reciente>> = _recientes.asStateFlow()

    private val _mensaje = MutableStateFlow<String?>(null)

    /** Texto pendiente para el Snackbar; llamar a [mensajeMostrado] al mostrarlo. */
    val mensaje: StateFlow<String?> = _mensaje.asStateFlow()

    private val _posicionPendiente = MutableStateFlow<PosicionPendiente?>(null)

    /** Posición que la interfaz debe restaurar cuando el archivo termine de abrirse (S1). */
    val posicionPendiente: StateFlow<PosicionPendiente?> = _posicionPendiente.asStateFlow()

    /** Uri que se registrará en recientes cuando termine de clasificarse (solo selector o reciente). */
    private var porRegistrar: Uri? = null

    /** Última posición conocida del archivo abierto, para guardarla al salir o al cambiar de archivo. */
    @Volatile
    private var posicionActual: Pair<Uri, Long>? = null

    fun mensajeMostrado() {
        _mensaje.value = null
    }

    /** Al iniciar la app: borra los recientes sin permiso y libera permisos huérfanos; luego recarga. */
    fun limpiarAlIniciar() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repositorio.limpiarSinPermiso(resolver) }
            refrescar()
        }
    }

    /** Vuelve a leer la lista (filtrada por permisos vigentes). */
    fun refrescar() {
        viewModelScope.launch {
            _recientes.value = withContext(Dispatchers.IO) { repositorio.cargar(resolver) }
        }
    }

    /** Se está por abrir [uri] desde [origen]: decide si se registrará y descarta la posición pendiente previa. */
    fun antesDeAbrir(uri: Uri?, origen: OrigenApertura, posicion: Long = 0L) {
        val registrable = origen == OrigenApertura.SELECTOR || origen == OrigenApertura.RECIENTE
        porRegistrar = if (uri != null && registrable) uri else null
        _posicionPendiente.value = if (uri != null && origen == OrigenApertura.RECIENTE && posicion > 0L) {
            PosicionPendiente(uri, posicion)
        } else {
            null
        }
    }

    /**
     * El archivo [uri] terminó de clasificarse. Si llegó por el selector o por recientes, se registra.
     * Si el sistema no concede el permiso persistente (por ejemplo, un archivo de otra app), no pasa nada.
     */
    fun archivoAbierto(uri: Uri, nombre: String?, formato: String?) {
        if (porRegistrar != uri) return
        porRegistrar = null
        // K-ola6: un file:// (archivo extraído a la caché) no admite permisos persistibles: nunca se registra.
        if (uri.scheme == "file") return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repositorio.registrarApertura(uri, nombre, formato, resolver) }
            refrescar()
        }
    }

    /**
     * Comprueba que [reciente] se pueda abrir. Si el sistema retiró el permiso, avisa y lo quita de la
     * lista; si el archivo no aparece, avisa y lo deja (puede ser un fallo pasajero: se quita a mano).
     * Si se puede, llama a [alAbrir] en el hilo principal.
     */
    fun abrirReciente(reciente: Reciente, alAbrir: (Uri) -> Unit) {
        val uri = try {
            Uri.parse(reciente.uri)
        } catch (e: RuntimeException) {
            return
        }
        viewModelScope.launch {
            val resultado = withContext(Dispatchers.IO) { comprobarAcceso(uri) }
            when (resultado) {
                Acceso.OK -> alAbrir(uri)
                Acceso.SIN_PERMISO -> {
                    _mensaje.value = MENSAJE_NO_SE_PUDO_ABRIR
                    withContext(Dispatchers.IO) { repositorio.olvidar(uri, resolver) }
                    refrescar()
                }
                Acceso.NO_ENCONTRADO -> _mensaje.value = MENSAJE_NO_SE_PUDO_ABRIR
            }
        }
    }

    private enum class Acceso { OK, SIN_PERMISO, NO_ENCONTRADO }

    private fun comprobarAcceso(uri: Uri): Acceso {
        val conPermiso = try {
            resolver.persistedUriPermissions.any { it.isReadPermission && it.uri == uri }
        } catch (e: RuntimeException) {
            true // si el sistema no informa, se intenta abrir igual
        }
        if (!conPermiso) return Acceso.SIN_PERMISO
        // K-ola5 (P7): no se abre el archivo; basta con preguntar su nombre al proveedor. Si no
        // responde (o no trae filas), el archivo ya no está donde estaba.
        return try {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) Acceso.OK else Acceso.NO_ENCONTRADO
            } ?: Acceso.NO_ENCONTRADO
        } catch (e: SecurityException) {
            Acceso.SIN_PERMISO
        } catch (e: Exception) {
            Acceso.NO_ENCONTRADO
        }
    }

    /** Quita [uri] de recientes y libera su permiso. No toca el archivo. */
    fun olvidar(uri: Uri) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repositorio.olvidar(uri, resolver) }
            refrescar()
        }
    }

    /** La interfaz ya restauró (o descartó) la posición pendiente. */
    fun posicionRestaurada() {
        _posicionPendiente.value = null
    }

    /** Anota la posición vigente del archivo abierto (no escribe nada todavía). */
    fun anotarPosicion(uri: Uri?, posicion: Long?) {
        posicionActual = if (uri != null && posicion != null) uri to posicion else null
    }

    /** Guarda en recientes la última posición anotada, si el archivo está en la lista. */
    fun guardarPosicionActual() {
        val (uri, posicion) = posicionActual ?: return
        viewModelScope.launch(Dispatchers.IO) { repositorio.guardarPosicion(uri, posicion) }
    }

    companion object {
        const val MENSAJE_NO_SE_PUDO_ABRIR = "No se pudo abrir; el archivo pudo moverse o borrarse."
    }
}
