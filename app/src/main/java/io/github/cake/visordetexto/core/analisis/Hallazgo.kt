package io.github.cake.visordetexto.core.analisis

/** Gravedad de un hallazgo, de menor a mayor (el orden del enum es el orden de gravedad). */
enum class Gravedad { INFORMATIVO, PRECAUCION, PELIGRO }

/** Tipo de señal de riesgo que describe un [Hallazgo]. */
enum class CategoriaHallazgo {
    /** Texto camuflado (K-20). */
    TEXTO_CAMUFLADO,

    /** Enlace engañoso (K-21). */
    ENLACE_ENGANOSO,

    /** Código activo: scripts y macros (K-22). */
    CODIGO_ACTIVO,

    /** Lo agrega el motor: el análisis no cubrió todo el archivo. */
    ANALISIS_INCOMPLETO,
}

/**
 * Señal de riesgo encontrada en el archivo abierto. La app nunca ejecuta lo que encuentra: solo avisa.
 *
 * @property codigo id estable en MAYÚSCULAS con el prefijo de la tarjeta, por ejemplo "K20_BIDI".
 * @property titulo español, hasta 60 caracteres.
 * @property detalle español, hasta 300 caracteres: qué es y qué conviene hacer.
 * @property ubicacion lugar legible ("Párrafo 12", "word/vbaProject.bin"), si se conoce.
 * @property muestra fragmento ya pasado por [muestraSegura].
 * @property ocurrencias cuántas veces apareció (al menos 1).
 */
data class Hallazgo(
    val categoria: CategoriaHallazgo,
    val gravedad: Gravedad,
    val codigo: String,
    val titulo: String,
    val detalle: String,
    val ubicacion: String? = null,
    val muestra: String? = null,
    val ocurrencias: Int = 1,
)

private const val SALTO_VISIBLE = "⏎"
private const val PUNTOS_SUSPENSIVOS = "…"

/**
 * Prepara [texto] para mostrarlo en el panel sin que pueda engañar a quien lo lee. Reemplaza por
 * `⟨U+XXXX⟩` cada carácter de control, de formato (incluidos los de bidireccionalidad), de espacio
 * raro (todo separador distinto de U+0020) y cada sustituto suelto. Los saltos de línea pasan a `⏎`.
 * Corta en [max] puntos de código y agrega `…` si cortó; nunca parte un par sustituto.
 */
fun muestraSegura(texto: String, max: Int = 120): String {
    val tope = max.coerceAtLeast(0)
    val totalPuntos = texto.codePointCount(0, texto.length)
    val corta = totalPuntos > tope
    val fin = if (corta) texto.offsetByCodePoints(0, tope) else texto.length
    val sb = StringBuilder()
    var i = 0
    while (i < fin) {
        val cp = texto.codePointAt(i)
        val n = Character.charCount(cp)
        when {
            cp == '\r'.code -> {
                // CRLF cuenta como un solo salto.
                sb.append(SALTO_VISIBLE)
                if (i + 1 < fin && texto[i + 1] == '\n') i++
            }
            cp == '\n'.code -> sb.append(SALTO_VISIBLE)
            esCaracterOculto(cp) -> sb.append("⟨U+").append(String.format("%04X", cp)).append('⟩')
            else -> sb.appendCodePoint(cp)
        }
        i += n
    }
    if (corta) sb.append(PUNTOS_SUSPENSIVOS)
    return sb.toString()
}

private fun esCaracterOculto(cp: Int): Boolean {
    if (cp == ' '.code) return false
    return when (Character.getType(cp).toByte()) {
        Character.CONTROL,
        Character.FORMAT,
        Character.SURROGATE,
        Character.SPACE_SEPARATOR,
        Character.LINE_SEPARATOR,
        Character.PARAGRAPH_SEPARATOR,
        -> true
        else -> false
    }
}
