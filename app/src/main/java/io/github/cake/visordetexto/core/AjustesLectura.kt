package io.github.cake.visordetexto.core

import kotlin.math.floor

/** Fuente del texto de lectura (K-47). La familia concreta la resuelve la UI (ui/theme). */
enum class FuenteLectura(val nombreVisible: String) {
    SANS("Sans (sistema)"),
    SERIF("Serif (sistema)"),
    MONO("Monoespaciada"),
    ATKINSON("Atkinson Hyperlegible");

    /** Texto estable para guardar. */
    val nombreGuardado: String get() = name

    companion object {
        /** null o texto desconocido -> [SANS]. */
        fun desdeTexto(texto: String?): FuenteLectura = entries.firstOrNull { it.name == texto } ?: SANS
    }
}

/**
 * Ajustes de lectura (K-18 / RF-09). Núcleo puro: sin android.*.
 *
 * @property tamanoFuente tamaño en sp, de 12 a 32 con paso 2 (por defecto 16).
 * @property interlineado factor sobre el tamaño de fuente, de 1,0 a 2,0 con paso 0,25 (por defecto 1,0).
 *   La UI lo aplica como `lineHeight = tamanoFuente * interlineado` (decisión de K-18: 1,0 = igual al tamaño).
 * @property altoContraste true = negro puro sobre blanco puro (tema claro) o blanco puro sobre negro puro (oscuro).
 * @property lecturaBionica true = primeras letras de cada palabra en negrita (ver [rangosNegrita]).
 * @property fuente familia tipográfica del texto del archivo (K-47); el código sigue en monoespaciada.
 */
data class AjustesLectura(
    val tamanoFuente: Int = TAMANO_FUENTE_DEFECTO,
    val interlineado: Float = INTERLINEADO_DEFECTO,
    val altoContraste: Boolean = false,
    val lecturaBionica: Boolean = false,
    val fuente: FuenteLectura = FuenteLectura.SANS,
) {
    /**
     * Copia con [tamanoFuente] e [interlineado] ajustados al rango y al paso más cercano.
     * Los empates se redondean hacia el valor superior (13 -> 14, 15 -> 16, 1,125 -> 1,25, 1,625 -> 1,75).
     * Fuera de rango se limita al mínimo o al máximo; un interlineado no finito (NaN, infinito)
     * pasa a su valor por defecto. Idempotente: normalizar dos veces da lo mismo que una.
     */
    fun normalizado(): AjustesLectura = copy(
        tamanoFuente = normalizarTamano(tamanoFuente),
        interlineado = normalizarInterlineado(interlineado),
    )

    companion object {
        const val TAMANO_FUENTE_MIN = 12
        const val TAMANO_FUENTE_MAX = 32
        const val TAMANO_FUENTE_PASO = 2
        const val TAMANO_FUENTE_DEFECTO = 16

        const val INTERLINEADO_MIN = 1.0f
        const val INTERLINEADO_MAX = 2.0f
        const val INTERLINEADO_PASO = 0.25f
        const val INTERLINEADO_DEFECTO = 1.0f

        /** Aritmética entera: el empate (diferencia impar) sube al paso superior. */
        fun normalizarTamano(valor: Int): Int {
            val acotado = valor.coerceIn(TAMANO_FUENTE_MIN, TAMANO_FUENTE_MAX)
            val pasos = (acotado - TAMANO_FUENTE_MIN + TAMANO_FUENTE_PASO / 2) / TAMANO_FUENTE_PASO
            return TAMANO_FUENTE_MIN + pasos * TAMANO_FUENTE_PASO
        }

        /**
         * Los múltiplos de 0,125 (donde ocurren los empates) y de 0,25 son exactos en binario,
         * así que `floor(x + 0,5)` redondea los empates hacia arriba sin error de Float.
         */
        fun normalizarInterlineado(valor: Float): Float {
            if (!valor.isFinite()) return INTERLINEADO_DEFECTO
            val acotado = valor.coerceIn(INTERLINEADO_MIN, INTERLINEADO_MAX)
            val pasos = floor((acotado - INTERLINEADO_MIN) / INTERLINEADO_PASO + 0.5f)
            return INTERLINEADO_MIN + pasos * INTERLINEADO_PASO
        }
    }
}