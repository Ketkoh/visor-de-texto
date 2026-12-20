package io.github.cake.visordetexto.core.documento

import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.Deflater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Imágenes mínimas armadas a mano para las pruebas de K-54. */
internal object ImagenesK54 {
    private fun be32(n: Int) = byteArrayOf((n ushr 24).toByte(), (n ushr 16).toByte(), (n ushr 8).toByte(), n.toByte())
    private fun le16(n: Int) = byteArrayOf(n.toByte(), (n ushr 8).toByte())
    private fun le32(n: Int) = byteArrayOf(n.toByte(), (n ushr 8).toByte(), (n ushr 16).toByte(), (n ushr 24).toByte())
    private fun le24(n: Int) = byteArrayOf(n.toByte(), (n ushr 8).toByte(), (n ushr 16).toByte())
    private fun ascii(s: String) = s.toByteArray(Charsets.US_ASCII)
    private fun unir(vararg p: ByteArray): ByteArray {
        val s = ByteArrayOutputStream()
        p.forEach { s.write(it) }
        return s.toByteArray()
    }

    private val FIRMA_PNG = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)

    private fun chunk(tipo: String, datos: ByteArray): ByteArray {
        val t = ascii(tipo)
        val crc = CRC32().also { it.update(t); it.update(datos) }.value.toInt()
        return unir(be32(datos.size), t, datos, be32(crc))
    }

    /** Solo cabecera PNG (firma + IHDR) que declara [ancho] x [alto]; no se puede decodificar. */
    fun pngSoloCabecera(ancho: Int, alto: Int): ByteArray =
        unir(FIRMA_PNG, chunk("IHDR", unir(be32(ancho), be32(alto), byteArrayOf(8, 2, 0, 0, 0))))

    /** PNG real de [ancho] x [alto] en gris, decodificable. */
    fun pngReal(ancho: Int, alto: Int): ByteArray {
        val crudo = ByteArrayOutputStream()
        for (y in 0 until alto) {
            crudo.write(0)
            for (x in 0 until ancho) crudo.write(((x * 7 + y * 13) and 0xFF))
        }
        val d = Deflater()
        d.setInput(crudo.toByteArray())
        d.finish()
        val comp = ByteArrayOutputStream()
        val buf = ByteArray(1024)
        while (!d.finished()) comp.write(buf, 0, d.deflate(buf))
        d.end()
        return unir(
            FIRMA_PNG,
            chunk("IHDR", unir(be32(ancho), be32(alto), byteArrayOf(8, 0, 0, 0, 0))),
            chunk("IDAT", comp.toByteArray()),
            chunk("IEND", ByteArray(0)),
        )
    }

    fun gif(ancho: Int, alto: Int): ByteArray = unir(ascii("GIF89a"), le16(ancho), le16(alto), byteArrayOf(0, 0, 0))

    fun bmp(ancho: Int, alto: Int): ByteArray =
        unir(ascii("BM"), le32(54), le32(0), le32(54), le32(40), le32(ancho), le32(alto), le16(1), le16(24), ByteArray(24))

    fun jpegConApp(ancho: Int, alto: Int): ByteArray {
        val app0 = unir(byteArrayOf(0xFF.toByte(), 0xE0.toByte(), 0, 16), ByteArray(14))
        val app1 = unir(byteArrayOf(0xFF.toByte(), 0xE1.toByte(), 0, 8), ByteArray(6))
        val sof = unir(
            byteArrayOf(0xFF.toByte(), 0xC0.toByte(), 0, 17, 8),
            byteArrayOf((alto ushr 8).toByte(), alto.toByte(), (ancho ushr 8).toByte(), ancho.toByte()),
            ByteArray(10),
        )
        return unir(byteArrayOf(0xFF.toByte(), 0xD8.toByte()), app0, app1, sof)
    }

    fun webpVp8x(ancho: Int, alto: Int): ByteArray =
        unir(ascii("RIFF"), le32(22), ascii("WEBP"), ascii("VP8X"), le32(10), le32(0), le24(ancho - 1), le24(alto - 1))

    fun webpVp8l(ancho: Int, alto: Int): ByteArray {
        val bits = (ancho - 1) or ((alto - 1) shl 14)
        return unir(ascii("RIFF"), le32(22), ascii("WEBP"), ascii("VP8L"), le32(10), byteArrayOf(0x2F), le32(bits), ByteArray(5))
    }

    fun webpVp8(ancho: Int, alto: Int): ByteArray =
        unir(
            ascii("RIFF"), le32(30), ascii("WEBP"), ascii("VP8 "), le32(10),
            byteArrayOf(0, 0, 0, 0x9D.toByte(), 0x01, 0x2A), le16(ancho), le16(alto),
        )

    /** Cabecera EMF (tipo de registro 1 y firma " EMF"): formato no soportado. */
    fun emf(): ByteArray = unir(le32(1), le32(88), ByteArray(32), ascii(" EMF"), ByteArray(40))
}

