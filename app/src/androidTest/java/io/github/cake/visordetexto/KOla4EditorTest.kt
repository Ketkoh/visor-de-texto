package io.github.cake.visordetexto

import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.performTextInput
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.cake.visordetexto.core.ortografia.ErrorOrtografico
import io.github.cake.visordetexto.ui.PantallaEditor
import io.github.cake.visordetexto.ui.theme.VisorDeTextoTheme
import kotlinx.coroutines.flow.MutableSharedFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * K-ola4: PantallaEditor con estado controlado (sin SAF, sin ViewModel, sin corrector real).
 * Cubre el editor de K-24 y el panel de ortografía de K-25.
 */
@RunWith(AndroidJUnit4::class)
class KOla4EditorTest {

    @get:Rule
    val regla = createAndroidComposeRule<ComponentActivity>()

    private var ortografia by mutableStateOf<EstadoOrtografia>(EstadoOrtografia.Inactiva)
    private val reemplazos = MutableSharedFlow<ReemplazoEnEditor>(extraBufferCapacity = 8)
    private var textoDelCallback: String? = null
    private var hayCambios = false
    private var cerrado = 0
    private var aplicada: Pair<Int, String>? = null
    private var ignorada: Int? = null
    private var guardando by mutableStateOf(false)
    private var rechazos = 0

    private fun mostrar(texto: String) {
        regla.setContent {
            VisorDeTextoTheme {
                PantallaEditor(
                    nombre = "notas.txt",
                    avisos = listOf("El archivo mezcla tipos de salto de línea; la copia usará uno solo."),
                    textoInicial = texto,
                    ortografia = ortografia,
                    reemplazos = reemplazos,
                    hayCambios = { hayCambios },
                    alCambiarTexto = { textoDelCallback = it },
                    alGuardarCopia = {},
                    alRevisarOrtografia = {},
                    alAplicarSugerencia = { i, s -> aplicada = i to s },
                    alIgnorar = { ignorada = it },
                    alCerrarOrtografia = { ortografia = EstadoOrtografia.Inactiva },
                    alCerrar = { cerrado++ },
                    guardando = guardando,
                    alReemplazoRechazado = { rechazos++ },
                )
            }
        }
        regla.waitForIdle()
        // El texto se carga tras el primer cuadro: se espera a que desaparezca el aviso de preparación.
        regla.waitUntil(30_000) {
            regla.onAllNodesWithTag("aviso_preparando_editor").fetchSemanticsNodes().isEmpty()
        }
        regla.waitForIdle()
    }

