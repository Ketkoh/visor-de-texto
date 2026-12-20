package io.github.cake.visordetexto.core.bloqueo

/*
 * K-56: modelo del bloqueo local y contrato de almacenamiento. Sin Android: la base SQLite real vive en
 * android/BaseBloqueo.kt y las pruebas de unidad usan un almacén en memoria.
 */

/** Cómo se intentó entrar. */
enum class MetodoAcceso { PIN, HUELLA }

/** Una fila del registro de accesos. [fecha] es hora de pared (milisegundos desde 1970), solo para mostrar. */
data class RegistroAcceso(val fecha: Long, val metodo: MetodoAcceso, val exito: Boolean)

/**
 * Configuración guardada (una sola fila). [hash] es `null` mientras el bloqueo no se haya creado.
 * [ultimoFallo] está en el reloj monotónico (ver [PoliticaIntentos]); [creado] y [actualizado] son hora de pared.
 */
class ConfiguracionBloqueo(
    val activado: Boolean,
    val hash: HashPin?,
    val huellaActivada: Boolean,
    val fallos: Int,
    val ultimoFallo: Long,
    val creado: Long,
    val actualizado: Long,
)

/** Vista del estado del bloqueo para la interfaz (nunca incluye el hash). */
data class EstadoBloqueo(
    val activado: Boolean = false,
    val tieneHuella: Boolean = false,
    val fallos: Int = 0,
    val ultimoFallo: Long = 0L,
) {
    companion object {
        val APAGADO = EstadoBloqueo()
    }
}

/** Reloj inyectable: el núcleo nunca lee la hora del sistema por su cuenta. */
interface RelojBloqueo {
    /** Reloj monotónico en milisegundos (en Android, elapsedRealtime): no cambia si se cambia la hora. */
    fun monotonicoMs(): Long

    /** Hora de pared en milisegundos desde 1970: solo para mostrar fechas en el registro. */
    fun fechaMs(): Long
}

/** Almacén del bloqueo. Todas las operaciones pueden bloquear: llamarlas fuera del hilo principal. */
interface AlmacenBloqueo {
    /** La configuración, o `null` si el bloqueo nunca se creó (o se desactivó). */
    fun leerConfiguracion(): ConfiguracionBloqueo?

    /** Reemplaza la única fila de configuración. */
    fun guardarConfiguracion(configuracion: ConfiguracionBloqueo)

    /** Actualiza solo el contador de fallos y el instante del último fallo. */
    fun guardarIntentos(fallos: Int, ultimoFallo: Long, actualizado: Long)

    /** Activa o desactiva el uso de la huella. */
    fun guardarHuella(activada: Boolean, actualizado: Long)

    /** Agrega un registro y conserva solo los [TOPE_REGISTROS] más recientes. */
    fun agregarRegistro(registro: RegistroAcceso)

    /** Los registros, del más reciente al más antiguo. */
    fun listarRegistros(): List<RegistroAcceso>

    fun borrarRegistros()

    /** Borra la configuración (hash y sal incluidos) y el registro: deja el bloqueo como si nunca se hubiera creado. */
    fun borrarTodo()

    companion object {
        const val TOPE_REGISTROS = 100
    }
}
