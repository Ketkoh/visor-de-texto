package io.github.cake.visordetexto.ui

import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.documento.VistaDestino
import io.github.cake.visordetexto.core.documento.decidirVista
import io.github.cake.visordetexto.core.documento.detectarFormato
import io.github.cake.visordetexto.core.documento.extensionDe
import io.github.cake.visordetexto.core.documento.lectorPara
import io.github.cake.visordetexto.core.documento.lectores.ApoyoK14
import io.github.cake.visordetexto.core.documento.lectores.LectorEpub
import io.github.cake.visordetexto.core.documento.lectores.detectarFormatoZip
import io.github.cake.visordetexto.core.documento.nombreSalida
import io.github.cake.visordetexto.core.documento.opcionesConversion
import java.io.ByteArrayInputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** K-55: detección, enrutador, herramientas, manifest y textos de EPUB. */
class K55EpubIntegracionTest {
    private fun zip(vararg e: Pair<String, String>) = ApoyoK14.zip(e.map { it.first to it.second.toByteArray() })

    private fun epub(mimetype: String = "application/epub+zip") =
        zip("mimetype" to mimetype, "META-INF/container.xml" to "<container/>", "OEBPS/c.xhtml" to "<html/>")

    private fun sinContainer(mimetype: String) = zip("mimetype" to mimetype, "OEBPS/c.xhtml" to "<html/>")

    private fun porContenido(b: ByteArray): FormatoDocumento? = detectarFormatoZip(ByteArrayInputStream(b), Limites())

    // ---- A1: detección ----

    @Test
    fun K55_deteccion_porContenidoMimetypeEsEpub() {
        assertEquals(FormatoDocumento.EPUB, porContenido(epub()))
        assertEquals(FormatoDocumento.EPUB, porContenido(epub("application/epub+zip\n")))
    }

    @Test
    fun K55_c4_containerXmlSinMimetypeEsEpubPeroNoSobreOtrasMarcas() {
        // Sin mimetype: marca débil.
        assertEquals(FormatoDocumento.EPUB, porContenido(zip("META-INF/container.xml" to "<c/>", "OEBPS/a.xhtml" to "<html/>")))
        // Con mimetype que no es EPUB ni ODF: sigue valiendo la marca débil.
        assertEquals(FormatoDocumento.EPUB, porContenido(zip("mimetype" to "x/y", "META-INF/container.xml" to "<c/>")))
        // Marcas fuertes de otros formatos ganan, en cualquier orden.
        assertEquals(FormatoDocumento.DOCX, porContenido(zip("META-INF/container.xml" to "<c/>", "word/document.xml" to "<a/>")))
        assertEquals(FormatoDocumento.DOCX, porContenido(zip("word/document.xml" to "<a/>", "META-INF/container.xml" to "<c/>")))
        assertEquals(FormatoDocumento.XLSX, porContenido(zip("META-INF/container.xml" to "<c/>", "xl/workbook.xml" to "<a/>")))
        assertEquals(
            FormatoDocumento.ODT,
            porContenido(zip("META-INF/container.xml" to "<c/>", "mimetype" to "application/vnd.oasis.opendocument.text")),
        )
        // Un ZIP normal sigue siendo ZIP.
        assertEquals(FormatoDocumento.ZIP, porContenido(zip("a.txt" to "x", "META-INF/otro.xml" to "<c/>")))
    }

    @Test
    fun K55_c2_mensajeDeCifradoMencionaContrasenaYDrm() {
        assertEquals(
            "El archivo está protegido (contraseña o DRM) y no se puede abrir",
            io.github.cake.visordetexto.core.documento.mensajeParaError(io.github.cake.visordetexto.core.documento.CodigoError.CIFRADO),
        )
    }

    @Test
    fun K55_deteccion_mimetypeDistintoOInexactoNoEsEpub() {
        assertEquals(FormatoDocumento.ZIP, porContenido(sinContainer("application/epub+zipx")))
        assertEquals(FormatoDocumento.ZIP, porContenido(sinContainer("application/epub")))
        assertEquals(FormatoDocumento.ZIP, porContenido(sinContainer("text/plain")))
    }

    @Test
    fun K55_deteccion_zipNormalDocxYOdtSiguenIgual() {
        assertEquals(FormatoDocumento.ZIP, porContenido(zip("a.txt" to "hola", "b/c.txt" to "x")))
        assertEquals(FormatoDocumento.DOCX, porContenido(ApoyoK14.docx("<w:p/>")))
        assertEquals(FormatoDocumento.ODT, porContenido(ApoyoK14.odt("<text:p/>")))
        assertEquals(null, porContenido("no es zip".toByteArray()))
    }

    @Test
    fun K55_deteccion_porExtensionYPorMime() {
        val cab = epub().copyOf(8)
        assertEquals(FormatoDocumento.EPUB, detectarFormato("libro.epub", null, cab))
        assertEquals(FormatoDocumento.EPUB, detectarFormato("LIBRO.EPUB", "application/octet-stream", cab))
        assertEquals(FormatoDocumento.EPUB, detectarFormato("libro", "application/epub+zip", cab))
        assertEquals(FormatoDocumento.EPUB, detectarFormato(null, "application/epub+zip; charset=binary", cab))
        // Sin pista de EPUB, con firma ZIP sigue siendo ZIP (el contenido lo afina después).
        assertEquals(FormatoDocumento.ZIP, detectarFormato("libro.bin", null, cab))
        assertEquals(FormatoDocumento.ZIP, detectarFormato("x.zip", "application/zip", cab))
        assertEquals(FormatoDocumento.DOCX, detectarFormato("a.docx", null, cab))
        assertEquals(FormatoDocumento.ODT, detectarFormato("a.odt", null, cab))
    }

