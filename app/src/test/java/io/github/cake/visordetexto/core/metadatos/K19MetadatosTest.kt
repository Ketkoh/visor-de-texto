package io.github.cake.visordetexto.core.metadatos

import io.github.cake.visordetexto.core.documento.CodigoError
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.documento.ResultadoLectura
import io.github.cake.visordetexto.core.documento.lectores.LectorDocx
import io.github.cake.visordetexto.core.documento.lectores.LectorOdt
import io.github.cake.visordetexto.core.documento.lectores.detectarFormatoZip
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.random.Random

class K19MetadatosTest {

    // ---------- Construcción de archivos de prueba ----------

    private fun zip(entradas: List<Pair<String, ByteArray>>, stored: Set<String> = emptySet()): ByteArray {
        val b = ByteArrayOutputStream()
        ZipOutputStream(b).use { z ->
            for ((n, d) in entradas) {
                val e = ZipEntry(n)
                if (n in stored) {
                    e.method = ZipEntry.STORED
                    e.size = d.size.toLong()
                    e.compressedSize = d.size.toLong()
                    e.crc = CRC32().also { it.update(d) }.value
                }
                z.putNextEntry(e)
                z.write(d)
                z.closeEntry()
            }
        }
        return b.toByteArray()
    }

    private fun leerZip(bytes: ByteArray): List<Pair<String, ByteArray>> {
        val r = ArrayList<Pair<String, ByteArray>>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                r.add(e.name to z.readBytes())
            }
        }
        return r
    }

    private fun s(t: String) = t.toByteArray(Charsets.UTF_8)

    private val coreXml = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
        "<cp:coreProperties xmlns:cp=\"http://schemas.openxmlformats.org/package/2006/metadata/core-properties\" " +
        "xmlns:dc=\"http://purl.org/dc/elements/1.1/\" xmlns:dcterms=\"http://purl.org/dc/terms/\" " +
        "xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\">" +
        "<dc:title>Informe anual</dc:title><dc:subject>Ventas</dc:subject><dc:creator>Ana Pérez</dc:creator>" +
        "<cp:keywords>a, b</cp:keywords><dc:description></dc:description>" +
        "<cp:lastModifiedBy>Luis Gómez</cp:lastModifiedBy><cp:revision>7</cp:revision>" +
        "<dcterms:created xsi:type=\"dcterms:W3CDTF\">2024-05-01T10:20:00Z</dcterms:created>" +
        "<dcterms:modified xsi:type=\"dcterms:W3CDTF\">2024-05-02T08:05:30Z</dcterms:modified></cp:coreProperties>"

    private val appXml = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
        "<Properties xmlns=\"http://schemas.openxmlformats.org/officeDocument/2006/extended-properties\">" +
        "<Template>Normal.dotm</Template><TotalTime>12</TotalTime><Application>Microsoft Office Word</Application>" +
        "<Company>Acme S.A.</Company><Manager>Marta</Manager><AppVersion>16.0000</AppVersion></Properties>"

    private val customXml = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
        "<Properties xmlns=\"http://schemas.openxmlformats.org/officeDocument/2006/custom-properties\" " +
        "xmlns:vt=\"http://schemas.openxmlformats.org/officeDocument/2006/docPropsVTypes\">" +
        "<property fmtid=\"{D5CDD505-2E9C-101B-9397-08002B2CF9AE}\" pid=\"2\" name=\"Cliente\"><vt:lpwstr>Acme</vt:lpwstr></property>" +
        "</Properties>"

    private val documentXml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
        "<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>" +
        "<w:p><w:r><w:t>Hola mundo</w:t></w:r></w:p><w:p><w:r><w:t>Segundo párrafo</w:t></w:r></w:p></w:body></w:document>"

    private fun entradasOoxml(raiz: String, extras: List<Pair<String, ByteArray>> = emptyList()) =
        listOf(
            "[Content_Types].xml" to s("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"/>"),
            "_rels/.rels" to s("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"/>"),
            "$raiz/document.xml" to s(documentXml),
            "docProps/core.xml" to s(coreXml),
            "docProps/app.xml" to s(appXml),
            "docProps/custom.xml" to s(customXml),
        ) + extras

    private fun docx(extras: List<Pair<String, ByteArray>> = emptyList()) = zip(entradasOoxml("word", extras))

    private val metaOdf = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
        "<office:document-meta xmlns:office=\"urn:oasis:names:tc:opendocument:xmlns:office:1.0\" " +
        "xmlns:xlink=\"http://www.w3.org/1999/xlink\" xmlns:dc=\"http://purl.org/dc/elements/1.1/\" " +
        "xmlns:meta=\"urn:oasis:names:tc:opendocument:xmlns:meta:1.0\" office:version=\"1.3\"><office:meta>" +
        "<meta:initial-creator>Ana Pérez</meta:initial-creator><dc:creator>Luis Gómez</dc:creator>" +
        "<dc:title>Informe</dc:title><dc:subject>Asunto X</dc:subject><meta:keyword>uno</meta:keyword>" +
        "<meta:keyword>dos</meta:keyword><dc:description>Nota</dc:description>" +
        "<meta:creation-date>2024-05-01T10:20:00Z</meta:creation-date>" +
        "<dc:date>2024-05-02T08:00:00.123456789</dc:date><meta:generator>LibreOffice/7.6</meta:generator>" +
        "<meta:editing-cycles>3</meta:editing-cycles><meta:editing-duration>PT1H2M</meta:editing-duration>" +
        "<meta:template xlink:href=\"plantilla.ott\" xlink:type=\"simple\"/>" +
        "<meta:user-defined meta:name=\"Cliente\">Acme</meta:user-defined>" +
        "<meta:document-statistic meta:page-count=\"2\"/></office:meta></office:document-meta>"

    private val contentOdt = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
        "<office:document-content xmlns:office=\"urn:oasis:names:tc:opendocument:xmlns:office:1.0\" " +
        "xmlns:text=\"urn:oasis:names:tc:opendocument:xmlns:text:1.0\"><office:body><office:text>" +
        "<text:p>Hola mundo</text:p><text:p>Segundo párrafo</text:p></office:text></office:body></office:document-content>"

    private fun odf(mime: String, extras: List<Pair<String, ByteArray>> = emptyList()) = zip(
        listOf(
            "mimetype" to s(mime),
            "content.xml" to s(contentOdt),
            "meta.xml" to s(metaOdf),
            "META-INF/manifest.xml" to s("<manifest/>"),
        ) + extras,
        stored = setOf("mimetype"),
    )

    private val MIME_ODT = "application/vnd.oasis.opendocument.text"

    private fun leer(f: FormatoDocumento, b: ByteArray, l: Limites = Limites()) =
        LectorMetadatos.leer(f, ByteArrayInputStream(b), l)

    private fun InformeMetadatos.valor(clave: String) = campos.firstOrNull { it.clave == clave }?.valor

    private fun InformeMetadatos.etiqueta(clave: String) = campos.firstOrNull { it.clave == clave }?.etiqueta

    private fun limpiar(f: FormatoDocumento, b: ByteArray, l: Limites = Limites()): Pair<ResultadoLimpieza, ByteArray> {
        val salida = ByteArrayOutputStream()
        val r = LimpiadorMetadatos.limpiar(f, ByteArrayInputStream(b), salida, l)
        return r to salida.toByteArray()
    }

    private fun pdf(cuerpo: ByteArray): ByteArray = s("%PDF-1.4\n") + cuerpo + s("\n%%EOF\n")

    // ---------- A1: OOXML ----------

    @Test
    fun K19_docx_leeCamposConEtiquetasEnEspanolYFechasFormateadas() {
        val i = leer(FormatoDocumento.DOCX, docx())!!
        assertTrue(i.sePuedeLimpiar)
        assertEquals("Ana Pérez", i.valor("autor"))
        assertEquals("Autor", i.etiqueta("autor"))
        assertEquals("Luis Gómez", i.valor("ultimoModificadoPor"))
        assertEquals("Modificado por", i.etiqueta("ultimoModificadoPor"))
        assertEquals("Acme S.A.", i.valor("empresa"))
        assertEquals("Empresa", i.etiqueta("empresa"))
        assertEquals("2024-05-01 10:20 UTC", i.valor("creado"))
        assertEquals("2024-05-02 08:05 UTC", i.valor("modificado"))
        assertEquals("Normal.dotm", i.valor("plantilla"))
        assertEquals("Microsoft Office Word", i.valor("aplicacion"))
        assertEquals("Marta", i.valor("gerente"))
        assertEquals("7", i.valor("revision"))
        val p = i.campos.single { it.clave == "propiedadPersonalizada" }
        assertEquals("Cliente", p.etiqueta)
        assertEquals("Acme", p.valor)
        assertEquals("docProps/custom.xml", p.origen)
        assertEquals("docProps/core.xml", i.campos.first { it.clave == "autor" }.origen)
        assertEquals("docProps/app.xml", i.campos.first { it.clave == "empresa" }.origen)
    }

    @Test
    fun K19_camposVacios_noSeListan() {
        val i = leer(FormatoDocumento.DOCX, docx())!!
        assertTrue(i.campos.none { it.clave == "comentarios" })
        assertTrue(i.campos.none { it.valor.isBlank() })
    }

    @Test
    fun K19_valorLargo_seRecortaA500() {
        val largo = "x".repeat(2000)
        val core = coreXml.replace("Informe anual", largo)
        val b = zip(listOf("word/document.xml" to s(documentXml), "docProps/core.xml" to s(core)))
        assertEquals(500, leer(FormatoDocumento.DOCX, b)!!.valor("titulo")!!.length)
    }

    @Test
    fun K19_xlsx_pptx_leenLasMismasPartes() {
        for ((f, raiz) in listOf(FormatoDocumento.XLSX to "xl", FormatoDocumento.PPTX to "ppt")) {
            val i = leer(f, zip(entradasOoxml(raiz)))!!
            assertEquals("Ana Pérez", i.valor("autor"))
            assertEquals("Luis Gómez", i.valor("ultimoModificadoPor"))
            assertEquals("Acme S.A.", i.valor("empresa"))
            assertEquals("2024-05-01 10:20 UTC", i.valor("creado"))
            assertEquals("Normal.dotm", i.valor("plantilla"))
            assertEquals("Acme", i.campos.single { it.clave == "propiedadPersonalizada" }.valor)
        }
    }

    @Test
    fun K19_fechasIso_variantes() {
        assertEquals("2024-05-01 10:20 UTC", formatearFechaIso("2024-05-01T10:20:00Z"))
        assertEquals("2024-05-01 10:20 (+02:00)", formatearFechaIso("2024-05-01T10:20:00+02:00"))
        assertEquals("2024-05-01 10:20", formatearFechaIso("2024-05-01T10:20:00.123456789"))
        assertEquals("no es fecha", formatearFechaIso("no es fecha"))
    }

    // ---------- A2: ODF ----------

    @Test
    fun K19_odt_ods_odp_leenMetaXmlCompleto() {
        val mimes = mapOf(
            FormatoDocumento.ODT to MIME_ODT,
            FormatoDocumento.ODS to "application/vnd.oasis.opendocument.spreadsheet",
            FormatoDocumento.ODP to "application/vnd.oasis.opendocument.presentation",
        )
        for ((f, mime) in mimes) {
            val i = leer(f, odf(mime))!!
            assertEquals("Ana Pérez", i.valor("autor"))
            assertEquals("Luis Gómez", i.valor("ultimoModificadoPor"))
            assertEquals("Informe", i.valor("titulo"))
            assertEquals("Asunto X", i.valor("asunto"))
            assertEquals("uno, dos", i.valor("palabrasClave"))
            assertEquals("Nota", i.valor("comentarios"))
            assertEquals("2024-05-01 10:20 UTC", i.valor("creado"))
            assertEquals("2024-05-02 08:00", i.valor("modificado"))
            assertEquals("LibreOffice/7.6", i.valor("aplicacion"))
            assertEquals("3", i.valor("revision"))
            assertEquals("PT1H2M", i.valor("tiempoEdicion"))
            assertEquals("plantilla.ott", i.valor("plantilla"))
            val p = i.campos.single { it.clave == "propiedadPersonalizada" }
            assertEquals("Cliente", p.etiqueta)
            assertEquals("Acme", p.valor)
            assertEquals("meta.xml", p.origen)
        }
    }

    // ---------- A3: PDF ----------

    @Test
    fun K19_pdf_leeCadenasLiteralesHexUtf16YFecha() {
        val cuerpo = ByteArrayOutputStream()
        cuerpo.write(s("5 0 obj\n<< /Title (Hola \\(mundo\\) \\\\ \\101\\nB) /Author <48656C6C6F> /Subject <FEFF00E100F1> "))
        cuerpo.write(s("/Keywords ("))
        cuerpo.write(byteArrayOf(0xFE.toByte(), 0xFF.toByte(), 0x00, 0x4B, 0x00, 0x57))
        cuerpo.write(s(") /Creator (Writer) /Producer (Motor \\(v2\\)) /CreationDate (D:20240501102000+02'00') "))
        cuerpo.write(s("/ModDate (D:20240502091500Z) >>\nendobj\ntrailer\n<< /Size 6 /Info 5 0 R >>"))
        val i = leer(FormatoDocumento.PDF, pdf(cuerpo.toByteArray()))!!
        assertFalse(i.sePuedeLimpiar)
        assertEquals("Hola (mundo) \\ A\nB", i.valor("titulo"))
        assertEquals("Hello", i.valor("autor"))
        assertEquals("áñ", i.valor("asunto"))
        assertEquals("KW", i.valor("palabrasClave"))
        assertEquals("Writer", i.valor("aplicacion"))
        assertEquals("Motor (v2)", i.valor("productor"))
        assertEquals("2024-05-01 10:20 (+02:00)", i.valor("creado"))
        assertEquals("2024-05-02 09:15 UTC", i.valor("modificado"))
        assertEquals("PDF /Info", i.campos.first().origen)
        assertTrue(i.observaciones.isEmpty())
    }

    @Test
    fun K19_pdf_dosInfoPorActualizacionIncremental_ganaElUltimo() {
        val t = "5 0 obj\n<< /Title (Viejo) /Author (Antiguo) >>\nendobj\ntrailer\n<< /Info 5 0 R >>\n" +
            "7 0 obj\n<< /Title (Nuevo) >>\nendobj\ntrailer\n<< /Info 7 0 R /Prev 100 >>"
        val i = leer(FormatoDocumento.PDF, pdf(s(t)))!!
        assertEquals("Nuevo", i.valor("titulo"))
        assertNull(i.valor("autor"))
        // El mismo objeto redefinido: gana la última definición.
        val t2 = "5 0 obj\n<< /Title (Viejo) >>\nendobj\ntrailer\n<< /Info 5 0 R >>\n" +
            "5 0 obj\n<< /Title (Nuevo) >>\nendobj\ntrailer\n<< /Info 5 0 R >>"
        assertEquals("Nuevo", leer(FormatoDocumento.PDF, pdf(s(t2)))!!.valor("titulo"))
        // El /Title de un marcador no se confunde con el del /Info.
        val t3 = "9 0 obj\n<< /Title (Capitulo 1) /Parent 8 0 R >>\nendobj\n5 0 obj\n<< /Title (Real) >>\nendobj\ntrailer\n<< /Info 5 0 R >>"
        assertEquals("Real", leer(FormatoDocumento.PDF, pdf(s(t3)))!!.valor("titulo"))
    }

    @Test
    fun K19_pdf_metadataXmp_agregaObservacion() {
        val t = "4 0 obj\n<< /Type /Metadata /Subtype /XML /Length 10 >>\nendobj\n1 0 obj\n<< /Metadata 4 0 R >>\nendobj\n" +
            "5 0 obj\n<< /Title (T) >>\nendobj\ntrailer\n<< /Info 5 0 R >>"
        val i = leer(FormatoDocumento.PDF, pdf(s(t)))!!
        assertEquals("T", i.valor("titulo"))
        assertEquals(listOf("El PDF tiene metadatos XMP que no se muestran"), i.observaciones)
    }

    @Test
    fun K19_pdf_sinInfo_informeVacioConObservacionDeCompresion() {
        val i = leer(FormatoDocumento.PDF, pdf(s("1 0 obj\n<< /Type /Catalog >>\nendobj\ntrailer\n<< /Root 1 0 R >>")))!!
        assertTrue(i.campos.isEmpty())
        assertEquals(
            listOf("Parte del PDF está comprimida; puede haber metadatos que no se muestran"),
            i.observaciones,
        )
        val conObjStm = leer(FormatoDocumento.PDF, pdf(s("6 0 obj\n<< /Type /ObjStm >>\nendobj\n5 0 obj\n<< /Title (T) >>\nendobj\ntrailer\n<< /Info 5 0 R >>")))!!
        assertEquals("T", conObjStm.valor("titulo"))
        assertTrue(conObjStm.observaciones.any { it.startsWith("Parte del PDF está comprimida") })
    }

    // ---------- A4: RTF ----------

    @Test
    fun K19_rtf_infoCompletoConAcentosYUnicode() {
        val rtf = "{\\rtf1\\ansi\\ansicpg1252\\deff0{\\fonttbl{\\f0 Arial;}}" +
            "{\\info{\\title Informe \\'e1nimo}{\\subject Ni\\u241?o}{\\author Jos\\'e9 \\u8364?uro}" +
            "{\\operator Luis}{\\keywords uno, dos}{\\doccomm Nota\\par segunda}{\\company Acme}{\\manager Marta}" +
            "{\\creatim\\yr2024\\mo5\\dy1\\hr10\\min20}{\\revtim\\yr2024\\mo12\\dy25\\hr8\\min5}{\\version3}}" +
            "\\pard Texto del documento\\par}"
        val i = leer(FormatoDocumento.RTF, rtf.toByteArray(Charsets.ISO_8859_1))!!
        assertFalse(i.sePuedeLimpiar)
        assertEquals("Informe ánimo", i.valor("titulo"))
        assertEquals("Niño", i.valor("asunto"))
        assertEquals("José €uro", i.valor("autor"))
        assertEquals("Luis", i.valor("ultimoModificadoPor"))
        assertEquals("uno, dos", i.valor("palabrasClave"))
        assertEquals("Nota\nsegunda", i.valor("comentarios"))
        assertEquals("Acme", i.valor("empresa"))
        assertEquals("Marta", i.valor("gerente"))
        assertEquals("2024-05-01 10:20", i.valor("creado"))
        assertEquals("2024-12-25 08:05", i.valor("modificado"))
        assertEquals("RTF \\info", i.campos.first().origen)
    }

    @Test
    fun K19_rtf_sinInfo_informeVacio_yBasuraEsNull() {
        val i = leer(FormatoDocumento.RTF, s("{\\rtf1\\ansi Hola}"))!!
        assertTrue(i.campos.isEmpty())
        assertNull(leer(FormatoDocumento.RTF, s("esto no es rtf")))
    }

    // ---------- A5: observaciones ----------

    @Test
    fun K19_observaciones_comentariosCambiosImagenesYMiniatura() {
        val docConCambios = documentXml.replace(
            "<w:r><w:t>Hola mundo</w:t></w:r>",
            "<w:ins w:id=\"1\" w:author=\"Pedro\" w:date=\"2024-01-01T00:00:00Z\"><w:r><w:t>Hola mundo</w:t></w:r></w:ins>",
        )
        val entradas = listOf(
            "word/document.xml" to s(docConCambios),
            "docProps/core.xml" to s(coreXml),
            "word/comments.xml" to s("<w:comments/>"),
            "word/media/image1.png" to byteArrayOf(1, 2, 3),
            "word/media/image2.png" to byteArrayOf(4, 5, 6),
            "word/media/image3.jpg" to byteArrayOf(7, 8, 9),
            "docProps/thumbnail.jpeg" to byteArrayOf(10, 11),
        )
        val i = leer(FormatoDocumento.DOCX, zip(entradas))!!
        assertEquals(
            listOf(
                "Hay comentarios con nombres de autor que no se quitan",
                "Hay cambios registrados con nombres de autor que no se quitan",
                "Contiene 3 imágenes que pueden tener sus propios metadatos (por ejemplo, ubicación GPS); no se revisan",
                "Tiene una miniatura de la primera página",
            ),
            i.observaciones,
        )
        // Sin nada de eso, no hay observaciones.
        assertTrue(leer(FormatoDocumento.DOCX, docx())!!.observaciones.isEmpty())
    }

    @Test
    fun K19_observaciones_odfAnotacionesYMiniatura() {
        val contenido = contentOdt.replace(
            "<text:p>Hola mundo</text:p>",
            "<text:p>Hola<office:annotation><dc:creator xmlns:dc=\"http://purl.org/dc/elements/1.1/\">Pedro</dc:creator></office:annotation></text:p>",
        )
        val b = zip(
            listOf(
                "mimetype" to s(MIME_ODT), "content.xml" to s(contenido), "meta.xml" to s(metaOdf),
                "Pictures/a.png" to byteArrayOf(1), "Thumbnails/thumbnail.png" to byteArrayOf(2),
            ),
            stored = setOf("mimetype"),
        )
        val i = leer(FormatoDocumento.ODT, b)!!
        assertEquals(
            listOf(
                "Hay comentarios con nombres de autor que no se quitan",
                "Contiene 1 imagen que puede tener sus propios metadatos (por ejemplo, ubicación GPS); no se revisa",
                "Tiene una miniatura de la primera página",
            ),
            i.observaciones,
        )
    }

    // ---------- A6: limpieza DOCX ----------

    @Test
    fun K19_docx_limpiar_copiaSinCamposYRestoIdentico() {
        val extras = listOf(
            "word/media/image1.png" to Random(1).nextBytes(3000),
            "word/comments.xml" to s("<w:comments/>"),
        )
        val original = docx(extras)
        val copia0 = original.copyOf()
        val (r, salida) = limpiar(FormatoDocumento.DOCX, original)
        assertArrayEquals("El original no se modifica", copia0, original)
        val exito = r as ResultadoLimpieza.Exito
        val antes = leer(FormatoDocumento.DOCX, original)!!
        assertEquals(antes.campos.size, exito.camposQuitados)
        assertTrue(exito.camposQuitados >= 10)
        assertTrue(exito.observaciones.any { it.startsWith("Hay comentarios") })
        assertTrue(exito.observaciones.any { it.startsWith("Contiene 1 imagen") })

        val despues = leer(FormatoDocumento.DOCX, salida)!!
        assertTrue(despues.campos.isEmpty())

        val a = leerZip(original)
        val b = leerZip(salida)
        assertEquals(a.map { it.first }, b.map { it.first })
        val reemplazadas = setOf("docProps/core.xml", "docProps/app.xml", "docProps/custom.xml")
        for (k in a.indices) {
            if (a[k].first in reemplazadas) {
                assertTrue(b[k].second.size < a[k].second.size)
                assertTrue(String(b[k].second, Charsets.UTF_8).startsWith("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"))
            } else {
                assertArrayEquals("Entrada ${a[k].first}", a[k].second, b[k].second)
            }
        }
        assertEquals(FormatoDocumento.DOCX, detectarFormatoZip(ByteArrayInputStream(salida), Limites()))
        val textoOriginal = (LectorDocx().leer(ByteArrayInputStream(original), Limites()) as ResultadoLectura.Exito).documento
        val textoCopia = (LectorDocx().leer(ByteArrayInputStream(salida), Limites()) as ResultadoLectura.Exito).documento
        assertEquals(textoOriginal.bloques, textoCopia.bloques)
        assertTrue(textoCopia.bloques.isNotEmpty())
    }

    @Test
    fun K19_xlsx_pptx_limpiar_copiaSinCampos() {
        for ((f, raiz) in listOf(FormatoDocumento.XLSX to "xl", FormatoDocumento.PPTX to "ppt")) {
            val (r, salida) = limpiar(f, zip(entradasOoxml(raiz)))
            assertTrue(r is ResultadoLimpieza.Exito)
            assertTrue(leer(f, salida)!!.campos.isEmpty())
        }
    }

    @Test
    fun K19_limpiar_noCierraEntradaNiSalida() {
        var cerrada = false
        val entrada = object : ByteArrayInputStream(docx()) {
            override fun close() {
                cerrada = true
                super.close()
            }
        }
        var salidaCerrada = false
        val salida = object : ByteArrayOutputStream() {
            override fun close() {
                salidaCerrada = true
                super.close()
            }
        }
        assertTrue(LimpiadorMetadatos.limpiar(FormatoDocumento.DOCX, entrada, salida) is ResultadoLimpieza.Exito)
        assertFalse(cerrada)
        assertFalse(salidaCerrada)
        val e2 = object : ByteArrayInputStream(docx()) {
            override fun close() {
                cerrada = true
            }
        }
        LectorMetadatos.leer(FormatoDocumento.DOCX, e2)
        assertFalse(cerrada)
    }

    // ---------- A7: limpieza ODT ----------

    private fun le16(b: ByteArray, o: Int) = (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8)

    private fun le32(b: ByteArray, o: Int): Long =
        (le16(b, o).toLong()) or (le16(b, o + 2).toLong() shl 16)

    @Test
    fun K19_odt_limpiar_mimetypePrimeroStoredConCrcYTextoIgual() {
        val original = odf(MIME_ODT, listOf("Thumbnails/thumbnail.png" to byteArrayOf(1, 2, 3)))
        val (r, salida) = limpiar(FormatoDocumento.ODT, original)
        val exito = r as ResultadoLimpieza.Exito
        assertEquals(leer(FormatoDocumento.ODT, original)!!.campos.size, exito.camposQuitados)
        assertTrue(exito.observaciones.contains("Tiene una miniatura de la primera página"))

        // Cabecera local de la primera entrada.
        assertEquals(0x04034b50L, le32(salida, 0))
        assertEquals("Método STORED (0)", 0, le16(salida, 8))
        assertEquals("Sin descriptor de datos", 0, le16(salida, 6) and 0x08)
        val largoNombre = le16(salida, 26)
        assertEquals("mimetype", String(salida, 30, largoNombre, Charsets.UTF_8))
        val mime = s(MIME_ODT)
        assertEquals(mime.size.toLong(), le32(salida, 22))
        assertEquals(mime.size.toLong(), le32(salida, 18))
        assertEquals(CRC32().also { it.update(mime) }.value, le32(salida, 14))
        val ini = 30 + largoNombre + le16(salida, 28)
        assertEquals(MIME_ODT, String(salida, ini, mime.size, Charsets.UTF_8))

        val entradas = leerZip(salida)
        assertEquals(leerZip(original).map { it.first }, entradas.map { it.first })
        assertEquals("mimetype", entradas.first().first)
        assertTrue(leer(FormatoDocumento.ODT, salida)!!.campos.isEmpty())
        val meta = String(entradas.first { it.first == "meta.xml" }.second, Charsets.UTF_8)
        assertTrue(meta.contains("office:version=\"1.3\""))
        assertEquals(FormatoDocumento.ODT, detectarFormatoZip(ByteArrayInputStream(salida), Limites()))

        val a = (LectorOdt().leer(ByteArrayInputStream(original), Limites()) as ResultadoLectura.Exito).documento
        val b = (LectorOdt().leer(ByteArrayInputStream(salida), Limites()) as ResultadoLectura.Exito).documento
        assertEquals(a.bloques, b.bloques)
        assertTrue(b.bloques.isNotEmpty())
        for (k in entradas.indices) {
            if (entradas[k].first != "meta.xml") assertArrayEquals(leerZip(original)[k].second, entradas[k].second)
        }
    }

    @Test
    fun K19_ods_odp_limpiar_copiaSinCampos() {
        for ((f, mime) in listOf(
            FormatoDocumento.ODS to "application/vnd.oasis.opendocument.spreadsheet",
            FormatoDocumento.ODP to "application/vnd.oasis.opendocument.presentation",
        )) {
            val (r, salida) = limpiar(f, odf(mime))
            assertTrue(r is ResultadoLimpieza.Exito)
            assertTrue(leer(f, salida)!!.campos.isEmpty())
            assertEquals(0, le16(salida, 8))
        }
    }

    @Test
    fun K19_odt_limpiar_mimetypeNoPrimero_esDanado() {
        val b = zip(listOf("content.xml" to s(contentOdt), "mimetype" to s(MIME_ODT)), stored = setOf("mimetype"))
        val (r, _) = limpiar(FormatoDocumento.ODT, b)
        assertEquals(CodigoError.DANADO, (r as ResultadoLimpieza.Error).codigo)
    }

    // ---------- A8: robustez ----------

    @Test
    fun K19_zipTruncado_noLanzaYLimpiarDaError() {
        val original = docx(listOf("word/media/a.bin" to Random(2).nextBytes(20_000)))
        for (corte in listOf(original.size / 2, original.size - 30, 40, 5)) {
            val trunc = original.copyOf(corte)
            leer(FormatoDocumento.DOCX, trunc) // no debe lanzar
            val (r, _) = limpiar(FormatoDocumento.DOCX, trunc)
            assertEquals("corte=$corte", CodigoError.DANADO, (r as ResultadoLimpieza.Error).codigo)
        }
    }

    @Test
    fun K19_zipCifrado_limpiarDaCifradoYLeerNoLanza() {
        val b = docx()
        b[6] = (b[6].toInt() or 1).toByte() // bit 0 de flags de la primera entrada
        assertNull(leer(FormatoDocumento.DOCX, b))
        val (r, _) = limpiar(FormatoDocumento.DOCX, b)
        assertEquals(CodigoError.CIFRADO, (r as ResultadoLimpieza.Error).codigo)
        // Contenedor OLE (Office cifrado con contraseña).
        val ole = byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte(), 0xA1.toByte(), 0xB1.toByte(), 0x1A, 0xE1.toByte()) +
            ByteArray(600)
        val (r2, _) = limpiar(FormatoDocumento.DOCX, ole)
        assertEquals(CodigoError.CIFRADO, (r2 as ResultadoLimpieza.Error).codigo)
    }

    @Test
    fun K19_zipCon20000Entradas_limiteExcedido() {
        val muchas = (0 until 20_000).map { "e$it.txt" to byteArrayOf(1) }
        val b = zip(muchas + listOf("docProps/core.xml" to s(coreXml)))
        leer(FormatoDocumento.DOCX, b) // no debe lanzar
        val (r, _) = limpiar(FormatoDocumento.DOCX, b)
        assertEquals(CodigoError.LIMITE_EXCEDIDO, (r as ResultadoLimpieza.Error).codigo)
    }

    @Test
    fun K19_zipBomba_limiteDeDescomprimidoYRazon() {
        val grande = ByteArray(5 * 1024 * 1024)
        val b = zip(listOf("docProps/core.xml" to s(coreXml), "word/relleno.bin" to grande))
        val (r, _) = limpiar(FormatoDocumento.DOCX, b, Limites(maxBytesDescomprimidos = 1024 * 1024))
        assertEquals(CodigoError.LIMITE_EXCEDIDO, (r as ResultadoLimpieza.Error).codigo)
        val (r2, _) = limpiar(FormatoDocumento.DOCX, b)
        assertEquals("Razón de compresión", CodigoError.LIMITE_EXCEDIDO, (r2 as ResultadoLimpieza.Error).codigo)
        val (r3, _) = limpiar(FormatoDocumento.DOCX, b, Limites(maxBytesEntrada = 100))
        assertEquals(CodigoError.LIMITE_EXCEDIDO, (r3 as ResultadoLimpieza.Error).codigo)
    }

    @Test
    fun K19_doctypeEnCoreXml_campoNoApareceYNoLanza() {
        val malo = "<?xml version=\"1.0\"?><!DOCTYPE x [<!ENTITY a \"b\">]><cp:coreProperties " +
            "xmlns:cp=\"http://schemas.openxmlformats.org/package/2006/metadata/core-properties\" " +
            "xmlns:dc=\"http://purl.org/dc/elements/1.1/\"><dc:creator>&a;Intruso</dc:creator></cp:coreProperties>"
        val b = zip(listOf("word/document.xml" to s(documentXml), "docProps/core.xml" to s(malo), "docProps/app.xml" to s(appXml)))
        val i = leer(FormatoDocumento.DOCX, b)!!
        assertNull(i.valor("autor"))
        assertEquals("Acme S.A.", i.valor("empresa"))
        assertTrue(i.observaciones.any { it.contains("docProps/core.xml") })
        // La copia igualmente reemplaza la parte, sin interpretarla.
        val (r, salida) = limpiar(FormatoDocumento.DOCX, b)
        assertEquals(6, (r as ResultadoLimpieza.Exito).camposQuitados) // los 6 campos de app.xml
        assertTrue(leer(FormatoDocumento.DOCX, salida)!!.campos.isEmpty())
    }

    @Test
    fun K19_pdfDe30MiBSinInfo_rapido() {
        val d = ByteArray(30 * 1024 * 1024) { ' '.code.toByte() }
        s("%PDF-1.7\n").copyInto(d)
        val t0 = System.nanoTime()
        val i = leer(FormatoDocumento.PDF, d)!!
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertTrue("Tardó $ms ms", ms < 3000)
        assertTrue(i.campos.isEmpty())
        assertEquals(1, i.observaciones.size)
        // Con /Info real al final también se encuentra rápido.
        val t = s("5 0 obj\n<< /Title (Final) >>\nendobj\ntrailer\n<< /Info 5 0 R >>")
        t.copyInto(d, d.size - t.size - 1)
        assertEquals("Final", leer(FormatoDocumento.PDF, d)!!.valor("titulo"))
    }

    @Test
    fun K19_basura_leerNoLanzaYDaNull() {
        val basura = Random(3).nextBytes(5000)
        for (f in listOf(
            FormatoDocumento.DOCX, FormatoDocumento.XLSX, FormatoDocumento.PPTX, FormatoDocumento.ODT,
            FormatoDocumento.ODS, FormatoDocumento.ODP, FormatoDocumento.PDF, FormatoDocumento.RTF,
        )) {
            assertNull("formato $f", leer(f, basura))
            assertNull("formato $f vacío", leer(f, ByteArray(0)))
        }
        for (f in listOf(FormatoDocumento.DOCX, FormatoDocumento.ODT)) {
            val (r, _) = limpiar(f, basura)
            assertEquals(CodigoError.DANADO, (r as ResultadoLimpieza.Error).codigo)
        }
        assertNull(leer(FormatoDocumento.TXT, s("hola")))
    }

    @Test
    fun K19_entradaQueFalla_noLanza() {
        val rota = object : InputStream() {
            override fun read(): Int = throw java.io.IOException("falla")
        }
        assertNull(LectorMetadatos.leer(FormatoDocumento.DOCX, rota))
        assertNull(LectorMetadatos.leer(FormatoDocumento.PDF, rota))
        val r = LimpiadorMetadatos.limpiar(FormatoDocumento.DOCX, rota, ByteArrayOutputStream())
        assertTrue(r is ResultadoLimpieza.Error)
        assertNotNull(r)
    }

    // ---------- A9: PDF y RTF solo se ven ----------

    @Test
    fun K19_pdfYRtf_limpiarDaNoSoportado() {
        val salida = ByteArrayOutputStream()
        val r1 = LimpiadorMetadatos.limpiar(FormatoDocumento.PDF, ByteArrayInputStream(pdf(s("x"))), salida)
        assertEquals(CodigoError.NO_SOPORTADO, (r1 as ResultadoLimpieza.Error).codigo)
        val r2 = LimpiadorMetadatos.limpiar(FormatoDocumento.RTF, ByteArrayInputStream(s("{\\rtf1 hola}")), salida)
        assertEquals(CodigoError.NO_SOPORTADO, (r2 as ResultadoLimpieza.Error).codigo)
        assertEquals(0, salida.size())
    }

    // ---------- Ronda 2 ----------

    private class PdfGenerado(private val total: Long, private val cabecera: ByteArray, private val cola: ByteArray) : InputStream() {
        private var pos = 0L
        var maxPedido = 0
            private set

        override fun read(): Int {
            val u = ByteArray(1)
            return if (read(u, 0, 1) < 0) -1 else u[0].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len > maxPedido) maxPedido = len
            if (pos >= total) return -1
            val n = minOf(len.toLong(), total - pos).toInt()
            for (k in 0 until n) {
                val idx = pos + k
                b[off + k] = when {
                    idx < cabecera.size -> cabecera[idx.toInt()]
                    idx >= total - cola.size -> cola[(idx - (total - cola.size)).toInt()]
                    else -> ' '.code.toByte()
                }
            }
            pos += n
            return n
        }
    }

    @Test
    fun K19_r2_pdfEnFlujoConInfoAlFinal() {
        val cola = s("5 0 obj\n<< /Title (Al final) /Author (Ana) >>\nendobj\ntrailer\n<< /Info 5 0 R >>\n%%EOF\n")
        val flujo = PdfGenerado(30L * 1024 * 1024, s("%PDF-1.7\n"), cola)
        val t0 = System.nanoTime()
        val i = LectorMetadatos.leer(FormatoDocumento.PDF, flujo)!!
        val ms = (System.nanoTime() - t0) / 1_000_000
        println("K19_r2 PDF 30 MiB: $ms ms, mayor read() pedido: ${flujo.maxPedido} bytes")
        assertEquals("Al final", i.valor("titulo"))
        assertEquals("Ana", i.valor("autor"))
        // Tope holgado: el tiempo incluye el generador byte a byte y el CI puede ser lento (coordinador).
        assertTrue("Tardó $ms ms", ms < 10_000)
        assertTrue("Pidió ${flujo.maxPedido}", flujo.maxPedido <= 64 * 1024)
    }

    @Test
    fun K19_r2_pdfInfoPartidoEnLimiteDeBloque() {
        // Varias posiciones del /Info alrededor de los límites de bloque y de ventana.
        for (relleno in listOf(65_530, 131_000, 1_048_000, 1_048_700, 1_200_000)) {
            val cola = s("5 0 obj\n<< /Title (Parte) >>\nendobj\ntrailer\n<< /Info 5 0 R >>\n")
            val d = s("%PDF-1.4\n") + ByteArray(relleno) { ' '.code.toByte() } + cola
            assertEquals("relleno=$relleno", "Parte", leer(FormatoDocumento.PDF, d)!!.valor("titulo"))
        }
    }

    private val workbookXml = "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" " +
        "xmlns:mc=\"http://schemas.openxmlformats.org/markup-compatibility/2006\">" +
        "<mc:AlternateContent><mc:Choice Requires=\"x15\"><x15ac:absPath url=\"C:\\Users\\Juan\\Documents\" " +
        "xmlns:x15ac=\"http://schemas.microsoft.com/office/spreadsheetml/2010/11/ac\"/></mc:Choice></mc:AlternateContent>" +
        "<sheets/></workbook>"

    @Test
    fun K19_r2_xlsx_absPath_seLeeYLaCopiaQuedaConUrlVacia() {
        val b = zip(entradasOoxml("xl", listOf("xl/workbook.xml" to s(workbookXml))))
        val i = leer(FormatoDocumento.XLSX, b)!!
        val c = i.campos.single { it.clave == "rutaArchivo" }
        assertEquals("Ruta del archivo en el equipo", c.etiqueta)
        assertEquals("C:\\Users\\Juan\\Documents", c.valor)
        assertEquals("xl/workbook.xml", c.origen)
        val (r, salida) = limpiar(FormatoDocumento.XLSX, b)
        val exito = r as ResultadoLimpieza.Exito
        assertEquals(i.campos.size, exito.camposQuitados)
        val wb = String(leerZip(salida).first { it.first == "xl/workbook.xml" }.second, Charsets.UTF_8)
        assertEquals(workbookXml.replace("C:\\Users\\Juan\\Documents", ""), wb)
        assertTrue(wb.contains("absPath url=\"\""))
        assertTrue(leer(FormatoDocumento.XLSX, salida)!!.campos.isEmpty())
    }

    @Test
    fun K19_r2_observaciones_customXmlImpresoraYCambiosOdfYWord() {
        val d1 = leer(FormatoDocumento.DOCX, docx(listOf("customXml/item1.xml" to s("<a/>"))))!!
        assertEquals(listOf("Contiene datos XML personalizados que no se quitan"), d1.observaciones)
        val cambios = "<w:hdr xmlns:w=\"x\"><w:del w:id=\"1\" w:author=\"Pedro\"/></w:hdr>"
        val d2 = leer(FormatoDocumento.DOCX, docx(listOf("word/header1.xml" to s(cambios))))!!
        assertEquals(listOf("Hay cambios registrados con nombres de autor que no se quitan"), d2.observaciones)
        // Los autores de comments.xml se informan como comentarios, no como cambios.
        val d3 = leer(FormatoDocumento.DOCX, docx(listOf("word/comments.xml" to s("<w:comment w:author=\"X\"/>"))))!!
        assertEquals(listOf("Hay comentarios con nombres de autor que no se quitan"), d3.observaciones)
        val contenido = contentOdt.replace("<office:text>", "<office:text><text:tracked-changes/>")
        val b = zip(
            listOf("mimetype" to s(MIME_ODT), "content.xml" to s(contenido), "meta.xml" to s(metaOdf), "settings.xml" to s("<s/>")),
            stored = setOf("mimetype"),
        )
        assertEquals(
            listOf(
                "Hay cambios registrados con nombres de autor que no se quitan",
                "Puede incluir el nombre de la impresora",
            ),
            leer(FormatoDocumento.ODT, b)!!.observaciones,
        )
    }

    @Test
    fun K19_r2_entradasRepetidas_detalleEspecifico() {
        val b = zip(listOf("docProps/core.xml" to s(coreXml), "a.txt" to s("1"), "b.txt" to s("2")))
        val ant = s("b.txt")
        val nuevo = s("a.txt")
        var k = 0
        while (k <= b.size - ant.size) {
            if (ant.indices.all { b[k + it] == ant[it] }) nuevo.copyInto(b, k)
            k++
        }
        val (r, _) = limpiar(FormatoDocumento.DOCX, b)
        val e = r as ResultadoLimpieza.Error
        assertEquals(CodigoError.DANADO, e.codigo)
        assertEquals("El archivo tiene entradas repetidas; no se puede crear una copia segura", e.detalle)
    }}
