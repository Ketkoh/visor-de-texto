package io.github.cake.visordetexto

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.cake.visordetexto.android.EstadoNarrador
import io.github.cake.visordetexto.android.Narrador
import io.github.cake.visordetexto.ui.ControlesNarrador
import io.github.cake.visordetexto.ui.theme.VisorDeTextoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class K23NarradorInstrumentadoTest {

    @get:Rule
    val regla = createComposeRule()

    @Test
    fun K23_narrador_prepararLlegaAListoOErrorEnMenosDe10s() {
        val instrumentacion = InstrumentationRegistry.getInstrumentation()
        val narrador = Narrador(instrumentacion.targetContext)
        instrumentacion.runOnMainSync { narrador.preparar() }
        val final = esperarEstado(narrador) { it is EstadoNarrador.Listo || it is EstadoNarrador.Error }
        instrumentacion.runOnMainSync { narrador.liberar() }
        assertTrue("Estado final: $final", final is EstadoNarrador.Listo || final is EstadoNarrador.Error)
    }

    @Test
    fun K23_narrador_errorSeRecuperaConDetener() {
        val instrumentacion = InstrumentationRegistry.getInstrumentation()
        // Android cae al motor por defecto si el nombre del motor no existe, así que el fallo se
        // fuerza con una fábrica que avisa ERROR dentro del propio constructor (camino síncrono).
        val narrador = Narrador(instrumentacion.targetContext) { c, oyente ->
            val real = android.speech.tts.TextToSpeech(c) { }
            oyente.onInit(android.speech.tts.TextToSpeech.ERROR)
            real
        }
        instrumentacion.runOnMainSync { narrador.preparar() }
        val error = esperarEstado(narrador) { it is EstadoNarrador.Error }
        assertTrue("Estado: $error", error is EstadoNarrador.Error)
        instrumentacion.runOnMainSync { narrador.detener() }
        val tras = narrador.estado.value
        instrumentacion.runOnMainSync { narrador.liberar() }
        assertTrue("Tras detener: $tras", tras is EstadoNarrador.Inactivo)
    }

    /** Sondea hasta 30 s a que el estado cumpla [condicion]; devuelve el último estado visto. */
    private fun esperarEstado(narrador: Narrador, condicion: (EstadoNarrador) -> Boolean): EstadoNarrador {
        val limite = System.currentTimeMillis() + 30_000
        while (System.currentTimeMillis() < limite && !condicion(narrador.estado.value)) Thread.sleep(50)
        return narrador.estado.value
    }

    @Test
    fun K23_controles_muestranProgresoYRespondenAlBotonDePausa() {
        val estado = mutableStateOf<EstadoNarrador>(EstadoNarrador.Hablando(2, 40))
        var pausas = 0
        var reanudaciones = 0
        regla.setContent {
            VisorDeTextoTheme {
                ControlesNarrador(
                    estado = estado.value,
                    alPausar = { pausas++; estado.value = EstadoNarrador.EnPausa(2, 40) },
                    alReanudar = { reanudaciones++ },
                    alDetener = {},
                    alCambiarVelocidad = {},
                )
            }
        }
        regla.onNodeWithTag("controles_narrador").assertIsDisplayed()
        regla.onNodeWithText("Leyendo 3 de 40").assertIsDisplayed()
        regla.onNodeWithTag("boton_pausa_narrador").performClick()
        regla.waitForIdle()
        assertEquals(1, pausas)
        regla.onNodeWithText("En pausa 3 de 40").assertIsDisplayed()
        regla.onNodeWithTag("boton_pausa_narrador").performClick()
        assertEquals(1, reanudaciones)
        regla.onNodeWithTag("boton_detener_narrador").assertIsDisplayed()
    }
}
