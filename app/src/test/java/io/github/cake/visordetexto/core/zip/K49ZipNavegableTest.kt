package io.github.cake.visordetexto.core.zip

import io.github.cake.visordetexto.core.documento.CodigoError
import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.documento.ResultadoLectura
import io.github.cake.visordetexto.core.documento.Tabla
import io.github.cake.visordetexto.core.documento.lectores.LectorZip
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

private fun k49Zip(vararg entradas: Pair<String, ByteArray>): ByteArray {
    val salida = ByteArrayOutputStream()
    ZipOutputStream(salida).use { zip ->
        for ((nombre, datos) in entradas) {
            zip.putNextEntry(ZipEntry(nombre))
            zip.write(datos)
            zip.closeEntry()
        }
    }
    return salida.toByteArray()
}

private fun k49Texto(s: String) = s.toByteArray(Charsets.UTF_8)

private fun k49Indice(zip: ByteArray, limites: Limites = Limites()): ResultadoIndice.Exito {
    val r = leerIndiceZip(ByteArrayInputStream(zip), limites)
    assertTrue("se esperaba exito: $r", r is ResultadoIndice.Exito)
    return r as ResultadoIndice.Exito
}

private fun k49Entrada(zip: ByteArray, nombre: String, ocurrencia: Int = 0): EntradaZip =
    k49Indice(zip).entradas.first { it.nombre == nombre && it.ocurrencia == ocurrencia }

private fun k49Extraer(
    zip: ByteArray,
    objetivo: EntradaZip,
    limites: LimitesExtraccion = LimitesExtraccion(),
    salida: OutputStream = ByteArrayOutputStream(),
): ResultadoExtraccion = extraerEntrada(ByteArrayInputStream(zip), objetivo, salida, limites)

/** Posiciones de los registros del directorio central (PK 01 02). */
private fun k49Centrales(zip: ByteArray): List<Int> {
    val r = ArrayList<Int>()
    for (i in 0..zip.size - 4) {
        if (zip[i] == 0x50.toByte() && zip[i + 1] == 0x4B.toByte() && zip[i + 2] == 1.toByte() && zip[i + 3] == 2.toByte()) r.add(i)
    }
    return r
}

private fun k49Reemplazar(zip: ByteArray, de: String, a: String): ByteArray {
    require(de.length == a.length)
    val copia = zip.copyOf()
    val b = de.toByteArray(Charsets.ISO_8859_1)
    val c = a.toByteArray(Charsets.ISO_8859_1)
    for (i in 0..copia.size - b.size) {
        if ((b.indices).all { copia[i + it] == b[it] }) for (k in c.indices) copia[i + k] = c[k]
    }
    return copia
}

class K49ZipNavegableTest {

    @Test
    fun K49_arbol_carpetasImplicitasOrdenYConteo() {
        val zip = k49Zip(
            "a/b/c.txt" to k49Texto("c"),
            "a/B.txt" to k49Texto("b"),
            "a/alfa.txt" to k49Texto("x"),
            "z.txt" to k49Texto("z"),
            "Beta/" to ByteArray(0),
            "dir\\win.txt" to k49Texto("w"),
            "Archivo.md" to k49Texto("m"),
        )
        val entradas = k49Indice(zip).entradas
        val raiz = contenidoDeCarpeta(entradas, "")
        assertEquals(
            listOf("a", "Beta", "dir", "Archivo.md", "z.txt"),
            raiz.map { it.nombre },
        )
        val a = raiz[0] as ElementoCarpeta.Subcarpeta
        assertEquals("a", a.ruta)
        assertEquals(3, a.elementos) // subcarpeta b, alfa.txt y B.txt
        assertEquals(0, (raiz[1] as ElementoCarpeta.Subcarpeta).elementos)
        assertEquals("dir", raiz[2].ruta) // "\" se normaliza a "/"
        val dentroDeA = contenidoDeCarpeta(entradas, "a")
        assertEquals(listOf("b", "alfa.txt", "B.txt"), dentroDeA.map { it.nombre })
        assertEquals("a/b", dentroDeA[0].ruta)
        assertEquals(listOf("c.txt"), contenidoDeCarpeta(entradas, "a/b").map { it.nombre })
        assertEquals(listOf("win.txt"), contenidoDeCarpeta(entradas, "dir/").map { it.nombre })
    }

