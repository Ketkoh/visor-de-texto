package io.github.cake.visordetexto

import android.app.Application
import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.cake.visordetexto.android.CacheZip
import io.github.cake.visordetexto.android.DestinoEsOrigenException
import io.github.cake.visordetexto.android.MetadatosArchivo
import io.github.cake.visordetexto.android.ResultadoCache
import io.github.cake.visordetexto.android.abrirSalidaSegura
import io.github.cake.visordetexto.android.borrarDestinoSaf
import io.github.cake.visordetexto.core.documento.Aviso
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.zip.EntradaZip
import io.github.cake.visordetexto.core.zip.ResultadoIndice
import io.github.cake.visordetexto.core.zip.leerIndiceZip
import io.github.cake.visordetexto.core.zip.nombreVisibleDe
import io.github.cake.visordetexto.core.zip.normalizarRutaZip
import io.github.cake.visordetexto.core.zip.rutaPadre
import io.github.cake.visordetexto.ui.TextosAyuda
import io.github.cake.visordetexto.ui.mimeDe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Índice de un ZIP para el explorador (K-ola6). */
sealed interface IndiceExplorador {
    /** Leyendo el directorio central en segundo plano. */
    data object Cargando : IndiceExplorador

    /** Índice leído con [leerIndiceZip]. */
    class Listo(val entradas: List<EntradaZip>, val total: Long, val avisos: List<Aviso>) : IndiceExplorador

    /** No se pudo leer el índice; [motivo] es para el usuario. */
    class Error(val motivo: String) : IndiceExplorador
}

/**
 * Un ZIP de la cadena que se navega. [nivel] 0 = abierto desde el almacenamiento; 1 = extraído de otro ZIP
 * (se lista, pero sus archivos no se extraen). [contenedor] es el nombre del ZIP del que salió (solo nivel 1).
 * [ruta] es la carpeta que se está viendo ("" = raíz).
 */
data class NivelZip(
    val uri: Uri,
    val nombre: String,
    val nivel: Int,
    val contenedor: String?,
    val ruta: String = "",
    val indice: IndiceExplorador = IndiceExplorador.Cargando,
)

/**
 * Archivo extraído a la caché que el visor muestra (o está por mostrar). [uri] es `Uri.fromFile(archivo)`;
 * [uriZip] es el ZIP del que salió: es el ORIGINAL que se protege al guardar.
 */
data class ArchivoExtraido(
    val uri: Uri,
    val archivo: File,
    val nombreVisible: String,
    val nombreZip: String,
    val uriZip: Uri,
    val formato: FormatoDocumento?,
)

/** Copia que espera que el usuario elija el destino con el selector del sistema. */
data class CopiaPendiente(
    val archivo: File,
    val nombre: String,
    val mime: String,
    val uriZip: Uri,
    /** true cuando la interfaz ya lanzó el selector (así no se relanza al rotar). */
    val lanzada: Boolean = false,
)

/** Resultado de [guardarCopiaDeCache]. */
sealed interface ResultadoCopiaZip {
    /** Se copiaron [bytes] bytes al destino. */
    data class Exito(val bytes: Long) : ResultadoCopiaZip

    /** El destino es el ZIP original: no se tocó (ni se borró). */
    data object DestinoEsOrigen : ResultadoCopiaZip

    /** Falló; el destino a medias se intentó borrar. */
    data class Error(val motivo: String) : ResultadoCopiaZip
}

/**
 * K-ola6 (Z3): copia [archivo] (de la caché de [cache]) a [destino]. La salida se abre SOLO con
 * [abrirSalidaSegura], con el ZIP [uriZip] como origen: si el destino resulta ser el ZIP original, no se escribe
 * nada. El archivo de la caché solo se lee. Bloquea: llamar fuera del hilo principal.
 */
fun guardarCopiaDeCache(cache: CacheZip, resolver: ContentResolver, archivo: File, uriZip: Uri, destino: Uri): ResultadoCopiaZip {
    return try {
        val salida = abrirSalidaSegura(resolver, uriZip, destino)
        if (salida == null) {
            borrarDestinoSaf(resolver, destino)
            ResultadoCopiaZip.Error("No se pudo abrir el destino.")
        } else {
            ResultadoCopiaZip.Exito(salida.use { cache.copiarA(archivo, it) })
        }
    } catch (e: DestinoEsOrigenException) {
        ResultadoCopiaZip.DestinoEsOrigen
    } catch (e: CancellationException) {
        borrarDestinoSaf(resolver, destino)
        throw e
    } catch (e: Throwable) {
        borrarDestinoSaf(resolver, destino)
        ResultadoCopiaZip.Error("No se pudo guardar la copia.")
    }
}

