package io.github.cake.visordetexto

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.cake.visordetexto.core.metadatos.CampoMetadato
import io.github.cake.visordetexto.core.metadatos.InformeMetadatos
import io.github.cake.visordetexto.ui.PanelMetadatos
import io.github.cake.visordetexto.ui.TEXTO_METADATOS_NO_LEIDOS
import io.github.cake.visordetexto.ui.TEXTO_SIN_METADATOS
import io.github.cake.visordetexto.ui.TEXTO_SOLO_VER
import io.github.cake.visordetexto.ui.theme.VisorDeTextoTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** K-ola3: el panel de metadatos con informes falsos (no abre archivos ni el selector del sistema). */
@RunWith(AndroidJUnit4::class)
class KOla3PanelesTest {

    @get:Rule
    val regla = createComposeRule()

    private fun mostrar(estado: EstadoMetadatos) {
        regla.setContent { VisorDeTextoTheme { PanelMetadatos(estado, alGuardarCopia = {}, alCerrar = {}) } }
    }

    private val informe = InformeMetadatos(
        campos = listOf(CampoMetadato("autor", "Autor", "Ana Pérez", "docProps/core.xml")),
        observaciones = listOf("Los comentarios no se quitan."),
        sePuedeLimpiar = true,
    )

    @Test
    fun K19b_panel_muestraEtiquetaValorObservacionYBoton() {
        mostrar(EstadoMetadatos.Listo(informe))
        regla.onNodeWithTag("panel_metadatos").assertIsDisplayed()
        regla.onNodeWithText("Metadatos del documento").assertIsDisplayed()
        regla.onNodeWithText("Autor").assertIsDisplayed()
        regla.onNodeWithText("Ana Pérez").assertIsDisplayed()
        regla.onNodeWithText("• Los comentarios no se quitan.", substring = true).assertIsDisplayed()
        regla.onNodeWithTag("boton_copia_sin_metadatos").assertIsDisplayed()
    }

    @Test
    fun K19b_panel_sinCamposMuestraElEstadoVacio() {
        mostrar(EstadoMetadatos.Listo(InformeMetadatos(emptyList(), listOf("Solo observación"), sePuedeLimpiar = true)))
        regla.onNodeWithText(TEXTO_SIN_METADATOS).assertIsDisplayed()
        regla.onNodeWithText("• Solo observación", substring = true).assertIsDisplayed()
    }

    @Test
    fun K19b_panel_formatoSoloVerNoTieneBotonYMuestraLaNota() {
        mostrar(EstadoMetadatos.Listo(informe.copy(sePuedeLimpiar = false)))
        regla.onNodeWithText(TEXTO_SOLO_VER).assertIsDisplayed()
        regla.onNodeWithTag("boton_copia_sin_metadatos").assertDoesNotExist()
    }

    @Test
    fun K19b_panel_noDisponibleMuestraElMensaje() {
        mostrar(EstadoMetadatos.NoDisponible)
        regla.onNodeWithText(TEXTO_METADATOS_NO_LEIDOS).assertIsDisplayed()
    }

    @Test
    fun K19b_panel_cargandoMuestraElIndicador() {
        mostrar(EstadoMetadatos.Cargando)
        regla.onNodeWithTag("indicador_metadatos").assertIsDisplayed()
    }
}