class K54DetectorImagenTest {
    private fun datos(b: ByteArray) = DetectorImagen.detectar(b)

    @Test
    fun K54_detector_png() {
        val d = datos(ImagenesK54.pngReal(5, 3))!!
        assertEquals(TipoImagen.PNG, d.tipo)
        assertEquals(5, d.ancho)
        assertEquals(3, d.alto)
    }

    @Test
    fun K54_detector_jpegConMarcadoresAppAntesDeSof() {
        val d = datos(ImagenesK54.jpegConApp(640, 480))!!
        assertEquals(TipoImagen.JPEG, d.tipo)
        assertEquals(640, d.ancho)
        assertEquals(480, d.alto)
    }

    @Test
    fun K54_detector_gif() {
        val d = datos(ImagenesK54.gif(321, 123))!!
        assertEquals(TipoImagen.GIF, d.tipo)
        assertEquals(321, d.ancho)
        assertEquals(123, d.alto)
    }

    @Test
    fun K54_detector_bmp_yAlturaNegativaEsDeArribaAbajo() {
        val d = datos(ImagenesK54.bmp(30, 20))!!
        assertEquals(TipoImagen.BMP, d.tipo)
        assertEquals(30, d.ancho)
        assertEquals(20, d.alto)
        assertEquals(20, datos(ImagenesK54.bmp(30, -20))!!.alto)
    }

    @Test
    fun K54_detector_webpVp8xVp8lYVp8() {
        val x = datos(ImagenesK54.webpVp8x(1000, 2000))!!
        assertEquals(TipoImagen.WEBP, x.tipo)
        assertEquals(1000, x.ancho)
        assertEquals(2000, x.alto)
        val l = datos(ImagenesK54.webpVp8l(300, 200))!!
        assertEquals(300, l.ancho)
        assertEquals(200, l.alto)
        val v = datos(ImagenesK54.webpVp8(64, 48))!!
        assertEquals(64, v.ancho)
        assertEquals(48, v.alto)
    }

    @Test
    fun K54_detector_basuraYTruncadosDevuelvenNullSinExcepcion() {
        assertNull(datos(ByteArray(0)))
        assertNull(datos(byteArrayOf(1, 2, 3)))
        assertNull(datos(ByteArray(200) { (it * 31).toByte() }))
        val png = ImagenesK54.pngReal(5, 3)
        for (n in 0 until 24) assertNull("PNG truncado a $n", datos(png.copyOf(n)))
        val jpeg = ImagenesK54.jpegConApp(10, 10)
        for (n in 0 until jpeg.size) assertNull("JPEG truncado a $n", datos(jpeg.copyOf(n)))
        for (n in 0 until 30) assertNull("WEBP truncado a $n", datos(ImagenesK54.webpVp8x(5, 5).copyOf(n)))
        assertNull(datos(ImagenesK54.gif(5, 5).copyOf(8)))
        assertNull(datos(ImagenesK54.bmp(5, 5).copyOf(20)))
        // Dimensiones cero en la cabecera.
        assertNull(datos(ImagenesK54.pngSoloCabecera(0, 5)))
        assertNull(datos(ImagenesK54.gif(0, 0)))
    }

