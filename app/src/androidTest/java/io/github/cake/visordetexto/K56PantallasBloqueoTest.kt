package io.github.cake.visordetexto

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.cake.visordetexto.android.DisponibilidadHuella
import io.github.cake.visordetexto.core.bloqueo.EstadoBloqueo
import io.github.cake.visordetexto.core.bloqueo.MetodoAcceso
import io.github.cake.visordetexto.core.bloqueo.RegistroAcceso
import io.github.cake.visordetexto.ui.AccionesBloqueo
import io.github.cake.visordetexto.ui.PantallaBloqueo
import io.github.cake.visordetexto.ui.SeccionBloqueo
import io.github.cake.visordetexto.ui.TEXTO_OLVIDE_PIN
import io.github.cake.visordetexto.ui.TEXTO_REGISTRO_VACIO
import io.github.cake.visordetexto.ui.textoRegistro
import io.github.cake.visordetexto.ui.theme.VisorDeTextoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * K-56 (A5): pantalla de bloqueo y sección de Ajustes con estado controlado (sin base real ni reloj de 60 s).
 * El teclado es el propio de la app: ninguna prueba abre el teclado del sistema.
 */
@RunWith(AndroidJUnit4::class)
class K56PantallasBloqueoTest {

    @get:Rule
    val regla = createComposeRule()

    private fun teclear(pin: String) {
        for (d in pin) regla.onNodeWithTag("tecla_$d").performClick()
    }

    private fun entrar() = regla.onNodeWithTag("tecla_entrar").performClick()

    // ---------------- pantalla de bloqueo ----------------

    @Test
    fun K56_android_bloqueoMuestraLogoTecladoYElTextoDeOlvidePin() {
        regla.setContent {
            VisorDeTextoTheme {
                PantallaBloqueo(mensaje = null, esperaHastaMs = 0L, verificando = false, huellaDisponible = false, alConfirmar = {}, alHuella = {})
            }
        }
        regla.onNodeWithTag("pantalla_bloqueo").assertExists()
        regla.onNodeWithText("Visor de Texto").assertExists()
        for (d in '0'..'9') regla.onNodeWithTag("tecla_$d").assertExists()
        regla.onNodeWithTag("tecla_borrar").assertExists()
        regla.onNodeWithTag("tecla_entrar").assertExists()
        regla.onNodeWithTag("bloqueo_olvide").assertTextEquals(TEXTO_OLVIDE_PIN)
        // Sin huella activada no hay botón de huella.
        assertEquals(0, regla.onAllNodesWithTag("boton_huella").fetchSemanticsNodes().size)
    }

    @Test
    fun K56_android_bloqueoEntregaElPinEscritoYBorraLosPuntos() {
        val recibidos = ArrayList<String>()
        regla.setContent {
            VisorDeTextoTheme {
                PantallaBloqueo(mensaje = null, esperaHastaMs = 0L, verificando = false, huellaDisponible = false, alConfirmar = { recibidos.add(it) }, alHuella = {})
            }
        }
        // Menos de 4 dígitos: Entrar no hace nada.
        teclear("25")
        entrar()
        assertTrue(recibidos.isEmpty())
        regla.onNodeWithTag("puntos_pin").assertExists()
        teclear("80")
        entrar()
        assertEquals(listOf("2580"), recibidos)
        // Tras confirmar, la pantalla olvida lo escrito: otro Entrar inmediato no repite el PIN.
        entrar()
        assertEquals(1, recibidos.size)
    }

    @Test
    fun K56_android_bloqueoNoPasaDeOchoDigitosYBorrarQuitaElUltimo() {
        val recibidos = ArrayList<String>()
        regla.setContent {
            VisorDeTextoTheme {
                PantallaBloqueo(mensaje = null, esperaHastaMs = 0L, verificando = false, huellaDisponible = false, alConfirmar = { recibidos.add(it) }, alHuella = {})
            }
        }
        teclear("123456789")
        regla.onNodeWithTag("tecla_borrar").performClick()
        regla.onNodeWithTag("tecla_borrar").performClick()
        teclear("0")
        entrar()
        assertEquals(listOf("1234560"), recibidos)
    }

    @Test
    fun K56_android_bloqueoMuestraElMensajeDePinIncorrecto() {
        regla.setContent {
            VisorDeTextoTheme {
                PantallaBloqueo(mensaje = "PIN incorrecto. Te quedan 4 intentos antes de una espera.", esperaHastaMs = 0L, verificando = false, huellaDisponible = false, alConfirmar = {}, alHuella = {})
            }
        }
        regla.onNodeWithTag("bloqueo_mensaje").assertTextContains("PIN incorrecto", substring = true)
    }