/**
 * Explorador de ZIP (K-ola6). Es el dueño de la ÚNICA instancia de [CacheZip] de la app (O2 del revisor de
 * K-49): extraer, copiar y limpiar corren siempre en Dispatchers.IO, nunca en el hilo principal.
 *
 * Guarda la cadena de ZIP que se navega ([pila]), la carpeta de cada uno y el archivo extraído que muestra el
 * visor ([extraido]). La caché se limpia al iniciar la app y al cerrar el ZIP (volver al inicio o abrir otro
 * archivo que no salga de él); nunca mientras el visor muestra un archivo extraído. Nunca escribe en el ZIP
 * del usuario.
 */
class ExploradorZipViewModel(application: Application) : AndroidViewModel(application) {

    private val cache = CacheZip(application.cacheDir)
    private val resolver get() = getApplication<Application>().contentResolver

    private val _pila = MutableStateFlow<List<NivelZip>>(emptyList())

    /** Cadena de ZIP que se navega; el último es el que muestra el explorador. */
    val pila: StateFlow<List<NivelZip>> = _pila.asStateFlow()

    private val _extraido = MutableStateFlow<ArchivoExtraido?>(null)

    /** Archivo extraído que el visor muestra, o null. */
    val extraido: StateFlow<ArchivoExtraido?> = _extraido.asStateFlow()

    private val _extrayendo = MutableStateFlow<String?>(null)

    /** Nombre del archivo que se está extrayendo (para "Extrayendo…"), o null. */
    val extrayendo: StateFlow<String?> = _extrayendo.asStateFlow()

    private val _mensaje = MutableStateFlow<String?>(null)

    /** Texto pendiente para el Snackbar; llamar a [mensajeMostrado] al mostrarlo. */
    val mensaje: StateFlow<String?> = _mensaje.asStateFlow()

    private val _copiaPendiente = MutableStateFlow<CopiaPendiente?>(null)

    /** Copia que espera el destino del selector del sistema. */
    val copiaPendiente: StateFlow<CopiaPendiente?> = _copiaPendiente.asStateFlow()

    private var trabajoLimpieza: Job? = null
    private var trabajoExtraccion: Job? = null
    private var trabajoCopia: Job? = null
    private val trabajosIndice = HashMap<Uri, Job>()

    /** Nivel de los mensajes de guardado (preferencia "Información detallada"). */
    @Volatile
    var informacionDetallada: Boolean = false

    fun mensajeMostrado() {
        _mensaje.value = null
    }

    /** Al iniciar la app (savedInstanceState nulo): borra la caché en segundo plano. */
    fun limpiarAlIniciar() = lanzarLimpieza()

    /** Limpia la caché en IO, después de cualquier limpieza anterior. Las extracciones esperan a que termine. */
    private fun lanzarLimpieza() {
        val previa = trabajoLimpieza
        trabajoLimpieza = viewModelScope.launch(Dispatchers.IO) {
            previa?.join()
            cache.limpiar()
        }
    }

    /**
     * Cierra el ZIP: suelta la cadena y el archivo extraído, cancela la extracción en curso y, si había algo
     * abierto, limpia la caché. Se llama al volver al inicio o al abrir un archivo que no sale del ZIP, siempre
     * ANTES de mostrarlo: nunca mientras el visor muestra un archivo extraído.
     */
    fun cerrar() {
        val habia = _pila.value.isNotEmpty() || _extraido.value != null
        cancelarExtraccion()
        for (j in trabajosIndice.values) j.cancel()
        trabajosIndice.clear()
        _pila.value = emptyList()
        _extraido.value = null
        _copiaPendiente.value = null
        if (habia) lanzarLimpieza()
    }

