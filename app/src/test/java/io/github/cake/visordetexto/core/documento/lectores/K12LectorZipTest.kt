package io.github.cake.visordetexto.core.documento.lectores

import io.github.cake.visordetexto.core.documento.CodigoError
import io.github.cake.visordetexto.core.documento.Documento
import io.github.cake.visordetexto.core.documento.Encabezado
import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.documento.Parrafo
import io.github.cake.visordetexto.core.documento.ResultadoLectura
import io.github.cake.visordetexto.core.documento.Tabla
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Calendar
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Entrada de un ZIP armado a mano (solo directorio central y una cabecera local mínima). */
private class K12Entrada(
    val nombre: ByteArray,
    val flags: Int = 0,
    val metodo: Int = 8,
    val comprimido: Long = 10,
    val sinComprimir: Long = 10,
    val dia: Int = (44 shl 9) or (5 shl 5) or 17,
    val hora: Int = (13 shl 11) or (45 shl 5),
) {
    constructor(nombre: String, flags: Int = 0, comprimido: Long = 10, sinComprimir: Long = 10) :
        this(nombre.toByteArray(Charsets.UTF_8), flags or 0x800, 8, comprimido, sinComprimir)
}

private fun k12Manual(entradas: List<K12Entrada>, comentario: ByteArray = ByteArray(0)): ByteArray {
    val salida = ByteArrayOutputStream()
    fun b(n: Int) = ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN)
    val offsets = ArrayList<Int>()
    for (e in entradas) {
        offsets.add(salida.size())
        val h = b(30)
        h.putInt(0x04034B50).putShort(20).putShort(e.flags.toShort()).putShort(e.metodo.toShort())
        h.putShort(0).putShort(0).putInt(0).putInt(0).putInt(0).putShort(e.nombre.size.toShort()).putShort(0)
        salida.write(h.array())
        salida.write(e.nombre)
    }
    val inicioDir = salida.size()
    entradas.forEachIndexed { i, e ->
        val h = b(46)
        h.putInt(0x02014B50).putShort(20).putShort(20).putShort(e.flags.toShort()).putShort(e.metodo.toShort())
        h.putShort(e.hora.toShort()).putShort(e.dia.toShort()).putInt(0)
        h.putInt(e.comprimido.toInt()).putInt(e.sinComprimir.toInt())
        h.putShort(e.nombre.size.toShort()).putShort(0).putShort(0).putShort(0).putShort(0).putInt(0)
        h.putInt(offsets[i])
        salida.write(h.array())
        salida.write(e.nombre)
    }
    val tamDir = salida.size() - inicioDir
    val f = b(22)
    f.putInt(0x06054B50).putShort(0).putShort(0).putShort(entradas.size.toShort()).putShort(entradas.size.toShort())
    f.putInt(tamDir).putInt(inicioDir).putShort(comentario.size.toShort())
    salida.write(f.array())
    salida.write(comentario)
    return salida.toByteArray()
}

private fun k12Leer(bytes: ByteArray, limites: Limites = Limites()): ResultadoLectura =
    LectorZip().leer(ByteArrayInputStream(bytes), limites)

private fun k12Doc(bytes: ByteArray, limites: Limites = Limites()): Documento {
    val r = k12Leer(bytes, limites)
    assertTrue("se esperaba éxito: $r", r is ResultadoLectura.Exito)
    return (r as ResultadoLectura.Exito).documento
}

private fun k12Filas(d: Documento): List<List<String>> =
    (d.bloques[2] as Tabla).filas.map { fila -> fila.map { c -> c.tramos.joinToString("") { it.texto } } }

private fun k12Obs(d: Documento, nombre: String): String = k12Filas(d).first { it[0] == nombre }[4]

private fun k12Aviso(d: Documento, prefijo: String) = d.avisos.any { it.detalle.startsWith(prefijo) }

private fun k12ZipReal(vararg nombres: String): ByteArray {
    val s = ByteArrayOutputStream()
    ZipOutputStream(s).use { z ->
        for (n in nombres) {
            z.putNextEntry(ZipEntry(n))
            if (!n.endsWith("/")) z.write("hola mundo hola mundo".toByteArray())
            z.closeEntry()
        }
    }
    return s.toByteArray()
}

