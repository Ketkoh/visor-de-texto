package io.github.cake.visordetexto.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.cake.visordetexto.core.EstadoBusqueda

/**
 * Panel de búsqueda (K-17b). Estilo K-35: paleta café, botones de esquina 4 dp, Siguiente y Cancelar
 * solo de texto, sin bordes de "contorno" (que es solo para separadores decorativos).
 *
 * DESVIACIÓN AUTORIZADA (consolidado K-35 §4): se agregan [busquedaHabilitada] y [mensajeNoDisponible]
 * para poder deshabilitar Buscar y Siguiente y mostrar el aviso cuando la codificación no es
 * compatible. Con sus valores por defecto la barra se comporta como antes. No cambian textos,
 * callbacks ni la lógica de estados.
 */
@Composable
fun BarraBusqueda(
    consulta: String,
    alCambiarConsulta: (String) -> Unit,
    ignorarMayusculas: Boolean,
    alCambiarIgnorar: (Boolean) -> Unit,
    estado: EstadoBusqueda,
    alBuscar: () -> Unit,
    alSiguiente: () -> Unit,
    alCancelar: () -> Unit,
    busquedaHabilitada: Boolean = true,
    mensajeNoDisponible: String? = null,
    modifier: Modifier = Modifier,
    // K-ola5: en la vista de bloques el resultado es un bloque, no una línea.
    textoEncontrada: (Long) -> String = { "Encontrado en la línea ${formatearMiles(it)}" },
) {
    val buscando = estado is EstadoBusqueda.Buscando
    val esquema = MaterialTheme.colorScheme
    val formaBoton = RoundedCornerShape(4.dp)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = consulta,
                onValueChange = alCambiarConsulta,
                label = { Text("Buscar en el archivo") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { alBuscar() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = esquema.primary,
                    unfocusedBorderColor = esquema.onSurfaceVariant,
                    focusedLabelColor = esquema.primary,
                    unfocusedLabelColor = esquema.onSurfaceVariant,
                    cursorColor = esquema.primary,
                ),
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(onClick = alBuscar, enabled = busquedaHabilitada, shape = formaBoton) { Text("Buscar") }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = ignorarMayusculas,
                onCheckedChange = alCambiarIgnorar,
                colors = CheckboxDefaults.colors(
                    checkedColor = esquema.primary,
                    uncheckedColor = esquema.onSurfaceVariant,
                    checkmarkColor = esquema.onPrimary,
                ),
            )
            Text(
                "Ignorar mayúsculas (solo A–Z)",
                style = MaterialTheme.typography.bodyMedium,
                color = esquema.onSurface,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = alSiguiente,
                enabled = busquedaHabilitada && !buscando,
                shape = formaBoton,
            ) { Text("Siguiente") }
            if (buscando) {
                TextButton(onClick = alCancelar, shape = formaBoton) { Text("Cancelar") }
            }
        }

        if (mensajeNoDisponible != null) {
            TextoEstado(mensajeNoDisponible)
        }

        when (estado) {
            EstadoBusqueda.Inactiva -> Unit
            EstadoBusqueda.Buscando -> {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Buscando…", style = MaterialTheme.typography.bodyMedium, color = esquema.onSurface)
                }
            }
            is EstadoBusqueda.Encontrada -> TextoEstado(textoEncontrada(estado.linea))
            is EstadoBusqueda.EncontradaSinLineaAun -> TextoEstado("Encontrado más adelante; espera a que termine el índice")
            EstadoBusqueda.LlegoAlFinal -> TextoEstado("Llegó al final. Pulsa Siguiente para volver al inicio")
            EstadoBusqueda.NoEncontrada -> TextoEstado("Sin resultados")
            EstadoBusqueda.Cancelada -> TextoEstado("Búsqueda cancelada")
            is EstadoBusqueda.Error -> TextoEstado(estado.mensaje)
        }
        Spacer(modifier = Modifier.height(4.dp))
    }
}

/** Texto de estado de la búsqueda: mismo contenido de siempre, con la tipografía y el color del tema. */
@Composable
private fun TextoEstado(texto: String) {
    Text(
        text = texto,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(top = 4.dp),
    )
}

internal fun formatearMiles(n: Long): String {
    if (n == 0L) return "0"
    val negativo = n < 0L
    var restante = if (negativo) n else -n
    val resultado = StringBuilder()
    var digitosEnGrupo = 0
    while (restante < 0L) {
        if (digitosEnGrupo == 3) {
            resultado.append('.')
            digitosEnGrupo = 0
        }
        val digito = -(restante % 10L)
        resultado.append(('0'.code + digito.toInt()).toChar())
        restante /= 10L
        digitosEnGrupo++
    }
    if (negativo) resultado.append('-')
    return resultado.reverse().toString()
}