    /**
     * El visor terminó de clasificar [uri] (con su [formato] y el [nombre] del proveedor). Si es un ZIP, lo
     * pone en la cadena: el mismo de arriba (se vuelve al explorador), el extraído (ZIP dentro de ZIP, nivel 1)
     * o uno nuevo (se cierra el anterior). Si no es un ZIP y no es el archivo extraído, se cierra el ZIP.
     */
    fun archivoMostrado(uri: Uri, formato: FormatoDocumento?, nombre: String?) {
        val ext = _extraido.value
        val pila = _pila.value
        val tope = pila.lastOrNull()
        if (formato == FormatoDocumento.ZIP) {
            when {
                tope?.uri == uri -> _extraido.value = null
                ext != null && ext.uri == uri && tope != null -> {
                    _extraido.value = null
                    _pila.value = pila + NivelZip(uri, ext.nombreVisible, tope.nivel + 1, contenedor = tope.nombre)
                    cargarIndice(uri)
                }
                else -> {
                    cerrar()
                    // Un file:// no informa nombre: se usa el último segmento de la ruta.
                    val visible = nombre ?: uri.takeIf { it.scheme == "file" }?.lastPathSegment ?: "archivo.zip"
                    _pila.value = listOf(NivelZip(uri, visible, 0, contenedor = null))
                    cargarIndice(uri)
                }
            }
        } else if (ext == null || ext.uri != uri) {
            cerrar()
        }
    }

    /**
     * Nombre que debe usar el visor para un file:// (el sistema no informa nombre en ese caso): el que tenía
     * dentro del ZIP si salió de uno; si no, el último segmento de la ruta. Null para content:// (lo da el sistema).
     */
    fun nombrePara(uri: Uri): String? {
        if (uri.scheme != "file") return null
        _extraido.value?.let { if (it.uri == uri) return it.nombreVisible }
        _pila.value.lastOrNull { it.uri == uri }?.let { return it.nombre }
        // Un archivo de la caché sin registro (por ejemplo, tras recrear el proceso) no muestra su nombre interno.
        val carpetaCache = File(getApplication<Application>().cacheDir, CacheZip.NOMBRE_CARPETA).absolutePath
        if ((uri.path ?: return null).startsWith(carpetaCache)) return null
        return uri.lastPathSegment
    }