class K12LectorZipTest {
    @Test
    fun K12_resumenYTabla_tresArchivosYUnaCarpeta() {
        val fecha = Calendar.getInstance().apply { clear(); set(2024, Calendar.MAY, 17, 13, 45, 20) }.timeInMillis
        val s = ByteArrayOutputStream()
        ZipOutputStream(s).use { z ->
            for (n in listOf("carpeta/", "a.txt", "carpeta/b.txt", "c.bin")) {
                val e = ZipEntry(n)
                e.time = fecha
                z.putNextEntry(e)
                if (!n.endsWith("/")) z.write(ByteArray(2048) { 'x'.code.toByte() })
                z.closeEntry()
            }
        }
        val d = k12Doc(s.toByteArray())
        assertEquals("Contenido del archivo ZIP", (d.bloques[0] as Encabezado).tramos[0].texto)
        assertEquals(1, (d.bloques[0] as Encabezado).nivel)
        val resumen = (d.bloques[1] as Parrafo).tramos[0].texto
        assertTrue(resumen, resumen.startsWith("3 archivos, 1 carpetas."))
        assertTrue(resumen, resumen.contains("6,0 KiB"))
        val filas = k12Filas(d)
        assertEquals(listOf("Nombre", "Tamaño", "Comprimido", "Fecha", "Observaciones"), filas[0])
        assertEquals(5, filas.size)
        assertEquals(listOf("carpeta/", "-", "-", "2024-05-17 13:45", ""), filas[1])
        assertEquals("a.txt", filas[2][0])
        assertEquals("2,0 KiB", filas[2][1])
        assertEquals("2024-05-17 13:45", filas[2][3])
        assertEquals("carpeta/b.txt", filas[3][0])
        assertTrue((d.bloques[2] as Tabla).primeraFilaEsEncabezado)
        assertTrue(d.avisos.isEmpty())
    }

    @Test
    fun K12_nombreUtf8ConBit11_leeEnie() {
        val d = k12Doc(k12Manual(listOf(K12Entrada("año.txt"))))
        assertEquals("año.txt", k12Filas(d)[1][0])
        val real = k12Doc(k12ZipReal("niño/", "señal.txt"))
        assertEquals("señal.txt", k12Filas(real)[2][0])
    }

    @Test
    fun K12_nombreCp437SinBit11_leeEnie() {
        // 0xA4 es la ñ en CP437.
        val nombre = byteArrayOf('a'.code.toByte(), 0xA4.toByte(), 'o'.code.toByte())
        val d = k12Doc(k12Manual(listOf(K12Entrada(nombre))))
        assertEquals("añ" + "o", k12Filas(d)[1][0])
    }

    @Test
    fun K12_observacion_rutaPeligrosa() {
        val nombres = listOf("../x.txt", "a/../b", "..\\y", "/etc/passwd", "\\raiz", "C:\\win.txt", "seguro..txt")
        val d = k12Doc(k12Manual(nombres.map { K12Entrada(it) }))
        for (n in nombres.dropLast(1)) assertTrue(n, k12Obs(d, n).contains("ruta peligrosa"))
        assertEquals("", k12Obs(d, "seguro..txt"))
        assertEquals(1, d.avisos.count { it.detalle.startsWith("ruta peligrosa") })
        assertTrue(d.avisos.first { it.detalle.startsWith("ruta peligrosa") }.detalle.contains("6"))
    }

    @Test
    fun K12_observacion_cifrado() {
        val d = k12Doc(k12Manual(listOf(K12Entrada("sec.txt", flags = 1), K12Entrada("ok.txt"))))
        assertEquals("cifrado", k12Obs(d, "sec.txt"))
        assertEquals("", k12Obs(d, "ok.txt"))
        assertTrue(k12Aviso(d, "cifrado"))
    }

    @Test
    fun K12_observacion_posibleBomba_sinDescomprimir() {
        val dosGib = 0x80000000L
        val d = k12Doc(k12Manual(listOf(K12Entrada("ceros.bin", comprimido = 2_000_000, sinComprimir = dosGib))))
        assertEquals("posible bomba", k12Obs(d, "ceros.bin"))
        assertTrue(k12Aviso(d, "posible bomba"))
        // Más de 1 GiB sin comprimir: aviso global. El archivo real mide unos cientos de bytes.
        assertTrue(d.avisos.any { it.detalle.contains("1 GiB") })
        // Una entrada pequeña o con razón baja no es bomba.
        val ok = k12Doc(
            k12Manual(
                listOf(
                    K12Entrada("peq.bin", comprimido = 1, sinComprimir = 500_000),
                    K12Entrada("normal.bin", comprimido = 2_000_000, sinComprimir = 3_000_000),
                ),
            ),
        )
        assertTrue(ok.avisos.isEmpty())
    }

