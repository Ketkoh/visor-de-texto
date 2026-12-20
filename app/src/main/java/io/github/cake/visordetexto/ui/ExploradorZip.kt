package io.github.cake.visordetexto.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.cake.visordetexto.IndiceExplorador
import io.github.cake.visordetexto.core.formatearTamano
import io.github.cake.visordetexto.core.zip.ElementoCarpeta
import io.github.cake.visordetexto.core.zip.EntradaZip
import io.github.cake.visordetexto.core.zip.MigaZip
import io.github.cake.visordetexto.core.zip.contenidoDeCarpeta
import io.github.cake.visordetexto.core.zip.migasDe

/*
 * K-ola6 (Z1): explorador de carpetas de un ZIP. Muestra las migas, el resumen y el contenido de la carpeta
 * actual (contenidoDeCarpeta de K-49). No extrae nada: abrir y copiar se delegan en quien lo usa.
 */

/**
 * Explorador de un ZIP con estado controlado.
 *
 * @param nombreZip nombre del ZIP; es la raíz de las migas.
 * @param ruta carpeta que se muestra ("" = raíz).
 * @param indice índice leído en segundo plano por quien llama.
 * @param filtroVisible muestra el campo de Buscar, que filtra por nombre la carpeta actual.
 * @param alIrA entra a una carpeta o vuelve a una miga.
 * @param alAbrir abre un archivo (lo extrae quien llama).
 * @param alGuardarCopia guarda una copia de un archivo (pulsación larga o menú de la fila).
 * @param alVerComoTabla muestra la tabla clásica de LectorZip.
 */
@Composable
fun ExploradorZip(
    nombreZip: String,
    ruta: String,
    indice: IndiceExplorador,
    filtroVisible: Boolean,
    filtro: String,
    alCambiarFiltro: (String) -> Unit,
    alCerrarFiltro: () -> Unit,
    orden: OrdenZip,
    alCambiarOrden: (OrdenZip) -> Unit,
    alIrA: (String) -> Unit,
    alAbrir: (EntradaZip) -> Unit,
    alGuardarCopia: (EntradaZip) -> Unit,
    alVerComoTabla: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Atrás con el filtro abierto lo cierra (se declara aquí, después del de la pantalla: tiene prioridad).
    BackHandler(enabled = filtroVisible) { alCerrarFiltro() }
    Column(modifier = modifier.fillMaxSize().testTag("explorador_zip")) {
        Migas(nombreZip, ruta, alIrA)
        HorizontalDivider()
        when (indice) {
            IndiceExplorador.Cargando -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Text("Leyendo el índice del ZIP…", modifier = Modifier.padding(top = 12.dp))
                }
            }
            is IndiceExplorador.Error -> Column(Modifier.fillMaxSize().padding(24.dp)) {
                Text(indice.motivo, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = alVerComoTabla) { Text("Ver como tabla") }
            }
            is IndiceExplorador.Listo -> ContenidoExplorador(
                indice, ruta, filtroVisible, filtro, alCambiarFiltro, orden, alCambiarOrden,
                alIrA, alAbrir, alGuardarCopia, alVerComoTabla,
            )
        }
    }
}

@Composable
private fun Migas(nombreZip: String, ruta: String, alIrA: (String) -> Unit) {
    // La raíz se rotula "Raíz": el nombre del ZIP ya está en la barra superior. TalkBack sí lo nombra.
    val migas = remember(ruta) { listOf(MigaZip(TEXTO_MIGA_RAIZ, "")) + migasDe(ruta) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp)
            .testTag("migas_zip"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        migas.forEachIndexed { i, m ->
            val actual = i == migas.lastIndex
            val nombreHablado = if (i == 0) "raíz de $nombreZip" else m.nombre
            if (i > 0) Text("›", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.clearAndSetSemantics { })
            if (actual) {
                Text(
                    m.nombre,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                        .semantics {
                            heading()
                            contentDescription = "Carpeta actual: $nombreHablado"
                        },
                )
            } else {
                TextButton(
                    onClick = { alIrA(m.ruta) },
                    modifier = Modifier.semantics { contentDescription = "Ir a " + if (i == 0) "la $nombreHablado" else m.nombre }.testTag("miga_$i"),
                ) { Text(m.nombre, maxLines = 1) }
            }
        }
    }
}

