package io.github.cake.visordetexto.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.cake.visordetexto.R
import io.github.cake.visordetexto.core.analisis.muestraSegura
import io.github.cake.visordetexto.core.recientes.Reciente

/*
 * K-ola5: pantalla de inicio (sin archivo abierto). Sin barra de título: arriba el botón "Abrir
 * archivo" y debajo los archivos recientes.
 */

const val TEXTO_RECIENTES_VACIO = "Los archivos que abras aparecerán aquí."

/** Nombre que se muestra de un reciente (filtrado con muestraSegura: reducción de riesgo ante nombres raros). */
fun nombreReciente(r: Reciente): String = muestraSegura(r.nombre ?: "Archivo sin nombre", 80)

/** Formato que se muestra de un reciente. */
fun formatoReciente(r: Reciente): String = r.formato ?: "Texto"

/** Texto accesible del botón que quita un reciente. */
fun descripcionQuitarReciente(r: Reciente): String = "Quitar ${nombreReciente(r)} de recientes"

@Composable
fun PantallaInicio(
    recientes: List<Reciente>,
    alAbrir: () -> Unit,
    alAbrirReciente: (Reciente) -> Unit,
    alQuitarReciente: (Reciente) -> Unit,
    modifier: Modifier = Modifier,
) {
    var ayudaRecientes by rememberSaveable { mutableStateOf(false) }
    // K-51: "Acerca de" ocupa el lugar del inicio; Atrás (botón o gesto) vuelve aquí.
    var acercaDe by rememberSaveable { mutableStateOf(false) }
    if (acercaDe) {
        PantallaAcercaDe(alVolver = { acercaDe = false }, modifier = modifier)
        return
    }
    Column(modifier = modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = alAbrir,
            shape = RoundedCornerShape(4.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).testTag("boton_abrir_archivo"),
        ) {
            Text("Abrir archivo", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(modifier = Modifier.height(32.dp))
        // K-ola5 (P3): el "(i)" va junto al título y se ve siempre, haya o no archivos en la lista.
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                "Recientes",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.semantics { heading() },
            )
            BotonAyuda(etiqueta = TextosAyuda.RECIENTES.titulo, alPulsar = { ayudaRecientes = true })
        }
        Spacer(modifier = Modifier.height(8.dp))
        if (recientes.isEmpty()) {
            Text(
                TEXTO_RECIENTES_VACIO,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.weight(1f))
        } else {
            LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth().testTag("lista_recientes")) {
                items(recientes, key = { it.uri }) { r ->
                    FilaReciente(r, alAbrir = { alAbrirReciente(r) }, alQuitar = { alQuitarReciente(r) })
                }
            }
        }
        TextButton(
            onClick = { acercaDe = true },
            modifier = Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp).testTag("boton_acerca_de"),
        ) { Text("Acerca de") }
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            LogoGafas(modifier = Modifier.size(28.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.vacio_lema),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
    if (ayudaRecientes) DialogoAyuda(TextosAyuda.RECIENTES) { ayudaRecientes = false }
}

/** Fila de un reciente: tocar abre; mantener presionado o el botón "X" lo quita de la lista. */
@Composable
private fun FilaReciente(r: Reciente, alAbrir: () -> Unit, alQuitar: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 56.dp)
                .combinedClickable(
                    onClickLabel = "Abrir",
                    onLongClickLabel = "Quitar de recientes",
                    onLongClick = alQuitar,
                    onClick = alAbrir,
                )
                .testTag("reciente_" + r.uri)
                .padding(vertical = 8.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                nombreReciente(r),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                formatoReciente(r),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val descripcion = descripcionQuitarReciente(r)
        val color = MaterialTheme.colorScheme.onSurfaceVariant
        IconButton(onClick = alQuitar, modifier = Modifier.semantics { contentDescription = descripcion }) {
            Canvas(modifier = Modifier.size(18.dp)) {
                val u = size.width
                drawLine(color, Offset(0.15f * u, 0.15f * u), Offset(0.85f * u, 0.85f * u), strokeWidth = 0.1f * u, cap = StrokeCap.Round)
                drawLine(color, Offset(0.85f * u, 0.15f * u), Offset(0.15f * u, 0.85f * u), strokeWidth = 0.1f * u, cap = StrokeCap.Round)
            }
        }
    }
}
