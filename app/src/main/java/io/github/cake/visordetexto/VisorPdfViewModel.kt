package io.github.cake.visordetexto

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.cake.visordetexto.android.ExcepcionPdf
import io.github.cake.visordetexto.android.RenderizadorPdf
import io.github.cake.visordetexto.android.ResultadoPdf
import io.github.cake.visordetexto.core.pdf.CacheLru
import io.github.cake.visordetexto.core.pdf.ErrorPdf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Estado del visor de PDF (K-13). */
sealed class EstadoPdf {
    data object Cargando : EstadoPdf()
    data class Error(val error: ErrorPdf) : EstadoPdf()
    data class Listo(val paginas: Int) : EstadoPdf()
}

/**
 * Abre un PDF desde un [Uri] y entrega páginas ya dibujadas bajo demanda (K-13).
 *
 * Guarda como máximo [MAX_BITMAPS] bitmaps en una [CacheLru]. Un bitmap desalojado no se recicla
 * mientras la pantalla siga viva (la interfaz aún podría estar dibujándolo); se recicla al cerrar o
 * abrir otro documento. Todo se libera en [onCleared]. Los errores pasan al estado, nunca cierran la app.
 */
class VisorPdfViewModel(application: Application) : AndroidViewModel(application) {

    private val _estado = MutableStateFlow<EstadoPdf>(EstadoPdf.Cargando)
    val estado: StateFlow<EstadoPdf> = _estado.asStateFlow()

    private var trabajo: Job? = null
    @Volatile
    private var renderizador: RenderizadorPdf? = null

    @Volatile
    private var reciclando = false
    private val cache = CacheLru<Pair<Int, Int>, Bitmap>(MAX_BITMAPS).also { c ->
        c.alDesalojar = { if (reciclando && !it.isRecycled) it.recycle() }
    }

    /** Abre [uri]. Cancela el trabajo anterior y libera el documento previo. */
    fun abrir(uri: Uri) {
        trabajo?.cancel()
        liberarTodo()
        _estado.value = EstadoPdf.Cargando
        trabajo = viewModelScope.launch {
            try {
                // NonCancellable: si la cancelación llega al volver, el descriptor no se pierde.
                val pfd = withContext(Dispatchers.IO + NonCancellable) {
                    getApplication<Application>().contentResolver.openFileDescriptor(uri, "r")
                }
                if (pfd == null) {
                    _estado.value = EstadoPdf.Error(ErrorPdf.DANADO)
                    return@launch
                }
                if (!isActive) {
                    runCatching { pfd.close() }
                    throw CancellationException("Cancelado tras abrir el descriptor")
                }
                when (val r = RenderizadorPdf.abrir(pfd)) {
                    is ResultadoPdf.Fallo -> _estado.value = EstadoPdf.Error(r.error)
                    is ResultadoPdf.Exito -> {
                        renderizador = r.renderizador
                        _estado.value = EstadoPdf.Listo(r.renderizador.paginas)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SecurityException) {
                _estado.value = EstadoPdf.Error(ErrorPdf.CIFRADO)
            } catch (e: Exception) {
                _estado.value = EstadoPdf.Error(ErrorPdf.DANADO)
            }
        }
    }

    /** K-44: cancela la apertura en curso y libera el documento y los bitmaps (al cambiar a otra vista). */
    fun cerrar() {
        trabajo?.cancel()
        liberarTodo()
    }
    /** Devuelve la página [indice] a [anchoPx], de la caché o dibujándola. Null si falla (el estado pasa a error). */
    suspend fun pagina(indice: Int, anchoPx: Int): Bitmap? {
        val clave = indice to anchoPx
        cache.obtener(clave)?.let { if (!it.isRecycled) return it }
        val r = renderizador ?: return null
        return try {
            val bmp = r.renderizar(indice, anchoPx)
            if (renderizador === r) cache.poner(clave, bmp) else bmp.recycle()
            bmp
        } catch (e: ExcepcionPdf) {
            if (renderizador === r) _estado.value = EstadoPdf.Error(e.error)
            null
        } catch (e: IndexOutOfBoundsException) {
            null
        }
    }

    private fun liberarTodo() {
        val r = renderizador
        renderizador = null
        reciclando = true
        cache.limpiar()
        reciclando = false
        r?.close()
    }

    override fun onCleared() {
        trabajo?.cancel()
        liberarTodo()
        super.onCleared()
    }

    private companion object {
        const val MAX_BITMAPS = 6
    }
}
