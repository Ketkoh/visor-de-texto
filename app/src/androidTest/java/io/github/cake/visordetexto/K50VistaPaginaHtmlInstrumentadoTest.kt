package io.github.cake.visordetexto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Build
import android.os.SystemClock
import java.io.File
import android.util.Base64
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.cake.visordetexto.core.html.HtmlPreparado
import io.github.cake.visordetexto.core.html.prepararHtmlParaPagina
import io.github.cake.visordetexto.ui.VistaPaginaHtml
import java.io.ByteArrayOutputStream
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * K-50: la vista de página no ejecuta scripts, bloquea cargas externas y `file://`, muestra
 * `data:` y no navega al tocar enlaces. Cada prueba carga [VistaPaginaHtml] y inspecciona el
 * WebView real.
 */
@RunWith(AndroidJUnit4::class)
class K50VistaPaginaHtmlInstrumentadoTest {

    @get:Rule
    val regla = createAndroidComposeRule<ComponentActivity>()

    private val enlaces = CopyOnWriteArrayList<String>()
    private val bloqueadas = CopyOnWriteArrayList<String>()
    private val fallos = CopyOnWriteArrayList<String>()

    private fun mostrar(html: String, tamanoSp: Float = 16f) {
        regla.setContent {
            VistaPaginaHtml(
                html = html,
                tamanoLetraSp = tamanoSp,
                alTocarEnlace = { enlaces.add(it) },
                alFallar = { fallos.add("fallo") },
                modifier = Modifier.testTag("pagina"),
                alBloquearRecurso = { bloqueadas.add(it) },
            )
        }
        regla.waitForIdle()
    }

    private fun buscar(v: View): WebView? {
        if (v is WebView) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) buscar(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun webView(): WebView {
        var wv: WebView? = null
        val fin = SystemClock.uptimeMillis() + 10_000
        while (wv == null && SystemClock.uptimeMillis() < fin) {
            regla.runOnUiThread { wv = buscar(regla.activity.window.decorView) }
            if (wv == null) Thread.sleep(100)
        }
        return assertNotNull(wv).let { wv!! }
    }

    private fun <T> enUi(bloque: () -> T): T {
        var r: T? = null
        regla.runOnUiThread { r = bloque() }
        @Suppress("UNCHECKED_CAST")
        return r as T
    }

    private fun esperar(maxMs: Long = 10_000, cond: () -> Boolean): Boolean {
        val fin = SystemClock.uptimeMillis() + maxMs
        while (SystemClock.uptimeMillis() < fin) {
            if (cond()) return true
            Thread.sleep(100)
        }
        return cond()
    }

    private fun pngBytes(color: Int): ByteArray {
        val bmp = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(color)
        val sal = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, sal)
        return sal.toByteArray()
    }

    /** `true` si la captura del WebView contiene algún píxel muy cercano al color puro [color] (rojo o azul). */
    private fun hayPixel(wv: WebView, color: Int): Boolean = enUi {
        if (wv.width <= 0 || wv.height <= 0) return@enUi false
        val bmp = Bitmap.createBitmap(wv.width, wv.height, Bitmap.Config.ARGB_8888)
        wv.draw(Canvas(bmp))
        var hay = false
        loop@ for (y in 0 until bmp.height step 4) for (x in 0 until bmp.width step 4) {
            val c = bmp.getPixel(x, y)
            val ok = if (color == Color.RED) Color.red(c) > 200 && Color.green(c) < 60 && Color.blue(c) < 60
            else Color.blue(c) > 200 && Color.red(c) < 60 && Color.green(c) < 60
            if (ok) { hay = true; break@loop }
        }
        hay
    }