    @Test
    fun K12_observacion_nombreEngannoso() {
        val nombres = listOf("doc\u202Egpj.exe", "z\u200Bw.txt", "ctl\u0007.txt", "iso\u2067x.txt")
        val d = k12Doc(k12Manual(nombres.map { K12Entrada(it) }))
        val filas = k12Filas(d)
        for (i in nombres.indices) assertTrue(filas[i + 1][4], filas[i + 1][4].contains("nombre engañoso"))
        assertTrue(filas[1][0].contains("<U+202E>"))
        assertEquals(1, d.avisos.count { it.detalle.startsWith("nombre engañoso") })
    }

    @Test
    fun K12_observacion_dobleExtensionEjecutable() {
        val d = k12Doc(
            k12Manual(
                listOf("factura.pdf.exe", "foto.jpg.SCR", "x.txt.js", "setup.exe", "a.tar.gz", ".bashrc.exe")
                    .map { K12Entrada(it) },
            ),
        )
        assertEquals("doble extensión ejecutable", k12Obs(d, "factura.pdf.exe"))
        assertEquals("doble extensión ejecutable", k12Obs(d, "foto.jpg.SCR"))
        assertEquals("doble extensión ejecutable", k12Obs(d, "x.txt.js"))
        assertEquals("", k12Obs(d, "setup.exe"))
        assertEquals("", k12Obs(d, "a.tar.gz"))
        assertEquals("", k12Obs(d, ".bashrc.exe"))
        assertEquals(1, d.avisos.count { it.detalle.startsWith("doble extensión") })
    }

    @Test
    fun K12_observacion_duplicado() {
        val d = k12Doc(k12Manual(listOf(K12Entrada("a.txt"), K12Entrada("b.txt"), K12Entrada("a.txt"))))
        val filas = k12Filas(d)
        assertEquals("duplicado", filas[1][4])
        assertEquals("", filas[2][4])
        assertEquals("duplicado", filas[3][4])
        assertEquals(1, d.avisos.count { it.detalle.startsWith("duplicado") })
    }

    @Test
    fun K12_zipAnidado_seListaSinAbrir() {
        val interno = k12ZipReal("secreto.txt")
        val s = ByteArrayOutputStream()
        ZipOutputStream(s).use { z ->
            z.putNextEntry(ZipEntry("interno.zip"))
            z.write(interno)
            z.closeEntry()
        }
        val d = k12Doc(s.toByteArray())
        val filas = k12Filas(d)
        assertEquals(2, filas.size)
        assertEquals("interno.zip", filas[1][0])
    }

    @Test
    fun K12_robustez_bytesBasuraDanado() {
        val basura = ByteArray(5000) { (it * 31 + 7).toByte() }
        assertEquals(CodigoError.DANADO, (k12Leer(basura) as ResultadoLectura.Error).codigo)
        assertEquals(CodigoError.DANADO, (k12Leer(ByteArray(0)) as ResultadoLectura.Error).codigo)
        assertEquals(CodigoError.DANADO, (k12Leer(ByteArray(10)) as ResultadoLectura.Error).codigo)
    }

