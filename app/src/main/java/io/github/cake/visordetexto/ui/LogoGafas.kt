package io.github.cake.visordetexto.ui

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate

/*
 * K-52: logo de la app, misma geometría que el ícono (res/drawable/ic_launcher_foreground.xml): lentes
 * rectangulares de media montura (barra gruesa arriba, aro fino abajo) en perspectiva, con patillas hacia
 * atrás. Coordenadas en el lienzo de 108x108 del ícono; el logo recorta la caja que ocupan las gafas.
 */

/** Caja de las gafas en el lienzo de 108 (incluye el grosor de los trazos). */
private const val CAJA_X = 20.5f
private const val CAJA_Y = 36.5f
private const val CAJA_ANCHO = 71f
private const val CAJA_ALTO = 35f

/** Relación ancho/alto del logo, para dimensionarlo sin deformarlo. */
const val PROPORCION_LOGO = CAJA_ANCHO / CAJA_ALTO

/**
 * Logo monocromo (decorativo, sin descripción de accesibilidad). Se escala para caber en [modifier]
 * conservando la proporción [PROPORCION_LOGO] y se centra.
 */
@Composable
fun LogoGafas(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
) {
    Canvas(modifier = modifier) {
        val e = minOf(size.width / CAJA_ANCHO, size.height / CAJA_ALTO)
        val dx = (size.width - CAJA_ANCHO * e) / 2f
        val dy = (size.height - CAJA_ALTO * e) / 2f
        translate(left = dx - CAJA_X * e, top = dy - CAJA_Y * e) {
            scale(scale = e, pivot = androidx.compose.ui.geometry.Offset.Zero) {
                fun trazo(ancho: Float) = Stroke(width = ancho, cap = StrokeCap.Round, join = StrokeJoin.Round)
                // Patillas (detrás)
                drawPath(Path().apply { moveTo(23f, 46f); lineTo(58f, 39.2f); quadraticTo(61.5f, 38.6f, 62.5f, 41.8f) }, color, style = trazo(3.6f))
                drawPath(Path().apply { moveTo(79f, 54f); lineTo(86.5f, 47.6f); quadraticTo(88.5f, 46.6f, 88.6f, 50f) }, color, style = trazo(3.6f))
                // Aros finos de abajo
                drawPath(Path().apply {
                    moveTo(23.5f, 48f); lineTo(25.5f, 62.5f); quadraticTo(26f, 64.5f, 28f, 64.7f)
                    lineTo(46.5f, 66.6f); quadraticTo(48.6f, 66.8f, 48.8f, 64.7f); lineTo(49.8f, 50.5f)
                }, color, style = trazo(1.8f))
                drawPath(Path().apply {
                    moveTo(56.4f, 52.5f); lineTo(57.4f, 65f); quadraticTo(57.6f, 66.8f, 59.4f, 67f)
                    lineTo(76f, 68.6f); quadraticTo(77.8f, 68.8f, 78f, 67f); lineTo(79f, 55f)
                }, color, style = trazo(1.8f))
                // Barras gruesas de arriba y puente
                drawPath(Path().apply { moveTo(23f, 46.5f); lineTo(49.8f, 49.8f) }, color, style = trazo(5f))
                drawPath(Path().apply { moveTo(56f, 51f); lineTo(79f, 54.2f) }, color, style = trazo(4.6f))
                drawPath(Path().apply { moveTo(49.8f, 50.3f); quadraticTo(53f, 48.4f, 56f, 51.4f) }, color, style = trazo(3.4f))
            }
        }
    }
}
