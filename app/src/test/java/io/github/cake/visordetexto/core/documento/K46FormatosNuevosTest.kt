package io.github.cake.visordetexto.core.documento

import io.github.cake.visordetexto.core.documento.lectores.detectarFormatoZip
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class K46FormatosNuevosTest {

    private val mb = 1024L * 1024
    private val firmaZip = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00)
    private val bomUtf8 = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte(), '<'.code.toByte())

    private val nuevos = listOf(
        FormatoDocumento.XLSX, FormatoDocumento.ODS, FormatoDocumento.PPTX,
        FormatoDocumento.ODP, FormatoDocumento.XML, FormatoDocumento.ZIP,
    )

    private fun zip(entradas: List<Pair<String, String>>): ByteArray {
        val salida = ByteArrayOutputStream()
        ZipOutputStream(salida).use { z ->
            for ((nombre, contenido) in entradas) {
                z.putNextEntry(ZipEntry(nombre))
                z.write(contenido.toByteArray())
                z.closeEntry()
            }
        }
        return salida.toByteArray()
    }

    private fun detectar(bytes: ByteArray, limites: Limites = Limites()) =
        detectarFormatoZip(ByteArrayInputStream(bytes), limites)

    // ---- detectarFormato ----

    @Test fun K46_detectarFormato_porMime() {
        val mimes = mapOf(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" to FormatoDocumento.XLSX,
            "application/vnd.oasis.opendocument.spreadsheet" to FormatoDocumento.ODS,
            "application/vnd.openxmlformats-officedocument.presentationml.presentation" to FormatoDocumento.PPTX,
            "application/vnd.oasis.opendocument.presentation" to FormatoDocumento.ODP,
            "application/xml" to FormatoDocumento.XML,
            "text/xml" to FormatoDocumento.XML,
            "application/zip" to FormatoDocumento.ZIP,
            "application/x-zip-compressed" to FormatoDocumento.ZIP,
        )
        for ((mime, esperado) in mimes) {
            assertEquals("mime $mime", esperado, detectarFormato(null, mime, ByteArray(0)))
        }
    }

    @Test fun K46_detectarFormato_porExtension() {
        val extensiones = mapOf(
            "a.xlsx" to FormatoDocumento.XLSX, "a.ods" to FormatoDocumento.ODS,
            "a.pptx" to FormatoDocumento.PPTX, "a.odp" to FormatoDocumento.ODP,
            "a.xml" to FormatoDocumento.XML, "a.ZIP" to FormatoDocumento.ZIP,
        )
        for ((nombre, esperado) in extensiones) {
            assertEquals("nombre $nombre", esperado, detectarFormato(nombre, null, ByteArray(0)))
        }
    }

    @Test fun K46_detectarFormato_firmaZipConMimeOExtensionDeOficina() {
        assertEquals(FormatoDocumento.XLSX, detectarFormato("a.xlsx", null, firmaZip))
        assertEquals(FormatoDocumento.ODS, detectarFormato(null, "application/vnd.oasis.opendocument.spreadsheet", firmaZip))
        assertEquals(FormatoDocumento.PPTX, detectarFormato("a.pptx", "application/octet-stream", firmaZip))
        assertEquals(FormatoDocumento.ODP, detectarFormato("a.odp", null, firmaZip))
        // El MIME gana a la extensión.
        assertEquals(FormatoDocumento.ODS, detectarFormato("a.xlsx", "application/vnd.oasis.opendocument.spreadsheet", firmaZip))
    }

    @Test fun K46_detectarFormato_firmaZipSinPistasEsZip() {
        assertEquals(FormatoDocumento.ZIP, detectarFormato(null, null, firmaZip))
        assertEquals(FormatoDocumento.ZIP, detectarFormato("datos.bin", "application/octet-stream", firmaZip))
    }

    @Test fun K46_detectarFormato_xmlConBomSigueSiendoXml() {
        assertEquals(FormatoDocumento.XML, detectarFormato("a.xml", null, bomUtf8))
        assertEquals(FormatoDocumento.XML, detectarFormato(null, "text/xml", bomUtf8))
    }

    @Test fun K46_detectarFormato_formatoBinarioNuevoConBomEsTexto() {
        assertEquals(FormatoDocumento.TXT, detectarFormato("a.xlsx", null, bomUtf8))
        assertEquals(FormatoDocumento.TXT, detectarFormato("a.zip", null, bomUtf8))
    }

    // ---- detectarFormatoZip ----

    @Test fun K46_detectarFormatoZip_xlsx() {
        assertEquals(FormatoDocumento.XLSX, detectar(zip(listOf("[Content_Types].xml" to "<a/>", "xl/workbook.xml" to "<a/>"))))
    }

    @Test fun K46_detectarFormatoZip_pptx() {
        assertEquals(FormatoDocumento.PPTX, detectar(zip(listOf("[Content_Types].xml" to "<a/>", "ppt/presentation.xml" to "<a/>"))))
    }

    @Test fun K46_detectarFormatoZip_ods() {
        val bytes = zip(listOf("mimetype" to "application/vnd.oasis.opendocument.spreadsheet", "content.xml" to "<a/>"))
        assertEquals(FormatoDocumento.ODS, detectar(bytes))
    }

    @Test fun K46_detectarFormatoZip_odp() {
        val bytes = zip(listOf("mimetype" to "application/vnd.oasis.opendocument.presentation", "content.xml" to "<a/>"))
        assertEquals(FormatoDocumento.ODP, detectar(bytes))
    }

    @Test fun K46_detectarFormatoZip_docxYOdtSiguenIgual() {
        assertEquals(FormatoDocumento.DOCX, detectar(zip(listOf("word/document.xml" to "<a/>"))))
        assertEquals(FormatoDocumento.ODT, detectar(zip(listOf("mimetype" to "application/vnd.oasis.opendocument.text"))))
    }

    @Test fun K46_detectarFormatoZip_genericoEsZip() {
        assertEquals(FormatoDocumento.ZIP, detectar(zip(listOf("a.txt" to "hola", "b/c.txt" to "mundo"))))
        assertEquals(FormatoDocumento.ZIP, detectar(zip(listOf("mimetype" to "application/x-otro-formato"))))
    }

    @Test fun K46_detectarFormatoZip_basuraEsNulo() {
        assertNull(detectar("esto no es un zip".toByteArray()))
        assertNull(detectar(ByteArray(0)))
    }

    @Test fun K46_detectarFormatoZip_zipTruncadoEsNulo() {
        // Se corta dentro de los datos comprimidos de la primera entrada.
        val completo = zip(listOf("a.txt" to "x".repeat(2000), "b.txt" to "y".repeat(2000)))
        assertNull(detectar(completo.copyOf(38)))
    }

    @Test fun K46_detectarFormatoZip_superarLimitesEsNulo() {
        val bytes = zip(listOf("relleno.bin" to "a".repeat(100_000), "b.txt" to "x"))
        assertNull(detectar(bytes, Limites(maxBytesDescomprimidos = 10_000)))
    }

    // ---- decidirVista ----

    @Test fun K46_decidirVista_oficinaNuevaTope20MiB() {
        for (f in listOf(FormatoDocumento.XLSX, FormatoDocumento.ODS, FormatoDocumento.PPTX, FormatoDocumento.ODP)) {
            assertEquals("$f tope", VistaDestino.BLOQUES, decidirVista(f, 20 * mb))
            assertEquals("$f tope+1", VistaDestino.DEMASIADO_GRANDE, decidirVista(f, 20 * mb + 1))
            assertEquals("$f 0", VistaDestino.BLOQUES, decidirVista(f, 0))
        }
    }

    @Test fun K46_decidirVista_xmlTope5MiB() {
        assertEquals(VistaDestino.BLOQUES, decidirVista(FormatoDocumento.XML, 5 * mb))
        assertEquals(VistaDestino.TEXTO, decidirVista(FormatoDocumento.XML, 5 * mb + 1))
        assertEquals(VistaDestino.TEXTO, decidirVista(FormatoDocumento.XML, 0))
        assertEquals(VistaDestino.BLOQUES, decidirVista(FormatoDocumento.XML, 1))
    }

    @Test fun K46_decidirVista_zipTope2GiB() {
        val gib = 1024 * mb
        assertEquals(2 * gib, LIMITE_VISTA_ZIP_BYTES)
        assertEquals(VistaDestino.BLOQUES, decidirVista(FormatoDocumento.ZIP, 2 * gib))
        assertEquals(VistaDestino.DEMASIADO_GRANDE, decidirVista(FormatoDocumento.ZIP, 2 * gib + 1))
        assertEquals(VistaDestino.BLOQUES, decidirVista(FormatoDocumento.ZIP, 0))
    }

    // ---- opcionesConversion, extensionDe, lectorPara ----

    @Test fun K46_opcionesConversion_losSeisNuevosOfreceTxtYMd() {
        for (f in nuevos) {
            assertEquals("$f", listOf(FormatoDocumento.TXT, FormatoDocumento.MD), opcionesConversion(f))
        }
    }

    @Test fun K46_extensionDe_losSeisNuevos() {
        assertEquals(
            listOf("xlsx", "ods", "pptx", "odp", "xml", "zip"),
            nuevos.map { extensionDe(it) },
        )
    }

    @Test fun K46_lectorPara_losSeisNuevosTienenSuLector() {
        for (f in nuevos) {
            val lector = lectorPara(f)
            assertNotNull("$f", lector)
            assertTrue("$f", f in lector!!.formatos)
        }
    }
}
