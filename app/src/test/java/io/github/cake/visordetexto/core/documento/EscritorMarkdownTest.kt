package io.github.cake.visordetexto.core.documento

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.commonmark.parser.Parser
import org.commonmark.renderer.html.HtmlRenderer
import java.io.ByteArrayOutputStream

class EscritorMarkdownTest {

    @Test
    fun K03_md_encabezado() {
        assertEquals("### Título\n\n", escribirMd(doc(Encabezado(3, listOf(t("Título"))))))
    }

    @Test
    fun K03_md_parrafoConEstilos() {
        val d = doc(
            Parrafo(
                listOf(
                    Tramo("a", negrita = true),
                    t(" "),
                    Tramo("b", cursiva = true),
                    t(" "),
                    Tramo("c", negrita = true, cursiva = true),
                    t(" "),
                    Tramo("d", monoespaciado = true),
                    t(" "),
                    Tramo("e", enlace = "https://x.org/a b"),
                ),
            ),
        )
        assertEquals("**a** *b* ***c*** `d` [e](https://x.org/a%20b)\n\n", escribirMd(d))
    }

    @Test
    fun K03_md_lista() {
        val d = doc(Lista(false, listOf(elemento("uno"), elemento("dos"))))
        assertEquals("- uno\n- dos\n\n", escribirMd(d))
        val o = doc(Lista(true, listOf(elemento("uno"), elemento("dos"))))
        assertEquals("1. uno\n2. dos\n\n", escribirMd(o))
    }

    @Test
    fun K03_md_tablaConEncabezado() {
        val d = doc(
            Tabla(
                listOf(
                    listOf(Celda(listOf(t("A"))), Celda(listOf(t("B")))),
                    listOf(Celda(listOf(t("1"))), Celda(listOf(t("2")))),
                ),
                true,
            ),
        )
        assertEquals("| A | B |\n| --- | --- |\n| 1 | 2 |\n\n", escribirMd(d))
    }

    @Test
    fun K03_md_tablaSinEncabezadoAgregaCabeceraVacia() {
        val d = doc(Tabla(listOf(listOf(Celda(listOf(t("1"))), Celda(listOf(t("2"))))), false))
        assertEquals("|  |  |\n| --- | --- |\n| 1 | 2 |\n\n", escribirMd(d))
    }

    @Test
    fun K03_md_bloqueCodigo() {
        assertEquals("```kotlin\nval x = 1\n```\n\n", escribirMd(doc(BloqueCodigo("val x = 1", "kotlin"))))
        assertEquals("```\na\n```\n\n", escribirMd(doc(BloqueCodigo("a"))))
    }

    @Test
    fun K03_md_imagen() {
        assertEquals("*[Imagen: Gráfico]*\n\n", escribirMd(doc(Imagen("Gráfico"))))
        assertEquals("*[Imagen]*\n\n", escribirMd(doc(Imagen(null))))
    }

    @Test
    fun K03_md_separador() {
        assertEquals("---\n\n", escribirMd(doc(Separador)))
    }

    @Test
    fun K03_md_escapaCaracteresEspeciales() {
        assertEquals(
            "\\* \\_ \\# \\[ \\] \\< \\> \\` \\\\\n\n",
            escribirMd(doc(parrafo("* _ # [ ] < > ` \\"))),
        )
    }

    @Test
    fun K03_md_escapaBarraSoloEnTablas() {
        val d = doc(Tabla(listOf(listOf(Celda(listOf(t("a|b"))))), true))
        assertTrue(escribirMd(d).startsWith("| a\\|b |\n"))
        assertEquals("a|b\n\n", escribirMd(doc(parrafo("a|b"))))
    }

    @Test
    fun K03_md_vallaMasLargaQueLaRachaDelCodigo() {
        val d = doc(BloqueCodigo("antes\n```\ndentro\n```\ndespués"))
        assertEquals("````\nantes\n```\ndentro\n```\ndespués\n````\n\n", escribirMd(d))
    }

