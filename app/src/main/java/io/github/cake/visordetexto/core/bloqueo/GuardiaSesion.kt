package io.github.cake.visordetexto.core.bloqueo

/*
 * K-56: cuándo se bloquea la app. Lógica pura con reloj monotónico inyectado (milisegundos).
 *
 * - Al abrir la app en frío ([alCrear]) queda bloqueada si el bloqueo está activado.
 * - Al pasar a segundo plano ([alDetener]) se anota el instante; al volver ([alIniciar]) se bloquea si estuvo
 *   [umbralMs] o más fuera (60 s por defecto).
 * - Lo que llegue mientras la app está bloqueada (por ejemplo un archivo de "Abrir con") se retiene con
 *   [retener] y se devuelve al desbloquear ([desbloquear]); no se pierde.
 *
 * Límite conocido: lo retenido vive solo en memoria. Si Android cierra la app mientras está bloqueada, se pierde
 * (no se guarda en el estado de la actividad: el permiso de la Uri recibida tampoco sobreviviría al proceso).
 *
 * [T] es lo que se retiene (en Android, el Intent). Esta clase no es segura entre hilos: se usa desde el hilo
 * principal.
 */
class GuardiaSesion<T : Any>(val umbralMs: Long = UMBRAL_POR_DEFECTO_MS) {

    var bloqueada: Boolean = false
        private set

    /** Lo retenido mientras estaba bloqueada, o `null`. */
    var pendiente: T? = null
        private set

    private var detenidaEn: Long? = null

    /** Apertura en frío (o tras recrearse el proceso): bloqueada si [activado]. */
    fun alCrear(activado: Boolean) {
        bloqueada = activado
        pendiente = null
        detenidaEn = null
    }

    /** La app pasó a segundo plano en [ahoraMs]. */
    fun alDetener(ahoraMs: Long) {
        detenidaEn = ahoraMs
    }

    /**
     * La app vuelve a primer plano en [ahoraMs]. Devuelve `true` si esta llamada la bloqueó. Es idempotente:
     * consume el instante de [alDetener], así que llamarla dos veces seguidas (en onNewIntent y en onStart) no
     * bloquea otra vez una app ya desbloqueada.
     */
    fun alIniciar(ahoraMs: Long, activado: Boolean): Boolean {
        val desde = detenidaEn
        detenidaEn = null
        if (!activado || bloqueada || desde == null) return false
        // Un reloj que retrocede (reinicio) se trata como tiempo agotado: lo prudente es pedir el PIN.
        val fuera = ahoraMs - desde
        if (fuera >= umbralMs || fuera < 0L) {
            bloqueada = true
            return true
        }
        return false
    }

    /** El usuario activó o desactivó el bloqueo en Ajustes. Desactivarlo libera la app. */
    fun alCambiarActivado(activado: Boolean) {
        if (!activado) {
            bloqueada = false
            pendiente = null
        }
    }

    /** Retiene [elemento] hasta desbloquear (el último reemplaza al anterior). */
    fun retener(elemento: T) {
        pendiente = elemento
    }

    /** Desbloquea y devuelve lo retenido (una sola vez). */
    fun desbloquear(): T? {
        bloqueada = false
        val retenido = pendiente
        pendiente = null
        return retenido
    }

    companion object {
        const val UMBRAL_POR_DEFECTO_MS = 60_000L
    }
}
