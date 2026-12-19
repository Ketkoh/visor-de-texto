package io.github.cake.visordetexto.android

import android.annotation.SuppressLint
import android.os.Build
import android.view.View
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.ByteArrayInputStream
import kotlin.math.roundToInt

/** Tamaño de letra (sp) que corresponde a un `textZoom` de 100 %. */
private const val WEBVIEW_TAMANO_BASE_SP = 16f

/** Convierte el tamaño de letra elegido (sp) en `textZoom` (porcentaje), limitado a 50..300. */
internal fun webViewTextZoomPara(tamanoLetraSp: Float): Int {
    if (!tamanoLetraSp.isFinite() || tamanoLetraSp <= 0f) return 100
    return (tamanoLetraSp / WEBVIEW_TAMANO_BASE_SP * 100f).roundToInt().coerceIn(50, 300)
}

/** Respuesta vacía (204) con la que se contesta toda petición que no sea `data:`. */
private fun webViewRespuestaVacia(): WebResourceResponse =
    WebResourceResponse("text/plain", "UTF-8", 204, "No Content", emptyMap(), ByteArrayInputStream(ByteArray(0)))

/** `true` si la URL es `data:` o la página base (`about:`), las únicas que se dejan pasar. */
internal fun webViewUrlPermitida(url: String): Boolean {
    val u = url.trimStart().lowercase()
    return u.startsWith("data:") || u.startsWith("about:")
}

/**
 * Cliente del WebView aislado (K-50): vacía toda petición que no sea `data:`, no navega nunca
 * (pasa el enlace a [alTocarEnlace]) y evita que la app se cierre si cae el proceso de render.
 */
internal class ClienteWebViewAislado(
    private val alTocarEnlace: (String) -> Unit,
    private val alFallar: () -> Unit,
    private val alBloquear: (String) -> Unit,
) : WebViewClient() {

    override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
        val url = request?.url?.toString() ?: return webViewRespuestaVacia()
        if (webViewUrlPermitida(url)) return null
        alBloquear(url)
        return webViewRespuestaVacia()
    }

    @Deprecated("Variante anterior a API 24; se mantiene por coherencia.")
    override fun shouldInterceptRequest(view: WebView?, url: String?): WebResourceResponse? {
        if (url != null && webViewUrlPermitida(url)) return null
        if (url != null) alBloquear(url)
        return webViewRespuestaVacia()
    }

    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
        request?.url?.toString()?.let(alTocarEnlace)
        return true
    }

    @Deprecated("Variante anterior a API 24; se mantiene por coherencia.")
    override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
        url?.let(alTocarEnlace)
        return true
    }

    override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
        alFallar()
        return true
    }
}

/**
 * Configura [webView] para mostrar HTML no confiable con la mayor contención posible (K-50):
 * sin JavaScript, sin acceso a archivos ni a `content://`, sin red, sin permisos y sin navegar.
 * Es una reducción de riesgo, no una garantía.
 *
 * @param alTocarEnlace recibe la URL de cada enlace tocado; la vista no navega.
 * @param alFallar se llama si el proceso de render del WebView se cae.
 * @param alBloquear se llama con cada URL que el interceptor contesta vacía (útil para pruebas).
 */
@SuppressLint("SetJavaScriptEnabled")
@Suppress("DEPRECATION")
fun configurarWebViewSeguro(
    webView: WebView,
    alTocarEnlace: (String) -> Unit = {},
    alFallar: () -> Unit = {},
    alBloquear: (String) -> Unit = {},
) {
    with(webView.settings) {
        javaScriptEnabled = false
        allowFileAccess = false
        allowContentAccess = false
        allowFileAccessFromFileURLs = false
        allowUniversalAccessFromFileURLs = false
        blockNetworkLoads = true
        blockNetworkImage = true
        domStorageEnabled = false
        databaseEnabled = false
        setGeolocationEnabled(false)
        saveFormData = false
        setSupportMultipleWindows(false)
        javaScriptCanOpenWindowsAutomatically = false
        mediaPlaybackRequiresUserGesture = true
        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) safeBrowsingEnabled = true
    }
    // Sin addJavascriptInterface y sin WebChromeClient: no hay permisos que conceder
    // (sin cliente, las solicitudes de permiso del WebView no se atienden).
    webView.webChromeClient = null
    webView.webViewClient = ClienteWebViewAislado(alTocarEnlace, alFallar, alBloquear)
    webView.isLongClickable = false
    webView.setOnLongClickListener { true }
    webView.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
}

/** Carga [html] sin URL base y aplica el `textZoom` que corresponde a [tamanoLetraSp]. */
fun cargarHtmlEnWebViewSeguro(webView: WebView, html: String, tamanoLetraSp: Float) {
    webView.settings.textZoom = webViewTextZoomPara(tamanoLetraSp)
    webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
}

/** Libera el WebView; llamar solo cuando ya no está en pantalla. */
fun destruirWebViewSeguro(webView: WebView) {
    webView.stopLoading()
    webView.webViewClient = WebViewClient()
    webView.removeAllViews()
    webView.destroy()
}
