package io.github.cake.visordetexto.android

import android.content.ContentResolver
import android.net.Uri
import android.os.ParcelFileDescriptor
import io.github.cake.visordetexto.core.FuenteBytes
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.concurrent.atomic.AtomicBoolean

/**
 * El descriptor de la URI no permite leer por ventanas: no informa su tamaño (por ejemplo, una
 * tubería) o no admite lecturas posicionales. Quien abre debe usar la lectura de respaldo (K-02).
 */
class OrigenSinLecturaPorVentanasException(causa: Throwable? = null) :
    IOException("origen sin lectura por ventanas", causa)

/**
 * [FuenteBytes] de solo lectura para una URI de contenido (K-04b).
 *
 * Abre el archivo con `contentResolver.openFileDescriptor(uri, "r")` y lee con
 * [FileChannel.read] posicional: no usa ni mueve ningún cursor compartido, así que el índice
 * (hilo de fondo) y las filas de la interfaz pueden leer a la vez. Nunca escribe.
 *
 * [close] es idempotente y cierra el descriptor. Una lectura que coincida con el cierre falla
 * con [IOException]; quien lee debe tratarlo como "archivo reemplazado".
 */
class FuenteDescriptor private constructor(
    private val flujo: ParcelFileDescriptor.AutoCloseInputStream,
    private val canal: FileChannel,
    override val tamano: Long,
) : FuenteBytes, AutoCloseable {

    private val cerrada = AtomicBoolean(false)

    override fun leer(desde: Long, destino: ByteArray, cantidad: Int): Int {
        require(desde >= 0L) { "desde debe ser >= 0" }
        require(cantidad >= 0 && cantidad <= destino.size) { "cantidad fuera de rango" }
        if (cerrada.get()) throw IOException("la fuente está cerrada")
        if (desde >= tamano || cantidad == 0) return 0
        val buffer = ByteBuffer.wrap(destino, 0, cantidad)
        var posicion = desde
        var total = 0
        while (buffer.hasRemaining()) {
            val n = canal.read(buffer, posicion)
            if (n <= 0) break
            total += n
            posicion += n
        }
        return total
    }

    override fun close() {
        if (cerrada.compareAndSet(false, true)) {
            // Cerrar el flujo cierra también el canal y el ParcelFileDescriptor, una sola vez.
            runCatching { canal.close() }
            runCatching { flujo.close() }
        }
    }

    companion object {
        /**
         * @throws OrigenSinLecturaPorVentanasException si el descriptor no informa tamaño o no
         *   admite lectura posicional.
         * @throws IOException (u otra excepción) si la URI no se puede abrir.
         */
        fun abrir(resolver: ContentResolver, uri: Uri): FuenteDescriptor {
            val descriptor = resolver.openFileDescriptor(uri, "r")
                ?: throw IOException("No se obtuvo el descriptor del archivo")
            val tamano = descriptor.statSize // -1 si no es un archivo regular (tubería, socket…)
            if (tamano < 0L) {
                descriptor.close()
                throw OrigenSinLecturaPorVentanasException()
            }
            val flujo = ParcelFileDescriptor.AutoCloseInputStream(descriptor)
            try {
                val canal = flujo.channel
                if (tamano > 0L) {
                    // Sonda: una lectura posicional de 1 byte en el desplazamiento 0.
                    val leidos = try {
                        canal.read(ByteBuffer.allocate(1), 0L)
                    } catch (e: IOException) {
                        throw OrigenSinLecturaPorVentanasException(e)
                    }
                    if (leidos < 1) throw OrigenSinLecturaPorVentanasException()
                }
                return FuenteDescriptor(flujo, canal, tamano)
            } catch (e: Throwable) {
                runCatching { flujo.close() }
                throw e
            }
        }
    }
}