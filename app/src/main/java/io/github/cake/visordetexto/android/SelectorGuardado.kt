package io.github.cake.visordetexto.android

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import androidx.activity.result.contract.ActivityResultContract

/** Pedido al selector de guardado: tipo MIME del archivo nuevo y nombre sugerido. */
data class SolicitudGuardado(val mime: String, val nombre: String)

/**
 * K-ola5: selector del sistema para crear un archivo nuevo (ACTION_CREATE_DOCUMENT) con el tipo MIME
 * elegido en cada uso. Abre en la carpeta del último destino guardado. La app nunca escribe en una
 * ruta por su cuenta: siempre pasa por el selector (SAF).
 *
 * En API 26 o superior pasa [DocumentsContract.EXTRA_INITIAL_URI] con [carpetaInicial]; si no hay
 * destino previo, si la API es menor o si algo falla, se omite y el selector abre donde decida el
 * sistema. No pide permisos: el acceso al destino lo concede el propio selector.
 */
class CrearDocumentoEnCarpeta(
    private val carpetaInicial: () -> Uri?,
) : ActivityResultContract<SolicitudGuardado, Uri?>() {

    override fun createIntent(context: Context, input: SolicitudGuardado): Intent {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType(input.mime)
            .putExtra(Intent.EXTRA_TITLE, input.nombre)
        agregarCarpetaInicial(intent, carpetaInicial)
        return intent
    }

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        if (resultCode == Activity.RESULT_OK) intent?.data else null
}

/** Agrega EXTRA_INITIAL_URI si corresponde. Cualquier fallo se ignora. */
internal fun agregarCarpetaInicial(intent: Intent, carpetaInicial: () -> Uri?) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    try {
        val inicial = carpetaInicial() ?: return
        intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI, inicial)
    } catch (e: RuntimeException) {
        // Sin carpeta inicial: el selector abre donde decida el sistema.
    }
}
