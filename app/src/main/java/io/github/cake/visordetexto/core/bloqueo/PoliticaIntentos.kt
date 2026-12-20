package io.github.cake.visordetexto.core.bloqueo

/*
 * K-56: política de intentos fallidos. Funciones puras: el reloj entra como parámetro.
 *
 * Tras [PoliticaIntentos.FALLOS_SIN_ESPERA] fallos seguidos hay que esperar 30 s; cada fallo adicional duplica
 * la espera (30 s, 1 min, 2 min, 4 min, 8 min) hasta un máximo de 15 min. Un acierto reinicia el contador.
 *
 * Tiempo: quien llama pasa el reloj MONOTÓNICO del sistema (en Android, elapsedRealtime), que no cambia si el
 * usuario modifica la hora del teléfono. Limitación documentada: ese reloj vuelve a cero al reiniciar el
 * teléfono; si el último fallo guardado es posterior a "ahora" se asume que hubo un reinicio y la espera se
 * cuenta desde ese momento ([normalizarUltimoFallo]), de modo que reiniciar no salta la espera.
 */

/** Resultado de consultar la política: si se puede intentar y, si no, cuántos milisegundos faltan. */
data class Espera(val permitido: Boolean, val faltanMs: Long) {
    companion object {
        val LIBRE = Espera(true, 0L)
    }
}

object PoliticaIntentos {
    const val FALLOS_SIN_ESPERA = 5
    const val ESPERA_BASE_MS = 30_000L
    const val ESPERA_MAXIMA_MS = 15 * 60_000L

    /** Espera total tras [fallos] fallos seguidos (0 mientras no se llegue al límite). */
    fun esperaTotalMs(fallos: Int): Long {
        if (fallos < FALLOS_SIN_ESPERA) return 0L
        val duplicaciones = (fallos - FALLOS_SIN_ESPERA).coerceAtMost(20)
        return (ESPERA_BASE_MS shl duplicaciones).coerceAtMost(ESPERA_MAXIMA_MS)
    }

    /** Cuántos intentos quedan antes de la primera espera (0 si ya se llegó). */
    fun intentosRestantes(fallos: Int): Int = (FALLOS_SIN_ESPERA - fallos).coerceAtLeast(0)

    /**
     * Decide si se puede intentar ahora.
     *
     * @param fallos fallos seguidos desde el último acierto.
     * @param ultimoFalloMs instante (reloj monotónico) del último fallo.
     * @param ahoraMs instante actual (mismo reloj).
     */
    fun evaluar(fallos: Int, ultimoFalloMs: Long, ahoraMs: Long): Espera {
        val total = esperaTotalMs(fallos)
        if (total == 0L) return Espera.LIBRE
        val transcurrido = ahoraMs - ultimoFalloMs
        val faltan = (total - transcurrido).coerceIn(0L, total)
        return if (faltan == 0L) Espera.LIBRE else Espera(false, faltan)
    }

    /** Si el último fallo parece del futuro (el reloj monotónico se reinició), lo ajusta a [ahoraMs]. */
    fun normalizarUltimoFallo(ultimoFalloMs: Long, ahoraMs: Long): Long =
        if (ultimoFalloMs > ahoraMs) ahoraMs else ultimoFalloMs
}
