package io.github.cake.visordetexto.ui

import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Badge
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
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
    // K-ola6: dentro de un ZIP la flecha vuelve a la carpeta o al ZIP, no al inicio.
    descripcionVolver: String = "Volver al inicio",
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = ALTO_BARRA_LECTURA)
            .padding(start = 4.dp, end = 4.dp)
            .testTag("barra_superior_lectura"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconoBarra(descripcion = descripcionVolver, onClick = alVolver, dibujo = ::dibujarVolver)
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
 * Barra inferior del modo lectura: cuatro botones del mismo ancho, cada uno con ícono y etiqueta corta
 * de una línea (con elipsis si no cabe). La altura crece con la letra del sistema (mínimo 56 dp), así
 * que con la fuente al 200 % ningún botón se sale de la pantalla. "Leer" se ve opaco si no está
 * disponible, pero se puede tocar: entonces [alLeerNoDisponible] muestra el motivo.
 *
 * @param botonAnalisis recibe el modificador con el peso de su casilla; `null` deja la casilla vacía.
 */
@Composable
fun BarraInferiorLectura(
    leer: EstadoHerramienta?,
    alLeer: () -> Unit,
    alLeerNoDisponible: (String) -> Unit,
    alAjustes: () -> Unit,
    botonAnalisis: (@Composable (Modifier) -> Unit)?,
    alHerramientas: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = ALTO_BARRA_LECTURA)
            .padding(horizontal = 4.dp)
            .testTag("barra_inferior_lectura"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val disponible = leer?.disponible == true
        val descripcionLeer = if (leer == null) "Leer en voz alta" else descripcionHerramienta(leer)
        val motivo = leer?.motivo
        BotonBarraInferior(
            etiqueta = "Leer",
            descripcion = descripcionLeer,
            onClick = { if (disponible) alLeer() else alLeerNoDisponible(motivo ?: "No disponible para este archivo.") },
            dibujo = ::dibujarAltavoz,
            atenuado = !disponible,
            estado = if (!disponible) motivo else null,
            modifier = Modifier.weight(1f).testTag("boton_leer"),
        )
        BotonBarraInferior(
            etiqueta = "Ajustes",
            descripcion = "Ajustes de lectura",
            onClick = alAjustes,
            dibujo = ::dibujarLetras,
            modifier = Modifier.weight(1f).testTag("boton_ajustes"),
        )
        if (botonAnalisis != null) {
            botonAnalisis(Modifier.weight(1f))
        } else {
            Spacer(modifier = Modifier.weight(1f))
        }
        BotonBarraInferior(
            etiqueta = "Herramientas",
            descripcion = "Herramientas",
            onClick = alHerramientas,
            dibujo = ::dibujarCuadricula,
            modifier = Modifier.weight(1f).testTag("boton_herramientas"),
        )
    }
}

/**
 * Botón de la barra inferior: ícono arriba y etiqueta corta abajo, en una sola línea con elipsis.
 * [descripcion] es el texto completo que anuncia el lector de pantalla.
 *
 * @param atenuado se dibuja al 38 % pero sigue respondiendo al toque (para mostrar un motivo).
 * @param habilitado false = no responde al toque.
 * @param estado texto de estado accesible (por ejemplo, el motivo de no disponible).
 * @param insignia número que se muestra sobre el ícono; 0 = sin insignia.
 * @param cargando muestra un indicador pequeño en lugar del ícono.
 */
