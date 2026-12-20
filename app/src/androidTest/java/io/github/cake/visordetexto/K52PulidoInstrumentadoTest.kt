package io.github.cake.visordetexto

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.ui.ContenidoHerramientas
import io.github.cake.visordetexto.ui.PantallaInicio
import io.github.cake.visordetexto.ui.RutaVista
import io.github.cake.visordetexto.ui.TEXTO_FORMATOS
import io.github.cake.visordetexto.ui.TITULO_LIMITES
import io.github.cake.visordetexto.ui.TextosAyuda
import io.github.cake.visordetexto.ui.estadoHerramientas
import io.github.cake.visordetexto.ui.theme.Tema
import io.github.cake.visordetexto.ui.theme.VisorDeTextoTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** K-52: ayuda con límites destacados y detalle plegado, inicio sin leyenda y Privacidad en "Acerca de". */
@RunWith(AndroidJUnit4::class)
class K52PulidoInstrumentadoTest {

    @get:Rule
    val regla = createComposeRule()

    @Test
    fun K52_android_ayudaMuestraLimitesYPliegaElDetalle() {
        val estados = estadoHerramientas(RutaVista.BLOQUES, FormatoDocumento.DOCX, false, null)
        regla.setContent { VisorDeTextoTheme { ContenidoHerramientas(estados, {}) } }
        regla.onNodeWithContentDescription("Información sobre Guardar como PDF").performClick()
        regla.onNodeWithTag("recuadro_limites").assertIsDisplayed()
        regla.onNodeWithText(TITULO_LIMITES).assertIsDisplayed()
        for (l in TextosAyuda.GUARDAR_PDF.limites) regla.onNodeWithText(l).assertExists()
        // El detalle empieza plegado y aparece con "Más detalles".
        regla.onAllNodesWithText(TextosAyuda.GUARDAR_PDF.detalle).assertCountEquals(0)
        regla.onNodeWithTag("mas_detalles").performClick()
        regla.onNodeWithText(TextosAyuda.GUARDAR_PDF.detalle).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun K52_android_herramientasSinPrivacidadYConGlifos() {
        val estados = estadoHerramientas(RutaVista.BLOQUES, FormatoDocumento.DOCX, false, null)
        regla.setContent { VisorDeTextoTheme { ContenidoHerramientas(estados, {}) } }
        regla.onAllNodesWithText(TextosAyuda.PRIVACIDAD.titulo).assertCountEquals(0)
        regla.onNodeWithTag("herramienta_convertir").assertIsDisplayed()
    }

    @Test
    fun K52_android_inicioSinLeyendaConFormatosYPrivacidadEnAcercaDe() {
        regla.setContent { VisorDeTextoTheme(tema = Tema.NEGRO) { PantallaInicio(emptyList(), {}, {}, {}) } }
        regla.onAllNodesWithText("Gratuito · sin anuncios · sin Internet").assertCountEquals(0)
        regla.onNodeWithText(TEXTO_FORMATOS).assertIsDisplayed()
        regla.onNodeWithTag("boton_acerca_de").performClick()
        regla.onNodeWithTag("acerca_privacidad").performScrollTo().assertIsDisplayed()
        regla.onNodeWithText(TextosAyuda.PRIVACIDAD.limites.first()).performScrollTo().assertIsDisplayed()
    }
}
