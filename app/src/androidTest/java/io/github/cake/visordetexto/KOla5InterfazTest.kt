package io.github.cake.visordetexto

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.cake.visordetexto.core.AjustesLectura
import io.github.cake.visordetexto.core.Linea
import io.github.cake.visordetexto.core.analisis.CategoriaHallazgo
import io.github.cake.visordetexto.core.analisis.Gravedad
import io.github.cake.visordetexto.core.analisis.Hallazgo
import io.github.cake.visordetexto.core.analisis.ResultadoAnalisis
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.recientes.Reciente
import io.github.cake.visordetexto.ui.BarraInferiorLectura
import io.github.cake.visordetexto.ui.ContenidoHerramientas
import io.github.cake.visordetexto.ui.Herramienta
import io.github.cake.visordetexto.ui.PanelAjustesLectura
import io.github.cake.visordetexto.ui.PanelAnalisis
import io.github.cake.visordetexto.ui.PantallaInicio
import io.github.cake.visordetexto.ui.RutaVista
import io.github.cake.visordetexto.ui.TEXTO_RECIENTES_VACIO
import io.github.cake.visordetexto.ui.TextosAyuda
import io.github.cake.visordetexto.ui.estadoHerramientas
import io.github.cake.visordetexto.ui.theme.VisorDeTextoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * K-ola5: pantalla de inicio, barras de lectura, hoja de herramientas con motivo, botones "(i)",
 * interruptor de información detallada y números de línea. Con estado controlado (sin SAF ni ViewModels).
 */
@RunWith(AndroidJUnit4::class)
class KOla5InterfazTest {

    @get:Rule
    val regla = createComposeRule()

    private fun reciente(nombre: String, formato: String?) =
        Reciente("content://kola5/$nombre", nombre, formato, abiertoEnMs = 1L)

    // ---- Inicio y recientes ----

    @Test
    fun KOla5_android_inicioSinTituloConAbrirYRecientesVacio() {
        regla.setContent { VisorDeTextoTheme { PantallaInicio(emptyList(), {}, {}, {}) } }
        regla.onNodeWithText("Abrir archivo").assertIsDisplayed()
        regla.onNodeWithText("Recientes").assertIsDisplayed()
        regla.onNodeWithText(TEXTO_RECIENTES_VACIO).assertIsDisplayed()
        // Sin barra de título: el nombre de la app no aparece en el inicio.
        regla.onAllNodesWithText("Visor de Texto").assertCountEquals(0)
        regla.onNodeWithContentDescription("Información sobre Archivos recientes").performClick()
        regla.onNodeWithText(TextosAyuda.RECIENTES.corto).assertIsDisplayed()
        regla.onNodeWithText(TextosAyuda.RECIENTES.detalle).assertExists()
    }

    @Test
    fun KOla5_android_recientesSeAbrenYSeQuitanConBotonOPresionLarga() {
        val a = reciente("informe.docx", "DOCX")
        val b = reciente("notas.txt", null)
        val abiertos = mutableListOf<Reciente>()
        val quitados = mutableListOf<Reciente>()
        regla.setContent {
            VisorDeTextoTheme { PantallaInicio(listOf(a, b), {}, { abiertos += it }, { quitados += it }) }
        }
        regla.onNodeWithText("informe.docx").assertIsDisplayed()
        regla.onNodeWithText("DOCX").assertIsDisplayed()
        regla.onNodeWithText("Texto").assertIsDisplayed()
        regla.onNodeWithTag("reciente_" + a.uri).performClick()
        assertEquals(listOf(a), abiertos)
        regla.onNodeWithContentDescription("Quitar informe.docx de recientes").performClick()
        assertEquals(listOf(a), quitados)
        regla.onNodeWithTag("reciente_" + b.uri).performTouchInput { longClick() }
        regla.waitForIdle()
        assertEquals(listOf(a, b), quitados)
        assertEquals(listOf(a), abiertos)
    }

    // ---- Barras ----

    private var lector by mutableStateOf(false)
    private var codigo by mutableStateOf(false)
    private var numerosTxt by mutableStateOf(false)

    private fun mostrarLectura() {
        regla.setContent {
            VisorDeTextoTheme {
                PantallaVisor(
                    estado = EstadoVisor(sesionId = 1, lineasConocidas = 3, indexadoCompleto = true, totalLineas = 3),
                    onAbrir = {},
                    resolverSalto = { ResultadoSalto.Mensaje("") },
                    obtenerLinea = { _, n -> Linea(n, "Línea $n", false) },
                    lineaEnCache = { _, n -> Linea(n, "Línea $n", false) },
                    prepararSalto = { _, _ -> },
                    nombreArchivo = "programa.kt",
                    barraInferior = {
                        BarraInferiorLectura(
                            leer = null, alLeer = {}, alLeerNoDisponible = {}, alAjustes = {},
                            botonAnalisis = null, alHerramientas = {},
                        )
                    },
                    lectorPantallaActivo = lector,
                    esCodigo = codigo,
                    numerosTxt = numerosTxt,
                    claveArchivo = "content://kola5/programa.kt",
                )
            }
        }
        regla.waitForIdle()
    }