    @Test
    fun K49_arbol_migasYRutaPadre() {
        assertEquals(listOf(MigaZip("a", "a"), MigaZip("b", "a/b")), migasDe("a/b"))
        assertEquals(emptyList<MigaZip>(), migasDe(""))
        assertEquals("a", rutaPadre("a/b"))
        assertEquals("", rutaPadre("a"))
        assertEquals("", rutaPadre(""))
        assertEquals("", rutaPadre(RUTA_NO_SEGURAS_ZIP))
        assertEquals(1, migasDe(RUTA_NO_SEGURAS_ZIP).size)
    }

    @Test
    fun K49_arbol_rutasPeligrosasAisladasEnGrupo() {
        val zip = k49Zip(
            "../fuera.txt" to k49Texto("1"),
            "C:\\win\\y.txt" to k49Texto("2"),
            "/abs.txt" to k49Texto("3"),
            "a/../b.txt" to k49Texto("4"),
            "ok/z.txt" to k49Texto("5"),
        )
        val entradas = k49Indice(zip).entradas
        val raiz = contenidoDeCarpeta(entradas, "")
        assertEquals(listOf(NOMBRE_NO_SEGURAS_ZIP, "ok"), raiz.map { it.nombre })
        val grupo = raiz[0] as ElementoCarpeta.Subcarpeta
        assertTrue(grupo.insegura)
        assertEquals(4, grupo.elementos)
        val dentro = contenidoDeCarpeta(entradas, grupo.ruta)
        assertEquals(4, dentro.size)
        assertTrue(dentro.all { it is ElementoCarpeta.Archivo })
        assertTrue(dentro.map { it.nombre }.contains("../fuera.txt"))
        // No se recrean como carpetas: ni ".." ni "C:" ni "a" aparecen en la raiz.
        assertFalse(raiz.any { it.nombre == ".." || it.nombre == "C:" || it.nombre == "a" })
        assertEquals(1, entradas.count { it.observaciones.contains("ruta peligrosa") && it.nombre == "/abs.txt" })
    }

    @Test
    fun K49_arbol_nombresOcultosSeMuestranComoCodigos() {
        val zip = k49Zip("carp\u202Eeta/doc\u0000.txt" to k49Texto("x"))
        val raiz = contenidoDeCarpeta(k49Indice(zip).entradas, "")
        assertEquals("carp<U+202E>eta", raiz[0].nombre)
        val dentro = contenidoDeCarpeta(k49Indice(zip).entradas, raiz[0].ruta)
        assertEquals("doc<U+0000>.txt", dentro[0].nombre)
    }

    @Test
    fun K49_indice_duplicadosTienenOcurrencia() {
        val base = k49Zip("a.txt" to k49Texto("uno"), "b.txt" to k49Texto("dos"))
        val zip = k49Reemplazar(base, "b.txt", "a.txt")
        val ind = k49Indice(zip)
        assertEquals(listOf(0, 1), ind.entradas.map { it.ocurrencia })
        assertEquals(listOf(0, 1), ind.entradas.map { it.posicion })
        assertTrue(ind.entradas.all { it.observaciones.contains("duplicado") })
        val dos = ByteArrayOutputStream()
        val r = k49Extraer(zip, ind.entradas[1], salida = dos)
        assertTrue(r is ResultadoExtraccion.Exito)
        assertEquals("dos", dos.toString("UTF-8"))
        val uno = ByteArrayOutputStream()
        k49Extraer(zip, ind.entradas[0], salida = uno)
        assertEquals("uno", uno.toString("UTF-8"))
    }

    @Test
    fun K49_extractor_copiaBytesYCalculaCrc() {
        val contenido = ByteArray(100_000) { (it * 31 % 251).toByte() }
        val zip = k49Zip("x.txt" to k49Texto("otro"), "dir/ñandú.bin" to contenido)
        val salida = ByteArrayOutputStream()
        val r = k49Extraer(zip, k49Entrada(zip, "dir/ñandú.bin"), salida = salida)
        assertTrue("$r", r is ResultadoExtraccion.Exito)
        r as ResultadoExtraccion.Exito
        assertArrayEquals(contenido, salida.toByteArray())
        assertEquals(contenido.size.toLong(), r.bytesEscritos)
        val crc = CRC32().apply { update(contenido) }
        assertEquals(crc.value, r.crc32)
    }

    @Test
    fun K49_extractor_entradaVaciaFunciona() {
        val zip = k49Zip("vacio.txt" to ByteArray(0))
        val r = k49Extraer(zip, k49Entrada(zip, "vacio.txt"))
        assertEquals(ResultadoExtraccion.Exito(0, 0), r)
    }