    @Test
    fun K12_robustez_eocdConOffsetFueraDeRangoDanado() {
        val z = k12Manual(listOf(K12Entrada("a.txt")))
        val eocd = z.size - 22
        // Offset del directorio central (bytes 16..19 del EOCD) fuera del archivo.
        ByteBuffer.wrap(z, eocd + 16, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(0x7FFFFFF0)
        assertEquals(CodigoError.DANADO, (k12Leer(z) as ResultadoLectura.Error).codigo)
        // Tamaño del directorio fuera del archivo.
        val z2 = k12Manual(listOf(K12Entrada("a.txt")))
        ByteBuffer.wrap(z2, z2.size - 22 + 12, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(0x00FFFFF0)
        assertEquals(CodigoError.DANADO, (k12Leer(z2) as ResultadoLectura.Error).codigo)
    }

    @Test
    fun K12_robustez_longitudDeNombreFueraDeRangoDanado() {
        val z = k12Manual(listOf(K12Entrada("a.txt")))
        val dir = z.size - 22 - (46 + 5)
        ByteBuffer.wrap(z, dir + 28, 2).order(ByteOrder.LITTLE_ENDIAN).putShort(60000.toShort())
        assertEquals(CodigoError.DANADO, (k12Leer(z) as ResultadoLectura.Error).codigo)
    }

    @Test
    fun K12_robustez_zipTruncadoNuncaLanzaExcepcion() {
        val z = k12ZipReal("a.txt", "b.txt", "c/")
        for (corte in listOf(0, 1, 10, z.size / 3, z.size / 2, z.size - 30, z.size - 22, z.size - 1)) {
            val r = k12Leer(z.copyOf(corte))
            assertTrue("corte $corte: $r", r is ResultadoLectura.Error || r is ResultadoLectura.Exito)
        }
        assertEquals(CodigoError.DANADO, (k12Leer(z.copyOf(z.size / 2)) as ResultadoLectura.Error).codigo)
    }

    @Test
    fun K12_robustez_comentarioDe65535BytesEncuentraEocd() {
        val comentario = ByteArray(65_535) { 'c'.code.toByte() }
        val d = k12Doc(k12Manual(listOf(K12Entrada("a.txt")), comentario))
        assertEquals("a.txt", k12Filas(d)[1][0])
        // Un comentario que contiene una firma falsa de EOCD no confunde al lector.
        val falso = ByteArray(40) { 'c'.code.toByte() }
        falso[0] = 0x50; falso[1] = 0x4B; falso[2] = 5; falso[3] = 6
        assertEquals("a.txt", k12Filas(k12Doc(k12Manual(listOf(K12Entrada("a.txt")), falso)))[1][0])
    }

    @Test
    fun K12_zip64SinLocalizador_noSoportado() {
        val z = k12Manual(listOf(K12Entrada("a.txt")))
        ByteBuffer.wrap(z, z.size - 22 + 10, 2).order(ByteOrder.LITTLE_ENDIAN).putShort(0xFFFF.toShort())
        val r = k12Leer(z) as ResultadoLectura.Error
        assertEquals(CodigoError.NO_SOPORTADO, r.codigo)
        assertEquals("ZIP64", r.detalle)
    }

    @Test
    fun K12_entradaMayorQueElLimite_limiteExcedido() {
        val z = k12ZipReal("a.txt")
        val r = LectorZip(1000, z.size - 1L).leer(ByteArrayInputStream(z), Limites()) as ResultadoLectura.Error
        assertEquals(CodigoError.LIMITE_EXCEDIDO, r.codigo)
        assertTrue(LectorZip(1000, z.size.toLong()).leer(ByteArrayInputStream(z), Limites()) is ResultadoLectura.Exito)
        // maxBytesEntrada ya no se usa para ZIP.
        assertTrue(k12Leer(z, Limites(maxBytesEntrada = 10)) is ResultadoLectura.Exito)
    }

    @Test
    fun K12_topeDeEntradas_70000CortanConAvisoRapido() {
        val s = ByteArrayOutputStream()
        ZipOutputStream(s).use { z ->
            for (i in 0 until 70_000) {
                z.putNextEntry(ZipEntry("e$i"))
                z.closeEntry()
            }
        }
        val bytes = s.toByteArray()
        val t0 = System.nanoTime()
        val d = k12Doc(bytes, Limites(maxEntradasZip = 10_000))
        val ms = (System.nanoTime() - t0) / 1_000_000
        println("K12 70000 entradas, tope 10000: ${ms} ms")
        assertTrue("tardó $ms ms", ms < 2000)
        assertEquals(10_001, k12Filas(d).size)
        assertTrue(d.avisos.any { it.detalle == "Se muestran 10000 de 70000 entradas" })
    }

    @Test
    fun K12_nombreLargo_seTruncaA255ConPuntosSuspensivos() {
        val largo = "a".repeat(300) + "\u202E"
        val d = k12Doc(k12Manual(listOf(K12Entrada(largo))))
        val nombre = k12Filas(d)[1][0]
        assertEquals(256, nombre.length)
        assertTrue(nombre.endsWith("\u2026"))
        assertTrue(k12Filas(d)[1][4].contains("nombre engañoso"))
    }

    @Test
    fun K12_dobleExtension_jqueryMinJsNoSeMarca() {
        val d = k12Doc(k12Manual(listOf(K12Entrada("jquery.min.js"), K12Entrada("app.bundle.vbs"))))
        assertEquals("", k12Obs(d, "jquery.min.js"))
        assertEquals("", k12Obs(d, "app.bundle.vbs"))
        assertTrue(d.avisos.isEmpty())
    }

    @Test
    fun K12_nombreEngannoso_caracteresOcultosAmpliados() {
        val nombres = listOf("a\u00ADb", "a\u061Cb", "a\u180Eb", "a\u2062b")
        val d = k12Doc(k12Manual(nombres.map { K12Entrada(it) }))
        for (i in nombres.indices) assertTrue(k12Filas(d)[i + 1][4].contains("nombre engañoso"))
    }

    @Test
    fun K12_zipGrande_datosAlmacenadosAntesDelDirectorio() {
        val bloque = ByteArray(1 shl 20)
        val crc = java.util.zip.CRC32().also { it.update(bloque) }.value
        val s = ByteArrayOutputStream()
        ZipOutputStream(s).use { z ->
            for (i in 0 until 20) {
                val e = ZipEntry("datos$i.bin")
                e.method = ZipEntry.STORED
                e.size = bloque.size.toLong()
                e.compressedSize = bloque.size.toLong()
                e.crc = crc
                z.putNextEntry(e)
                z.write(bloque)
                z.closeEntry()
            }
        }
        assertTrue(s.size() > 20 * (1 shl 20))
        val d = k12Doc(s.toByteArray())
        assertEquals(21, k12Filas(d).size)
        assertEquals("datos19.bin", k12Filas(d)[20][0])
        assertEquals("1,0 MiB", k12Filas(d)[1][1])
    }

    @Test
    fun K12_directorioFueraDeLaVentana_limiteExcedido() {
        val z = k12ZipReal(*Array(20) { "archivo$it.txt" })
        val r = LectorZip(100, 1L shl 30).leer(ByteArrayInputStream(z), Limites()) as ResultadoLectura.Error
        assertEquals(CodigoError.LIMITE_EXCEDIDO, r.codigo)
        assertEquals("directorio central demasiado grande", r.detalle)
        // Con una ventana que sí lo contiene, se lista.
        assertTrue(LectorZip(z.size, 1L shl 30).leer(ByteArrayInputStream(z), Limites()) is ResultadoLectura.Exito)
        // Ventana pequeña pero suficiente para el directorio, con el resto del archivo fuera.
        val dirTam = (0 until 20).sumOf { 46 + "archivo$it.txt".length } + 22
        val d = LectorZip(dirTam + 5, 1L shl 30).leer(ByteArrayInputStream(z), Limites())
        assertTrue(d.toString(), d is ResultadoLectura.Exito)
    }

    @Test
    fun K12_offsetLocalFueraDelArchivo_danado() {
        val z = k12Manual(listOf(K12Entrada("a.txt")))
        val dir = z.size - 22 - (46 + 5)
        ByteBuffer.wrap(z, dir + 42, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(z.size)
        assertEquals(CodigoError.DANADO, (k12Leer(z) as ResultadoLectura.Error).codigo)
    }

    @Test
    fun K12_campoZip64Negativo_danado() {
        val nombre = "a.txt".toByteArray()
        val b = ByteBuffer.allocate(30 + 5 + 46 + 5 + 12 + 22).order(ByteOrder.LITTLE_ENDIAN)
        b.putInt(0x04034B50).putShort(20).putShort(0).putShort(0).putShort(0).putShort(0)
        b.putInt(0).putInt(0).putInt(0).putShort(5).putShort(0).put(nombre)
        b.putInt(0x02014B50).putShort(20).putShort(20).putShort(0).putShort(0).putShort(0).putShort(0).putInt(0)
        b.putInt(10).putInt(-1).putShort(5).putShort(12).putShort(0).putShort(0).putShort(0).putInt(0).putInt(0)
        b.put(nombre).putShort(1).putShort(8).putLong(-5L)
        b.putInt(0x06054B50).putShort(0).putShort(0).putShort(1).putShort(1).putInt(46 + 5 + 12).putInt(35)
        b.putShort(0)
        assertEquals(CodigoError.DANADO, (k12Leer(b.array()) as ResultadoLectura.Error).codigo)
    }
}
