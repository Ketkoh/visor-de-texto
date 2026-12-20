package io.github.cake.visordetexto

import android.app.Activity
import android.app.Instrumentation
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToLog
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.cake.visordetexto.android.CacheZip
import io.github.cake.visordetexto.core.MENSAJE_FILE_RECHAZADO
import io.github.cake.visordetexto.android.RepositorioRecientes
import io.github.cake.visordetexto.android.ResultadoCache
import io.github.cake.visordetexto.core.zip.ResultadoIndice
import io.github.cake.visordetexto.core.zip.leerIndiceZip
import io.github.cake.visordetexto.ui.DESCRIPCION_VISTA_PAGINA_HTML
import io.github.cake.visordetexto.ui.MENSAJE_PAGINA_FALLO
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Random
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * K-ola6: la app completa (MainActivity con sus ViewModels) abriendo un ZIP y un HTML generados en la prueba.
 * Explorador (migas, Atrás, observaciones, "Ver como tabla", filtro), apertura de un archivo interno y vuelta,
 * ZIP anidado, errores de extracción, limpieza de la caché, copia exacta, selector Texto/Página y diálogo de
 * enlaces. Nada pasa por el selector del sistema: el ZIP se abre con la apertura interna
 * ([MainActivity.abrirParaPrueba]). Además, un VIEW externo con file:// se rechaza sin mostrar el archivo.
 */
@RunWith(AndroidJUnit4::class)
class KOla6InstrumentadoTest {

    @get:Rule
    val regla = createEmptyComposeRule()

    private val contexto: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var carpeta: File
    private var escenario: ActivityScenario<MainActivity>? = null
    private val cacheZip: File get() = File(contexto.cacheDir, CacheZip.NOMBRE_CARPETA)

    @Before
    fun preparar() {
        carpeta = File(contexto.cacheDir, "kola6_prueba").also { it.deleteRecursively(); it.mkdirs() }
    }

    @After
    fun cerrar() {
        escenario?.close()
        carpeta.deleteRecursively()
    }

    private fun zip(vararg entradas: Pair<String, ByteArray>): ByteArray {
        val salida = ByteArrayOutputStream()
        ZipOutputStream(salida).use { z ->
            for ((nombre, datos) in entradas) {
                z.putNextEntry(ZipEntry(nombre))
                z.write(datos)
                z.closeEntry()
            }
        }
        return salida.toByteArray()
    }

    private val htmlPagina =
        "<html><head><title>inicio</title><script>document.title='x'</script></head><body style=\"margin:0\">" +
            "<img src=\"https://ejemplo.org/a.png\"><img src=\"http://ejemplo.org/b.png\">" +
            "<a href=\"https://ejemplo.org/destino\" style=\"display:block;width:100%;height:900px\">enlace de prueba</a>" +
            "</body></html>"

    /** HTML de más de 5 MiB con texto poco compresible (para que la extracción no lo tome por una bomba). */
    private fun htmlGrande(): ByteArray {
        val r = Random(6)
        val sb = StringBuilder("<html><body>")
        val letras = "abcdefghijklmnopqrstuvwxyz"
        while (sb.length < 5_400_000) {
            sb.append("<p>")
            repeat(12) {
                repeat(6) { sb.append(letras[r.nextInt(letras.length)]) }
                sb.append(' ')
            }
            sb.append("</p>\n")
        }
        return sb.append("</body></html>").toString().toByteArray()
    }

    /** ZIP de prueba con carpetas, observaciones, ruta no segura, un ZIP anidado, una "bomba" y un HTML. */
    private fun zipDePrueba(conGrande: Boolean = false): File {
        val interno = zip("secreto.txt" to "nivel dos".toByteArray())
        val entradas = mutableListOf(
            "datos/informe.txt" to "Hola desde el ZIP".toByteArray(),
            "datos/fotos/a.txt" to "a".toByteArray(),
            "leeme.md" to "# Léeme".toByteArray(),
            "factura.pdf.exe" to byteArrayOf(1, 2, 3),
            "../fuera.txt" to "x".toByteArray(),
            "interno.zip" to interno,
            "bomba.txt" to ByteArray(2 * 1024 * 1024),
            "pagina.html" to htmlPagina.toByteArray(),
        )
        if (conGrande) entradas += "grande.html" to htmlGrande()
        val f = File(carpeta, "kola6.zip")
        f.writeBytes(zip(*entradas.toTypedArray()))
        return f
    }