@Composable
fun BotonBarraInferior(
    etiqueta: String,
    descripcion: String,
    onClick: () -> Unit,
    dibujo: DrawScope.(color: Color, trazo: Stroke, u: Float) -> Unit,
    modifier: Modifier = Modifier,
    atenuado: Boolean = false,
    habilitado: Boolean = true,
    estado: String? = null,
    insignia: Int = 0,
    cargando: Boolean = false,
    tagInsignia: String? = null,
    tagCargando: String? = null,
) {
    val base = MaterialTheme.colorScheme.primary
    val color = if (atenuado || !habilitado) base.copy(alpha = ALFA_NO_DISPONIBLE) else base
    Column(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clickable(enabled = habilitado, role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = descripcion
                if (estado != null) stateDescription = estado
            }
            .padding(horizontal = 2.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (cargando) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp).then(if (tagCargando != null) Modifier.testTag(tagCargando) else Modifier),
                    strokeWidth = 2.dp,
                )
            } else {
                Canvas(modifier = Modifier.size(24.dp)) {
                    val u = size.width / 24f
                    dibujo(color, Stroke(width = 1.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round), u)
                }
            }
            if (insignia > 0) {
                Badge(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 12.dp, y = (-4).dp)
                        .then(if (tagInsignia != null) Modifier.testTag(tagInsignia) else Modifier),
                ) { Text(insignia.toString()) }
            }
        }
        Text(
            text = etiqueta,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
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

/** Altavoz con ondas (Leer en voz alta). */
fun dibujarAltavoz(escena: DrawScope, color: Color, trazo: Stroke, u: Float) {
    val cuerpo = Path().apply {
        moveTo(4f * u, 9.5f * u)
        lineTo(8f * u, 9.5f * u)
        lineTo(12.5f * u, 5.5f * u)
        lineTo(12.5f * u, 18.5f * u)
        lineTo(8f * u, 14.5f * u)
        lineTo(4f * u, 14.5f * u)
        close()
    }
    escena.drawPath(path = cuerpo, color = color, style = trazo)
    escena.drawArc(
        color = color, startAngle = -45f, sweepAngle = 90f, useCenter = false,
        topLeft = Offset(11f * u, 8.5f * u), size = Size(7f * u, 7f * u), style = trazo,
    )
    escena.drawArc(
        color = color, startAngle = -50f, sweepAngle = 100f, useCenter = false,
        topLeft = Offset(9.5f * u, 4.5f * u), size = Size(12f * u, 15f * u), style = trazo,
    )
}

/** Una "A" grande y una pequeña (Ajustes de lectura). */
fun dibujarLetras(escena: DrawScope, color: Color, trazo: Stroke, u: Float) {
    val ruta = Path().apply {
        // A grande
        moveTo(2.5f * u, 20f * u)
        lineTo(8.5f * u, 4f * u)
        lineTo(14.5f * u, 20f * u)
        moveTo(5f * u, 14f * u)
        lineTo(12f * u, 14f * u)
        // a pequeña
        moveTo(14.5f * u, 20f * u)
        lineTo(18f * u, 11f * u)
        lineTo(21.5f * u, 20f * u)
        moveTo(16f * u, 16.5f * u)
        lineTo(20f * u, 16.5f * u)
    }
    escena.drawPath(path = ruta, color = color, style = trazo)
}

/** Escudo (Análisis de riesgo). */
fun dibujarEscudo(escena: DrawScope, color: Color, trazo: Stroke, u: Float) {
    val ruta = Path().apply {
        moveTo(12f * u, 3f * u)
        lineTo(19.5f * u, 6f * u)
        lineTo(19.5f * u, 11.5f * u)
        cubicTo(19.5f * u, 16f * u, 16f * u, 19.5f * u, 12f * u, 21f * u)
        cubicTo(8f * u, 19.5f * u, 4.5f * u, 16f * u, 4.5f * u, 11.5f * u)
        lineTo(4.5f * u, 6f * u)
        close()
    }
    escena.drawPath(path = ruta, color = color, style = trazo)
}

/** Cuatro cuadros (Herramientas). */
fun dibujarCuadricula(escena: DrawScope, color: Color, trazo: Stroke, u: Float) {
    val lado = 6.5f * u
    for (x in listOf(4f, 13.5f)) {
        for (y in listOf(4f, 13.5f)) {
            escena.drawRoundRect(
                color = color, topLeft = Offset(x * u, y * u), size = Size(lado, lado),
                cornerRadius = CornerRadius(1.5f * u), style = trazo,
            )
        }
    }
}

/** Lupa (Buscar en el archivo). */
fun dibujarLupa(escena: DrawScope, color: Color, trazo: Stroke, u: Float) {
    escena.drawCircle(color = color, radius = 5.8f * u, center = Offset(10.5f * u, 10.5f * u), style = trazo)
    escena.drawLine(color, Offset(14.8f * u, 14.8f * u), Offset(20f * u, 20f * u), strokeWidth = trazo.width, cap = StrokeCap.Round)
}
