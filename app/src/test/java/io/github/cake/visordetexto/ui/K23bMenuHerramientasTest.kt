package io.github.cake.visordetexto.ui

import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.extensionDe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** K-ola3: lógica pura del menú "Más herramientas" y de los nombres de los archivos nuevos. */
class K23bMenuHerramientasTest {

    private val leer = EntradaHerramienta.LEER_EN_VOZ_ALTA
    private val reparar = EntradaHerramienta.REPARAR_CARACTERES
    private val deshacer = EntradaHerramienta.DESHACER_REPARACION
    private val metadatos = EntradaHerramienta.METADATOS
    private val editar = EntradaHerramienta.EDITAR

    private fun entradas(ruta: RutaVista, formato: FormatoDocumento?, original: Boolean = false) =
        entradasHerramientas(ruta, formato, original)

    @Test
    fun K23b_menu_txtEnVisorDeTextoOfreceLeerYReparar() {
        assertEquals(listOf(leer, reparar, editar), entradas(RutaVista.TEXTO, FormatoDocumento.TXT))
    }

    @Test
    fun K23b_menu_pdfSoloOfreceMetadatosYNuncaLeerNiReparar() {
        assertEquals(listOf(metadatos), entradas(RutaVista.PDF, FormatoDocumento.PDF))
    }

    @Test
    fun K23b_menu_bloquesDeDocxOfreceTodo() {
        assertEquals(listOf(leer, reparar, metadatos), entradas(RutaVista.BLOQUES, FormatoDocumento.DOCX))
    }

    @Test
    fun K23b_menu_bloquesDeFormatosSinMetadatosNoOfreceMetadatos() {
        for (f in listOf(FormatoDocumento.MD, FormatoDocumento.CSV, FormatoDocumento.JSON, FormatoDocumento.HTML, FormatoDocumento.XML, FormatoDocumento.ZIP)) {
            val esperado = if (f == FormatoDocumento.MD) listOf(leer, reparar, editar) else listOf(leer, reparar)
            assertEquals("formato $f", esperado, entradas(RutaVista.BLOQUES, f))
        }
    }

    @Test
    fun K23b_menu_metadatosEnTodosLosFormatosSoportadosYEnCualquierRuta() {
        val soportados = listOf(
            FormatoDocumento.DOCX, FormatoDocumento.XLSX, FormatoDocumento.PPTX, FormatoDocumento.ODT,
            FormatoDocumento.ODS, FormatoDocumento.ODP, FormatoDocumento.PDF, FormatoDocumento.RTF,
        )
        for (f in soportados) {
            for (ruta in RutaVista.values()) {
                assertTrue("$f en $ruta", metadatos in entradas(ruta, f))
            }
        }
    }

    @Test
    fun K23b_menu_rtfEnBloquesYEnTextoDemasiadoGrande() {
        assertEquals(listOf(leer, reparar, metadatos), entradas(RutaVista.BLOQUES, FormatoDocumento.RTF))
        // Un RTF "demasiado grande" abierto como texto: no es TXT, así que solo se ofrecen los metadatos.
        assertEquals(listOf(metadatos), entradas(RutaVista.TEXTO, FormatoDocumento.RTF))
    }

    @Test
    fun K23b_menu_otrosTextosEnElVisorDeTextoSoloOfrecenLoQueAplica() {
        assertTrue(entradas(RutaVista.TEXTO, FormatoDocumento.CSV).isEmpty())
        // K-ola5 (e): texto sin formato reconocido en el visor de texto: solo se ofrece leer en voz alta.
        assertEquals(listOf(leer), entradas(RutaVista.TEXTO, null))
        assertTrue(entradas(RutaVista.OTRA, FormatoDocumento.TXT).isEmpty())
        assertTrue(entradas(RutaVista.OTRA, null).isEmpty())
    }

    @Test
    fun K16b_menu_deshacerReemplazaARepararSoloEnBloquesConOriginalGuardado() {
        assertEquals(listOf(leer, deshacer, metadatos), entradas(RutaVista.BLOQUES, FormatoDocumento.DOCX, original = true))
        assertEquals(listOf(leer, reparar, metadatos), entradas(RutaVista.BLOQUES, FormatoDocumento.DOCX, original = false))
        // En TXT no hay original en memoria: siempre "Reparar caracteres".
        assertEquals(listOf(leer, reparar, editar), entradas(RutaVista.TEXTO, FormatoDocumento.TXT, original = true))
    }

    @Test
    fun K16b_menu_etiquetasExactas() {
        assertEquals("Leer en voz alta", leer.etiqueta)
        assertEquals("Reparar caracteres", reparar.etiqueta)
        assertEquals("Deshacer reparación", deshacer.etiqueta)
        assertEquals("Metadatos", metadatos.etiqueta)
    }

    @Test
    fun K16b_nombre_reparadoQuitaLaExtensionYAgregaElSufijo() {
        assertEquals("informe_reparado.txt", nombreConSufijo("informe.txt", FormatoDocumento.TXT, "_reparado"))
        assertEquals("a.b_reparado.txt", nombreConSufijo("a.b.txt", FormatoDocumento.TXT, "_reparado"))
        assertEquals("sin_ext_reparado.txt", nombreConSufijo("sin_ext", FormatoDocumento.TXT, "_reparado"))
        assertEquals("documento_reparado.txt", nombreConSufijo(null, FormatoDocumento.TXT, "_reparado"))
    }

    @Test
    fun K19b_nombre_sinMetadatosConservaLaExtensionDelFormatoYLimpiaCaracteres() {
        assertEquals("informe_sin_metadatos.docx", nombreConSufijo("informe.docx", FormatoDocumento.DOCX, "_sin_metadatos"))
        assertEquals("a_b_sin_metadatos.pdf", nombreConSufijo("a/b.pdf", FormatoDocumento.PDF, "_sin_metadatos"))
        assertEquals("documento_sin_metadatos.odt", nombreConSufijo("", FormatoDocumento.ODT, "_sin_metadatos"))
    }

    @Test
    fun K19b_mime_cadaFormatoConMetadatosTieneSuMime() {
        assertEquals("application/vnd.openxmlformats-officedocument.wordprocessingml.document", mimeDe(FormatoDocumento.DOCX))
        assertEquals("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", mimeDe(FormatoDocumento.XLSX))
        assertEquals("application/vnd.openxmlformats-officedocument.presentationml.presentation", mimeDe(FormatoDocumento.PPTX))
        assertEquals("application/vnd.oasis.opendocument.text", mimeDe(FormatoDocumento.ODT))
        assertEquals("application/vnd.oasis.opendocument.spreadsheet", mimeDe(FormatoDocumento.ODS))
        assertEquals("application/vnd.oasis.opendocument.presentation", mimeDe(FormatoDocumento.ODP))
        for (f in FormatoDocumento.values()) assertTrue("$f", mimeDe(f).isNotBlank() && extensionDe(f).isNotBlank())
    }
}