    /**
     * Abre [archivo] con la apertura interna de la app (ronda 2: un VIEW con file:// se rechaza). Es lo mismo
     * que hace el selector del sistema, pero sin automatizar su interfaz.
     */
    private fun lanzar(archivo: File) {
        escenario = ActivityScenario.launch(MainActivity::class.java)
        escenario!!.onActivity { it.abrirParaPrueba(Uri.fromFile(archivo), archivo.name) }
    }

    private fun esperar(matcher: SemanticsMatcher, ms: Long = 20_000) {
        try {
            regla.waitUntil(ms) { regla.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
        } catch (e: androidx.compose.ui.test.ComposeTimeoutException) {
            // Deja el árbol en logcat (etiqueta KOLA6) para diagnosticar el fallo.
            runCatching { regla.onRoot().printToLog("KOLA6") }
            throw e
        }
    }

    private fun esperarCondicion(ms: Long = 10_000, cond: () -> Boolean): Boolean {
        val fin = SystemClock.uptimeMillis() + ms
        while (SystemClock.uptimeMillis() < fin) {
            if (cond()) return true
            Thread.sleep(100)
        }
        return cond()
    }

    private fun carpetaActual(nombre: String) = hasContentDescription("Carpeta actual: $nombre")

    private fun abrirExplorador(conGrande: Boolean = false) {
        lanzar(zipDePrueba(conGrande))
        esperar(carpetaActual("raíz de kola6.zip"))
        esperar(hasContentDescription("Carpeta datos, 2 elementos"))
    }

    private fun tocarArchivo(nombre: String) {
        regla.onNodeWithTag("archivo_$nombre").performClick()
    }

    // ---- Ronda 2 (P1): file:// externos rechazados ----

    private fun intentFile(archivo: File, accion: String): Intent {
        val i = Intent(contexto, MainActivity::class.java).setAction(accion)
        return if (accion == Intent.ACTION_VIEW) {
            i.setDataAndType(Uri.fromFile(archivo), "text/plain")
        } else {
            i.setType("text/plain").putExtra(Intent.EXTRA_STREAM, Uri.fromFile(archivo))
        }
    }

    @Test
    fun KOla6_android_viewConFileAPrivadosSeRechazaSinMostrarlo() {
        val secreto = File(contexto.filesDir, "kola6_secreto.txt").apply { writeText("CONTENIDO PRIVADO KOLA6") }
        try {
            escenario = ActivityScenario.launch(intentFile(secreto, Intent.ACTION_VIEW))
            esperar(hasText(MENSAJE_FILE_RECHAZADO))
            regla.onNodeWithText("Abrir archivo").assertExists()
            assertEquals(0, regla.onAllNodes(hasText("CONTENIDO PRIVADO", substring = true)).fetchSemanticsNodes().size)
            escenario?.close()

            // Lo mismo por SEND con EXTRA_STREAM.
            escenario = ActivityScenario.launch(intentFile(secreto, Intent.ACTION_SEND))
            esperar(hasText(MENSAJE_FILE_RECHAZADO))
            assertEquals(0, regla.onAllNodes(hasText("CONTENIDO PRIVADO", substring = true)).fetchSemanticsNodes().size)
        } finally {
            secreto.delete()
        }
    }

    @Test
    fun KOla6_android_fileConLaAppAbiertaNoCambiaElArchivoMostrado() {
        val secreto = File(contexto.filesDir, "kola6_secreto2.txt").apply { writeText("CONTENIDO PRIVADO KOLA6") }
        try {
            abrirExplorador()
            // singleTask: con la app abierta, el intent llega por onNewIntent a la misma actividad.
            var original: Intent? = null
            escenario!!.onActivity { a ->
                original = a.intent
                InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(a, intentFile(secreto, Intent.ACTION_VIEW))
                // ActivityScenario reconoce su actividad por el Intent con que la lanzó: se restaura para cerrarla.
                a.intent = original
            }
            esperar(hasText(MENSAJE_FILE_RECHAZADO))
            regla.onNodeWithTag("nombre_archivo").assertTextEquals("kola6.zip")
            regla.onNode(carpetaActual("raíz de kola6.zip")).assertExists()
            assertEquals(0, regla.onAllNodes(hasText("CONTENIDO PRIVADO", substring = true)).fetchSemanticsNodes().size)
        } finally {
            secreto.delete()
        }
    }

    // ---- A1: explorador ----

    @Test
    fun KOla6_android_exploradorNavegaConMigasYAtrasYMuestraAdvertencias() {
        abrirExplorador()
        // Resumen de todo el ZIP (con carpetas deducidas: datos y datos/fotos), observaciones y rutas no seguras.
        regla.onNodeWithTag("resumen_zip").assertIsDisplayed()
        regla.onNodeWithText("Todo el ZIP: 8 archivos, 2 carpetas.", substring = true).assertIsDisplayed()
        regla.onNodeWithText("Observaciones del ZIP (", substring = true).assertIsDisplayed()
        assertEquals(0, regla.onAllNodes(hasText("Se simplificó parte del contenido", substring = true)).fetchSemanticsNodes().size)
        // La miga raíz dice "Raíz" (el nombre del ZIP ya está en la barra superior).
        regla.onNodeWithText("Raíz").assertIsDisplayed()
        regla.onNodeWithTag("nombre_archivo").assertTextEquals("kola6.zip")
        regla.onNodeWithContentDescription("Carpeta Rutas no seguras, 1 elemento, advertencia").assertExists()
        regla.onNodeWithTag("observaciones_factura.pdf.exe", useUnmergedTree = true)
            .assertTextEquals("Observaciones: doble extensión ejecutable")
        regla.onNodeWithTag("observaciones_bomba.txt", useUnmergedTree = true).assertTextEquals("Observaciones: posible bomba")
        // TalkBack lee la fila completa, con sus observaciones.
        regla.onNodeWithContentDescription("Archivo factura.pdf.exe, 3 B, observaciones: doble extensión ejecutable").assertExists()

        // Entrar a datos y a fotos; Atrás sube un nivel; la miga raíz vuelve a la raíz.
        regla.onNodeWithContentDescription("Carpeta datos, 2 elementos").performClick()
        esperar(carpetaActual("datos"))
        regla.onNodeWithContentDescription("Carpeta fotos, 1 elemento").performClick()
        esperar(carpetaActual("fotos"))
        regla.onNodeWithContentDescription("Subir a la carpeta anterior").assertExists()
        Espresso.pressBack()
        esperar(carpetaActual("datos"))
        regla.onNodeWithContentDescription("Carpeta fotos, 1 elemento").performClick()
        esperar(carpetaActual("fotos"))
        regla.onNodeWithContentDescription("Ir a la raíz de kola6.zip").performClick()
        esperar(carpetaActual("raíz de kola6.zip"))

        // Rutas no seguras: grupo navegable con el nombre completo.
        regla.onNodeWithContentDescription("Carpeta Rutas no seguras, 1 elemento, advertencia").performClick()
        esperar(carpetaActual("Rutas no seguras"))
        regla.onNodeWithTag("archivo_../fuera.txt").assertExists()
        Espresso.pressBack()
        esperar(carpetaActual("raíz de kola6.zip"))

        // Buscar filtra la carpeta actual; Atrás cierra el filtro.
        regla.onNodeWithContentDescription("Buscar en el archivo").performClick()
        regla.onNodeWithTag("filtro_zip").performTextInput("LEE")
        regla.waitForIdle()
        regla.onNodeWithTag("archivo_leeme.md").assertExists()
        assertEquals(0, regla.onAllNodesWithTag("archivo_pagina.html").fetchSemanticsNodes().size)
        // El primer Atrás del sistema cierra el teclado; el siguiente cierra el filtro.
        Espresso.closeSoftKeyboard()
        Espresso.pressBack()
        regla.waitForIdle()
        assertEquals(0, regla.onAllNodesWithTag("filtro_zip").fetchSemanticsNodes().size)
        regla.onNodeWithTag("archivo_pagina.html").assertExists()

        // Menú de la fila con "Guardar una copia" (el selector del sistema no se automatiza aquí).
        regla.onNodeWithContentDescription("Opciones de leeme.md").performClick()
        regla.onNodeWithTag("menu_guardar_copia").assertIsDisplayed()
        Espresso.pressBack()

        // "Ver como tabla" conserva la tabla clásica y se vuelve al explorador.
        regla.onNodeWithTag("ver_como_tabla").performClick()
        esperar(hasTestTag("vista_bloques"))
        regla.onNodeWithText("Contenido del archivo ZIP").assertExists()
        regla.onNodeWithTag("ver_como_explorador").performClick()
        esperar(carpetaActual("raíz de kola6.zip"))

        // En la raíz, Atrás hace lo de siempre: vuelve al inicio.
        Espresso.pressBack()
        esperar(hasText("Abrir archivo"))
    }

    // ---- A2 y A4: abrir un archivo interno, volver, recientes y caché ----

    @Test
    fun KOla6_android_abrirArchivoInternoYVolverALaMismaCarpeta() {
        // Un resto de una sesión anterior en la caché se borra al iniciar (Z4).
        cacheZip.mkdirs()
        val viejo = File(cacheZip, "resto.txt").apply { writeText("viejo") }
        abrirExplorador()
        assertTrue("la caché no se limpió al iniciar", esperarCondicion { !viejo.exists() })

        regla.onNodeWithContentDescription("Carpeta datos, 2 elementos").performClick()
        esperar(carpetaActual("datos"))
        tocarArchivo("informe.txt")
        esperar(hasText("Hola desde el ZIP"))
        regla.onNodeWithTag("nombre_archivo").assertTextEquals("informe.txt · en kola6.zip")
        regla.onNodeWithContentDescription("Volver a kola6.zip").assertExists()
        val extraidos = cacheZip.listFiles()?.filter { it.isFile }.orEmpty()
        assertEquals(1, extraidos.size)
        assertTrue(extraidos[0].name.endsWith(".txt"))

        // Herramientas: el archivo extraído tiene sus herramientas y "Guardar copia del archivo" disponible.
        regla.onNodeWithText("Herramientas").performClick()
        esperar(hasTestTag("herramienta_guardar_copia_zip"))
        regla.onNodeWithTag("herramienta_guardar_copia_zip")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Guardar copia del archivo")))
        regla.onNodeWithTag("herramienta_editar")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Editar")))
        Espresso.pressBack()
        regla.waitForIdle()

        // No se registra en recientes.
        assertTrue(RepositorioRecientes(contexto).cargar().none { it.uri.startsWith("file:") })

        // Atrás vuelve al explorador en la misma carpeta; la caché sigue mientras el ZIP está abierto.
        Espresso.pressBack()
        esperar(carpetaActual("datos"))
        assertTrue(extraidos[0].exists())

        // Al volver al inicio se cierra el ZIP y la caché se limpia (en segundo plano).
        Espresso.pressBack()
        esperar(carpetaActual("raíz de kola6.zip"))
        Espresso.pressBack()
        esperar(hasText("Abrir archivo"))
        assertTrue("la caché no se limpió al cerrar el ZIP", esperarCondicion { cacheZip.listFiles().isNullOrEmpty() })
    }

    @Test
    fun KOla6_android_zipAnidadoSeListaYSusArchivosDanElMotivoDeNivel() {
        abrirExplorador()
        tocarArchivo("interno.zip")
        esperar(carpetaActual("raíz de interno.zip"))
        regla.onNodeWithTag("nombre_archivo").assertTextEquals("interno.zip · en kola6.zip")
        tocarArchivo("secreto.txt")
        esperar(hasText(CacheZip.MOTIVO_ANIDADO))
        // Sigue en el explorador del ZIP anidado; Atrás vuelve al ZIP padre.
        regla.onNodeWithTag("explorador_zip").assertExists()
        Espresso.pressBack()
        esperar(carpetaActual("raíz de kola6.zip"))
        regla.onNodeWithTag("nombre_archivo").assertTextEquals("kola6.zip")
    }

    @Test
    fun KOla6_android_errorDeExtraccionMuestraSuMotivo() {
        abrirExplorador()
        tocarArchivo("bomba.txt")
        esperar(hasText("La razón de compresión del archivo es sospechosa; por reducción de riesgo no se abre."))
        regla.onNodeWithTag("explorador_zip").assertExists()
    }

    // ---- A3: copia exacta ----

    @Test
    fun KOla6_android_copiaEscribeLosBytesExactosYNuncaElZipOriginal() {
        val datos = ByteArray(300_000).also { Random(3).nextBytes(it) }
        val origen = File(carpeta, "copia.zip").apply { writeBytes(zip("x/datos.bin" to datos)) }
        val antes = origen.readBytes()
        val uriZip = Uri.fromFile(origen)
        val cache = CacheZip(carpeta)
        val entrada = contexto.contentResolver.openInputStream(uriZip)!!.use { (leerIndiceZip(it) as ResultadoIndice.Exito).entradas[0] }
        val extraido = cache.extraer(contexto.contentResolver, uriZip, entrada) as ResultadoCache.Exito
        val destino = File(carpeta, "destino.bin").apply { writeText("contenido previo que debe desaparecer") }

        val r = guardarCopiaDeCache(cache, contexto.contentResolver, extraido.archivo, uriZip, Uri.fromFile(destino))
        assertEquals(ResultadoCopiaZip.Exito(datos.size.toLong()), r)
        assertArrayEquals(datos, destino.readBytes())

        // El destino es el ZIP original: no se escribe ni se borra.
        val r2 = guardarCopiaDeCache(cache, contexto.contentResolver, extraido.archivo, uriZip, uriZip)
        assertEquals(ResultadoCopiaZip.DestinoEsOrigen, r2)
        assertArrayEquals(antes, origen.readBytes())
        // El archivo de la caché no cambió.
        assertArrayEquals(datos, extraido.archivo.readBytes())
    }

    // ---- A5 y A6: Texto | Página y enlaces ----

    private fun buscarWebView(v: View): WebView? {
        if (v is WebView) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) buscarWebView(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun webView(): WebView {
        var wv: WebView? = null
        esperarCondicion(15_000) {
            escenario!!.onActivity { a -> wv = buscarWebView(a.window.decorView) }
            wv != null
        }
        return wv ?: error("no apareció el WebView")
    }

    private fun <T> enUi(bloque: () -> T): T {
        var r: T? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync { r = bloque() }
        @Suppress("UNCHECKED_CAST")
        return r as T
    }

    private fun tocarWebView(wv: WebView) {
        fun toque(accion: Int, t: Long) = enUi {
            val e = MotionEvent.obtain(t, t, accion, wv.width / 2f, wv.height / 2f, 0)
            wv.dispatchTouchEvent(e)
            e.recycle()
        }
        val t0 = SystemClock.uptimeMillis()
        toque(MotionEvent.ACTION_DOWN, t0)
        Thread.sleep(80)
        toque(MotionEvent.ACTION_UP, SystemClock.uptimeMillis())
    }

    private fun abrirPagina() {
        abrirExplorador()
        tocarArchivo("pagina.html")
        esperar(hasTestTag("selector_vista_html"))
        esperar(hasTestTag("vista_bloques"))
        regla.onNodeWithTag("modo_texto").assertIsSelected()
        regla.onNodeWithTag("modo_pagina").performClick()
        esperar(hasContentDescription(DESCRIPCION_VISTA_PAGINA_HTML))
    }

    @Test
    fun KOla6_android_selectorTextoPaginaConAvisoYBarrasFijas() {
        abrirPagina()
        regla.onNodeWithTag("modo_pagina").assertIsSelected()
        regla.onNodeWithText("No se ejecuta 1 script ni se cargan 2 recursos externos.").assertIsDisplayed()
        regla.onNodeWithContentDescription("Información sobre Vista de página").assertExists()
        // Buscar queda deshabilitado en Página; las barras no se ocultan con un toque.
        regla.onNodeWithContentDescription("Buscar en el archivo").assertIsNotEnabled()
        regla.onNodeWithTag("area_lectura").performClick()
        regla.waitForIdle()
        regla.onNodeWithTag("barra_superior_lectura").assertIsDisplayed()
        regla.onNodeWithTag("selector_vista_html").assertIsDisplayed()
        // Volver a Texto: la vista de bloques con su búsqueda.
        regla.onNodeWithTag("modo_texto").performClick()
        esperar(hasTestTag("vista_bloques"))
        assertEquals(0, regla.onAllNodesWithTag("contenido_pagina_html").fetchSemanticsNodes().size)
    }

    @Test
    fun KOla6_android_caidaDeLaPaginaVuelveATextoConMensaje() {
        abrirPagina()
        val wv = webView()
        enUi { wv.webViewClient.onRenderProcessGone(wv, null) }
        esperar(hasText(MENSAJE_PAGINA_FALLO))
        esperar(hasTestTag("vista_bloques"))
        regla.onNodeWithTag("modo_texto").assertIsSelected()
    }

    @Test
    fun KOla6_android_paginaNoDisponibleMuestraElMotivoYVuelveATexto() {
        abrirExplorador(conGrande = true)
        tocarArchivo("grande.html")
        esperar(hasTestTag("selector_vista_html"), 60_000)
        regla.onNodeWithTag("modo_pagina").performClick()
        esperar(hasText("Por reducción de riesgo, la vista de página solo se ofrece para HTML de hasta 5 MiB."), 30_000)
        regla.onNodeWithTag("modo_texto").assertIsSelected()
    }

    @Test
    fun KOla6_android_enlaceAbreDialogoQueCopiaYAbreSoloConfirmado() {
        abrirPagina()
        val wv = webView()
        assertTrue(esperarCondicion { enUi { wv.title } == "inicio" })
        Thread.sleep(500)
        val urlAntes = enUi { wv.url }
        // Un monitor bloquea la apertura del navegador y cuenta los intentos.
        val filtro = IntentFilter(Intent.ACTION_VIEW).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            addCategory(Intent.CATEGORY_DEFAULT)
            addDataScheme("https")
        }
        val monitor = InstrumentationRegistry.getInstrumentation()
            .addMonitor(filtro, Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null), true)
        try {
            tocarWebView(wv)
            esperar(hasTestTag("dialogo_enlace"))
            regla.onNodeWithTag("url_enlace").assertTextEquals("https://ejemplo.org/destino")
            regla.onNodeWithText("El enlace se abrirá fuera de la aplicación", substring = true).assertExists()
            // Tocar el enlace no navegó ni abrió nada por sí solo.
            assertEquals(0, monitor.hits)
            assertEquals(urlAntes, enUi { wv.url })

            regla.onNodeWithTag("copiar_enlace").performClick()
            regla.waitForIdle()
            val portapapeles = contexto.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            assertEquals("https://ejemplo.org/destino", enUi { portapapeles.primaryClip?.getItemAt(0)?.text?.toString() })

            tocarWebView(wv)
            esperar(hasTestTag("dialogo_enlace"))
            regla.onNodeWithText("Cancelar").performClick()
            regla.waitForIdle()
            assertEquals(0, regla.onAllNodesWithTag("dialogo_enlace").fetchSemanticsNodes().size)
            assertEquals(0, monitor.hits)

            tocarWebView(wv)
            esperar(hasTestTag("dialogo_enlace"))
            regla.onNodeWithTag("abrir_enlace").performClick()
            assertTrue("no se intentó abrir el navegador", esperarCondicion { monitor.hits == 1 })
            assertFalse(regla.onAllNodesWithTag("dialogo_enlace").fetchSemanticsNodes().isNotEmpty())
        } finally {
            InstrumentationRegistry.getInstrumentation().removeMonitor(monitor)
        }
    }
}