    @Test
    fun KOla5_android_toqueEnElTextoMuestraYOcultaLasBarras() {
        mostrarLectura()
        regla.onNodeWithContentDescription("Volver al inicio").assertIsDisplayed()
        regla.onNodeWithText("programa.kt").assertIsDisplayed()
        regla.onNodeWithContentDescription("Buscar en el archivo").assertIsDisplayed()
        regla.onNodeWithTag("barra_inferior_lectura").assertIsDisplayed()
        regla.onNodeWithContentDescription("Ajustes de lectura").assertIsDisplayed()
        regla.onNodeWithText("Herramientas").assertIsDisplayed()

        regla.onNodeWithTag("area_lectura").performClick()
        regla.waitForIdle()
        regla.onAllNodesWithTag("barra_superior_lectura").assertCountEquals(0)
        regla.onAllNodesWithTag("barra_inferior_lectura").assertCountEquals(0)
        // El texto sigue ahí.
        regla.onNodeWithText("Línea 1").assertIsDisplayed()

        regla.onNodeWithTag("area_lectura").performClick()
        regla.waitForIdle()
        regla.onNodeWithTag("barra_superior_lectura").assertIsDisplayed()
        regla.onNodeWithTag("barra_inferior_lectura").assertIsDisplayed()
    }

    @Test
    fun KOla5_android_conLectorDePantallaLasBarrasQuedanFijas() {
        lector = true
        mostrarLectura()
        regla.onNodeWithTag("area_lectura").performClick()
        regla.waitForIdle()
        regla.onNodeWithTag("barra_superior_lectura").assertIsDisplayed()
        regla.onNodeWithTag("barra_inferior_lectura").assertIsDisplayed()
        // Si el lector se apaga, el toque vuelve a ocultarlas.
        regla.runOnIdle { lector = false }
        regla.waitForIdle()
        regla.onNodeWithTag("area_lectura").performClick()
        regla.waitForIdle()
        regla.onAllNodesWithTag("barra_superior_lectura").assertCountEquals(0)
    }

    @Test
    fun KOla5_android_numerosDeLineaEnCodigoSinLeerseYNoEnTextoComun() {
        codigo = true
        mostrarLectura()
        regla.onAllNodesWithTag("numero_linea", useUnmergedTree = true).assertCountEquals(3)
        // clearAndSetSemantics: el número no tiene texto accesible (TalkBack no lo lee en cada fila).
        regla.onAllNodesWithText("1", useUnmergedTree = true).assertCountEquals(0)
        regla.onNodeWithText("Línea 2").assertIsDisplayed()
    }

    @Test
    fun KOla5_android_numerosDeLineaEnTxtSoloConLaOpcion() {
        mostrarLectura()
        regla.onAllNodesWithTag("numero_linea", useUnmergedTree = true).assertCountEquals(0)
        regla.runOnIdle { numerosTxt = true }
        regla.waitForIdle()
        regla.onAllNodesWithTag("numero_linea", useUnmergedTree = true).assertCountEquals(3)
    }

    // ---- Hoja de herramientas ----

