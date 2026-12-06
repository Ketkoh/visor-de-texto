package io.github.cake.visordetexto.core.documento

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DetectorFormatoTest {
    private val vacia = ByteArray(0)
    private val zip = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00)
    private fun b(s: String) = s.toByteArray(Charsets.ISO_8859_1)

    @Test
    fun K03_detectar_pdfPorFirma() {
        assertEquals(FormatoDocumento.PDF, detectarFormato(null, null, b("%PDF-1.7")))
    }

    @Test
    fun K03_detectar_firmaPdfGanaALaExtensionTxt() {
        assertEquals(FormatoDocumento.PDF, detectarFormato("nota.txt", "text/plain", b("%PDF-1.4")))
    }

    @Test
    fun K03_detectar_rtfPorFirma() {
        assertEquals(FormatoDocumento.RTF, detectarFormato("x.bin", null, b("{\\rtf1\\ansi")))
    }

    @Test
    fun K03_detectar_zipConExtensionDocx() {
        assertEquals(FormatoDocumento.DOCX, detectarFormato("a.DOCX", null, zip))
    }

    @Test
    fun K03_detectar_zipConMimeOdt() {
        assertEquals(
            FormatoDocumento.ODT,
            detectarFormato(null, "application/vnd.oasis.opendocument.text", zip),
        )
    }

    @Test
    fun K03_detectar_zipSinPistaDeDocxOOdtEsNulo() {
        // K-46: un ZIP sin pista de DOCX u ODT ahora da ZIP (antes null).
        assertEquals(FormatoDocumento.ZIP, detectarFormato("datos.zip", "application/zip", zip))
        assertEquals(FormatoDocumento.ZIP, detectarFormato("nota.txt", null, zip))
    }

    @Test
    fun K03_detectar_mimeGanaALaExtension() {
        assertEquals(FormatoDocumento.JSON, detectarFormato("a.txt", "application/json; charset=utf-8", vacia))
    }

    @Test
    fun K03_detectar_mimeNuloUsaExtension() {
        assertEquals(FormatoDocumento.MD, detectarFormato("LEEME.md", null, b("# hola")))
    }

    @Test
    fun K03_detectar_nombreNuloUsaMime() {
        assertEquals(FormatoDocumento.CSV, detectarFormato(null, "text/csv", vacia))
    }

    @Test
    fun K03_detectar_cabeceraVaciaUsaNombre() {
        assertEquals(FormatoDocumento.HTML, detectarFormato("p.html", null, vacia))
    }

    @Test
    fun K03_detectar_todoNuloOVacioEsNulo() {
        assertNull(detectarFormato(null, null, vacia))
    }

    @Test
    fun K03_detectar_extensionDesconocidaEsNula() {
        assertNull(detectarFormato("foto.xyz", "application/octet-stream", b("abc")))
        assertNull(detectarFormato("sinextension", null, b("abc")))
    }

    @Test
    fun K03_detectar_bomSinPistasEsTxt() {
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte(), 0x61)
        assertEquals(FormatoDocumento.TXT, detectarFormato(null, null, bom))
        assertEquals(FormatoDocumento.TXT, detectarFormato("a.xyz", null, byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0x61, 0)))
    }

    @Test
    fun K03_detectar_bomConExtensionCsvEsCsv() {
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte(), 0x61)
        assertEquals(FormatoDocumento.CSV, detectarFormato("t.csv", null, bom))
    }

    @Test
    fun K03_detectar_extensionesVariasYRutas() {
        assertEquals(FormatoDocumento.HTML, detectarFormato("dir.v2/pagina.htm", null, vacia))
        assertEquals(FormatoDocumento.TXT, detectarFormato("C:\\docs\\a.TXT", null, vacia))
        assertEquals(FormatoDocumento.PDF, detectarFormato("a.pdf", null, vacia))
    }

    @Test
    fun K03_detectar_C6_mimeGenericoPierdeContraLaExtension() {
        assertEquals(FormatoDocumento.MD, detectarFormato("notas.md", "text/plain", b("hola")))
        assertEquals(FormatoDocumento.CSV, detectarFormato("datos.csv", "text/plain", b("a,b")))
        assertEquals(FormatoDocumento.JSON, detectarFormato("x.json", "application/octet-stream", b("{}")))
    }

    @Test
    fun K03_detectar_C6_mimeEspecificoGanaALaExtension() {
        assertEquals(FormatoDocumento.MD, detectarFormato("x.txt", "text/markdown", b("hola")))
    }

    @Test
    fun K03_detectar_C6_firmaGanaAlNombreMd() {
        assertEquals(FormatoDocumento.PDF, detectarFormato("x.md", null, b("%PDF-1.5")))
    }

    @Test
    fun K03_detectar_C6_genericoSinExtensionDaTxtSoloSiEsTextoOBom() {
        assertEquals(FormatoDocumento.TXT, detectarFormato("sin", "text/plain", b("hola")))
        assertNull(detectarFormato("sin", "application/octet-stream", b("hola")))
        assertNull(detectarFormato(null, null, b("hola")))
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte(), 0x61)
        assertEquals(FormatoDocumento.TXT, detectarFormato(null, "application/octet-stream", bom))
    }

    @Test
    fun K03_detectar_cabeceraCortaNoRompe() {
        assertEquals(FormatoDocumento.TXT, detectarFormato("a.txt", null, b("%PD")))
        assertNull(detectarFormato(null, null, byteArrayOf(0x50, 0x4B)))
    }
}