    @Test
    fun K03_md_codigoEnLineaConAcentosGraves() {
        val d = doc(Parrafo(listOf(Tramo("a`b", monoespaciado = true))))
        assertEquals("``a`b``\n\n", escribirMd(d))
    }

    @Test
    fun K03_md_normalizaSaltosDeLinea_A7() {
        val s = escribirMd(doc(Parrafo(listOf(t("a\r\nb\rc"))), BloqueCodigo("x\r\ny")))
        assertFalse(s.contains('\r'))
        assertEquals("a\nb\nc\n\n```\nx\ny\n```\n\n", s)
    }

    @Test
    fun K03_md_noCierraLaSalida_A8() {
        val s = SalidaQueRegistraCierre()
        EscritorMarkdown().escribir(documentoReferencia(), s)
        assertFalse(s.cerrada)
        assertTrue(s.size() > 0)
    }

    @Test
    fun K03_md_salidaDeReferenciaCoincideByteAByte_A5_A11() {
        val esperado = EscritorMarkdownTest::class.java.getResourceAsStream("/k03/referencia.md")
            ?.use { it.readBytes() }
        assertNotNull("falta el fixture k03/referencia.md", esperado)
        val s = ByteArrayOutputStream()
        EscritorMarkdown().escribir(documentoReferencia(), s)
        val obtenido = s.toByteArray()
        assertArrayEquals(esperado, obtenido)
        // A11: UTF-8 sin BOM y solo \n.
        assertFalse(obtenido.size >= 3 && obtenido[0] == 0xEF.toByte() && obtenido[1] == 0xBB.toByte())
        assertFalse(obtenido.contains(0x0D.toByte()))
    }

    private fun html(md: String): String =
        HtmlRenderer.builder().build().render(Parser.builder().build().parse(md))

    private fun htmlDe(d: Documento): String = html(escribirMd(d))

    @Test
    fun K03_md_C1_marcadoresDeBloqueNoCambianElTipo() {
        val casos = mapOf(
            "1. Hola" to "<p>1. Hola</p>\n",
            "1) Hola" to "<p>1) Hola</p>\n",
            "- a" to "<p>- a</p>\n",
            "+ a" to "<p>+ a</p>\n",
            "* a" to "<p>* a</p>\n",
            "---" to "<p>---</p>\n",
            "a\n===" to "<p>a\n===</p>\n",
            "    código" to "<p>código</p>\n",
            "> cita" to "<p>&gt; cita</p>\n",
            "# no título" to "<p># no título</p>\n",
            "\t- a" to "<p>- a</p>\n",
        )
        for ((caso, esperado) in casos) {
            assertEquals("caso [$caso]", esperado, htmlDe(doc(parrafo(caso))))
        }
    }

    @Test
    fun K03_md_D1_codigoEnLineaNoSeEscapaPorLineas() {
        val d = doc(Parrafo(listOf(Tramo("x\n- y", monoespaciado = true))))
        assertEquals("<p><code>x - y</code></p>\n", htmlDe(d))
    }

    @Test
    fun K03_md_D2_espaciosFinalesNoGeneranSaltoDuro() {
        val h = htmlDe(doc(parrafo("a  \nb")))
        assertFalse(h, h.contains("<br"))
        assertEquals("<p>a\nb</p>\n", h)
    }

    @Test
    fun K03_md_limitacionConocida_estilosPegadosEnPalabra() {
        val a = doc(Parrafo(listOf(Tramo("a", negrita = true), Tramo("b", cursiva = true), t("c"))))
        assertEquals("**a**_b_c\n\n", escribirMd(a))
        assertEquals("<p><strong>a</strong>_b_c</p>\n", htmlDe(a))
        val b = doc(Parrafo(listOf(t("x"), Tramo("b", cursiva = true), Tramo("a", negrita = true))))
        assertEquals("x_b_**a**\n\n", escribirMd(b))
        assertEquals("<p>x_b_<strong>a</strong></p>\n", htmlDe(b))
    }

