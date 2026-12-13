package io.github.cake.visordetexto.ui

import io.github.cake.visordetexto.core.documento.FormatoDocumento
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** K-ola4 (interfaz): menú con "Editar" (K-24) y textos puros del panel de ortografía (K-25). */
class KOla4HerramientasTest {

    private val editar = EntradaHerramienta.EDITAR

    private fun entradas(ruta: RutaVista, formato: FormatoDocumento?, original: Boolean = false) =
        entradasHerramientas(ruta, formato, original)

    @Test
    fun K24_ui_etiquetaExacta() {
        assertEquals("Editar (guarda una copia)", editar.etiqueta)
    }

    @Test
    fun K24_ui_txtEnRutaTextoOfreceEditarAlFinal() {
        assertEquals(
            listOf(EntradaHerramienta.LEER_EN_VOZ_ALTA, EntradaHerramienta.REPARAR_CARACTERES, editar),
            entradas(RutaVista.TEXTO, FormatoDocumento.TXT),
        )
    }

    @Test
    fun K24_ui_mdEnRutaTextoSoloOfreceEditar() {
        assertEquals(listOf(editar), entradas(RutaVista.TEXTO, FormatoDocumento.MD))
    }

    @Test
    fun K24_ui_mdEnBloquesOfreceEditarAlFinal() {
        assertEquals(
            listOf(EntradaHerramienta.LEER_EN_VOZ_ALTA, EntradaHerramienta.REPARAR_CARACTERES, editar),
            entradas(RutaVista.BLOQUES, FormatoDocumento.MD),
        )
        assertEquals(
            listOf(EntradaHerramienta.LEER_EN_VOZ_ALTA, EntradaHerramienta.DESHACER_REPARACION, editar),
            entradas(RutaVista.BLOQUES, FormatoDocumento.MD, original = true),
        )
    }

    @Test
    fun K24_ui_txtFueraDeLaRutaTextoNoOfreceEditar() {
        assertFalse(editar in entradas(RutaVista.BLOQUES, FormatoDocumento.TXT))
        assertFalse(editar in entradas(RutaVista.PDF, FormatoDocumento.TXT))
        assertFalse(editar in entradas(RutaVista.OTRA, FormatoDocumento.TXT))
    }

    @Test
    fun K24_ui_mdEnPdfOOtraNoOfreceEditar() {
        assertFalse(editar in entradas(RutaVista.PDF, FormatoDocumento.MD))
        assertFalse(editar in entradas(RutaVista.OTRA, FormatoDocumento.MD))
    }

    @Test
    fun K24_ui_otrosFormatosNuncaOfrecenEditar() {
        for (f in FormatoDocumento.values()) {
            if (f == FormatoDocumento.TXT || f == FormatoDocumento.MD) continue
            for (ruta in RutaVista.values()) {
                assertFalse("$f en $ruta", editar in entradas(ruta, f))
            }
        }
        for (ruta in RutaVista.values()) assertFalse(editar in entradas(ruta, null))
    }

    @Test
    fun K24_ui_nombreYMimeDeLaCopiaEditada() {
        assertEquals("notas_editado.txt", nombreConSufijo("notas.txt", FormatoDocumento.TXT, "_editado"))
        assertEquals("guia_editado.md", nombreConSufijo("guia.md", FormatoDocumento.MD, "_editado"))
        assertEquals("text/plain", mimeDe(FormatoDocumento.TXT))
        assertEquals("text/markdown", mimeDe(FormatoDocumento.MD))
    }

    @Test
    fun K25_ui_listaVaciaCompletaDiceCuantasPalabrasSeRevisaron() {
        assertEquals(
            "El corrector del sistema no marcó ninguna de las 42 palabras.",
            textoListaVacia(42, completa = true),
        )
    }

    @Test
    fun K25_ui_listaVaciaIncompletaAgregaLaNota() {
        assertEquals(
            "El corrector del sistema no marcó ninguna de las 7 palabras. La revisión quedó incompleta.",
            textoListaVacia(7, completa = false),
        )
    }

    @Test
    fun K25_ui_sinPalabrasRevisadasNoDiceQueNoMarcoNinguna() {
        assertEquals("El corrector del sistema no revisó ninguna palabra.", textoListaVacia(0, completa = true))
        assertTrue(textoListaVacia(0, completa = false).endsWith("La revisión quedó incompleta."))
        assertEquals(
            "El corrector del sistema no marcó la única palabra revisada.",
            textoListaVacia(1, completa = true),
        )
    }