    private fun cargarIndice(uri: Uri) {
        trabajosIndice.remove(uri)?.cancel()
        val r = resolver
        trabajosIndice[uri] = viewModelScope.launch {
            val indice: IndiceExplorador = try {
                withContext(Dispatchers.IO) {
                    val entrada = r.openInputStream(uri)
                    if (entrada == null) {
                        IndiceExplorador.Error("No se pudo abrir el ZIP.")
                    } else {
                        when (val i = entrada.use { leerIndiceZip(it) }) {
                            is ResultadoIndice.Exito -> IndiceExplorador.Listo(i.entradas, i.total, i.avisos)
                            is ResultadoIndice.Error -> IndiceExplorador.Error(i.detalle)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                IndiceExplorador.Error("No se pudo leer el índice del ZIP.")
            }
            if (isActive) actualizar(uri) { it.copy(indice = indice) }
        }
    }

    private fun actualizar(uri: Uri, cambio: (NivelZip) -> NivelZip) {
        _pila.value = _pila.value.map { if (it.uri == uri) cambio(it) else it }
    }

    /** Muestra la carpeta [ruta] del ZIP de arriba (entrar a una carpeta o tocar una miga). */
    fun irA(ruta: String) {
        val tope = _pila.value.lastOrNull() ?: return
        actualizar(tope.uri) { it.copy(ruta = normalizarRutaZip(ruta)) }
    }

    /** Sube un nivel de carpeta. Devuelve false si ya estaba en la raíz (no hace nada). */
    fun subir(): Boolean {
        val tope = _pila.value.lastOrNull() ?: return false
        if (tope.ruta.isEmpty()) return false
        actualizar(tope.uri) { it.copy(ruta = rutaPadre(tope.ruta)) }
        return true
    }

    /**
     * Vuelve al explorador desde el archivo extraído (o desde la raíz de un ZIP de nivel 1). Devuelve el ZIP
     * que hay que volver a mostrar, en la carpeta en que estaba, o null si no hay a dónde volver.
     */
    fun volverAlZip(): NivelZip? {
        if (_extraido.value != null) {
            _extraido.value = null
            return _pila.value.lastOrNull()
        }
        val pila = _pila.value
        if (pila.size > 1) {
            _pila.value = pila.dropLast(1)
            return _pila.value.last()
        }
        return null
    }

    /** true si hay a dónde volver con [volverAlZip] desde la raíz del ZIP mostrado. */
    fun hayZipAnterior(): Boolean = _extraido.value != null || _pila.value.size > 1

    /**
     * Extrae [entrada] del ZIP de arriba fuera del hilo principal y, si sale bien, la entrega a [alAbrir] con
     * su uri y su nombre visible. Si falla, publica el motivo de [CacheZip].
     */
    fun abrirEntrada(entrada: EntradaZip, alAbrir: (Uri, String) -> Unit) {
        extraer(entrada) { e ->
            _extraido.value = e
            alAbrir(e.uri, e.nombreVisible)
        }
    }

    /** Extrae [entrada] (si hace falta) y deja lista la copia para que la interfaz pida el destino. */
    fun pedirCopiaDeEntrada(entrada: EntradaZip) {
        extraer(entrada) { e -> _copiaPendiente.value = CopiaPendiente(e.archivo, e.nombreVisible, mimeCopia(e.formato), e.uriZip) }
    }

    /** Deja lista la copia del archivo extraído que muestra el visor. */
    fun pedirCopiaDelExtraido() {
        val e = _extraido.value ?: return
        _copiaPendiente.value = CopiaPendiente(e.archivo, e.nombreVisible, mimeCopia(e.formato), e.uriZip)
    }

    private fun mimeCopia(formato: FormatoDocumento?): String = formato?.let(::mimeDe) ?: "application/octet-stream"

    private fun extraer(entrada: EntradaZip, alTerminar: (ArchivoExtraido) -> Unit) {
        val tope = _pila.value.lastOrNull() ?: return
        trabajoExtraccion?.cancel()
        _extrayendo.value = nombreVisibleDe(entrada.nombre)
        val limpieza = trabajoLimpieza
        val r = resolver
        trabajoExtraccion = viewModelScope.launch {
            val resultado = try {
                withContext(Dispatchers.IO) {
                    limpieza?.join()
                    cache.extraer(r, tope.uri, entrada, tope.nivel)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                ResultadoCache.Error("No se pudo extraer el archivo.")
            }
            if (!isActive) return@launch
            _extrayendo.value = null
            when (resultado) {
                is ResultadoCache.Exito -> alTerminar(
                    ArchivoExtraido(
                        uri = Uri.fromFile(resultado.archivo),
                        archivo = resultado.archivo,
                        nombreVisible = resultado.nombreVisible,
                        nombreZip = tope.nombre,
                        uriZip = tope.uri,
                        formato = resultado.formato,
                    ),
                )
                is ResultadoCache.Error -> _mensaje.value = resultado.motivo
            }
        }
    }

    /**
     * Cancela la extracción en curso: su resultado se descarta. Si el archivo ya se había escrito, queda en la
     * caché hasta la próxima limpieza.
     */
    fun cancelarExtraccion() {
        trabajoExtraccion?.cancel()
        trabajoExtraccion = null
        _extrayendo.value = null
    }

    /** La interfaz ya lanzó el selector para la copia pendiente. */
    fun copiaLanzada() {
        _copiaPendiente.value = _copiaPendiente.value?.copy(lanzada = true)
    }

    /** El usuario canceló el selector. */
    fun cancelarCopia() {
        _copiaPendiente.value = null
    }

    /** Copia el archivo pendiente a [destino] (elegido con el selector) en IO, con [guardarCopiaDeCache]. */
    fun guardarCopia(destino: Uri) {
        val p = _copiaPendiente.value
        _copiaPendiente.value = null
        val r = resolver
        if (p == null) {
            _mensaje.value = "No hay archivo para copiar"
            viewModelScope.launch(Dispatchers.IO) { borrarDestinoSaf(r, destino) }
            return
        }
        if (trabajoCopia?.isActive == true) {
            _mensaje.value = "Ya hay un guardado en curso"
            viewModelScope.launch(Dispatchers.IO) { borrarDestinoSaf(r, destino) }
            return
        }
        trabajoCopia = viewModelScope.launch {
            val texto = withContext(Dispatchers.IO) {
                when (val res = guardarCopiaDeCache(cache, r, p.archivo, p.uriZip, destino)) {
                    is ResultadoCopiaZip.Exito -> {
                        val nombre = MetadatosArchivo.consultar(r, destino).nombre ?: p.nombre
                        TextosAyuda.mensajeGuardado(nombre, null, informacionDetallada).texto
                    }
                    ResultadoCopiaZip.DestinoEsOrigen -> "No se puede sobrescribir el ZIP original"
                    is ResultadoCopiaZip.Error -> res.motivo
                }
            }
            _mensaje.value = texto
        }
    }
}
