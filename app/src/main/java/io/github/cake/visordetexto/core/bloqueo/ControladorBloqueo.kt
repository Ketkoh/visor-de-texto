package io.github.cake.visordetexto.core.bloqueo

import java.security.SecureRandom

/*
 * K-56: reglas del bloqueo local sobre un [AlmacenBloqueo] y un [RelojBloqueo] inyectados. Sin Android.
 * Nunca guarda ni registra el PIN en claro. Las operaciones derivan claves (PBKDF2): llamarlas fuera del
 * hilo principal.
 */

/** Resultado de comprobar un PIN. */
sealed interface ResultadoPin {
    /** El PIN coincide. */
    object Correcto : ResultadoPin

    /** No coincide. [esperaMs] es la espera que ya rige (0 mientras queden [restantes] intentos). */
    data class Incorrecto(val fallos: Int, val restantes: Int, val esperaMs: Long) : ResultadoPin

    /** Hay una espera vigente: ni siquiera se comprobó el PIN. */
    data class Esperar(val faltanMs: Long) : ResultadoPin

    /** El bloqueo no está activado. */
    object SinBloqueo : ResultadoPin
}

/** Resultado de activar, cambiar o desactivar. */
sealed interface ResultadoOperacion {
    object Hecho : ResultadoOperacion
    data class Rechazado(val mensaje: String) : ResultadoOperacion
    data class Esperar(val faltanMs: Long) : ResultadoOperacion
}