    @Test
    fun K55_deteccion_epubNoSeTratoComoTextoConBomNiSinFirma() {
        // Sin firma ZIP y sin BOM, un .epub se reconoce por extensión (el lector dará el error de archivo dañado).
        assertEquals(FormatoDocumento.EPUB, detectarFormato("x.epub", null, "hola".toByteArray()))
        // Con BOM el contenido es texto: ni la extensión ni el MIME binarios mandan.
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte(), 0x68)
        assertEquals(FormatoDocumento.TXT, detectarFormato("x.epub", "application/epub+zip", bom))
    }

    // ---- enrutador ----

    @Test
    fun K55_enrutador_epubVaALectorEpubYVistaDeBloques() {
        assertTrue(lectorPara(FormatoDocumento.EPUB) is LectorEpub)
        assertEquals(setOf(FormatoDocumento.EPUB), LectorEpub().formatos)
        assertEquals(VistaDestino.BLOQUES, decidirVista(FormatoDocumento.EPUB, 1024))
        assertEquals(VistaDestino.BLOQUES, decidirVista(FormatoDocumento.EPUB, 0))
        assertEquals(VistaDestino.DEMASIADO_GRANDE, decidirVista(FormatoDocumento.EPUB, 20L * 1024 * 1024 + 1))
    }

    @Test
    fun K55_enrutador_conversionSoloATxtYMdSinPdf() {
        assertEquals(listOf(FormatoDocumento.TXT, FormatoDocumento.MD), opcionesConversion(FormatoDocumento.EPUB))
        assertEquals("libro.txt", nombreSalida("libro.epub", FormatoDocumento.TXT))
        assertEquals("libro.md", nombreSalida("libro.epub", FormatoDocumento.MD))
        assertEquals("epub", extensionDe(FormatoDocumento.EPUB))
    }

    // ---- A8: herramientas ----

    @Test
    fun K55_herramientas_mimeDeEpub() {
        assertEquals("application/epub+zip", mimeDe(FormatoDocumento.EPUB))
    }

    @Test
    fun K55_herramientas_tablaDeHabilitacionEnBloques() {
        val m = estadoHerramientas(RutaVista.BLOQUES, FormatoDocumento.EPUB, false, 1000).associateBy { it.herramienta }
        val habilitadas = setOf(Herramienta.CONVERTIR, Herramienta.REPARAR, Herramienta.INFORMACION, Herramienta.LEER_EN_VOZ_ALTA)
        for (h in Herramienta.values().filter { it != Herramienta.DESHACER_REPARACION }) {
            val e = m.getValue(h)
            if (h in habilitadas) {
                assertTrue("$h", e.disponible)
            } else {
                assertFalse("$h", e.disponible)
                assertNotNull("$h con motivo", e.motivo)
                assertTrue("$h motivo no vacío", e.motivo!!.isNotBlank())
            }
        }
        assertEquals("Solo los documentos de Word y LibreOffice se pueden guardar como PDF.", m.getValue(Herramienta.GUARDAR_PDF).motivo)
        assertEquals("Este formato no admite lectura de metadatos.", m.getValue(Herramienta.METADATOS).motivo)
        assertEquals("Solo se pueden editar TXT y MD.", m.getValue(Herramienta.EDITAR).motivo)
    }

    @Test
    fun K55_herramientas_menuEnBloquesSoloVozYReparar() {
        assertEquals(
            listOf(EntradaHerramienta.LEER_EN_VOZ_ALTA, EntradaHerramienta.REPARAR_CARACTERES),
            entradasHerramientas(RutaVista.BLOQUES, FormatoDocumento.EPUB, false),
        )
        assertFalse(FormatoDocumento.EPUB in FORMATOS_CON_METADATOS)
    }

    // ---- A9: manifest ----

    @Test
    fun K55_manifest_epubEnLosDosIntentFiltersYSinPermisosNuevos() {
        val xml = File("src/main/AndroidManifest.xml").readText(Charsets.UTF_8)
        assertEquals(2, Regex("android:mimeType=\"application/epub\\+zip\"").findAll(xml).count())
        assertEquals(2, Regex("android:mimeType=\"application/zip\"").findAll(xml).count())
        assertFalse(xml.contains("android.permission.INTERNET"))
        assertFalse(xml.contains("EXTERNAL_STORAGE"))
        assertFalse(xml.contains("MANAGE_EXTERNAL_STORAGE"))
        // K-56 (DESVIACIÓN justificada): ya no es "cero permisos". Se permite únicamente USE_BIOMETRIC (huella, opcional).
        assertEquals(listOf("android.permission.USE_BIOMETRIC"), permisosDeclarados(xml))
    }

    private fun permisosDeclarados(xml: String): List<String> =
        Regex("""<uses-permission[^>]*android:name="([^"]+)"""").findAll(xml).map { it.groupValues[1] }.toList()

    // ---- A12: textos ----

    @Test
    fun K55_textos_inicioYAyudaMencionanEpubSinDrm() {
        assertTrue(TEXTO_FORMATOS.contains("EPUB"))
        val l = TextosAyuda.CONVERTIR.limites.joinToString(" ")
        assertTrue(l.contains("EPUB sin DRM; los protegidos no se abren"))
        assertTrue(TextosAyuda.CONVERTIR.limites.size <= 4)
        assertTrue(TextosAyuda.CONVERTIR.limites.all { it.length <= 140 })
    }
}
