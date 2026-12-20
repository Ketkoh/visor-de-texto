package io.github.cake.visordetexto.core

import org.junit.Assert.assertEquals
import org.junit.Test

/** K-ola6 (ronda 2): solo se abren content:// de otras apps; file:// y URIs propias se rechazan. */
class KOla6EntradaExternaTest {

    private val paquete = "io.github.cake.visordetexto"
    private val view = "android.intent.action.VIEW"
    private val send = "android.intent.action.SEND"

    private fun vista(uri: String?) = evaluarEntradaExterna(DatosIntentEntrada(view, uri, null), paquete)
    private fun envio(stream: String?, clip: String? = null) =
        evaluarEntradaExterna(DatosIntentEntrada(send, null, stream, clip), paquete)

    @Test
    fun KOla6_fileRechazadoPorViewYPorSend() {
        val rechazo = EntradaExterna.Rechazada(MENSAJE_FILE_RECHAZADO)
        assertEquals(rechazo, vista("file:///data/data/$paquete/files/secreto.txt"))
        assertEquals(rechazo, vista("  FILE:///sdcard/Download/a.txt"))
        assertEquals(rechazo, vista("File:/data/user/0/$paquete/cache/x.zip"))
        assertEquals(rechazo, envio("file:///data/data/$paquete/shared_prefs/p.xml"))
        // EXTRA_STREAM manda aunque haya un clip content://.
        assertEquals(rechazo, envio("file:///x", clip = "content://otra.app/doc/1"))
        assertEquals(
            "Por reducción de riesgo no se abren archivos enviados como file://. Ábrelo con el botón Abrir archivo.",
            MENSAJE_FILE_RECHAZADO,
        )
    }

    @Test
    fun KOla6_contentDeOtraAppAceptado() {
        val uri = "content://com.android.externalstorage.documents/document/primary%3ADownload%2Fa.txt"
        assertEquals(EntradaExterna.Aceptada(uri), vista(uri))
        assertEquals(EntradaExterna.Aceptada("content://com.whatsapp.provider.media/item/4"), envio("content://com.whatsapp.provider.media/item/4"))
        assertEquals(EntradaExterna.Aceptada("content://otra.app/x"), envio(null, clip = "content://otra.app/x"))
        assertEquals(EntradaExterna.Aceptada("CONTENT://Otra.App/x"), vista("CONTENT://Otra.App/x"))
    }

    @Test
    fun KOla6_autoridadPropiaRechazada() {
        val rechazo = EntradaExterna.Rechazada(MENSAJE_URI_EXTERNA_RECHAZADA)
        assertEquals(rechazo, vista("content://$paquete/x"))
        assertEquals(rechazo, vista("content://$paquete.fileprovider/root/files/secreto.txt"))
        assertEquals(rechazo, vista("content://IO.GITHUB.CAKE.VISORDETEXTO.algo/x"))
        // Con prefijo de usuario ("10@autoridad") se mira la autoridad real.
        assertEquals(rechazo, vista("content://10@$paquete.provider/x"))
        assertEquals(rechazo, envio("content://$paquete.provider/x"))
    }

    @Test
    fun KOla6_otrosEsquemasYFormasRarasRechazados() {
        val rechazo = EntradaExterna.Rechazada(MENSAJE_URI_EXTERNA_RECHAZADA)
        for (u in listOf("https://ejemplo.org/a.txt", "/data/data/$paquete/files/a", "content:/sin/autoridad", "content:///x", "javascript:x")) {
            assertEquals(u, rechazo, vista(u))
        }
    }

    @Test
    fun KOla6_sinUriOAccionAjenaNoHaceNada() {
        assertEquals(EntradaExterna.Ninguna, vista(null))
        assertEquals(EntradaExterna.Ninguna, envio("   "))
        assertEquals(
            EntradaExterna.Ninguna,
            evaluarEntradaExterna(DatosIntentEntrada("android.intent.action.MAIN", "file:///x", null), paquete),
        )
    }
}
