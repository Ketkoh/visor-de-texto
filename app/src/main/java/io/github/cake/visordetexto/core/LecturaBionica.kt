package io.github.cake.visordetexto.core

/** Máximo de caracteres (unidades UTF-16) de cada fila sobre los que se aplica la lectura biónica. */
const val MAX_CARACTERES_BIONICA = 5_000

/**
 * Rangos (índices UTF-16, inclusivos) que se resaltan en negrita en la lectura biónica (K-18 / RF-09).
 *
 * - Palabra = secuencia máxima de code points que cumplen [Character.isLetterOrDigit] (versión por
 *   code point: con la versión por `char` una letra fuera del plano básico, como U+1D49C, no se
 *   reconocería porque cada mitad de su par sustituto no es letra).
 * - En una palabra de L unidades UTF-16 se resaltan las primeras ceil(L / 2).
 * - Nunca se divide un par sustituto: si el corte cae entre sus dos mitades, se extiende una posición.
 * - No modifica el texto; solo devuelve rangos. Cada rango es no vacío, están ordenados y no se solapan.
 *
 * Limitación conocida: un texto en forma NFD (letra + marca combinante) se parte en la marca, porque
 * las marcas combinantes no son letras ni dígitos; se sigue la definición literal del encargo.
 */
fun rangosNegrita(linea: String): List<IntRange> {
    val resultado = ArrayList<IntRange>()
    val n = linea.length
    var i = 0
    while (i < n) {
        val cp = linea.codePointAt(i)
        if (!Character.isLetterOrDigit(cp)) {
            i += Character.charCount(cp)
            continue
        }
        val inicio = i
        while (i < n) {
            val c = linea.codePointAt(i)
            if (!Character.isLetterOrDigit(c)) break
            i += Character.charCount(c)
        }
        val longitud = i - inicio
        var corte = inicio + (longitud + 1) / 2 // exclusivo; (L + 1) / 2 = ceil(L / 2)
        // Una palabra solo contiene code points completos, así que un sustituto alto en corte - 1
        // siempre tiene su pareja en corte (mientras corte < i).
        if (corte < i && Character.isHighSurrogate(linea[corte - 1]) && Character.isLowSurrogate(linea[corte])) {
            corte++
        }
        resultado.add(inicio..(corte - 1))
    }
    return resultado
}

/**
 * Longitud del prefijo de [linea] sobre el que se calcula la lectura biónica: como máximo [maximo]
 * caracteres. Si el corte cae entre las dos mitades de un par sustituto, se extiende una posición
 * para no dejarlo incompleto. Uso: `rangosNegrita(linea.substring(0, limiteBionica(linea)))`.
 */
fun limiteBionica(linea: String, maximo: Int = MAX_CARACTERES_BIONICA): Int {
    if (maximo <= 0) return 0
    if (linea.length <= maximo) return linea.length
    val partidoEnUnPar = Character.isHighSurrogate(linea[maximo - 1]) && Character.isLowSurrogate(linea[maximo])
    return if (partidoEnUnPar) maximo + 1 else maximo
}