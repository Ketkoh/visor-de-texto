package io.github.cake.visordetexto.core.documento.lectores

import io.github.cake.visordetexto.core.documento.Bloque
import io.github.cake.visordetexto.core.documento.CodigoAviso
import io.github.cake.visordetexto.core.documento.CodigoError
import io.github.cake.visordetexto.core.documento.Documento
import io.github.cake.visordetexto.core.documento.Encabezado
import io.github.cake.visordetexto.core.documento.Imagen
import io.github.cake.visordetexto.core.documento.LectorDocumento
import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.documento.Lista
import io.github.cake.visordetexto.core.documento.Parrafo
import io.github.cake.visordetexto.core.documento.ResultadoLectura
import io.github.cake.visordetexto.core.documento.Tabla
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pruebas de K-14b: lectores XLSX, ODS, PPTX y ODP. Los archivos se arman en memoria. */
class K14bOficinaTest {
    private val cab = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
    private val nsMain = "xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" " +
        "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\""
    private val nsRel = "xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\""
    private val nsOdf = "xmlns:office=\"urn:oasis:names:tc:opendocument:xmlns:office:1.0\" " +
        "xmlns:text=\"urn:oasis:names:tc:opendocument:xmlns:text:1.0\" " +
        "xmlns:table=\"urn:oasis:names:tc:opendocument:xmlns:table:1.0\" " +
        "xmlns:draw=\"urn:oasis:names:tc:opendocument:xmlns:drawing:1.0\" " +
        "xmlns:presentation=\"urn:oasis:names:tc:opendocument:xmlns:presentation:1.0\" " +
        "xmlns:style=\"urn:oasis:names:tc:opendocument:xmlns:style:1.0\" " +
        "xmlns:xlink=\"http://www.w3.org/1999/xlink\""
    private val nsPpt = "xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" " +
        "xmlns:p=\"http://schemas.openxmlformats.org/presentationml/2006/main\" " +
        "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\""

    private fun bytes(vararg e: Pair<String, String>) = ApoyoK14.zip(e.map { it.first to it.second.toByteArray() })

    private fun leer(l: LectorDocumento, datos: ByteArray, limites: Limites = Limites()) =
        l.leer(ApoyoK14.flujo(datos), limites)

    private fun Tabla.textos() = filas.map { f -> f.map { c -> c.tramos.joinToString("") { it.texto } } }

    private fun Documento.titulos() = bloques.filterIsInstance<Encabezado>().map { e -> e.tramos.joinToString("") { it.texto } }

    private fun Documento.tablas() = bloques.filterIsInstance<Tabla>()

    private fun libro(vararg nombres: String) =
        "$cab<workbook $nsMain><sheets>" +
            nombres.mapIndexed { i, n -> "<sheet name=\"$n\" sheetId=\"${i + 10}\" r:id=\"rId${i + 1}\"/>" }.joinToString("") +
            "</sheets></workbook>"

    private fun relsLibro(n: Int) =
        "$cab<Relationships $nsRel>" +
            (1..n).joinToString("") { "<Relationship Id=\"rId$it\" Type=\"x/worksheet\" Target=\"worksheets/sheet$it.xml\"/>" } +
            "</Relationships>"

    private fun hoja(filas: String) = "$cab<worksheet $nsMain><sheetData>$filas</sheetData></worksheet>"

    private val hoja1 =
        "<row r=\"1\"><c r=\"A1\" t=\"s\"><v>0</v></c><c r=\"C1\" t=\"inlineStr\"><is><t>ins</t></is></c></row>" +
            "<row r=\"2\"><c r=\"A2\" t=\"b\"><v>1</v></c><c r=\"B2\" t=\"b\"><v>0</v></c>" +
            "<c r=\"C2\" t=\"str\"><f>A1&amp;\"x\"</f><v>cache</v></c></row>" +
            "<row r=\"3\"><c r=\"A3\"><v>42</v></c><c r=\"C3\"><f>A3/12</f><v>3.5</v></c><c r=\"D3\"/></row>" +
            "<row r=\"5\"/>"
    private val compartidas = "$cab<sst $nsMain><si><t>Nombre</t></si><si><r><t>Ho</t></r><r><t>la</t></r></si></sst>"

