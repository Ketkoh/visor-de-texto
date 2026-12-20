package io.github.cake.visordetexto.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.cake.visordetexto.core.analisis.muestraSegura
import io.github.cake.visordetexto.core.recientes.Reciente

/*
 * K-ola5: pantalla de inicio (sin archivo abierto). Sin barra de título: arriba el botón "Abrir
 * archivo" y debajo los archivos recientes.
 */

const val TEXTO_RECIENTES_VACIO = "Los archivos que abras aparecerán aquí."

/** K-52: formatos que abre la app, bajo el botón "Abrir archivo". */
const val TEXTO_FORMATOS = "PDF, DOCX, XLSX, PPTX, ODT, ODS, ODP, EPUB, RTF, HTML, Markdown, TXT, CSV, JSON, XML y ZIP"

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
    alAjustes: (() -> Unit)? = null,
) {
    var ayudaRecientes by rememberSaveable { mutableStateOf(false) }
    // K-51: "Acerca de" ocupa el lugar del inicio; Atrás (botón o gesto) vuelve aquí.
    var acercaDe by rememberSaveable { mutableStateOf(false) }
    // K-52: fundido entre el inicio y "Acerca de".
    Crossfade(targetState = acercaDe, animationSpec = tween(DURACION_FUNDIDO_MS), label = "inicioAcercaDe") { verAcercaDe ->
    if (verAcercaDe) {
        PantallaAcercaDe(alVolver = { acercaDe = false }, modifier = modifier)
    } else {
    Column(modifier = modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        // K-52: el logo arriba, centrado, en lugar de la leyenda de abajo.
        Spacer(modifier = Modifier.height(24.dp))
        LogoGafas(modifier = Modifier.align(Alignment.CenterHorizontally).size(width = 128.dp, height = 56.dp))
        Spacer(modifier = Modifier.height(20.dp))
        Button(
            onClick = alAbrir,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).testTag("boton_abrir_archivo"),
        ) {
            Glifo(::dibujarCarpeta, MaterialTheme.colorScheme.onPrimary, Modifier.clearAndSetSemantics { })
            Spacer(modifier = Modifier.width(12.dp))
            Text("Abrir archivo", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            TEXTO_FORMATOS,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().testTag("texto_formatos"),
        )
        Spacer(modifier = Modifier.height(24.dp))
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
                    // K-52: al quitar un reciente, los demás se deslizan en lugar de saltar.
                    FilaReciente(r, alAbrir = { alAbrirReciente(r) }, alQuitar = { alQuitarReciente(r) }, modifier = Modifier.animateItem())
                }
            }
        }
        // K-52: sin la leyenda "Gratuito · sin anuncios · sin Internet" (ahora está en "Acerca de").
        Row(modifier = Modifier.align(Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                onClick = { acercaDe = true },
                modifier = Modifier
                    .padding(vertical = 8.dp)
                    .heightIn(min = 48.dp)
                    .testTag("boton_acerca_de"),
            ) {
                Glifo(::dibujarInfo, MaterialTheme.colorScheme.primary, Modifier.clearAndSetSemantics { }, tamano = 20.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Acerca de")
            }
            // K-56: Ajustes también desde el inicio (sin archivo abierto), para poder activar el bloqueo.
            if (alAjustes != null) {
                TextButton(
                    onClick = alAjustes,
                    modifier = Modifier
                        .padding(vertical = 8.dp)
                        .heightIn(min = 48.dp)
                        .testTag("boton_ajustes_inicio"),
                ) { Text("Ajustes") }
            }
        }
    }
    }
    }
    if (ayudaRecientes) DialogoAyuda(TextosAyuda.RECIENTES) { ayudaRecientes = false }
}

/** Fila de un reciente: tocar abre; mantener presionado o el botón "X" lo quita de la lista. */
@Composable
private fun FilaReciente(r: Reciente, alAbrir: () -> Unit, alQuitar: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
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
