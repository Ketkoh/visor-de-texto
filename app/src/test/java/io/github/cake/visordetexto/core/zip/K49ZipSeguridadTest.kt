package io.github.cake.visordetexto.core.zip

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.SequenceInputStream
import java.nio.charset.StandardCharsets
import java.util.zip.CRC32
import java.util.zip.Deflater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Constructor de ZIP a mano (adaptado de la sonda del revisor) para armar cabeceras que mienten. */
private class K49Armador {
    val o = ByteArrayOutputStream()
    private fun u16(v: Int) { o.write(v and 0xFF); o.write((v shr 8) and 0xFF) }
    private fun u32(v: Long) { u16((v and 0xFFFF).toInt()); u16(((v shr 16) and 0xFFFF).toInt()) }

    fun local(nom: ByteArray, flags: Int, metodo: Int, crc: Long, cs: Long, us: Long, datos: ByteArray) {
        u32(0x04034b50L); u16(20); u16(flags); u16(metodo); u16(0); u16(0x5021)
        u32(crc); u32(cs); u32(us); u16(nom.size); u16(0); o.write(nom); o.write(datos)
    }

    fun descriptor(crc: Long, cs: Long, us: Long) {
        u32(0x08074b50L); u32(crc); u32(cs); u32(us)
    }

    fun central(nom: ByteArray, flags: Int, metodo: Int, crc: Long, cs: Long, us: Long, off: Long) {
        u32(0x02014b50L); u16(20); u16(20); u16(flags); u16(metodo); u16(0); u16(0x5021)
        u32(crc); u32(cs); u32(us); u16(nom.size); u16(0); u16(0); u16(0); u16(0); u32(0); u32(off); o.write(nom)
    }

    fun fin(n: Int, tam: Long, off: Long) {
        u32(0x06054b50L); u16(0); u16(0); u16(n); u16(n); u32(tam); u32(off); u16(0)
    }
}

private fun k49Crc(b: ByteArray): Long = CRC32().apply { update(b) }.value

private fun k49Deflate(b: ByteArray): ByteArray {
    val d = Deflater(Deflater.DEFAULT_COMPRESSION, true)
    d.setInput(b)
    d.finish()
    val buf = ByteArray(b.size + 1024)
    val n = d.deflate(buf)
    d.end()
    return buf.copyOf(n)
}

private val NOM_A = "a.txt".toByteArray(StandardCharsets.US_ASCII)
private val MALO = "MALO".toByteArray()
private val BUENO = "bueno".toByteArray()

private fun k49Probar(zip: ByteArray, nombre: String): Pair<ResultadoExtraccion, String> {
    val r = leerIndiceZip(ByteArrayInputStream(zip))
    assertTrue("indice: $r", r is ResultadoIndice.Exito)
    val obj = (r as ResultadoIndice.Exito).entradas.first { it.nombre == nombre }
    val sal = ByteArrayOutputStream()
    val res = extraerEntrada(ByteArrayInputStream(zip), obj, sal)
    return res to String(sal.toByteArray(), StandardCharsets.ISO_8859_1)
}

private fun k49EsDanado(r: ResultadoExtraccion) {
    assertTrue("se esperaba error: $r", r is ResultadoExtraccion.Error)
    assertEquals(CodigoErrorExtraccion.DANADO, (r as ResultadoExtraccion.Error).codigo)
}

class K49ZipSeguridadTest {

    @Test
    fun K49_sondaA_entradaLocalOcultaAntesNoSeAbre() {
        val a = K49Armador()
        a.local(NOM_A, 0, 0, k49Crc(MALO), 4, 4, MALO)
        val off = a.o.size().toLong()
        a.local(NOM_A, 0, 0, k49Crc(BUENO), 5, 5, BUENO)
        val cd = a.o.size().toLong()
        a.central(NOM_A, 0, 0, k49Crc(BUENO), 5, 5, off)
        a.fin(1, a.o.size() - cd, cd)
        val (r, salida) = k49Probar(a.o.toByteArray(), "a.txt")
        // El codigo anterior recorria desde el inicio y entregaba "MALO"; ahora se salta al offset del indice.
        assertEquals(ResultadoExtraccion.Exito(5, k49Crc(BUENO)), r)
        assertEquals("bueno", salida)
    }

