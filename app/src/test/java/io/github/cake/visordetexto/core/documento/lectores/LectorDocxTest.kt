package io.github.cake.visordetexto.core.documento.lectores

import io.github.cake.visordetexto.core.documento.Celda
import io.github.cake.visordetexto.core.documento.CodigoAviso
import io.github.cake.visordetexto.core.documento.ElementoLista
import io.github.cake.visordetexto.core.documento.Encabezado
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.Imagen
import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.documento.Lista
import io.github.cake.visordetexto.core.documento.Parrafo
import io.github.cake.visordetexto.core.documento.Tabla
import io.github.cake.visordetexto.core.documento.Tramo
import io.github.cake.visordetexto.core.documento.lectores.ApoyoK14.URL
import io.github.cake.visordetexto.core.documento.lectores.ApoyoK14.exito
import io.github.cake.visordetexto.core.documento.lectores.ApoyoK14.flujo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LectorDocxTest {
    private val lector = LectorDocx()

    private fun p(texto: String) = "<w:p><w:r><w:t>$texto</w:t></w:r></w:p>"

    private fun leer(bytes: ByteArray, limites: Limites = Limites()) = lector.leer(flujo(bytes), limites)

    @Test
    fun K14_docx_encabezadoPorNombreDeEstilo_yParrafoConTramosYEnlace() {
        val cuerpo =
            "<w:p><w:pPr><w:pStyle w:val=\"Ttulo1\"/></w:pPr><w:r><w:t>Título</w:t></w:r></w:p>" +
                "<w:p><w:r><w:t xml:space=\"preserve\">Hola </w:t></w:r>" +
                "<w:r><w:rPr><w:b/><w:i/></w:rPr><w:t>fuerte</w:t></w:r>" +
                "<w:r><w:t xml:space=\"preserve\"> y </w:t></w:r>" +
                "<w:hyperlink r:id=\"rId5\"><w:r><w:t>enlace</w:t></w:r></w:hyperlink></w:p>"
        val bytes = ApoyoK14.docx(
            cuerpo,
            styles = ApoyoK14.estilosDocx("Ttulo1" to "heading 1"),
            rels = ApoyoK14.relsDocx("rId5", URL),
        )
        val d = exito(leer(bytes))
        assertEquals(
            listOf(
                Encabezado(1, listOf(Tramo("Título"))),
                Parrafo(
                    listOf(
                        Tramo("Hola "),
                        Tramo("fuerte", negrita = true, cursiva = true),
                        Tramo(" y "),
                        Tramo("enlace", enlace = URL),
                    ),
                ),
            ),
            d.bloques,
        )
        assertEquals(FormatoDocumento.DOCX, d.metadatos.formatoOrigen)
        assertTrue(d.avisos.isEmpty())
    }

    @Test
    fun K14_docx_valCeroYFalseDesactivanNegritaYCursiva() {
        val cuerpo = "<w:p><w:r><w:rPr><w:b w:val=\"0\"/><w:i w:val=\"false\"/></w:rPr><w:t>a</w:t></w:r></w:p>"
        val d = exito(leer(ApoyoK14.docx(cuerpo)))
        assertEquals(listOf(Parrafo(listOf(Tramo("a")))), d.bloques)
    }

    @Test
    fun K14_docx_tabYSaltoDeLinea() {
        val cuerpo = "<w:p><w:r><w:t>a</w:t><w:tab/><w:t>b</w:t><w:br/><w:t>c</w:t></w:r></w:p>"
        val d = exito(leer(ApoyoK14.docx(cuerpo)))
        assertEquals(listOf(Parrafo(listOf(Tramo("a\tb\nc")))), d.bloques)
    }

    @Test
    fun K14_docx_titleYOutlineLvl() {
        val cuerpo =
            "<w:p><w:pPr><w:pStyle w:val=\"T\"/></w:pPr><w:r><w:t>Titulo</w:t></w:r></w:p>" +
                "<w:p><w:pPr><w:outlineLvl w:val=\"2\"/></w:pPr><w:r><w:t>Nivel3</w:t></w:r></w:p>" +
                "<w:p><w:pPr><w:pStyle w:val=\"H2\"/><w:outlineLvl w:val=\"4\"/></w:pPr><w:r><w:t>Gana</w:t></w:r></w:p>"
        val bytes = ApoyoK14.docx(cuerpo, styles = ApoyoK14.estilosDocx("T" to "Title", "H2" to "heading 2"))
        assertEquals(
            listOf(
                Encabezado(1, listOf(Tramo("Titulo"))),
                Encabezado(3, listOf(Tramo("Nivel3"))),
                Encabezado(5, listOf(Tramo("Gana"))),
            ),
            exito(leer(bytes)).bloques,
        )
    }

    @Test
    fun K14_docx_listasConVinetaNumeradaYAnidada() {
        val numbering =
            "<w:numbering xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">" +
                "<w:abstractNum w:abstractNumId=\"0\"><w:lvl w:ilvl=\"0\"><w:numFmt w:val=\"bullet\"/></w:lvl>" +
                "<w:lvl w:ilvl=\"1\"><w:numFmt w:val=\"bullet\"/></w:lvl></w:abstractNum>" +
                "<w:abstractNum w:abstractNumId=\"1\"><w:lvl w:ilvl=\"0\"><w:numFmt w:val=\"decimal\"/></w:lvl></w:abstractNum>" +
                "<w:num w:numId=\"1\"><w:abstractNumId w:val=\"0\"/></w:num>" +
                "<w:num w:numId=\"2\"><w:abstractNumId w:val=\"1\"/></w:num></w:numbering>"

        fun item(texto: String, num: Int, nivel: Int) =
            "<w:p><w:pPr><w:numPr><w:ilvl w:val=\"$nivel\"/><w:numId w:val=\"$num\"/></w:numPr></w:pPr>" +
                "<w:r><w:t>$texto</w:t></w:r></w:p>"

        val cuerpo = item("a", 1, 0) + item("a1", 1, 1) + item("b", 1, 0) + p("x") + item("uno", 2, 0) + item("dos", 2, 0)
        val d = exito(leer(ApoyoK14.docx(cuerpo, numbering = numbering)))
        assertEquals(
            listOf(
                Lista(
                    false,
                    listOf(
                        ElementoLista(
                            listOf(
                                Parrafo(listOf(Tramo("a"))),
                                Lista(false, listOf(ElementoLista(listOf(Parrafo(listOf(Tramo("a1"))))))),
                            ),
                        ),
                        ElementoLista(listOf(Parrafo(listOf(Tramo("b"))))),
                    ),
                ),
                Parrafo(listOf(Tramo("x"))),
                Lista(
                    true,
                    listOf(
                        ElementoLista(listOf(Parrafo(listOf(Tramo("uno"))))),
                        ElementoLista(listOf(Parrafo(listOf(Tramo("dos"))))),
                    ),
                ),
            ),
            d.bloques,
        )
    }

    private fun celda(vararg tramos: Tramo) = Celda(tramos.toList())

    private fun tc(contenido: String) = "<w:tc>$contenido</w:tc>"

    @Test
    fun K14_docx_tabla2x2ConTextoExacto_yVariosParrafosEnCelda() {
        val cuerpo =
            "<w:tbl><w:tr>" + tc(p("A1")) + tc(p("B1") + p("B1bis")) + "</w:tr>" +
                "<w:tr>" + tc(p("A2")) + tc(p("B2")) + "</w:tr></w:tbl>"
        val d = exito(leer(ApoyoK14.docx(cuerpo)))
        assertEquals(
            listOf(
                Tabla(
                    listOf(
                        listOf(celda(Tramo("A1")), celda(Tramo("B1"), Tramo("\n"), Tramo("B1bis"))),
                        listOf(celda(Tramo("A2")), celda(Tramo("B2"))),
                    ),
                    primeraFilaEsEncabezado = false,
                ),
            ),
            d.bloques,
        )
        assertTrue(d.avisos.isEmpty())
    }

    @Test
    fun K14_docx_tablaAnidadaSeAplanaYGeneraAviso() {
        val interna = "<w:tbl><w:tr>" + tc(p("interna")) + "</w:tr></w:tbl>"
        val cuerpo = "<w:tbl><w:tr>" + tc(p("externa") + interna + "<w:p/>") + tc(p("otra")) + "</w:tr></w:tbl>"
        val d = exito(leer(ApoyoK14.docx(cuerpo)))
        val t = d.bloques.single() as Tabla
        assertEquals(1, t.filas.size)
        assertEquals(2, t.filas[0].size)
        assertEquals(celda(Tramo("externa"), Tramo("\n"), Tramo("interna")), t.filas[0][0])
        assertEquals(1, d.avisos.size)
    }

    @Test
    fun K14_docx_imagenConAltYNotaAlPieGeneraAviso() {
        val cuerpo =
            "<w:p><w:r><w:t>antes</w:t></w:r><w:r><w:drawing><wp:inline><wp:docPr id=\"1\" name=\"Imagen 1\" descr=\"Un gato\"/>" +
                "</wp:inline></w:drawing></w:r><w:r><w:footnoteReference w:id=\"2\"/></w:r></w:p>"
        val d = exito(leer(ApoyoK14.docx(cuerpo)))
        assertEquals(listOf(Parrafo(listOf(Tramo("antes"))), Imagen("Un gato")), d.bloques)
        assertEquals(1, d.avisos.size)
        assertEquals(CodigoAviso.CONTENIDO_OMITIDO, d.avisos[0].codigo)
    }

    @Test
    fun K14_docx_avisosUnoPorTipo_comentariosEncabezadosYCuadros() {
        val cuerpo =
            "<w:p><w:r><w:commentReference w:id=\"0\"/><w:footnoteReference w:id=\"2\"/><w:footnoteReference w:id=\"3\"/></w:r></w:p>" +
                "<w:p><w:r><w:txbxContent><w:p><w:r><w:t>dentro</w:t></w:r></w:p></w:txbxContent></w:r></w:p>" +
                "<w:sectPr><w:headerReference w:type=\"default\"/></w:sectPr>"
        val d = exito(leer(ApoyoK14.docx(cuerpo)))
        assertTrue(d.bloques.isEmpty())
        assertEquals(4, d.avisos.size)
        assertTrue(d.avisos.all { it.codigo == CodigoAviso.CONTENIDO_OMITIDO })
    }

    @Test
    fun K14_docx_metadatosDeCoreXml() {
        val core = "<cp:coreProperties xmlns:cp=\"http://schemas.openxmlformats.org/package/2006/metadata/core-properties\" " +
            "xmlns:dc=\"http://purl.org/dc/elements/1.1/\"><dc:title>Mi título</dc:title><dc:creator>Ana</dc:creator></cp:coreProperties>"
        val d = exito(leer(ApoyoK14.docx(p("x"), core = core)))
        assertEquals("Mi título", d.metadatos.titulo)
        assertEquals("Ana", d.metadatos.autor)
    }

    @Test
    fun K14_docx_maxBloquesCortaYAvisa() {
        val d = exito(leer(ApoyoK14.docx(p("1") + p("2") + p("3")), Limites(maxBloques = 2)))
        assertEquals(2, d.bloques.size)
        assertEquals(CodigoAviso.LIMITE_ALCANZADO, d.avisos.single().codigo)
    }
}
