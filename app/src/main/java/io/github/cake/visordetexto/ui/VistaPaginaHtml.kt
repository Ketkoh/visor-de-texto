package io.github.cake.visordetexto.ui

import android.webkit.WebView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.AndroidView
import io.github.cake.visordetexto.android.cargarHtmlEnWebViewSeguro
import io.github.cake.visordetexto.android.configurarWebViewSeguro
import io.github.cake.visordetexto.android.destruirWebViewSeguro
import io.github.cake.visordetexto.android.webViewTextZoomPara

/** Descripción de accesibilidad de la vista de página. */
const val DESCRIPCION_VISTA_PAGINA_HTML: String =
    "Vista de página del HTML con su diseño original, sin scripts ni cargas externas"

/**
 * Muestra [html] (ya preparado con `prepararHtmlParaPagina`) como página en un WebView aislado.
 *
 * No decide cuándo se muestra. Los enlaces no navegan: se entregan a [alTocarEnlace]. Si el
 * proceso de render se cae se avisa a [alFallar] y la app no se cierra. El tema oscuro de la app
 * no se aplica a la página. [alBloquearRecurso] recibe cada URL vaciada por el interceptor.
 */
@Composable
fun VistaPaginaHtml(
    html: String,
    tamanoLetraSp: Float,
    alTocarEnlace: (String) -> Unit,
    alFallar: () -> Unit,
    modifier: Modifier = Modifier,
    alBloquearRecurso: (String) -> Unit = {},
) {
    val tocar by rememberUpdatedState(alTocarEnlace)
    val fallar by rememberUpdatedState(alFallar)
    val bloquear by rememberUpdatedState(alBloquearRecurso)
    val ultimoHtml = remember { mutableStateOf<String?>(null) }

    AndroidView(
        modifier = modifier.semantics { contentDescription = DESCRIPCION_VISTA_PAGINA_HTML },
        factory = { contexto ->
            WebView(contexto).also { wv ->
                configurarWebViewSeguro(
                    wv,
                    alTocarEnlace = { tocar(it) },
                    alFallar = { fallar() },
                    alBloquear = { bloquear(it) },
                )
                wv.contentDescription = DESCRIPCION_VISTA_PAGINA_HTML
            }
        },
        update = { wv ->
            if (ultimoHtml.value != html) {
                ultimoHtml.value = html
                cargarHtmlEnWebViewSeguro(wv, html, tamanoLetraSp)
            } else {
                wv.settings.textZoom = webViewTextZoomPara(tamanoLetraSp)
            }
        },
        onRelease = { wv -> destruirWebViewSeguro(wv) },
    )
}
