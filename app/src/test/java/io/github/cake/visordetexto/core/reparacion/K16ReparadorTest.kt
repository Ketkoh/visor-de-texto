package io.github.cake.visordetexto.core.reparacion

import io.github.cake.visordetexto.core.analisis.CategoriaHallazgo
import io.github.cake.visordetexto.core.analisis.Gravedad
import io.github.cake.visordetexto.core.documento.BloqueCodigo
import io.github.cake.visordetexto.core.documento.Celda
import io.github.cake.visordetexto.core.documento.Documento
import io.github.cake.visordetexto.core.documento.ElementoLista
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.Imagen
import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.documento.Lista
import io.github.cake.visordetexto.core.documento.Metadatos
import io.github.cake.visordetexto.core.documento.Parrafo
import io.github.cake.visordetexto.core.documento.Tabla
import io.github.cake.visordetexto.core.documento.Tramo
import java.io.ByteArrayInputStream
import java.io.Reader
import java.io.StringReader
import java.io.StringWriter
import java.io.Writer
import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class K16ReparadorTest {

    private fun moji(s: String): String = String(s.toByteArray(Charsets.UTF_8), Charsets.ISO_8859_1)

    private fun rep(s: String) = ReparadorMojibake.reparar(s)

    // ---------- A1 ----------

    @Test
    fun K16_a1_reparaCasosBasicos() {
        assertEquals("¿Qué tal?", rep("Â¿QuÃ© tal?").texto)
        assertEquals(2, rep("Â¿QuÃ© tal?").reparaciones)
        assertEquals("ñandú", rep("Ã±andÃº").texto)
        assertEquals("€ 5", rep("â‚¬ 5").texto)
        assertEquals("“hola”", rep("â€œholaâ€\u009D").texto)
    }

    @Test
    fun K16_a1_reparaEmojiDeCuatroBytes() {
        val r = rep("ð\u009F\u0098\u0080")
        assertEquals("😀", r.texto)
        assertEquals(1, r.reparaciones)
    }

    @Test
    fun K16_a1_reparaDoblePasada() {
        val r = rep("ÃƒÂ©")
        assertEquals("é", r.texto)
        assertEquals(1, r.reparaciones)
        assertEquals("é", rep(moji(moji("é"))).texto)
    }

    @Test
    fun K16_a1_contarSospechososCoincideConReparar() {
        val t = "Â¿QuÃ© tal? Ã± y Ãx"
        assertEquals(rep(t).reparaciones, ReparadorMojibake.contarSospechosos(t))
    }

    // ---------- A2 ----------

    @Test
    fun K16_a2_textosLegitimosQuedanIdenticos() {
        val casos = listOf(
            "Él comió", "año", "Ñandú", "©2024", "50 °C", "naïve",
            "São Paulo", "Ã", "hola Ã", "Ãx", "Ã ", "ÃÃ",
        )
        for (c in casos) {
            val r = rep(c)
            assertEquals(c, r.texto)
            assertEquals(0, r.reparaciones)
            assertEquals(0, ReparadorMojibake.contarSospechosos(c))
        }
    }

    @Test
    fun K16_a2_racha_conAsciiPosteriorSeRepara() {
        assertEquals("éx", rep("Ã©x").texto)
        assertEquals("Ãx", rep("Ãx").texto)
    }

    @Test
    fun K16_a2_espanolDe10KbQuedaIgual() {
        val frases = listOf(
            "¿Cómo estás? El niño comió piña en la mañana. ",
            "La canción del año es épica; Él y Ñandú vuelven. ",
            "Dirección: Av. República nº 5, 50 °C ©2024. ",
        )
        val sb = StringBuilder()
        var i = 0
        while (sb.length < 10 * 1024) sb.append(frases[i++ % frases.size])
        val t = sb.toString()
        val r = rep(t)
        assertEquals(t, r.texto)
        assertEquals(0, r.reparaciones)
    }

    @Test
    fun K16_a2_rusoGriegoYEmojisCorrectosQuedanIgual() {
        val textos = listOf(
            "Привет, мир",
            "Γεια σου κόσμε",
            "Hola 😀 👍 🇪🇸",
        )
        for (t in textos) {
            val r = rep(t)
            assertEquals(t, r.texto)
            assertEquals(0, r.reparaciones)
        }
    }

    // ---------- A3 ----------

    @Test
    fun K16_a3_repararDocumentoCubreTodosLosBloques() {
        val m = { s: String -> moji(s) }
        var interior = ElementoLista(listOf(Parrafo(listOf(Tramo(m("ñ"))))))
        repeat(50) { interior = ElementoLista(listOf(Lista(false, listOf(interior)))) }
        val doc = Documento(
            Metadatos(FormatoDocumento.TXT, titulo = m("Título"), autor = "Ana"),
            listOf(
                Parrafo(listOf(Tramo(m("árbol"), enlace = "http://x.test/Ã±"))),
                Tabla(listOf(listOf(Celda(listOf(Tramo(m("é")))))), false),
                Lista(true, listOf(interior)),
                BloqueCodigo(m("café"), "txt"),
                Imagen(m("gráfico")),
            ),
            emptyList(),
        )
        val (nuevo, n) = ReparadorMojibake.repararDocumento(doc)
        assertEquals(6, n) // párrafo, celda, lista profunda, código, título e imagen
        assertEquals("Título", nuevo.metadatos.titulo)
        assertEquals("Ana", nuevo.metadatos.autor)
        val p = nuevo.bloques[0] as Parrafo
        assertEquals("árbol", p.tramos[0].texto)
        assertEquals("http://x.test/Ã±", p.tramos[0].enlace)
        val tabla = nuevo.bloques[1] as Tabla
        assertEquals("é", tabla.filas[0][0].tramos[0].texto)
        var lista = nuevo.bloques[2] as Lista
        var nivel = 0
        while (lista.elementos[0].bloques[0] is Lista) {
            lista = lista.elementos[0].bloques[0] as Lista
            nivel++
        }
        assertEquals(50, nivel)
        assertEquals("ñ", (lista.elementos[0].bloques[0] as Parrafo).tramos[0].texto)
        assertEquals("café", (nuevo.bloques[3] as BloqueCodigo).texto)
        assertEquals("gráfico", (nuevo.bloques[4] as Imagen).textoAlternativo)
        // El original no cambia.
        assertEquals(m("Título"), doc.metadatos.titulo)
    }

    @Test
    fun K16_r2_falsosPositivosAlemanFrances() {
        val intactos = listOf(
            "„ganz groß“", "»groß«", "ÉTÉ !", "AÑ»",
            "Größe »neu«", "Ça va ?",
        )
        for (t in intactos) {
            val r = rep(t)
            assertEquals(t, r.texto)
            assertEquals(0, r.reparaciones)
        }
        assertEquals("привет", rep(moji("привет")).texto)
        assertEquals("пр", rep("Ð¿Ñ€").texto)
        assertEquals("日本", rep("æ—¥æœ¬").texto)
        assertEquals("São", rep("SÃ£o").texto)
        assertEquals("ß", rep("ÃŸ").texto)
    }

    @Test
    fun K16_r2_listaAnidada5000NivelesNoLanza() {
        var interior = ElementoLista(listOf(Parrafo(listOf(Tramo(moji("ñ"))))))
        repeat(5000) { interior = ElementoLista(listOf(Lista(false, listOf(interior)))) }
        val doc = Documento(Metadatos(FormatoDocumento.TXT), listOf(Lista(false, listOf(interior))), emptyList())
        val (_, n) = ReparadorMojibake.repararDocumento(doc)
        assertEquals(0, n)
        assertTrue(DetectorMojibakeDocumento().detectar(doc).isEmpty())
    }

    // ---------- A4 ----------

    @Test
    fun K16_a4_flujoConTrozosPequenosIgualAReparar() {
        val rnd = Random(16)
        val piezas = listOf("hola", " ", "\n", "año", "Él", "x", ", ")
        val palabras = listOf("é", "ñ", "€", "¿", "ú", "😀", "“")
        repeat(200) {
            val sb = StringBuilder()
            repeat(rnd.nextInt(60) + 1) {
                when (rnd.nextInt(4)) {
                    0 -> sb.append(piezas[rnd.nextInt(piezas.size)])
                    1 -> sb.append(moji(palabras[rnd.nextInt(palabras.size)]))
                    2 -> sb.append(moji(moji(palabras[rnd.nextInt(palabras.size)])))
                    else -> sb.append(piezas[rnd.nextInt(piezas.size)])
                }
            }
            val t = sb.toString()
            val esperado = rep(t)
            val w = StringWriter()
            val n = ReparadorMojibake.repararFlujoConTrozo(StringReader(t), w, { false }, 7)
            assertEquals(esperado.texto, w.toString())
            assertEquals(esperado.reparaciones, n)
        }
    }

    // ---------- A5 ----------

    private class Generador(private val patron: String, private val repeticiones: Int) : Reader() {
        private var pos = 0L
        private val total = patron.length.toLong() * repeticiones
        override fun read(cbuf: CharArray, off: Int, len: Int): Int {
            if (pos >= total) return -1
            val n = minOf(len.toLong(), total - pos).toInt()
            for (i in 0 until n) cbuf[off + i] = patron[((pos + i) % patron.length).toInt()]
            pos += n
            return n
        }

        override fun close() {}
    }

    private class Descarte : Writer() {
        var largo = 0L
        override fun write(cbuf: CharArray, off: Int, len: Int) {
            largo += len
        }

        override fun flush() {}
        override fun close() {}
    }

    @Test
    fun K16_a5_flujoDe30MbTerminaEnMenosDe5Segundos() {
        val patron = "Hola Ã© mundo, línea de prueba con texto.\n"
        val repeticiones = (30 * 1024 * 1024) / patron.length
        val w = Descarte()
        val t0 = System.nanoTime()
        val n = ReparadorMojibake.repararFlujo(Generador(patron, repeticiones), w)
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertEquals(repeticiones, n)
        assertTrue("tardo $ms ms", ms < 5000)
        assertTrue(w.largo > 25L * 1024 * 1024)
    }

    @Test
    fun K16_a5_sinAsciiEn2MiBNoLanza() {
        val w = StringWriter()
        val n = ReparadorMojibake.repararFlujo(Generador("Ã©", 1 shl 20), w)
        assertEquals(1 shl 20, w.toString().length)
        assertTrue(n >= 1)
    }

    @Test
    fun K16_a5_canceladoDetieneElFlujo() {
        val w = StringWriter()
        val n = ReparadorMojibake.repararFlujo(StringReader("Ã© hola"), w, { true })
        assertEquals(0, n)
        assertEquals("", w.toString())
    }

    // ---------- A6 ----------

    private fun docConParrafos(vararg t: String) =
        Documento(Metadatos(FormatoDocumento.TXT), t.map { Parrafo(listOf(Tramo(it))) }, emptyList())

    @Test
    fun K16_a6_detectorDocumentoInformaConMuestra() {
        val doc = docConParrafos("Hola Ã© y", "otro Ã± y Ãº")
        val h = DetectorMojibakeDocumento().detectar(doc)
        assertEquals(1, h.size)
        assertEquals("K16_MOJIBAKE", h[0].codigo)
        assertEquals(CategoriaHallazgo.TEXTO_CAMUFLADO, h[0].categoria)
        assertEquals(Gravedad.INFORMATIVO, h[0].gravedad)
        assertEquals(3, h[0].ocurrencias)
        assertEquals("Ã© → é", h[0].muestra)
        assertEquals("Caracteres rotos que se pueden reparar", h[0].titulo)
        assertTrue(h[0].detalle.length <= 300)
    }

    @Test
    fun K16_a6_detectorDocumentoConUnaRachaNoInforma() {
        assertTrue(DetectorMojibakeDocumento().detectar(docConParrafos("Hola Ã© y")).isEmpty())
        assertTrue(DetectorMojibakeDocumento().detectar(docConParrafos("año y Él")).isEmpty())
    }

    @Test
    fun K16_a6_detectorTxtInformaYCuentaRachaEnElBordeDeTrozo() {
        val texto = "abc Ã© def Ã± ghi"
        val bytes = texto.toByteArray(Charsets.UTF_8)
        // La racha "Ã©" ocupa 4 bytes UTF-8; con trozos de 1 a 9 caracteres el borde cae dentro de ella.
        for (trozo in 1..9) {
            val h = DetectorMojibakeTxt(trozo).detectar(ByteArrayInputStream(bytes), Limites())
            assertEquals("trozo $trozo", 1, h.size)
            assertEquals("trozo $trozo", 2, h[0].ocurrencias)
            assertEquals("Ã© → é", h[0].muestra)
            assertEquals("K16_MOJIBAKE", h[0].codigo)
        }
        val h = DetectorMojibakeTxt().detectar(ByteArrayInputStream(bytes), Limites())
        assertEquals(2, h[0].ocurrencias)
        assertEquals(setOf(FormatoDocumento.TXT), DetectorMojibakeTxt().formatos)
    }

    @Test
    fun K16_a6_detectorTxtConUnaRachaONingunaNoInforma() {
        val uno = "abc Ã© def".toByteArray(Charsets.UTF_8)
        assertTrue(DetectorMojibakeTxt().detectar(ByteArrayInputStream(uno), Limites()).isEmpty())
        val limpio = "año Él comió".toByteArray(Charsets.UTF_8)
        assertTrue(DetectorMojibakeTxt().detectar(ByteArrayInputStream(limpio), Limites()).isEmpty())
        val invalido = byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0x41)
        assertTrue(DetectorMojibakeTxt().detectar(ByteArrayInputStream(invalido), Limites()).isEmpty())
    }
}
