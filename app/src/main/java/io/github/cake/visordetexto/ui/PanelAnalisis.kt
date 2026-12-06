package io.github.cake.visordetexto.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.cake.visordetexto.EstadoAnalisis
import io.github.cake.visordetexto.core.analisis.Gravedad
import io.github.cake.visordetexto.core.analisis.Hallazgo
import io.github.cake.visordetexto.core.analisis.ResultadoAnalisis

/** Línea fija del panel: la seguridad se dice siempre como reducción de riesgo. */
const val TEXTO_REDUCCION_RIESGO =
    "Reducción de riesgo: el análisis busca señales conocidas; no garantiza que el archivo sea seguro. " +
        "La app nunca ejecuta scripts ni macros ni abre enlaces."

const val TEXTO_SIN_HALLAZGOS = "No se encontraron señales de riesgo conocidas."

const val TEXTO_ANALISIS_PARCIAL =
    "El análisis fue parcial: no se pudo revisar todo el archivo. Lo que no aparece aquí no se revisó."

/** Cantidad de hallazgos de gravedad PRECAUCION o PELIGRO (la insignia del botón). */
fun cantidadAlertas(resultado: ResultadoAnalisis): Int =
    resultado.hallazgos.count { it.gravedad >= Gravedad.PRECAUCION }

/** Nombre de la gravedad en español, para mostrarlo como texto y no solo con color. */
fun etiquetaGravedad(g: Gravedad): String = when (g) {
    Gravedad.PELIGRO -> "Peligro"
    Gravedad.PRECAUCION -> "Precaución"
    Gravedad.INFORMATIVO -> "Informativo"
}

/**
 * Botón "Análisis" de la barra superior (K-07r). Con el análisis en curso muestra un indicador; al
 * terminar, una insignia con los hallazgos de gravedad PRECAUCION o PELIGRO (sin insignia si son 0).
 * Si el análisis no está disponible no se muestra nada.
 */
@Composable
fun BotonAnalisis(estado: EstadoAnalisis, alAbrir: () -> Unit) {
    if (estado is EstadoAnalisis.Inactivo || estado is EstadoAnalisis.NoDisponible) return
    val alertas = (estado as? EstadoAnalisis.Listo)?.let { cantidadAlertas(it.resultado) } ?: 0
    val descripcion = when {
        estado is EstadoAnalisis.Analizando -> "Análisis de riesgo, en curso"
        alertas > 0 -> "Análisis de riesgo, $alertas para revisar"
        else -> "Análisis de riesgo"
    }
    Box {
        TextButton(
            onClick = alAbrir,
            modifier = Modifier.testTag("boton_analisis").semantics { contentDescription = descripcion },
        ) {
            Text("Análisis")
            if (estado is EstadoAnalisis.Analizando) {
                CircularProgressIndicator(
                    modifier = Modifier.padding(start = 8.dp).size(14.dp).testTag("indicador_analisis"),
                    strokeWidth = 2.dp,
                )
            }
        }
        if (alertas > 0) {
            Badge(modifier = Modifier.align(Alignment.TopEnd).testTag("insignia_analisis")) {
                Text(alertas.toString())
            }
        }
    }
}

/** Panel "Análisis de riesgo" (K-07r): diálogo con los hallazgos agrupados por gravedad. */
@Composable
fun PanelAnalisis(resultado: ResultadoAnalisis, alCerrar: () -> Unit) {
    AlertDialog(
        onDismissRequest = alCerrar,
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        title = { Text("Análisis de riesgo") },
        text = {
            Column(
                modifier = Modifier.testTag("panel_analisis").verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(TEXTO_REDUCCION_RIESGO, style = MaterialTheme.typography.bodyMedium)
                if (!resultado.completo) {
                    Text(
                        TEXTO_ANALISIS_PARCIAL,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                if (resultado.hallazgos.isEmpty()) {
                    Text(TEXTO_SIN_HALLAZGOS, style = MaterialTheme.typography.bodyLarge)
                } else {
                    for (g in listOf(Gravedad.PELIGRO, Gravedad.PRECAUCION, Gravedad.INFORMATIVO)) {
                        val grupo = resultado.hallazgos.filter { it.gravedad == g }
                        if (grupo.isEmpty()) continue
                        Text(
                            "${etiquetaGravedad(g)} (${grupo.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = colorGravedad(g),
                        )
                        for (h in grupo) FilaHallazgo(h)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = alCerrar) { Text("Cerrar") } },
    )
}

@Composable
private fun colorGravedad(g: Gravedad) = when (g) {
    Gravedad.PELIGRO -> MaterialTheme.colorScheme.error
    else -> MaterialTheme.colorScheme.onSurface
}

@Composable
private fun FilaHallazgo(h: Hallazgo) {
    Column(modifier = Modifier.fillMaxWidth()) {
        val sufijo = if (h.ocurrencias > 1) "  ×${h.ocurrencias}" else ""
        Text(
            "${etiquetaGravedad(h.gravedad)}: ${h.titulo}$sufijo",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
        )
        Text(h.detalle, style = MaterialTheme.typography.bodyMedium)
        h.ubicacion?.let {
            Text(
                "Ubicación: $it",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        h.muestra?.let {
            Text(it, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
        }
    }
}