    @Test
    fun K49_extractor_limite20MiBConCabeceraQueMiente() {
        val grande = ByteArray(21 * 1024 * 1024)
        val zip = k49Zip("grande.txt" to grande)
        val pos = k49Centrales(zip).single()
        // Cabecera mentirosa: dice 5 bytes sin comprimir (offset 24 del registro central).
        for (k in 0 until 4) zip[pos + 24 + k] = if (k == 0) 5 else 0
        val entrada = k49Entrada(zip, "grande.txt")
        assertEquals(5L, entrada.sinComprimir)
        val salida = ByteArrayOutputStream()
        val r = k49Extraer(zip, entrada, LimitesExtraccion(maxRazonCompresion = 1_000_000), salida)
        assertTrue("$r", r is ResultadoExtraccion.Error)
        r as ResultadoExtraccion.Error
        assertEquals(CodigoErrorExtraccion.LIMITE_EXCEDIDO, r.codigo)
        assertEquals("El archivo supera 20 MiB descomprimido; por reducción de riesgo no se abre.", r.motivo)
        assertTrue("no debe escribir mas de 20 MiB", salida.size() <= 20 * 1024 * 1024)
    }

    @Test
    fun K49_extractor_bombaPorRazonDeCompresion() {
        val zip = k49Zip("bomba.txt" to ByteArray(10 * 1024 * 1024))
        val salida = ByteArrayOutputStream()
        val r = k49Extraer(zip, k49Entrada(zip, "bomba.txt"), salida = salida)
        assertTrue("$r", r is ResultadoExtraccion.Error)
        r as ResultadoExtraccion.Error
        assertEquals(CodigoErrorExtraccion.LIMITE_EXCEDIDO, r.codigo)
        assertTrue(r.motivo.contains("razón de compresión"))
        assertTrue(salida.size() < 10 * 1024 * 1024)
    }

    @Test
    fun K49_extractor_limiteDeEntradasRecorridas() {
        val zip = k49Zip("a" to k49Texto("1"), "b" to k49Texto("2"), "c" to k49Texto("3"))
        val r = k49Extraer(zip, k49Entrada(zip, "c"), LimitesExtraccion(maxEntradasRecorridas = 2))
        assertTrue("$r", r is ResultadoExtraccion.Error)
        assertEquals(CodigoErrorExtraccion.LIMITE_EXCEDIDO, (r as ResultadoExtraccion.Error).codigo)
    }

    @Test
    fun K49_extractor_limiteDeBytesComprimidos() {
        val ruido = ByteArray(200_000).also { java.util.Random(7).nextBytes(it) }
        val zip = k49Zip("a.bin" to ruido, "b.txt" to k49Texto("fin"))
        val r = k49Extraer(zip, k49Entrada(zip, "b.txt"), LimitesExtraccion(maxBytesComprimidos = 50_000))
        assertTrue("$r", r is ResultadoExtraccion.Error)
        assertEquals(CodigoErrorExtraccion.LIMITE_EXCEDIDO, (r as ResultadoExtraccion.Error).codigo)
    }

    @Test
    fun K49_extractor_rechazaEntradaCifrada() {
        val zip = k49Zip("secreto.txt" to k49Texto("hola"))
        zip[k49Centrales(zip).single() + 8] = (zip[k49Centrales(zip).single() + 8].toInt() or 1).toByte()
        val entrada = k49Entrada(zip, "secreto.txt")
        assertTrue(entrada.cifrado)
        val salida = ByteArrayOutputStream()
        val r = k49Extraer(zip, entrada, salida = salida)
        assertTrue("$r", r is ResultadoExtraccion.Error)
        assertEquals(CodigoErrorExtraccion.CIFRADO, (r as ResultadoExtraccion.Error).codigo)
        assertEquals(0, salida.size())
    }

    @Test
    fun K49_extractor_rechazaCarpetaYMetodoNoSoportado() {
        val zip = k49Zip("d/" to ByteArray(0), "e.txt" to k49Texto("hola"))
        val carpeta = k49Extraer(zip, k49Entrada(zip, "d/"))
        assertEquals(CodigoErrorExtraccion.CARPETA, (carpeta as ResultadoExtraccion.Error).codigo)
        val pos = k49Centrales(zip)[1]
        zip[pos + 10] = 14 // metodo LZMA
        val raro = k49Extraer(zip, k49Entrada(zip, "e.txt"))
        assertEquals(CodigoErrorExtraccion.NO_SOPORTADO, (raro as ResultadoExtraccion.Error).codigo)
    }

