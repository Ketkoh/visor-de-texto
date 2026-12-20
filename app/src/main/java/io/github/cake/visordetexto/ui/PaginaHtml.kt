package io.github.cake.visordetexto.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/*
 * K-ola6 (H1, H2): selector "Texto | Página", aviso compacto de la vista de página y diálogo de enlaces.
 */

/**
 * Selector de vista de un HTML. "Texto" es la vista de bloques (búsqueda, narrador y análisis); "Página" es el
 * diseño original en el WebView aislado de K-50.
 */
@Composable
fun SelectorVistaHtml(
    modo: ModoHtml,
    alCambiar: (ModoHtml) -> Unit,
    modifier: Modifier = Modifier,
    compacto: Boolean = false,
) {
    // Compacto (horizontal): menos margen y el ancho lo decide quien llama, para dejar sitio a la página.
    val base = if (compacto) {
        modifier.padding(start = 16.dp, end = 8.dp)
    } else {
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
    }
    SingleChoiceSegmentedButtonRow(
        modifier = base.testTag("selector_vista_html"),
    ) {
        val opciones = listOf(ModoHtml.TEXTO to "Texto", ModoHtml.PAGINA to "Página")
        opciones.forEachIndexed { i, (m, etiqueta) ->
            SegmentedButton(
                selected = modo == m,
                onClick = { if (modo != m) alCambiar(m) },
                shape = SegmentedButtonDefaults.itemShape(index = i, count = opciones.size),
                modifier = Modifier.testTag(if (m == ModoHtml.TEXTO) "modo_texto" else "modo_pagina"),
            ) { Text(etiqueta) }
        }
    }
}

/** Texto que se muestra sobre la página cuando no hay nada que avisar. */
const val TEXTO_PAGINA_SIN_AVISOS = "Vista sin JavaScript ni cargas externas."

/** Aviso compacto de la vista de página con su "(i)" (tema [TemaAyuda.VISTA_PAGINA_HTML]). */
@Composable
fun AvisoVistaPagina(texto: String?, modifier: Modifier = Modifier, unaLinea: Boolean = false) {
    if (!unaLinea) {
        TextoConAyuda(
            texto = texto ?: TEXTO_PAGINA_SIN_AVISOS,
            tema = TemaAyuda.VISTA_PAGINA_HTML,
            modifier = modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp).testTag("aviso_vista_pagina"),
        )
        return
    }
    // Horizontal: una sola línea (TalkBack lee el texto completo aunque se recorte) y el mismo "(i)".
    var abierto by rememberSaveable { mutableStateOf(false) }
    val ayuda = TextosAyuda.de(TemaAyuda.VISTA_PAGINA_HTML)
    Row(
        modifier = modifier.padding(end = 8.dp).testTag("aviso_vista_pagina"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            texto ?: TEXTO_PAGINA_SIN_AVISOS,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 4.dp),
        )
        BotonAyuda(etiqueta = ayuda.titulo, alPulsar = { abierto = true })
    }
    if (abierto) DialogoAyuda(ayuda) { abierto = false }
}

/**
 * Diálogo de un enlace tocado en la vista de página (H2). Nada se abre sin pasar por aquí: muestra la URL
 * completa (seleccionable), deja copiarla y abrirla fuera de la app solo si es http, https o mailto.
 */
@Composable
fun DialogoEnlace(
    url: String,
    alCopiar: () -> Unit,
    alAbrir: () -> Unit,
    alCancelar: () -> Unit,
) {
    val accion = accionEnlace(url)
    AlertDialog(
        onDismissRequest = alCancelar,
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        title = { Text("Enlace") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).testTag("dialogo_enlace"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(TEXTO_DIALOGO_ENLACE, style = MaterialTheme.typography.bodyMedium)
                SelectionContainer {
                    Text(url, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.testTag("url_enlace"))
                }
                if (accion == AccionEnlace.NO_PERMITIDO) {
                    Text("Este tipo de enlace no se abre desde la aplicación; puedes copiarlo.", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                if (accion != AccionEnlace.NO_PERMITIDO) {
                    TextButton(onClick = alAbrir, modifier = Modifier.testTag("abrir_enlace")) {
                        Text(if (accion == AccionEnlace.CORREO) "Abrir en la app de correo" else "Abrir en el navegador")
                    }
                }
                TextButton(onClick = alCopiar, modifier = Modifier.testTag("copiar_enlace")) { Text("Copiar enlace") }
            }
        },
        dismissButton = { TextButton(onClick = alCancelar) { Text("Cancelar") } },
    )
}

/** Fila con un texto de estado de la vista de página (preparando, motivo de no disponible). */
@Composable
fun EstadoVistaPagina(texto: String, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth().padding(16.dp)) {
        Text(texto, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