    @Test
    fun KOla5_android_hojaMuestraTodoYLoNoDisponibleDaElMotivo() {
        val elegidas = mutableListOf<Herramienta>()
        val estados = estadoHerramientas(RutaVista.PDF, FormatoDocumento.PDF, false, null)
        regla.setContent { VisorDeTextoTheme { ContenidoHerramientas(estados, { elegidas += it }) } }
        for (h in listOf("convertir", "guardar_pdf", "reparar", "metadatos", "editar", "informacion")) {
            regla.onNodeWithTag("herramienta_$h").assertExists()
        }
        regla.onAllNodesWithTag("herramienta_leer_en_voz_alta").assertCountEquals(0)
        val motivo = "Los PDF no se pueden convertir."
        regla.onNodeWithTag("herramienta_convertir")
            .assert(hasContentDescription("Convertir, no disponible"))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, motivo))
        regla.onNodeWithTag("herramienta_convertir").performClick()
        regla.onNodeWithText(motivo).assertIsDisplayed()
        assertTrue(elegidas.isEmpty())
        regla.onNodeWithTag("herramienta_metadatos").assert(hasContentDescription("Metadatos"))
        regla.onNodeWithTag("herramienta_metadatos").performClick()
        regla.onNodeWithTag("herramienta_informacion").performClick()
        assertEquals(listOf(Herramienta.METADATOS, Herramienta.INFORMACION), elegidas)
    }

    @Test
    fun KOla5_android_botonesAyudaAbrenElTextoCorrecto() {
        val estados = estadoHerramientas(RutaVista.BLOQUES, FormatoDocumento.DOCX, false, null)
        regla.setContent { VisorDeTextoTheme { ContenidoHerramientas(estados, {}) } }
        regla.onNodeWithContentDescription("Información sobre Convertir").performClick()
        // El título "Convertir" también es el rótulo de la fila (detrás del diálogo): se comprueba dentro del diálogo.
        regla.onNode(hasText(TextosAyuda.CONVERTIR.titulo) and hasAnyAncestor(isDialog())).assertIsDisplayed()
        regla.onNodeWithText(TextosAyuda.CONVERTIR.corto).assertIsDisplayed()
        regla.onNodeWithText(TextosAyuda.CONVERTIR.detalle).assertExists()
        regla.onNodeWithText("Cerrar").performClick()
        regla.onNodeWithContentDescription("Información sobre Editar").performClick()
        regla.onNodeWithText(TextosAyuda.EDITAR_COPIA.corto).assertIsDisplayed()
        regla.onNodeWithText("Cerrar").performClick()
        regla.onNodeWithContentDescription("Información sobre Privacidad y permisos").performScrollTo().performClick()
        regla.onNodeWithText(TextosAyuda.PRIVACIDAD.corto).assertIsDisplayed()
    }

    // ---- Información detallada ----

    @Test
    fun KOla5_android_interruptoresDelPanelAaSeGuardanYTienenAyuda() {
        var detallado by mutableStateOf(false)
        var numeros by mutableStateOf(false)
        regla.setContent {
            VisorDeTextoTheme {
                PanelAjustesLectura(
                    ajustes = AjustesLectura(),
                    onCambio = {},
                    onCerrar = {},
                    numerosLineaTxt = numeros,
                    onNumerosLineaTxt = { numeros = it },
                    informacionDetallada = detallado,
                    onInformacionDetallada = { detallado = it },
                )
            }
        }
        regla.onNodeWithTag("interruptor_informacion_detallada").performScrollTo().assertIsOff().performClick()
        regla.onNodeWithTag("interruptor_informacion_detallada").assertIsOn()
        assertTrue(detallado)
        regla.onNodeWithTag("interruptor_numeros_txt").performScrollTo().assertIsOff().performClick()
        assertTrue(numeros)
        regla.onNodeWithContentDescription("Información sobre Información detallada").performScrollTo().performClick()
        regla.onNodeWithText(TextosAyuda.INFORMACION_DETALLADA.corto).assertIsDisplayed()
    }

    @Test
    fun KOla5_android_muestraDeFuenteNoSeLeeCaracterACaracter() {
        regla.setContent { VisorDeTextoTheme { PanelAjustesLectura(ajustes = AjustesLectura(), onCambio = {}, onCerrar = {}) } }
        regla.onAllNodesWithText("Il1 O0 rn m", useUnmergedTree = true).assertCountEquals(0)
        regla.onAllNodesWithTag("muestra_fuente", useUnmergedTree = true).assertCountEquals(4)
        regla.onNodeWithTag("fuente_ATKINSON").performScrollTo()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Text, listOf(androidx.compose.ui.text.AnnotatedString("Atkinson Hyperlegible"))))
    }

    private fun hallazgo(g: Gravedad, titulo: String) =
        Hallazgo(CategoriaHallazgo.CODIGO_ACTIVO, g, "KOLA5", titulo, "Detalle de $titulo")

    private val resultado = ResultadoAnalisis(
        listOf(
            hallazgo(Gravedad.PELIGRO, "Macro"),
            hallazgo(Gravedad.INFORMATIVO, "Nota uno"),
            hallazgo(Gravedad.INFORMATIVO, "Nota dos"),
        ),
        completo = true,
    )

    @Test
    fun KOla5_android_analisisBasicoPliegaInformativosSinPerderlos() {
        regla.setContent { VisorDeTextoTheme { PanelAnalisis(resultado, detallado = false) {} } }
        regla.onNodeWithText("Peligro (1)").assertExists()
        regla.onAllNodesWithText("Informativo (2)").assertCountEquals(0)
        regla.onNodeWithText("Ver 2 avisos informativos").performScrollTo().performClick()
        regla.onNodeWithText("Informativo (2)").assertExists()
        regla.onNodeWithText("Informativo: Nota dos").assertExists()
        regla.onNodeWithContentDescription("Información sobre Análisis de riesgo").assertExists()
    }

    @Test
    fun KOla5_android_analisisDetalladoMuestraInformativosDesplegados() {
        regla.setContent { VisorDeTextoTheme { PanelAnalisis(resultado, detallado = true) {} } }
        regla.onNodeWithText("Informativo (2)").assertExists()
        regla.onAllNodesWithTag("desplegar_informativos").assertCountEquals(0)
    }

    @Test
    fun KOla5_android_barraInferiorLeerNoDisponibleDaElMotivo() {
        var motivo: String? = null
        var leidas = 0
        val leer = estadoHerramientas(RutaVista.PDF, FormatoDocumento.PDF, false, null)
            .first { it.herramienta == Herramienta.LEER_EN_VOZ_ALTA }
        regla.setContent {
            VisorDeTextoTheme {
                BarraInferiorLectura(leer, { leidas++ }, { motivo = it }, {}, null, {})
            }
        }
        regla.onNodeWithTag("boton_leer").assert(hasContentDescription("Leer en voz alta, no disponible")).performClick()
        assertEquals("La lectura en voz alta no está disponible para PDF.", motivo)
        assertEquals(0, leidas)
    }
}
