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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import io.github.cake.visordetexto.core.analisis.muestraSegura

/** Línea fija del panel: la seguridad se dice siempre como reducción de riesgo. */
const val TEXTO_REDUCCION_RIESGO =
    "Reducción de riesgo: el análisis busca señales conocidas; no garantiza que el archivo sea seguro. " +
        "La app nunca ejecuta scripts ni macros ni abre enlaces."

const val TEXTO_SIN_HALLAZGOS = "No se encontraron señales de riesgo conocidas."

const val TEXTO_ANALISIS_PARCIAL =
    "El análisis es parcial; revisa los avisos informativos."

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
 * Si el análisis no está disponible, el botón queda deshabilitado.
 */
@Composable
fun BotonAnalisis(estado: EstadoAnalisis, alAbrir: () -> Unit) {
    if (estado is EstadoAnalisis.Inactivo) return
    val alertas = (estado as? EstadoAnalisis.Listo)?.let { cantidadAlertas(it.resultado) } ?: 0
    val descripcion = when {
        estado is EstadoAnalisis.NoDisponible -> "Análisis no disponible"
        estado is EstadoAnalisis.Analizando -> "Análisis de riesgo, en curso"
        alertas > 0 -> "Análisis de riesgo, $alertas para revisar"
        else -> "Análisis de riesgo"
    }
    Box {
        TextButton(
            // Solo se abre con un resultado; durante el análisis o sin él, el clic no hace nada.
            onClick = { if (estado is EstadoAnalisis.Listo) alAbrir() },
            enabled = estado !is EstadoAnalisis.NoDisponible,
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

/**
 * Panel "Análisis de riesgo" (K-07r): diálogo con los hallazgos agrupados por gravedad.
 *
 * K-ola5: sin [detallado], PELIGRO y PRECAUCIÓN se ven siempre y los INFORMATIVO quedan en el
 * desplegable "Ver N avisos informativos"; con [detallado] se ven todos desplegados. Ningún hallazgo
 * se pierde: solo cambia si está plegado. La explicación larga pasa al botón "(i)".
 */
@Composable
fun PanelAnalisis(resultado: ResultadoAnalisis, detallado: Boolean = true, alCerrar: () -> Unit) {
    var desplegados by rememberSaveable { mutableStateOf(false) }
    val grupos = agruparHallazgos(resultado.hallazgos)
    val verInformativos = informativosDesplegados(detallado, desplegados)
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
                TextoConAyuda(texto = TEXTO_REDUCCION_RIESGO, tema = TemaAyuda.ANALISIS, etiqueta = "Análisis de riesgo")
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
                    for (g in listOf(Gravedad.PELIGRO, Gravedad.PRECAUCION)) {
                        GrupoHallazgos(g, grupos.principales.filter { it.gravedad == g })
                    }
                    if (grupos.informativos.isNotEmpty()) {
                        if (!detallado) {
                            TextButton(
                                onClick = { desplegados = !desplegados },
                                modifier = Modifier.testTag("desplegar_informativos"),
                            ) {
                                Text(if (desplegados) "Ocultar avisos informativos" else textoVerInformativos(grupos.informativos.size))
                            }
                        }
                        if (verInformativos) GrupoHallazgos(Gravedad.INFORMATIVO, grupos.informativos)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = alCerrar) { Text("Cerrar") } },
    )
}

@Composable
private fun GrupoHallazgos(g: Gravedad, grupo: List<Hallazgo>) {
    if (grupo.isEmpty()) return
    Text(
        "${etiquetaGravedad(g)} (${grupo.size})",
        style = MaterialTheme.typography.titleSmall,
        color = colorGravedad(g),
    )
    for (h in grupo) FilaHallazgo(h)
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
            "${etiquetaGravedad(h.gravedad)}: ${muestraSegura(h.titulo, 60)}$sufijo",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
        )
        Text(muestraSegura(h.detalle, 300), style = MaterialTheme.typography.bodyMedium)
        h.ubicacion?.let {
            Text(
                "Ubicación: ${muestraSegura(it, 120)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        h.muestra?.let {
            Text(it, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
        }
    }
}