    @Test
    fun K49_sondaA_indiceApuntandoALaEntradaOcultaDaDanado() {
        val a = K49Armador()
        a.local("b.txt".toByteArray(), 0, 0, k49Crc(MALO), 4, 4, MALO)
        val cd = a.o.size().toLong()
        a.central(NOM_A, 0, 0, k49Crc(BUENO), 5, 5, 0) // el indice dice a.txt pero en el offset hay b.txt
        a.fin(1, a.o.size() - cd, cd)
        val (r, salida) = k49Probar(a.o.toByteArray(), "a.txt")
        k49EsDanado(r)
        assertEquals(MOTIVO_NO_COINCIDE_ZIP, (r as ResultadoExtraccion.Error).motivo)
        assertEquals("", salida)
    }

    @Test
    fun K49_sondaA2_cp437NoSeTomaPorUtf8() {
        val nUtf = "\u00e9.txt".toByteArray(StandardCharsets.UTF_8)
        val nCp = byteArrayOf(0x82.toByte(), '.'.code.toByte(), 't'.code.toByte(), 'x'.code.toByte(), 't'.code.toByte())
        // Orden de la sonda: primero la local CP437 maliciosa, luego la verdadera UTF-8; el indice apunta a la verdadera.
        val a = K49Armador()
        a.local(nCp, 0, 0, k49Crc(MALO), 4, 4, MALO)
        val off = a.o.size().toLong()
        a.local(nUtf, 0x800, 0, k49Crc(BUENO), 5, 5, BUENO)
        val cd = a.o.size().toLong()
        a.central(nUtf, 0x800, 0, k49Crc(BUENO), 5, 5, off)
        a.fin(1, a.o.size() - cd, cd)
        val (r, salida) = k49Probar(a.o.toByteArray(), "\u00e9.txt")
        assertTrue(r is ResultadoExtraccion.Exito)
        assertEquals("bueno", salida)
        // Si el indice apunta a la entrada CP437 (0x82) diciendo "é" en UTF-8, los bytes no coinciden: se rechaza.
        val b = K49Armador()
        b.local(nCp, 0, 0, k49Crc(MALO), 4, 4, MALO)
        val cd2 = b.o.size().toLong()
        b.central(nUtf, 0x800, 0, k49Crc(MALO), 4, 4, 0)
        b.fin(1, b.o.size() - cd2, cd2)
        val (r2, salida2) = k49Probar(b.o.toByteArray(), "\u00e9.txt")
        k49EsDanado(r2)
        assertEquals("", salida2)
    }

    @Test
    fun K49_sondaB2_storedConTamanoLocalCeroQueEscondeCabecera() {
        val interno = K49Armador().also { it.local(NOM_A, 0, 0, k49Crc(MALO), 4, 4, MALO) }.o.toByteArray()
        val nX = "x.bin".toByteArray()
        val a = K49Armador()
        a.local(nX, 0, 0, 0, 0, 0, interno)
        val off2 = a.o.size().toLong()
        a.local(NOM_A, 0, 0, k49Crc(BUENO), 5, 5, BUENO)
        val cd = a.o.size().toLong()
        a.central(nX, 0, 0, k49Crc(interno), interno.size.toLong(), interno.size.toLong(), 0)
        a.central(NOM_A, 0, 0, k49Crc(BUENO), 5, 5, off2)
        a.fin(2, a.o.size() - cd, cd)
        val zip = a.o.toByteArray()
        val (r, salida) = k49Probar(zip, "a.txt")
        assertEquals(ResultadoExtraccion.Exito(5, k49Crc(BUENO)), r)
        assertEquals("bueno", salida)
        // Un indice que apunte a la cabecera escondida (offset 35, dentro de x.bin) no coincide en CRC con el contenido.
        val b = K49Armador()
        b.local(nX, 0, 0, 0, 0, 0, interno)
        val cd2 = b.o.size().toLong()
        b.central(NOM_A, 0, 0, k49Crc(BUENO), 5, 5, 35)
        b.fin(1, b.o.size() - cd2, cd2)
        val (r2, salida2) = k49Probar(b.o.toByteArray(), "a.txt")
        k49EsDanado(r2)
        assertEquals("MALO", salida2) // se escribio antes de poder comparar; quien llama descarta la salida ante un error
    }

