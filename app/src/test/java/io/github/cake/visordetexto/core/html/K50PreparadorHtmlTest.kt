package io.github.cake.visordetexto.core.html

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class K50PreparadorHtmlTest {

    private val metaCsp = "<meta http-equiv=\"Content-Security-Policy\" content=\"$HTML_POLITICA_CSP\">"

    private fun listo(bytes: ByteArray, tope: Int = HTML_TOPE_VISTA_PAGINA): HtmlPreparado.Listo =
        when (val r = prepararHtmlParaPagina(bytes, tope)) {
            is HtmlPreparado.Listo -> r
            is HtmlPreparado.NoDisponible -> { fail("NoDisponible: ${r.motivo}"); throw AssertionError() }
        }

    private fun listo(s: String) = listo(s.toByteArray(Charsets.UTF_8))

    @Test
    fun K50_preparador_insertaCspTrasHead() {
        val r = listo("<html><head><title>t</title></head><body>x</body></html>")
        assertEquals("<html><head>$metaCsp<title>t</title></head><body>x</body></html>", r.html)
    }

    @Test
    fun K50_preparador_insertaCspSinHeadCreandoUno() {
        val r = listo("<html><body>x</body></html>")
        assertEquals("<html><head>$metaCsp</head><body>x</body></html>", r.html)
    }

    @Test
    fun K50_preparador_insertaCspConEtiquetasEnMayusculas() {
        val r = listo("<HTML><HEAD ID=a><TITLE>t</TITLE></HEAD><BODY>x</BODY></HTML>")
        assertTrue(r.html.startsWith("<HTML><HEAD ID=a>$metaCsp<TITLE>"))
    }

    @Test
    fun K50_preparador_noConfundeHeaderConHead() {
        val r = listo("<html><body><header>h</header></body></html>")
        assertEquals("<html><head>$metaCsp</head><body><header>h</header></body></html>", r.html)
    }

    @Test
    fun K50_preparador_conBomUtf8() {
        val bytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) +
            "<html><head></head><body>ñ</body></html>".toByteArray(Charsets.UTF_8)
        val r = listo(bytes)
        assertTrue(r.html.startsWith("<html><head>$metaCsp"))
        assertTrue(r.html.contains("ñ"))
    }

    @Test
    fun K50_preparador_sinHtmlNiHeadNoRompeElContenido() {
        val r = listo("<p>hola <b>mundo</b></p>")
        assertEquals("<head>$metaCsp</head><p>hola <b>mundo</b></p>", r.html)
    }

    @Test
    fun K50_preparador_sinHtmlRespetaDoctypeAlInicio() {
        val r = listo("<!DOCTYPE html><p>x</p>")
        assertEquals("<!DOCTYPE html><head>$metaCsp</head><p>x</p>", r.html)
    }

    @Test
    fun K50_preparador_neutralizaRefreshYBase() {
        val r = listo(
            "<html><head><META HTTP-EQUIV=\"Refresh\" content=\"0;url=https://x.org\">" +
                "<base href=\"https://x.org/\"><meta charset=\"utf-8\"></head><body>x</body></html>",
        )
        assertFalse(r.html.contains("refresh", ignoreCase = true))
        assertFalse(r.html.contains("<base", ignoreCase = true))
        assertTrue(r.html.contains("<meta charset=\"utf-8\">"))
        assertTrue(r.html.contains(metaCsp))
    }

    @Test
    fun K50_preparador_neutralizaRefreshConComillasSimples() {
        val r = listo("<head><meta http-equiv='refresh' content='5'></head>")
        assertFalse(r.html.contains("refresh", ignoreCase = true))
    }

    @Test
    fun K50_preparador_topeDe5MiB() {
        val justo = ByteArray(HTML_TOPE_VISTA_PAGINA) { 'a'.code.toByte() }
        assertTrue(prepararHtmlParaPagina(justo) is HtmlPreparado.Listo)
        val pasado = ByteArray(HTML_TOPE_VISTA_PAGINA + 1) { 'a'.code.toByte() }
        val r = prepararHtmlParaPagina(pasado)
        assertTrue(r is HtmlPreparado.NoDisponible)
        assertEquals(
            "Por reducción de riesgo, la vista de página solo se ofrece para HTML de hasta 5 MiB.",
            (r as HtmlPreparado.NoDisponible).motivo,
        )
    }

    @Test
    fun K50_preparador_topePersonalizado() {
        assertTrue(prepararHtmlParaPagina(ByteArray(11) { 'a'.code.toByte() }, tope = 10) is HtmlPreparado.NoDisponible)
    }

    @Test
    fun K50_preparador_cuentaScriptsRecursosYFormularios() {
        val r = listo(
            """
            <html><head>
            <link rel="stylesheet" href="estilo.css">
            <link rel="stylesheet" href="https://x.org/a.css">
            <link rel="icon" href="icono.png">
            <script>var a=1;</script><SCRIPT src="x.js"></SCRIPT>
            </head><body>
            <img src="http://x.org/a.png"><img src='rel/b.png'><img src="data:image/png;base64,AAAA">
            <img data-src="no-cuenta.png"><img alt="sin src">
            <form action="/x"><input></form>
            </body></html>
            """.trimIndent(),
        )
        assertEquals(AvisosHtmlPagina(scripts = 2, recursosExternos = 4, formularios = 1), r.avisos)
    }

    @Test
    fun K50_preparador_sinAvisosEnHtmlLimpio() {
        assertEquals(AvisosHtmlPagina(), listo("<html><body><p>hola</p></body></html>").avisos)
    }

    @Test
    fun K50_preparador_decodificaWindows1252() {
        val bytes = "<html><body>caf\u00E9 \u00F1and\u00FA \u20AC</body></html>"
            .toByteArray(charset("windows-1252"))
        val r = listo(bytes)
        assertTrue(r.html.contains("caf\u00E9 \u00F1and\u00FA \u20AC"))
    }

    @Test
    fun K50_preparador_decodificaUtf8() {
        val r = listo("<html><body>caf\u00E9 \u00F1and\u00FA \u20AC</body></html>")
        assertTrue(r.html.contains("caf\u00E9 \u00F1and\u00FA \u20AC"))
    }

    @Test
    fun K50_preparador_binarioNoDisponible() {
        val r = prepararHtmlParaPagina(byteArrayOf(0x25, 0x50, 0x44, 0x46, 0x2D, 0, 1, 2))
        assertTrue(r is HtmlPreparado.NoDisponible)
    }
}
