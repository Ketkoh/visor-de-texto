package io.github.cake.visordetexto.android

import android.app.Activity
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.result.contract.ActivityResultContract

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
