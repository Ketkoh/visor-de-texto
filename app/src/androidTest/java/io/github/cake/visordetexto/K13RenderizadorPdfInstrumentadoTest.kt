package io.github.cake.visordetexto

import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.cake.visordetexto.android.RenderizadorPdf
import io.github.cake.visordetexto.android.ResultadoPdf
import io.github.cake.visordetexto.core.pdf.ErrorPdf
import io.github.cake.visordetexto.core.pdf.tamanoBitmap
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class K13RenderizadorPdfInstrumentadoTest {

    private val cache get() = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir

    private fun generarPdf3Paginas(): File {
        val doc = PdfDocument()
        val pintura = Paint().apply { color = Color.BLACK; textSize = 48f }
        listOf("Primera pagina", "Segunda pagina", "Tercera pagina").forEachIndexed { i, texto ->
            val pagina = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, i + 1).create())
            pagina.canvas.drawText(texto, 50f, 200f, pintura)
            doc.finishPage(pagina)
        }
        val f = File(cache, "k13_prueba.pdf")
        f.outputStream().use { doc.writeTo(it) }
        doc.close()
        return f
    }

    private fun abrirArchivo(f: File) =
        runBlocking { RenderizadorPdf.abrir(ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)) }

    @Test
    fun K13_renderizador_tresPaginasTamanoYNoBlanco() = runBlocking {
        val r = (abrirArchivo(generarPdf3Paginas()) as ResultadoPdf.Exito).renderizador
        try {
            assertEquals(3, r.paginas)
            val (w, h) = tamanoBitmap(595, 842, 400)
            for (i in 0 until 3) {
                val bmp = r.renderizar(i, 400)
                assertEquals(w, bmp.width)
                assertEquals(h, bmp.height)
                val px = IntArray(bmp.width * bmp.height)
                bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
                assertTrue("La página $i quedó toda en blanco", px.any { it != Color.WHITE })
                assertEquals("El fondo debe ser blanco opaco", Color.WHITE, px[0])
            }
        } finally {
            r.close()
            r.close() // idempotente
        }
    }

    @Test
    fun K13_renderizador_bytesBasuraDaDanado() {
        val f = File(cache, "k13_basura.pdf")
        f.writeBytes(ByteArray(2048) { (it * 31).toByte() })
        val r = abrirArchivo(f)
        assertTrue(r is ResultadoPdf.Fallo)
        assertEquals(ErrorPdf.DANADO, (r as ResultadoPdf.Fallo).error)
    }
}
