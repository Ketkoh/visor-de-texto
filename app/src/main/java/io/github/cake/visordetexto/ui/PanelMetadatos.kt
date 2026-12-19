package io.github.cake.visordetexto.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.github.cake.visordetexto.EstadoMetadatos
import io.github.cake.visordetexto.core.analisis.muestraSegura
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.metadatos.InformeMetadatos

const val TEXTO_SIN_METADATOS = "No se encontraron metadatos."
const val TEXTO_METADATOS_NO_LEIDOS = "No se pudieron leer los metadatos de este archivo."
const val TEXTO_GUARDAR_COPIA = "Guardar copia sin metadatos"

/**
 * Panel "Metadatos del documento" (K-19): campos (etiqueta, valor y origen), observaciones con
 * viñetas y, si el formato lo permite, el botón para guardar una copia sin metadatos. La copia es una
 * reducción de riesgo, no una garantía, y el archivo original no se modifica.
 *
 * K-ola5: [formato] es el formato real del archivo, para la nota "En RTF no se puede guardar una copia
 * sin metadatos; solo se pueden ver." (ver [textoSoloVerMetadatos]). La explicación va en el "(i)".
 */
@Composable
fun PanelMetadatos(
    estado: EstadoMetadatos,
    alGuardarCopia: () -> Unit,
    alCerrar: () -> Unit,
    formato: FormatoDocumento? = null,
) {
    AlertDialog(
        onDismissRequest = alCerrar,
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        title = { Text("Metadatos del documento") },
        text = {
            Column(
                modifier = Modifier.testTag("panel_metadatos").verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TextoConAyuda(texto = TextosAyuda.METADATOS.corto, tema = TemaAyuda.METADATOS)
                when (estado) {
                    is EstadoMetadatos.Cargando -> CircularProgressIndicator(modifier = Modifier.testTag("indicador_metadatos"))
                    is EstadoMetadatos.NoDisponible -> Text(TEXTO_METADATOS_NO_LEIDOS, style = MaterialTheme.typography.bodyLarge)
                    is EstadoMetadatos.Listo -> ContenidoInforme(estado.informe, alGuardarCopia, formato)
                }
            }
        },
        confirmButton = { TextButton(onClick = alCerrar) { Text("Cerrar") } },
    )
}

@Composable
private fun ContenidoInforme(informe: InformeMetadatos, alGuardarCopia: () -> Unit, formato: FormatoDocumento?) {
    if (informe.campos.isEmpty()) {
        Text(TEXTO_SIN_METADATOS, style = MaterialTheme.typography.bodyLarge)
    } else {
        for (campo in informe.campos) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    campo.etiqueta,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(muestraSegura(campo.valor, 300), style = MaterialTheme.typography.bodyMedium)
                Text(
                    "Origen: ${muestraSegura(campo.origen, 120)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    if (informe.observaciones.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Observaciones", style = MaterialTheme.typography.titleSmall)
            for (o in informe.observaciones) {
                Text("• ${muestraSegura(o, 300)}", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    if (informe.sePuedeLimpiar) {
        Button(
            onClick = alGuardarCopia,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp).testTag("boton_copia_sin_metadatos"),
        ) { Text(TEXTO_GUARDAR_COPIA) }
    } else {
        Text(
            textoSoloVerMetadatos(formato),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
