package io.github.cake.visordetexto

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.cake.visordetexto.core.AjustesLectura
import io.github.cake.visordetexto.core.documento.*
import io.github.cake.visordetexto.ui.VistaBloques
import io.github.cake.visordetexto.ui.theme.VisorDeTextoTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class K44VistaBloquesInstrumentadoTest {

    @get:Rule
    val regla = createComposeRule()

    private fun t(s: String, n: Boolean = false, e: String? = null) = Tramo(s, negrita = n, enlace = e)

    private fun documento() = Documento(
        metadatos = Metadatos(FormatoDocumento.DOCX),
        bloques = listOf(
            Encabezado(1, listOf(t("Título K44"))),
            Parrafo(listOf(t("Texto "), t("fuerte", n = true), t(" y "), t("enlace", e = "https://ejemplo.org"))),
            Lista(false, listOf(
                ElementoLista(listOf(Parrafo(listOf(t("elemento uno"))), Lista(true, listOf(ElementoLista(listOf(Parrafo(listOf(t("anidado dos"))))))))),
            )),
            Tabla(
                listOf(
                    listOf(Celda(listOf(t("Cab A"))), Celda(listOf(t("Cab B")))),
                    listOf(Celda(listOf(t("celda uno"))), Celda(listOf(t("celda dos")))),
                ),
                primeraFilaEsEncabezado = true,
            ),
            BloqueCodigo("val x = 1\nval y = 2", "kotlin"),
            Imagen("x"),
            Separador,
            Parrafo(listOf(t("párrafo final"))),
        ),
        avisos = emptyList(),
    )

    private fun mostrarYComprobar(vararg textos: String) {
        regla.setContent {
            VisorDeTextoTheme { VistaBloques(documento(), AjustesLectura()) }
        }
        for (texto in textos) {
            regla.onNodeWithTag("vista_bloques").performScrollToNode(hasText(texto, substring = true))
            regla.onNodeWithText(texto, substring = true).assertExists()
        }
    }

    @Test
    fun K44_vistaBloques_muestraEncabezadoYParrafo() = mostrarYComprobar("Título K44", "Texto ")

    @Test
    fun K44_vistaBloques_muestraTextoDeLista() = mostrarYComprobar("elemento uno", "anidado dos")

    @Test
    fun K44_vistaBloques_muestraTextoDeCelda() = mostrarYComprobar("Cab A", "celda dos")

    @Test
    fun K44_vistaBloques_muestraCodigoImagenYFinal() = mostrarYComprobar("val x = 1", "[Imagen: x]", "párrafo final")
}
