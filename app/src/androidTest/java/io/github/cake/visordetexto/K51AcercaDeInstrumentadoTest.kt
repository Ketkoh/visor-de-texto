package io.github.cake.visordetexto

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.cake.visordetexto.ui.PantallaInicio
import io.github.cake.visordetexto.ui.URL_CODIGO_FUENTE
import io.github.cake.visordetexto.ui.theme.Tema
import io.github.cake.visordetexto.ui.theme.VisorDeTextoTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** K-51: "Acerca de" desde el inicio, versión del sistema, visor de licencias, Atrás y "Copiar". */
@RunWith(AndroidJUnit4::class)
class K51AcercaDeInstrumentadoTest {

    @get:Rule
    val regla = createComposeRule()

    private val contexto: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun abrirAcercaDe(tema: Tema = Tema.SISTEMA) {
        regla.setContent { VisorDeTextoTheme(tema = tema) { PantallaInicio(emptyList(), {}, {}, {}) } }
        regla.onNodeWithTag("boton_acerca_de").performClick()
        regla.onNodeWithTag("acerca_nombre").assertIsDisplayed()
    }

    @Test
    fun K51_android_abreDesdeInicioMuestraVersionDelSistemaYVuelveConAtras() {
        abrirAcercaDe()
        val version = contexto.packageManager.getPackageInfo(contexto.packageName, 0).versionName
        regla.onNodeWithText("Versión $version").assertIsDisplayed()
        regla.onNodeWithText("Visor de Texto").assertIsDisplayed()
        Espresso.pressBack()
        regla.waitForIdle()
        regla.onNodeWithTag("boton_abrir_archivo").assertIsDisplayed()
    }

    @Test
    fun K51_android_licenciaDeTercerosMuestraTextoRealYAtrasVuelveAAcercaDe() {
        abrirAcercaDe()
        regla.onNodeWithTag("ver_licencia_Apache-2.0.txt").performScrollTo().performClick()
        regla.waitUntil(5_000) {
            regla.onAllNodesWithTextSubstring("Apache License")
        }
        regla.onNodeWithTag("visor_licencia").assertIsDisplayed()
        Espresso.pressBack()
        regla.waitForIdle()
        regla.onNodeWithTag("acerca_nombre").assertIsDisplayed()
        // El segundo Atrás sale de "Acerca de".
        Espresso.pressBack()
        regla.waitForIdle()
        regla.onNodeWithTag("boton_abrir_archivo").assertIsDisplayed()
    }

    @Test
    fun K51_android_licenciaDeLaAppMuestraAgplYBotonAtrasVuelve() {
        abrirAcercaDe()
        regla.onNodeWithTag("ver_licencia_app").performScrollTo().performClick()
        regla.waitUntil(5_000) { regla.onAllNodesWithTextSubstring("GNU AFFERO GENERAL PUBLIC LICENSE") }
        regla.onNodeWithTag("acerca_atras").performClick()
        regla.onNodeWithTag("acerca_nombre").assertIsDisplayed()
    }

    @Test
    fun K51_android_copiarPoneLaUrlEnElPortapapeles() {
        abrirAcercaDe()
        regla.onNodeWithTag("acerca_copiar").performScrollTo().performClick()
        regla.waitForIdle()
        var copiado: String? = null
        regla.runOnUiThread {
            val gestor = contexto.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            copiado = gestor.primaryClip?.getItemAt(0)?.text?.toString()
        }
        assertEquals(URL_CODIGO_FUENTE, copiado)
    }

    @Test
    fun K51_android_funcionaEnTemaNegro() {
        abrirAcercaDe(Tema.NEGRO)
        regla.onNodeWithTag("ver_licencia_commonmark-BSD-2-Clause.txt").performScrollTo().performClick()
        regla.waitUntil(5_000) { regla.onAllNodesWithTextSubstring("Atlassian Pty Ltd") }
    }
}

private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTextSubstring(texto: String): Boolean =
    onAllNodes(androidx.compose.ui.test.hasText(texto, substring = true)).fetchSemanticsNodes().isNotEmpty()