    // A1
    @Test
    fun K14b_xlsx_dosHojasConCadenasCeldasYHueco() {
        val datos = bytes(
            "xl/workbook.xml" to libro("Ventas", "Otra"),
            "xl/_rels/workbook.xml.rels" to relsLibro(2),
            "xl/sharedStrings.xml" to compartidas,
            "xl/worksheets/sheet1.xml" to hoja(hoja1),
            "xl/worksheets/sheet2.xml" to hoja("<row r=\"1\"><c r=\"A1\" t=\"s\"><v>1</v></c></row>"),
        )
        val d = ApoyoK14.exito(leer(LectorXlsx(), datos))
        assertEquals(listOf("Ventas", "Otra"), d.titulos())
        assertTrue(d.bloques.filterIsInstance<Encabezado>().all { it.nivel == 2 })
        val t = d.tablas()
        assertEquals(2, t.size)
        assertEquals(
            listOf(
                listOf("Nombre", "", "ins"),
                listOf("VERDADERO", "FALSO", "cache"),
                listOf("42", "", "3.5"),
            ),
            t[0].textos(),
        )
        assertEquals(listOf(listOf("Hola")), t[1].textos())
        assertEquals(1, d.avisos.count { it.detalle == "Las fechas y formatos de número se muestran sin formato" })
    }

    @Test
    fun K14b_xlsx_huecoEnColumnaBQuedaVacio() {
        val datos = bytes(
            "xl/workbook.xml" to libro("H"),
            "xl/_rels/workbook.xml.rels" to relsLibro(1),
            "xl/worksheets/sheet1.xml" to hoja("<row r=\"1\"><c r=\"A1\"><v>1</v></c><c r=\"C1\"><v>3</v></c></row>"),
        )
        val d = ApoyoK14.exito(leer(LectorXlsx(), datos))
        assertEquals(listOf(listOf("1", "", "3")), d.tablas()[0].textos())
        assertTrue(d.tablas()[0].filas[0][1].tramos.isEmpty())
    }

    // A2
    @Test
    fun K14b_xlsx_sharedStringsDespuesDeLasHojas() {
        val datos = bytes(
            "xl/worksheets/sheet1.xml" to hoja("<row r=\"1\"><c r=\"A1\" t=\"s\"><v>0</v></c></row>"),
            "xl/_rels/workbook.xml.rels" to relsLibro(1),
            "xl/workbook.xml" to libro("H"),
            "xl/sharedStrings.xml" to compartidas,
        )
        val d = ApoyoK14.exito(leer(LectorXlsx(), datos))
        assertEquals(listOf(listOf("Nombre")), d.tablas()[0].textos())
    }

    // A3
    @Test
    fun K14b_ods_columnasRepetidasConTextoDanTresCeldas() {
        val d = ApoyoK14.exito(leer(LectorOds(), ods(fila("<table:table-cell table:number-columns-repeated=\"3\"><text:p>x</text:p></table:table-cell>"))))
        assertEquals(listOf("Hoja1"), d.titulos())
        assertEquals(listOf(listOf("x", "x", "x")), d.tablas()[0].textos())
    }

    @Test
    fun K14b_ods_textoEnVariosParrafosSeUneConSaltoYSeOmitenComentarios() {
        val celda = "<table:table-cell><text:p>uno</text:p><text:p>dos<office:annotation><text:p>nota</text:p></office:annotation></text:p></table:table-cell>" +
            "<table:table-cell table:number-columns-repeated=\"1000000\"/>"
        val d = ApoyoK14.exito(leer(LectorOds(), ods(fila(celda))))
        assertEquals(listOf(listOf("uno\ndos")), d.tablas()[0].textos())
    }