    @Test
    fun K03_md_C1_quitaEspaciosInicialesDeCadaLinea() {
        assertEquals("a\n\\- b\n\n", escribirMd(doc(parrafo("a\n   - b"))))
        assertEquals("1\\. x\n\n", escribirMd(doc(parrafo("  1. x"))))
        assertEquals("1\\) x\n\n", escribirMd(doc(parrafo("1) x"))))
    }

    @Test
    fun K03_md_C1_tambienEnCeldas() {
        val s = escribirMd(doc(Tabla(listOf(listOf(Celda(listOf(t("- a"))))), true)))
        assertTrue(s, s.startsWith("| \\- a |\n"))
    }

    @Test
    fun K03_md_C2_espaciosDeBordeFueraDeLosDelimitadores() {
        val md = escribirMd(doc(Parrafo(listOf(t("x"), Tramo(" negrita ", negrita = true), t("y")))))
        assertEquals("x **negrita** y\n\n", md)
        assertTrue(html(md).contains("x <strong>negrita</strong> y"))
    }

    @Test
    fun K03_md_C2_tramoSoloEspaciosSinEstilo() {
        assertEquals("a b\n\n", escribirMd(doc(Parrafo(listOf(t("a"), Tramo(" ", negrita = true), t("b"))))))
    }

    @Test
    fun K03_md_C2_fusionaTramosConIgualEstilo() {
        val d = doc(Parrafo(listOf(Tramo("a", negrita = true), Tramo("b", negrita = true))))
        assertEquals("**ab**\n\n", escribirMd(d))
    }

    @Test
    fun K03_md_C2_negritaSeguidaDeCursiva() {
        val d = doc(Parrafo(listOf(Tramo("a", negrita = true), Tramo("b", cursiva = true))))
        val h = htmlDe(d)
        assertTrue(h, h.contains("<strong>a</strong><em>b</em>"))
        val d2 = doc(Parrafo(listOf(Tramo("a", cursiva = true), Tramo("b", negrita = true))))
        assertTrue(htmlDe(d2).contains("<em>a</em><strong>b</strong>"))
    }

    @Test
    fun K03_md_C3_encabezadoConSaltoDeLinea() {
        val h = htmlDe(doc(Encabezado(1, listOf(t("uno\ndos")))))
        assertEquals(1, Regex("<h1>").findAll(h).count())
        assertTrue(h, h.contains("uno dos"))
    }

    @Test
    fun K03_md_C4_dosListasSeparadas() {
        val l = Lista(false, listOf(elemento("a")))
        val md = escribirMd(doc(l, Lista(false, listOf(elemento("b")))))
        assertTrue(md, md.contains("<!-- -->"))
        assertEquals(2, Regex("<ul>").findAll(html(md)).count())
    }

    @Test
    fun K03_md_C4_dosListasSeguidasDentroDeUnElemento() {
        val interior = ElementoLista(
            listOf(parrafo("p"), Lista(false, listOf(elemento("a"))), Lista(false, listOf(elemento("b")))),
        )
        val h = htmlDe(doc(Lista(false, listOf(interior))))
        assertEquals(h, 3, Regex("<ul>").findAll(h).count())
    }

    @Test
    fun K03_md_C5_ampersandYVirgulillaLiterales() {
        assertTrue(htmlDe(doc(parrafo("a &amp; b"))).contains("a &amp;amp; b"))
        assertTrue(htmlDe(doc(parrafo("~~x~~"))).contains("~~x~~"))
    }

    @Test
    fun K03_md_C5_destinoDeEnlace() {
        val d = doc(Parrafo(listOf(Tramo("e", enlace = "https://x.org/a(b) c<d>"))))
        val h = htmlDe(d)
        assertTrue(h, h.contains("<a href=\"https://x.org/a(b)%20c%3Cd%3E\">e</a>"))
    }

    @Test
    fun K03_md_formatoEsMd() {
        assertEquals(FormatoDocumento.MD, EscritorMarkdown().formato)
    }
}
