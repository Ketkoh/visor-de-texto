package io.github.cake.visordetexto.core.documento.lectores

import io.github.cake.visordetexto.core.documento.Aviso
import io.github.cake.visordetexto.core.documento.Bloque
import io.github.cake.visordetexto.core.documento.BloqueCodigo
import io.github.cake.visordetexto.core.documento.Celda
import io.github.cake.visordetexto.core.documento.CodigoAviso
import io.github.cake.visordetexto.core.documento.CodigoError
import io.github.cake.visordetexto.core.documento.Documento
import io.github.cake.visordetexto.core.documento.ElementoLista
import io.github.cake.visordetexto.core.documento.Encabezado
import io.github.cake.visordetexto.core.documento.EscritorMarkdown
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.Imagen
import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.documento.Lista
import io.github.cake.visordetexto.core.documento.Parrafo
import io.github.cake.visordetexto.core.documento.ResultadoLectura
import io.github.cake.visordetexto.core.documento.Separador
import io.github.cake.visordetexto.core.documento.Tabla
import io.github.cake.visordetexto.core.documento.Tramo
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class K42LectorHtmlTest {
    private fun leer(bytes: ByteArray, lim: Limites = Limites()): ResultadoLectura =
        LectorHtml().leer(ByteArrayInputStream(bytes), lim)

    private fun leer(s: String, lim: Limites = Limites()): ResultadoLectura = leer(s.toByteArray(Charsets.UTF_8), lim)

    private fun doc(s: String, lim: Limites = Limites()): Documento = (leer(s, lim) as ResultadoLectura.Exito).documento

    private fun p(texto: String) = Parrafo(listOf(Tramo(texto)))

    private fun item(vararg b: Bloque) = ElementoLista(b.toList())

    private fun celda(t: String) = Celda(listOf(Tramo(t)))

    @Test
    fun K42_A1_documentoCompleto() {
        val html = """
            <!DOCTYPE html>
            <HTML><head><meta charset="utf-8"><title>  Mi
              página </title><style>p { color: red } </style></head>
            <body>
            <h1>Título</h1>
            <p>Hola <b>mundo</b> y <i>cursiva</i> con <a href="https://a.org">enlace</a>.</p>
            <ul><li>uno<ul><li>anidado</li></ul></li><li>dos</li></ul>
            <table><tr><th>A</th><th>B</th></tr><tr><td>1</td><td>2</td></tr></table>
            <pre>  x
                y</pre>
            <img src="a.png" alt="foto"><hr>
            </body></html>
        """.trimIndent()
        val d = doc(html)
        assertEquals(FormatoDocumento.HTML, d.metadatos.formatoOrigen)
        assertEquals("Mi página", d.metadatos.titulo)
        val esperado = listOf<Bloque>(
            Encabezado(1, listOf(Tramo("Título"))),
            Parrafo(
                listOf(
                    Tramo("Hola "),
                    Tramo("mundo", negrita = true),
                    Tramo(" y "),
                    Tramo("cursiva", cursiva = true),
                    Tramo(" con "),
                    Tramo("enlace", enlace = "https://a.org"),
                    Tramo("."),
                ),
            ),
            Lista(
                false,
                listOf(
                    item(p("uno"), Lista(false, listOf(item(p("anidado"))))),
                    item(p("dos")),
                ),
            ),
            Tabla(listOf(listOf(celda("A"), celda("B")), listOf(celda("1"), celda("2"))), true),
            BloqueCodigo("  x\n    y"),
            Imagen("foto"),
            Separador,
        )
        assertEquals(esperado, d.bloques)
        assertTrue(d.avisos.isEmpty())
    }

    @Test
    fun K42_A2_entidades() {
        val d = doc("<p>&aacute;&ntilde;&amp;&lt;&#233;&#xE9;&hellip;&foo;&#99999999;</p>")
        assertEquals(listOf<Bloque>(p("áñ&<éé…&foo;�")), d.bloques)
    }

    @Test
    fun K42_entidades_latin1ExtrasYSinPuntoYComa() {
        val e = EntidadesHtml
        assertEquals("ºª üÑ ¡ÿ", e.decodificar("&ordm;&ordf; &uuml;&Ntilde;&nbsp;&iexcl;&yuml;"))
        assertEquals("—–‘’“”€™•", e.decodificar("&mdash;&ndash;&lsquo;&rsquo;&ldquo;&rdquo;&euro;&trade;&bull;"))
        assertEquals("éé", e.decodificar("&#233&#xE9"))
        assertEquals("��", e.decodificar("&#0;&#xD800;"))
        assertEquals("&amp &#; &x;", e.decodificar("&amp &#; &x;"))
        assertEquals("&lt;", e.decodificar("&amp;lt;"))
        // 5 básicas + 96 de Latin-1 (160..255) + 10 adicionales
        assertEquals(5 + 96 + 10, e.cantidadNombradas)
    }

    @Test
    fun K42_A3_scriptStyleYComentariosNoProducenBloques() {
        assertTrue(doc("""<script>var s="</div><p>x";</script>""").bloques.isEmpty())
        assertTrue(doc("<style>p::after{content:'<p>x</p>'}</style>").bloques.isEmpty())
        assertTrue(doc("<!-- <p>hola</p> <script> --><!DOCTYPE html>").bloques.isEmpty())
        // El script termina en el primer </script>, como en HTML: lo que sigue sí es contenido.
        val d = doc("""<script>var a="</script><p>visible</p>";</script>""")
        assertEquals(listOf<Bloque>(p("visible"), p("\";")), d.bloques)
        // Mayúsculas en el cierre y contenido omitido de noscript, template, svg y math.
        val d2 = doc("<SCRIPT>x</SCRIPT ><noscript><p>a</p></noscript><template><p>b</p></template>" +
            "<svg><text>c</text></svg><math><mi>d</mi></math><p>ok</p>")
        assertEquals(listOf<Bloque>(p("ok")), d2.bloques)
        assertTrue(d2.avisos.isEmpty())
    }

    @Test
    fun K42_cdataSeTrataComoTexto() {
        assertEquals(listOf<Bloque>(p("a <b> c")), doc("<p>a <![CDATA[<b>]]> c</p>").bloques)
    }

    @Test
    fun K42_headSeOmiteSalvoTitle() {
        val d = doc("<head>texto suelto<title>T &amp; U</title><meta name=x></head><p>cuerpo</p>")
        assertEquals("T & U", d.metadatos.titulo)
        assertEquals(listOf<Bloque>(p("cuerpo")), d.bloques)
        // head sin cerrar: termina al aparecer una etiqueta de cuerpo.
        val d2 = doc("<head><title>X</title><p>cuerpo</p>")
        assertEquals("X", d2.metadatos.titulo)
        assertEquals(listOf<Bloque>(p("cuerpo")), d2.bloques)
    }

    @Test
    fun K42_A4_htmlMalFormadoDevuelveExito() {
        // <p>uno<p>dos<li>tres</b></div> sin cerrar nada:
        // el segundo <p> corta al primero, <li> crea una lista implícita y </b> y </div> sin abrir se ignoran.
        val d = doc("<p>uno<p>dos<li>tres</b></div>")
        assertEquals(
            listOf<Bloque>(p("uno"), p("dos"), Lista(false, listOf(item(p("tres"))))),
            d.bloques,
        )
        assertTrue(d.avisos.isEmpty())
    }

    @Test
    fun K42_malFormado_variosCasos() {
        // Etiquetas sin cerrar se cierran al cerrar el padre.
        assertEquals(
            listOf<Bloque>(Parrafo(listOf(Tramo("a "), Tramo("negrita", negrita = true))), p("fuera")),
            doc("<div><p>a <b>negrita</div><p>fuera").bloques,
        )
        // <li> consecutivos sin cerrar y "<" suelto en el texto.
        assertEquals(
            listOf<Bloque>(Lista(true, listOf(item(p("1 < 2")), item(p("b"))))),
            doc("<ol><li>1 < 2<li>b</ol>").bloques,
        )
        // Etiqueta cortada por el fin del texto y comilla sin cerrar: no lanzan.
        assertTrue(leer("<p>hola</p><a href=\"x") is ResultadoLectura.Exito)
        assertTrue(leer("<p>hola <a href=\"x>enlace</a></p>") is ResultadoLectura.Exito)
        assertTrue(leer("<<>></></ ><!-- sin cierre") is ResultadoLectura.Exito)
        // Atributos con comillas simples, sin comillas y en mayúsculas.
        val d = doc("<P><A HREF='x.html'>uno</A> <a href=y.html>dos</a></P>")
        assertEquals(
            listOf<Bloque>(
                Parrafo(listOf(Tramo("uno", enlace = "x.html"), Tramo(" "), Tramo("dos", enlace = "y.html"))),
            ),
            d.bloques,
        )
    }

    @Test
    fun K42_A5_enlacesPeligrososSeDescartan() {
        assertEquals(
            listOf<Bloque>(Parrafo(listOf(Tramo("x")))),
            doc("""<p><a href="javascript:alert(1)">x</a></p>""").bloques,
        )
        assertEquals(
            listOf<Bloque>(Parrafo(listOf(Tramo("x")))),
            doc("""<p><a href=" JaVa&#9;Script:alert(1)">x</a></p>""").bloques,
        )
        assertEquals(
            listOf<Bloque>(Parrafo(listOf(Tramo("x")))),
            doc("""<p><a href="data:text/html,hola">x</a></p>""").bloques,
        )
        assertEquals(
            listOf<Bloque>(Parrafo(listOf(Tramo("x", enlace = "https://a.org")))),
            doc("""<p><a href="https://a.org">x</a></p>""").bloques,
        )
    }

    @Test
    fun K42_A6_diezMilDivsAnidados() {
        val html = "<div>".repeat(10_000) + "texto"
        val t0 = System.nanoTime()
        val r = leer(html)
        val ms = (System.nanoTime() - t0) / 1_000_000
        val d = (r as ResultadoLectura.Exito).documento
        assertTrue("tardó $ms ms", ms < 2000)
        assertEquals(listOf<Bloque>(p("texto")), d.bloques)
        assertTrue(d.avisos.any { it.codigo == CodigoAviso.LIMITE_ALCANZADO })
        // También con cierres, y con listas anidadas (no deben desbordar la pila).
        val d2 = doc("<div>".repeat(10_000) + "a" + "</div>".repeat(10_000) + "<p>b</p>")
        assertEquals(listOf<Bloque>(p("a"), p("b")), d2.bloques)
        val d3 = doc("<ul><li>".repeat(10_000) + "x")
        assertTrue(d3.avisos.any { it.codigo == CodigoAviso.LIMITE_ALCANZADO })
    }

    @Test
    fun K42_profundidadPequenaAplanaATexto() {
        val d = doc("<div><div><div><p>a</p><p>b</p></div></div></div><p>c</p>", Limites(maxProfundidad = 2))
        assertTrue(d.avisos.any { it.codigo == CodigoAviso.LIMITE_ALCANZADO })
        assertEquals(listOf<Bloque>(p("a b"), p("c")), d.bloques)
    }

    @Test
    fun K42_A7_espacios() {
        assertEquals(listOf<Bloque>(p("a b")), doc("<p>  a \n\t b  </p>").bloques)
        assertEquals(
            listOf<Bloque>(BloqueCodigo("  a \n\t b  \n   c")),
            doc("<pre>  a \n\t b  \n   c</pre>").bloques,
        )
        // br es un salto; el espacio previo al salto se quita.
        assertEquals(listOf<Bloque>(p("uno\ndos")), doc("<p>uno <br> dos<br></p>").bloques)
        // Espacio entre estilos.
        assertEquals(
            listOf<Bloque>(Parrafo(listOf(Tramo("a "), Tramo("b", negrita = true), Tramo(" c")))),
            doc("<p>a <b>b</b> c</p>").bloques,
        )
    }

    @Test
    fun K42_A8_windows1252() {
        val bytes = "<html><body><p>café con niño</p></body></html>".toByteArray(Charset.forName("windows-1252"))
        val d = (leer(bytes) as ResultadoLectura.Exito).documento
        assertEquals(listOf<Bloque>(p("café con niño")), d.bloques)
    }

    @Test
    fun K42_A9_binarioYTope() {
        val bin = byteArrayOf(0x00, 0x01, 0x02, 0xFF.toByte())
        assertEquals(CodigoError.NO_SOPORTADO, (leer(bin) as ResultadoLectura.Error).codigo)
        val r = leer("<p>" + "a".repeat(100) + "</p>", Limites(maxBytesEntrada = 10))
        assertEquals(CodigoError.LIMITE_EXCEDIDO, (r as ResultadoLectura.Error).codigo)
        assertTrue(leer("") is ResultadoLectura.Exito)
    }

    @Test
    fun K42_A10_idaYVueltaConMarkdown() {
        val original = doc("<h1>Título</h1><p>Hola <b>mundo</b></p><ul><li>uno</li><li>dos</li></ul>")
        val salida = ByteArrayOutputStream()
        EscritorMarkdown().escribir(original, salida)
        val vuelta = (LectorMarkdown().leer(ByteArrayInputStream(salida.toByteArray())) as ResultadoLectura.Exito).documento
        assertEquals(original.bloques, vuelta.bloques)
    }

    @Test
    fun K42_listasOrdenadasYImplicitas() {
        assertEquals(
            listOf<Bloque>(Lista(true, listOf(item(p("a")), item(p("b"))))),
            doc("<ol><li>a</li><li>b</li></ol>").bloques,
        )
        // Lista anidada sin cerrar el <li> exterior.
        assertEquals(
            listOf<Bloque>(
                Lista(false, listOf(item(p("a"), Lista(true, listOf(item(p("b"))))), item(p("c")))),
            ),
            doc("<ul><li>a<ol><li>b</ol><li>c</ul>").bloques,
        )
    }

    @Test
    fun K42_tablas() {
        // Sin th: primeraFilaEsEncabezado es falso; un td sin tr crea una fila implícita.
        assertEquals(
            listOf<Bloque>(Tabla(listOf(listOf(celda("a"), celda("b")), listOf(celda("c"))), false)),
            doc("<table><td>a<td>b<tr><td>c</table>").bloques,
        )
        // Estilos dentro de celdas y tabla anidada aplanada con aviso.
        val d = doc("<table><tr><td><b>x</b><table><tr><td>y</td></tr></table></td></tr></table>")
        val t = d.bloques.single() as Tabla
        assertEquals(1, t.filas.size)
        assertEquals(1, t.filas[0].size)
        assertEquals("x\ny", t.filas[0][0].tramos.joinToString("") { it.texto })
        assertTrue(d.avisos.any { it.codigo == CodigoAviso.ESTILO_SIMPLIFICADO })
    }

    @Test
    fun K42_codigoEnLineaImagenesYCitas() {
        val d = doc("<p>usa <code>x &lt; y</code> ya</p><blockquote><p>cita</p></blockquote><img alt='  '>")
        assertEquals(
            listOf<Bloque>(
                Parrafo(listOf(Tramo("usa "), Tramo("x < y", monoespaciado = true), Tramo(" ya"))),
                p("cita"),
                Imagen(null),
            ),
            d.bloques,
        )
        assertEquals(listOf(CodigoAviso.ESTILO_SIMPLIFICADO), d.avisos.map { it.codigo })
    }

    @Test
    fun K42_imagenEnMedioDelParrafoLoCorta() {
        assertEquals(
            listOf<Bloque>(p("antes"), Imagen("x"), p("después")),
            doc("<p>antes <img alt=x> después</p>").bloques,
        )
    }

    @Test
    fun K42_formulariosYEmbebidosSeOmitenConAviso() {
        val d = doc("<p>a</p><form><input name=x></form><iframe src=u>no</iframe><embed src=v><p>b</p>")
        assertEquals(listOf<Bloque>(p("a"), p("b")), d.bloques)
        assertEquals(listOf(CodigoAviso.CONTENIDO_OMITIDO), d.avisos.map { it.codigo })
        val d2 = doc("<p>x<input></p>")
        assertEquals(listOf(CodigoAviso.CONTENIDO_OMITIDO), d2.avisos.map { it.codigo })
    }

    @Test
    fun K42_formTransparente() {
        val d = doc("<form><h1>T</h1><p>uno</p><input value=\"x\"><select><option>op</option></select></form>")
        assertEquals(listOf<Bloque>(Encabezado(1, listOf(Tramo("T"))), p("uno")), d.bloques)
        assertEquals(listOf(Aviso(CodigoAviso.CONTENIDO_OMITIDO, "campos de formulario omitidos")), d.avisos)
        // Sin campos no hay aviso.
        assertTrue(doc("<form><p>solo texto</p></form>").avisos.isEmpty())
    }

    @Test
    fun K42_encabezadosYSeparadores() {
        val d = doc("<h2>uno</h2><h6>dos<p>tres<hr>")
        assertEquals(
            listOf<Bloque>(Encabezado(2, listOf(Tramo("uno"))), Encabezado(6, listOf(Tramo("dos"))), p("tres"), Separador),
            d.bloques,
        )
    }

    @Test
    fun K42_maxBloquesSeRespeta() {
        val d = doc("<p>1</p><p>2</p><p>3</p><p>4</p><p>5</p>", Limites(maxBloques = 3))
        assertEquals(3, d.bloques.size)
        assertEquals(listOf<Bloque>(p("1"), p("2"), p("3")), d.bloques)
        assertTrue(d.avisos.any { it.codigo == CodigoAviso.LIMITE_ALCANZADO })
    }

    @Test
    fun K42_tituloVacioONoExiste() {
        assertNull(doc("<p>x</p>").metadatos.titulo)
        assertNull(doc("<title>   </title><p>x</p>").metadatos.titulo)
    }

    @Test
    fun K42_textoSinEtiquetasYEntradaGrandeSonLineales() {
        val t0 = System.nanoTime()
        val d = doc("<p>" + "a b &amp; ".repeat(200_000) + "</p>" + "<".repeat(100_000) + "<a x='".repeat(50_000))
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertTrue("tardó $ms ms", ms < 3000)
        assertTrue(d.bloques.isNotEmpty())
    }
}
