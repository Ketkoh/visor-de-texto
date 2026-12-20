package io.github.cake.visordetexto.core.documento.lectores

import io.github.cake.visordetexto.core.documento.Bloque
import io.github.cake.visordetexto.core.documento.CodigoAviso
import io.github.cake.visordetexto.core.documento.Documento
import io.github.cake.visordetexto.core.documento.ImagenesK54
import io.github.cake.visordetexto.core.documento.Imagen
import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.documento.Lista
import io.github.cake.visordetexto.core.documento.Parrafo
import io.github.cake.visordetexto.core.documento.ResultadoLectura
import io.github.cake.visordetexto.core.documento.Tabla
import io.github.cake.visordetexto.core.documento.TipoImagen
import io.github.cake.visordetexto.core.documento.Tramo
import io.github.cake.visordetexto.core.documento.CodigoError
import io.github.cake.visordetexto.core.documento.lectores.ApoyoK14.exito
import io.github.cake.visordetexto.core.documento.lectores.ApoyoK14.flujo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class K54ImagenesDocxTest {
    private val lector = LectorDocx()
    private val cab = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
    private val tipoImg = "http://schemas.openxmlformats.org/officeDocument/2006/relationships/image"

    private val avisoExternas = "Se omitieron imágenes externas o vinculadas: la app no descarga nada"
    private val avisoFormato = "Algunas imágenes no se muestran por su formato (por ejemplo EMF o WMF)"
    private val avisoTamano = "Algunas imágenes no se muestran por superar los límites de tamaño o cantidad"

    private fun rel(id: String, destino: String, externa: Boolean = false) =
        "<Relationship Id=\"$id\" Type=\"$tipoImg\" Target=\"$destino\"" +
            (if (externa) " TargetMode=\"External\"" else "") + "/>"

    private fun rels(vararg r: String) =
        "$cab<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">${r.joinToString("")}</Relationships>"

    private fun dibujo(atributosBlip: String, alt: String = "una foto") =
        "<w:r><w:drawing><wp:inline><wp:docPr id=\"1\" name=\"Imagen 1\" descr=\"$alt\"/>" +
            "<a:graphic xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\"><a:graphicData>" +
            "<pic:pic xmlns:pic=\"http://schemas.openxmlformats.org/drawingml/2006/picture\"><pic:blipFill>" +
            "<a:blip $atributosBlip/></pic:blipFill></pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing></w:r>"

    private fun parrafoImg(embed: String, alt: String = "una foto") = "<w:p>${dibujo("r:embed=\"$embed\"", alt)}</w:p>"
    private fun p(t: String) = "<w:p><w:r><w:t>$t</w:t></w:r></w:p>"

    private fun docx(cuerpo: String, relaciones: String?, vararg medios: Pair<String, ByteArray>): ByteArray {
        val e = ArrayList<Pair<String, ByteArray>>()
        e.add("word/document.xml" to ApoyoK14.docxXml(cuerpo).toByteArray())
        relaciones?.let { e.add("word/_rels/document.xml.rels" to it.toByteArray()) }
        e.addAll(medios)
        return ApoyoK14.zip(e)
    }

    private fun leer(b: ByteArray, l: Limites = Limites()) = lector.leer(flujo(b), l)

    private fun imagenes(d: Documento): List<Imagen> = d.bloques.filterIsInstance<Imagen>()

    private fun detalles(d: Documento) = d.avisos.map { it.detalle }

    private val png = ImagenesK54.pngReal(4, 3)

    @Test
    fun K54_docx_imagenIncrustada_tieneDatosPngDimensionesYAlt() {
        val b = docx(parrafoImg("rId1") + p("fin"), rels(rel("rId1", "media/x.png")), "word/media/x.png" to png)
        val d = exito(leer(b))
        val img = imagenes(d).single()
        assertEquals("una foto", img.textoAlternativo)
        val datos = img.datos!!
        assertEquals(TipoImagen.PNG, datos.tipo)
        assertEquals(4, datos.ancho)
        assertEquals(3, datos.alto)
        assertTrue(png.contentEquals(datos.bytes))
        assertTrue(d.avisos.isEmpty())
    }

    @Test
    fun K54_docx_rutasValidas_relativaAbsolutaYConPuntosPuntoSeCargan() {
        for (destino in listOf("media/x.png", "/word/media/x.png", "../word/media/x.png", "./media/x.png")) {
            val b = docx(parrafoImg("rId1"), rels(rel("rId1", destino)), "word/media/x.png" to png)
            assertNotNull("destino $destino", imagenes(exito(leer(b))).single().datos)
        }
    }

    @Test
    fun K54_docx_rutasQueEscapanDelPaqueteNoSeCargan() {
        for (destino in listOf("../../evil.png", "../../../word/media/x.png", "media/../../x.png", "..\\evil.png", "file:///etc/x.png")) {
            val b = docx(
                parrafoImg("rId1") + p("despues"),
                rels(rel("rId1", destino)),
                "word/media/x.png" to png,
                "evil.png" to png,
            )
            val d = exito(leer(b))
            assertNull("destino $destino", imagenes(d).single().datos)
            assertTrue("destino $destino", d.bloques.last() is Parrafo)
        }
    }

    @Test
    fun K54_docx_rutaFueraDeWordMedia_seTrataComoNoSoportada() {
        val b = docx(
            parrafoImg("rId1"),
            rels(rel("rId1", "embeddings/x.png")),
            "word/embeddings/x.png" to png,
        )
        val d = exito(leer(b))
        assertNull(imagenes(d).single().datos)
        assertTrue(detalles(d).contains(avisoFormato))
    }

    @Test
    fun K54_docx_relacionExternaYBlipConLink_noCargaYAvisa() {
        val externa = docx(parrafoImg("rId1") + p("despues"), rels(rel("rId1", "http://example.org/a.png", externa = true)))
        val d1 = exito(leer(externa))
        assertNull(imagenes(d1).single().datos)
        assertEquals("una foto", imagenes(d1).single().textoAlternativo)
        assertEquals(listOf(avisoExternas), detalles(d1))
        assertEquals(CodigoAviso.CONTENIDO_OMITIDO, d1.avisos.single().codigo)

        val enlazada = docx("<w:p>${dibujo("r:link=\"rId2\"")}</w:p>", rels(rel("rId2", "http://example.org/b.png", externa = true)))
        val d2 = exito(leer(enlazada))
        assertNull(imagenes(d2).single().datos)
        assertEquals(listOf(avisoExternas), detalles(d2))

        // Con embed y link a la vez se trata como vinculada.
        val ambas = docx(
            "<w:p>${dibujo("r:embed=\"rId1\" r:link=\"rId2\"")}</w:p>",
            rels(rel("rId1", "media/x.png"), rel("rId2", "http://example.org/c.png", externa = true)),
            "word/media/x.png" to png,
        )
        assertNull(imagenes(exito(leer(ambas))).single().datos)
    }

    @Test
    fun K54_docx_vmlImagedata_internaSeCarga_yExternaNo_conTitulo() {
        val vml = { id: String ->
            "<w:p><w:r><w:pict><v:shape xmlns:v=\"urn:schemas-microsoft-com:vml\" xmlns:o=\"urn:schemas-microsoft-com:office:office\">" +
                "<v:imagedata r:id=\"$id\" o:title=\"titulo vml\"/></v:shape></w:pict></w:r></w:p>"
        }
        val interna = docx(vml("rId1"), rels(rel("rId1", "media/x.png")), "word/media/x.png" to png)
        val img = imagenes(exito(leer(interna))).single()
        assertNotNull(img.datos)
        assertEquals("titulo vml", img.textoAlternativo)

        val externa = docx(vml("rId1"), rels(rel("rId1", "https://example.org/x.png", externa = true)))
        val d = exito(leer(externa))
        assertNull(imagenes(d).single().datos)
        assertTrue(detalles(d).contains(avisoExternas))
    }

    @Test
    fun K54_docx_imagenMayorQueMaxBytesImagen_seDescartaYElRestoSeLee() {
        val b = docx(parrafoImg("rId1") + p("texto posterior"), rels(rel("rId1", "media/x.png")), "word/media/x.png" to png)
        val d = exito(leer(b, Limites(maxBytesImagen = 10)))
        assertNull(imagenes(d).single().datos)
        assertTrue(detalles(d).contains(avisoTamano))
        assertEquals(CodigoAviso.LIMITE_ALCANZADO, d.avisos.single { it.detalle == avisoTamano }.codigo)
        val ultimo = d.bloques.last() as Parrafo
        assertEquals("texto posterior", ultimo.tramos.single().texto)
    }

    @Test
    fun K54_docx_masImagenesQueMaxImagenes_laSiguienteSeDescarta() {
        val b = docx(
            parrafoImg("rId1") + parrafoImg("rId2") + p("fin"),
            rels(rel("rId1", "media/a.png"), rel("rId2", "media/b.png")),
            "word/media/a.png" to png,
            "word/media/b.png" to ImagenesK54.pngReal(5, 5),
        )
        val d = exito(leer(b, Limites(maxImagenes = 1)))
        val ims = imagenes(d)
        assertEquals(2, ims.size)
        assertNotNull(ims[0].datos)
        assertNull(ims[1].datos)
        assertTrue(detalles(d).contains(avisoTamano))
        assertEquals("fin", ((d.bloques.last() as Parrafo).tramos.single().texto))
    }

    @Test
    fun K54_docx_totalDeImagenesAlcanzado_lasSiguientesSeDescartan() {
        val b2 = ImagenesK54.pngReal(6, 6)
        val b = docx(
            parrafoImg("rId1") + parrafoImg("rId2"),
            rels(rel("rId1", "media/a.png"), rel("rId2", "media/b.png")),
            "word/media/a.png" to png,
            "word/media/b.png" to b2,
        )
        val d = exito(leer(b, Limites(maxBytesImagenesTotal = png.size.toLong() + 5)))
        val ims = imagenes(d)
        assertNotNull(ims[0].datos)
        assertNull(ims[1].datos)
        assertTrue(detalles(d).contains(avisoTamano))
    }

    @Test
    fun K54_docx_dimensionesFueraDeTope_seDescartan() {
        val enorme = ImagenesK54.pngSoloCabecera(50_000, 50_000)
        val b = docx(parrafoImg("rId1") + p("fin"), rels(rel("rId1", "media/x.png")), "word/media/x.png" to enorme)
        val d = exito(leer(b))
        assertNull(imagenes(d).single().datos)
        assertTrue(detalles(d).contains(avisoTamano))
        assertTrue(d.bloques.last() is Parrafo)
        // Cada lado dentro del tope pero demasiados píxeles en total.
        val muchos = ImagenesK54.pngSoloCabecera(9_000, 9_000)
        val d2 = exito(leer(docx(parrafoImg("rId1"), rels(rel("rId1", "media/x.png")), "word/media/x.png" to muchos)))
        assertNull(imagenes(d2).single().datos)
    }

    @Test
    fun K54_docx_emfOBytesNoReconocidos_quedanComoMarcadorConAvisoDeFormato() {
        for ((nombre, bytes) in listOf("x.emf" to ImagenesK54.emf(), "x.png" to ByteArray(50) { 7 })) {
            val b = docx(parrafoImg("rId1") + p("fin"), rels(rel("rId1", "media/$nombre")), "word/media/$nombre" to bytes)
            val d = exito(leer(b))
            assertNull(imagenes(d).single().datos)
            assertEquals("una foto", imagenes(d).single().textoAlternativo)
            assertEquals(listOf(avisoFormato), detalles(d))
        }
    }

    @Test
    fun K54_docx_imagenEnCeldaDeTablaYEnElementoDeLista_conservaSusDatos() {
        val tabla = "<w:tbl><w:tr><w:tc><w:p><w:r><w:t>celda</w:t></w:r>${dibujo("r:embed=\"rId1\"")}</w:p></w:tc></w:tr></w:tbl>"
        val lista = "<w:p><w:pPr><w:numPr><w:ilvl w:val=\"0\"/><w:numId w:val=\"1\"/></w:numPr></w:pPr>" +
            "<w:r><w:t>item</w:t></w:r>${dibujo("r:embed=\"rId1\"")}</w:p>"
        val b = docx(tabla + lista, rels(rel("rId1", "media/x.png")), "word/media/x.png" to png)
        val d = exito(leer(b))
        assertTrue(d.bloques.any { it is Tabla })
        val enTabla = d.bloques.filterIsInstance<Imagen>().single()
        assertNotNull(enTabla.datos)
        val l = d.bloques.filterIsInstance<Lista>().single()
        val enLista = l.elementos.single().bloques.filterIsInstance<Imagen>().single()
        assertNotNull(enLista.datos)
        assertEquals(TipoImagen.PNG, enLista.datos!!.tipo)
    }

    @Test
    fun K54_docx_sinImagenes_mismosBloquesYSinAvisosNuevos() {
        val d = exito(leer(ApoyoK14.docx(p("hola") + p("mundo"))))
        assertEquals(listOf<Bloque>(Parrafo(listOf(Tramo("hola"))), Parrafo(listOf(Tramo("mundo")))), d.bloques)
        assertTrue(d.avisos.isEmpty())
        // Un dibujo sin imagen (forma, gráfico) sigue como marcador sin avisos nuevos.
        val sinBlip = ApoyoK14.docx("<w:p><w:r><w:drawing><wp:inline><wp:docPr id=\"1\" name=\"f\" descr=\"forma\"/></wp:inline></w:drawing></w:r></w:p>")
        val d2 = exito(leer(sinBlip))
        assertEquals(listOf<Bloque>(Imagen("forma")), d2.bloques)
        assertTrue(d2.avisos.isEmpty())
    }

    @Test
    fun K54_docx_limitesGlobalesSiguenAbortando() {
        val b = docx(parrafoImg("rId1"), rels(rel("rId1", "media/x.png")), "word/media/x.png" to ByteArray(5000))
        val r = leer(b, Limites(maxBytesDescomprimidos = 2000))
        assertTrue(r is ResultadoLectura.Error)
        assertEquals(CodigoError.LIMITE_EXCEDIDO, (r as ResultadoLectura.Error).codigo)
    }

    @Test
    fun K54_docx_targetCodificadoMayusculasOUrlSinTargetMode_noSeCarga() {
        for (destino in listOf("%2e%2e/evil.png", "Word/Media/x.png", "http://ejemplo.invalid/x.png")) {
            val b = docx(
                parrafoImg("rId1") + p("fin"),
                rels(rel("rId1", destino)),
                "word/media/x.png" to png,
                "Word/Media/x.png" to png,
                "evil.png" to png,
            )
            val d = exito(leer(b))
            assertNull("destino $destino", imagenes(d).single().datos)
            assertTrue("destino $destino", detalles(d).contains(avisoFormato))
        }
    }

    @Test
    fun K54_rutaDentroDelPaquete_normaliza() {
        assertEquals("word/media/x.png", rutaDentroDelPaquete("media/x.png"))
        assertEquals("word/media/x.png", rutaDentroDelPaquete("../word/media/x.png"))
        assertEquals("word/media/x.png", rutaDentroDelPaquete("/word/media/x.png"))
        assertNull(rutaDentroDelPaquete("../../evil.png"))
        assertNull(rutaDentroDelPaquete("/../evil.png"))
        assertNull(rutaDentroDelPaquete(""))
    }
}