    @Test
    fun K54_detector_formatosNoSoportadosDevuelvenNull() {
        assertNull(datos(ImagenesK54.emf()))
        assertNull(datos("<svg xmlns=\"http://www.w3.org/2000/svg\"/>".toByteArray()))
        assertNull(datos(byteArrayOf(0x49, 0x49, 0x2A, 0x00, 8, 0, 0, 0, 0, 0, 0, 0)))
        assertNull(datos(byteArrayOf(0xD7.toByte(), 0xCD.toByte(), 0xC6.toByte(), 0x9A.toByte(), 0, 0, 0, 0, 0, 0, 0, 0)))
    }

    @Test
    fun K54_detector_reconocePorFirmaNoPorExtension() {
        // El detector no recibe nombre: una firma PNG es PNG aunque el archivo se llame .jpg.
        assertEquals(TipoImagen.PNG, datos(ImagenesK54.pngReal(2, 2))!!.tipo)
    }

    @Test
    fun K54_detector_bmpConAltoIntMinValue_devuelveNull() {
        assertNull(datos(ImagenesK54.bmp(30, Int.MIN_VALUE)))
    }

    @Test
    fun K54_detector_jpegConSegmentoDeLargoInvalido_devuelveNullSinExcepcion() {
        val soi = byteArrayOf(0xFF.toByte(), 0xD8.toByte())
        val largoUno = soi + byteArrayOf(0xFF.toByte(), 0xE0.toByte(), 0, 1, 0, 0, 0, 0)
        assertNull(datos(largoUno))
        val largoCero = soi + byteArrayOf(0xFF.toByte(), 0xE0.toByte(), 0, 0, 0, 0, 0, 0)
        assertNull(datos(largoCero))
        val excede = soi + byteArrayOf(0xFF.toByte(), 0xE0.toByte(), 0xFF.toByte(), 0xFF.toByte(), 1, 2, 3, 4)
        assertNull(datos(excede))
        val sofExcede = soi + byteArrayOf(0xFF.toByte(), 0xC0.toByte(), 0x7F, 0xFF.toByte(), 8, 0, 5, 0, 5)
        assertNull(datos(sofExcede))
    }

    @Test
    fun K54_muestreoParaImagen_potenciaDeDosYRechazos() {
        assertEquals(1, muestreoParaImagen(2048, 100, 2048))
        assertEquals(2, muestreoParaImagen(4000, 100, 2048))
        assertEquals(4, muestreoParaImagen(8000, 3000, 2048))
        assertNull(muestreoParaImagen(0, 10, 2048))
        assertNull(muestreoParaImagen(10, -1, 2048))
        assertNull(muestreoParaImagen(10_001, 10, 2048))
        assertNull(muestreoParaImagen(9_000, 9_000, 2048))
    }

    @Test
    fun K54_datosImagen_idsDistintosYNoEntranEnLaIgualdad() {
        val a = DatosImagen(byteArrayOf(1), TipoImagen.PNG, 1, 1)
        val b = DatosImagen(byteArrayOf(1), TipoImagen.PNG, 1, 1)
        assertEquals(a, b)
        assertNotEquals(a.id, b.id)
    }

    @Test
    fun K54_datosImagen_igualdadPorContenidoYTopes() {
        val a = DatosImagen(byteArrayOf(1, 2, 3), TipoImagen.PNG, 1, 1)
        val b = DatosImagen(byteArrayOf(1, 2, 3), TipoImagen.PNG, 1, 1)
        val c = DatosImagen(byteArrayOf(1, 2, 4), TipoImagen.PNG, 1, 1)
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
        assertNotEquals(a, c)
        assertEquals(Imagen("x", a), Imagen("x", b))
        assertTrue(a.dentroDeTopes())
        assertFalse(DatosImagen(ByteArray(1), TipoImagen.PNG, 10_001, 1).dentroDeTopes())
        assertFalse(DatosImagen(ByteArray(1), TipoImagen.PNG, 8_000, 8_000).dentroDeTopes())
        assertTrue(DatosImagen(ByteArray(1), TipoImagen.PNG, 6_000, 6_000).dentroDeTopes())
        assertNotNull(Imagen("solo marcador"))
        assertNull(Imagen("solo marcador").datos)
    }
}