    @Test
    fun K56_android_bloqueoEnEsperaMuestraCuentaRegresivaYDeshabilitaElTeclado() {
        var ahora by mutableStateOf(1_000L)
        // Reloj de la prueba manual: la cuenta regresiva avanza solo cuando la prueba lo pide.
        regla.mainClock.autoAdvance = false
        regla.setContent {
            VisorDeTextoTheme {
                PantallaBloqueo(
                    mensaje = null,
                    esperaHastaMs = 31_000L,
                    verificando = false,
                    huellaDisponible = false,
                    alConfirmar = {},
                    alHuella = {},
                    ahora = { ahora },
                )
            }
        }
        regla.mainClock.advanceTimeBy(300)
        regla.onNodeWithTag("bloqueo_mensaje").assertTextContains("0:30", substring = true)
        regla.onNodeWithTag("tecla_1").assertIsNotEnabled()
        regla.onNodeWithTag("tecla_entrar").assertIsNotEnabled()
        // Pasa el tiempo: el reloj inyectado avanza y la espera termina.
        ahora = 31_500L
        regla.mainClock.advanceTimeBy(600)
        assertEquals(0, regla.onAllNodesWithTag("bloqueo_mensaje").fetchSemanticsNodes().size)
        regla.onNodeWithTag("tecla_1").assertIsEnabled()
    }

    @Test
    fun K56_android_bloqueoMuestraElBotonDeHuellaSoloSiEstaDisponible() {
        var huella = 0
        regla.setContent {
            VisorDeTextoTheme {
                PantallaBloqueo(mensaje = null, esperaHastaMs = 0L, verificando = false, huellaDisponible = true, alConfirmar = {}, alHuella = { huella++ })
            }
        }
        regla.onNodeWithTag("boton_huella").performScrollTo().performClick()
        assertEquals(1, huella)
    }

    // ---------------- sección de Ajustes ----------------

    /** Acciones de mentira: recuerdan lo pedido y responden de inmediato. */
    private class AccionesFalsas : AccionesBloqueo {
        var activado: Pair<String, String>? = null
        var cambiado: Triple<String, String, String>? = null
        var desactivadoCon: String? = null
        var huella: Boolean? = null
        var registros: List<RegistroAcceso> = emptyList()
        var registroBorrado = false
        var pinRegistro: String? = null
        var respuesta: String? = null

        override fun activar(pin: String, repetido: String, alTerminar: (String?) -> Unit) {
            activado = pin to repetido
            alTerminar(respuesta)
        }

        override fun cambiarPin(actual: String, nuevo: String, repetido: String, alTerminar: (String?) -> Unit) {
            cambiado = Triple(actual, nuevo, repetido)
            alTerminar(respuesta)
        }

        override fun desactivar(pin: String, alTerminar: (String?) -> Unit) {
            desactivadoCon = pin
            alTerminar(respuesta)
        }

        override fun usarHuella(activa: Boolean, alTerminar: (String?) -> Unit) {
            huella = activa
            alTerminar(null)
        }

        override fun cargarRegistro(alTerminar: (List<RegistroAcceso>) -> Unit) = alTerminar(registros)

        override fun borrarRegistro(pin: String, alTerminar: (String?) -> Unit) {
            pinRegistro = pin
            registroBorrado = true
            registros = emptyList()
            alTerminar(null)
        }
    }

    private fun montarSeccion(acciones: AccionesFalsas, estado: EstadoBloqueo, disponibilidad: DisponibilidadHuella) {
        regla.setContent {
            VisorDeTextoTheme {
                var actual by remember { mutableStateOf(estado) }
                val envuelta = object : AccionesBloqueo by acciones {
                    override fun activar(pin: String, repetido: String, alTerminar: (String?) -> Unit) =
                        acciones.activar(pin, repetido) { r -> if (r == null) actual = actual.copy(activado = true); alTerminar(r) }

                    override fun desactivar(pin: String, alTerminar: (String?) -> Unit) =
                        acciones.desactivar(pin) { r -> if (r == null) actual = EstadoBloqueo.APAGADO; alTerminar(r) }
                }
                SeccionBloqueo(estado = actual, disponibilidadHuella = disponibilidad, acciones = envuelta)
            }
        }
    }

