package io.github.cake.visordetexto.core.documento.lectores

import io.github.cake.visordetexto.core.documento.BloqueCodigo
import io.github.cake.visordetexto.core.documento.Documento
import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.documento.ResultadoLectura
import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class K11bLectorXmlTest {
    private fun leer(bytes: ByteArray, limites: Limites = Limites()): Documento {
        val r = LectorXml().leer(ByteArrayInputStream(bytes), limites)
        assertTrue("se esperaba Exito: $r", r is ResultadoLectura.Exito)
        return (r as ResultadoLectura.Exito).documento
    }

    private fun leer(s: String, limites: Limites = Limites()) = leer(s.toByteArray(Charsets.UTF_8), limites)

    private fun texto(d: Documento) = (d.bloques.single() as BloqueCodigo).texto

    @Test
    fun K11b_reindentaAnidado() {
        val d = leer("<a><b>hola</b>\n\n\n<c><d/></c></a>")
        assertEquals("<a>\n  <b>hola</b>\n  <c>\n    <d/>\n  </c>\n</a>", texto(d))
        assertEquals("xml", (d.bloques.single() as BloqueCodigo).lenguaje)
        assertEquals("a", d.metadatos.titulo)
        assertTrue(d.avisos.isEmpty())
    }

    @Test
    fun K11b_conservaComentarioCdataPiYAtributos() {
        val d = leer("<?xml version=\"1.0\"?><r x=\"a>b\"><!-- c --><![CDATA[<x>&]]><?pi dato?></r>")
        assertEquals(
            "<?xml version=\"1.0\"?>\n<r x=\"a>b\">\n  <!-- c -->\n  <![CDATA[<x>&]]>\n  <?pi dato?>\n</r>",
            texto(d),
        )
    }

    @Test
    fun K11b_billionLaughsNoSeExpande() {
        val sb = StringBuilder("<?xml version=\"1.0\"?>\n<!DOCTYPE lolz [\n<!ENTITY lol \"lol\">\n")
        for (i in 1..9) {
            val prev = if (i == 1) "lol" else "lol${i - 1}"
            sb.append("<!ENTITY lol$i \"").append("&$prev;".repeat(10)).append("\">\n")
        }
        sb.append("]>\n<lolz>&lol9;</lolz>")
        val entrada = sb.toString()
        val t0 = System.nanoTime()
        val d = leer(entrada)
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertTrue("tardó $ms ms", ms < 100)
        val t = texto(d)
        assertTrue(t.contains("&lol9;"))
        assertTrue(d.avisos.any { it.detalle == "Contiene declaraciones de entidades (no se procesan)" })
        assertTrue(t.length < entrada.length * 2)
    }

    @Test
    fun K11b_entidadExternaNoSeLee() {
        val d = leer("<!DOCTYPE f [<!ENTITY x SYSTEM \"file:///etc/passwd\">]>\n<f>&x;</f>")
        val t = texto(d)
        assertEquals("<!DOCTYPE f [<!ENTITY x SYSTEM \"file:///etc/passwd\">]>\n<f>&x;</f>", t)
        assertFalse(t.contains("root:"))
    }

    @Test
    fun K11b_encodingIso88591() {
        val b = "<?xml version=\"1.0\" encoding=\"ISO-8859-1\"?><a>caf".toByteArray(Charsets.ISO_8859_1) +
            byteArrayOf(0xE9.toByte()) + "</a>".toByteArray(Charsets.ISO_8859_1)
        assertTrue(texto(leer(b)).contains("<a>café</a>"))
    }

    @Test
    fun K11b_bomUtf16Le() {
        val b = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "<a>é</a>".toByteArray(Charsets.UTF_16LE)
        assertEquals("<a>é</a>", texto(leer(b)))
    }

    @Test
    fun K11b_charsetDesconocidoUsaUtf8ConAviso() {
        val d = leer("<?xml version=\"1.0\" encoding=\"NOEXISTE-9\"?><a>x</a>")
        assertTrue(d.avisos.isNotEmpty())
        assertTrue(texto(d).contains("<a>x</a>"))
    }

    @Test
    fun K11b_malFormadoDevuelveOriginal() {
        val original = "<a><b>x</a>"
        val d = leer(original)
        assertEquals(original, texto(d))
        assertTrue(d.avisos.any { it.detalle == "XML mal formado; se muestra sin formato" })
        val d2 = leer("<a><b")
        assertEquals("<a><b", texto(d2))
        assertEquals(1, d2.avisos.size)
    }

    @Test
    fun K11b_cienMilNivelesSinDesbordar() {
        val n = 100_000
        val entrada = "<a>".repeat(n) + "</a>".repeat(n)
        val t0 = System.nanoTime()
        val d = leer(entrada)
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertTrue("tardó $ms ms", ms < 2000)
        assertEquals(entrada, texto(d))
        assertEquals(1, d.avisos.size)
    }

    @Test
    fun K11b_cincoMiBSeReindentan() {
        val sb = StringBuilder("<raiz>")
        var i = 0
        while (sb.length < 5 * 1024 * 1024) {
            sb.append("<item id=\"").append(i++).append("\"><n>valor</n></item>")
        }
        sb.append("</raiz>")
        val t0 = System.nanoTime()
        val d = leer(sb.toString())
        val ms = (System.nanoTime() - t0) / 1_000_000
        println("K11b 5 MiB reindentados en $ms ms")
        assertTrue("tardó $ms ms", ms < 3000)
        assertTrue(texto(d).startsWith("<raiz>\n  <item id=\"0\">\n    <n>valor</n>\n  </item>"))
    }

    @Test
    fun K11b_limiteDeBytes() {
        val r = LectorXml().leer(ByteArrayInputStream(ByteArray(100) { 'a'.code.toByte() }), Limites(maxBytesEntrada = 10))
        assertTrue(r is ResultadoLectura.Error)
    }

    @Test
    fun K11b_doctypesRepetidosNoSonCuadraticos() {
        val entrada = "<!DOCTYPE a>".repeat(400_000) + "<a/>"
        val t0 = System.nanoTime()
        leer(entrada)
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertTrue("tardó $ms ms", ms < 2000)
    }

    @Test
    fun K11b_salidaAcotadaConSangriaProfunda() {
        val sb = StringBuilder("<b>".repeat(60))
        while (sb.length < 5 * 1024 * 1024) sb.append("<b/>")
        sb.append("</b>".repeat(60))
        val entrada = sb.toString()
        val t0 = System.nanoTime()
        val d = leer(entrada)
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertTrue("tardó $ms ms", ms < 3000)
        assertTrue(texto(d).length <= 4L * entrada.length)
        assertEquals(1, d.avisos.size)
    }

    @Test
    fun K11b_crudoMultilineaSeConserva() {
        val d = leer("<a><!--  x\n\n   y  --></a>")
        assertEquals("<a>\n  <!--  x\n\n   y  -->\n</a>", texto(d))
    }

    @Test
    fun K11b_originalConservaCrlf() {
        val original = "<a>\r\n<b>\r\n</a>"
        assertEquals(original, texto(leer(original)))
    }

    @Test
    fun K11b_tituloTruncado() {
        val d = leer("<" + "n".repeat(500) + "/>")
        assertEquals(200, d.metadatos.titulo!!.length)
    }

    @Test
    fun K11b_sinCerrarDaOriginalConAviso() {
        for (s in listOf("<a><!-- x", "<a><![CDATA[ x", "<a b=\"x>", "<!DOCTYPE a [ <!ENTITY e \"v\">", "<a>\"</a")) {
            val d = leer(s)
            assertEquals(s, texto(d))
            assertTrue(s, d.avisos.any { it.detalle == "XML mal formado; se muestra sin formato" })
        }
    }}