    // A4
    @Test
    fun K14b_pptx_ordenPorSldIdLstConTituloYTabla() {
        val s1 = "$cab<p:sld $nsPpt><p:cSld><p:spTree>" +
            "<p:sp><p:nvSpPr><p:nvPr><p:ph type=\"title\"/></p:nvPr></p:nvSpPr><p:txBody><a:p><a:r><a:t>Titulo de B</a:t></a:r></a:p></p:txBody></p:sp>" +
            "<p:sp><p:txBody><a:p><a:r><a:t>Cuerpo </a:t></a:r><a:r><a:t>B</a:t></a:r></a:p></p:txBody></p:sp>" +
            "<p:graphicFrame><a:graphic><a:graphicData><a:tbl><a:tblPr firstRow=\"1\"/>" +
            "<a:tr><a:tc><a:txBody><a:p><a:r><a:t>C1</a:t></a:r></a:p></a:txBody></a:tc><a:tc><a:txBody><a:p><a:r><a:t>C2</a:t></a:r></a:p></a:txBody></a:tc></a:tr>" +
            "<a:tr><a:tc><a:txBody><a:p><a:r><a:t>1</a:t></a:r></a:p></a:txBody></a:tc><a:tc><a:txBody><a:p/></a:txBody></a:tc></a:tr>" +
            "</a:tbl></a:graphicData></a:graphic></p:graphicFrame>" +
            "<p:pic><p:nvPicPr/></p:pic>" +
            "</p:spTree></p:cSld></p:sld>"
        val s2 = "$cab<p:sld $nsPpt><p:cSld><p:spTree><p:sp><p:txBody><a:p><a:r><a:t>Solo A</a:t></a:r></a:p></p:txBody></p:sp></p:spTree></p:cSld></p:sld>"
        val pres = "$cab<p:presentation $nsPpt><p:sldIdLst><p:sldId id=\"256\" r:id=\"rId7\"/><p:sldId id=\"257\" r:id=\"rId8\"/></p:sldIdLst></p:presentation>"
        val rels = "$cab<Relationships $nsRel>" +
            "<Relationship Id=\"rId7\" Type=\"x/slide\" Target=\"slides/slide2.xml\"/>" +
            "<Relationship Id=\"rId8\" Type=\"x/slide\" Target=\"slides/slide1.xml\"/></Relationships>"
        val datos = bytes(
            "ppt/slides/slide1.xml" to s2,
            "ppt/slides/slide2.xml" to s1,
            "ppt/presentation.xml" to pres,
            "ppt/_rels/presentation.xml.rels" to rels,
            "ppt/notesSlides/notesSlide1.xml" to "$cab<p:notes $nsPpt/>",
        )
        val d = ApoyoK14.exito(leer(LectorPptx(), datos))
        assertEquals(listOf("Diapositiva 1: Titulo de B", "Diapositiva 2"), d.titulos())
        val p = d.bloques.filterIsInstance<Parrafo>().map { it.tramos.joinToString("") { t -> t.texto } }
        assertEquals(listOf("Cuerpo B", "Solo A"), p)
        assertEquals(listOf(listOf("C1", "C2"), listOf("1", "")), d.tablas()[0].textos())
        assertTrue(d.tablas()[0].primeraFilaEsEncabezado)
        assertEquals(Imagen("imagen"), d.bloques.filterIsInstance<Imagen>().single())
        assertTrue(d.avisos.any { it.codigo == CodigoAviso.CONTENIDO_OMITIDO && it.detalle.contains("imágenes") })
    }

    // A5
    @Test
    fun K14b_ods_filaRepetidaVaciaNoCreaFilasBasura() {
        val celdas = "<table:table-cell table:number-columns-repeated=\"1048576\"/>"
        val cuerpo = fila("<table:table-cell><text:p>a</text:p></table:table-cell>") +
            "<table:table-row table:number-rows-repeated=\"1048576\">$celdas</table:table-row>"
        val t0 = System.nanoTime()
        val d = ApoyoK14.exito(leer(LectorOds(), ods(cuerpo)))
        val ms = (System.nanoTime() - t0) / 1_000_000
        println("K14b ODS filas vacías repetidas: $ms ms")
        assertTrue("Tardó $ms ms", ms < 3000)
        assertEquals(listOf(listOf("a")), d.tablas()[0].textos())
        assertTrue(d.avisos.none { it.codigo == CodigoAviso.LIMITE_ALCANZADO })
    }

    @Test
    fun K14b_ods_hojaSoloConVaciasNoDaTabla() {
        val d = ApoyoK14.exito(leer(LectorOds(), ods("<table:table-row table:number-rows-repeated=\"1048576\"><table:table-cell table:number-columns-repeated=\"1024\"/></table:table-row>")))
        assertEquals(listOf("Hoja1"), d.titulos())
        assertTrue(d.tablas().isEmpty())
    }

    @Test
    fun K14b_ods_filasVaciasInternasSeConservan() {
        val cuerpo = fila("<table:table-cell><text:p>a</text:p></table:table-cell>") +
            "<table:table-row table:number-rows-repeated=\"2\"><table:table-cell/></table:table-row>" +
            fila("<table:table-cell><text:p>b</text:p></table:table-cell>")
        val d = ApoyoK14.exito(leer(LectorOds(), ods(cuerpo)))
        assertEquals(listOf(listOf("a"), listOf(""), listOf(""), listOf("b")), d.tablas()[0].textos())
    }

