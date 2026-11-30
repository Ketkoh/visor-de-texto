package io.github.cake.visordetexto.ui

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke

// Geometría del logo en el lienzo de 108x108 del ícono (K-35). La zona segura de 66 dp está
// centrada en (54,54): va de 21 a 87 en cada eje, y es la que se escala al tamaño pedido.
private const val ORIGEN = 21f
private const val ZONA_SEGURA = 66f
private const val TRAZO = 3.2f
private const val RADIO_LENTE = 13f

/**
 * Gafas de lectura en línea monocromática: trazo uniforme con terminaciones redondeadas y sin
 * relleno. Dibujadas con Canvas (sin PNG ni dependencias); es decorativo, por eso no tiene
 * descripción de accesibilidad. Misma geometría que el ícono de la app, escalada a [modifier]
 * (28 dp en la barra superior, 72 dp en la pantalla vacía).
 */
@Composable
fun LogoGafas(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
) {
    Canvas(modifier = modifier) {
        val escala = size.minDimension / ZONA_SEGURA
        fun p(x: Float, y: Float) = Offset((x - ORIGEN) * escala, (y - ORIGEN) * escala)
        val trazo = Stroke(width = TRAZO * escala, cap = StrokeCap.Round, join = StrokeJoin.Round)

        // Lentes
        drawCircle(color = color, radius = RADIO_LENTE * escala, center = p(40f, 54f), style = trazo)
        drawCircle(color = color, radius = RADIO_LENTE * escala, center = p(68f, 54f), style = trazo)

        // Puente: cuadrática (52,50) -> (56,50) con control (54;46,5), escrita como cúbica equivalente.
        val puente = Path().apply {
            val a = p(52f, 50f)
            val c1 = p(53.3333f, 47.6667f)
            val c2 = p(54.6667f, 47.6667f)
            val b = p(56f, 50f)
            moveTo(a.x, a.y)
            cubicTo(c1.x, c1.y, c2.x, c2.y, b.x, b.y)
        }
        drawPath(path = puente, color = color, style = trazo)

        // Patillas cortas (nacen sobre el borde de cada lente)
        drawLine(color, p(28.5f, 48f), p(23f, 45f), strokeWidth = trazo.width, cap = StrokeCap.Round)
        drawLine(color, p(79.5f, 48f), p(85f, 45f), strokeWidth = trazo.width, cap = StrokeCap.Round)
    }
}