    @Test
    fun K50_android_propiedadesDeWebSettingsComoSePidio() {
        mostrar("<html><body>hola</body></html>", tamanoSp = 24f)
        val wv = webView()
        enUi {
            @Suppress("DEPRECATION")
            with(wv.settings) {
                assertFalse(javaScriptEnabled)
                assertFalse(allowFileAccess)
                assertFalse(allowContentAccess)
                assertFalse(allowFileAccessFromFileURLs)
                assertFalse(allowUniversalAccessFromFileURLs)
                assertTrue(blockNetworkLoads)
                assertTrue(blockNetworkImage)
                assertFalse(domStorageEnabled)
                assertFalse(databaseEnabled)
                assertFalse(saveFormData)
                assertFalse(supportMultipleWindows())
                assertFalse(javaScriptCanOpenWindowsAutomatically)
                assertTrue(mediaPlaybackRequiresUserGesture)
                assertEquals(WebSettings.MIXED_CONTENT_NEVER_ALLOW, mixedContentMode)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) assertFalse(safeBrowsingEnabled)
                assertEquals(150, textZoom)
            }
            assertEquals(null, wv.webChromeClient)
        }
    }

    @Test
    fun K50_android_scriptNoSeEjecuta() {
        mostrar(
            "<html><head><title>original</title></head><body><p id=\"p\">texto</p>" +
                "<script>document.title='hackeado';document.getElementById('p').textContent='alterado';" +
                "</script></body></html>",
        )
        val wv = webView()
        // Método: con JS apagado el título solo puede venir de <title>; se espera a que cargue.
        assertTrue("la página no cargó", esperar { enUi { wv.title } == "original" })
        // Además se intenta forzar desde fuera: con JS apagado no surte efecto sobre el DOM.
        val resultado = CopyOnWriteArrayList<String?>()
        regla.runOnUiThread { wv.evaluateJavascript("document.title='forzado'") { resultado.add(it) } }
        Thread.sleep(1500)
        assertEquals("original", enUi { wv.title })
        assertTrue(resultado.isEmpty() || resultado[0] == null || resultado[0] == "null")
    }

    @Test
    fun K50_android_imagenFileNoSePintaYDataSi() {
        // Imagen roja REAL en el directorio de la app: si file:// se pudiera leer, se vería roja.
        val archivo = File(regla.activity.filesDir, "k50_roja.png")
        archivo.writeBytes(pngBytes(Color.RED))
        try {
        val azul = Base64.encodeToString(pngBytes(Color.BLUE), Base64.NO_WRAP)
        mostrar(
            "<html><body style=\"margin:0;background:#fff\">" +
                "<img src=\"file://${archivo.absolutePath}\" width=\"150\" height=\"150\" style=\"display:block\">" +
                "<img src=\"https://ejemplo.invalid/a.png\" width=\"150\" height=\"150\" style=\"display:block\">" +
                "<img src=\"data:image/png;base64,$azul\" width=\"150\" height=\"150\" style=\"display:block\">" +
                "</body></html>",
        )
        val wv = webView()
        // La imagen data: (azul) sí se pinta: demuestra que la página se pintó y que el método sirve.
        assertTrue("no se pintó la imagen data:", esperar { hayPixel(wv, Color.BLUE) })
        Thread.sleep(1500)
        assertFalse("se pintó la imagen file://", hayPixel(wv, Color.RED))
        } finally {
            archivo.delete()
        }
    }

    @Test
    fun K50_android_controlMismaPaginaNulaConAccesoAFileSiPintaLaImagen() {
        // Control de imagenFileNoSePintaYDataSi: la MISMA forma de carga (loadDataWithBaseURL con
        // base nula) y la misma imagen roja de filesDir, pero con allowFileAccess=true y sin la
        // configuración aislada, SÍ se pinta. Así el bloqueo de la prueba anterior se debe a la
        // configuración y no a una ruta inválida ni a un fallo del método de captura.
        val archivo = File(regla.activity.filesDir, "k50_roja_control.png")
        archivo.writeBytes(pngBytes(Color.RED))
        try {
            var wv: WebView? = null
            regla.runOnUiThread {
                val v = WebView(regla.activity)
                @Suppress("DEPRECATION")
                v.settings.allowFileAccess = true
                regla.activity.setContentView(v)
                v.loadDataWithBaseURL(
                    null,
                    "<body style=\"margin:0\"><img src=\"file://${archivo.absolutePath}\" width=150 height=150></body>",
                    "text/html", "UTF-8", null,
                )
                wv = v
            }
            assertTrue("el control no pintó la imagen roja", esperar { hayPixel(wv!!, Color.RED) })
            regla.runOnUiThread { wv!!.destroy() }
        } finally {
            archivo.delete()
        }
    }
    private fun peticion(url: String, gesto: Boolean = false, principal: Boolean = false) =
        object : android.webkit.WebResourceRequest {
        override fun getUrl() = android.net.Uri.parse(url)
        override fun isForMainFrame() = principal
        override fun isRedirect() = false
        override fun hasGesture() = gesto
        override fun getMethod() = "GET"
        override fun getRequestHeaders(): Map<String, String> = emptyMap()
    }

    @Test
    fun K50_android_interceptorVaciaTodoLoQueNoSeaDataYRegistra() {
        mostrar("<html><body>x</body></html>")
        val wv = webView()
        val cliente = enUi { wv.webViewClient }
        for (url in listOf("https://ejemplo.invalid/a.png", "http://ejemplo.invalid/a.css", "file:///sdcard/s.png",
            "content://com.ejemplo/doc", "relativo/a.png")) {
            val r = enUi { cliente.shouldInterceptRequest(wv, peticion(url)) }
            assertNotNull("sin respuesta para $url", r)
            assertEquals(204, r!!.statusCode)
            assertEquals(-1, r.data.read())
        }
        assertEquals(5, bloqueadas.size)
        assertEquals(null, enUi { cliente.shouldInterceptRequest(wv, peticion("data:image/png;base64,AAAA")) })
        assertEquals(5, bloqueadas.size)
    }

    @Test
    fun K50_android_soloSeEntregaEnlaceConGestoMarcoPrincipalYEsquemaPermitido() {
        mostrar("<html><body>x</body></html>")
        val wv = webView()
        val cliente = enUi { wv.webViewClient }
        val casos = listOf(
            Triple("https://a.org/x", true, true) to true,
            Triple("http://a.org/x", true, true) to true,
            Triple("mailto:a@b.org", true, true) to true,
            Triple("intent://x#Intent;end", true, true) to false,
            Triple("javascript:alert(1)", true, true) to false,
            Triple("file:///sdcard/x", true, true) to false,
            Triple("https://a.org/sin-gesto", false, true) to false,
            Triple("https://a.org/subframe", true, false) to false,
        )
        for ((c, esperado) in casos) {
            enlaces.clear()
            val r = enUi { cliente.shouldOverrideUrlLoading(wv, peticion(c.first, c.second, c.third)) }
            assertTrue("siempre debe devolver true: ${c.first}", r)
            assertEquals(c.first, if (esperado) listOf(c.first) else emptyList<String>(), enlaces.toList())
        }
    }

    /**
     * Muestra [html] (ya preparado) con una hoja de estilo https y comprueba si la petición llega
     * al interceptor. Es la prueba de que la CSP sigue activa: con CSP la hoja no se pide siquiera.
     */
    private fun cspBloqueaHojaExterna(cuerpo: String) {
        val crudo = "$cuerpo<title>csp</title><link rel=\"stylesheet\" href=\"https://ejemplo.invalid/a.css\">"
        val listo = prepararHtmlParaPagina(crudo.toByteArray()) as HtmlPreparado.Listo
        mostrar(listo.html)
        val wv = webView()
        assertTrue("la página no cargó", esperar { enUi { wv.title } == "csp" })
        Thread.sleep(2000)
        assertTrue("con CSP llegó la hoja externa: $bloqueadas", bloqueadas.none { it.contains("ejemplo.invalid") })
    }

    @Test
    fun K50_android_cspActivaConHeadDentroDeComentario() =
        cspBloqueaHojaExterna("<!--<head>--><p>a</p>")

    @Test
    fun K50_android_cspActivaConHeadDentroDeAtributo() =
        cspBloqueaHojaExterna("<p title=\"<head>\">a</p>")

    @Test
    fun K50_android_cspActivaConHeadDentroDeScript() =
        cspBloqueaHojaExterna("<script>var s='<head>';</script><p>a</p>")

    @Test
    fun K50_android_cspActivaConComentarioAbrupto() =
        cspBloqueaHojaExterna("<!--><p>a</p>-->")

    @Test
    fun K50_android_cspActivaConTextoAntesDeHead() =
        cspBloqueaHojaExterna("<p>x</p><head></head>")

    @Test
    fun K50_android_controlSinCspLaHojaExternaSiLlegaAlInterceptor() {
        // Control de las pruebas anteriores: el mismo HTML SIN la CSP sí provoca la petición.
        mostrar("<html><head><title>control</title><link rel=\"stylesheet\" href=\"https://ejemplo.invalid/a.css\"></head><body>x</body></html>")
        assertTrue(
            "el control no llegó al interceptor: $bloqueadas",
            esperar { bloqueadas.any { it.contains("ejemplo.invalid") } },
        )
    }

    @Test
    fun K50_android_tocarEnlaceLlamaAlCallbackYNoNavega() {
        mostrar(
            "<html><head><title>inicio</title></head><body style=\"margin:0\">" +
                "<a href=\"https://ejemplo.org/destino\" style=\"display:block;width:100%;height:600px\">ir</a>" +
                "</body></html>",
        )
        val wv = webView()
        assertTrue(esperar { enUi { wv.title } == "inicio" })
        Thread.sleep(500)
        val urlAntes = enUi { wv.url }
        fun toque(accion: Int, t: Long) = enUi {
            val e = MotionEvent.obtain(t, t, accion, wv.width / 2f, 100f, 0)
            wv.dispatchTouchEvent(e)
            e.recycle()
        }
        val t0 = SystemClock.uptimeMillis()
        toque(MotionEvent.ACTION_DOWN, t0)
        Thread.sleep(80)
        toque(MotionEvent.ACTION_UP, SystemClock.uptimeMillis())
        assertTrue("el callback no recibió el enlace", esperar { enlaces.contains("https://ejemplo.org/destino") })
        Thread.sleep(500)
        assertEquals("inicio", enUi { wv.title })
        assertEquals(urlAntes, enUi { wv.url })
    }

    @Test
    fun K50_android_procesoDeRenderCaidoAvisaYNoCierraLaApp() {
        mostrar("<html><body>x</body></html>")
        val wv = webView()
        val cliente = enUi { wv.webViewClient }
        val devuelto = enUi { cliente.onRenderProcessGone(wv, null) }
        assertTrue(devuelto)
        assertEquals(1, fallos.size)
    }

    @Test
    fun K50_android_caidaRealDelProcesoDeRenderNoCierraLaApp() {
        mostrar("<html><head><title>vivo</title></head><body>x</body></html>")
        val wv = webView()
        assertTrue(esperar { enUi { wv.title } == "vivo" })
        regla.runOnUiThread { wv.loadUrl("chrome://crash") }
        assertTrue("alFallar no se llamó tras la caída real", esperar(20_000) { fallos.isNotEmpty() })
        // La prueba sigue ejecutándose: el proceso de la app no murió.
        assertTrue(fallos.size >= 1)
    }
}
