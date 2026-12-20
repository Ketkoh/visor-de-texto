package io.github.cake.visordetexto.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/*
 * K-ola5 / K-52: botón de información y su diálogo. El texto sale siempre de [TextosAyuda]: frase corta,
 * límites destacados (siempre visibles) y el detalle formal plegado en "Más detalles".
 */

/** Título del recuadro de límites del diálogo de ayuda. */
const val TITULO_LIMITES = "Ten en cuenta"

/** Texto del botón que despliega el detalle. */
const val TEXTO_MAS_DETALLES = "Más detalles"

/**
 * Botón de información (glifo "i" en un círculo). TalkBack lo anuncia como "Información sobre <etiqueta>,
 * botón". Área táctil de 48 dp.
 */
@Composable
fun BotonAyuda(etiqueta: String, alPulsar: () -> Unit, modifier: Modifier = Modifier) {
    val descripcion = descripcionAyuda(etiqueta)
    IconButton(
        onClick = alPulsar,
        modifier = modifier
            .widthIn(min = 48.dp)
            .heightIn(min = 48.dp)
            .semantics { contentDescription = descripcion },
    ) {
        Glifo(::dibujarInfo, MaterialTheme.colorScheme.primary, Modifier.clearAndSetSemantics { }, tamano = 22.dp)
    }
}

/**
 * Diálogo de ayuda: ícono del tema y título; la frase corta; los límites en un recuadro destacado; y el
 * detalle formal, plegado, que se abre con "Más detalles".
 */
@Composable
fun DialogoAyuda(ayuda: TextosAyuda.Ayuda, alCerrar: () -> Unit) {
    val tema = TextosAyuda.todos.entries.firstOrNull { it.value == ayuda }?.key
    var detalleAbierto by rememberSaveable(ayuda.titulo) { mutableStateOf(false) }
    val giro by animateFloatAsState(if (detalleAbierto) 180f else 0f, label = "giroDetalle")
    AlertDialog(
        onDismissRequest = alCerrar,
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        icon = {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Glifo(tema?.let { glifoTema(it) } ?: ::dibujarInfo, MaterialTheme.colorScheme.primary)
            }
        },
        title = { Text(ayuda.titulo, textAlign = TextAlign.Center) },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .animateContentSize()
                    .testTag("dialogo_ayuda"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(ayuda.corto, style = MaterialTheme.typography.bodyLarge)
                if (ayuda.limites.isNotEmpty()) RecuadroLimites(ayuda.limites)
                TextButton(
                    onClick = { detalleAbierto = !detalleAbierto },
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .semantics { stateDescription = if (detalleAbierto) "Abierto" else "Cerrado" }
                        .testTag("mas_detalles"),
                ) {
                    Text(TEXTO_MAS_DETALLES)
                    Spacer(modifier = Modifier.width(4.dp))
                    Glifo(::dibujarFlechaAbajo, MaterialTheme.colorScheme.primary, Modifier.rotate(giro), tamano = 18.dp)
                }
                AnimatedVisibility(
                    visible = detalleAbierto,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    Text(
                        ayuda.detalle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = alCerrar) { Text("Cerrar") } },
    )
}

/** Recuadro "Ten en cuenta": los límites como lista corta, con el color de advertencia del tema. */
@Composable
fun RecuadroLimites(limites: List<String>, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(12.dp))
            .padding(12.dp)
            .testTag("recuadro_limites"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics { heading() }) {
            Glifo(::dibujarAdvertencia, MaterialTheme.colorScheme.error, Modifier.clearAndSetSemantics { }, tamano = 20.dp)
            Spacer(modifier = Modifier.width(8.dp))
            Text(TITULO_LIMITES, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error)
        }
        for (l in limites) {
            Row {
                Text("•", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(end = 8.dp).clearAndSetSemantics { })
                Text(l, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

/** Flecha hacia abajo (desplegar). */
fun dibujarFlechaAbajo(escena: DrawScope, color: Color, trazo: Stroke, u: Float) {
    val r = Path().apply { moveTo(6f * u, 9f * u); lineTo(12f * u, 15f * u); lineTo(18f * u, 9f * u) }
    escena.drawPath(r, color = color, style = trazo)
}

/**
 * Texto explicativo corto seguido de su botón "(i)", que abre el detalle de [tema]. Reemplaza a los
 * párrafos largos fijos de los paneles.
 */
@Composable
fun TextoConAyuda(
    texto: String,
    tema: TemaAyuda,
    modifier: Modifier = Modifier,
    etiqueta: String = TextosAyuda.de(tema).titulo,
) {
    var abierto by rememberSaveable { mutableStateOf(false) }
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            texto,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).padding(end = 4.dp),
        )
        BotonAyuda(etiqueta = etiqueta, alPulsar = { abierto = true })
    }
    if (abierto) DialogoAyuda(TextosAyuda.de(tema)) { abierto = false }
}

/** Texto de la acción del Snackbar que muestra el aviso completo de un guardado. */
const val ACCION_VER = "Ver"

/** K-52: texto de la acción del Snackbar que abre en el visor el archivo recién guardado. */
const val ACCION_ABRIR = "Abrir"

/**
 * K-52: true si tras este mensaje conviene ofrecer "Abrir": fue un guardado correcto ("Guardado como…"),
 * no hay un aviso escondido que mostrar con "Ver" (tiene prioridad) y se conoce el destino.
 * En modo "Información detallada" el aviso ya va completo en el propio texto ("Guardado como X. <aviso>",
 * sin detalle), así que no queda nada escondido y también se ofrece "Abrir".
 */
fun ofreceAbrirGuardado(texto: String, detalle: String?, hayDestino: Boolean): Boolean =
    hayDestino && detalle == null && texto.startsWith("Guardado como")

/**
 * K-52: como [mostrarMensaje], pero si [ofreceAbrirGuardado] lo permite agrega la acción "Abrir", que llama a
 * [alAbrir]. Devuelve el detalle si el usuario pulsó "Ver" (igual que [mostrarMensaje]).
 */
suspend fun mostrarMensajeGuardado(
    snackbar: SnackbarHostState,
    texto: String,
    detalle: String?,
    alAbrir: (() -> Unit)?,
): String? {
    if (!ofreceAbrirGuardado(texto, detalle, alAbrir != null)) return mostrarMensaje(snackbar, texto, detalle)
    snackbar.currentSnackbarData?.dismiss()
    val r = snackbar.showSnackbar(texto, actionLabel = ACCION_ABRIR, duration = SnackbarDuration.Long)
    if (r == SnackbarResult.ActionPerformed) alAbrir?.invoke()
    return null
}

/**
 * Muestra [texto] en el Snackbar. Si hay [detalle] (un guardado con avisos en modo básico), agrega la
 * acción "Ver" y una duración larga para que dé tiempo a pulsarla.
 *
 * @return el [detalle] si el usuario pulsó "Ver"; `null` en otro caso.
 */
suspend fun mostrarMensaje(snackbar: SnackbarHostState, texto: String, detalle: String?): String? {
    if (detalle == null) {
        snackbar.showSnackbar(texto)
        return null
    }
    val r = snackbar.showSnackbar(texto, actionLabel = ACCION_VER, duration = SnackbarDuration.Long)
    return if (r == SnackbarResult.ActionPerformed) detalle else null
}