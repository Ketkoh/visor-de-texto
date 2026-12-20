package io.github.cake.visordetexto

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.cake.visordetexto.ui.PantallaInicio
import io.github.cake.visordetexto.ui.etiquetaLogo
import io.github.cake.visordetexto.ui.theme.Apariencia
import io.github.cake.visordetexto.ui.theme.Tema
import io.github.cake.visordetexto.ui.theme.VisorDeTextoTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** K-53: el inicio y "Acerca de" muestran el logo de la apariencia vigente y cambian con el tema. */
@RunWith(AndroidJUnit4::class)
class K53LogoInstrumentadoTest {

    @get:Rule
    val regla = createComposeRule()

    @Test
    fun K53_android_logoDelInicioCambiaConElTema() {
        val tema = mutableStateOf(Tema.CAFE)
        regla.setContent { VisorDeTextoTheme(tema = tema.value) { PantallaInicio(emptyList(), {}, {}, {}) } }
        for ((t, a) in listOf(
            Tema.CAFE to Apariencia.CAFE,
            Tema.CLARO to Apariencia.CLARO,
            Tema.OSCURO to Apariencia.OSCURO,
            Tema.NEGRO to Apariencia.NEGRO,
        )) {
            tema.value = t
            regla.waitForIdle()
            regla.onNodeWithTag(etiquetaLogo(a)).assertIsDisplayed()
        }
    }

    @Test
    fun K53_android_acercaDeMuestraElLogoDelTema() {
        regla.setContent { VisorDeTextoTheme(tema = Tema.NEGRO) { PantallaInicio(emptyList(), {}, {}, {}) } }
        regla.onNodeWithTag("boton_acerca_de").performClick()
        regla.onNodeWithTag("acerca_nombre").assertIsDisplayed()
        regla.onNodeWithTag(etiquetaLogo(Apariencia.NEGRO)).assertIsDisplayed()
    }
}
