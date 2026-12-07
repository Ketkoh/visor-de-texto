package io.github.cake.visordetexto.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.cake.visordetexto.android.EstadoNarrador

private val VELOCIDADES = listOf(0.75f to "0.75×", 1f to "1×", 1.25f to "1.25×", 1.5f to "1.5×")

/**
 * Barra compacta del narrador (K-23). Muestra "Leyendo 3 de 40" con botones de pausa o
 * reanudación y de detener, y un selector de velocidad. Con [EstadoNarrador.Inactivo] y
 * [EstadoNarrador.Listo] no dibuja nada. Con [EstadoNarrador.Error] muestra el mensaje.
 *
 * El índice del estado empieza en 0; el texto muestra el número humano (índice + 1).
 */
@Composable
fun ControlesNarrador(
    estado: EstadoNarrador,
    alPausar: () -> Unit,
    alReanudar: () -> Unit,
    alDetener: () -> Unit,
    alCambiarVelocidad: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (estado is EstadoNarrador.Inactivo || estado is EstadoNarrador.Listo) return
    var velocidad by remember { mutableFloatStateOf(1f) }
    Surface(
        modifier = modifier.fillMaxWidth().testTag("controles_narrador"),
        color = MaterialTheme.colorScheme.surfaceVariant,
        tonalElevation = 2.dp,
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            when (estado) {
                is EstadoNarrador.Error -> {
                    Text(estado.mensaje, color = MaterialTheme.colorScheme.error)
                    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                        BotonDetener(alDetener)
                    }
                }
                is EstadoNarrador.Preparando -> {
                    Text("Preparando la voz…")
                    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                        BotonDetener(alDetener)
                    }
                }
                else -> {
                    val hablando = estado as? EstadoNarrador.Hablando
                    val pausa = estado as? EstadoNarrador.EnPausa
                    val etiqueta = if (hablando != null) {
                        "Leyendo ${hablando.indiceFragmento + 1} de ${hablando.total}"
                    } else {
                        "En pausa ${pausa!!.indiceFragmento + 1} de ${pausa.total}"
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(etiqueta, modifier = Modifier.weight(1f))
                        if (hablando != null) {
                            TextButton(
                                onClick = alPausar,
                                modifier = Modifier
                                    .testTag("boton_pausa_narrador")
                                    .semantics { contentDescription = "Pausar la lectura en voz alta" },
                            ) { Text("Pausa") }
                        } else {
                            TextButton(
                                onClick = alReanudar,
                                modifier = Modifier
                                    .testTag("boton_pausa_narrador")
                                    .semantics { contentDescription = "Reanudar la lectura en voz alta" },
                            ) { Text("Reanudar") }
                        }
                        BotonDetener(alDetener)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for ((valor, texto) in VELOCIDADES) {
                            FilterChip(
                                selected = velocidad == valor,
                                onClick = {
                                    velocidad = valor
                                    alCambiarVelocidad(valor)
                                },
                                label = { Text(texto) },
                                modifier = Modifier.semantics {
                                    contentDescription = "Velocidad de lectura $texto"
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BotonDetener(alDetener: () -> Unit) {
    TextButton(
        onClick = alDetener,
        modifier = Modifier
            .testTag("boton_detener_narrador")
            .semantics { contentDescription = "Detener la lectura en voz alta" },
    ) { Text("Detener") }
}