    @Test
    fun K56_android_ajustesApagadoPorDefectoSinOpcionesDeBloqueoActivo() {
        montarSeccion(AccionesFalsas(), EstadoBloqueo.APAGADO, DisponibilidadHuella.DISPONIBLE)
        regla.onNodeWithText("Bloqueo de la app").assertExists()
        regla.onNodeWithTag("interruptor_bloqueo").assertExists()
        for (etiqueta in listOf("boton_cambiar_pin", "interruptor_huella", "boton_ver_registro", "boton_desactivar_bloqueo")) {
            assertEquals(etiqueta, 0, regla.onAllNodesWithTag(etiqueta).fetchSemanticsNodes().size)
        }
        regla.onNodeWithTag("limites_bloqueo").assertTextContains("reducción de riesgo", substring = true)
    }

    @Test
    fun K56_android_activarPideElPinDosVecesYSoloLlamaSiCoinciden() {
        val acciones = AccionesFalsas()
        montarSeccion(acciones, EstadoBloqueo.APAGADO, DisponibilidadHuella.SIN_HUELLA_REGISTRADA)
        regla.onNodeWithTag("interruptor_bloqueo").performClick()
        regla.onNodeWithTag("dialogo_activar").assertExists()
        regla.onNodeWithTag("paso_pin").assertTextContains("Crea un PIN", substring = true)

        // Un PIN trivial se rechaza de inmediato y no avanza.
        teclear("1234")
        entrar()
        regla.onNodeWithTag("error_pin").assertTextContains("secuencia", substring = true)
        teclear("5555")
        entrar()
        regla.onNodeWithTag("error_pin").assertTextContains("iguales", substring = true)

        // Dos PIN distintos: reinicia y no llama a activar.
        teclear("2580")
        entrar()
        regla.onNodeWithTag("paso_pin").assertTextContains("Repite el PIN", substring = true)
        teclear("2581")
        entrar()
        regla.onNodeWithTag("error_pin").assertTextContains("no coinciden", substring = true)
        assertEquals(null, acciones.activado)
        regla.onNodeWithTag("paso_pin").assertTextContains("Crea un PIN", substring = true)

        // Coinciden: se activa y el cuadro se cierra (sin ofrecer huella: no hay huella registrada).
        teclear("2580")
        entrar()
        teclear("2580")
        entrar()
        regla.waitForIdle()
        assertEquals("2580" to "2580", acciones.activado)
        assertEquals(0, regla.onAllNodesWithTag("dialogo_activar").fetchSemanticsNodes().size)
        regla.onNodeWithTag("boton_cambiar_pin").assertExists()
        regla.onNodeWithTag("motivo_huella").assertTextContains("No hay ninguna huella registrada", substring = true)
    }

    @Test
    fun K56_android_trasActivarSeOfreceLaHuellaSiElTelefonoLaPermite() {
        val acciones = AccionesFalsas()
        montarSeccion(acciones, EstadoBloqueo.APAGADO, DisponibilidadHuella.DISPONIBLE)
        regla.onNodeWithTag("interruptor_bloqueo").performClick()
        teclear("2580"); entrar()
        teclear("2580"); entrar()
        regla.onNodeWithTag("aceptar_huella").assertExists()
        regla.onNodeWithTag("aceptar_huella").performClick()
        regla.waitForIdle()
        assertEquals(true, acciones.huella)
    }

    @Test
    fun K56_android_conBloqueoActivoMuestraLasCuatroOpcionesYHuellaDeshabilitadaConMotivo() {
        montarSeccion(AccionesFalsas(), EstadoBloqueo(activado = true), DisponibilidadHuella.SIN_HUELLA_REGISTRADA)
        regla.onNodeWithTag("boton_cambiar_pin").assertExists()
        regla.onNodeWithTag("boton_ver_registro").assertExists()
        regla.onNodeWithTag("boton_desactivar_bloqueo").assertExists()
        regla.onNodeWithTag("interruptor_huella").assertIsNotEnabled()
        regla.onNodeWithTag("motivo_huella").assertTextContains("No hay ninguna huella registrada", substring = true)
    }

    @Test
    fun K56_android_huellaNoApareceEnAndroidSieteYOcho() {
        montarSeccion(AccionesFalsas(), EstadoBloqueo(activado = true), DisponibilidadHuella.NO_SOPORTADA)
        regla.onNodeWithTag("boton_cambiar_pin").assertExists()
        assertEquals(0, regla.onAllNodesWithTag("interruptor_huella").fetchSemanticsNodes().size)
        assertEquals(0, regla.onAllNodesWithTag("motivo_huella").fetchSemanticsNodes().size)
    }