@Composable
private fun ContenidoExplorador(
    indice: IndiceExplorador.Listo,
    ruta: String,
    filtroVisible: Boolean,
    filtro: String,
    alCambiarFiltro: (String) -> Unit,
    orden: OrdenZip,
    alCambiarOrden: (OrdenZip) -> Unit,
    alIrA: (String) -> Unit,
    alAbrir: (EntradaZip) -> Unit,
    alGuardarCopia: (EntradaZip) -> Unit,
    alVerComoTabla: () -> Unit,
) {
    val elementos = remember(indice, ruta, orden) { ordenarElementosZip(contenidoDeCarpeta(indice.entradas, ruta), orden) }
    val visibles = remember(elementos, filtro) { filtrarElementosZip(elementos, filtro) }
    val resumen = remember(indice) { resumenZip(indice.entradas) }
    Column(Modifier.fillMaxSize()) {
        FranjaAvisos(indice.avisos, titulo = tituloObservacionesZip(indice.avisos.size))
        if (filtroVisible) {
            OutlinedTextField(
                value = filtro,
                onValueChange = alCambiarFiltro,
                label = { Text("Filtrar por nombre en esta carpeta") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).testTag("filtro_zip"),
            )
        }
        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth().testTag("lista_zip")) {
            item {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    TextoConAyuda(resumen, TemaAyuda.EXPLORADOR_ZIP, modifier = Modifier.testTag("resumen_zip"))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = alVerComoTabla, modifier = Modifier.testTag("ver_como_tabla")) { Text("Ver como tabla") }
                        Spacer(Modifier.weight(1f))
                        val siguiente = OrdenZip.entries[(orden.ordinal + 1) % OrdenZip.entries.size]
                        TextButton(
                            onClick = { alCambiarOrden(siguiente) },
                            modifier = Modifier
                                .semantics { contentDescription = "Ordenado por ${orden.etiqueta}. Cambiar a ${siguiente.etiqueta}" }
                                .testTag("orden_zip"),
                        ) { Text("Orden: ${orden.etiqueta}") }
                    }
                }
            }
            if (visibles.isEmpty()) {
                item {
                    Text(
                        if (elementos.isEmpty()) "Esta carpeta está vacía." else "Ningún elemento coincide con el filtro.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
            items(visibles, key = { it.ruta + "|" + (it as? ElementoCarpeta.Archivo)?.entrada?.posicion }) { e ->
                when (e) {
                    is ElementoCarpeta.Subcarpeta -> FilaCarpeta(e) { alIrA(e.ruta) }
                    is ElementoCarpeta.Archivo -> FilaArchivo(e, { alAbrir(e.entrada) }, { alGuardarCopia(e.entrada) })
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
            }
        }
    }
}

@Composable
private fun FilaCarpeta(e: ElementoCarpeta.Subcarpeta, alPulsar: () -> Unit) {
    val advertencia = e.insegura
    val colorNombre = if (advertencia) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .combinedClickable(role = Role.Button, onClick = alPulsar)
            .semantics(mergeDescendants = true) { contentDescription = descripcionElementoZip(e) }
            .testTag("carpeta_${e.nombre}")
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconoCarpeta(if (advertencia) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f).clearAndSetSemantics { }) {
            Text(e.nombre, color = colorNombre, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                if (advertencia) "Advertencia: rutas que intentan salir de la carpeta · ${textoElementos(e.elementos)}" else textoElementos(e.elementos),
                style = MaterialTheme.typography.bodySmall,
                color = if (advertencia) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FilaArchivo(e: ElementoCarpeta.Archivo, alAbrir: () -> Unit, alGuardarCopia: () -> Unit) {
    var menu by rememberSaveable(e.ruta, e.entrada.posicion) { mutableStateOf(false) }
    val obs = textoObservaciones(e.entrada)
    val detalle = buildString {
        if (!e.entrada.carpeta) append(formatearTamano(e.entrada.sinComprimir.coerceAtLeast(0L)))
        if (e.entrada.fecha.isNotEmpty()) {
            if (isNotEmpty()) append(" · ")
            append(e.entrada.fecha)
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .combinedClickable(
                role = Role.Button,
                onClick = alAbrir,
                onLongClick = { menu = true },
                onLongClickLabel = "Más opciones",
            )
            .semantics(mergeDescendants = true) { contentDescription = descripcionElementoZip(e) }
            .testTag("archivo_${e.nombre}")
            .padding(start = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconoArchivo(MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f).clearAndSetSemantics { }) {
            Text(e.nombre, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (detalle.isNotEmpty()) {
                Text(detalle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (obs != null) {
                Text(
                    "Observaciones: $obs",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("observaciones_${e.nombre}"),
                )
            }
        }
        Box {
            TextButton(
                onClick = { menu = true },
                modifier = Modifier
                    .size(48.dp)
                    .semantics { contentDescription = "Opciones de ${e.nombre}" }
                    .testTag("opciones_${e.nombre}"),
            ) { Text("⋮", modifier = Modifier.clearAndSetSemantics { }) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Abrir") }, onClick = {
                    menu = false
                    alAbrir()
                })
                DropdownMenuItem(
                    text = { Text("Guardar una copia") },
                    onClick = {
                        menu = false
                        alGuardarCopia()
                    },
                    modifier = Modifier.testTag("menu_guardar_copia"),
                )
            }
        }
    }
}

/** Carpeta dibujada (sin recursos de imagen). Decorativa: no se lee. */
@Composable
private fun IconoCarpeta(color: Color) {
    Canvas(modifier = Modifier.size(24.dp).clearAndSetSemantics { }) {
        val w = size.width
        val h = size.height
        drawRoundRect(color, topLeft = Offset(w * 0.08f, h * 0.18f), size = Size(w * 0.4f, h * 0.2f), cornerRadius = CornerRadius(w * 0.05f))
        drawRoundRect(color, topLeft = Offset(w * 0.08f, h * 0.28f), size = Size(w * 0.84f, h * 0.56f), cornerRadius = CornerRadius(w * 0.08f))
    }
}

/** Hoja dibujada (sin recursos de imagen). Decorativa: no se lee. */
@Composable
private fun IconoArchivo(color: Color) {
    Canvas(modifier = Modifier.size(24.dp).clearAndSetSemantics { }) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color,
            topLeft = Offset(w * 0.2f, h * 0.1f),
            size = Size(w * 0.6f, h * 0.8f),
            cornerRadius = CornerRadius(w * 0.06f),
            style = Stroke(width = w * 0.08f),
        )
        for (k in 0..2) {
            val y = h * (0.35f + 0.15f * k)
            drawLine(color, Offset(w * 0.32f, y), Offset(w * 0.68f, y), strokeWidth = w * 0.06f)
        }
    }
}

/** Fila superior de la tabla clásica: vuelve al explorador. */
@Composable
fun BarraVerExplorador(alVolver: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.End,
    ) {
        TextButton(onClick = alVolver, modifier = Modifier.testTag("ver_como_explorador")) { Text("Ver como explorador") }
    }
}