    private fun buscar(v: View): EditText? {
        if (v is EditText) return v
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) buscar(v.getChildAt(i))?.let { return it }
        }
        return null
    }

    private fun editor(): EditText = regla.runOnIdle { buscar(regla.activity.window.decorView)!! }

    private fun atras() {
        regla.runOnUiThread { regla.activity.onBackPressedDispatcher.onBackPressed() }
        regla.waitForIdle()
    }

    // ---- K-24 ----

    @Test
    fun K24_android_barraYFranjaMuestranNombreBotonesYAvisos() {
        mostrar("hola")
        regla.onNodeWithText("Editando: notas.txt").assertIsDisplayed()
        regla.onNodeWithTag("boton_editor_guardar").assertIsDisplayed()
        regla.onNodeWithTag("boton_editor_ortografia").assertIsDisplayed()
        regla.onNodeWithTag("boton_editor_cerrar").assertIsDisplayed()
        regla.onNodeWithText("Se guarda como copia; el original no cambia.").assertIsDisplayed()
        regla.onNodeWithText("El archivo mezcla tipos de salto de línea; la copia usará uno solo.").assertIsDisplayed()
    }

    @Test
    fun K24_android_escribirEnElEditorActualizaElTextoDelCallback() {
        mostrar("hola")
        val ed = editor()
        assertEquals("hola", ed.text.toString())
        regla.runOnUiThread { ed.text.append(" mundo") }
        regla.waitForIdle()
        assertEquals("hola mundo", textoDelCallback)
    }

    @Test
    fun K24_android_atrasConCambiosMuestraElDialogoYSeguirEditandoNoPierdeElTexto() {
        hayCambios = true
        mostrar("texto base")
        val ed = editor()
        regla.runOnUiThread { ed.text.append(" extra") }
        atras()
        regla.onNodeWithText("¿Descartar los cambios?").assertIsDisplayed()
        regla.onNodeWithText("Descartar").assertIsDisplayed()
        assertEquals(0, cerrado)
        regla.onNodeWithText("Seguir editando").performClick()
        regla.waitForIdle()
        regla.onNodeWithText("¿Descartar los cambios?").assertDoesNotExist()
        assertEquals(0, cerrado)
        assertEquals("texto base extra", editor().text.toString())
    }

    @Test
    fun K24_android_descartarCierraElEditor() {
        hayCambios = true
        mostrar("x")
        regla.onNodeWithTag("boton_editor_cerrar").performClick()
        regla.onNodeWithText("¿Descartar los cambios?").assertIsDisplayed()
        regla.onNodeWithTag("boton_descartar").performClick()
        regla.waitForIdle()
        assertEquals(1, cerrado)
    }

    @Test
    fun K24_android_atrasSinCambiosCierraDirecto() {
        hayCambios = false
        mostrar("x")
        atras()
        regla.onNodeWithText("¿Descartar los cambios?").assertDoesNotExist()
        assertEquals(1, cerrado)
    }

    @Test
    fun K24_android_unMebibyteSeCargaEnElEditorYSeInformaElTiempo() {
        val unaLinea = "Linea de prueba con acentos: canción, niño, ñandú. "
        val sb = StringBuilder(1024 * 1024 + 100)
        while (sb.length < 1024 * 1024) sb.append(unaLinea).append('\n')
        sb.setLength(1024 * 1024)
        val grande = sb.toString()
        val inicio = System.nanoTime()
        mostrar(grande)
        val ed = editor()
        val ms = (System.nanoTime() - inicio) / 1_000_000
        Log.i("KOla4", "1 MiB cargado en el EditText en $ms ms (longitud ${ed.text.length})")
        assertEquals(grande.length, ed.text.length)
    }

    // ---- K-25 ----

    private val texto = "El gato come pescdo y mas pescdo"

    private fun erroresDePrueba(): List<ErrorOrtografico> {
        val a = texto.indexOf("pescdo")
        val b = texto.lastIndexOf("pescdo")
        return listOf(
            ErrorOrtografico(a, a + 6, "pescdo", listOf("pescado", "pescada")),
            ErrorOrtografico(b, b + 6, "pescdo", listOf("pescado")),
        )
    }

    @Test
    fun K25_android_aplicarSugerenciaReemplazaSoloEseRangoYConservaElCursor() {
        mostrar(texto)
        val ed = editor()
        val fin = texto.length
        regla.runOnUiThread { ed.setSelection(fin) }
        val a = texto.indexOf("pescdo")
        reemplazos.tryEmit(ReemplazoEnEditor(a, a + 6, "pescado", "pescdo"))
        regla.waitForIdle()
        val esperado = texto.substring(0, a) + "pescado" + texto.substring(a + 6)
        assertEquals(esperado, ed.text.toString())
        assertEquals(esperado, textoDelCallback)
        // El cursor estaba al final y sigue al final (el texto creció un carácter).
        assertEquals(esperado.length, ed.selectionStart)
        // El segundo error no se tocó.
        assertTrue(ed.text.toString().endsWith("mas pescdo"))
    }

    @Test
    fun K25_android_botonDeSugerenciaYIgnorarLlamanALosCallbacks() {
        mostrar(texto)
        regla.runOnIdle { ortografia = EstadoOrtografia.Lista(erroresDePrueba(), completa = true, palabrasRevisadas = 7) }
        regla.waitForIdle()
        regla.onNodeWithTag("sugerencia_0_1").performClick()
        assertEquals(0 to "pescada", aplicada)
        regla.onNodeWithTag("ignorar_1").performClick()
        assertEquals(1, ignorada)
    }

    @Test
    fun K25_android_tocarLaPalabraSeleccionaElRangoEnElEditor() {
        mostrar(texto)
        regla.runOnIdle { ortografia = EstadoOrtografia.Lista(erroresDePrueba(), completa = true, palabrasRevisadas = 7) }
        regla.waitForIdle()
        regla.onNodeWithTag("error_1").performClick()
        regla.waitForIdle()
        val ed = editor()
        val b = texto.lastIndexOf("pescdo")
        assertEquals(b, ed.selectionStart)
        assertEquals(b + 6, ed.selectionEnd)
    }

    @Test
    fun K25_android_panelMuestraElMensajeDeNoDisponible() {
        mostrar(texto)
        regla.runOnIdle { ortografia = EstadoOrtografia.NoDisponible("No hay un corrector ortográfico activo en el sistema.") }
        regla.waitForIdle()
        regla.onNodeWithText("No hay un corrector ortográfico activo en el sistema.").assertIsDisplayed()
    }

    @Test
    fun K25_android_panelMuestraListaVaciaIncompletaYProgreso() {
        mostrar(texto)
        regla.runOnIdle { ortografia = EstadoOrtografia.Lista(emptyList(), completa = true, palabrasRevisadas = 8) }
        regla.waitForIdle()
        regla.onNodeWithText("El corrector del sistema no marcó ninguna de las 8 palabras.").assertIsDisplayed()
        regla.runOnIdle { ortografia = EstadoOrtografia.Lista(emptyList(), completa = false, palabrasRevisadas = 8) }
        regla.waitForIdle()
        regla.onNodeWithText(
            "El corrector del sistema no marcó ninguna de las 8 palabras. La revisión quedó incompleta.",
        ).assertIsDisplayed()
        regla.runOnIdle { ortografia = EstadoOrtografia.Revisando(2, 5) }
        regla.waitForIdle()
        regla.onNodeWithText("Revisando… 2 de 5").assertIsDisplayed()
    }

    @Test
    fun K25_android_panelNoApareceSinRevision() {
        mostrar(texto)
        assertFalse(regla.runOnIdle { ortografia !is EstadoOrtografia.Inactiva })
        regla.onNodeWithTag("panel_ortografia").assertDoesNotExist()
    }

    // ---- Ronda 2 ----

    @Test
    fun K24_android_avisoPreparandoElEditorDesapareceAlTenerElTexto() {
        mostrar("hola")
        regla.onNodeWithTag("aviso_preparando_editor").assertDoesNotExist()
        assertEquals("hola", editor().text.toString())
    }

    @Test
    fun K24_android_guardarCopiaSeDesactivaMientrasSeGuarda() {
        mostrar("hola")
        regla.onNodeWithTag("boton_editor_guardar").assertIsEnabled()
        regla.runOnIdle { guardando = true }
        regla.waitForIdle()
        regla.onNodeWithTag("boton_editor_guardar").assertIsNotEnabled()
    }

    @Test
    fun K24_android_editorTieneHintYDescripcionAccesible() {
        mostrar("hola")
        val ed = editor()
        assertEquals("Texto del archivo", ed.contentDescription.toString())
        assertTrue(ed.hint.toString().isNotBlank())
    }

    @Test
    fun K25_android_reemplazoConTextoDistintoNoCambiaNadaYAvisa() {
        mostrar(texto)
        val a = texto.indexOf("pescdo")
        reemplazos.tryEmit(ReemplazoEnEditor(a, a + 6, "pescado", "otra cosa"))
        regla.waitForIdle()
        assertEquals(texto, editor().text.toString())
        assertEquals(1, rechazos)
    }

    @Test
    fun K25_android_atrasConElPanelAbiertoCierraPrimeroElPanel() {
        hayCambios = true
        mostrar(texto)
        regla.runOnIdle { ortografia = EstadoOrtografia.Lista(emptyList(), completa = true, palabrasRevisadas = 3) }
        regla.waitForIdle()
        regla.onNodeWithTag("panel_ortografia").assertIsDisplayed()
        atras()
        regla.onNodeWithTag("panel_ortografia").assertDoesNotExist()
        regla.onNodeWithText("¿Descartar los cambios?").assertDoesNotExist()
        assertEquals(0, cerrado)
    }

    @Test
    fun K25_android_progresoInicialDiceQueSePreparaLaRevision() {
        mostrar(texto)
        regla.runOnIdle { ortografia = EstadoOrtografia.Revisando(0, 0) }
        regla.waitForIdle()
        regla.onNodeWithText("Preparando la revisión…").assertIsDisplayed()
    }

    @Test
    fun K25_android_botonesDelPanelTienenDescripcionConLaPalabra() {
        mostrar(texto)
        regla.runOnIdle { ortografia = EstadoOrtografia.Lista(erroresDePrueba(), completa = true, palabrasRevisadas = 7) }
        regla.waitForIdle()
        // Los dos errores de prueba ofrecen "pescado": hay dos botones con esa descripción.
        regla.onAllNodesWithContentDescription("Reemplazar pescdo por pescado", useUnmergedTree = true).assertCountEquals(2)
        regla.onAllNodesWithContentDescription("Ignorar pescdo", useUnmergedTree = true).assertCountEquals(2)
    }

    @Test
    fun K24_android_visorConservaSuEstadoAlAbrirYCerrarElEditor() {
        var editando by mutableStateOf(false)
        regla.setContent {
            VisorDeTextoTheme {
                ConmutadorEditorVisor(
                    editando = editando,
                    editor = { Text("EDITOR", modifier = Modifier.testTag("editor_falso")) },
                    visor = {
                        PantallaVisor(
                            estado = EstadoVisor(sesionId = 1, indexadoCompleto = true, totalLineas = 0L),
                            onAbrir = {},
                            resolverSalto = { ResultadoSalto.Mensaje("") },
                            obtenerLinea = { _, _ -> null },
                            lineaEnCache = { _, _ -> null },
                            prepararSalto = { _, _ -> },
                        )
                    },
                )
            }
        }
        regla.waitForIdle()
        // K-ola5: "Ir a línea" vive en el panel de Buscar; abrir el panel también es estado del visor
        // que debe conservarse al volver del editor.
        regla.onNodeWithContentDescription("Buscar en el archivo").performClick()
        regla.waitForIdle()
        regla.onNodeWithTag("campo_ir_a_linea").performTextInput("123")
        regla.onNodeWithTag("campo_ir_a_linea").assertTextContains("123")
        regla.runOnIdle { editando = true }
        regla.waitForIdle()
        regla.onNodeWithTag("editor_falso").assertIsDisplayed()
        regla.runOnIdle { editando = false }
        regla.waitForIdle()
        regla.onNodeWithTag("campo_ir_a_linea").assertTextContains("123")
    }
}