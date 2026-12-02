package io.github.cake.visordetexto.android

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import io.github.cake.visordetexto.core.pdf.ErrorPdf
import io.github.cake.visordetexto.core.pdf.tamanoBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

/** Resultado de abrir un PDF: o un renderizador listo o un [ErrorPdf]. */
sealed class ResultadoPdf {
    class Exito(val renderizador: RenderizadorPdf) : ResultadoPdf()
    class Fallo(val error: ErrorPdf) : ResultadoPdf()
}

/** Error al dibujar una página; lleva el motivo ya clasificado. */
class ExcepcionPdf(val error: ErrorPdf, causa: Throwable? = null) : Exception(error.name, causa)

/**
 * Dibuja páginas de un PDF con [PdfRenderer] (K-13).
 *
 * PdfRenderer solo admite una página abierta a la vez, así que todo el acceso se serializa con un
 * [Mutex] y se ejecuta en un dispatcher de E/S. El descriptor lo entrega el llamador (viene de
 * `contentResolver.openFileDescriptor(uri, "r")`) y este objeto lo cierra en [close]. Nunca escribe
 * en el archivo original.
 */
class RenderizadorPdf private constructor(
    private val descriptor: ParcelFileDescriptor,
    private val renderer: PdfRenderer,
    private val dispatcher: CoroutineDispatcher,
) : AutoCloseable {

    private val mutex = Mutex()
    private val cerrado = AtomicBoolean(false)
    private val liberado = AtomicBoolean(false)

    /** Cantidad de páginas del documento. */
    val paginas: Int = renderer.pageCount

    /**
     * Dibuja la página [indice] escalada a [anchoPx] (con topes de lado y memoria) sobre fondo blanco.
     * El llamador es dueño del bitmap devuelto.
     *
     * @throws ExcepcionPdf si el documento está cerrado o la página no se pudo dibujar.
     * @throws IndexOutOfBoundsException si [indice] está fuera de rango.
     */
    suspend fun renderizar(indice: Int, anchoPx: Int): Bitmap {
        if (indice !in 0 until paginas) throw IndexOutOfBoundsException("Página $indice de $paginas")
        try {
            return withContext(dispatcher) { renderizarBloqueado(indice, anchoPx) }
        } finally {
            // Se comprueba DESPUÉS de soltar el cerrojo (ver close()).
            if (cerrado.get()) liberarSiLibre()
        }
    }

    private suspend fun renderizarBloqueado(indice: Int, anchoPx: Int): Bitmap =
        mutex.withLock {
                try {
                    if (cerrado.get()) throw ExcepcionPdf(ErrorPdf.DANADO)
                    renderer.openPage(indice).use { page ->
                        val (w, h) = tamanoBitmap(page.width, page.height, anchoPx)
                        // Se crea fuera del try que recicla: si falla aquí no hay nada que reciclar.
                        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        var listo = false
                        try {
                            // PdfRenderer dibuja con fondo transparente: se rellena de blanco antes.
                            bitmap.eraseColor(Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            listo = true
                        } finally {
                            if (!listo) bitmap.recycle()
                        }
                        bitmap
                    }
                } catch (e: ExcepcionPdf) {
                    throw e
                } catch (e: OutOfMemoryError) {
                    throw ExcepcionPdf(ErrorPdf.DANADO, e)
                } catch (e: SecurityException) {
                    throw ExcepcionPdf(ErrorPdf.CIFRADO, e)
                } catch (e: IllegalArgumentException) {
                    throw ExcepcionPdf(ErrorPdf.NO_BUSCABLE, e)
                } catch (e: IOException) {
                    throw ExcepcionPdf(ErrorPdf.DANADO, e)
                } catch (e: RuntimeException) {
                    throw ExcepcionPdf(ErrorPdf.DANADO, e)
                } finally {
                    if (cerrado.get()) liberar()
                }
        }

    /**
     * Idempotente. Si hay un dibujo en curso, la liberación la hace ese dibujo al terminar.
     *
     * Sin ventana: `cerrado` se fija ANTES de tryLock. Si tryLock falla, el dueño del cerrojo aún no
     * lo ha soltado, y como `renderizar` relee `cerrado` DESPUÉS de soltarlo (y vuelve a intentar
     * tryLock), verá true y liberará; si tryLock funciona, libera esta llamada.
     */
    override fun close() {
        cerrado.set(true)
        liberarSiLibre()
    }

    private fun liberarSiLibre() {
        if (mutex.tryLock()) {
            try {
                liberar()
            } finally {
                mutex.unlock()
            }
        }
    }

    private fun liberar() {
        if (!liberado.compareAndSet(false, true)) return
        try {
            renderer.close()
        } catch (_: Exception) {
        }
        try {
            descriptor.close()
        } catch (_: IOException) {
        }
    }

    companion object {
        /**
         * Abre el PDF. Toma posesión de [descriptor]: lo cierra si falla o cuando se cierre el
         * renderizador. Los errores se devuelven como [ResultadoPdf.Fallo], sin lanzar.
         */
        suspend fun abrir(
            descriptor: ParcelFileDescriptor,
            dispatcher: CoroutineDispatcher = Dispatchers.IO,
        ): ResultadoPdf {
            // NonCancellable: si la cancelación llega al volver, el resultado no se pierde y se cierra abajo.
            val resultado = withContext(dispatcher + NonCancellable) {
                try {
                    val renderer = PdfRenderer(descriptor)
                    ResultadoPdf.Exito(RenderizadorPdf(descriptor, renderer, dispatcher))
                } catch (e: Exception) {
                    runCatching { descriptor.close() }
                    ResultadoPdf.Fallo(
                        when (e) {
                            is SecurityException -> ErrorPdf.CIFRADO
                            is IllegalArgumentException -> ErrorPdf.NO_BUSCABLE
                            else -> ErrorPdf.DANADO
                        },
                    )
                }
            }
            try {
                currentCoroutineContext().ensureActive()
            } catch (e: CancellationException) {
                if (resultado is ResultadoPdf.Exito) resultado.renderizador.close()
                throw e
            }
            return resultado
        }
    }
}
