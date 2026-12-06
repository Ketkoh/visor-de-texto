package io.github.cake.visordetexto

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.cake.visordetexto.core.analisis.CategoriaHallazgo
import io.github.cake.visordetexto.core.analisis.Gravedad
import io.github.cake.visordetexto.core.analisis.Hallazgo
import io.github.cake.visordetexto.core.analisis.ResultadoAnalisis
import io.github.cake.visordetexto.ui.PanelAnalisis
import io.github.cake.visordetexto.ui.TEXTO_REDUCCION_RIESGO
import io.github.cake.visordetexto.ui.TEXTO_SIN_HALLAZGOS
import io.github.cake.visordetexto.ui.theme.VisorDeTextoTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class K07rPanelAnalisisTest {

    @get:Rule
    val regla = createComposeRule()

    private fun hallazgo(titulo: String, g: Gravedad, ocurrencias: Int = 1) = Hallazgo(
        categoria = CategoriaHallazgo.CODIGO_ACTIVO,
        gravedad = g,
        codigo = "K22_PRUEBA",
        titulo = titulo,
        detalle = "Detalle de $titulo",
        ubicacion = "word/vbaProject.bin",
        muestra = "⟨U+202E⟩abc",
        ocurrencias = ocurrencias,
    )

    private fun mostrar(r: ResultadoAnalisis) {
        regla.setContent { VisorDeTextoTheme { PanelAnalisis(r) {} } }
    }

    @Test
    fun K07r_panel_sinHallazgosMuestraTextoYReduccionDeRiesgo() {
        mostrar(ResultadoAnalisis(emptyList(), completo = true))
        regla.onNodeWithTag("panel_analisis").assertIsDisplayed()
        regla.onNodeWithText(TEXTO_REDUCCION_RIESGO).assertIsDisplayed()
        regla.onNodeWithText(TEXTO_SIN_HALLAZGOS).assertIsDisplayed()
    }

    @Test
    fun K07r_panel_agrupaPorGravedadYMuestraRepeticiones() {
        mostrar(
            ResultadoAnalisis(
                listOf(
                    hallazgo("Macro encontrada", Gravedad.PELIGRO, 3),
                    hallazgo("Enlace dudoso", Gravedad.PRECAUCION),
                    hallazgo("Dato curioso", Gravedad.INFORMATIVO),
                ),
                completo = false,
            ),
        )
        regla.onNodeWithText(TEXTO_REDUCCION_RIESGO).assertIsDisplayed()
        regla.onNodeWithText("Peligro (1)").assertExists()
        regla.onNodeWithText("Precaución (1)").assertExists()
        regla.onNodeWithText("Informativo (1)").assertExists()
        regla.onNodeWithText("Peligro: Macro encontrada  ×3").assertExists()
        regla.onNodeWithText("El análisis fue parcial", substring = true).assertExists()
    }
}
