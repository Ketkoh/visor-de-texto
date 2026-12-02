package io.github.cake.visordetexto

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.cake.visordetexto.core.documento.CodigoError
import io.github.cake.visordetexto.core.documento.Encabezado
import io.github.cake.visordetexto.core.documento.Lista
import io.github.cake.visordetexto.core.documento.ElementoLista
import io.github.cake.visordetexto.core.documento.Parrafo
import io.github.cake.visordetexto.core.documento.ResultadoLectura
import io.github.cake.visordetexto.core.documento.Tabla
import io.github.cake.visordetexto.core.documento.Celda
import io.github.cake.visordetexto.core.documento.Tramo
import io.github.cake.visordetexto.core.documento.lectores.LectorDocx
import io.github.cake.visordetexto.core.documento.lectores.LectorOdt
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * K-14, paridad con Android: corre en el dispositivo los mismos DOCX y ODT generados que las pruebas
 * locales A1, A5 y A7. Comprueba que el parser XML de Android da el mismo resultado que el de la JVM.
 */
@RunWith(AndroidJUnit4::class)
class K14LectoresInstrumentadoTest {
    private val url = "https://example.org/"
    private val cab = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
    private val nsDocx =
        "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" " +
            "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\""
    private val nsOdt =
        "xmlns:office=\"urn:oasis:names:tc:opendocument:xmlns:office:1.0\" " +
            "xmlns:text=\"urn:oasis:names:tc:opendocument:xmlns:text:1.0\" " +
            "xmlns:style=\"urn:oasis:names:tc:opendocument:xmlns:style:1.0\" " +
            "xmlns:fo=\"urn:oasis:names:tc:opendocument:xmlns:xsl-fo-compatible:1.0\" " +
            "xmlns:table=\"urn:oasis:names:tc:opendocument:xmlns:table:1.0\" " +
            "xmlns:xlink=\"http://www.w3.org/1999/xlink\""
    private val mimeOdt = "application/vnd.oasis.opendocument.text"

    private fun zip(entradas: List<Pair<String, String>>): ByteArray {
        val s = ByteArrayOutputStream()
        ZipOutputStream(s).use { z ->
            for ((n, d) in entradas) {
                z.putNextEntry(ZipEntry(n))
                z.write(d.toByteArray())
                z.closeEntry()
            }
        }
        return s.toByteArray()
    }

    private fun documento(r: ResultadoLectura) = (r as? ResultadoLectura.Exito)?.documento
        ?: throw AssertionError("Se esperaba Exito y fue $r")

    @Test
    fun K14_android_docx_encabezadoParrafoConTramosYEnlace() {
        val cuerpo =
            "<w:p><w:pPr><w:pStyle w:val=\"Ttulo1\"/></w:pPr><w:r><w:t>Título</w:t></w:r></w:p>" +
                "<w:p><w:r><w:t xml:space=\"preserve\">Hola </w:t></w:r>" +
                "<w:r><w:rPr><w:b/><w:i/></w:rPr><w:t>fuerte</w:t></w:r>" +
                "<w:r><w:t xml:space=\"preserve\"> y </w:t></w:r>" +
                "<w:hyperlink r:id=\"rId5\"><w:r><w:t>enlace</w:t></w:r></w:hyperlink></w:p>"
        val bytes = zip(
            listOf(
                "word/document.xml" to "$cab<w:document $nsDocx><w:body>$cuerpo</w:body></w:document>",
                "word/styles.xml" to "$cab<w:styles $nsDocx><w:style w:type=\"paragraph\" w:styleId=\"Ttulo1\">" +
                    "<w:name w:val=\"heading 1\"/></w:style></w:styles>",
                "word/_rels/document.xml.rels" to "$cab<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
                    "<Relationship Id=\"rId5\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/hyperlink\" " +
                    "Target=\"$url\" TargetMode=\"External\"/></Relationships>",
            ),
        )
        val d = documento(LectorDocx().leer(ByteArrayInputStream(bytes)))
        assertEquals(
            listOf(
                Encabezado(1, listOf(Tramo("Título"))),
                Parrafo(
                    listOf(
                        Tramo("Hola "),
                        Tramo("fuerte", negrita = true, cursiva = true),
                        Tramo(" y "),
                        Tramo("enlace", enlace = url),
                    ),
                ),
            ),
            d.bloques,
        )
    }

