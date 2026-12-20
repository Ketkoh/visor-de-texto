package io.github.cake.visordetexto.ui

import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.edicion.MAX_BYTES_EDICION
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class K48DisponibilidadHerramientasTest {

    private fun estado(
        ruta: RutaVista,
        formato: FormatoDocumento?,
        deshacer: Boolean = false,
        tamano: Long? = null,
    ) = estadoHerramientas(ruta, formato, deshacer, tamano).associateBy { it.herramienta }

    private fun disponibles(m: Map<Herramienta, EstadoHerramienta>) =
        m.filterValues { it.disponible }.keys

    @Test
    fun K48_disponibilidad_ordenFijoParaTodasLasCombinaciones() {
        val esperado = listOf(
            Herramienta.CONVERTIR, Herramienta.GUARDAR_PDF, Herramienta.REPARAR,
            // K-ola6: GUARDAR_COPIA_ZIP siempre presente (no disponible fuera de un ZIP).
            Herramienta.METADATOS, Herramienta.EDITAR, Herramienta.GUARDAR_COPIA_ZIP, Herramienta.INFORMACION,
            Herramienta.LEER_EN_VOZ_ALTA,
        )
        for (ruta in RutaVista.values()) for (f in listOf<FormatoDocumento?>(null) + FormatoDocumento.values()) {
            val sinDeshacer = estadoHerramientas(ruta, f, false, null).map { it.herramienta }
            assertEquals("$ruta $f", esperado, sinDeshacer)
            val conDeshacer = estadoHerramientas(ruta, f, true, null).map { it.herramienta }
            val cambio = if (ruta == RutaVista.BLOQUES) Herramienta.DESHACER_REPARACION else Herramienta.REPARAR
            assertEquals("$ruta $f", esperado.map { if (it == Herramienta.REPARAR) cambio else it }, conDeshacer)
        }
    }

    @Test
    fun K48_disponibilidad_motivoNuloSoloSiDisponibleYNoVacioSiNo() {
        for (ruta in RutaVista.values()) for (f in listOf<FormatoDocumento?>(null) + FormatoDocumento.values()) {
            for (e in estadoHerramientas(ruta, f, true, 5L)) {
                if (e.disponible) assertNull("$ruta $f ${e.herramienta}", e.motivo)
                else assertTrue("$ruta $f ${e.herramienta}", !e.motivo.isNullOrBlank())
            }
        }
    }

    @Test
    fun K48_disponibilidad_docxEnBloques() {
        val m = estado(RutaVista.BLOQUES, FormatoDocumento.DOCX)
        assertEquals(
            setOf(
                Herramienta.CONVERTIR, Herramienta.GUARDAR_PDF, Herramienta.REPARAR,
                Herramienta.METADATOS, Herramienta.INFORMACION, Herramienta.LEER_EN_VOZ_ALTA,
            ),
            disponibles(m),
        )
        assertEquals("Solo se pueden editar TXT y MD.", m.getValue(Herramienta.EDITAR).motivo)
    }

    @Test
    fun K48_disponibilidad_pdfSoloMetadatosEInformacion() {
        val m = estado(RutaVista.PDF, FormatoDocumento.PDF)
        assertEquals(setOf(Herramienta.METADATOS, Herramienta.INFORMACION), disponibles(m))
        assertEquals("Los PDF no se pueden convertir.", m.getValue(Herramienta.CONVERTIR).motivo)
    }

    @Test
    fun K48_disponibilidad_txtEnTextoReparaYEdita() {
        val m = estado(RutaVista.TEXTO, FormatoDocumento.TXT)
        assertEquals(
            setOf(Herramienta.REPARAR, Herramienta.EDITAR, Herramienta.INFORMACION, Herramienta.LEER_EN_VOZ_ALTA),
            disponibles(m),
        )
        assertEquals("Este formato no admite lectura de metadatos.", m.getValue(Herramienta.METADATOS).motivo)
        assertFalse(m.getValue(Herramienta.CONVERTIR).disponible)
    }

    @Test
    fun K48_disponibilidad_mdEnBloquesConvierteYEdita() {
        val m = estado(RutaVista.BLOQUES, FormatoDocumento.MD)
        assertEquals(
            setOf(
                Herramienta.CONVERTIR, Herramienta.REPARAR, Herramienta.EDITAR, Herramienta.INFORMACION,
                Herramienta.LEER_EN_VOZ_ALTA,
            ),
            disponibles(m),
        )
        assertFalse(m.getValue(Herramienta.GUARDAR_PDF).disponible)
        assertNotNull(m.getValue(Herramienta.GUARDAR_PDF).motivo)
    }

    @Test
    fun K48_disponibilidad_mdGrandeEnTextoNoSeConvierteYSiSeEdita() {
        val m = estado(RutaVista.TEXTO, FormatoDocumento.MD)
        assertFalse(m.getValue(Herramienta.CONVERTIR).disponible)
        assertTrue(m.getValue(Herramienta.EDITAR).disponible)
    }

    @Test
    fun K48_disponibilidad_guardarPdfSoloDocxYOdtEnBloques() {
        for (f in FormatoDocumento.values()) {
            val esperado = f == FormatoDocumento.DOCX || f == FormatoDocumento.ODT
            assertEquals("$f", esperado, estado(RutaVista.BLOQUES, f).getValue(Herramienta.GUARDAR_PDF).disponible)
        }
        assertFalse(estado(RutaVista.OTRA, FormatoDocumento.DOCX).getValue(Herramienta.GUARDAR_PDF).disponible)
        assertEquals(
            "Solo los documentos de Word y LibreOffice se pueden guardar como PDF.",
            estado(RutaVista.BLOQUES, FormatoDocumento.HTML).getValue(Herramienta.GUARDAR_PDF).motivo,
        )
    }

    @Test
    fun K48_disponibilidad_metadatosSoloFormatosConMetadatos() {
        for (f in FormatoDocumento.values()) {
            assertEquals(
                "$f", f in FORMATOS_CON_METADATOS,
                estado(RutaVista.BLOQUES, f).getValue(Herramienta.METADATOS).disponible,
            )
        }
    }

    @Test
    fun K48_disponibilidad_editarRespetaElTopeDe1Mb() {
        assertTrue(estado(RutaVista.TEXTO, FormatoDocumento.TXT, tamano = MAX_BYTES_EDICION).getValue(Herramienta.EDITAR).disponible)
        assertTrue(estado(RutaVista.TEXTO, FormatoDocumento.TXT, tamano = null).getValue(Herramienta.EDITAR).disponible)
        val grande = estado(RutaVista.TEXTO, FormatoDocumento.TXT, tamano = MAX_BYTES_EDICION + 1).getValue(Herramienta.EDITAR)
        assertFalse(grande.disponible)
        assertEquals("Solo se pueden editar archivos de hasta 1 MB.", grande.motivo)
    }

    @Test
    fun K48_disponibilidad_deshacerReemplazaAReparaSoloEnBloques() {
        val m = estado(RutaVista.BLOQUES, FormatoDocumento.DOCX, deshacer = true)
        assertTrue(m.getValue(Herramienta.DESHACER_REPARACION).disponible)
        assertFalse(m.containsKey(Herramienta.REPARAR))
        val t = estado(RutaVista.TEXTO, FormatoDocumento.TXT, deshacer = true)
        assertTrue(t.containsKey(Herramienta.REPARAR))
        assertFalse(t.containsKey(Herramienta.DESHACER_REPARACION))
    }

    @Test
    fun K48_disponibilidad_leerEnVozAltaBloquesOTxtOSinFormatoEnTexto() {
        for (ruta in RutaVista.values()) for (f in listOf<FormatoDocumento?>(null) + FormatoDocumento.values()) {
            // K-ola5 (e): también texto sin formato reconocido (null) en el visor de texto.
            val esperado = ruta == RutaVista.BLOQUES ||
                (ruta == RutaVista.TEXTO && (f == FormatoDocumento.TXT || f == null))
            val e = estadoHerramientas(ruta, f, false, null).last()
            if (ruta == RutaVista.OTRA && f == null) continue
            assertEquals("$ruta $f", Herramienta.LEER_EN_VOZ_ALTA, e.herramienta)
            assertEquals("$ruta $f", esperado, e.disponible)
        }
        assertEquals(
            "La lectura en voz alta no está disponible para PDF.",
            estado(RutaVista.PDF, FormatoDocumento.PDF).getValue(Herramienta.LEER_EN_VOZ_ALTA).motivo,
        )
        assertEquals(
            "Abre un archivo de texto o un documento.",
            estado(RutaVista.TEXTO, FormatoDocumento.MD).getValue(Herramienta.LEER_EN_VOZ_ALTA).motivo,
        )
    }

    @Test
    fun K48_disponibilidad_guardarPdfSegunOpcionesDeConversion() {
        for (f in FormatoDocumento.values()) {
            val esperado = FormatoDocumento.PDF in io.github.cake.visordetexto.core.documento.opcionesConversion(f)
            assertEquals("$f", esperado, estado(RutaVista.BLOQUES, f).getValue(Herramienta.GUARDAR_PDF).disponible)
            assertFalse("$f", estado(RutaVista.TEXTO, f).getValue(Herramienta.GUARDAR_PDF).disponible)
        }
    }

    @Test
    fun K48_disponibilidad_sinArchivoTodoNoDisponibleConMismoMotivo() {
        val lista = estadoHerramientas(RutaVista.OTRA, null, false, null)
        assertEquals(8, lista.size) // K-ola6: 7 + GUARDAR_COPIA_ZIP
        for (e in lista) {
            assertFalse(e.herramienta.toString(), e.disponible)
            assertEquals("Abre un archivo primero.", e.motivo)
        }
    }
}