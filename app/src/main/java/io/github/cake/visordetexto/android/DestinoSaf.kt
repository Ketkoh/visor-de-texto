package io.github.cake.visordetexto.android

import android.app.Activity
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.system.Os
import android.provider.DocumentsContract
import androidx.activity.result.contract.ActivityResultContract
import java.io.FileOutputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.OutputStream

/**
 * Como `CreateDocument`, pero el tipo MIME se elige en cada uso: la entrada es (MIME, nombre sugerido).
 * Así un solo selector sirve para todos los formatos de la copia sin metadatos. Siempre abre el
 * selector del sistema (SAF): la app no escribe en ninguna ruta por su cuenta.
 */
class CrearDocumentoConMime : ActivityResultContract<Pair<String, String>, Uri?>() {
    override fun createIntent(context: Context, input: Pair<String, String>): Intent =
        Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType(input.first)
            .putExtra(Intent.EXTRA_TITLE, input.second)

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        if (resultCode == Activity.RESULT_OK) intent?.data else null
}

/** true si [destino] y [origen] son el mismo archivo: el original nunca se escribe. */
fun esElOrigen(destino: Uri, origen: Uri): Boolean =
    destino == origen || destino.toString() == origen.toString()

/** Borra el archivo de destino a medias, si el proveedor lo permite; si no, se ignora. */
fun borrarDestinoSaf(resolver: ContentResolver, destino: Uri) {
    try {
        DocumentsContract.deleteDocument(resolver, destino)
    } catch (e: Exception) {
        // Sin permiso o sin soporte: el archivo queda como esté.
    }
}

/**
 * Compara por identidad (st_dev, st_ino) si [a] y [b] son el mismo archivo. Abre ambas URI SOLO en modo
 * "r" (nunca escribe) y cierra todo lo que abre. Devuelve null si no se puede comprobar (proveedor sin
 * descriptores, sin fstat o con error); quien llama debe tratar null como "no se sabe" y no borrar nada.
 * Es reducción de riesgo, no garantía.
 */
fun mismoArchivo(resolver: ContentResolver, a: Uri, b: Uri): Boolean? {
    var pfdA: ParcelFileDescriptor? = null
    var pfdB: ParcelFileDescriptor? = null
    return try {
        pfdA = resolver.openFileDescriptor(a, "r")
        pfdB = resolver.openFileDescriptor(b, "r")
        if (pfdA == null || pfdB == null) {
            null
        } else {
            val x = Os.fstat(pfdA.fileDescriptor)
            val y = Os.fstat(pfdB.fileDescriptor)
            x.st_dev == y.st_dev && x.st_ino == y.st_ino
        }
    } catch (e: Exception) {
        null
    } finally {
        cerrarSilencio(pfdA)
        cerrarSilencio(pfdB)
    }
}

/** El destino es el archivo original: se rechaza sin tocar nada (y sin borrar el destino). */
class DestinoEsOrigenException : IOException("No se puede sobrescribir el archivo original")

/**
 * Abre el flujo de escritura de [destino] garantizando, en lo posible, que no sea el archivo [origen].
 * Es el ÚNICO punto por el que la app abre salidas de guardado.
 *
 *  1. Si las URI son iguales en texto, lanza [DestinoEsOrigenException].
 *  2. Abre [destino] con "rw" y [origen] con "r" y compara (st_dev, st_ino) con fstat: si coinciden (el
 *     mismo archivo llegó por dos proveedores distintos), lanza [DestinoEsOrigenException] SIN truncar.
 *  3. Si no coinciden, trunca el destino a 0 y devuelve un flujo sobre ese descriptor.
 *  4. Si el proveedor no admite "rw" o fstat falla, vuelve a la comparación de texto y a
 *     `openOutputStream(destino, "w")`. Es reducción de riesgo, no garantía: en ese caso dos URI distintas
 *     del mismo archivo no se detectan.
 *
 * Devuelve null si el proveedor no entrega ninguna salida. No borra nada: eso lo decide quien llama.
 */
fun abrirSalidaSegura(resolver: ContentResolver, origen: Uri, destino: Uri): OutputStream? {
    if (esElOrigen(destino, origen)) throw DestinoEsOrigenException()
    var pfdDestino: ParcelFileDescriptor? = null
    var pfdOrigen: ParcelFileDescriptor? = null
    try {
        pfdDestino = resolver.openFileDescriptor(destino, "rw")
        pfdOrigen = resolver.openFileDescriptor(origen, "r")
        if (pfdDestino != null && pfdOrigen != null) {
            val d = Os.fstat(pfdDestino.fileDescriptor)
            val o = Os.fstat(pfdOrigen.fileDescriptor)
            if (d.st_dev == o.st_dev && d.st_ino == o.st_ino) throw DestinoEsOrigenException()
            pfdOrigen.close()
            val flujo = FileOutputStream(pfdDestino.fileDescriptor)
            flujo.channel.truncate(0)
            val dueno = pfdDestino
            return object : FilterOutputStream(flujo) {
                override fun write(b: ByteArray, off: Int, len: Int) {
                    out.write(b, off, len)
                }

                override fun close() {
                    try {
                        super.close()
                    } finally {
                        dueno.close()
                    }
                }
            }
        }
    } catch (e: DestinoEsOrigenException) {
        cerrarSilencio(pfdDestino)
        cerrarSilencio(pfdOrigen)
        throw e
    } catch (e: Exception) {
        // Proveedor sin "rw" o sin fstat: se sigue con la comparación de texto ya hecha.
    }
    cerrarSilencio(pfdDestino)
    cerrarSilencio(pfdOrigen)
    return resolver.openOutputStream(destino, "w")
}

private fun cerrarSilencio(pfd: ParcelFileDescriptor?) {
    try {
        pfd?.close()
    } catch (e: IOException) {
        // Ya cerrado.
    }
}