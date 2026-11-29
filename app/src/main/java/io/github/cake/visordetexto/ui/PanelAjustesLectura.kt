package io.github.cake.visordetexto.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import io.github.cake.visordetexto.core.AjustesLectura
import java.util.Locale
import kotlin.math.roundToInt

// Posiciones intermedias de cada Slider (sin contar los dos extremos): 12..32 paso 2 -> 9; 1,0..2,0 paso 0,25 -> 3.
private const val PASOS_TAMANO =
    (AjustesLectura.TAMANO_FUENTE_MAX - AjustesLectura.TAMANO_FUENTE_MIN) / AjustesLectura.TAMANO_FUENTE_PASO - 1

private val PASOS_INTERLINEADO =
    ((AjustesLectura.INTERLINEADO_MAX - AjustesLectura.INTERLINEADO_MIN) / AjustesLectura.INTERLINEADO_PASO).roundToInt() - 1

/**
 * Panel "Ajustes de lectura" (K-18 / RF-09), con el mismo formato de diálogo que el panel de K-15.
 * No guarda estado propio: muestra [ajustes] y pide cada cambio con [onCambio], que lo aplica sobre
 * el estado vigente (AjustesViewModel.actualizar). Su apertura la controla quien lo llama; en
 * PantallaVisor va en rememberSaveable para que siga abierto al rotar.
 *
 * El panel conserva su propia presentación: los ajustes solo afectan al área de lectura.
 */
@Composable
fun PanelAjustesLectura(
    ajustes: AjustesLectura,
    onCambio: ((AjustesLectura) -> AjustesLectura) -> Unit,
    onCerrar: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCerrar,
        title = { Text("Ajustes de lectura") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                ControlDeslizante(
                    nombre = "Tamaño de fuente",
                    descripcionValor = "${ajustes.tamanoFuente} sp",
                    valor = ajustes.tamanoFuente.toFloat(),
                    rango = AjustesLectura.TAMANO_FUENTE_MIN.toFloat()..AjustesLectura.TAMANO_FUENTE_MAX.toFloat(),
                    posicionesIntermedias = PASOS_TAMANO,
                    onValor = { v -> onCambio { it.copy(tamanoFuente = v.roundToInt()) } },
                )
                ControlDeslizante(
                    nombre = "Interlineado",
                    descripcionValor = textoInterlineado(ajustes.interlineado),
                    valor = ajustes.interlineado,
                    rango = AjustesLectura.INTERLINEADO_MIN..AjustesLectura.INTERLINEADO_MAX,
                    posicionesIntermedias = PASOS_INTERLINEADO,
                    onValor = { v -> onCambio { it.copy(interlineado = v) } },
                )
                ControlInterruptor(
                    etiqueta = "Alto contraste",
                    activo = ajustes.altoContraste,
                    onCambio = { activo -> onCambio { it.copy(altoContraste = activo) } },
                )
                ControlInterruptor(
                    etiqueta = "Lectura biónica",
                    activo = ajustes.lecturaBionica,
                    onCambio = { activa -> onCambio { it.copy(lecturaBionica = activa) } },
                )
            }
        },
        confirmButton = { TextButton(onClick = onCerrar) { Text("Cerrar") } },
    )
}

/**
 * Slider con etiqueta visible "[nombre]: [descripcionValor]".
 *
 * Accesibilidad: el Slider lleva contentDescription = [nombre] (qué control es) y stateDescription =
 * [descripcionValor] (su valor con unidad, p. ej. "16 sp"), de modo que TalkBack anuncia, por
 * ejemplo, "Tamaño de fuente, 16 sp". Sin stateDescription anunciaría un porcentaje genérico. El
 * texto visible se excluye del árbol de accesibilidad para que no se lea dos veces lo mismo.
 */
@Composable
private fun ControlDeslizante(
    nombre: String,
    descripcionValor: String,
    valor: Float,
    rango: ClosedFloatingPointRange<Float>,
    posicionesIntermedias: Int,
    onValor: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Text(
            text = "$nombre: $descripcionValor",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.clearAndSetSemantics { },
        )
        Slider(
            value = valor,
            onValueChange = onValor,
            modifier = Modifier.semantics {
                contentDescription = nombre
                stateDescription = descripcionValor
            },
            valueRange = rango,
            steps = posicionesIntermedias,
        )
    }
}

/** Toda la fila es el control (área táctil amplia y un solo elemento para TalkBack); el Switch solo muestra el estado. */
@Composable
private fun ControlInterruptor(etiqueta: String, activo: Boolean, onCambio: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = activo, role = Role.Switch, onValueChange = onCambio)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = etiqueta, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
        Switch(checked = activo, onCheckedChange = null)
    }
}

/** 1.25 -> "1,25" (coma decimal al estilo español, como el separador de miles de formatearNumero). */
private fun textoInterlineado(valor: Float): String =
    String.format(Locale.forLanguageTag("es"), "%.2f", valor)