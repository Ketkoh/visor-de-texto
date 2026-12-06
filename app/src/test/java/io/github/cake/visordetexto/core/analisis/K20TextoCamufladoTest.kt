package io.github.cake.visordetexto.core.analisis

import io.github.cake.visordetexto.core.documento.Bloque
import io.github.cake.visordetexto.core.documento.BloqueCodigo
import io.github.cake.visordetexto.core.documento.Celda
import io.github.cake.visordetexto.core.documento.Documento
import io.github.cake.visordetexto.core.documento.ElementoLista
import io.github.cake.visordetexto.core.documento.Encabezado
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.documento.Lista
import io.github.cake.visordetexto.core.documento.Metadatos
import io.github.cake.visordetexto.core.documento.Parrafo
import io.github.cake.visordetexto.core.documento.Tabla
import io.github.cake.visordetexto.core.documento.Tramo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.lang.reflect.Modifier
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class K20TextoCamufladoTest {

    private val limites = Limites()
    private val docDet = DetectorTextoCamuflado()
    private val planoDet = DetectorTextoCamufladoPlano()
    private val ocultoDet = DetectorTextoOculto()

    // ---------- Ayudas ----------

    private fun cps(vararg c: Int): String {
        val sb = StringBuilder()
        for (x in c) sb.appendCodePoint(x)
        return sb.toString()
    }

    private fun p(t: String): Bloque = Parrafo(listOf(Tramo(t)))

    private fun doc(vararg b: Bloque) = Documento(Metadatos(FormatoDocumento.DOCX), b.toList(), emptyList())

    private fun enDoc(t: String) = docDet.detectar(doc(p(t)))

    private fun enTabla(t: String) = docDet.detectar(
        doc(
            Tabla(
                listOf(
                    listOf(Celda(listOf(Tramo("x")))),
                    listOf(Celda(listOf(Tramo("y"))), Celda(listOf(Tramo(t)))),
                ),
                true,
            ),
        ),
    )

    private fun enListaAnidada(t: String) = docDet.detectar(
        doc(
            Lista(
                false,
                listOf(
                    ElementoLista(
                        listOf(
                            p("uno"),
                            Lista(true, listOf(ElementoLista(listOf(p("dos"), Lista(false, listOf(ElementoLista(listOf(p(t))))))))),
                        ),
                    ),
                ),
            ),
        ),
    )

    private fun enTxt(bytes: ByteArray) = planoDet.detectar(ByteArrayInputStream(bytes), limites)

    private fun enTxt(t: String) = enTxt(t.toByteArray(Charsets.UTF_8))

    private fun codigos(h: List<Hallazgo>) = h.map { it.codigo }

    private fun de(h: List<Hallazgo>, codigo: String): Hallazgo? = h.firstOrNull { it.codigo == codigo }

    private fun zip(vararg partes: Pair<String, String>): ByteArray {
        val b = ByteArrayOutputStream()
        ZipOutputStream(b).use { z ->
            for ((n, c) in partes) {
                z.putNextEntry(ZipEntry(n))
                z.write(c.toByteArray(Charsets.UTF_8))
                z.closeEntry()
            }
        }
        return b.toByteArray()
    }

    private fun oculto(bytes: ByteArray) = ocultoDet.detectar(ByteArrayInputStream(bytes), limites)

    private fun docx(cuerpo: String) = zip(
        "word/document.xml" to
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?><w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>$cuerpo</w:body></w:document>",
    )

    private fun odt(estilos: String, cuerpo: String) = zip(
        "mimetype" to "application/vnd.oasis.opendocument.text",
        "content.xml" to
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?><office:document-content xmlns:office=\"urn:oasis:names:tc:opendocument:xmlns:office:1.0\" " +
            "xmlns:text=\"urn:oasis:names:tc:opendocument:xmlns:text:1.0\" xmlns:style=\"urn:oasis:names:tc:opendocument:xmlns:style:1.0\" " +
            "xmlns:fo=\"urn:oasis:names:tc:opendocument:xmlns:xsl-fo-compatible:1.0\"><office:automatic-styles>$estilos</office:automatic-styles>" +
            "<office:body><office:text>$cuerpo</office:text></office:body></office:document-content>",
    )

    private fun html(t: String) = oculto(t.toByteArray(Charsets.UTF_8))

    /** Flujo que entrega como máximo [max] bytes por lectura. */
    private class FlujoGoteo(private val d: ByteArray, private val max: Int) : InputStream() {
        private var pos = 0
        override fun read(): Int = if (pos < d.size) d[pos++].toInt() and 0xFF else -1
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (pos >= d.size) return -1
            val n = minOf(len, max, d.size - pos)
            System.arraycopy(d, pos, b, off, n)
            pos += n
            return n
        }
    }

    private val casosCaracteres: List<Triple<String, Gravedad, String>> = listOf(
        Triple("K20_BIDI_INVERSION", Gravedad.PELIGRO, "ab‮cd"),
        Triple("K20_BIDI_INVERSION", Gravedad.PELIGRO, "ab‭cd"),
        Triple("K20_BIDI_CONTROL", Gravedad.PRECAUCION, "ab‪cd"),
        Triple("K20_BIDI_CONTROL", Gravedad.PRECAUCION, "ab‫cd"),
        Triple("K20_BIDI_CONTROL", Gravedad.PRECAUCION, "ab‬cd"),
        Triple("K20_BIDI_CONTROL", Gravedad.PRECAUCION, "ab⁦cd"),
        Triple("K20_BIDI_CONTROL", Gravedad.PRECAUCION, "ab⁩cd"),
        Triple("K20_INVISIBLE", Gravedad.PRECAUCION, "ab​cd"),
        Triple("K20_INVISIBLE", Gravedad.PRECAUCION, "ab⁠cd"),
        Triple("K20_INVISIBLE", Gravedad.PRECAUCION, "ab⁤cd"),
        Triple("K20_INVISIBLE", Gravedad.PRECAUCION, "ab᠎cd"),
        Triple("K20_INVISIBLE", Gravedad.PRECAUCION, "ab﻿cd"),
        Triple("K20_INVISIBLE", Gravedad.PRECAUCION, "ab‌cd"),
        Triple("K20_INVISIBLE", Gravedad.PRECAUCION, "a1‍2b"),
        Triple("K20_ETIQUETAS_UNICODE", Gravedad.PELIGRO, "ab" + cps(0xE0041) + "cd"),
        Triple("K20_ETIQUETAS_UNICODE", Gravedad.PELIGRO, "ab" + cps(0xE0001) + "cd"),
        Triple("K20_ALFABETOS_MEZCLADOS", Gravedad.PRECAUCION, "ver pаypal ya"),
        Triple("K20_ALFABETOS_MEZCLADOS", Gravedad.PRECAUCION, "ver gοogle ya"),
    )

    private fun verificarCasos(f: (String) -> List<Hallazgo>) {
        for ((codigo, gravedad, texto) in casosCaracteres) {
            val h = de(f(texto), codigo)
            assertNotNull("No se detectó $codigo en ${muestraSegura(texto)}", h)
            assertEquals(gravedad, h!!.gravedad)
            assertEquals(CategoriaHallazgo.TEXTO_CAMUFLADO, h.categoria)
            assertTrue(h.titulo.length <= 60)
            assertTrue(h.detalle.length <= 300)
            assertTrue(h.ocurrencias >= 1)
        }
    }

    // ---------- A1 ----------

    @Test
    fun K20_A1_codigosEnParrafo() = verificarCasos { enDoc(it) }

    @Test
    fun K20_A1_codigosEnCeldaDeTabla() {
        verificarCasos { enTabla(it) }
        assertEquals("Bloque 1 (tabla)", enTabla("a​b").single().ubicacion)
    }

    @Test
    fun K20_A1_codigosEnListaAnidada() {
        verificarCasos { enListaAnidada(it) }
        assertEquals("Bloque 1 (lista)", enListaAnidada("a​b").single().ubicacion)
    }

    @Test
    fun K20_A1_codigosEnTxt() {
        verificarCasos { enTxt(it) }
        assertEquals("Línea 1", enTxt("a​b").single().ubicacion)
    }

    @Test
    fun K20_A1_titulosCodigoYUbicacionDeBloques() {
        val d = doc(p("normal"), Encabezado(1, listOf(Tramo("x​y"))), BloqueCodigo("a‮b"))
        val h = docDet.detectar(d)
        assertEquals("Bloque 2 (título)", de(h, "K20_INVISIBLE")!!.ubicacion)
        assertEquals("Bloque 3 (código)", de(h, "K20_BIDI_INVERSION")!!.ubicacion)
    }

    @Test
    fun K20_A1_tramosSeparadosFormanUnaPalabra() {
        val d = doc(Parrafo(listOf(Tramo("p", negrita = true), Tramo("аypal"))))
        assertNotNull(de(docDet.detectar(d), "K20_ALFABETOS_MEZCLADOS"))
    }

    @Test
    fun K20_A1_lineasEnTxtConCrLf() {
        val h = enTxt("uno\r\ndos\r\n‮tres")
        assertEquals("Línea 3", h.single().ubicacion)
        assertEquals("Línea 2", enTxt("uno\ndos‮").single().ubicacion)
    }

    // ---------- A2 ----------

    private fun scotland() = cps(0x1F3F4, 0xE0067, 0xE0062, 0xE0073, 0xE0063, 0xE0074, 0xE007F)

    private val limpios = listOf(
        "ﷺ",
        "الحمد لله رب العالمين",
        cps(0x1F468, 0x200D, 0x1F469, 0x200D, 0x1F467),
        "می‌خواهم",
        "देवनागरी क्‍ष",
        "Ελληνικά",
        "Москва",
        "café ñandú",
        "bandera " + "" + "ok",
    )

    @Test
    fun K20_A2_textoLegitimoNoGeneraHallazgosEnDocumento() {
        for (t in limpios + listOf(scotland(), "mira " + scotland() + " fin")) {
            assertTrue("Falso positivo en ${muestraSegura(t)}: ${enDoc(t)}", enDoc(t).isEmpty())
        }
    }

    @Test
    fun K20_A2_textoLegitimoNoGeneraHallazgosEnTxt() {
        for (t in limpios + listOf(scotland(), "mira " + scotland() + " fin")) {
            assertTrue("Falso positivo en ${muestraSegura(t)}", enTxt(t).isEmpty())
        }
    }

    @Test
    fun K20_A2_bomAlInicioDeTxtNoGeneraHallazgo() {
        val bom8 = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "hola".toByteArray()
        assertTrue(enTxt(bom8).isEmpty())
        val bom16 = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "hola".toByteArray(Charsets.UTF_16LE)
        assertTrue(enTxt(bom16).isEmpty())
        // Un BOM que no está al inicio sí se informa.
        assertNotNull(de(enTxt("hola﻿mundo"), "K20_INVISIBLE"))
    }

    @Test
    fun K20_A2_etiquetasSueltasOSecuenciaRotaSiSeInforman() {
        // Bandera sin el cancelador final: no es una secuencia válida.
        val rota = cps(0x1F3F4, 0xE0067, 0xE0062) + "x"
        val h = de(enDoc(rota), "K20_ETIQUETAS_UNICODE")
        assertNotNull(h)
        assertEquals(2, h!!.ocurrencias)
        assertNotNull(de(enDoc(cps(0xE0067, 0xE007F)), "K20_ETIQUETAS_UNICODE"))
    }

    // ---------- A3 ----------

    @Test
    fun K20_A3_palabraMezcladaIncluyeLaPalabraEnLaMuestra() {
        val h = de(enDoc("entra a pаypal ahora"), "K20_ALFABETOS_MEZCLADOS")!!
        assertEquals(Gravedad.PRECAUCION, h.gravedad)
        assertTrue(h.muestra!!.contains("pаypal"))
        assertTrue(enDoc("paypal Москва Ελληνικά").isEmpty())
    }

    @Test
    fun K20_A3_palabrasDeMasDe64LetrasNoSeEvaluan() {
        val larga = "a".repeat(70) + "а"
        assertTrue(enDoc(larga).isEmpty())
        val justa = "a".repeat(63) + "а"
        assertNotNull(de(enDoc(justa), "K20_ALFABETOS_MEZCLADOS"))
    }

    // ---------- A4 ----------

    @Test
    fun K20_A4_agrupaPorCodigoYCuentaLugares() {
        val bloques = (1..20).map { p("t$it " + "​".repeat(25) + " fin") }
        val h = docDet.detectar(Documento(Metadatos(FormatoDocumento.DOCX), bloques, emptyList()))
        assertEquals(1, h.size)
        val x = h.single()
        assertEquals("K20_INVISIBLE", x.codigo)
        assertEquals(500, x.ocurrencias)
        assertEquals("Bloque 1 (párrafo)", x.ubicacion)
        assertTrue(x.detalle, x.detalle.contains("20 lugares"))
        assertTrue(x.detalle.length <= 300)
    }

    @Test
    fun K20_A4_agrupaEnTxt() {
        val t = (1..20).joinToString("\n") { "x" + "​".repeat(25) }
        val x = enTxt(t).single()
        assertEquals(500, x.ocurrencias)
        assertEquals("Línea 1", x.ubicacion)
        assertTrue(x.detalle.contains("20 lugares"))
    }

    // ---------- A5 ----------

    @Test
    fun K20_A5_laMuestraNoLlevaElCaracterCrudo() {
        for (h in listOf(de(enDoc("pagar‮gpj.exe"), "K20_BIDI_INVERSION")!!, de(enTxt("pagar‮gpj.exe"), "K20_BIDI_INVERSION")!!)) {
            assertTrue(h.muestra!!, h.muestra!!.contains("⟨U+202E⟩"))
            assertFalse(h.muestra!!.contains('‮'))
            assertEquals(Gravedad.PELIGRO, h.gravedad)
        }
    }

    @Test
    fun K20_A5_laMuestraTieneComoMaximo40CaracteresAlrededor() {
        val t = "a".repeat(100) + "​" + "b".repeat(100)
        val m = de(enDoc(t), "K20_INVISIBLE")!!.muestra!!
        assertTrue(m, m.length <= 40 + "⟨U+200B⟩".length + 1)
        assertTrue(m.contains("⟨U+200B⟩"))
        assertTrue(m.contains("b"))
    }

    // ---------- A6 ----------

    @Test
    fun K20_A6_caracterUtf8PartidoEnElLimiteDeTrozo() {
        for (relleno in 8180..8200) {
            val bytes = ("a".repeat(relleno) + "‮" + "bc").toByteArray(Charsets.UTF_8)
            val h = enTxt(bytes)
            assertEquals("relleno=$relleno", 1, h.size)
            assertEquals("K20_BIDI_INVERSION", h.single().codigo)
            assertEquals(1, h.single().ocurrencias)
        }
    }

    @Test
    fun K20_A6_lecturasDeUnByteYDeTresBytes() {
        val bytes = ("hola ‮ mundo ​ x").toByteArray(Charsets.UTF_8)
        for (max in listOf(1, 2, 3)) {
            val h = planoDet.detectar(FlujoGoteo(bytes, max), limites)
            assertEquals("max=$max", setOf("K20_BIDI_INVERSION", "K20_INVISIBLE"), codigos(h).toSet())
        }
    }

    @Test
    fun K20_A6_banderaPartidaEntreTrozosNoEsFalsoPositivo() {
        for (relleno in 8170..8200) {
            val t = "a".repeat(relleno) + scotland() + "b"
            assertTrue("relleno=$relleno", enTxt(t).isEmpty())
            val t16 = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + t.toByteArray(Charsets.UTF_16LE)
            assertTrue("utf16 relleno=$relleno", enTxt(t16).isEmpty())
        }
    }

    @Test
    fun K20_A6_utf16ConBomSeDetecta() {
        val le = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "ab‮cd".toByteArray(Charsets.UTF_16LE)
        val be = byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + "ab‮cd".toByteArray(Charsets.UTF_16BE)
        assertEquals("K20_BIDI_INVERSION", enTxt(le).single().codigo)
        assertEquals("K20_BIDI_INVERSION", enTxt(be).single().codigo)
    }

    @Test
    fun K20_A6_bytesInvalidosNoLanzan() {
        val malos = byteArrayOf(0xFF.toByte(), 0xC3.toByte(), 0x28, 0x80.toByte(), 0xE2.toByte(), 0x82.toByte()) +
            "texto".toByteArray() + byteArrayOf(0xE2.toByte())
        assertTrue(enTxt(malos).isEmpty())
        val impar = byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0x61)
        enTxt(impar)
        assertTrue(enTxt(ByteArray(0)).isEmpty())
    }

    // ---------- A7 ----------

    @Test
    fun K20_A7_docxDetectaOcultoBlancoYDiminuto() {
        val cuerpo = "<w:p><w:r><w:rPr><w:vanish/></w:rPr><w:t>secreto</w:t></w:r></w:p>" +
            "<w:p><w:r><w:rPr><w:color w:val=\"ffFFff\"/></w:rPr><w:t>blanco</w:t></w:r></w:p>" +
            "<w:p><w:r><w:rPr><w:sz w:val=\"2\"/></w:rPr><w:t>chico</w:t></w:r></w:p>"
        val h = oculto(docx(cuerpo))
        assertEquals(setOf("K20_OCULTO_DOCX", "K20_TEXTO_BLANCO", "K20_TEXTO_DIMINUTO"), codigos(h).toSet())
        for (x in h) {
            assertEquals(Gravedad.PRECAUCION, x.gravedad)
            assertEquals(1, x.ocurrencias)
            assertEquals("word/document.xml", x.ubicacion)
            assertTrue(x.detalle, x.detalle.contains("formato directo"))
            assertTrue(x.detalle.length <= 300 && x.titulo.length <= 60)
        }
        assertEquals("secreto", de(h, "K20_OCULTO_DOCX")!!.muestra)
    }

    @Test
    fun K20_A7_docxFalsosPositivos() {
        val cuerpo = "<w:p><w:r><w:rPr><w:vanish w:val=\"0\"/></w:rPr><w:t>visible</w:t></w:r></w:p>" +
            "<w:p><w:r><w:rPr><w:vanish w:val=\"false\"/></w:rPr><w:t>visible</w:t></w:r></w:p>" +
            "<w:p><w:r><w:rPr><w:vanish/></w:rPr><w:t xml:space=\"preserve\">   </w:t></w:r></w:p>" +
            "<w:p><w:pPr><w:rPr><w:vanish/></w:rPr></w:pPr><w:r><w:t>marca de párrafo</w:t></w:r></w:p>" +
            "<w:p><w:r><w:rPr><w:color w:val=\"000000\"/><w:sz w:val=\"24\"/></w:rPr><w:t>normal</w:t></w:r></w:p>"
        assertTrue(oculto(docx(cuerpo)).isEmpty())
    }

    @Test
    fun K20_A7_docxAgrupaYCuentaParrafos() {
        val un = "<w:p><w:r><w:rPr><w:vanish/></w:rPr><w:t>x</w:t></w:r></w:p>"
        val h = oculto(docx(un.repeat(3))).single()
        assertEquals(3, h.ocurrencias)
        assertTrue(h.detalle.contains("3 lugares"))
    }

    // ---------- A8 ----------

    @Test
    fun K20_A8_odtColorBlancoEnSpan() {
        val estilos = "<style:style style:name=\"T1\" style:family=\"text\"><style:text-properties fo:color=\"#FFFFFF\"/></style:style>"
        val h = oculto(odt(estilos, "<text:p>Hola <text:span text:style-name=\"T1\">escondido</text:span> fin</text:p>"))
        val x = h.single()
        assertEquals("K20_TEXTO_BLANCO", x.codigo)
        assertEquals(Gravedad.PRECAUCION, x.gravedad)
        assertEquals("content.xml", x.ubicacion)
        assertEquals("escondido", x.muestra)
    }

    @Test
    fun K20_A8_odtDisplayNoneYTamanoDiminuto() {
        val estilos = "<style:style style:name=\"T2\" style:family=\"text\"><style:text-properties text:display=\"none\"/></style:style>" +
            "<style:style style:name=\"T3\" style:family=\"text\"><style:text-properties fo:font-size=\"1pt\"/></style:style>" +
            "<style:style style:name=\"T4\" style:family=\"text\"><style:text-properties fo:font-size=\"12pt\" fo:color=\"#000000\"/></style:style>"
        val cuerpo = "<text:p><text:span text:style-name=\"T2\">oculto</text:span> <text:span text:style-name=\"T3\">chico</text:span>" +
            "<text:span text:style-name=\"T4\">normal</text:span></text:p>"
        val h = oculto(odt(estilos, cuerpo))
        assertEquals(setOf("K20_OCULTO_ODT", "K20_TEXTO_DIMINUTO"), codigos(h).toSet())
        assertEquals("oculto", de(h, "K20_OCULTO_ODT")!!.muestra)
    }

    @Test
    fun K20_A8_odtParrafoOcultoYSeccionOculta() {
        val cuerpo = "<text:p>Texto <text:hidden-paragraph text:condition=\"true\" text:is-hidden=\"true\"/>del párrafo</text:p>" +
            "<text:section text:name=\"S1\" text:display=\"none\"><text:p>en sección</text:p></text:section>" +
            "<text:p>visible</text:p>"
        val h = oculto(odt("", cuerpo))
        val x = h.single()
        assertEquals("K20_OCULTO_ODT", x.codigo)
        assertEquals(2, x.ocurrencias)
    }

    @Test
    fun K20_A8_odtTextoOcultoYEstiloPorParrafo() {
        val estilos = "<style:style style:name=\"P1\" style:family=\"paragraph\"><style:text-properties fo:color=\"#ffffff\"/></style:style>"
        val cuerpo = "<text:p text:style-name=\"P1\">en blanco</text:p><text:p>a <text:hidden-text text:string-value=\"truco\" text:is-hidden=\"true\">truco</text:hidden-text> b</text:p>"
        val h = oculto(odt(estilos, cuerpo))
        assertEquals(setOf("K20_TEXTO_BLANCO", "K20_OCULTO_ODT"), codigos(h).toSet())
    }

    // ---------- A9 ----------

    @Test
    fun K20_A9_htmlDisplayNoneEsInformativo() {
        val h = html("<html><body><p>hola</p><div style=\"display: none\">oculto <b>dentro</b></div></body></html>")
        val x = h.single()
        assertEquals("K20_OCULTO_HTML", x.codigo)
        assertEquals(Gravedad.INFORMATIVO, x.gravedad)
        assertEquals("HTML", x.ubicacion)
        assertEquals(1, x.ocurrencias)
        assertEquals("oculto", x.muestra)
    }

    @Test
    fun K20_A9_htmlVisibilityYAtributoHidden() {
        val h = html("<p style='VISIBILITY:hidden'>a</p><p hidden>b</p><p>c</p><img style=\"display:none\">")
        assertEquals(2, h.single().ocurrencias)
        assertEquals("K20_OCULTO_HTML", h.single().codigo)
    }

    @Test
    fun K20_A9_htmlFontSizeCeroYColorBlanco() {
        val h = html(
            "<p style=\"font-size:0\">chico</p><span style=\"color:#fff\">b1</span><span style=\"color: white !important\">b2</span>" +
                "<span style=\"background-color:#fff\">no</span><span style=\"font-size:0.9em;color:#ffffff\">b3</span>",
        )
        assertEquals(PRECAUCIONES, h.map { it.gravedad }.toSet())
        assertEquals(1, de(h, "K20_TEXTO_DIMINUTO")!!.ocurrencias)
        assertEquals(3, de(h, "K20_TEXTO_BLANCO")!!.ocurrencias)
    }

    private val PRECAUCIONES = setOf(Gravedad.PRECAUCION)

    @Test
    fun K20_A9_htmlIgnoraScriptStyleTemplateYHead() {
        val h = html(
            "<html><head style=\"display:none\"><title>t</title></head><body>" +
                "<script style=\"display:none\">var x = 'texto';</script>" +
                "<style>p { display:none }</style>" +
                "<template><p hidden>molde</p></template><p>visible</p></body></html>",
        )
        assertTrue(h.toString(), h.isEmpty())
    }

    @Test
    fun K20_A9_htmlSinTextoDentroNoCuenta() {
        assertTrue(html("<div style=\"display:none\"><br></div><p hidden>   </p>").isEmpty())
    }

    @Test
    fun K20_A9_htmlElementoOcultoSeCuentaUnaVezPorElemento() {
        val h = html("<div style=\"display:none\"><p>a</p><p>b</p></div><div hidden>c</div>")
        assertEquals(2, h.single().ocurrencias)
    }

    // ---------- A10 ----------

    private fun conTiempo(nombre: String, f: () -> Unit) {
        val t0 = System.nanoTime()
        f()
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertTrue("$nombre tardó $ms ms", ms < 2000)
    }

    @Test
    fun K20_A10_zipTruncadoNoLanza() {
        val completo = docx("<w:p><w:r><w:rPr><w:vanish/></w:rPr><w:t>secreto</w:t></w:r></w:p>".repeat(2000))
        conTiempo("zip truncado") {
            for (corte in listOf(completo.size / 2, 30, 4, 1, 0)) oculto(completo.copyOf(corte))
        }
    }

    @Test
    fun K20_A10_xmlMalFormadoDevuelveLoReunido() {
        val h = oculto(docx("<w:p><w:r><w:rPr><w:vanish/></w:rPr><w:t>secreto</w:t></w:r></w:p><w:p><w:r></w:p></w:r>"))
        assertEquals(listOf("K20_OCULTO_DOCX"), codigos(h))
        conTiempo("xml roto") {
            oculto(zip("word/document.xml" to "<w:document><w:p>"))
            oculto(zip("word/document.xml" to "\u0000\u0001basura"))
            oculto(zip("content.xml" to "<office:text><text:p>"))
            oculto(zip("word/document.xml" to "<!DOCTYPE x [<!ENTITY a \"b\">]><x/>"))
        }
    }

    @Test
    fun K20_A10_docxSinDocumentXmlYBasura() {
        assertTrue(oculto(zip("otro.xml" to "<a/>")).isEmpty())
        assertTrue(oculto(ByteArray(0)).isEmpty())
        assertTrue(oculto(byteArrayOf('P'.code.toByte(), 'K'.code.toByte(), 1, 2, 3)).isEmpty())
        assertTrue(oculto(ByteArray(2000) { (it * 31).toByte() }).isEmpty())
    }

    @Test
    fun K20_A10_htmlConCienMilEtiquetasAnidadas() {
        val sb = StringBuilder()
        sb.append("<div style=\"display:none\">")
        repeat(100_000) { sb.append("<div>") }
        sb.append("oculto")
        val relleno = "<p>texto de relleno para llegar a cinco mebibytes </p>\n"
        while (sb.length < 5 * 1024 * 1024) sb.append(relleno)
        val bytes = sb.toString().toByteArray(Charsets.UTF_8)
        conTiempo("html profundo") {
            val h = oculto(bytes)
            assertEquals("K20_OCULTO_HTML", h.single().codigo)
        }
    }

    @Test
    fun K20_A10_htmlTruncadoYEtiquetasRotas() {
        conTiempo("html roto") {
            for (t in listOf("<", "<div", "<div style=\"display:none", "</", "<!--", "<script>", "<p style=>x", "<<<<>>>>", "</div></div></div>x")) {
                html(t)
            }
        }
    }

    @Test
    fun K20_A10_documentoConAnidamientoProfundoNoDesbordaLaPila() {
        var actual: Bloque = p("fondo​secreto")
        repeat(100_000) { actual = Lista(false, listOf(ElementoLista(listOf(actual)))) }
        conTiempo("lista profunda") {
            val h = docDet.detectar(doc(actual))
            assertEquals("K20_INVISIBLE", h.single().codigo)
        }
    }

    @Test
    fun K20_A10_txtGrandeEsLineal() {
        val bytes = ByteArray(8 * 1024 * 1024) { 'a'.code.toByte() }
        conTiempo("txt 8 MiB") { assertTrue(enTxt(bytes).isEmpty()) }
    }

    // ---------- A12 ----------

    @Test
    fun K20_A12_soloSonPublicasLasTresClases() {
        val base = "io.github.cake.visordetexto.core.analisis."
        val publicas = listOf("DetectorTextoCamuflado", "DetectorTextoCamufladoPlano", "DetectorTextoOculto")
        for (n in publicas) assertTrue(Modifier.isPublic(Class.forName(base + n).modifiers))
        val privadas = listOf(
            "K20Caso", "K20Explorador", "K20OcDef", "K20OcAgrupador", "K20OcTexto",
            "K20ManejadorDocx", "K20ManejadorOdt", "K20EscanerHtml",
        )
        for (n in privadas) assertFalse("$n es pública", Modifier.isPublic(Class.forName(base + n).modifiers))
        for (n in listOf("DetectorTextoCamufladoKt", "DetectorTextoOcultoKt")) {
            for (m in Class.forName(base + n).declaredMethods.filter { !it.isSynthetic }) {
                assertFalse("${m.name} es pública", Modifier.isPublic(m.modifiers))
            }
        }
    }
    // ---------- Ronda 2 ----------

    @Test
    fun K20_R2_griegoCientificoNoSale() {
        for (t in listOf("5\u03BCm", "\u03BCPython", "\u03A9mega", "\u0394T", "\u03BB-calculo", "\u03C0r")) {
            assertTrue("Falso positivo en $t", enDoc(t).isEmpty())
            assertTrue("Falso positivo en TXT $t", enTxt(t).isEmpty())
        }
        assertNotNull(de(enDoc("\u03A1aypal"), "K20_ALFABETOS_MEZCLADOS"))
        assertNotNull(de(enDoc("g\u03BFogle"), "K20_ALFABETOS_MEZCLADOS"))
        assertNotNull(de(enDoc("p\u0430ypal"), "K20_ALFABETOS_MEZCLADOS"))
    }

    @Test
    fun K20_R2_plano_runtimeExceptionDevuelveLoReunido() {
        val data = "x\u200Bz".toByteArray(Charsets.UTF_8)
        val roto = object : InputStream() {
            private var pos = 0
            override fun read(): Int = throw RuntimeException("fallo")
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (pos >= data.size) throw RuntimeException("fallo a mitad de lectura")
                val n = minOf(len, data.size - pos)
                System.arraycopy(data, pos, b, off, n)
                pos += n
                return n
            }
        }
        val h = planoDet.detectar(roto, limites)
        assertEquals(listOf("K20_INVISIBLE"), codigos(h))
    }

    @Test
    fun K20_R2_rachaDeZwjEntreLetrasAsciiSeMarca() {
        val h = enDoc("a\u200D\u200Db").single()
        assertEquals("K20_INVISIBLE", h.codigo)
        assertEquals(2, h.ocurrencias)
        assertEquals(3, enTxt("a\u200C\u200D\u200Cb").single().ocurrencias)
        // Con un vecino que no es ASCII alfanumérico, la racha es legítima.
        assertTrue(enDoc("a\u200D\u200D").isEmpty())
        assertTrue(enDoc("می\u200C\u200Cخ").isEmpty())
        assertEquals(1, enDoc("a\u200Db").single().ocurrencias)
    }}
