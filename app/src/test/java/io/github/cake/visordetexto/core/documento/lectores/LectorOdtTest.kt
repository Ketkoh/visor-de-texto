package io.github.cake.visordetexto.core.documento.lectores

import io.github.cake.visordetexto.core.documento.Celda
import io.github.cake.visordetexto.core.documento.CodigoAviso
import io.github.cake.visordetexto.core.documento.ElementoLista
import io.github.cake.visordetexto.core.documento.Encabezado
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.Imagen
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

class LectorOdtTest {
    private val lector = LectorOdt()

    @Test
    fun K14_odt_encabezadoSpanNegritaListaTablaEnlaceYEspacios() {
        val estilos =
            "<style:style style:name=\"T1\" style:family=\"text\"><style:text-properties fo:font-weight=\"bold\"/></style:style>" +
                "<text:list-style style:name=\"L1\"><text:list-level-style-number text:level=\"1\"/></text:list-style>"
        val contenido =
            "<text:h text:outline-level=\"2\">Título</text:h>" +
                "<text:p>Hola <text:span text:style-name=\"T1\">negrita</text:span> y<text:s text:c=\"3\"/>fin " +
                "<text:a xlink:href=\"$URL\">enlace</text:a></text:p>" +
                "<text:list text:style-name=\"L1\"><text:list-item><text:p>uno</text:p></text:list-item>" +
                "<text:list-item><text:p>dos</text:p></text:list-item></text:list>" +
                "<table:table><table:table-row><table:table-cell><text:p>a</text:p></table:table-cell>" +
                "<table:table-cell><text:p>b</text:p></table:table-cell></table:table-row></table:table>"
        val d = exito(lector.leer(flujo(ApoyoK14.odt(contenido, estilos))))
        assertEquals(
            listOf(
                Encabezado(2, listOf(Tramo("Título"))),
                Parrafo(
                    listOf(
                        Tramo("Hola "),
                        Tramo("negrita", negrita = true),
                        Tramo(" y   fin "),
                        Tramo("enlace", enlace = URL),
                    ),
                ),
                Lista(
                    true,
                    listOf(
                        ElementoLista(listOf(Parrafo(listOf(Tramo("uno"))))),
                        ElementoLista(listOf(Parrafo(listOf(Tramo("dos"))))),
                    ),
                ),
                Tabla(listOf(listOf(Celda(listOf(Tramo("a"))), Celda(listOf(Tramo("b"))))), false),
            ),
            d.bloques,
        )
        assertEquals(FormatoDocumento.ODT, d.metadatos.formatoOrigen)
        assertTrue(d.avisos.isEmpty())
    }

    @Test
    fun K14_odt_listaConVinetaYAnidadaHeredaEstilo() {
        val estilos =
            "<text:list-style style:name=\"LB\"><text:list-level-style-bullet text:level=\"1\"/></text:list-style>"
        val contenido =
            "<text:list text:style-name=\"LB\"><text:list-item><text:p>a</text:p>" +
                "<text:list><text:list-item><text:p>a1</text:p></text:list-item></text:list></text:list-item></text:list>"
        val d = exito(lector.leer(flujo(ApoyoK14.odt(contenido, estilos))))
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
                    ),
                ),
            ),
            d.bloques,
        )
    }

    @Test
    fun K14_odt_cursivaYNegritaHeredadaDelEstiloDeParrafoEnStylesXml() {
        val styles = ApoyoK14.stylesOdt(
            "<style:style style:name=\"Fuerte\" style:family=\"paragraph\"><style:text-properties fo:font-weight=\"bold\"/></style:style>",
        )
        val auto =
            "<style:style style:name=\"P1\" style:family=\"paragraph\" style:parent-style-name=\"Fuerte\"/>" +
                "<style:style style:name=\"T2\" style:family=\"text\"><style:text-properties fo:font-style=\"italic\"/></style:style>"
        val contenido =
            "<text:p text:style-name=\"P1\">todo <text:span text:style-name=\"T2\">ambos</text:span></text:p>"
        val d = exito(lector.leer(flujo(ApoyoK14.odt(contenido, auto, stylesXml = styles))))
        assertEquals(
            listOf(Parrafo(listOf(Tramo("todo ", negrita = true), Tramo("ambos", negrita = true, cursiva = true)))),
            d.bloques,
        )
    }

    @Test
    fun K14_odt_imagenConAltYSaltosDeLinea() {
        val contenido =
            "<text:p>a<text:tab/>b<text:line-break/>c<draw:frame><draw:image xlink:href=\"Pictures/x.png\"/>" +
                "<svg:title>Mi foto</svg:title><svg:desc>otra</svg:desc></draw:frame></text:p>"
        val d = exito(lector.leer(flujo(ApoyoK14.odt(contenido))))
        assertEquals(listOf(Parrafo(listOf(Tramo("a\tb\nc"))), Imagen("Mi foto")), d.bloques)
    }

    @Test
    fun K14_odt_notasYCuadrosDeTextoGeneranAviso() {
        val contenido =
            "<text:p>texto<text:note><text:note-body><text:p>nota</text:p></text:note-body></text:note></text:p>"
        val d = exito(lector.leer(flujo(ApoyoK14.odt(contenido))))
        assertEquals(listOf(Parrafo(listOf(Tramo("texto")))), d.bloques)
        assertEquals(CodigoAviso.CONTENIDO_OMITIDO, d.avisos.single().codigo)
    }

    @Test
    fun K14_odt_metadatosDeMetaXml() {
        val d = exito(lector.leer(flujo(ApoyoK14.odt("<text:p>x</text:p>", meta = ApoyoK14.metaOdt("Mi título", "Ana")))))
        assertEquals("Mi título", d.metadatos.titulo)
        assertEquals("Ana", d.metadatos.autor)
    }
}
