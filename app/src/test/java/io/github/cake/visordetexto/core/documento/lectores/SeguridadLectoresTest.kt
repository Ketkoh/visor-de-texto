package io.github.cake.visordetexto.core.documento.lectores

import io.github.cake.visordetexto.core.documento.CodigoError
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.LectorDocumento
import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.documento.ResultadoLectura
import io.github.cake.visordetexto.core.documento.lectores.ApoyoK14.flujo
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SeguridadLectoresTest {
    private val docx = LectorDocx()
    private val odt = LectorOdt()

    private fun codigo(r: ResultadoLectura): CodigoError {
        assertTrue("Se esperaba Error y fue $r", r is ResultadoLectura.Error)
        return (r as ResultadoLectura.Error).codigo
    }

    private val docxSimple get() = ApoyoK14.docx("<w:p><w:r><w:t>x</w:t></w:r></w:p>")

    @Test
    fun K14_odt_mimetypeDistinto_noSoportado() {
        val bytes = ApoyoK14.odt("<text:p>x</text:p>", mimetype = "application/vnd.oasis.opendocument.spreadsheet")
        assertEquals(CodigoError.NO_SOPORTADO, codigo(odt.leer(flujo(bytes))))
    }

    @Test
    fun K14_odt_manifestConEncryptionData_cifrado() {
        val manifest = "<manifest:manifest xmlns:manifest=\"urn:oasis:names:tc:opendocument:xmlns:manifest:1.0\">" +
            "<manifest:file-entry manifest:full-path=\"content.xml\"><manifest:encryption-data/></manifest:file-entry></manifest:manifest>"
        val bytes = ApoyoK14.odt("<text:p>x</text:p>", manifest = manifest)
        assertEquals(CodigoError.CIFRADO, codigo(odt.leer(flujo(bytes))))
    }

    @Test
    fun K14_docx_firmaOle_cifrado() {
        val ole = byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte(), 1, 2, 3, 4)
        assertEquals(CodigoError.CIFRADO, codigo(docx.leer(flujo(ole))))
    }

    private fun docConEntidad(marcador: File, contenedor: (String) -> ByteArray): ByteArray {
        val uri = marcador.toURI()
        val xml = "<?xml version=\"1.0\"?><!DOCTYPE d [<!ENTITY x SYSTEM \"$uri\">]>" +
            "<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>" +
            "<w:p><w:r><w:t>&x;</w:t></w:r></w:p></w:body></w:document>"
        return contenedor(xml)
    }

    @Test
    fun K14_docx_doctypeConEntidadExterna_danadoYNoLeeElArchivo() {
        val marcador = File.createTempFile("k14", ".txt")
        try {
            marcador.writeText("MARCADOR_SECRETO_K14")
            val bytes = docConEntidad(marcador) { xml ->
                ApoyoK14.zip(listOf("word/document.xml" to xml.toByteArray()))
            }
            val r = docx.leer(flujo(bytes))
            assertEquals(CodigoError.DANADO, codigo(r))
            assertFalse(r.toString().contains("MARCADOR_SECRETO_K14"))
        } finally {
            marcador.delete()
        }
    }

    @Test
    fun K14_odt_doctypeConEntidadExterna_danado() {
        val marcador = File.createTempFile("k14", ".txt")
        try {
            marcador.writeText("MARCADOR_SECRETO_K14")
            val xml = "<?xml version=\"1.0\"?><!DOCTYPE d [<!ENTITY x SYSTEM \"${marcador.toURI()}\">]>" +
                "<office:document-content xmlns:office=\"urn:oasis:names:tc:opendocument:xmlns:office:1.0\" " +
                "xmlns:text=\"urn:oasis:names:tc:opendocument:xmlns:text:1.0\"><office:body><office:text>" +
                "<text:p>&x;</text:p></office:text></office:body></office:document-content>"
            val bytes = ApoyoK14.zip(
                listOf("mimetype" to ApoyoK14.MIME_ODT.toByteArray(), "content.xml" to xml.toByteArray()),
            )
            val r = odt.leer(flujo(bytes))
            assertEquals(CodigoError.DANADO, codigo(r))
            assertFalse(r.toString().contains("MARCADOR_SECRETO_K14"))
        } finally {
            marcador.delete()
        }
    }

    @Test
    fun K14_xmlSeguro_escaneoDePrologoDetectaDoctypeSinDependerDelParser() {
        assertTrue(XmlSeguro.tieneDoctype("<?xml version=\"1.0\"?>\n<!-- c --><!DOCTYPE a><a/>".toByteArray()))
        assertTrue(XmlSeguro.tieneDoctype("<!doctype a><a/>".toByteArray()))
        assertFalse(XmlSeguro.tieneDoctype("<?xml version=\"1.0\"?><a><!DOCTYPE no/></a>".toByteArray()))
        val utf16 = ("﻿<!DOCTYPE a><a/>").toByteArray(Charsets.UTF_16BE)
        assertTrue(XmlSeguro.tieneDoctype(byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + utf16.drop(2).toByteArray()))
    }

    private val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())

    @Test
    fun K14_xmlSeguro_bomUtf8ConDoctype_detectado() {
        assertTrue(XmlSeguro.tieneDoctype(bom + "<!DOCTYPE a><a/>".toByteArray()))
        assertTrue(XmlSeguro.tieneDoctype(bom + "<?xml version=\"1.0\"?><!DOCTYPE a><a/>".toByteArray()))
        assertFalse(XmlSeguro.tieneDoctype(bom + "<?xml version=\"1.0\"?><a/>".toByteArray()))
    }

    private fun docxBomDoctype(marcador: File): ByteArray {
        val xml = "<?xml version=\"1.0\"?><!DOCTYPE d [<!ENTITY x SYSTEM \"${marcador.toURI()}\">]>" +
            "<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>" +
            "<w:p><w:r><w:t>&x;</w:t></w:r></w:p></w:body></w:document>"
        return ApoyoK14.zip(listOf("word/document.xml" to bom + xml.toByteArray()))
    }

    @Test
    fun K14_docx_bomUtf8DoctypeEntidadExterna_danado() {
        val marcador = File.createTempFile("k14", ".txt")
        try {
            marcador.writeText("MARCADOR_SECRETO_K14")
            val r = docx.leer(flujo(docxBomDoctype(marcador)))
            assertEquals(CodigoError.DANADO, codigo(r))
            assertFalse(r.toString().contains("MARCADOR_SECRETO_K14"))
        } finally {
            marcador.delete()
        }
    }

    @Test
    fun K14_docx_bomUtf8DoctypeEntidadExterna_danadoAunSinFeatureDelParser() {
        val marcador = File.createTempFile("k14", ".txt")
        XmlSeguro.usarFeatureDoctype = false
        try {
            marcador.writeText("MARCADOR_SECRETO_K14")
            val r = docx.leer(flujo(docxBomDoctype(marcador)))
            assertEquals(CodigoError.DANADO, codigo(r))
            assertTrue((r as ResultadoLectura.Error).detalle.contains("DOCTYPE"))
            assertFalse(r.toString().contains("MARCADOR_SECRETO_K14"))
        } finally {
            XmlSeguro.usarFeatureDoctype = true
            marcador.delete()
        }
    }

    @Test
    fun K14_xmlSeguro_prologoQueNoCierra_fallaCerrado() {
        val comentarioLargo = "<!--" + "x".repeat(70 * 1024) + "--><!DOCTYPE a><a/>"
        assertTrue(XmlSeguro.tieneDoctype(comentarioLargo.toByteArray()))
        assertTrue(XmlSeguro.tieneDoctype("<?pi sin cerrar <!DOCTYPE a><a/>".toByteArray()))
        assertTrue(XmlSeguro.tieneDoctype("<!-- sin cerrar <!DOCTYPE a><a/>".toByteArray()))
        assertTrue(XmlSeguro.tieneDoctype((" ".repeat(70 * 1024) + "<a/>").toByteArray()))
        val bytes = ApoyoK14.zip(listOf("word/document.xml" to comentarioLargo.toByteArray()))
        assertEquals(CodigoError.DANADO, codigo(docx.leer(flujo(bytes))))
        val sinCerrar = ApoyoK14.zip(listOf("word/document.xml" to "<?pi sin cerrar".toByteArray()))
        assertEquals(CodigoError.DANADO, codigo(docx.leer(flujo(sinCerrar))))
    }

    @Test
    fun K14_docx_comentarioCortoEnPrologo_siguiendoFuncionando() {
        val xml = "<?xml version=\"1.0\"?><!-- hola --><w:document " +
            "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>" +
            "<w:p><w:r><w:t>ok</w:t></w:r></w:p></w:body></w:document>"
        val r = docx.leer(flujo(ApoyoK14.zip(listOf("word/document.xml" to (bom + xml.toByteArray())))))
        assertEquals(1, ApoyoK14.exito(r).bloques.size)
    }

    @Test
    fun K14_zipBomb_superaMaxBytesDescomprimidos_limiteExcedido() {
        val grande = ByteArray(1_000_000)
        val bytes = ApoyoK14.zip(listOf("word/document.xml" to grande))
        val limites = Limites(maxBytesDescomprimidos = 10_000)
        assertEquals(CodigoError.LIMITE_EXCEDIDO, codigo(docx.leer(flujo(bytes), limites)))
    }

    @Test
    fun K14_zipBomb_entradaNoPedidaTambienCuentaBytesReales() {
        val bytes = ApoyoK14.zip(
            listOf("basura.bin" to ByteArray(1_000_000), "word/document.xml" to "<a/>".toByteArray()),
        )
        val limites = Limites(maxBytesDescomprimidos = 10_000)
        assertEquals(CodigoError.LIMITE_EXCEDIDO, codigo(docx.leer(flujo(bytes), limites)))
    }

    @Test
    fun K14_zip_masEntradasQueMaxEntradasZip_limiteExcedido() {
        val entradas = (1..5).map { "f$it.txt" to ByteArray(1) }
        val bytes = ApoyoK14.zip(entradas)
        assertEquals(CodigoError.LIMITE_EXCEDIDO, codigo(docx.leer(flujo(bytes), Limites(maxEntradasZip = 3))))
        assertEquals(CodigoError.LIMITE_EXCEDIDO, codigo(odt.leer(flujo(bytes), Limites(maxEntradasZip = 3))))
    }

    @Test
    fun K14_zip_razonDeCompresionExcesivaConTamanoConocido_limiteExcedido() {
        val bytes = ApoyoK14.zipConTamanosEnCabecera("word/document.xml", ByteArray(200_000))
        assertEquals(CodigoError.LIMITE_EXCEDIDO, codigo(docx.leer(flujo(bytes))))
        // Con la razón desactivada el fallo cambia: demuestra que el límite era la causa.
        assertEquals(CodigoError.DANADO, codigo(docx.leer(flujo(bytes), Limites(maxRazonCompresion = 1_000_000))))
    }

    @Test
    fun K14_zip_maxBytesEntradaSuperado_limiteExcedido() {
        assertEquals(CodigoError.LIMITE_EXCEDIDO, codigo(docx.leer(flujo(docxSimple), Limites(maxBytesEntrada = 20))))
    }

    @Test
    fun K14_docx_maxProfundidadSuperada_limiteExcedido() {
        val anidado = "<w:p><w:r><w:t>x</w:t></w:r></w:p>"
        assertEquals(CodigoError.LIMITE_EXCEDIDO, codigo(docx.leer(flujo(ApoyoK14.docx(anidado)), Limites(maxProfundidad = 3))))
    }

    @Test
    fun K14_zip_truncadoOBasura_danado() {
        val completo = docxSimple
        val truncado = completo.copyOf(70)
        assertEquals(CodigoError.DANADO, codigo(docx.leer(flujo(truncado))))
        assertEquals(CodigoError.DANADO, codigo(docx.leer(flujo("esto no es un zip, solo texto".toByteArray()))))
        assertEquals(CodigoError.DANADO, codigo(odt.leer(flujo("esto no es un zip, solo texto".toByteArray()))))
        assertEquals(CodigoError.DANADO, codigo(docx.leer(flujo(ByteArray(0)))))
    }

    @Test
    fun K14_docx_xmlMalFormado_danado() {
        val bytes = ApoyoK14.zip(listOf("word/document.xml" to "<w:document><w:body></w:document>".toByteArray()))
        assertEquals(CodigoError.DANADO, codigo(docx.leer(flujo(bytes))))
    }

    @Test
    fun K14_detectarFormatoZip_distingueDocxOdtYOtros() {
        val l = Limites()
        assertEquals(FormatoDocumento.DOCX, detectarFormatoZip(flujo(docxSimple), l))
        assertEquals(FormatoDocumento.ODT, detectarFormatoZip(flujo(ApoyoK14.odt("<text:p>x</text:p>")), l))
        val otro = ApoyoK14.zip(listOf("a.txt" to "hola".toByteArray()))
        // K-46: un ZIP válido sin marcas da ZIP (antes null).
        assertEquals(FormatoDocumento.ZIP, detectarFormatoZip(flujo(otro), l))
        val otroMime = ApoyoK14.odt("<text:p>x</text:p>", mimetype = "application/x-otro-formato")
        assertEquals(FormatoDocumento.ZIP, detectarFormatoZip(flujo(otroMime), l))
        assertNull(detectarFormatoZip(flujo("no zip".toByteArray()), l))
        assertNull(detectarFormatoZip(flujo(ApoyoK14.zip(emptyList())), l))
    }

    @Test
    fun K14_detectarFormatoZip_respetaLimites() {
        val bomba = ApoyoK14.zip(listOf("relleno.bin" to ByteArray(1_000_000), "word/document.xml" to "<a/>".toByteArray()))
        assertNull(detectarFormatoZip(flujo(bomba), Limites(maxBytesDescomprimidos = 10_000)))
    }

    @Test
    fun K14_lectoresYDetector_noCierranElFlujo() {
        val casos = listOf<Pair<LectorDocumento, ByteArray>>(
            docx to docxSimple,
            odt to ApoyoK14.odt("<text:p>x</text:p>"),
            docx to "basura".toByteArray(),
            odt to ApoyoK14.odt("<text:p>x</text:p>", mimetype = "otro"),
        )
        for ((lector, bytes) in casos) {
            val f = FlujoQueRegistraCierre(bytes)
            lector.leer(f)
            assertFalse("${lector.javaClass.simpleName} cerró el flujo", f.cerrado)
        }
        val f = FlujoQueRegistraCierre(docxSimple)
        detectarFormatoZip(f, Limites())
        assertFalse(f.cerrado)
    }
}
