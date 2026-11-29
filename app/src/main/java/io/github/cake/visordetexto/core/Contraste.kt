package io.github.cake.visordetexto.core

import kotlin.math.pow

/** Colores literales del modo alto contraste (K-18), como enteros ARGB 0xAARRGGBB. */
object ColoresLectura {
    val NEGRO_PURO: Int = 0xFF000000.toInt()
    val BLANCO_PURO: Int = 0xFFFFFFFF.toInt()
}

/** Par de colores de lectura: [texto] sobre [fondo], ambos ARGB. */
data class ParColoresLectura(val texto: Int, val fondo: Int)

/**
 * Colores del modo alto contraste: negro puro sobre blanco puro en tema claro, blanco puro sobre
 * negro puro en tema oscuro. La UI usa exactamente este par, y las pruebas verifican su relación.
 */
fun coloresAltoContraste(temaOscuro: Boolean): ParColoresLectura =
    if (temaOscuro) {
        ParColoresLectura(texto = ColoresLectura.BLANCO_PURO, fondo = ColoresLectura.NEGRO_PURO)
    } else {
        ParColoresLectura(texto = ColoresLectura.NEGRO_PURO, fondo = ColoresLectura.BLANCO_PURO)
    }

/**
 * Relación de contraste WCAG 2.x entre dos colores ARGB: (L1 + 0,05) / (L2 + 0,05), con L1 la
 * luminancia relativa mayor. Va de 1,0 (mismo color) a 21,0 (negro sobre blanco). Ignora el alfa y
 * no depende del orden de los argumentos.
 */
fun relacionContraste(a: Int, b: Int): Double {
    val la = luminanciaRelativa(a)
    val lb = luminanciaRelativa(b)
    return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
}

private fun luminanciaRelativa(color: Int): Double {
    val r = canalLineal((color shr 16) and 0xFF)
    val g = canalLineal((color shr 8) and 0xFF)
    val b = canalLineal(color and 0xFF)
    return 0.2126 * r + 0.7152 * g + 0.0722 * b
}

/** sRGB -> lineal. Con 8 bits, el umbral 0,03928 (WCAG 2.x) y el 0,04045 de sRGB dan el mismo resultado. */
private fun canalLineal(valor: Int): Double {
    val c = valor / 255.0
    return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
}