    @Test
    fun K56_android_huellaDisponibleSePuedeEncenderDesdeAjustes() {
        val acciones = AccionesFalsas()
        montarSeccion(acciones, EstadoBloqueo(activado = true), DisponibilidadHuella.DISPONIBLE)
        regla.onNodeWithTag("interruptor_huella").assertIsEnabled().performClick()
        assertEquals(true, acciones.huella)
    }

    @Test
    fun K56_android_cambiarPinPideElActualYElNuevoDosVeces() {
        val acciones = AccionesFalsas()
        montarSeccion(acciones, EstadoBloqueo(activado = true), DisponibilidadHuella.NO_SOPORTADA)
        regla.onNodeWithTag("boton_cambiar_pin").performClick()
        regla.onNodeWithTag("paso_pin").assertTextContains("PIN actual", substring = true)
        teclear("2580"); entrar()
        regla.onNodeWithTag("paso_pin").assertTextContains("PIN nuevo", substring = true)
        teclear("1357"); entrar()
        regla.onNodeWithTag("paso_pin").assertTextContains("Repite el PIN nuevo", substring = true)
        teclear("1357"); entrar()
        regla.waitForIdle()
        assertEquals(Triple("2580", "1357", "1357"), acciones.cambiado)
        assertEquals(0, regla.onAllNodesWithTag("dialogo_cambiar").fetchSemanticsNodes().size)
    }

    @Test
    fun K56_android_unPinActualEquivocadoMuestraElErrorYVuelveAEmpezar() {
        val acciones = AccionesFalsas().apply { respuesta = "El PIN no es correcto." }
        montarSeccion(acciones, EstadoBloqueo(activado = true), DisponibilidadHuella.NO_SOPORTADA)
        regla.onNodeWithTag("boton_cambiar_pin").performClick()
        teclear("0001"); entrar()
        teclear("1357"); entrar()
        teclear("1357"); entrar()
        regla.waitForIdle()
        regla.onNodeWithTag("error_pin").assertTextContains("no es correcto", substring = true)
        regla.onNodeWithTag("paso_pin").assertTextContains("PIN actual", substring = true)
    }

    @Test
    fun K56_android_desactivarPideElPinYApagaElBloqueo() {
        val acciones = AccionesFalsas()
        montarSeccion(acciones, EstadoBloqueo(activado = true), DisponibilidadHuella.NO_SOPORTADA)
        regla.onNodeWithTag("boton_desactivar_bloqueo").performClick()
        regla.onNodeWithTag("dialogo_desactivar").assertExists()
        regla.onNodeWithText("Se borrarán el PIN y el registro de accesos.").assertExists()
        teclear("2580"); entrar()
        regla.waitForIdle()
        assertEquals("2580", acciones.desactivadoCon)
        assertEquals(0, regla.onAllNodesWithTag("boton_cambiar_pin").fetchSemanticsNodes().size)
        regla.onNodeWithTag("interruptor_bloqueo").assertExists()
    }

    @Test
    fun K56_android_registroListaLosAccesosYSePuedeBorrar() {
        val acciones = AccionesFalsas().apply {
            registros = listOf(
                RegistroAcceso(1_797_761_730_000L, MetodoAcceso.PIN, true),
                RegistroAcceso(1_797_761_700_000L, MetodoAcceso.HUELLA, false),
            )
        }
        montarSeccion(acciones, EstadoBloqueo(activado = true), DisponibilidadHuella.NO_SOPORTADA)
        regla.onNodeWithTag("boton_ver_registro").performClick()
        regla.onNodeWithTag("registro_lista").assertExists()
        regla.onNodeWithText(textoRegistro(acciones.registros[0])).assertExists()
        regla.onNodeWithText(textoRegistro(acciones.registros[1])).assertExists()
        regla.onNodeWithTag("boton_borrar_registro").performClick()
        // Borrar el registro pide el PIN, como desactivar.
        regla.onNodeWithTag("dialogo_borrar_registro").assertExists()
        assertTrue(!acciones.registroBorrado)
        teclear("2580"); entrar()
        regla.waitForIdle()
        assertEquals("2580", acciones.pinRegistro)
        assertTrue(acciones.registroBorrado)
        regla.onNodeWithTag("registro_vacio").assertTextEquals(TEXTO_REGISTRO_VACIO)
        regla.onNodeWithTag("boton_borrar_registro").assertIsNotEnabled()
    }
}
