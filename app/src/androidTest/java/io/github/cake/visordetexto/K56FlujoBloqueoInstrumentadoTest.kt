package io.github.cake.visordetexto

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.WindowManager
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.activity.compose.setContent
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.cake.visordetexto.android.BaseBloqueo
import io.github.cake.visordetexto.android.DisponibilidadHuella
import io.github.cake.visordetexto.android.RelojSistema
import io.github.cake.visordetexto.core.MENSAJE_FILE_RECHAZADO
import io.github.cake.visordetexto.core.bloqueo.ControladorBloqueo
import io.github.cake.visordetexto.core.bloqueo.GuardiaSesion
import io.github.cake.visordetexto.ui.SeccionBloqueo
import io.github.cake.visordetexto.ui.theme.VisorDeTextoTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * K-56 (A4, A5, A6, A9): la app completa (MainActivity) con el bloqueo apagado y activado, y la sección de Ajustes
 * con el ViewModel real. El umbral de 60 s se baja a 0 para no esperar un minuto real; el PIN de prueba se guarda con
 * pocas iteraciones (cada hash lleva las suyas). Al terminar se borran la base y la marca: no queda bloqueo activo.
 */
@RunWith(AndroidJUnit4::class)
class K56FlujoBloqueoInstrumentadoTest {

    @get:Rule
    val regla = createEmptyComposeRule()

    private val contexto: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private var escenario: ActivityScenario<MainActivity>? = null
    private val pin = "2580"

    @Before
    fun preparar() {
        limpiarTodo()
    }

    @After
    fun terminar() {
        escenario?.close()
        BloqueoViewModel.umbralMs = GuardiaSesion.UMBRAL_POR_DEFECTO_MS
        limpiarTodo()
    }

    private fun limpiarTodo() {
        BloqueoViewModel.borrarMarca(contexto)
        contexto.deleteDatabase(BaseBloqueo.NOMBRE_ARCHIVO)
    }

    /** Deja el bloqueo activado con [pin], como si el usuario lo hubiera creado en Ajustes. */
    private fun activarBloqueo() {
        val base = BaseBloqueo(contexto)
        try {
            assertEquals(io.github.cake.visordetexto.core.bloqueo.ResultadoOperacion.Hecho, ControladorBloqueo(base, RelojSistema, 50).activar(pin, pin))
        } finally {
            base.close()
        }
        BloqueoViewModel.fijarMarca(contexto, true)
    }

    private fun lanzar(intent: Intent? = null) {
        escenario = if (intent == null) ActivityScenario.launch(MainActivity::class.java) else ActivityScenario.launch(intent)
    }

    private fun hayNodo(etiqueta: String) = regla.onAllNodesWithTag(etiqueta).fetchSemanticsNodes().isNotEmpty()

    private fun esperar(ms: Long = 20_000, condicion: () -> Boolean) = regla.waitUntil(ms, condicion)

    private fun teclear(codigo: String) {
        for (d in codigo) regla.onNodeWithTag("tecla_$d").performClick()
        regla.onNodeWithTag("tecla_entrar").performClick()
    }

