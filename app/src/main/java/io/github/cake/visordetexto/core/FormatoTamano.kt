package io.github.cake.visordetexto.core

private val UNIDADES = arrayOf("KiB", "MiB", "GiB", "TiB")

/**
 * Forma legible de un tamaño en bytes (K-15, RF-20).
 *
 * - Menor que 1024: "N B" (sin decimales).
 * - Si no: KiB, MiB, GiB o TiB (potencias de 1024) con una cifra decimal y coma decimal,
 *   con redondeo half-up (0,25 -> 0,3).
 * - Si el redondeo produce "1024,0" de una unidad, se muestra "1,0" de la unidad siguiente.
 * - TiB es la unidad máxima: por encima se siguen mostrando TiB (p. ej. "8388608,0 TiB").
 * - No usa Locale ni String.format: solo aritmética entera en Long, sin desbordes.
 *
 * @throws IllegalArgumentException si [bytes] es negativo.
 */
fun formatearTamano(bytes: Long): String {
    require(bytes >= 0L) { "bytes no puede ser negativo: $bytes" }
    if (bytes < 1024L) return "$bytes B"

    // Unidad más grande cuyo valor sea >= 1 antes de redondear (índice 0 = KiB ... 3 = TiB).
    var indice = 0
    while (indice < UNIDADES.lastIndex && bytes >= (1L shl (10 * (indice + 2)))) indice++

    val divisor = 1L shl (10 * (indice + 1))
    var entero = bytes / divisor
    val resto = bytes % divisor // < 2^40, así que resto * 20 < 2^45: cabe en Long
    // Décimas con half-up exacto: floor(resto * 10 / divisor + 1/2) sin usar coma flotante.
    var decimas = (resto * 20L + divisor) / (divisor * 2L)
    if (decimas >= 10L) { // el redondeo llegó a la unidad entera siguiente (p. ej. 1023,96 -> 1024,0)
        entero++
        decimas = 0L
    }
    if (entero == 1024L && indice < UNIDADES.lastIndex) { // "1024,0" de una unidad = "1,0" de la siguiente
        entero = 1L
        decimas = 0L
        indice++
    }
    return "$entero,$decimas ${UNIDADES[indice]}"
}