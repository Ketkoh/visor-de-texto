package io.github.cake.visordetexto

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.cake.visordetexto.android.ResultadoGeneracionPdf
import io.github.cake.visordetexto.android.generarPdf
import io.github.cake.visordetexto.core.documento.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class K45GeneradorPdfInstrumentadoTest {

    private fun t(s: String, n: Boolean = false, c: Boolean = false, m: Boolean = false, e: String? = null) =
        Tramo(s, n, c, m, e)

    private fun documentoCompleto(): Documento {
        val bloques = mutableListOf<Bloque>()
        for (n in 1..6) bloques.add(Encabezado(n, listOf(t("Título nivel $n"))))
        bloques.add(Parrafo(listOf(t("Normal "), t("negrita ", n = true), t("cursiva ", c = true), t("mono ", m = true), t("enlace", e = "https://ejemplo.org"))))
        bloques.add(Lista(false, listOf(ElementoLista(listOf(Parrafo(listOf(t("uno"))), Lista(true, listOf(ElementoLista(listOf(Parrafo(listOf(t("anidado"))))))))))))
        // Lista con 10 niveles de anidación.
        var profunda: Bloque = Parrafo(listOf(t("nivel 10")))
        repeat(10) { profunda = Lista(false, listOf(ElementoLista(listOf(Parrafo(listOf(t("n"))), profunda)))) }
        bloques.add(profunda)
        // Tabla irregular.
        bloques.add(Tabla(listOf(
            listOf(Celda(listOf(t("A"))), Celda(listOf(t("B"))), Celda(listOf(t("C")))),
            listOf(Celda(listOf(t("solo una")))),
            listOf(Celda(listOf(t("x ".repeat(400)))), Celda(listOf(t("y")))),
        ), true))
        bloques.add(BloqueCodigo("fun main() {\n    println(\"hola\")\n}", "kotlin"))
        bloques.add(Imagen("una foto"))
        bloques.add(Separador)
        repeat(300) { bloques.add(Parrafo(listOf(t("Párrafo número $it con texto de relleno para ocupar varias líneas en la página. ".repeat(3))))) }
        return Documento(Metadatos(FormatoDocumento.DOCX), bloques, emptyList())
    }

    private fun contexto() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun contarPaginas(archivo: File, revisarExtremos: Boolean = true): Pair<Int, List<Boolean>> {
        ParcelFileDescriptor.open(archivo, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { r ->
                val indices = if (revisarExtremos && r.pageCount > 0) listOf(0, r.pageCount - 1) else emptyList()
                val llenas = indices.map { i ->
                    r.openPage(i).use { p ->
                        val bmp = Bitmap.createBitmap(p.width, p.height, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        val px = IntArray(bmp.width * bmp.height)
                        bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
                        px.any { it != Color.WHITE }
                    }
                }
                return r.pageCount to llenas
            }
        }
    }

    @Test
    fun K45_generarPdf_documentoCompletoTieneVariasPaginas() {
        val ctx = contexto()
        val f = File(ctx.cacheDir, "k45_completo.pdf")
        val res = f.outputStream().use { generarPdf(documentoCompleto(), it) }
        assertTrue(res.toString(), res is ResultadoGeneracionPdf.Exito)
        val paginas = (res as ResultadoGeneracionPdf.Exito).paginas
        assertTrue("paginas=$paginas", paginas > 1)
        val (n, llenas) = contarPaginas(f)
        assertEquals(paginas, n)
        assertTrue("La primera página no debe estar en blanco", llenas[0])
        assertTrue("La última página no debe estar en blanco", llenas[1])
        // Copia para revisión visual, sin permisos: almacenamiento externo propio de la app.
        ctx.getExternalFilesDir(null)?.let { f.copyTo(File(it, "k45_completo.pdf"), overwrite = true) }
    }

    @Test
    fun K45_generarPdf_documentoVacioUnaPagina() {
        val f = File(contexto().cacheDir, "k45_vacio.pdf")
        val doc = Documento(Metadatos(FormatoDocumento.DOCX), emptyList(), emptyList())
        val res = f.outputStream().use { generarPdf(doc, it) }
        assertEquals(1, (res as ResultadoGeneracionPdf.Exito).paginas)
        assertEquals(1, contarPaginas(f, false).first)
    }

    @Test
    fun K45_generarPdf_limiteDePaginasCortaYAvisa() {
        val f = File(contexto().cacheDir, "k45_limite.pdf")
        val res = f.outputStream().use {
            generarPdf(documentoCompleto(), it, io.github.cake.visordetexto.core.pdf.OpcionesPdf(maxPaginas = 3))
        }
        res as ResultadoGeneracionPdf.Exito
        assertEquals(3, res.paginas)
        assertTrue(res.avisos.isNotEmpty())
        assertEquals(3, contarPaginas(f, false).first)
    }
}