    @Test
    fun K14_android_odt_encabezadoSpanListaTablaEnlaceYEspacios() {
        val estilos =
            "<style:style style:name=\"T1\" style:family=\"text\"><style:text-properties fo:font-weight=\"bold\"/></style:style>" +
                "<text:list-style style:name=\"L1\"><text:list-level-style-number text:level=\"1\"/></text:list-style>"
        val contenido =
            "<text:h text:outline-level=\"2\">Título</text:h>" +
                "<text:p>Hola <text:span text:style-name=\"T1\">negrita</text:span> y<text:s text:c=\"3\"/>fin " +
                "<text:a xlink:href=\"$url\">enlace</text:a></text:p>" +
                "<text:list text:style-name=\"L1\"><text:list-item><text:p>uno</text:p></text:list-item>" +
                "<text:list-item><text:p>dos</text:p></text:list-item></text:list>" +
                "<table:table><table:table-row><table:table-cell><text:p>a</text:p></table:table-cell>" +
                "<table:table-cell><text:p>b</text:p></table:table-cell></table:table-row></table:table>"
        val bytes = zip(
            listOf(
                "mimetype" to mimeOdt,
                "content.xml" to "$cab<office:document-content $nsOdt><office:automatic-styles>$estilos</office:automatic-styles>" +
                    "<office:body><office:text>$contenido</office:text></office:body></office:document-content>",
            ),
        )
        val d = documento(LectorOdt().leer(ByteArrayInputStream(bytes)))
        assertEquals(
            listOf(
                Encabezado(2, listOf(Tramo("Título"))),
                Parrafo(
                    listOf(
                        Tramo("Hola "),
                        Tramo("negrita", negrita = true),
                        Tramo(" y   fin "),
                        Tramo("enlace", enlace = url),
                    ),
                ),
                Lista(
                    true,
                    listOf(
                        ElementoLista(listOf(Parrafo(listOf(Tramo("uno"))))),
                        ElementoLista(listOf(Parrafo(listOf(Tramo("dos"))))),
                    ),
                ),
                Tabla(listOf(listOf(Celda(listOf(Tramo("a"))), Celda(listOf(Tramo("b"))))), false),
            ),
            d.bloques,
        )
    }

    @Test
    fun K14_android_doctypeConEntidadExterna_danadoYNoLeeElArchivo() {
        val marcador = File.createTempFile("k14", ".txt")
        try {
            marcador.writeText("MARCADOR_SECRETO_K14")
            val xmlDocx = "<?xml version=\"1.0\"?><!DOCTYPE d [<!ENTITY x SYSTEM \"${marcador.toURI()}\">]>" +
                "<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>" +
                "<w:p><w:r><w:t>&x;</w:t></w:r></w:p></w:body></w:document>"
            val rDocx = LectorDocx().leer(ByteArrayInputStream(zip(listOf("word/document.xml" to xmlDocx))))
            assertTrue("Se esperaba Error y fue $rDocx", rDocx is ResultadoLectura.Error)
            assertEquals(CodigoError.DANADO, (rDocx as ResultadoLectura.Error).codigo)
            assertFalse(rDocx.toString().contains("MARCADOR_SECRETO_K14"))

            val xmlOdt = "<?xml version=\"1.0\"?><!DOCTYPE d [<!ENTITY x SYSTEM \"${marcador.toURI()}\">]>" +
                "<office:document-content $nsOdt><office:body><office:text><text:p>&x;</text:p></office:text></office:body>" +
                "</office:document-content>"
            val rOdt = LectorOdt().leer(
                ByteArrayInputStream(zip(listOf("mimetype" to mimeOdt, "content.xml" to xmlOdt))),
            )
            assertTrue("Se esperaba Error y fue $rOdt", rOdt is ResultadoLectura.Error)
            assertEquals(CodigoError.DANADO, (rOdt as ResultadoLectura.Error).codigo)
            assertFalse(rOdt.toString().contains("MARCADOR_SECRETO_K14"))
        } finally {
            marcador.delete()
        }
    }
}