    @Test
    fun K49_sondaE_metodoDelIndiceDistintoDelLocalDaDanado() {
        val d = "hola mundo hola mundo".toByteArray()
        val z = k49Deflate(d)
        val a = K49Armador()
        a.local(NOM_A, 0, 8, k49Crc(d), z.size.toLong(), d.size.toLong(), z)
        val cd = a.o.size().toLong()
        a.central(NOM_A, 0, 0, k49Crc(d), z.size.toLong(), d.size.toLong(), 0)
        a.fin(1, a.o.size() - cd, cd)
        val (r, salida) = k49Probar(a.o.toByteArray(), "a.txt")
        k49EsDanado(r)
        assertEquals(MOTIVO_NO_COINCIDE_ZIP, (r as ResultadoExtraccion.Error).motivo)
        assertEquals("", salida)
    }

    @Test
    fun K49_extractor_storedConDataDescriptorSeRechaza() {
        val d = "contenido".toByteArray()
        val a = K49Armador()
        a.local(NOM_A, 8, 0, 0, 0, 0, d)
        a.descriptor(k49Crc(d), d.size.toLong(), d.size.toLong())
        val cd = a.o.size().toLong()
        a.central(NOM_A, 8, 0, k49Crc(d), d.size.toLong(), d.size.toLong(), 0)
        a.fin(1, a.o.size() - cd, cd)
        val (r, _) = k49Probar(a.o.toByteArray(), "a.txt")
        // ZipInputStream no admite STORED con descriptor: se informa como error y no se entrega contenido sin verificar.
        assertTrue("$r", r is ResultadoExtraccion.Error)
    }

    @Test
    fun K49_extractor_crcIncorrectoEnElDescriptorSeRechaza() {
        val d = "hola mundo hola mundo".toByteArray()
        val z = k49Deflate(d)
        val a = K49Armador()
        a.local(NOM_A, 8, 8, 0, 0, 0, z)
        a.descriptor(k49Crc(d) xor 1, z.size.toLong(), d.size.toLong())
        val cd = a.o.size().toLong()
        a.central(NOM_A, 8, 8, k49Crc(d), z.size.toLong(), d.size.toLong(), 0)
        a.fin(1, a.o.size() - cd, cd)
        val (r, _) = k49Probar(a.o.toByteArray(), "a.txt")
        k49EsDanado(r)
    }

    @Test
    fun K49_extractor_deflateConDescriptorCorrectoFunciona() {
        val d = "hola mundo hola mundo".toByteArray()
        val z = k49Deflate(d)
        val a = K49Armador()
        a.local(NOM_A, 8, 8, 0, 0, 0, z)
        a.descriptor(k49Crc(d), z.size.toLong(), d.size.toLong())
        val cd = a.o.size().toLong()
        a.central(NOM_A, 8, 8, k49Crc(d), z.size.toLong(), d.size.toLong(), 0)
        a.fin(1, a.o.size() - cd, cd)
        val (r, salida) = k49Probar(a.o.toByteArray(), "a.txt")
        assertEquals(ResultadoExtraccion.Exito(d.size.toLong(), k49Crc(d)), r)
        assertEquals("hola mundo hola mundo", salida)
    }

