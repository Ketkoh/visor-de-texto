package io.github.cake.visordetexto.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.cake.visordetexto.core.EstadoBusqueda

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
    modifier: Modifier = Modifier,
) {
    val buscando = estado is EstadoBusqueda.Buscando

    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = consulta,
                onValueChange = alCambiarConsulta,
                label = { Text("Buscar en el archivo") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { alBuscar() }),
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(onClick = alBuscar) { Text("Buscar") }
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedButton(onClick = alSiguiente, enabled = !buscando) { Text("Siguiente") }
            if (buscando) {
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(onClick = alCancelar) { Text("Cancelar") }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = ignorarMayusculas, onCheckedChange = alCambiarIgnorar)
            Text("Ignorar mayúsculas (solo A–Z)")
        }

        when (estado) {
            EstadoBusqueda.Inactiva -> Unit
            EstadoBusqueda.Buscando -> {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Buscando…")
                }
            }
            is EstadoBusqueda.Encontrada -> Text("Encontrado en la línea ${formatearMiles(estado.linea)}", modifier = Modifier.padding(top = 4.dp))
            is EstadoBusqueda.EncontradaSinLineaAun -> Text("Encontrado más adelante; espera a que termine el índice", modifier = Modifier.padding(top = 4.dp))
            EstadoBusqueda.LlegoAlFinal -> Text("Llegó al final. Pulsa Siguiente para volver al inicio", modifier = Modifier.padding(top = 4.dp))
            EstadoBusqueda.NoEncontrada -> Text("Sin resultados", modifier = Modifier.padding(top = 4.dp))
            EstadoBusqueda.Cancelada -> Text("Búsqueda cancelada", modifier = Modifier.padding(top = 4.dp))
            is EstadoBusqueda.Error -> Text(estado.mensaje, modifier = Modifier.padding(top = 4.dp))
        }
        Spacer(modifier = Modifier.height(4.dp))
    }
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

