package io.github.cake.visordetexto.core.documento.lectores

import io.github.cake.visordetexto.core.documento.Documento
import io.github.cake.visordetexto.core.documento.ResultadoLectura
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertTrue

/** Genera DOCX y ODT mínimos en memoria para las pruebas de K-14 (no se commitean binarios). */
internal object ApoyoK14 {
    const val MIME_ODT = "application/vnd.oasis.opendocument.text"
    const val URL = "https://example.org/"

    private const val NS_DOCX =
        "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" " +
            "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\" " +
            "xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\" " +
            "xmlns:mc=\"http://schemas.openxmlformats.org/markup-compatibility/2006\""

    private const val NS_ODT =
        "xmlns:office=\"urn:oasis:names:tc:opendocument:xmlns:office:1.0\" " +
            "xmlns:text=\"urn:oasis:names:tc:opendocument:xmlns:text:1.0\" " +
            "xmlns:style=\"urn:oasis:names:tc:opendocument:xmlns:style:1.0\" " +
            "xmlns:fo=\"urn:oasis:names:tc:opendocument:xmlns:xsl-fo-compatible:1.0\" " +
            "xmlns:table=\"urn:oasis:names:tc:opendocument:xmlns:table:1.0\" " +
            "xmlns:draw=\"urn:oasis:names:tc:opendocument:xmlns:drawing:1.0\" " +
            "xmlns:svg=\"urn:oasis:names:tc:opendocument:xmlns:svg-compatible:1.0\" " +
            "xmlns:xlink=\"http://www.w3.org/1999/xlink\" " +
            "xmlns:dc=\"http://purl.org/dc/elements/1.1/\" " +
            "xmlns:meta=\"urn:oasis:names:tc:opendocument:xmlns:meta:1.0\""

    private const val CABECERA = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"

    fun zip(entradas: List<Pair<String, ByteArray>>): ByteArray {
        val s = ByteArrayOutputStream()
        ZipOutputStream(s).use { z ->
            for ((nombre, datos) in entradas) {
                z.putNextEntry(ZipEntry(nombre))
                z.write(datos)
                z.closeEntry()
            }
        }
        return s.toByteArray()
    }

    fun docxXml(cuerpo: String) = "$CABECERA<w:document $NS_DOCX><w:body>$cuerpo</w:body></w:document>"

    fun docx(
        cuerpo: String,
        styles: String? = null,
        numbering: String? = null,
        rels: String? = null,
        core: String? = null,
        extra: List<Pair<String, String>> = emptyList(),
    ): ByteArray {
        val e = ArrayList<Pair<String, ByteArray>>()
        e.add("word/document.xml" to docxXml(cuerpo).toByteArray())
        styles?.let { e.add("word/styles.xml" to it.toByteArray()) }
        numbering?.let { e.add("word/numbering.xml" to it.toByteArray()) }
        rels?.let { e.add("word/_rels/document.xml.rels" to it.toByteArray()) }
        core?.let { e.add("docProps/core.xml" to it.toByteArray()) }
        extra.forEach { e.add(it.first to it.second.toByteArray()) }
        return zip(e)
    }

    fun estilosDocx(vararg idNombre: Pair<String, String>): String =
        "$CABECERA<w:styles $NS_DOCX>" +
            idNombre.joinToString("") { "<w:style w:type=\"paragraph\" w:styleId=\"${it.first}\"><w:name w:val=\"${it.second}\"/></w:style>" } +
            "</w:styles>"

    fun relsDocx(id: String, destino: String): String =
        "$CABECERA<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
            "<Relationship Id=\"$id\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/hyperlink\" " +
            "Target=\"$destino\" TargetMode=\"External\"/></Relationships>"

    fun odtXml(contenido: String, estilosAutomaticos: String = ""): String =
        "$CABECERA<office:document-content $NS_ODT><office:automatic-styles>$estilosAutomaticos</office:automatic-styles>" +
            "<office:body><office:text>$contenido</office:text></office:body></office:document-content>"

    fun odt(
        contenido: String,
        estilosAutomaticos: String = "",
        stylesXml: String? = null,
        meta: String? = null,
        mimetype: String = MIME_ODT,
        manifest: String? = "$CABECERA<manifest:manifest xmlns:manifest=\"urn:oasis:names:tc:opendocument:xmlns:manifest:1.0\"/>",
    ): ByteArray {
        val e = ArrayList<Pair<String, ByteArray>>()
        e.add("mimetype" to mimetype.toByteArray())
        manifest?.let { e.add("META-INF/manifest.xml" to it.toByteArray()) }
        e.add("content.xml" to odtXml(contenido, estilosAutomaticos).toByteArray())
        stylesXml?.let { e.add("styles.xml" to it.toByteArray()) }
        meta?.let { e.add("meta.xml" to it.toByteArray()) }
        return zip(e)
    }

    fun stylesOdt(estilos: String): String =
        "$CABECERA<office:document-styles $NS_ODT><office:styles>$estilos</office:styles></office:document-styles>"

    fun metaOdt(titulo: String, autor: String): String =
        "$CABECERA<office:document-meta $NS_ODT><office:meta><dc:title>$titulo</dc:title>" +
            "<dc:creator>$autor</dc:creator></office:meta></office:document-meta>"

    /** ZIP con una entrada DEFLATED cuya cabecera local declara tamaños (permite probar la razón de compresión). */
    fun zipConTamanosEnCabecera(nombre: String, descomprimido: ByteArray): ByteArray {
        val d = Deflater(Deflater.DEFAULT_COMPRESSION, true)
        d.setInput(descomprimido)
        d.finish()
        val comprimido = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        while (!d.finished()) comprimido.write(buf, 0, d.deflate(buf))
        d.end()
        val datos = comprimido.toByteArray()
        val crc = CRC32().also { it.update(descomprimido) }.value
        val n = nombre.toByteArray()
        val b = ByteBuffer.allocate(30 + n.size + datos.size).order(ByteOrder.LITTLE_ENDIAN)
        b.putInt(0x04034b50)
        b.putShort(20)
        b.putShort(0)
        b.putShort(8)
        b.putShort(0)
        b.putShort(0)
        b.putInt(crc.toInt())
        b.putInt(datos.size)
        b.putInt(descomprimido.size)
        b.putShort(n.size.toShort())
        b.putShort(0)
        b.put(n)
        b.put(datos)
        return b.array()
    }

    fun flujo(bytes: ByteArray): InputStream = ByteArrayInputStream(bytes)

    fun exito(r: ResultadoLectura): Documento {
        assertTrue("Se esperaba Exito y fue $r", r is ResultadoLectura.Exito)
        return (r as ResultadoLectura.Exito).documento
    }
}

/** Flujo que registra si alguien lo cerró (A10). */
internal class FlujoQueRegistraCierre(bytes: ByteArray) : ByteArrayInputStream(bytes) {
    var cerrado = false
        private set

    override fun close() {
        cerrado = true
        super.close()
    }
}
