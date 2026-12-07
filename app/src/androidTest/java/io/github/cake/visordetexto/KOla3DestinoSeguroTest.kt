package io.github.cake.visordetexto

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.cake.visordetexto.android.DestinoEsOrigenException
import io.github.cake.visordetexto.android.abrirSalidaSegura
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** K-ola3 ronda 2: la salida segura rechaza el origen aunque llegue con otra URI (mismo inodo). */
@RunWith(AndroidJUnit4::class)
class KOla3DestinoSeguroTest {

    private val contexto = InstrumentationRegistry.getInstrumentation().targetContext
    private val resolver = contexto.contentResolver

    private fun carpeta(): File =
        File(contexto.cacheDir, "k_ola3_" + System.nanoTime()).also { File(it, "sub").mkdirs() }

    @Test
    fun K16c_dosUriDistintasDelMismoArchivoSeRechazanSinTruncar() {
        val dir = carpeta()
        val original = File(dir, "a.txt").apply { writeText("contenido original") }
        val uriOrigen = Uri.fromFile(original)
        val uriRodeo = Uri.fromFile(File(dir, "sub/../a.txt")) // otra URI en texto, mismo archivo
        assertEquals(false, uriOrigen.toString() == uriRodeo.toString())
        try {
            abrirSalidaSegura(resolver, uriOrigen, uriRodeo)
            fail("debía rechazar el origen")
        } catch (e: DestinoEsOrigenException) {
            // esperado
        }
        assertEquals("contenido original", original.readText())
    }

    @Test
    fun K16c_urisIgualesEnTextoSeRechazan() {
        val dir = carpeta()
        val uri = Uri.fromFile(File(dir, "a.txt").apply { writeText("x") })
        try {
            abrirSalidaSegura(resolver, uri, uri)
            fail("debía rechazar")
        } catch (e: DestinoEsOrigenException) {
            // esperado
        }
    }

    @Test
    fun K16c_destinoDistintoSeTruncaYSeEscribe() {
        val dir = carpeta()
        val origen = File(dir, "a.txt").apply { writeText("origen") }
        val destino = File(dir, "b.txt").apply { writeText("contenido viejo muy largo") }
        abrirSalidaSegura(resolver, Uri.fromFile(origen), Uri.fromFile(destino))!!.use { it.write("nuevo".toByteArray()) }
        assertEquals("nuevo", destino.readText())
        assertEquals("origen", origen.readText())
    }
}