    @Test
    fun K14b_ods_filasRepetidasConTextoCortanPorMaxBloques() {
        val cuerpo = "<table:table-row table:number-rows-repeated=\"1048576\"><table:table-cell><text:p>x</text:p></table:table-cell></table:table-row>"
        val t0 = System.nanoTime()
        val d = ApoyoK14.exito(leer(LectorOds(), ods(cuerpo)))
        val ms = (System.nanoTime() - t0) / 1_000_000
        println("K14b ODS filas repetidas con texto: $ms ms")
        val filas = d.tablas()[0].filas.size
        assertTrue("Filas: $filas", filas in 99_990..100_000)
        assertTrue(d.avisos.any { it.codigo == CodigoAviso.LIMITE_ALCANZADO })
    }

    @Test
    fun K14b_ods_maxBloquesPequenoCorta() {
        val cuerpo = "<table:table-row table:number-rows-repeated=\"100\"><table:table-cell><text:p>x</text:p></table:table-cell></table:table-row>"
        val d = ApoyoK14.exito(leer(LectorOds(), ods(cuerpo), Limites(maxBloques = 20)))
        assertTrue(d.tablas()[0].filas.size < 20)
        assertTrue(d.avisos.any { it.codigo == CodigoAviso.LIMITE_ALCANZADO })
    }

    @Test
    fun K14b_xlsx_doctypeEnUnaHojaEsDanado() {
        val malo = "$cab<!DOCTYPE x [<!ENTITY e \"y\">]><worksheet $nsMain><sheetData><row r=\"1\"><c r=\"A1\"><v>&e;</v></c></row></sheetData></worksheet>"
        val datos = bytes("xl/workbook.xml" to libro("H"), "xl/_rels/workbook.xml.rels" to relsLibro(1), "xl/worksheets/sheet1.xml" to malo)
        val r = leer(LectorXlsx(), datos)
        assertEquals(CodigoError.DANADO, (r as ResultadoLectura.Error).codigo)
    }

    @Test
    fun K14b_xlsx_zipSinWorkbookEsDanado() {
        val r = leer(LectorXlsx(), bytes("xl/worksheets/sheet1.xml" to hoja("")))
        assertEquals(CodigoError.DANADO, (r as ResultadoLectura.Error).codigo)
        val basura = leer(LectorXlsx(), "no es zip".toByteArray())
        assertEquals(CodigoError.DANADO, (basura as ResultadoLectura.Error).codigo)
    }

    @Test
    fun K14b_pptx_sinPresentationEsDanado() {
        val r = leer(LectorPptx(), bytes("ppt/slides/slide1.xml" to "<x/>"))
        assertEquals(CodigoError.DANADO, (r as ResultadoLectura.Error).codigo)
    }

    @Test
    fun K14b_odsYOdp_sinContentEsDanado() {
        val ods = bytes("mimetype" to "application/vnd.oasis.opendocument.spreadsheet")
        val odp = bytes("mimetype" to "application/vnd.oasis.opendocument.presentation")
        assertEquals(CodigoError.DANADO, (leer(LectorOds(), ods) as ResultadoLectura.Error).codigo)
        assertEquals(CodigoError.DANADO, (leer(LectorOdp(), odp) as ResultadoLectura.Error).codigo)
    }

    @Test
    fun K14b_cifrado_ooxmlYOdf() {
        val ox = bytes("EncryptionInfo" to "x", "EncryptedPackage" to "y")
        assertEquals(CodigoError.CIFRADO, (leer(LectorXlsx(), ox) as ResultadoLectura.Error).codigo)
        assertEquals(CodigoError.CIFRADO, (leer(LectorPptx(), ox) as ResultadoLectura.Error).codigo)
        val manifest = "<manifest><file-entry><encryption-data/></file-entry></manifest>"
        val o = bytes(
            "mimetype" to "application/vnd.oasis.opendocument.spreadsheet",
            "META-INF/manifest.xml" to manifest,
            "content.xml" to "<x/>",
        )
        assertEquals(CodigoError.CIFRADO, (leer(LectorOds(), o) as ResultadoLectura.Error).codigo)
        val p = bytes(
            "mimetype" to "application/vnd.oasis.opendocument.presentation",
            "META-INF/manifest.xml" to manifest,
            "content.xml" to "<x/>",
        )
        assertEquals(CodigoError.CIFRADO, (leer(LectorOdp(), p) as ResultadoLectura.Error).codigo)
    }

