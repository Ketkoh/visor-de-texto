package io.github.cake.visordetexto

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.cake.visordetexto.core.AjustesLectura
import io.github.cake.visordetexto.core.FuenteLectura
import io.github.cake.visordetexto.core.documento.Documento
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.Metadatos
import io.github.cake.visordetexto.core.documento.Parrafo
import io.github.cake.visordetexto.core.documento.Tramo
import io.github.cake.visordetexto.ui.PanelAjustesLectura
import io.github.cake.visordetexto.ui.VistaBloques
import io.github.cake.visordetexto.ui.theme.Tema
import io.github.cake.visordetexto.ui.theme.VisorDeTextoTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** K-47: el panel muestra los 5 temas y las 4 fuentes; elegir Atkinson queda seleccionado y se aplica a una vista de bloques. */
@RunWith(AndroidJUnit4::class)
class K47TemasFuentesTest {

    @get:Rule
    val regla = createComposeRule()

    private fun documento() = Documento(
        metadatos = Metadatos(FormatoDocumento.DOCX),
        bloques = listOf(Parrafo(listOf(Tramo("Texto de ejemplo K47")))),
        avisos = emptyList(),
    )

    @Test
    fun K47_android_panelMuestraTemasYFuentes_yAtkinsonQuedaElegida() {
        val ajustes = mutableStateOf(AjustesLectura())
        val tema = mutableStateOf(Tema.SISTEMA)
        regla.setContent {
            VisorDeTextoTheme(tema = tema.value) {
                PanelAjustesLectura(
                    ajustes = ajustes.value,
                    onCambio = { f -> ajustes.value = f(ajustes.value) },
                    onCerrar = {},
                    tema = tema.value,
                    onTema = { tema.value = it },
                )
            }
        }
        for (t in Tema.entries) regla.onNodeWithTag("tema_${t.name}").performScrollTo().assertExists()
        for (f in FuenteLectura.entries) regla.onNodeWithTag("fuente_${f.name}").performScrollTo().assertExists()
        regla.onNodeWithText("Atkinson Hyperlegible").assertExists()

        regla.onNodeWithTag("fuente_ATKINSON").performScrollTo().performClick()
        regla.onNodeWithTag("fuente_ATKINSON").assertIsSelected()
        assertEquals(FuenteLectura.ATKINSON, ajustes.value.fuente)

        regla.onNodeWithTag("tema_NEGRO").performScrollTo().performClick()
        regla.onNodeWithTag("tema_NEGRO").assertIsSelected()
        assertEquals(Tema.NEGRO, tema.value)
    }

    @Test
    fun K47_android_vistaBloquesAceptaLaFuenteAtkinson() {
        regla.setContent {
            VisorDeTextoTheme(tema = Tema.NEGRO) {
                VistaBloques(documento(), AjustesLectura(fuente = FuenteLectura.ATKINSON))
            }
        }
        regla.onNode(hasText("Texto de ejemplo K47")).assertExists()
    }
}