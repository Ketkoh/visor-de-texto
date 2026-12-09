package io.github.cake.visordetexto.core.edicion

import io.github.cake.visordetexto.core.Codificacion
import java.io.ByteArrayInputStream
import java.io.InputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class K24TextoEditableTest {

    private val e = 0xE9.toChar() // e con tilde
    private val cafe = "Caf$e"

    private fun editable(b: ByteArray): ResultadoEdicion.Editable {
        val r = prepararEdicion(b)
        assertTrue("Se esperaba Editable pero fue $r", r is ResultadoEdicion.Editable)
        return r as ResultadoEdicion.Editable
    }

    private fun copia(texto: String, forma: FormaOriginal): ResultadoCopia.Bytes {
        val r = serializarCopia(texto, forma)
        assertTrue(r is ResultadoCopia.Bytes)
        return r as ResultadoCopia.Bytes
    }

    private fun forma(c: Codificacion, bom: Boolean = false, fin: FinDeLinea = FinDeLinea.LF) =
        FormaOriginal(c, bom, fin)

    private fun noEditable(r: ResultadoEdicion, motivo: MotivoNoEditable) {
        assertTrue(r is ResultadoEdicion.NoEditable)
        assertEquals(motivo, (r as ResultadoEdicion.NoEditable).motivo)
        assertTrue(r.mensaje.isNotBlank())
    }

    // A1
    @Test
    fun K24_tamano_1MiBExactoEsEditable() {
        val b = ByteArray(1024 * 1024) { 'a'.code.toByte() }
        assertTrue(prepararEdicion(b) is ResultadoEdicion.Editable)
    }

    @Test
    fun K24_tamano_1MiBMasUnoEsDemasiadoGrande() {
        val b = ByteArray(1024 * 1024 + 1) { 'a'.code.toByte() }
        noEditable(prepararEdicion(b), MotivoNoEditable.DEMASIADO_GRANDE)
    }

    @Test
    fun K24_tamano_declaradoMayorRechazaAunqueBytesSeanPocos() {
        noEditable(prepararEdicion("hola".toByteArray(), 1024L * 1024L + 1), MotivoNoEditable.DEMASIADO_GRANDE)
        assertTrue(prepararEdicion("hola".toByteArray(), 1024L * 1024L) is ResultadoEdicion.Editable)
    }

    // A2
    private class Contador(private val total: Int) : InputStream() {
        var leidos = 0L
        override fun read(): Int {
            if (leidos >= total) return -1
            leidos++
            return 'a'.code
        }
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (leidos >= total) return -1
            val n = minOf(len.toLong(), total - leidos).toInt()
            for (i in 0 until n) b[off + i] = 'a'.code.toByte()
            leidos += n
            return n
        }
    }

    @Test
    fun K24_lector_1MiBDevuelveBytes() {
        val c = Contador(1024 * 1024)
        val r = lectorAcotado(c)
        assertNotNull(r)
        assertEquals(1024 * 1024, r!!.size)
    }

    @Test
    fun K24_lector_masDe1MiBDevuelveNullYLeeCasiNada() {
        val c = Contador(50 * 1024 * 1024)
        assertNull(lectorAcotado(c))
        assertEquals(1024L * 1024L + 1, c.leidos)
    }

    @Test
    fun K24_lector_noCierraElFlujo() {
        var cerrado = false
        val flujo = object : ByteArrayInputStream("abc".toByteArray()) {
            override fun close() {
                cerrado = true
                super.close()
            }
        }
        assertEquals(3, lectorAcotado(flujo)!!.size)
        assertFalse(cerrado)
    }

    // A3
    @Test
    fun K24_decodifica_utf8SinBom() {
        val r = editable(cafe.toByteArray(Charsets.UTF_8))
        assertEquals(cafe, r.texto)
        assertEquals(forma(Codificacion.UTF8), r.forma)
    }

    @Test
    fun K24_decodifica_utf8ConBomQuitaElBom() {
        val b = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + cafe.toByteArray(Charsets.UTF_8)
        val r = editable(b)
        assertEquals(cafe, r.texto)
        assertEquals(forma(Codificacion.UTF8_CON_BOM, bom = true), r.forma)
    }

    @Test
    fun K24_decodifica_utf16LEConBom() {
        val b = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + cafe.toByteArray(Charsets.UTF_16LE)
        val r = editable(b)
        assertEquals(cafe, r.texto)
        assertEquals(forma(Codificacion.UTF16LE, bom = true), r.forma)
    }

    @Test
    fun K24_decodifica_utf16BEConBom() {
        val b = byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + cafe.toByteArray(Charsets.UTF_16BE)
        val r = editable(b)
        assertEquals(cafe, r.texto)
        assertEquals(forma(Codificacion.UTF16BE, bom = true), r.forma)
    }

    @Test
    fun K24_decodifica_windows1252() {
        val b = byteArrayOf('C'.code.toByte(), 'a'.code.toByte(), 'f'.code.toByte(), 0xE9.toByte())
        val r = editable(b)
        assertEquals(cafe, r.texto)
        assertEquals(forma(Codificacion.WINDOWS_1252), r.forma)
    }

    // A4
    @Test
    fun K24_noEsTexto_pdfZipYBinarioConCero() {
        noEditable(prepararEdicion("%PDF-1.4 hola".toByteArray()), MotivoNoEditable.NO_ES_TEXTO)
        noEditable(prepararEdicion(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 1, 2, 3)), MotivoNoEditable.NO_ES_TEXTO)
        noEditable(prepararEdicion(byteArrayOf(65, 66, 0, 67, 68, 69)), MotivoNoEditable.NO_ES_TEXTO)
    }

    @Test
    fun K24_vacio_esEditableConFormaPorDefecto() {
        val r = editable(ByteArray(0))
        assertEquals("", r.texto)
        assertEquals(forma(Codificacion.UTF8), r.forma)
    }

    @Test
    fun K24_noEsTexto_cerosDentroDeUtf16DecodificadoSeRechazan() {
        // UTF-16LE con BOM que contiene U+0000 en medio del texto.
        val b = byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 'a'.code.toByte(), 0, 0, 0, 'b'.code.toByte(), 0)
        noEditable(prepararEdicion(b), MotivoNoEditable.NO_ES_TEXTO)
    }

    // A5
    @Test
    fun K24_finDeLinea_deteccion() {
        assertEquals(FinDeLinea.CRLF, detectarFinDeLinea("a\r\nb\r\nc"))
        assertEquals(FinDeLinea.LF, detectarFinDeLinea("a\nb"))
        assertEquals(FinDeLinea.CR, detectarFinDeLinea("a\rb"))
        assertEquals(FinDeLinea.CRLF, detectarFinDeLinea("a\r\nb\r\nc\nd"))
        assertEquals(FinDeLinea.LF, detectarFinDeLinea("sin saltos"))
        assertEquals(FinDeLinea.LF, detectarFinDeLinea("a\r\nb\nc"))
    }

    @Test
    fun K24_finDeLinea_textoEntregadoNoTieneCR() {
        val r = editable("a\r\nb\rc\nd".toByteArray())
        assertFalse(r.texto.contains('\r'))
        assertEquals("a\nb\nc\nd", r.texto)
        val crlf = editable("a\r\nb\r\nc".toByteArray())
        assertEquals(FinDeLinea.CRLF, crlf.forma.finDeLinea)
        assertEquals("a\nb\nc", crlf.texto)
    }

    // A6
    private fun idaYVuelta(b: ByteArray) {
        val r = editable(b)
        assertArrayEquals(b, copia(r.texto, r.forma).datos)
    }

    @Test
    fun K24_idaYVuelta_utf8SinBom() = idaYVuelta("hola $cafe\nmundo\n".toByteArray(Charsets.UTF_8))

    @Test
    fun K24_idaYVuelta_utf8ConBomYCrlf() = idaYVuelta(
        byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "$cafe\r\nlinea\r\n".toByteArray(Charsets.UTF_8),
    )

    @Test
    fun K24_idaYVuelta_utf8ConCrYVacio() {
        idaYVuelta("a\rb\rc".toByteArray())
        idaYVuelta(ByteArray(0))
    }

    // A7
    @Test
    fun K24_copia_windows1252SaleEnUtf8ConAviso() {
        val b = byteArrayOf('C'.code.toByte(), 'a'.code.toByte(), 'f'.code.toByte(), 0xE9.toByte())
        val r = editable(b)
        val c = copia(r.texto, r.forma)
        assertArrayEquals(cafe.toByteArray(Charsets.UTF_8), c.datos)
        assertEquals("La copia se guardó en UTF-8 (el original estaba en Windows-1252).", c.aviso)
    }

    @Test
    fun K24_copia_utf16SaleEnUtf8ConAvisoYSinBom() {
        val le = editable(byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + cafe.toByteArray(Charsets.UTF_16LE))
        val cLe = copia(le.texto, le.forma)
        assertArrayEquals(cafe.toByteArray(Charsets.UTF_8), cLe.datos)
        assertEquals("La copia se guardó en UTF-8 (el original estaba en UTF-16 LE).", cLe.aviso)

        val be = editable(byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + cafe.toByteArray(Charsets.UTF_16BE))
        val cBe = copia(be.texto, be.forma)
        assertArrayEquals(cafe.toByteArray(Charsets.UTF_8), cBe.datos)
        assertEquals("La copia se guardó en UTF-8 (el original estaba en UTF-16 BE).", cBe.aviso)
    }

    @Test
    fun K24_copia_utf8NoLlevaAviso() {
        assertNull(copia("a", forma(Codificacion.UTF8)).aviso)
        assertNull(copia("a", forma(Codificacion.UTF8_CON_BOM, bom = true)).aviso)
    }

    // A8
    @Test
    fun K24_copia_normalizaSaltosPegadosAlFinOriginal() {
        val pegado = "a\r\nb\rc\nd"
        assertArrayEquals("a\r\nb\r\nc\r\nd".toByteArray(), copia(pegado, forma(Codificacion.UTF8, fin = FinDeLinea.CRLF)).datos)
        assertArrayEquals("a\nb\nc\nd".toByteArray(), copia(pegado, forma(Codificacion.UTF8, fin = FinDeLinea.LF)).datos)
        assertArrayEquals("a\rb\rc\rd".toByteArray(), copia(pegado, forma(Codificacion.UTF8, fin = FinDeLinea.CR)).datos)
    }

    // A9
    @Test
    fun K24_copia_limiteDeCaracteres() {
        val f = forma(Codificacion.UTF8)
        val exacto = "a".repeat(MAX_CARACTERES_EDITADOS)
        assertTrue(serializarCopia(exacto, f) is ResultadoCopia.Bytes)
        val r = serializarCopia(exacto + "a", f)
        assertTrue(r is ResultadoCopia.Rechazada)
        assertEquals(
            "El texto supera el tamaño máximo para guardar (2 millones de caracteres).",
            (r as ResultadoCopia.Rechazada).mensaje,
        )
    }

    // A10
    @Test
    fun K24_copia_surrogateSueltoSeReemplazaPorFFFD() {
        val alto = 0xD83D.toChar()
        val bajo = 0xDE00.toChar()
        val sueltoAlto = copia("a${alto}b", forma(Codificacion.UTF8))
        assertEquals("a${Char(0xFFFD)}b", String(sueltoAlto.datos, Charsets.UTF_8))
        val sueltoBajo = copia("a${bajo}b", forma(Codificacion.UTF8))
        assertEquals("a${Char(0xFFFD)}b", String(sueltoBajo.datos, Charsets.UTF_8))
        val alFinal = copia("a$alto", forma(Codificacion.UTF8))
        assertEquals("a${Char(0xFFFD)}", String(alFinal.datos, Charsets.UTF_8))
        // Un par válido se conserva.
        val par = "x$alto${bajo}y"
        assertEquals(par, String(copia(par, forma(Codificacion.UTF8)).datos, Charsets.UTF_8))
    }

    // A11
    @Test
    fun K24_hayCambios_igualYDistinto() {
        assertFalse(hayCambios("abc", "abc"))
        assertFalse(hayCambios("", ""))
        assertTrue(hayCambios("abc", "abd"))
        assertTrue(hayCambios("abc", "abcd"))
    }
}
