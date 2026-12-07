package io.github.cake.visordetexto.core.analisis

import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.Limites
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Random
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class K22CodigoActivoTest {
    private val detector = DetectorCodigoActivo()

    private fun analizar(bytes: ByteArray, d: DetectorCodigoActivo = detector): List<Hallazgo> =
        d.detectar(ByteArrayInputStream(bytes), Limites())

    private fun analizar(texto: String): List<Hallazgo> = analizar(texto.toByteArray(Charsets.UTF_8))

    private fun codigos(h: List<Hallazgo>): Set<String> = h.map { it.codigo }.toSet()

    private fun zip(vararg entradas: Pair<String, String>): ByteArray {
        val sal = ByteArrayOutputStream()
        ZipOutputStream(sal).use { z ->
            for ((n, c) in entradas) {
                z.putNextEntry(ZipEntry(n))
                z.write(c.toByteArray(Charsets.UTF_8))
                z.closeEntry()
            }
        }
        return sal.toByteArray()
    }

    private fun pdf(cuerpo: String) = "%PDF-1.4\n1 0 obj\n$cuerpo\nendobj\n%%EOF".toByteArray(Charsets.ISO_8859_1)

    private fun rels(tipo: String, destino: String, modo: String? = "External") =
        """<Relationships><Relationship Id="rId1" Type="$tipo" Target="$destino"${if (modo != null) " TargetMode=\"$modo\"" else ""}/></Relationships>"""

    // ---------------------------------------------------------------- A1 HTML

    @Test
    fun K22_html_scriptEnLinea() {
        val h = analizar("<html><body><script>alert('hola')</script></body></html>")
        assertEquals(setOf("K22_SCRIPT_HTML"), codigos(h))
        assertEquals("alert('hola')", h[0].muestra)
        assertEquals(Gravedad.PRECAUCION, h[0].gravedad)
        assertEquals(CategoriaHallazgo.CODIGO_ACTIVO, h[0].categoria)
        assertEquals("HTML", h[0].ubicacion)
    }

    @Test
    fun K22_html_scriptConSrcMuestraElSrc() {
        val h = analizar("<SCRIPT SRC=\"https://x.example/a.js\"></SCRIPT>")
        assertEquals("https://x.example/a.js", h.single { it.codigo == "K22_SCRIPT_HTML" }.muestra)
    }

    @Test
    fun K22_html_eventosIncrustadosYRedireccion() {
        val html = """<img src=x onerror="evil()"><p onClick='a()'>t</p>
            <IFRAME src="http://a"></IFRAME><object data="x.swf"></object>
            <META HTTP-EQUIV="Refresh" content="0;url=http://b">"""
        val h = analizar(html)
        assertEquals(setOf("K22_EVENTOS_HTML", "K22_INCRUSTADO_HTML", "K22_REDIRECCION_HTML"), codigos(h))
        assertEquals(2, h.single { it.codigo == "K22_EVENTOS_HTML" }.ocurrencias)
        assertEquals(2, h.single { it.codigo == "K22_INCRUSTADO_HTML" }.ocurrencias)
    }

    @Test
    fun K22_html_normalConPalabraScriptNoSale() {
        val h = analizar("<html><body><p>El script de la obra y el onclick del ratón</p><a href=\"http://x\">go</a></body></html>")
        assertTrue(h.isEmpty())
    }

    @Test
    fun K22_html_scriptEnComentarioNoSale() {
        assertTrue(analizar("<p>hola</p><!-- <script>x()</script> -->").isEmpty())
    }

    @Test
    fun K22_agrupado_milScriptsUnHallazgo() {
        val h = analizar("<script>a()</script>".repeat(1000))
        assertEquals(1, h.size)
        assertEquals(1000, h[0].ocurrencias)
    }

    // ---------------------------------------------------------------- A2 DOCX

    @Test
    fun K22_docx_vbaProject() {
        val h = analizar(zip("word/document.xml" to "<w:document/>", "word/vbaProject.bin" to "x"))
        assertEquals(setOf("K22_MACRO_VBA"), codigos(h))
        assertEquals("word/vbaProject.bin", h[0].ubicacion)
        assertEquals(Gravedad.PELIGRO, h[0].gravedad)
    }

    @Test
    fun K22_docx_contentTypesMacroEnabled() {
        val ct = """<Types><Override PartName="/word/document.xml" ContentType="application/vnd.ms-word.document.macroEnabled.main+xml"/></Types>"""
        assertEquals(setOf("K22_MACRO_VBA"), codigos(analizar(zip("[Content_Types].xml" to ct))))
    }

    @Test
    fun K22_docx_activeXyEmbeddings() {
        val h = analizar(
            zip(
                "word/activeX/activeX1.xml" to "<a/>",
                "word/activeX/activeX1.bin" to "b",
                "word/embeddings/oleObject1.bin" to "b",
            ),
        )
        assertEquals(setOf("K22_ACTIVEX", "K22_OBJETO_INCRUSTADO"), codigos(h))
        assertEquals(2, h.single { it.codigo == "K22_ACTIVEX" }.ocurrencias)
        assertEquals(Gravedad.PELIGRO, h.single { it.codigo == "K22_ACTIVEX" }.gravedad)
        assertEquals(Gravedad.PRECAUCION, h.single { it.codigo == "K22_OBJETO_INCRUSTADO" }.gravedad)
    }

    @Test
    fun K22_docx_plantillaExternaYObjetoExterno() {
        val base = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
        val h1 = analizar(zip("word/_rels/settings.xml.rels" to rels("$base/attachedTemplate", "http://evil.example/p.dotm")))
        assertEquals(setOf("K22_PLANTILLA_EXTERNA"), codigos(h1))
        assertEquals(Gravedad.PELIGRO, h1[0].gravedad)
        val h2 = analizar(zip("word/_rels/document.xml.rels" to rels("$base/oleObject", "file:///c:/x.exe")))
        assertEquals(setOf("K22_OBJETO_EXTERNO"), codigos(h2))
    }

    @Test
    fun K22_docx_ddeAuto() {
        val doc = """<w:document><w:p><w:r><w:instrText xml:space="preserve"> DDEAUTO c:\\windows\\system32\\cmd.exe "/k calc" </w:instrText></w:r></w:p></w:document>"""
        assertEquals(setOf("K22_DDE"), codigos(analizar(zip("word/document.xml" to doc))))
        val simple = """<w:document><w:fldSimple w:instr="dde cmd x"/></w:document>"""
        assertEquals(setOf("K22_DDE"), codigos(analizar(zip("word/document.xml" to simple))))
    }

    @Test
    fun K22_docx_normalConHipervinculoExternoNoSale() {
        val base = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
        val h = analizar(
            zip(
                "[Content_Types].xml" to "<Types><Override ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/></Types>",
                "word/document.xml" to "<w:document><w:instrText> HYPERLINK \"http://a\" </w:instrText></w:document>",
                "word/_rels/document.xml.rels" to rels("$base/hyperlink", "http://example.org"),
            ),
        )
        assertTrue(h.isEmpty())
    }

    // ---------------------------------------------------------------- A3 XLSX y PPTX

    @Test
    fun K22_xlsxYPptx_vbaProject() {
        assertEquals(setOf("K22_MACRO_VBA"), codigos(analizar(zip("xl/workbook.xml" to "<w/>", "xl/vbaProject.bin" to "x"))))
        assertEquals(setOf("K22_MACRO_VBA"), codigos(analizar(zip("ppt/presentation.xml" to "<p/>", "ppt/vbaProject.bin" to "x"))))
    }

    // ---------------------------------------------------------------- A4 ODF

    @Test
    fun K22_odt_macroBasic() {
        val h = analizar(zip("mimetype" to "x", "Basic/Standard/Module1.xml" to "<m/>"))
        assertEquals(setOf("K22_MACRO_ODF"), codigos(h))
        assertEquals(Gravedad.PELIGRO, h[0].gravedad)
    }

    @Test
    fun K22_odt_scriptsPython() {
        assertEquals(setOf("K22_MACRO_ODF"), codigos(analizar(zip("Scripts/python/a.py" to "print()"))))
    }

    @Test
    fun K22_odt_manifiestosBasicVaciosNoSalen() {
        val h = analizar(zip("mimetype" to "x", "Basic/script-lc.xml" to "<l/>", "Basic/Standard/script-lb.xml" to "<l/>", "Basic/Standard/dialog-lb.xml" to "<l/>"))
        assertTrue(h.isEmpty())
    }

    @Test
    fun K22_odt_eventListeners() {
        val c = """<office:document-content><office:event-listeners><script:event-listener script:event-name="dom:click"/></office:event-listeners></office:document-content>"""
        val h = analizar(zip("content.xml" to c))
        assertEquals(setOf("K22_EVENTOS_ODF"), codigos(h))
        assertEquals(Gravedad.PRECAUCION, h[0].gravedad)
    }

    @Test
    fun K22_odt_objetoIncrustado() {
        val h = analizar(zip("Object 1/content.xml" to "<a/>", "Object 1/settings.xml" to "<a/>"))
        assertEquals(setOf("K22_OBJETO_INCRUSTADO"), codigos(h))
        assertEquals(2, h[0].ocurrencias)
    }

    // ---------------------------------------------------------------- A5 PDF

    @Test
    fun K22_pdf_nombresPeligrosos() {
        val casos = mapOf(
            "/JavaScript" to "K22_JAVASCRIPT_PDF",
            "/J#61vaScript" to "K22_JAVASCRIPT_PDF",
            "/JS" to "K22_JAVASCRIPT_PDF",
            "/OpenAction" to "K22_ACCION_AUTOMATICA_PDF",
            "/AA" to "K22_ACCION_AUTOMATICA_PDF",
            "/Launch" to "K22_LANZAR_PDF",
            "/EmbeddedFile" to "K22_ADJUNTO_PDF",
            "/EmbeddedFiles" to "K22_ADJUNTO_PDF",
            "/SubmitForm" to "K22_FORMULARIO_PDF",
            "/ImportData" to "K22_FORMULARIO_PDF",
            "/XFA" to "K22_CONTENIDO_ACTIVO_PDF",
            "/RichMedia" to "K22_CONTENIDO_ACTIVO_PDF",
        )
        for ((nombre, codigo) in casos) {
            val h = analizar(pdf("<< /S $nombre >>"))
            assertEquals("para $nombre", setOf(codigo), codigos(h))
        }
    }

    @Test
    fun K22_pdf_gravedades() {
        val h = analizar(pdf("<< /JS (x) /OpenAction 2 0 R /XFA 3 0 R >>"))
        assertEquals(Gravedad.PELIGRO, h.single { it.codigo == "K22_JAVASCRIPT_PDF" }.gravedad)
        assertEquals(Gravedad.PRECAUCION, h.single { it.codigo == "K22_ACCION_AUTOMATICA_PDF" }.gravedad)
        assertEquals(Gravedad.INFORMATIVO, h.single { it.codigo == "K22_CONTENIDO_ACTIVO_PDF" }.gravedad)
        assertEquals("/JS", h.single { it.codigo == "K22_JAVASCRIPT_PDF" }.muestra)
    }

    @Test
    fun K22_pdf_nombresParecidosNoSalen() {
        val h = analizar(pdf("<< /JavaScriptX 1 /JSON 2 /Launches 3 /OpenActions 4 /Aa 5 /J#5 /Type /Page >>"))
        assertTrue(h.isEmpty())
    }

    @Test
    fun K22_pdf_nombreEnBordeDeTrozo() {
        val bytes = pdf("<< /S /J#61vaScript /Launch >>")
        for (trozo in 1..40) {
            val h = analizar(bytes, DetectorCodigoActivo(trozo))
            assertEquals("trozo $trozo", setOf("K22_JAVASCRIPT_PDF", "K22_LANZAR_PDF"), codigos(h))
        }
    }

    @Test
    fun K22_pdf_comprimidoUnaSolaVez() {
        val h = analizar(pdf("<< /Filter /FlateDecode >> /ObjStm /FlateDecode"))
        val c = h.filter { it.codigo == "K22_PDF_COMPRIMIDO" }
        assertEquals(1, c.size)
        assertEquals(1, c[0].ocurrencias)
        assertEquals(Gravedad.INFORMATIVO, c[0].gravedad)
        assertTrue(c[0].detalle.startsWith("Parte del PDF está comprimida y no se revisó; el análisis es parcial."))
    }

    @Test
    fun K22_pdf_detallesDentroDeLimites() {
        val h = analizar(pdf("<< /JavaScript /JS /Launch /OpenAction /EmbeddedFile /SubmitForm /XFA /FlateDecode >>")) +
            analizar("\\rtf \\object \\objupdate".let { "{\\rtf1 $it}" }) +
            analizar("<script>x</script><p onclick=a><iframe></iframe><meta http-equiv=refresh>")
        assertTrue(h.size >= 10)
        for (x in h) {
            assertTrue(x.codigo, x.titulo.length <= 60)
            assertTrue(x.codigo, x.detalle.length <= 300)
            assertTrue(x.codigo, x.detalle.contains("La app no lo ejecuta."))
            assertTrue(x.codigo, x.detalle.contains("no habilites macros"))
        }
    }

    // ---------------------------------------------------------------- A6 RTF

    @Test
    fun K22_rtf_objetoYObjdata() {
        val h = analizar("{\\rtf1\\ansi {\\object\\objemb{\\*\\objdata 0105}}}")
        assertEquals(setOf("K22_OBJETO_RTF"), codigos(h))
        assertEquals(2, h[0].ocurrencias)
        assertEquals("RTF", h[0].ubicacion)
    }

    @Test
    fun K22_rtf_objetoAutomatico() {
        val h = analizar("{\\rtf1 {\\object\\objautlink\\objupdate}}")
        assertEquals(setOf("K22_OBJETO_RTF", "K22_OBJETO_AUTOMATICO_RTF"), codigos(h))
        assertEquals(Gravedad.PELIGRO, h.single { it.codigo == "K22_OBJETO_AUTOMATICO_RTF" }.gravedad)
        assertEquals(2, h.single { it.codigo == "K22_OBJETO_AUTOMATICO_RTF" }.ocurrencias)
    }

    @Test
    fun K22_rtf_objectfooNoEsObject() {
        assertTrue(analizar("{\\rtf1 \\objectfoo \\objupdates \\\\object texto object}").isEmpty())
    }

    @Test
    fun K22_rtf_palabraAlFinalDelArchivo() {
        assertEquals(setOf("K22_OBJETO_RTF"), codigos(analizar("{\\rtf1 \\object")))
    }

    // ---------------------------------------------------------------- A8 robustez

    @Test
    fun K22_robustez_zipTruncado() {
        val z = zip("word/vbaProject.bin" to "x".repeat(5000), "word/document.xml" to "y".repeat(5000))
        for (corte in listOf(10, 40, z.size / 2, z.size - 5)) {
            analizar(z.copyOf(corte))
        }
        val h = analizar(z.copyOf(z.size / 2))
        assertTrue(h.all { it.categoria == CategoriaHallazgo.CODIGO_ACTIVO })
    }

    @Test
    fun K22_robustez_zipConVeinteMilEntradas() {
        val sal = ByteArrayOutputStream()
        ZipOutputStream(sal).use { z ->
            z.putNextEntry(ZipEntry("word/vbaProject.bin"))
            z.closeEntry()
            for (i in 0 until 20_000) {
                z.putNextEntry(ZipEntry("e/$i.txt"))
                z.closeEntry()
            }
        }
        val h = analizar(sal.toByteArray())
        assertEquals(setOf("K22_MACRO_VBA"), codigos(h))
    }

    @Test
    fun K22_robustez_pdfDe30MiBVacioEsRapido() {
        val bytes = ByteArray(30 * 1024 * 1024)
        val cab = "%PDF-1.7\n".toByteArray()
        System.arraycopy(cab, 0, bytes, 0, cab.size)
        val ini = System.nanoTime()
        val h = analizar(bytes)
        val ms = (System.nanoTime() - ini) / 1_000_000
        assertTrue(h.isEmpty())
        assertTrue("tardó $ms ms", ms < 3000)
    }

    @Test
    fun K22_robustez_htmlMalFormado() {
        val casos = listOf(
            "<script", "<script>sin cierre", "<a onclick=\"sin cierre", "<meta http-equiv=", "<<<>>><!--", "<", "<iframe src=",
            "<p =x onerror><img =\"\" />", "",
        )
        for (c in casos) analizar(c)
        assertEquals(setOf("K22_SCRIPT_HTML"), codigos(analizar("<script>sin cierre")))
    }

    @Test
    fun K22_robustez_rtfBinarioAleatorio() {
        val bytes = ByteArray(2 * 1024 * 1024)
        Random(22).nextBytes(bytes)
        val cab = "{\\rtf1".toByteArray()
        System.arraycopy(cab, 0, bytes, 0, cab.size)
        analizar(bytes)
        val bin2 = ByteArray(100_000)
        Random(23).nextBytes(bin2)
        analizar(bin2)
    }

    @Test
    fun K22_robustez_entradaVaciaYBasura() {
        assertTrue(analizar(ByteArray(0)).isEmpty())
        assertTrue(analizar(byteArrayOf(0x50, 0x4B)).isEmpty())
    }

    @Test
    fun K22_robustez_noCierraLaEntrada() {
        var cerrada = false
        val ent = object : ByteArrayInputStream("<script>a()</script>".toByteArray()) {
            override fun close() {
                cerrada = true
                super.close()
            }
        }
        detector.detectar(ent, Limites())
        assertFalse(cerrada)
    }

    @Test
    fun K22_maximoCincuentaHallazgos() {
        val partes = (1..200).map { "word/activeX/a$it/x.bin" to "x" }.toTypedArray()
        // 200 carpetas distintas bajo activeX comparten una sola clave; se fuerza variedad con vbaProject.
        val vba = (1..200).map { "d$it/vbaProject.bin" to "x" }.toTypedArray()
        val h = analizar(zip(*partes, *vba))
        assertTrue(h.size <= 50)
    }

    // ---------------------------------------------------------------- A10

    @Test
    fun K22_metadatos_formatosYCategoria() {
        assertEquals(
            setOf(
                FormatoDocumento.HTML, FormatoDocumento.DOCX, FormatoDocumento.XLSX, FormatoDocumento.PPTX,
                FormatoDocumento.ODT, FormatoDocumento.ODS, FormatoDocumento.ODP, FormatoDocumento.PDF, FormatoDocumento.RTF,
            ),
            detector.formatos,
        )
        assertTrue(detector.nombre.isNotBlank())
    }

    // ---------------------------------------------------------------- ronda 2

    private fun medir(etiqueta: String, bytes: ByteArray): List<Hallazgo> {
        val ini = System.nanoTime()
        val h = analizar(bytes)
        val ms = (System.nanoTime() - ini) / 1_000_000
        println("K22_R2_TIEMPO $etiqueta = $ms ms")
        assertTrue("$etiqueta tardó $ms ms", ms < 3000)
        return h
    }

    @Test
    fun K22_R2_relsHostil1MiB() {
        medir("rels", zip("word/_rels/document.xml.rels" to "<Relationship " + "a".repeat(1024 * 1024)))
        medir("rels2", zip("word/_rels/document.xml.rels" to "<Relationship a=\"" + "a".repeat(1024 * 1024) + ">"))
    }

    @Test
    fun K22_R2_instrTextHostil8MiB() {
        val texto = "<w:instrText ".repeat(8 * 1024 * 1024 / 13)
        medir("instrText", zip("word/document.xml" to texto))
        medir("instrText2", zip("word/document.xml" to "<w:instrText>".repeat(8 * 1024 * 1024 / 13)))
        medir("instr", zip("word/document.xml" to "w:instr=\"".repeat(8 * 1024 * 1024 / 9)))
    }

    @Test
    fun K22_R2_contentXmlHostil() {
        val trozo = "office:event-listener script:event-listene <office:event-listener "
        val texto = trozo.repeat(8 * 1024 * 1024 / trozo.length)
        medir("content", zip("content.xml" to texto))
    }

    @Test
    fun K22_R2_ddeConComillasYEnEncabezado() {
        val d = """<w:hdr><w:instrText> "DDEAUTO calc" </w:instrText></w:hdr>"""
        assertEquals(setOf("K22_DDE"), codigos(analizar(zip("word/header1.xml" to d))))
        val q = """<w:ftr><w:instrText>&quot;dde x</w:instrText></w:ftr>"""
        assertEquals(setOf("K22_DDE"), codigos(analizar(zip("word/footer2.xml" to q))))
        assertEquals(setOf("K22_DDE"), codigos(analizar(zip("word/footnotes.xml" to d))))
        assertEquals(setOf("K22_DDE"), codigos(analizar(zip("word/endnotes.xml" to d))))
        assertTrue(analizar(zip("word/document.xml" to "<w:instrText> DDEX a</w:instrText>")).isEmpty())
    }

    @Test
    fun K22_R2_htmlQueMencionaPdfSigueSiendoHtml() {
        val html = "<html><!--" + "x".repeat(180) + " %PDF-1.4 --><script>a()</script></html>"
        assertTrue(html.indexOf("%PDF-") > 100)
        assertEquals(setOf("K22_SCRIPT_HTML"), codigos(analizar(html)))
    }

    @Test
    fun K22_R2_docxYOdtTipicosSinHallazgos() {
        val base = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
        val docx = zip(
            "[Content_Types].xml" to """<Types><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/></Types>""",
            "_rels/.rels" to rels("$base/officeDocument", "word/document.xml", null),
            "word/_rels/document.xml.rels" to """<Relationships><Relationship Id="r1" Type="$base/styles" Target="styles.xml"/><Relationship Id="r2" Type="$base/hyperlink" Target="http://example.org" TargetMode="External"/></Relationships>""",
            "word/styles.xml" to "<w:styles/>",
            "word/document.xml" to """<w:document><w:p><w:r><w:instrText xml:space="preserve"> PAGE </w:instrText></w:r><w:fldSimple w:instr=" NUMPAGES "/></w:p></w:document>""",
        )
        assertTrue(analizar(docx).isEmpty())
        val odt = zip(
            "mimetype" to "application/vnd.oasis.opendocument.text",
            "content.xml" to "<office:document-content><office:body/></office:document-content>",
            "styles.xml" to "<office:document-styles/>",
            "META-INF/manifest.xml" to "<manifest:manifest/>",
            "Basic/script-lc.xml" to "<library:libraries/>",
        )
        assertTrue(analizar(odt).isEmpty())
    }
    @Test
    fun K22_R3_hrefJavascript() {
        val malos = listOf(
            "<a href=\"javascript:alert(1)\">x</a>",
            "<a href=\" JavaScript:x\">x</a>",
            "<a href=\"java&#x09;script:x\">x</a>",
            "<a href=\"java\tscript:x\">x</a>",
            "<a href=\"javascript&#58;x\">x</a>",
            "<iframe src=\"data:text/html;base64,AAA\"></iframe>",
            "<form action=\"vbscript:x\"></form>",
        )
        for (m in malos) {
            val h = analizar(m).filter { it.codigo == "K22_ENLACE_SCRIPT_HTML" }
            assertEquals(m, 1, h.size)
            assertEquals(Gravedad.PELIGRO, h[0].gravedad)
        }
        val buenos = listOf(
            "<a href=\"https://x.example\">x</a>",
            "<img src=\"data:image/png;base64,AAA\">",
            "<p>javascript:alert(1)</p>",
        )
        for (b in buenos) assertTrue(b, analizar(b).none { it.codigo == "K22_ENLACE_SCRIPT_HTML" })
    }}