    @Test
    fun K49_extractor_nombreQueNoEstaDaNoEncontrado() {
        val zip = k49Zip("a.txt" to k49Texto("hola"))
        val falsa = k49Entrada(zip, "a.txt").copy(nombre = "otro.txt")
        val r = k49Extraer(zip, falsa)
        assertEquals(
            ResultadoExtraccion.Error(CodigoErrorExtraccion.NO_ENCONTRADO, "No se encontró el archivo dentro del ZIP"),
            r,
        )
        val segunda = k49Entrada(zip, "a.txt").copy(ocurrencia = 1)
        assertEquals(CodigoErrorExtraccion.NO_ENCONTRADO, (k49Extraer(zip, segunda) as ResultadoExtraccion.Error).codigo)
    }

    @Test
    fun K49_extractor_zipTruncadoDaError() {
        val zip = k49Zip("a.bin" to ByteArray(50_000).also { java.util.Random(3).nextBytes(it) })
        val entrada = k49Entrada(zip, "a.bin")
        val cortado = zip.copyOf(zip.size / 2)
        val r = k49Extraer(cortado, entrada)
        assertTrue("$r", r is ResultadoExtraccion.Error)
        assertEquals(CodigoErrorExtraccion.DANADO, (r as ResultadoExtraccion.Error).codigo)
        assertTrue(leerIndiceZip(ByteArrayInputStream(cortado)) is ResultadoIndice.Error)
    }

    @Test
    fun K49_extractor_crcIncorrectoDaArchivoDanado() {
        val salida = ByteArrayOutputStream()
        ZipOutputStream(salida).use { zip ->
            val datos = k49Texto("contenido almacenado sin comprimir")
            val e = ZipEntry("s.txt")
            e.method = ZipEntry.STORED
            e.size = datos.size.toLong()
            e.compressedSize = datos.size.toLong()
            e.crc = CRC32().apply { update(datos) }.value
            zip.putNextEntry(e)
            zip.write(datos)
            zip.closeEntry()
        }
        val zip = salida.toByteArray()
        val entrada = k49Entrada(zip, "s.txt")
        // Se altera un byte del contenido (justo despues de la cabecera local de 30 bytes + nombre).
        zip[30 + 5 + 3] = (zip[30 + 5 + 3].toInt() xor 0x55).toByte()
        val r = k49Extraer(zip, entrada)
        assertTrue("$r", r is ResultadoExtraccion.Error)
        r as ResultadoExtraccion.Error
        assertEquals(CodigoErrorExtraccion.DANADO, r.codigo)
        assertTrue(r.motivo.startsWith("Archivo dañado"))
    }

    @Test
    fun K49_extractor_errorDeEscrituraSeInforma() {
        val zip = k49Zip("a.txt" to k49Texto("hola"))
        val rota = object : OutputStream() {
            override fun write(b: Int) = throw IOException("disco lleno")
        }
        val r = k49Extraer(zip, k49Entrada(zip, "a.txt"), salida = rota)
        assertEquals(CodigoErrorExtraccion.ERROR_ESCRITURA, (r as ResultadoExtraccion.Error).codigo)
    }

    @Test
    fun K49_lectorZip_mantieneLaMismaTablaYAvisos() {
        val base = k49Zip("a.txt" to k49Texto("x"), "b.txt" to k49Texto("y"), "../m.txt" to k49Texto("z"), "d/" to ByteArray(0))
        val zip = k49Reemplazar(base, "b.txt", "a.txt")
        val r = LectorZip().leer(ByteArrayInputStream(zip), Limites())
        assertTrue(r is ResultadoLectura.Exito)
        val doc = (r as ResultadoLectura.Exito).documento
        val filas = (doc.bloques[2] as Tabla).filas.map { f -> f.map { c -> c.tramos.joinToString("") { it.texto } } }
        assertEquals(listOf("Nombre", "Tamaño", "Comprimido", "Fecha", "Observaciones"), filas[0])
        assertEquals("a.txt", filas[1][0])
        assertEquals("duplicado", filas[1][4])
        assertEquals("duplicado", filas[2][4])
        assertEquals("ruta peligrosa", filas[3][4])
        assertEquals(listOf("d/", "-", "-"), filas[4].take(3))
        val avisos = doc.avisos.map { it.detalle }
        assertEquals(listOf("ruta peligrosa: 1 entradas", "duplicado: 2 entradas"), avisos)
        // El indice compartido da las mismas observaciones que la tabla.
        val ind = k49Indice(zip)
        assertEquals(ind.entradas.map { it.observaciones.joinToString(", ") }, filas.drop(1).map { it[4] })
        assertNotNull(ind.avisos)
        assertEquals(CodigoError.DANADO, (leerIndiceZip(ByteArrayInputStream(ByteArray(10))) as ResultadoIndice.Error).codigo)
    }
}
