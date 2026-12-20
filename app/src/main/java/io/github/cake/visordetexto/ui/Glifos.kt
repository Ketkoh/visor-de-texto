package io.github.cake.visordetexto.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * K-52: glifos de línea fina (rejilla de 24, mismo trazo que la barra inferior de K-ola5). Se dibujan con
 * Canvas para no agregar material-icons-extended. Son decorativos: el texto accesible lo da quien los usa.
 */

/** K-52: duración de los fundidos entre pantallas (inicio, lector, "Acerca de"). */
const val DURACION_FUNDIDO_MS = 220

/** Firma común de los glifos: escena, color, trazo y unidad (1/24 del lado). */
typealias DibujoGlifo = DrawScope.(color: Color, trazo: Stroke, u: Float) -> Unit

/** Dibuja [dibujo] en un cuadrado de [tamano], sin semántica propia. */
@Composable
fun Glifo(dibujo: DibujoGlifo, color: Color, modifier: Modifier = Modifier, tamano: Dp = 24.dp) {
    Canvas(modifier = modifier.size(tamano)) {
        val u = size.width / 24f
        dibujo(color, Stroke(width = 1.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round), u)
    }
}

private fun DrawScope.ruta(color: Color, trazo: Stroke, u: Float, bloque: Path.(Float) -> Unit) {
    drawPath(Path().apply { bloque(u) }, color = color, style = trazo)
}

private fun DrawScope.punto(color: Color, x: Float, y: Float, u: Float) {
    drawCircle(color = color, radius = 1.2f * u, center = Offset(x * u, y * u))
}

/** "i" dentro de un círculo (información). */
fun dibujarInfo(escena: DrawScope, color: Color, trazo: Stroke, u: Float) = with(escena) {
    drawCircle(color = color, radius = 9f * u, center = Offset(12f * u, 12f * u), style = trazo)
    drawLine(color, Offset(12f * u, 11f * u), Offset(12f * u, 16.5f * u), strokeWidth = trazo.width, cap = StrokeCap.Round)
    punto(color, 12f, 7.6f, u)
}

/** Triángulo con signo de exclamación (límites conocidos). */
fun dibujarAdvertencia(escena: DrawScope, color: Color, trazo: Stroke, u: Float) = with(escena) {
    ruta(color, trazo, u) { moveTo(12f * it, 3.5f * it); lineTo(21f * it, 19.5f * it); lineTo(3f * it, 19.5f * it); close() }
    drawLine(color, Offset(12f * u, 9.5f * u), Offset(12f * u, 13.8f * u), strokeWidth = trazo.width, cap = StrokeCap.Round)
    punto(color, 12f, 16.6f, u)
}

/** Dos flechas opuestas (Convertir). */
fun dibujarConvertir(escena: DrawScope, color: Color, trazo: Stroke, u: Float) = with(escena) {
    ruta(color, trazo, u) {
        moveTo(4.5f * it, 8f * it); lineTo(18.5f * it, 8f * it)
        moveTo(15f * it, 4.5f * it); lineTo(18.5f * it, 8f * it); lineTo(15f * it, 11.5f * it)
        moveTo(19.5f * it, 16f * it); lineTo(5.5f * it, 16f * it)
        moveTo(9f * it, 12.5f * it); lineTo(5.5f * it, 16f * it); lineTo(9f * it, 19.5f * it)
    }
}

private fun Path.hoja(u: Float) {
    moveTo(6f * u, 3f * u); lineTo(14f * u, 3f * u); lineTo(19f * u, 8f * u); lineTo(19f * u, 21f * u); lineTo(6f * u, 21f * u); close()
    moveTo(14f * u, 3f * u); lineTo(14f * u, 8f * u); lineTo(19f * u, 8f * u)
}

/** Hoja con flecha hacia abajo (Guardar como PDF). */
fun dibujarGuardarPdf(escena: DrawScope, color: Color, trazo: Stroke, u: Float) = with(escena) {
    ruta(color, trazo, u) {
        hoja(it)
        moveTo(12.5f * it, 11f * it); lineTo(12.5f * it, 17.5f * it)
        moveTo(10f * it, 15f * it); lineTo(12.5f * it, 17.5f * it); lineTo(15f * it, 15f * it)
    }
}

/** Hoja con renglones (Información del archivo). */
fun dibujarDocumento(escena: DrawScope, color: Color, trazo: Stroke, u: Float) = with(escena) {
    ruta(color, trazo, u) {
        hoja(it)
        moveTo(9f * it, 12f * it); lineTo(16f * it, 12f * it)
        moveTo(9f * it, 15.5f * it); lineTo(16f * it, 15.5f * it)
        moveTo(9f * it, 18.5f * it); lineTo(13f * it, 18.5f * it)
    }
}

