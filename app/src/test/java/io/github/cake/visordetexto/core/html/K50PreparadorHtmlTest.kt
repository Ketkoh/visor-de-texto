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
    fun K50_preparador_antepuneCspAlInicioConHead() {
        val r = listo("<html><head><title>t</title></head><body>x</body></html>")
        assertEquals("$metaCsp<html><head><title>t</title></head><body>x</body></html>", r.html)
    }

    @Test
    fun K50_preparador_antepuneCspSinHead() {
        val r = listo("<html><body>x</body></html>")
        assertEquals("$metaCsp<html><body>x</body></html>", r.html)
    }

    @Test
    fun K50_preparador_antepuneCspConEtiquetasEnMayusculas() {
        val r = listo("<HTML><HEAD ID=a><TITLE>t</TITLE></HEAD><BODY>x</BODY></HTML>")
        assertTrue(r.html.startsWith("$metaCsp<HTML><HEAD ID=a>"))
    }

    @Test
    fun K50_preparador_conBomUtf8() {
        val bytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) +
            "<html><head></head><body>ñ</body></html>".toByteArray(Charsets.UTF_8)
        val r = listo(bytes)
        assertTrue(r.html.startsWith("$metaCsp<html>"))
        assertTrue(r.html.contains("ñ"))
    }

    @Test
    fun K50_preparador_sinHtmlNiHeadNoRompeElContenido() {
        assertEquals("$metaCsp<p>hola <b>mundo</b></p>", listo("<p>hola <b>mundo</b></p>").html)
    }

    @Test
    fun K50_preparador_cspTrasEspaciosYDoctypeSinSaltarComentarios() {
        assertEquals("<!DOCTYPE html>$metaCsp<p>x</p>", listo("<!DOCTYPE html><p>x</p>").html)
        assertEquals("  \n<!doctype HTML>$metaCsp<html></html>", listo("  \n<!doctype HTML><html></html>").html)
        // Un comentario inicial no se salta: la CSP va antes (la página pasa a modo quirks, costo aceptado).
        assertEquals("$metaCsp<!-- a --><!doctype html><p>x</p>", listo("<!-- a --><!doctype html><p>x</p>").html)
    }

    @Test
    fun K50_preparador_comentariosAbruptosNoDejanLaCspEnElBody() {
        for (c in listOf("<!--><link rel=stylesheet href=https://e.example/a.css>-->", "<!---><p>hola</p>-->", "<!-- a --!><p>hola</p>-->")) {
            val r = listo(c)
            assertTrue(c, r.html.startsWith(metaCsp))
            assertEquals(c, 1, Regex("Content-Security-Policy").findAll(r.html).count())
        }
    }

    @Test
    fun K50_preparador_nbspInicialNoSeSaltaComoEspacio() {
        assertEquals("$metaCsp\u00a0<html></html>", listo("\u00a0<html></html>").html)
    }
    @Test
    fun K50_preparador_headDentroDeComentarioNoDesplazaLaCsp() {
        val r = listo("<p>a</p><!--<head>--><p>b</p>")
        assertTrue(r.html.startsWith(metaCsp))
        assertEquals(1, Regex("Content-Security-Policy").findAll(r.html).count())
    }

    @Test
    fun K50_preparador_headDentroDeScriptNoDesplazaLaCsp() {
        val r = listo("<script>var s='<head>';</script><p>b</p>")
        assertTrue(r.html.startsWith(metaCsp))
        assertEquals(1, Regex("Content-Security-Policy").findAll(r.html).count())
    }

    @Test
    fun K50_preparador_headDentroDeAtributoNoDesplazaLaCsp() {
        val r = listo("<p title=\"<head>\">x</p>")
        assertTrue(r.html.startsWith(metaCsp))
        assertEquals(1, Regex("Content-Security-Policy").findAll(r.html).count())
    }

    @Test
    fun K50_preparador_textoAntesDeHeadNoDejaLaCspEnElBody() {
        val r = listo("<p>x</p><head><title>t</title></head>")
        assertTrue(r.html.startsWith(metaCsp + "<p>x</p>"))
    }

    /** La salida no debe contener `http-equiv` ni `<base` activos (solo el del meta de la CSP). */
    private fun assertNeutralizado(entrada: String) {
        val html = listo(entrada).html
        val sinCsp = html.replace(metaCsp, "")
        assertFalse(entrada, Regex("(?<![\\w-])http-equiv", RegexOption.IGNORE_CASE).containsMatchIn(sinCsp))
        assertFalse(entrada, Regex("<base(?=[\\s/>])", RegexOption.IGNORE_CASE).containsMatchIn(sinCsp))
        assertTrue(html.contains(metaCsp))
    }

    @Test
    fun K50_preparador_neutralizaHttpEquivYBase() {
        val r = listo(
            "<html><head><META HTTP-EQUIV=\"Refresh\" content=\"0;url=https://x.org\">" +
                "<base href=\"https://x.org/\"><meta charset=\"utf-8\"></head><body>x</body></html>",
        )
        assertFalse(r.html.contains("<base", ignoreCase = true))
        assertTrue(r.html.contains("data-k50-http-equiv"))
        assertTrue(r.html.contains("<meta charset=\"utf-8\">"))
    }

    @Test
    fun K50_preparador_casosDelRevisorConComillasSueltas() {
        assertNeutralizado("<meta http-equiv=refresh content=0;url=https://e.example/it's>")
        assertNeutralizado("<meta a'b http-equiv=refresh content=0>")
        assertNeutralizado("<base x=it's href=https://e.example/>")
        assertNeutralizado("<script>var s=\"<meta a='\";</script><meta http-equiv=refresh content=0>")
    }

    @Test
    fun K50_preparador_neutralizaVariantesDeSeparadorYMayusculas() {
        assertNeutralizado("<meta/http-equiv=refresh/content=0>")
        assertNeutralizado("<meta\thttp-equiv\t=\trefresh content=0>")
        assertNeutralizado("<META\nHTTP-EQUIV\n=\nREFRESH content=0>")
        assertNeutralizado("<meta name=\"a>\" http-equiv=\"refresh\" content=\"0\"><meta http-equiv=\"&#114;efresh\">")
        assertNeutralizado("<head><meta http-equiv=\"set-cookie\" content=\"a=b\"><base target=\"x>y\" href=\"https://x.org\"></head>")
        assertNeutralizado("<p>x</p><meta http-equiv=refresh content=0")
    }

    @Test
    fun K50_preparador_dosMillonesDeEspaciosNoLanzaYEsRapido() {
        val t0 = System.nanoTime()
        val r = listo(" ".repeat(2_000_000) + "<p>x")
        assertTrue(r.html.contains(metaCsp + "<p>x"))
        assertTrue("tardó demasiado", (System.nanoTime() - t0) / 1_000_000 < 3000)
    }

    @Test
    fun K50_preparador_300milComentariosNoLanzaYEsRapido() {
        val t0 = System.nanoTime()
        val r = listo("<!---->".repeat(300_000) + "<p>x")
        assertTrue(r.html.startsWith(metaCsp))
        assertTrue("tardó demasiado", (System.nanoTime() - t0) / 1_000_000 < 3000)
    }

    @Test
    fun K50_preparador_etiquetaSinCerrarNoCuelgaNiRompe() {
        val t0 = System.nanoTime()
        val r = listo("<meta ".repeat(20000) + "<img src='x ".repeat(20000))
        assertTrue(r.html.startsWith(metaCsp))
        assertTrue("tardó demasiado", (System.nanoTime() - t0) / 1_000_000 < 3000)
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
    fun K50_preparador_mensajeUsaElTopeReal() {
        val r = prepararHtmlParaPagina(ByteArray(11) { 'a'.code.toByte() }, tope = 10) as HtmlPreparado.NoDisponible
        assertTrue(r.motivo.contains("10 bytes"))
        val r2 = prepararHtmlParaPagina(ByteArray(2 * 1024 * 1024 + 1), tope = 2 * 1024 * 1024) as HtmlPreparado.NoDisponible
        assertTrue(r2.motivo.contains("2 MiB"))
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
    fun K50_preparador_cuentaOtrosRecursosExternos() {
        val r = listo(
            "<style>@import 'a.css'; body{background:url(https://x.org/b.png)} i{background:url(\"data:image/png;base64,AA\")}</style>" +
                "<iframe src=\"https://x.org\"></iframe><object data=\"o.swf\"></object>" +
                "<video src=\"v.mp4\" poster=\"p.png\"></video><audio src=\"a.mp3\"></audio>" +
                "<img srcset=\"a.png 1x\"><embed src=\"e.bin\">",
        )
        // @import, url(https), iframe, object, video, audio, img srcset, embed
        assertEquals(8, r.avisos.recursosExternos)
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
