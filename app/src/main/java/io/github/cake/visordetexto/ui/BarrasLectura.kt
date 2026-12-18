package io.github.cake.visordetexto.ui

import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/*
 * K-ola5: barras del modo lectura. Arriba: volver al inicio, nombre del archivo y Buscar. Abajo: Leer en
 * voz alta, Aa (ajustes de lectura), Análisis y Herramientas.
 */

/** Altura de la barra superior. */
val ALTO_BARRA_LECTURA = 56.dp

/**
 * true mientras haya un lector de pantalla con exploración táctil (TalkBack, por ejemplo). Se observa
 * con un oyente: si se activa o desactiva con la app abierta, el valor cambia sin reiniciar.
 */
@Composable
fun rememberLectorPantallaActivo(): Boolean {
    val contexto = LocalContext.current
    val gestor = remember(contexto) {
        contexto.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
    }
    var activo by remember(gestor) { mutableStateOf(gestor?.isTouchExplorationEnabled == true) }
    DisposableEffect(gestor) {
        val oyente = AccessibilityManager.TouchExplorationStateChangeListener { activo = it }
        gestor?.addTouchExplorationStateChangeListener(oyente)
        activo = gestor?.isTouchExplorationEnabled == true
        onDispose { gestor?.removeTouchExplorationStateChangeListener(oyente) }
    }
    return activo
}

/**
 * Barra superior del modo lectura (sin el título de la app). [buscarVisible] = la vista admite búsqueda
 * (TEXTO y BLOQUES); [buscarHabilitado] = se puede buscar ahora.
 */
@Composable
fun BarraSuperiorLectura(
    nombre: String?,
    alVolver: () -> Unit,
    buscarVisible: Boolean,
    buscarHabilitado: Boolean,
    alBuscar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(ALTO_BARRA_LECTURA)
            .padding(start = 4.dp, end = 4.dp)
            .testTag("barra_superior_lectura"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconoBarra(descripcion = "Volver al inicio", onClick = alVolver, dibujo = ::dibujarVolver)
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = nombre ?: "Archivo sin nombre",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).testTag("nombre_archivo"),
        )
        if (buscarVisible) {
            IconoBarra(
                descripcion = "Buscar en el archivo",
                onClick = alBuscar,
                enabled = buscarHabilitado,
                dibujo = ::dibujarLupa,
            )
        }
    }
}

/**
 * Barra inferior del modo lectura. "Leer en voz alta" se ve opaca si no está disponible, pero se puede
 * tocar: entonces [alLeerNoDisponible] muestra el motivo.
 */
@Composable
fun BarraInferiorLectura(
    leer: EstadoHerramienta?,
    alLeer: () -> Unit,
    alLeerNoDisponible: (String) -> Unit,
    alAjustes: () -> Unit,
    botonAnalisis: (@Composable () -> Unit)?,
    alHerramientas: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().height(ALTO_BARRA_LECTURA).padding(horizontal = 4.dp).testTag("barra_inferior_lectura"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceAround,
    ) {
        val disponible = leer?.disponible == true
        val descripcionLeer = if (leer == null) "Leer en voz alta" else descripcionHerramienta(leer)
        val motivo = leer?.motivo
        TextButton(
            onClick = { if (disponible) alLeer() else alLeerNoDisponible(motivo ?: "No disponible para este archivo.") },
            modifier = Modifier
                .semantics {
                    contentDescription = descripcionLeer
                    if (!disponible && motivo != null) stateDescription = motivo
                }
                .testTag("boton_leer"),
        ) {
            Text("Leer en voz alta", modifier = if (disponible) Modifier else Modifier.alpha(ALFA_NO_DISPONIBLE))
        }
        TextButton(
            onClick = alAjustes,
            modifier = Modifier.semantics { contentDescription = "Ajustes de lectura" }.testTag("boton_ajustes"),
        ) { Text("Aa") }
        if (botonAnalisis != null) {
            Box { botonAnalisis() }
        }
        TextButton(onClick = alHerramientas, modifier = Modifier.testTag("boton_herramientas")) { Text("Herramientas") }
    }
}

/**
 * Acción con glifo de línea fina, dibujado con Canvas (no se agrega material-icons-extended). El texto
 * accesible es [descripcion].
 */
@Composable
fun IconoBarra(
    descripcion: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    dibujo: DrawScope.(color: Color, trazo: Stroke, u: Float) -> Unit,
) {
    val base = MaterialTheme.colorScheme.onSurface
    val color = if (enabled) base else base.copy(alpha = ALFA_NO_DISPONIBLE)
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.semantics { contentDescription = descripcion },
    ) {
        Canvas(modifier = Modifier.size(24.dp)) {
            val u = size.width / 24f
            dibujo(color, Stroke(width = 1.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round), u)
        }
    }
}

/** Flecha hacia la izquierda (Volver al inicio). Rejilla de 24. */
fun dibujarVolver(escena: DrawScope, color: Color, trazo: Stroke, u: Float) {
    val ruta = Path().apply {
        moveTo(11f * u, 5f * u)
        lineTo(4f * u, 12f * u)
        lineTo(11f * u, 19f * u)
        moveTo(4.5f * u, 12f * u)
        lineTo(20f * u, 12f * u)
    }
    escena.drawPath(path = ruta, color = color, style = trazo)
}

/** Lupa (Buscar en el archivo). */
fun dibujarLupa(escena: DrawScope, color: Color, trazo: Stroke, u: Float) {
    escena.drawCircle(color = color, radius = 5.8f * u, center = Offset(10.5f * u, 10.5f * u), style = trazo)
    escena.drawLine(color, Offset(14.8f * u, 14.8f * u), Offset(20f * u, 20f * u), strokeWidth = trazo.width, cap = StrokeCap.Round)
}