/** Varita con destello (Reparar caracteres). */
fun dibujarReparar(escena: DrawScope, color: Color, trazo: Stroke, u: Float) = with(escena) {
    ruta(color, trazo, u) {
        moveTo(4f * it, 20f * it); lineTo(14.5f * it, 9.5f * it)
        moveTo(17.5f * it, 3f * it); lineTo(17.5f * it, 9f * it)
        moveTo(14.5f * it, 6f * it); lineTo(20.5f * it, 6f * it)
        moveTo(19.5f * it, 13f * it); lineTo(19.5f * it, 16f * it)
        moveTo(18f * it, 14.5f * it); lineTo(21f * it, 14.5f * it)
    }
}

/** Flecha que vuelve (Deshacer reparación). */
fun dibujarDeshacer(escena: DrawScope, color: Color, trazo: Stroke, u: Float) = with(escena) {
    ruta(color, trazo, u) {
        moveTo(9f * it, 5.5f * it); lineTo(4f * it, 10.5f * it); lineTo(9f * it, 15.5f * it)
        moveTo(4.5f * it, 10.5f * it); lineTo(14f * it, 10.5f * it)
        cubicTo(17.5f * it, 10.5f * it, 20f * it, 13f * it, 20f * it, 15.8f * it)
        cubicTo(20f * it, 18.6f * it, 17.5f * it, 20.5f * it, 14.5f * it, 20.5f * it)
        lineTo(11f * it, 20.5f * it)
    }
}

/** Etiqueta (Metadatos). */
fun dibujarEtiqueta(escena: DrawScope, color: Color, trazo: Stroke, u: Float) = with(escena) {
    ruta(color, trazo, u) {
        moveTo(3.5f * it, 12f * it); lineTo(12f * it, 3.5f * it); lineTo(20.5f * it, 3.5f * it)
        lineTo(20.5f * it, 12f * it); lineTo(12f * it, 20.5f * it); close()
    }
    drawCircle(color = color, radius = 1.6f * u, center = Offset(16.2f * u, 7.8f * u), style = trazo)
}

/** Lápiz (Editar). */
fun dibujarLapiz(escena: DrawScope, color: Color, trazo: Stroke, u: Float) = with(escena) {
    ruta(color, trazo, u) {
        moveTo(4f * it, 20f * it); lineTo(4.6f * it, 15.8f * it); lineTo(15.5f * it, 4.9f * it)
        lineTo(19.1f * it, 8.5f * it); lineTo(8.2f * it, 19.4f * it); close()
        moveTo(13.3f * it, 7.1f * it); lineTo(16.9f * it, 10.7f * it)
    }
}

/** Bandeja con flecha hacia abajo (Guardar copia del archivo). */
fun dibujarDescargar(escena: DrawScope, color: Color, trazo: Stroke, u: Float) = with(escena) {
    ruta(color, trazo, u) {
        moveTo(12f * it, 3.5f * it); lineTo(12f * it, 14.5f * it)
        moveTo(7.5f * it, 10f * it); lineTo(12f * it, 14.5f * it); lineTo(16.5f * it, 10f * it)
        moveTo(4f * it, 15f * it); lineTo(4f * it, 20f * it); lineTo(20f * it, 20f * it); lineTo(20f * it, 15f * it)
    }
}

/** Candado (Privacidad y permisos). */
fun dibujarCandado(escena: DrawScope, color: Color, trazo: Stroke, u: Float) = with(escena) {
    drawRoundRect(
        color = color, topLeft = Offset(5f * u, 10.5f * u), size = Size(14f * u, 10f * u),
        cornerRadius = CornerRadius(2f * u), style = trazo,
    )
    ruta(color, trazo, u) {
        moveTo(8f * it, 10.5f * it); lineTo(8f * it, 7.5f * it)
        cubicTo(8f * it, 5f * it, 9.8f * it, 3.5f * it, 12f * it, 3.5f * it)
        cubicTo(14.2f * it, 3.5f * it, 16f * it, 5f * it, 16f * it, 7.5f * it)
        lineTo(16f * it, 10.5f * it)
    }
    punto(color, 12f, 15.5f, u)
}

/** Carpeta (Abrir archivo). */
fun dibujarCarpeta(escena: DrawScope, color: Color, trazo: Stroke, u: Float) = with(escena) {
    ruta(color, trazo, u) {
        moveTo(3f * it, 7f * it)
        quadraticTo(3f * it, 5f * it, 5f * it, 5f * it); lineTo(9.5f * it, 5f * it); lineTo(11.5f * it, 7.5f * it)
        lineTo(19f * it, 7.5f * it); quadraticTo(21f * it, 7.5f * it, 21f * it, 9.5f * it); lineTo(21f * it, 17.5f * it)
        quadraticTo(21f * it, 19.5f * it, 19f * it, 19.5f * it); lineTo(5f * it, 19.5f * it)
        quadraticTo(3f * it, 19.5f * it, 3f * it, 17.5f * it); close()
    }
}

