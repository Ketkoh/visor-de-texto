package io.github.cake.visordetexto

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import io.github.cake.visordetexto.android.FuenteDescriptor
import io.github.cake.visordetexto.android.OrigenSinLecturaPorVentanasException
import io.github.cake.visordetexto.core.CacheLineas
import io.github.cake.visordetexto.core.IndiceLineas
import io.github.cake.visordetexto.core.LectorDeLineas
import io.github.cake.visordetexto.core.Linea
import io.github.cake.visordetexto.core.leerInicio
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Estado observable del visor (K-04b). Cada archivo abierto tiene su propio [sesionId]. */
data class EstadoVisor(
    /** 0 = todavía no se abrió nada. Aumenta con cada llamada a abrirArchivo. */
    val sesionId: Int = 0,
    val cargando: Boolean = false,
    val error: Boolean = false,
    val vacio: Boolean = false,
    /** Líneas cuyo inicio ya se encontró; es la cantidad de filas de la lista. */
    val lineasConocidas: Long = 0L,
    /** Bytes recorridos por el índice / tamaño, entre 0 y 1. */
    val progreso: Float = 0f,
    val indexadoCompleto: Boolean = false,
    val totalLineas: Long? = null,
    /** El origen no admite lectura por ventanas: solo se muestra [textoInicio]. */
    val sinLecturaPorVentanas: Boolean = false,
    val textoInicio: String? = null,
) {
    /** true si corresponde mostrar la lista de líneas y el campo "Ir a línea". */
    val mostrandoLineas: Boolean
        get() = sesionId > 0 && !cargando && !error && !vacio && !sinLecturaPorVentanas
}

/** Resultado de pedir un salto a una línea. */
sealed interface ResultadoSalto {
    /** Desplazar la lista hasta la fila [indice] (desde 0). */
    data class Desplazar(val indice: Int) : ResultadoSalto

    /** No se puede saltar; mostrar [texto]. */
    data class Mensaje(val texto: String) : ResultadoSalto
}

/**
 * Abre un archivo, construye su índice en segundo plano y atiende las lecturas de las filas.
 * Sobrevive a la rotación (ViewModel). Solo lee; nunca escribe el archivo.
 *
 * Reglas de ciclo de vida:
 * - abrirArchivo cancela el índice anterior y cierra su descriptor DESPUÉS de que la construcción
 *   se detenga (nunca se cierra el descriptor bajo un índice que sigue leyendo).
 * - onCleared hace lo mismo con el archivo vigente.
 */
class VisorViewModel(application: Application) : AndroidViewModel(application) {

    private class Sesion(
        val id: Int,
        val fuente: FuenteDescriptor,
        val indice: IndiceLineas,
        val cache: CacheLineas,
    )

    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cerrojo = Any()

    // Protegidos por [cerrojo] (escritura); [sesion] también se lee sin cerrojo desde las filas.
    private var generacion = 0
    private var trabajoActual: Job? = null
    @Volatile
    private var sesion: Sesion? = null

    private val _estado = MutableStateFlow(EstadoVisor())
    val estado: StateFlow<EstadoVisor> = _estado.asStateFlow()

    /** Abre [uri] reemplazando el archivo anterior. Una URI nula se informa como error. */
    fun abrirArchivo(uri: Uri?) {
        val (previo, previa) = synchronized(cerrojo) {
            generacion += 1
            val id = generacion
            val anterior = Pair(trabajoActual, sesion)
            sesion = null
            if (uri == null) {
                trabajoActual = null
                _estado.value = EstadoVisor(sesionId = id, error = true)
            } else {
                _estado.value = EstadoVisor(sesionId = id, cargando = true)
                trabajoActual = alcance.launch { procesar(uri, id) }
            }
            anterior
        }
        liberar(previo, previa)
    }

    /** Línea [numero] (desde 1) de la sesión [idSesion]; null si no existe, cambió el archivo o falló. */
    fun obtenerLinea(idSesion: Int, numero: Long): Linea? {
        val actual = sesion ?: return null
        if (actual.id != idSesion) return null
        return try {
            actual.cache.linea(numero)
        } catch (e: Exception) {
            null // descriptor cerrado por un reemplazo, o error de lectura: la fila queda vacía
        }
    }

