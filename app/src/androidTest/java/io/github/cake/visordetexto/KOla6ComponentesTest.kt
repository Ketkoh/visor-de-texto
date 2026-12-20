package io.github.cake.visordetexto

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.zip.EntradaZip
import io.github.cake.visordetexto.ui.ContenidoHerramientas
import io.github.cake.visordetexto.ui.DialogoEnlace
import io.github.cake.visordetexto.ui.ExploradorZip
import io.github.cake.visordetexto.ui.Herramienta
import io.github.cake.visordetexto.ui.MOTIVO_SOLO_ZIP
import io.github.cake.visordetexto.ui.ModoHtml
import io.github.cake.visordetexto.ui.OrdenZip
import io.github.cake.visordetexto.ui.RutaVista
import io.github.cake.visordetexto.ui.SelectorVistaHtml
import io.github.cake.visordetexto.ui.TextosAyuda
import io.github.cake.visordetexto.ui.estadoHerramientas
import io.github.cake.visordetexto.ui.theme.VisorDeTextoTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** K-ola6: piezas de la interfaz con estado controlado (sin ViewModels). */
@RunWith(AndroidJUnit4::class)
class KOla6ComponentesTest {

    @get:Rule
    val regla = createComposeRule()

    private fun entrada(posicion: Int, nombre: String) = EntradaZip(
        posicion = posicion, nombre = nombre, ocurrencia = 0, carpeta = nombre.endsWith("/"),
        sinComprimir = 2048, comprimido = 1024, fecha = "2024-01-02 03:04", cifrado = false, metodo = 8,
        observaciones = emptyList(), offsetLocal = 0, crc32 = 0, utf8 = true,
    )

    @Test
    fun KOla6_android_guardarCopiaNoDisponibleFueraDelZipConSuMotivo() {
        val elegidas = mutableListOf<Herramienta>()
        var desdeZip by mutableStateOf(false)
        regla.setContent {
            VisorDeTextoTheme {
                ContenidoHerramientas(
                    estados = estadoHerramientas(RutaVista.BLOQUES, FormatoDocumento.DOCX, false, null, desdeZip),
                    alElegir = { elegidas += it },
                )
            }
        }
        regla.onNodeWithTag("herramienta_guardar_copia_zip")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Guardar copia del archivo, no disponible")))
            .performClick()
        regla.onNodeWithText(MOTIVO_SOLO_ZIP).assertIsDisplayed()
        assertEquals(emptyList<Herramienta>(), elegidas)
        regla.onNodeWithContentDescription("Información sobre Guardar copia del archivo").performClick()
        regla.onNodeWithText(TextosAyuda.GUARDAR_COPIA_ZIP.corto).assertIsDisplayed()
        regla.onNodeWithText("Cerrar").performClick()

        desdeZip = true
        regla.waitForIdle()
        regla.onNodeWithTag("herramienta_guardar_copia_zip").performClick()
        assertEquals(listOf(Herramienta.GUARDAR_COPIA_ZIP), elegidas)
    }

    @Test
    fun KOla6_android_pulsacionLargaOfreceGuardarCopiaYTocarAbre() {
        val abiertas = mutableListOf<String>()
        val copias = mutableListOf<String>()
        val entradas = listOf(entrada(0, "docs/informe.txt"), entrada(1, "docs/otro.txt"))
        regla.setContent {
            VisorDeTextoTheme {
                ExploradorZip(
                    nombreZip = "datos.zip", ruta = "docs",
                    indice = IndiceExplorador.Listo(entradas, 2, emptyList()),
                    filtroVisible = false, filtro = "", alCambiarFiltro = {}, alCerrarFiltro = {},
                    orden = OrdenZip.NOMBRE, alCambiarOrden = {}, alIrA = {},
                    alAbrir = { abiertas += it.nombre }, alGuardarCopia = { copias += it.nombre }, alVerComoTabla = {},
                )
            }
        }
        regla.onNodeWithContentDescription("Archivo informe.txt, 2,0 KiB").assertIsDisplayed()
        regla.onNodeWithContentDescription("Carpeta actual: docs").assertIsDisplayed()
        regla.onNodeWithContentDescription("Ir a la raíz de datos.zip").assertIsDisplayed()
        regla.onNodeWithText("Raíz").assertIsDisplayed()
        regla.onNodeWithTag("archivo_informe.txt").performTouchInput { longClick() }
        regla.onNodeWithTag("menu_guardar_copia").performClick()
        assertEquals(listOf("docs/informe.txt"), copias)
        regla.onNodeWithTag("archivo_otro.txt").performClick()
        assertEquals(listOf("docs/otro.txt"), abiertas)
    }

    @Test
    fun KOla6_android_selectorTextoPaginaCambiaDeModo() {
        var modo by mutableStateOf(ModoHtml.TEXTO)
        regla.setContent { VisorDeTextoTheme { SelectorVistaHtml(modo = modo, alCambiar = { modo = it }) } }
        regla.onNodeWithText("Texto").assertIsDisplayed()
        regla.onNodeWithTag("modo_pagina").performClick()
        assertEquals(ModoHtml.PAGINA, modo)
        regla.onNodeWithTag("modo_texto").performClick()
        assertEquals(ModoHtml.TEXTO, modo)
    }

    @Test
    fun KOla6_android_dialogoDeEnlaceSegunElEsquema() {
        var url by mutableStateOf("mailto:alguien@ejemplo.org")
        val acciones = mutableListOf<String>()
        regla.setContent {
            VisorDeTextoTheme {
                DialogoEnlace(url = url, alCopiar = { acciones += "copiar" }, alAbrir = { acciones += "abrir" }, alCancelar = { acciones += "cancelar" })
            }
        }
        regla.onNodeWithText("Abrir en la app de correo").assertIsDisplayed().performClick()
        regla.onNodeWithText("mailto:alguien@ejemplo.org").assertIsDisplayed()
        url = "javascript:alert(1)"
        regla.waitForIdle()
        assertEquals(0, regla.onAllNodesWithTag("abrir_enlace").fetchSemanticsNodes().size)
        regla.onNodeWithTag("copiar_enlace").performClick()
        regla.onNodeWithText("Cancelar").performClick()
        assertEquals(listOf("abrir", "copiar", "cancelar"), acciones)
    }
}
