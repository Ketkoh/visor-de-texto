package io.github.cake.visordetexto.core.pdf

/**
 * Aviso de fidelidad para mostrar al usuario (UI e informe) cuando se convierte un documento a PDF.
 * No promete fidelidad: describe lo que se conserva y lo que puede cambiar.
 */
const val AVISO_FIDELIDAD_PDF: String =
    "La conversión a PDF conserva el texto y el formato básico (títulos, negrita, cursiva, " +
        "listas y tablas simples). No reproduce fielmente el diseño original: fuentes, márgenes, " +
        "imágenes y posiciones pueden cambiar."

/**
 * Opciones de página para la generación de PDF. Las medidas están en puntos (1 pt = 1/72 pulgada).
 *
 * @property anchoPt ancho de la página (595 = A4).
 * @property altoPt alto de la página (842 = A4).
 * @property margenPt margen en los cuatro lados.
 * @property maxPaginas límite de páginas; al superarlo el documento se corta con un aviso.
 */
data class OpcionesPdf(
    val anchoPt: Int = 595,
    val altoPt: Int = 842,
    val margenPt: Int = 56,
    val maxPaginas: Int = 500,
)

/**
 * Reparte líneas en páginas sin partir ninguna línea. Tiempo lineal.
 *
 * Reglas:
 * - Cada [IntRange] es un conjunto contiguo de índices de [altosLineas] que va en una página.
 * - Una línea más alta que [altoUtil] va sola en su página (se desborda, no se parte).
 * - [inicioOcupado] es el alto ya usado en la primera página. Si la primera línea no cabe en el
 *   espacio que queda y [inicioOcupado] es mayor que 0, el primer rango es vacío
 *   (`IntRange.EMPTY`): significa "empieza en una página nueva".
 * - Si [altoUtil] es 0 o negativo, ninguna línea cabe: cada línea va sola en su página.
 * - Los altos negativos, NaN o infinitos se tratan como 0. Un [altoUtil] NaN se trata como 0 y un
 *   [inicioOcupado] NaN o infinito, como 0. Una lista vacía devuelve una lista vacía.
 *
 * @param altosLineas alto de cada línea, en orden.
 * @param altoUtil alto disponible por página.
 * @param inicioOcupado alto ya ocupado en la primera página.
 * @return rangos de índices, uno por página, en orden.
 */
fun paginarPdf(
    altosLineas: List<Float>,
    altoUtil: Float,
    inicioOcupado: Float = 0f,
): List<IntRange> {
    if (altosLineas.isEmpty()) return emptyList()
    val paginas = ArrayList<IntRange>()
    val alto = if (altoUtil.isNaN()) 0f else altoUtil
    var inicio = 0
    var y = if (inicioOcupado.isFinite()) inicioOcupado.coerceAtLeast(0f) else 0f
    var primeraPagina = true
    for (i in altosLineas.indices) {
        val a = altosLineas[i]
        val h = if (a.isFinite()) a.coerceAtLeast(0f) else 0f
        if (y + h > alto) {
            if (i > inicio) {
                paginas.add(inicio until i)
                inicio = i
                y = 0f
                primeraPagina = false
            } else if (primeraPagina && y > 0f) {
                // La primera línea no cabe en lo que queda: página nueva antes de ella.
                paginas.add(IntRange.EMPTY)
                y = 0f
                primeraPagina = false
            }
        }
        y += h
    }
    paginas.add(inicio until altosLineas.size)
    return paginas
}