    /**
     * Línea [numero] de la sesión [idSesion] solo si ya está en la caché; nunca lee del archivo.
     * Sirve para componer una fila con su texto real desde el primer cuadro (misma altura que
     * tendrá después), sin pasar por una fila vacía de una sola línea.
     */
    fun lineaEnCache(idSesion: Int, numero: Long): Linea? {
        val actual = sesion ?: return null
        if (actual.id != idSesion) return null
        return try {
            actual.cache.lineaSiEstaEnCache(numero)
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Trae a la caché los bloques que rodean a [numero] (como máximo 3). Bloquea: llamar fuera del
     * hilo principal, y esperar su fin antes de desplazar la lista.
     */
    fun prepararSalto(idSesion: Int, numero: Long) {
        val actual = sesion ?: return
        if (actual.id != idSesion) return
        try {
            actual.cache.precargar(numero)
        } catch (e: Exception) {
            // Sin precarga el salto igual funciona: las filas piden su línea una a una.
        }
    }

    /** Decide qué hacer con el texto del campo "Ir a línea" según el estado actual. */
    fun resolverSalto(entrada: String): ResultadoSalto {
        val e = _estado.value
        val n = entrada.trim().toLongOrNull()
        if (n == null || n < 1L) return ResultadoSalto.Mensaje("Número de línea no válido (entero desde 1)")
        if (n <= e.lineasConocidas) {
            return ResultadoSalto.Desplazar((n - 1L).coerceAtMost((Int.MAX_VALUE - 1).toLong()).toInt())
        }
        return if (e.indexadoCompleto) {
            ResultadoSalto.Mensaje("El archivo tiene ${formatearNumero(e.totalLineas ?: e.lineasConocidas)} líneas")
        } else {
            ResultadoSalto.Mensaje("Aún disponible hasta la línea ${formatearNumero(e.lineasConocidas)}")
        }
    }

    override fun onCleared() {
        val (previo, previa) = synchronized(cerrojo) {
            generacion += 1
            val anterior = Pair(trabajoActual, sesion)
            trabajoActual = null
            sesion = null
            anterior
        }
        liberar(previo, previa)
        alcance.cancel()
    }

    /** Cancela [trabajo] y cierra el descriptor de [previa] cuando el trabajo ya terminó. */
    private fun liberar(trabajo: Job?, previa: Sesion?) {
        trabajo?.cancel()
        if (previa != null) {
            if (trabajo != null) {
                trabajo.invokeOnCompletion { previa.fuente.close() }
            } else {
                previa.fuente.close()
            }
        }
    }

    /** Cuerpo del trabajo de apertura e indexado. Bloquea; corre en Dispatchers.IO. */
    private fun CoroutineScope.procesar(uri: Uri, id: Int) {
        val resolver = getApplication<Application>().contentResolver
        val fuente = try {
            FuenteDescriptor.abrir(resolver, uri)
        } catch (e: OrigenSinLecturaPorVentanasException) {
            mostrarRespaldo(uri, id)
            return
        } catch (e: Exception) {
            fallar(id)
            return
        }

        val indice = IndiceLineas(fuente)
        val nueva = Sesion(id, fuente, indice, CacheLineas(LectorDeLineas(fuente, indice)))
        val publicada = synchronized(cerrojo) {
            if (generacion == id) {
                sesion = nueva
                true
            } else {
                false
            }
        }
        if (!publicada) { // otro archivo reemplazó a este mientras se abría
            fuente.close()
            return
        }
        _estado.update { if (it.sesionId == id) it.copy(cargando = false) else it }

        try {
            indice.construir(
                cancelado = { !isActive },
                progreso = { bytes -> publicarProgreso(id, indice, fuente.tamano, bytes) },
            )
        } catch (e: Exception) {
            if (isActive) fallar(id) // si se canceló, el cierre es normal y no es un error
            return
        }
        if (!isActive || !indice.completo) return
        val total = indice.totalLineas
        _estado.update {
            if (it.sesionId == id) {
                it.copy(
                    lineasConocidas = indice.lineasConocidas,
                    progreso = 1f,
                    indexadoCompleto = true,
                    totalLineas = total,
                    vacio = total == 0L,
                )
            } else {
                it
            }
        }
    }

    private fun publicarProgreso(id: Int, indice: IndiceLineas, tamano: Long, bytes: Long) {
        val fraccion = if (tamano > 0L) (bytes.toDouble() / tamano.toDouble()).toFloat().coerceIn(0f, 1f) else 1f
        val conocidas = indice.lineasConocidas
        _estado.update {
            if (it.sesionId == id && !it.error) it.copy(lineasConocidas = conocidas, progreso = fraccion) else it
        }
    }

    /** Respaldo de K-02: los primeros 8 KiB con leerInicio y un aviso en la interfaz. */
    private fun mostrarRespaldo(uri: Uri, id: Int) {
        val texto: String? = try {
            getApplication<Application>().contentResolver.openInputStream(uri)?.use { leerInicio(it).texto }
        } catch (e: Exception) {
            null
        }
        if (texto == null) {
            fallar(id)
            return
        }
        _estado.update {
            if (it.sesionId == id) {
                it.copy(cargando = false, sinLecturaPorVentanas = true, textoInicio = texto)
            } else {
                it
            }
        }
    }

    private fun fallar(id: Int) {
        _estado.update { if (it.sesionId == id) it.copy(cargando = false, error = true) else it }
    }
}

/** Separador de miles al estilo español: 10000000 -> "10.000.000". */
internal fun formatearNumero(n: Long): String =
    java.text.NumberFormat.getIntegerInstance(java.util.Locale.forLanguageTag("es")).format(n)