    @Test
    fun K49_extractor_crcDelIndiceDistintoDelLocalDaDanado() {
        val a = K49Armador()
        a.local(NOM_A, 0, 0, k49Crc(BUENO), 5, 5, BUENO) // la cabecera local es coherente con su contenido
        val cd = a.o.size().toLong()
        a.central(NOM_A, 0, 0, k49Crc(BUENO) xor 0x10, 5, 5, 0) // pero el indice dice otro CRC
        a.fin(1, a.o.size() - cd, cd)
        val (r, _) = k49Probar(a.o.toByteArray(), "a.txt")
        k49EsDanado(r)
        assertEquals(MOTIVO_NO_COINCIDE_ZIP, (r as ResultadoExtraccion.Error).motivo)
    }

    @Test
    fun K49_extractor_tamanoDelIndiceDistintoDelRealDaDanado() {
        val a = K49Armador()
        a.local(NOM_A, 0, 0, k49Crc(BUENO), 5, 5, BUENO)
        val cd = a.o.size().toLong()
        a.central(NOM_A, 0, 0, k49Crc(BUENO), 5, 9, 0)
        a.fin(1, a.o.size() - cd, cd)
        val (r, _) = k49Probar(a.o.toByteArray(), "a.txt")
        k49EsDanado(r)
    }

    @Test
    fun K49_nombres_extensionPermitidaConEntradasRaras() {
        assertEquals(".bin", extensionPermitidaZip("a.t/xt")) // el punto esta en una carpeta, no en el nombre
        assertEquals(".bin", extensionPermitidaZip("a.t\\xt"))
        assertEquals(".bin", extensionPermitidaZip("a.tx\u0000t"))
        assertEquals(".bin", extensionPermitidaZip("a.txt\u0000"))
        assertEquals(".pdf", extensionPermitidaZip("INFORME.PDF"))
        assertEquals(".bin", extensionPermitidaZip("a.t\u00e1")) // no ASCII
        assertEquals(".bin", extensionPermitidaZip("a.\u0442\u0445\u0442"))
        assertEquals(".bin", extensionPermitidaZip(".."))
        assertEquals(".bin", extensionPermitidaZip("../.."))
        assertEquals(".bin", extensionPermitidaZip("a."))
        assertEquals(".bin", extensionPermitidaZip("sinextension"))
        assertEquals(".bin", extensionPermitidaZip("virus.exe"))
        assertEquals(".bin", extensionPermitidaZip("a. txt"))
        assertEquals(".txt", extensionPermitidaZip("../../x/a.Txt"))
        assertEquals(".py", extensionPermitidaZip("src/Main.PY"))
        assertEquals(".bin", extensionPermitidaZip(""))
    }

    @Test
    fun K49_nombres_nombreVisibleDeConEntradasRaras() {
        assertEquals("a.txt", nombreVisibleDe("x/y/a.txt"))
        assertEquals("a.txt", nombreVisibleDe("x\\y\\a.txt"))
        assertEquals("..", nombreVisibleDe("../.."))
        assertEquals("a<U+0000>.txt", nombreVisibleDe("d/a\u0000.txt"))
        assertEquals("<U+202E>txt.exe", nombreVisibleDe("\u202Etxt.exe"))
        assertEquals("\u00f1and\u00fa.TXT", nombreVisibleDe("c/\u00f1and\u00fa.TXT"))
        assertEquals("archivo", nombreVisibleDe(""))
        assertEquals("archivo", nombreVisibleDe("/"))
        assertEquals("carpeta", nombreVisibleDe("a/carpeta/"))
        assertEquals(255, nombreVisibleDe("x".repeat(400) + ".txt").length)
    }