    @Test
    fun K25_ui_encabezadoConErrores() {
        assertEquals("1 posible error", textoListaConErrores(1, completa = true))
        assertEquals("3 posibles errores. La revisión quedó incompleta.", textoListaConErrores(3, completa = false))
    }

    @Test
    fun K25_ui_contextoRodeaLaPalabraConPuntosSuspensivos() {
        val texto = "a".repeat(50) + " errorr " + "b".repeat(50)
        val inicio = texto.indexOf("errorr")
        val c = fragmentoContexto(texto, inicio, inicio + 6, radio = 10)
        assertEquals("…" + "a".repeat(9) + " errorr " + "b".repeat(9) + "…", c)
    }

    @Test
    fun K25_ui_contextoSinCortesNoLlevaPuntosYOcultaSaltosDeLinea() {
        val texto = "hola\nmundoo fin"
        val inicio = texto.indexOf("mundoo")
        val c = fragmentoContexto(texto, inicio, inicio + 6)
        assertFalse(c.contains('\n'))
        assertFalse(c.startsWith("…") || c.endsWith("…"))
        assertTrue(c.contains("mundoo"))
    }

    @Test
    fun K25_ui_contextoConRangoInvalidoDevuelveVacio() {
        assertEquals("", fragmentoContexto("abc", 2, 9))
        assertEquals("", fragmentoContexto("abc", -1, 2))
    }

    @Test
    fun K25_ui_contextoNoPartePareSustituto() {
        val texto = "ab" + "😀" + "cd errorr"
        val inicio = texto.indexOf("errorr")
        val c = fragmentoContexto(texto, inicio, inicio + 6, radio = 4)
        // Con radio 4 el corte cae en medio del emoji: debe ampliarse, nunca dejar una mitad suelta.
        assertTrue(c.contains("\uD83D\uDE00"))
    }

    @Test
    fun K25_ui_sugerenciasConCaracteresRarosNoSeMuestran() {
        assertEquals(listOf("casa", "caza"), sugerenciasMostrables(listOf("casa", "", "ca‮sa", "caza")))
    }

    // ---- Ronda 2: decisiones puras ----

    @Test
    fun K24_ui_destinoNuevoConCopiaValidaSeGuarda() {
        assertEquals(AccionDestino.GUARDAR, decidirDestino(true, false, guardando = false, copiaRechazada = false))
    }

    @Test
    fun K24_ui_destinoIgualAlOrigenNuncaSeTocaAunqueHayaRechazoOGuardadoDoble() {
        for (guardando in listOf(false, true)) for (rechazada in listOf(false, true)) {
            assertEquals(AccionDestino.NO_TOCAR, decidirDestino(true, true, guardando, rechazada))
        }
    }

    @Test
    fun K24_ui_sinEdicionNoSeTocaNada() {
        assertEquals(AccionDestino.NO_TOCAR, decidirDestino(false, false, guardando = false, copiaRechazada = false))
    }

    @Test
    fun K24_ui_rechazoTardioOGuardadoDobleBorraSoloSiEsOtroArchivo() {
        assertEquals(AccionDestino.RECHAZAR_Y_BORRAR_SI_ES_OTRO, decidirDestino(true, false, guardando = false, copiaRechazada = true))
        assertEquals(AccionDestino.RECHAZAR_Y_BORRAR_SI_ES_OTRO, decidirDestino(true, false, guardando = true, copiaRechazada = false))
    }

    @Test
    fun K24_ui_soloSeBorraCuandoSeComprobóQueEsOtroArchivo() {
        assertTrue(debeBorrarseDestino(false))
        assertFalse(debeBorrarseDestino(true))
        assertFalse(debeBorrarseDestino(null))
    }

    @Test
    fun K25_ui_progresoInicialDiceQueSePreparaLaRevision() {
        assertEquals("Preparando la revisión…", textoRevisando(0, 0))
        assertEquals("Revisando… 2 de 5", textoRevisando(2, 5))
    }

    @Test
    fun K25_ui_descripcionesAccesiblesLlevanLaPalabra() {
        assertEquals("Reemplazar pescdo por pescado", descripcionReemplazo("pescdo", "pescado"))
        assertEquals("Ignorar pescdo", descripcionIgnorar("pescdo"))
    }
}