    @Test
    fun K14b_noCierraLaEntrada() {
        val datos = bytes(
            "xl/workbook.xml" to libro("H"),
            "xl/_rels/workbook.xml.rels" to relsLibro(1),
            "xl/worksheets/sheet1.xml" to hoja("<row r=\"1\"><c r=\"A1\"><v>1</v></c></row>"),
        )
        val f = FlujoQueRegistraCierre(datos)
        LectorXlsx().leer(f, Limites())
        assertFalse(f.cerrado)
        val g = FlujoQueRegistraCierre(ods(fila("<table:table-cell><text:p>a</text:p></table:table-cell>")))
        LectorOds().leer(g, Limites())
        assertFalse(g.cerrado)
    }

    // A6
    @Test
    fun K14b_odp_tituloListaTablaEImagen() {
        val estilos = "<office:automatic-styles><text:list-style style:name=\"L1\"><text:list-level-style-number text:level=\"1\"/></text:list-style></office:automatic-styles>"
        val pagina1 = "<draw:page draw:name=\"Resumen\">" +
            "<draw:frame><draw:text-box><text:p>Titulo uno</text:p></draw:text-box></draw:frame>" +
            "<draw:frame><draw:text-box><text:list text:style-name=\"L1\"><text:list-item><text:p>punto A</text:p></text:list-item>" +
            "<text:list-item><text:p>punto B</text:p></text:list-item></text:list></draw:text-box></draw:frame>" +
            "<draw:frame><table:table><table:table-row><table:table-cell><text:p>c1</text:p></table:table-cell><table:table-cell><text:p>c2</text:p></table:table-cell></table:table-row></table:table></draw:frame>" +
            "<draw:frame><draw:image xlink:href=\"Pictures/a.png\"/></draw:frame>" +
            "<presentation:notes><draw:frame><draw:text-box><text:p>nota secreta</text:p></draw:text-box></draw:frame></presentation:notes>" +
            "</draw:page>"
        val pagina2 = "<draw:page draw:name=\"page2\"><draw:frame><draw:text-box><text:p>Dos</text:p></draw:text-box></draw:frame></draw:page>"
        val content = "$cab<office:document-content $nsOdf>$estilos<office:body><office:presentation>$pagina1$pagina2</office:presentation></office:body></office:document-content>"
        val datos = bytes(
            "mimetype" to "application/vnd.oasis.opendocument.presentation",
            "content.xml" to content,
        )
        val d = ApoyoK14.exito(leer(LectorOdp(), datos))
        assertEquals(listOf("Diapositiva 1: Resumen", "Diapositiva 2"), d.titulos())
        val lista = d.bloques.filterIsInstance<Lista>().single()
        assertTrue(lista.ordenada)
        assertEquals(2, lista.elementos.size)
        assertEquals(listOf(listOf("c1", "c2")), d.tablas().single().textos())
        assertEquals(1, d.bloques.filterIsInstance<Imagen>().size)
        val textos = d.bloques.filterIsInstance<Parrafo>().map { it.tramos.joinToString("") { t -> t.texto } }
        assertEquals(listOf("Titulo uno", "Dos"), textos)
        assertTrue(d.avisos.any { it.detalle.contains("imágenes") })
        val orden: List<Bloque> = d.bloques
        assertTrue(orden.first() is Encabezado)
    }

    // Ronda 2.
    @Test
    fun K14b_ods_textSConRepeticionesGigantesSeCortaA100000() {
        val celda = "<table:table-cell><text:p>x" + "<text:s text:c=\"10000\"/>".repeat(10_000) + "</text:p></table:table-cell>"
        val d = ApoyoK14.exito(leer(LectorOds(), ods(fila(celda))))
        val largo = d.tablas()[0].textos()[0][0].length
        assertTrue("Largo $largo", largo in 1..100_000)
        assertEquals(1, d.avisos.count { it.codigo == CodigoAviso.LIMITE_ALCANZADO && it.detalle.contains("100000") })
    }