    /** Flujo sintético de ceros: no ocupa memoria. */
    private class Ceros(private var falta: Long) : InputStream() {
        override fun read(): Int = if (falta > 0) { falta--; 0 } else -1
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (falta <= 0) return -1
            val n = minOf(len.toLong(), falta).toInt()
            java.util.Arrays.fill(b, off, off + n, 0)
            falta -= n
            return n
        }
        override fun skip(n: Long): Long {
            val k = minOf(n, falta)
            falta -= k
            return k
        }
    }

    @Test
    fun K49_extractor_entradaPequenaDetrasDeUnaStoredDe60MiB() {
        val grande = 60L * 1024 * 1024
        val bloque = ByteArray(1 shl 16)
        val crcGrande = CRC32().also { c -> var f = grande; while (f > 0) { val k = minOf(f, bloque.size.toLong()).toInt(); c.update(bloque, 0, k); f -= k } }.value
        val nGrande = "grande.bin".toByteArray()
        val a = K49Armador()
        a.local(nGrande, 0, 0, crcGrande, grande, grande, ByteArray(0))
        val parte1 = a.o.toByteArray()
        a.o.reset()
        val off2 = parte1.size + grande
        a.local(NOM_A, 0, 0, k49Crc(BUENO), 5, 5, BUENO)
        val cd = off2 + a.o.size()
        val inicioDir = a.o.size()
        a.central(nGrande, 0, 0, crcGrande, grande, grande, 0)
        a.central(NOM_A, 0, 0, k49Crc(BUENO), 5, 5, off2)
        a.fin(2, (a.o.size() - inicioDir).toLong(), cd)
        val parte3 = a.o.toByteArray()
        fun flujo(): InputStream =
            SequenceInputStream(SequenceInputStream(ByteArrayInputStream(parte1), Ceros(grande)), ByteArrayInputStream(parte3))
        val indice = leerIndiceZip(flujo())
        assertTrue("$indice", indice is ResultadoIndice.Exito)
        val obj = (indice as ResultadoIndice.Exito).entradas.first { it.nombre == "a.txt" }
        assertEquals(off2, obj.offsetLocal)
        val salida = ByteArrayOutputStream()
        val r = extraerEntrada(flujo(), obj, salida)
        assertEquals(ResultadoExtraccion.Exito(5, k49Crc(BUENO)), r)
        assertEquals("bueno", salida.toString("UTF-8"))
    }

    @Test
    fun K49_extractor_flujoQueTerminaAntesDelOffsetDaDanado() {
        val a = K49Armador()
        a.local(NOM_A, 0, 0, k49Crc(BUENO), 5, 5, BUENO)
        val cd = a.o.size().toLong()
        a.central(NOM_A, 0, 0, k49Crc(BUENO), 5, 5, 0)
        a.fin(1, a.o.size() - cd, cd)
        val zip = a.o.toByteArray()
        val obj = (leerIndiceZip(ByteArrayInputStream(zip)) as ResultadoIndice.Exito).entradas[0].copy(offsetLocal = 1_000)
        val r = extraerEntrada(ByteArrayInputStream(zip), obj, ByteArrayOutputStream())
        assertEquals(ResultadoExtraccion.Error(CodigoErrorExtraccion.DANADO, MOTIVO_NO_COINCIDE_ZIP), r)
    }

    @Test
    fun K49_extractor_marcaUtf8NoImportaSiElNombreEsAscii() {
        // Central con marca UTF-8 y local sin ella (y al reves): nombre ASCII, se acepta.
        for ((flagsLocal, flagsCentral) in listOf(0 to 0x800, 0x800 to 0)) {
            val a = K49Armador()
            a.local(NOM_A, flagsLocal, 0, k49Crc(BUENO), 5, 5, BUENO)
            val cd = a.o.size().toLong()
            a.central(NOM_A, flagsCentral, 0, k49Crc(BUENO), 5, 5, 0)
            a.fin(1, a.o.size() - cd, cd)
            val (r, salida) = k49Probar(a.o.toByteArray(), "a.txt")
            assertEquals(ResultadoExtraccion.Exito(5, k49Crc(BUENO)), r)
            assertEquals("bueno", salida)
        }
        // Con bytes no ASCII la marca debe coincidir.
        val nUtf = "\u00e9.txt".toByteArray(StandardCharsets.UTF_8)
        val b = K49Armador()
        b.local(nUtf, 0, 0, k49Crc(BUENO), 5, 5, BUENO)
        val cd = b.o.size().toLong()
        b.central(nUtf, 0x800, 0, k49Crc(BUENO), 5, 5, 0)
        b.fin(1, b.o.size() - cd, cd)
        k49EsDanado(k49Probar(b.o.toByteArray(), "\u00e9.txt").first)
    }
}