/** Reloj (Recientes). */
fun dibujarReloj(escena: DrawScope, color: Color, trazo: Stroke, u: Float) = with(escena) {
    drawCircle(color = color, radius = 9f * u, center = Offset(12f * u, 12f * u), style = trazo)
    ruta(color, trazo, u) { moveTo(12f * it, 7f * it); lineTo(12f * it, 12f * it); lineTo(15.5f * it, 14f * it) }
}

/** Paleta de pintor simplificada: círculo con tres puntos (Temas y fuentes). */
fun dibujarPaleta(escena: DrawScope, color: Color, trazo: Stroke, u: Float) = with(escena) {
    ruta(color, trazo, u) {
        moveTo(12f * it, 3f * it)
        cubicTo(17f * it, 3f * it, 21f * it, 6.6f * it, 21f * it, 11f * it)
        cubicTo(21f * it, 14f * it, 18.6f * it, 15f * it, 16.5f * it, 15f * it)
        cubicTo(14.5f * it, 15f * it, 13.5f * it, 16.5f * it, 14.3f * it, 18.2f * it)
        cubicTo(15f * it, 19.8f * it, 14f * it, 21f * it, 12f * it, 21f * it)
        cubicTo(7f * it, 21f * it, 3f * it, 17f * it, 3f * it, 12f * it)
        cubicTo(3f * it, 7f * it, 7f * it, 3f * it, 12f * it, 3f * it)
        close()
    }
    punto(color, 8f, 9.5f, u)
    punto(color, 12.5f, 7.5f, u)
    punto(color, 7.5f, 14f, u)
}

/** Página con marco (Vista de página HTML). */
fun dibujarPagina(escena: DrawScope, color: Color, trazo: Stroke, u: Float) = with(escena) {
    drawRoundRect(
        color = color, topLeft = Offset(3.5f * u, 4.5f * u), size = Size(17f * u, 15f * u),
        cornerRadius = CornerRadius(2f * u), style = trazo,
    )
    drawLine(color, Offset(3.5f * u, 8.5f * u), Offset(20.5f * u, 8.5f * u), strokeWidth = trazo.width)
    punto(color, 6.3f, 6.5f, u)
}

/** Caja con tapa (ZIP). */
fun dibujarCaja(escena: DrawScope, color: Color, trazo: Stroke, u: Float) = with(escena) {
    ruta(color, trazo, u) {
        moveTo(3.5f * it, 4.5f * it); lineTo(20.5f * it, 4.5f * it); lineTo(20.5f * it, 8.5f * it); lineTo(3.5f * it, 8.5f * it); close()
        moveTo(5f * it, 8.5f * it); lineTo(5f * it, 19.5f * it); lineTo(19f * it, 19.5f * it); lineTo(19f * it, 8.5f * it)
        moveTo(10f * it, 12f * it); lineTo(14f * it, 12f * it)
    }
}

/** Glifo de cada herramienta de la hoja. */
fun glifoHerramienta(h: Herramienta): DibujoGlifo = when (h) {
    Herramienta.CONVERTIR -> ::dibujarConvertir
    Herramienta.GUARDAR_PDF -> ::dibujarGuardarPdf
    Herramienta.REPARAR -> ::dibujarReparar
    Herramienta.DESHACER_REPARACION -> ::dibujarDeshacer
    Herramienta.METADATOS -> ::dibujarEtiqueta
    Herramienta.EDITAR -> ::dibujarLapiz
    Herramienta.GUARDAR_COPIA_ZIP -> ::dibujarDescargar
    Herramienta.INFORMACION -> ::dibujarDocumento
    Herramienta.LEER_EN_VOZ_ALTA -> ::dibujarAltavoz
}

/** Glifo del encabezado de cada tema de ayuda. */
fun glifoTema(t: TemaAyuda): DibujoGlifo = when (t) {
    TemaAyuda.ANALISIS -> ::dibujarEscudo
    TemaAyuda.METADATOS -> ::dibujarEtiqueta
    TemaAyuda.REPARAR -> ::dibujarReparar
    TemaAyuda.NARRADOR -> ::dibujarAltavoz
    TemaAyuda.EDITAR_COPIA -> ::dibujarLapiz
    TemaAyuda.ORTOGRAFIA -> ::dibujarLapiz
    TemaAyuda.CONVERTIR -> ::dibujarConvertir
    TemaAyuda.GUARDAR_PDF -> ::dibujarGuardarPdf
    TemaAyuda.PRIVACIDAD -> ::dibujarCandado
    TemaAyuda.INFORMACION_DETALLADA -> ::dibujarInfo
    TemaAyuda.TEMAS_Y_FUENTES -> ::dibujarPaleta
    TemaAyuda.RECIENTES -> ::dibujarReloj
    TemaAyuda.GUARDAR_COPIA_ZIP -> ::dibujarDescargar
    TemaAyuda.VISTA_PAGINA_HTML -> ::dibujarPagina
    TemaAyuda.EXPLORADOR_ZIP -> ::dibujarCaja
}