    private fun conSeguro(): Boolean {
        var seguro = false
        escenario!!.onActivity { seguro = (it.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0 }
        return seguro
    }

    // ---------------- A4: apagado por defecto ----------------

    @Test
    fun K56_android_instalacionLimpiaNoMuestraPantallaDeBloqueoNiVentanaSegura() {
        lanzar()
        esperar { regla.onAllNodesWithText("Abrir archivo").fetchSemanticsNodes().isNotEmpty() }
        assertFalse(hayNodo("pantalla_bloqueo"))
        assertFalse("sin bloqueo no debe haber FLAG_SECURE", conSeguro())
        // Arrancar sin bloqueo no crea ni la base ni la marca: la instalación limpia queda exactamente como antes.
        assertFalse(contexto.getDatabasePath(BaseBloqueo.NOMBRE_ARCHIVO).exists())
        assertFalse(contexto.getSharedPreferences("bloqueo_estado", Context.MODE_PRIVATE).getBoolean("activado", false))
    }

    // ---------------- A5 / A9: pantalla de bloqueo en la app ----------------

    @Test
    fun K56_android_conBloqueoPideElPinOcultaElContenidoYTrasElPinCorrectoEntra() {
        activarBloqueo()
        lanzar()
        esperar { hayNodo("pantalla_bloqueo") }
        // Mientras está bloqueada no se ve la pantalla de inicio ni la lista de recientes.
        assertEquals(0, regla.onAllNodesWithText("Abrir archivo").fetchSemanticsNodes().size)
        assertEquals(0, regla.onAllNodesWithText("Recientes", substring = true).fetchSemanticsNodes().size)
        assertTrue("con bloqueo activo debe haber FLAG_SECURE", conSeguro())

        // PIN incorrecto: mensaje y sigue bloqueada.
        teclear("0001")
        esperar { hayNodo("bloqueo_mensaje") }
        regla.onNodeWithTag("bloqueo_mensaje").assert(hasText("PIN incorrecto", substring = true))
        assertTrue(hayNodo("pantalla_bloqueo"))

        // PIN correcto: entra.
        teclear(pin)
        esperar { !hayNodo("pantalla_bloqueo") && regla.onAllNodesWithText("Abrir archivo").fetchSemanticsNodes().isNotEmpty() }
        assertTrue(conSeguro())
    }

    @Test
    fun K56_android_cincoPinIncorrectosActivanLaEsperaYNiElPinCorrectoEntra() {
        activarBloqueo()
        lanzar()
        esperar { hayNodo("pantalla_bloqueo") }
        val esperados = listOf("Te quedan 4 intentos", "Te quedan 3 intentos", "Te quedan 2 intentos", "Te queda 1 intento", "Demasiados intentos")
        for (texto in esperados) {
            teclear("0001")
            esperar { regla.onAllNodes(hasText(texto, substring = true)).fetchSemanticsNodes().isNotEmpty() }
        }
        regla.onNodeWithTag("bloqueo_mensaje").assert(hasText("Demasiados intentos", substring = true))
        regla.onNodeWithTag("tecla_1").assertIsNotEnabled()
        assertTrue(hayNodo("pantalla_bloqueo"))
    }

    @Test
    fun K56_android_alVolverTrasElUmbralPidePinOtraVez() {
        BloqueoViewModel.umbralMs = 0L
        activarBloqueo()
        lanzar()
        esperar { hayNodo("pantalla_bloqueo") }
        teclear(pin)
        esperar { !hayNodo("pantalla_bloqueo") }

        // Segundo plano y vuelta: con umbral 0 se bloquea otra vez.
        escenario!!.moveToState(Lifecycle.State.CREATED)
        escenario!!.moveToState(Lifecycle.State.RESUMED)
        esperar { hayNodo("pantalla_bloqueo") }
        teclear(pin)
        esperar { !hayNodo("pantalla_bloqueo") }
    }

    @Test
    fun K56_android_unaSalidaCortaNoBloqueaConElUmbralDeSesentaSegundos() {
        activarBloqueo()
        lanzar()
        esperar { hayNodo("pantalla_bloqueo") }
        teclear(pin)
        esperar { !hayNodo("pantalla_bloqueo") }
        escenario!!.moveToState(Lifecycle.State.CREATED)
        escenario!!.moveToState(Lifecycle.State.RESUMED)
        regla.waitForIdle()
        assertFalse(hayNodo("pantalla_bloqueo"))
    }

    // ---------------- A6: VIEW con la app bloqueada ----------------

    @Test
    fun K56_android_unVIEWConLaAppBloqueadaSeProcesaSoloTrasDesbloquear() {
        activarBloqueo()
        // Un file:// siempre se rechaza con un mensaje visible (K-ola6): sirve para saber CUÁNDO se procesó el intent.
        val archivo = File(contexto.filesDir, "k56_view.txt").apply { writeText("contenido") }
        try {
            val intent = Intent(contexto, MainActivity::class.java)
                .setAction(Intent.ACTION_VIEW)
                .setDataAndType(Uri.fromFile(archivo), "text/plain")
            lanzar(intent)
            esperar { hayNodo("pantalla_bloqueo") }
            regla.waitForIdle()
            // Bloqueada: el mensaje del intent no se ve todavía (el intent está retenido, no perdido).
            assertEquals(0, regla.onAllNodes(hasText(MENSAJE_FILE_RECHAZADO)).fetchSemanticsNodes().size)
            teclear(pin)
            esperar { !hayNodo("pantalla_bloqueo") }
            // Desbloqueada: ahora sí se procesa el intent que llegó mientras estaba bloqueada.
            esperar { regla.onAllNodes(hasText(MENSAJE_FILE_RECHAZADO)).fetchSemanticsNodes().isNotEmpty() }
        } finally {
            archivo.delete()
        }
    }

    // ---------------- C2: marca y base desincronizadas ----------------

    @Test
    fun K56_android_marcaApagadaConBaseActivadaArrancaBloqueadaYNoProcesaElVIEWHastaDesbloquear() {
        activarBloqueo()
        BloqueoViewModel.fijarMarca(contexto, false) // la marca se perdió, pero la base sigue activada
        val archivo = File(contexto.filesDir, "k56_view2.txt").apply { writeText("contenido") }
        try {
            val intent = Intent(contexto, MainActivity::class.java)
                .setAction(Intent.ACTION_VIEW)
                .setDataAndType(Uri.fromFile(archivo), "text/plain")
            lanzar(intent)
            esperar { hayNodo("pantalla_bloqueo") }
            regla.waitForIdle()
            assertEquals(0, regla.onAllNodesWithText("Abrir archivo").fetchSemanticsNodes().size)
            assertEquals(0, regla.onAllNodes(hasText(MENSAJE_FILE_RECHAZADO)).fetchSemanticsNodes().size)
            assertTrue(conSeguro())
            teclear(pin)
            esperar { regla.onAllNodes(hasText(MENSAJE_FILE_RECHAZADO)).fetchSemanticsNodes().isNotEmpty() }
        } finally {
            archivo.delete()
        }
    }

    // ---------------- C3: Ajustes desde el inicio ----------------

    @Test
    fun K56_android_ajustesDesdeElInicioMuestraElBloqueoDeLaApp() {
        lanzar()
        esperar { hayNodo("boton_ajustes_inicio") }
        regla.onNodeWithTag("boton_ajustes_inicio").performClick()
        esperar { regla.onAllNodesWithText("Bloqueo de la app").fetchSemanticsNodes().isNotEmpty() }
        assertTrue(hayNodo("interruptor_bloqueo"))
        assertFalse(hayNodo("boton_cambiar_pin"))
    }

    // ---------------- C6: recreate y onNewIntent con la app bloqueada ----------------

    @Test
    fun K56_android_recreateConLaAppBloqueadaSigueBloqueada() {
        activarBloqueo()
        lanzar()
        esperar { hayNodo("pantalla_bloqueo") }
        escenario!!.recreate()
        esperar { hayNodo("pantalla_bloqueo") }
        regla.waitForIdle()
        assertEquals(0, regla.onAllNodesWithText("Abrir archivo").fetchSemanticsNodes().size)
        assertTrue(conSeguro())
        teclear(pin)
        esperar { !hayNodo("pantalla_bloqueo") }
    }

    @Test
    fun K56_android_onNewIntentConLaAppBloqueadaNoMuestraElArchivoHastaDesbloquear() {
        activarBloqueo()
        val archivo = File(contexto.filesDir, "k56_view3.txt").apply { writeText("contenido") }
        try {
            lanzar()
            esperar { hayNodo("pantalla_bloqueo") }
            val nuevo = Intent(contexto, MainActivity::class.java)
                .setAction(Intent.ACTION_VIEW)
                .setDataAndType(Uri.fromFile(archivo), "text/plain")
            escenario!!.onActivity { a ->
                val original = a.intent
                InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(a, nuevo)
                a.intent = original
            }
            regla.waitForIdle()
            assertTrue(hayNodo("pantalla_bloqueo"))
            assertEquals(0, regla.onAllNodes(hasText(MENSAJE_FILE_RECHAZADO)).fetchSemanticsNodes().size)
            teclear(pin)
            esperar { regla.onAllNodes(hasText(MENSAJE_FILE_RECHAZADO)).fetchSemanticsNodes().isNotEmpty() }
        } finally {
            archivo.delete()
        }
    }

    // ---------------- A5: Ajustes con el ViewModel real ----------------

    private fun escribirPin(codigo: String) {
        for (d in codigo) regla.onNodeWithTag("tecla_$d").performClick()
        regla.onNodeWithTag("tecla_entrar").performClick()
    }

    @Test
    fun K56_android_ajustesActivarCambiarYDesactivarConLaBaseReal() {
        val aplicacion = contexto.applicationContext as Application
        lateinit var vm: BloqueoViewModel
        InstrumentationRegistry.getInstrumentation().runOnMainSync { vm = BloqueoViewModel(aplicacion) }
        val actividad = ActivityScenario.launch(androidx.activity.ComponentActivity::class.java)
        try {
            actividad.onActivity { a ->
                a.setContent {
                    VisorDeTextoTheme {
                        val estado by vm.estado.collectAsState()
                        val activado by vm.activado.collectAsState()
                        SeccionBloqueo(estado.copy(activado = activado), DisponibilidadHuella.NO_SOPORTADA, vm)
                    }
                }
            }
            // Apagado por defecto.
            regla.waitForIdle()
            assertFalse(hayNodo("boton_cambiar_pin"))

            // Activar con el PIN escrito dos veces.
            regla.onNodeWithTag("interruptor_bloqueo").performClick()
            escribirPin(pin)
            escribirPin(pin)
            esperar { hayNodo("boton_cambiar_pin") }
            val base = BaseBloqueo(contexto)
            try {
                assertTrue(base.leerConfiguracion()!!.activado)
                assertNotNull(base.leerConfiguracion()!!.hash)
            } finally {
                base.close()
            }

            // Cambiar el PIN (pide el actual).
            regla.onNodeWithTag("boton_cambiar_pin").performClick()
            escribirPin(pin)
            escribirPin("1357")
            escribirPin("1357")
            esperar { !hayNodo("dialogo_cambiar") }

            // El PIN viejo ya no sirve para desactivar; el nuevo sí, y se borra todo.
            regla.onNodeWithTag("boton_desactivar_bloqueo").performClick()
            escribirPin(pin)
            esperar { hayNodo("error_pin") }
            regla.onNodeWithTag("cancelar_pin").performClick()
            esperar { !hayNodo("dialogo_desactivar") }
            regla.onNodeWithTag("boton_desactivar_bloqueo").performClick()
            escribirPin("1357")
            esperar { !hayNodo("boton_cambiar_pin") }
            // C2: al desactivar se borra el archivo: "existe" equivale a "activado".
            assertFalse(contexto.getDatabasePath(BaseBloqueo.NOMBRE_ARCHIVO).exists())
            val tras = BaseBloqueo(contexto)
            try {
                assertNull(tras.leerConfiguracion())
                assertTrue(tras.listarRegistros().isEmpty())
            } finally {
                tras.close()
            }
        } finally {
            actividad.close()
        }
    }
}