class ControladorBloqueo(
    private val almacen: AlmacenBloqueo,
    private val reloj: RelojBloqueo,
    private val iteraciones: Int = DerivadorPin.ITERACIONES,
    private val azar: SecureRandom = SecureRandom(),
) {

    @Synchronized
    fun estado(): EstadoBloqueo {
        val c = almacen.leerConfiguracion() ?: return EstadoBloqueo.APAGADO
        return EstadoBloqueo(c.activado && c.hash != null, c.huellaActivada, c.fallos, c.ultimoFallo)
    }

    /** Espera vigente por intentos fallidos (o [Espera.LIBRE]). */
    @Synchronized
    fun espera(): Espera {
        val c = almacen.leerConfiguracion() ?: return Espera.LIBRE
        val ahora = reloj.monotonicoMs()
        return PoliticaIntentos.evaluar(c.fallos, ultimoFalloVigente(c, ahora), ahora)
    }

    /** Intento de desbloqueo con PIN. Registra el resultado (acierto o fallo) en el registro de accesos. */
    @Synchronized
    fun intentarPin(pin: String): ResultadoPin = comprobar(pin, registrarAcierto = true)

    /**
     * Anota un acceso con huella. La verificación la hace el sistema, no esta clase. Decisión: la huella SÍ se
     * permite durante una espera por PIN fallido (la verifica el sistema, no se puede adivinar con el teclado de
     * la app) y un acierto reinicia el contador de fallos del PIN.
     */
    @Synchronized
    fun registrarHuella(exito: Boolean) {
        val c = almacen.leerConfiguracion() ?: return
        if (!c.activado) return
        almacen.agregarRegistro(RegistroAcceso(reloj.fechaMs(), MetodoAcceso.HUELLA, exito))
        if (exito && (c.fallos != 0 || c.ultimoFallo != 0L)) almacen.guardarIntentos(0, 0L, reloj.fechaMs())
    }

    /** Crea el bloqueo con [pin] (debe coincidir con [repetido]). El PIN en claro no se guarda. */
    @Synchronized
    fun activar(pin: String, repetido: String): ResultadoOperacion {
        val actual = almacen.leerConfiguracion()
        if (actual != null && actual.activado) return ResultadoOperacion.Rechazado("El bloqueo ya está activado.")
        val rechazo = validarNuevo(pin, repetido)
        if (rechazo != null) return rechazo
        val ahora = reloj.fechaMs()
        almacen.guardarConfiguracion(
            ConfiguracionBloqueo(
                activado = true,
                hash = DerivadorPin.crear(pin, iteraciones, azar),
                huellaActivada = false,
                fallos = 0,
                ultimoFallo = 0L,
                creado = ahora,
                actualizado = ahora,
            ),
        )
        return ResultadoOperacion.Hecho
    }

    /** Cambia el PIN pidiendo el actual. Un PIN actual equivocado cuenta como fallo. */
    @Synchronized
    fun cambiarPin(actual: String, nuevo: String, repetido: String): ResultadoOperacion {
        val c = almacen.leerConfiguracion()
        if (c == null || !c.activado) return ResultadoOperacion.Rechazado("El bloqueo no está activado.")
        // Se validan primero las reglas del PIN nuevo: un PIN inválido no gasta intentos del actual.
        val rechazo = validarNuevo(nuevo, repetido)
        if (rechazo != null) return rechazo
        val resultado = comprobarOperacion(actual)
        if (resultado != null) return resultado
        val ahora = reloj.fechaMs()
        almacen.guardarConfiguracion(
            ConfiguracionBloqueo(
                activado = true,
                hash = DerivadorPin.crear(nuevo, iteraciones, azar),
                huellaActivada = c.huellaActivada,
                fallos = 0,
                ultimoFallo = 0L,
                creado = c.creado,
                actualizado = ahora,
            ),
        )
        return ResultadoOperacion.Hecho
    }

    /** Desactiva el bloqueo pidiendo el PIN; borra el hash, la sal y el registro de accesos. */
    @Synchronized
    fun desactivar(pin: String): ResultadoOperacion {
        val c = almacen.leerConfiguracion()
        if (c == null || !c.activado) return ResultadoOperacion.Rechazado("El bloqueo no está activado.")
        val resultado = comprobarOperacion(pin)
        if (resultado != null) return resultado
        almacen.borrarTodo()
        return ResultadoOperacion.Hecho
    }

    /** Activa o desactiva el atajo de huella. No cambia el PIN. */
    @Synchronized
    fun usarHuella(activa: Boolean): ResultadoOperacion {
        val c = almacen.leerConfiguracion()
        if (c == null || !c.activado) return ResultadoOperacion.Rechazado("El bloqueo no está activado.")
        almacen.guardarHuella(activa, reloj.fechaMs())
        return ResultadoOperacion.Hecho
    }

    @Synchronized
    fun registros(): List<RegistroAcceso> = almacen.listarRegistros()

    /** Borra el registro de accesos pidiendo el PIN (igual que desactivar): quien tome el teléfono no puede borrar sus huellas. */
    @Synchronized
    fun borrarRegistros(pin: String): ResultadoOperacion {
        val c = almacen.leerConfiguracion()
        if (c == null || !c.activado) return ResultadoOperacion.Rechazado("El bloqueo no está activado.")
        val resultado = comprobarOperacion(pin)
        if (resultado != null) return resultado
        almacen.borrarRegistros()
        return ResultadoOperacion.Hecho
    }

    private fun validarNuevo(pin: String, repetido: String): ResultadoOperacion.Rechazado? {
        ValidadorPin.validar(pin)?.let { return ResultadoOperacion.Rechazado(it) }
        if (pin != repetido) return ResultadoOperacion.Rechazado(ValidadorPin.MENSAJE_NO_COINCIDEN)
        return null
    }

    /** Comprueba el PIN para una operación de Ajustes: `null` si es correcto, o el resultado que la rechaza. */
    private fun comprobarOperacion(pin: String): ResultadoOperacion? =
        when (val r = comprobar(pin, registrarAcierto = false)) {
            ResultadoPin.Correcto -> null
            ResultadoPin.SinBloqueo -> ResultadoOperacion.Rechazado("El bloqueo no está activado.")
            is ResultadoPin.Esperar -> ResultadoOperacion.Esperar(r.faltanMs)
            is ResultadoPin.Incorrecto ->
                if (r.esperaMs > 0L) ResultadoOperacion.Esperar(r.esperaMs)
                else ResultadoOperacion.Rechazado("El PIN no es correcto. Intentos restantes antes de una espera: ${r.restantes}.")
        }

    private fun comprobar(pin: String, registrarAcierto: Boolean): ResultadoPin {
        val c = almacen.leerConfiguracion()
        val hash = c?.hash
        if (c == null || !c.activado || hash == null) return ResultadoPin.SinBloqueo
        val ahora = reloj.monotonicoMs()
        val ultimo = ultimoFalloVigente(c, ahora)
        val espera = PoliticaIntentos.evaluar(c.fallos, ultimo, ahora)
        if (!espera.permitido) return ResultadoPin.Esperar(espera.faltanMs)

        if (DerivadorPin.verificar(pin, hash)) {
            if (c.fallos != 0 || c.ultimoFallo != 0L) almacen.guardarIntentos(0, 0L, reloj.fechaMs())
            if (registrarAcierto) almacen.agregarRegistro(RegistroAcceso(reloj.fechaMs(), MetodoAcceso.PIN, true))
            return ResultadoPin.Correcto
        }
        val fallos = c.fallos + 1
        almacen.guardarIntentos(fallos, ahora, reloj.fechaMs())
        almacen.agregarRegistro(RegistroAcceso(reloj.fechaMs(), MetodoAcceso.PIN, false))
        return ResultadoPin.Incorrecto(fallos, PoliticaIntentos.intentosRestantes(fallos), PoliticaIntentos.esperaTotalMs(fallos))
    }

    /** Último fallo en el reloj actual; si parece del futuro (reinicio del teléfono) se corrige y se guarda. */
    private fun ultimoFalloVigente(c: ConfiguracionBloqueo, ahora: Long): Long {
        val ultimo = PoliticaIntentos.normalizarUltimoFallo(c.ultimoFallo, ahora)
        if (ultimo != c.ultimoFallo) almacen.guardarIntentos(c.fallos, ultimo, reloj.fechaMs())
        return ultimo
    }
}