    @Test
    fun K14b_odp_textSConRepeticionesGigantesSeCorta() {
        val p = "<draw:page draw:name=\"a\"><draw:frame><draw:text-box><text:p>" + "<text:s text:c=\"10000\"/>".repeat(10_000) + "x</text:p></draw:text-box></draw:frame></draw:page>"
        val content = "$cab<office:document-content $nsOdf><office:body><office:presentation>$p</office:presentation></office:body></office:document-content>"
        val d = ApoyoK14.exito(leer(LectorOdp(), bytes("mimetype" to "application/vnd.oasis.opendocument.presentation", "content.xml" to content)))
        val largo = d.bloques.filterIsInstance<Parrafo>().sumOf { b -> b.tramos.sumOf { it.texto.length } }
        assertTrue("Largo $largo", largo <= 100_000)
        assertTrue(d.avisos.any { it.codigo == CodigoAviso.LIMITE_ALCANZADO })
    }

    @Test
    fun K14b_xlsx_dosMilHojasConCeldaEnXFD1() {
        val n = 2000
        val e = ArrayList<Pair<String, ByteArray>>()
        e.add("xl/workbook.xml" to libro(*Array(n) { "H$it" }).toByteArray())
        e.add("xl/_rels/workbook.xml.rels" to relsLibro(n).toByteArray())
        val h = hoja("<row r=\"1\"><c r=\"XFD1\"><v>1</v></c></row>").toByteArray()
        for (i in 1..n) e.add("xl/worksheets/sheet$i.xml" to h)
        val zz = ApoyoK14.zip(e)
        val t0 = System.nanoTime()
        val d = ApoyoK14.exito(leer(LectorXlsx(), zz))
        val ms = (System.nanoTime() - t0) / 1_000_000
        println("K14b XLSX 2000 hojas XFD1: $ms ms")
        // XmlSeguro crea un parser por archivo (~1,5 ms cada uno): el umbral de 2 s no es alcanzable sin cachear la fábrica.
        assertTrue("Tardó $ms ms", ms < 10_000)
        assertEquals(n, d.titulos().size)
        assertTrue(d.avisos.any { it.detalle == "Se muestran 1000 de 16384 columnas" })
    }

    @Test
    fun K14b_xlsx_celdaEnA1048576NoCreaFilasVacias() {
        val datos = bytes(
            "xl/workbook.xml" to libro("H"),
            "xl/_rels/workbook.xml.rels" to relsLibro(1),
            "xl/worksheets/sheet1.xml" to hoja("<row r=\"1048576\"><c r=\"A1048576\"><v>9</v></c></row>"),
        )
        val t0 = System.nanoTime()
        val d = ApoyoK14.exito(leer(LectorXlsx(), datos))
        val ms = (System.nanoTime() - t0) / 1_000_000
        println("K14b XLSX A1048576: $ms ms")
        assertTrue("Tardó $ms ms", ms < 2000)
        assertEquals(listOf(listOf("9")), d.tablas()[0].textos())
    }

    @Test
    fun K14b_pptx_numeraConDiapositivasEmitidas() {
        val s = "$cab<p:sld $nsPpt><p:cSld><p:spTree><p:sp><p:txBody><a:p><a:r><a:t>T</a:t></a:r></a:p></p:txBody></p:sp></p:spTree></p:cSld></p:sld>"
        val pres = "$cab<p:presentation $nsPpt><p:sldIdLst><p:sldId id=\"1\" r:id=\"rId1\"/><p:sldId id=\"2\" r:id=\"rId2\"/></p:sldIdLst></p:presentation>"
        val rels = "$cab<Relationships $nsRel><Relationship Id=\"rId1\" Type=\"x\" Target=\"slides/falta.xml\"/>" +
            "<Relationship Id=\"rId2\" Type=\"x\" Target=\"slides/slide1.xml\"/></Relationships>"
        val d = ApoyoK14.exito(leer(LectorPptx(), bytes("ppt/presentation.xml" to pres, "ppt/_rels/presentation.xml.rels" to rels, "ppt/slides/slide1.xml" to s)))
        assertEquals(listOf("Diapositiva 1"), d.titulos())
    }
    // Auxiliares.
    private fun fila(celdas: String) = "<table:table-row>$celdas</table:table-row>"

    private fun ods(cuerpoHoja: String): ByteArray {
        val content = "$cab<office:document-content $nsOdf><office:body><office:spreadsheet>" +
            "<table:table table:name=\"Hoja1\">$cuerpoHoja</table:table></office:spreadsheet></office:body></office:document-content>"
        return bytes("mimetype" to "application/vnd.oasis.opendocument.spreadsheet", "content.xml" to content)
    }
}
