package io.github.cake.visordetexto.core.bloqueo

/*
 * K-56: validación del PIN del bloqueo local. Función pura, sin Android: se prueba con JUnit local.
 * El PIN es solo numérico (4 a 8 dígitos). No se aceptan los PIN triviales: todos los dígitos iguales
 * ("0000", "7777") ni las secuencias completas ascendentes o descendentes ("1234", "4321", "123456").
 * Esto reduce el riesgo de adivinarlo; no lo elimina.
 */

object ValidadorPin {
    const val LARGO_MINIMO = 4
    const val LARGO_MAXIMO = 8

    const val MENSAJE_SOLO_DIGITOS = "El PIN solo puede tener números del 0 al 9."
    const val MENSAJE_LARGO = "El PIN debe tener entre 4 y 8 dígitos."
    const val MENSAJE_IGUALES = "El PIN no puede tener todos los dígitos iguales."
    const val MENSAJE_SECUENCIA = "El PIN no puede ser una secuencia como 1234 o 4321."
    const val MENSAJE_NO_COINCIDEN = "Los dos PIN no coinciden."

    /** Devuelve `null` si [pin] es aceptable; si no, el mensaje (en español) de la primera regla que incumple. */
    fun validar(pin: String): String? {
        if (pin.any { it !in '0'..'9' }) return MENSAJE_SOLO_DIGITOS
        if (pin.length < LARGO_MINIMO || pin.length > LARGO_MAXIMO) return MENSAJE_LARGO
        if (pin.all { it == pin[0] }) return MENSAJE_IGUALES
        if (esSecuencia(pin, +1) || esSecuencia(pin, -1)) return MENSAJE_SECUENCIA
        return null
    }

    fun esValido(pin: String): Boolean = validar(pin) == null

    private fun esSecuencia(pin: String, paso: Int): Boolean =
        (1 until pin.length).all { pin[it] - pin[it - 1] == paso }
}
