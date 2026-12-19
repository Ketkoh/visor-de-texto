package io.github.cake.visordetexto.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/*
 * K-ola5: botón "(i)" y su diálogo. El texto sale siempre de [TextosAyuda]: título, frase corta y detalle.
 */

/**
 * Botón "(i)". TalkBack lo anuncia como "Información sobre <etiqueta>, botón". Área táctil de 48 dp.
 */
@Composable
fun BotonAyuda(etiqueta: String, alPulsar: () -> Unit, modifier: Modifier = Modifier) {
    val descripcion = descripcionAyuda(etiqueta)
    TextButton(
        onClick = alPulsar,
        modifier = modifier
            .widthIn(min = 48.dp)
            .heightIn(min = 48.dp)
            .semantics { contentDescription = descripcion },
    ) {
        // El "(i)" visible no se lee: TalkBack anuncia solo la descripción.
        Text("(i)", fontWeight = FontWeight.SemiBold, modifier = Modifier.clearAndSetSemantics { })
    }
}

/** Diálogo de ayuda: título, la frase corta y el detalle formal. */
@Composable
fun DialogoAyuda(ayuda: TextosAyuda.Ayuda, alCerrar: () -> Unit) {
    AlertDialog(
        onDismissRequest = alCerrar,
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        title = { Text(ayuda.titulo) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).testTag("dialogo_ayuda"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(ayuda.corto, style = MaterialTheme.typography.bodyLarge)
                Text(ayuda.detalle, style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = { TextButton(onClick = alCerrar) { Text("Cerrar") } },
    )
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