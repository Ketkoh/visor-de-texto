package io.github.cake.visordetexto.core.bloqueo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.SecureRandom

/** Reloj controlado por la prueba. */
class RelojFalsoK56(var mono: Long = 1_000_000L, var fecha: Long = 1_700_000_000_000L) : RelojBloqueo {
    override fun monotonicoMs(): Long = mono
    override fun fechaMs(): Long = fecha
    fun avanzar(ms: Long) {
        mono += ms
        fecha += ms
    }
}

/** Almacén en memoria con el mismo tope de 100 registros que la base real. */
class AlmacenMemoriaK56 : AlmacenBloqueo {
    var configuracion: ConfiguracionBloqueo? = null
    val registros = ArrayList<RegistroAcceso>()

    override fun leerConfiguracion() = configuracion
    override fun guardarConfiguracion(configuracion: ConfiguracionBloqueo) {
        this.configuracion = configuracion
    }

    override fun guardarIntentos(fallos: Int, ultimoFallo: Long, actualizado: Long) {
        val c = configuracion ?: return
        configuracion = ConfiguracionBloqueo(c.activado, c.hash, c.huellaActivada, fallos, ultimoFallo, c.creado, actualizado)
    }

    override fun guardarHuella(activada: Boolean, actualizado: Long) {
        val c = configuracion ?: return
        configuracion = ConfiguracionBloqueo(c.activado, c.hash, activada, c.fallos, c.ultimoFallo, c.creado, actualizado)
    }

    override fun agregarRegistro(registro: RegistroAcceso) {
        registros.add(0, registro)
        while (registros.size > AlmacenBloqueo.TOPE_REGISTROS) registros.removeAt(registros.size - 1)
    }

    override fun listarRegistros(): List<RegistroAcceso> = registros.toList()
    override fun borrarRegistros() = registros.clear()
    override fun borrarTodo() {
        configuracion = null
        registros.clear()
    }
}

class K56BloqueoCoreTest {

    private val iteracionesRapidas = 50

    private fun nuevo(reloj: RelojFalsoK56 = RelojFalsoK56(), almacen: AlmacenMemoriaK56 = AlmacenMemoriaK56()) =
        Triple(ControladorBloqueo(almacen, reloj, iteracionesRapidas), reloj, almacen)

    // ---------------- A1: validación del PIN ----------------

    @Test
    fun K56_pin_aceptaDeCuatroAOchoDigitosNoTriviales() {
        for (pin in listOf("1357", "2580", "90817", "246813", "7391528", "73915264", "1235", "4320")) {
            assertNull(pin, ValidadorPin.validar(pin))
        }
    }

    @Test
    fun K56_pin_rechazaLargoIncorrectoYCaracteresQueNoSonDigitos() {
        assertEquals(ValidadorPin.MENSAJE_LARGO, ValidadorPin.validar("135"))
        assertEquals(ValidadorPin.MENSAJE_LARGO, ValidadorPin.validar("135792468"))
        assertEquals(ValidadorPin.MENSAJE_LARGO, ValidadorPin.validar(""))
        assertEquals(ValidadorPin.MENSAJE_SOLO_DIGITOS, ValidadorPin.validar("13a7"))
        assertEquals(ValidadorPin.MENSAJE_SOLO_DIGITOS, ValidadorPin.validar("13 57"))
        // Dígitos de otros alfabetos no cuentan como números del 0 al 9.
        assertEquals(ValidadorPin.MENSAJE_SOLO_DIGITOS, ValidadorPin.validar("١٢٣٥٧"))
    }

    @Test
    fun K56_pin_rechazaTodosIgualesDeCeroANueve() {
        for (d in '0'..'9') {
            for (largo in 4..8) assertEquals("$d x $largo", ValidadorPin.MENSAJE_IGUALES, ValidadorPin.validar(d.toString().repeat(largo)))
        }
    }

    @Test
    fun K56_pin_rechazaSecuenciasCompletasAscendentesYDescendentes() {
        for (pin in listOf("1234", "2345", "0123", "6789", "123456", "12345678", "4567", "01234567")) {
            assertEquals(pin, ValidadorPin.MENSAJE_SECUENCIA, ValidadorPin.validar(pin))
        }
        for (pin in listOf("4321", "9876", "3210", "654321", "87654321", "9876543")) {
            assertEquals(pin, ValidadorPin.MENSAJE_SECUENCIA, ValidadorPin.validar(pin))
        }
    }

    @Test
    fun K56_pin_mensajesEstanEnEspanolYSinExclamaciones() {
        for (m in listOf(ValidadorPin.MENSAJE_LARGO, ValidadorPin.MENSAJE_IGUALES, ValidadorPin.MENSAJE_SECUENCIA, ValidadorPin.MENSAJE_SOLO_DIGITOS)) {
            assertTrue(m.startsWith("El PIN"))
            assertTrue(m.endsWith("."))
            assertFalse(m.contains('!'))
        }
    }

    // ---------------- A1: PBKDF2 ----------------

    @Test
    fun K56_pbkdf2_mismoPinConDistintaSalDaHashDistinto() {
        val a = DerivadorPin.crear("73915264", 50)
        val b = DerivadorPin.crear("73915264", 50)
        assertFalse(a.sal.contentEquals(b.sal))
        assertFalse(a.hash.contentEquals(b.hash))
        assertTrue(DerivadorPin.verificar("73915264", a))
        assertTrue(DerivadorPin.verificar("73915264", b))
    }

    @Test
    fun K56_pbkdf2_verificaCorrectoEIncorrecto() {
        val h = DerivadorPin.crear("2580", 50)
        assertTrue(DerivadorPin.verificar("2580", h))
        assertFalse(DerivadorPin.verificar("2581", h))
        assertFalse(DerivadorPin.verificar("", h))
        assertFalse(DerivadorPin.verificar("25800", h))
    }

    @Test
    fun K56_pbkdf2_parametrosDelDiseno() {
        val h = DerivadorPin.crear("2580", 50)
        assertEquals("PBKDF2WithHmacSHA1", h.algoritmo)
        assertEquals(16, h.sal.size)
        assertEquals(32, h.hash.size)
        assertEquals(50, h.iteraciones)
        assertEquals(120_000, DerivadorPin.ITERACIONES)
        assertEquals("PBKDF2WithHmacSHA1", DerivadorPin.ALGORITMO)
    }

    @Test
    fun K56_pbkdf2_cadaHashSeVerificaConSusPropiasIteraciones() {
        // Un hash creado con otras iteraciones sigue siendo válido: se puede subir el costo sin romper PIN viejos.
        val viejo = DerivadorPin.crear("2580", 10)
        val nuevo = DerivadorPin.crear("2580", 200)
        assertTrue(DerivadorPin.verificar("2580", viejo))
        assertTrue(DerivadorPin.verificar("2580", nuevo))
        val manipulado = HashPin(viejo.hash, viejo.sal, viejo.algoritmo, 11)
        assertFalse(DerivadorPin.verificar("2580", manipulado))
    }

    @Test
    fun K56_pbkdf2_algoritmoDesconocidoNuncaCoincide() {
        val h = DerivadorPin.crear("2580", 50)
        assertFalse(DerivadorPin.verificar("2580", HashPin(h.hash, h.sal, "NO-EXISTE", h.iteraciones)))
    }

    @Test
    fun K56_pbkdf2_laSalEsAleatoriaDeSecureRandomYElHashNoContieneElPin() {
        val h = DerivadorPin.crear("73915264", 50, SecureRandom())
        assertFalse(String(h.hash, Charsets.ISO_8859_1).contains("73915264"))
        assertFalse(h.toString().contains("73915264"))
    }

    @Test
    fun K56_pbkdf2_laComparacionEsEnTiempoConstante() {
        // Se exige por construcción: el código usa MessageDigest.isEqual y nunca contentEquals/== entre hashes.
        val fuente = File("src/main/java/io/github/cake/visordetexto/core/bloqueo/DerivadorPin.kt").readText(Charsets.UTF_8)
        assertTrue(fuente.contains("MessageDigest.isEqual(calculado, guardado.hash)"))
    }

    // ---------------- A1: política de intentos (reloj inyectado) ----------------

    @Test
    fun K56_intentos_primerosCuatroFallosNoEsperan() {
        for (f in 0..4) assertEquals(Espera.LIBRE, PoliticaIntentos.evaluar(f, 1000L, 1000L))
    }

    @Test
    fun K56_intentos_quintoFalloEspera30sYLaEsperaBaja() {
        val e = PoliticaIntentos.evaluar(5, ultimoFalloMs = 10_000L, ahoraMs = 10_000L)
        assertFalse(e.permitido)
        assertEquals(30_000L, e.faltanMs)
        assertEquals(10_000L, PoliticaIntentos.evaluar(5, 10_000L, 30_000L).faltanMs)
        assertEquals(1L, PoliticaIntentos.evaluar(5, 10_000L, 39_999L).faltanMs)
        assertEquals(Espera.LIBRE, PoliticaIntentos.evaluar(5, 10_000L, 40_000L))
    }

    @Test
    fun K56_intentos_cadaFalloAdicionalDuplicaLaEspera() {
        val esperados = listOf(5 to 30, 6 to 60, 7 to 120, 8 to 240, 9 to 480)
        for ((fallos, segundos) in esperados) assertEquals("fallos=$fallos", segundos * 1000L, PoliticaIntentos.esperaTotalMs(fallos))
    }

    @Test
    fun K56_intentos_topeDeQuinceMinutos() {
        assertEquals(900_000L, PoliticaIntentos.esperaTotalMs(10))
        assertEquals(900_000L, PoliticaIntentos.esperaTotalMs(11))
        assertEquals(900_000L, PoliticaIntentos.esperaTotalMs(50))
        assertEquals(900_000L, PoliticaIntentos.esperaTotalMs(1_000_000))
        assertEquals(0L, PoliticaIntentos.esperaTotalMs(0))
    }

    @Test
    fun K56_intentos_unRelojQueRetrocedeNuncaDaMasQueLaEsperaCompleta() {
        // Ultimo fallo "en el futuro" (reinicio del reloj monotónico).
        val e = PoliticaIntentos.evaluar(5, ultimoFalloMs = 500_000L, ahoraMs = 1_000L)
        assertEquals(30_000L, e.faltanMs)
        assertEquals(1_000L, PoliticaIntentos.normalizarUltimoFallo(500_000L, 1_000L))
        assertEquals(700L, PoliticaIntentos.normalizarUltimoFallo(700L, 1_000L))
    }

    @Test
    fun K56_intentos_flujoConControladorYRelojInyectado() {
        val (c, reloj, _) = nuevo()
        assertEquals(ResultadoOperacion.Hecho, c.activar("2580", "2580"))
        // Cuatro fallos: sin espera, con intentos restantes.
        for (i in 1..4) {
            val r = c.intentarPin("0000") as ResultadoPin.Incorrecto
            assertEquals(i, r.fallos)
            assertEquals(5 - i, r.restantes)
            assertEquals(0L, r.esperaMs)
        }
        // Quinto fallo: 30 s.
        val quinto = c.intentarPin("0001") as ResultadoPin.Incorrecto
        assertEquals(30_000L, quinto.esperaMs)
        // Durante la espera ni siquiera el PIN correcto entra.
        assertEquals(ResultadoPin.Esperar(30_000L), c.intentarPin("2580"))
        reloj.avanzar(10_000L)
        assertEquals(ResultadoPin.Esperar(20_000L), c.intentarPin("2580"))
        reloj.avanzar(20_000L)
        // Pasada la espera, un sexto fallo duplica: 60 s.
        val sexto = c.intentarPin("0001") as ResultadoPin.Incorrecto
        assertEquals(60_000L, sexto.esperaMs)
        reloj.avanzar(60_000L)
        // El acierto reinicia todo.
        assertEquals(ResultadoPin.Correcto, c.intentarPin("2580"))
        assertEquals(0, c.estado().fallos)
        assertTrue(c.espera().permitido)
        val tras = c.intentarPin("0001") as ResultadoPin.Incorrecto
        assertEquals(1, tras.fallos)
    }

    @Test
    fun K56_intentos_cambiarLaHoraDelTelefonoNoAnulaLaEspera() {
        val (c, reloj, _) = nuevo()
        c.activar("2580", "2580")
        repeat(5) { c.intentarPin("0001") }
        // La hora de pared salta una semana; el reloj monotónico no.
        reloj.fecha += 7L * 24 * 3_600_000L
        assertEquals(ResultadoPin.Esperar(30_000L), c.intentarPin("2580"))
    }

    @Test
    fun K56_intentos_reinicioDelTelefonoNoSaltaLaEspera() {
        val (c, reloj, almacen) = nuevo()
        c.activar("2580", "2580")
        reloj.mono = 5_000_000L
        repeat(5) { c.intentarPin("0001") }
        // El teléfono se reinicia: elapsedRealtime vuelve casi a cero.
        reloj.mono = 2_000L
        val e = c.espera()
        assertFalse(e.permitido)
        assertEquals(30_000L, e.faltanMs)
        // Queda corregido en el almacén y la espera ya corre normalmente.
        assertEquals(2_000L, almacen.configuracion!!.ultimoFallo)
        reloj.avanzar(30_000L)
        assertTrue(c.espera().permitido)
    }

    // ---------------- Controlador: activar, cambiar, desactivar ----------------

    @Test
    fun K56_controlador_apagadoPorDefecto() {
        val (c, _, almacen) = nuevo()
        assertEquals(EstadoBloqueo.APAGADO, c.estado())
        assertFalse(c.estado().activado)
        assertEquals(ResultadoPin.SinBloqueo, c.intentarPin("2580"))
        assertNull(almacen.configuracion)
    }

    @Test
    fun K56_controlador_activarExigeValidezYCoincidencia() {
        val (c, _, _) = nuevo()
        assertEquals(ResultadoOperacion.Rechazado(ValidadorPin.MENSAJE_SECUENCIA), c.activar("1234", "1234"))
        assertEquals(ResultadoOperacion.Rechazado(ValidadorPin.MENSAJE_NO_COINCIDEN), c.activar("2580", "2581"))
        assertFalse(c.estado().activado)
        assertEquals(ResultadoOperacion.Hecho, c.activar("2580", "2580"))
        assertTrue(c.estado().activado)
        assertTrue(c.activar("1357", "1357") is ResultadoOperacion.Rechazado)
    }

    @Test
    fun K56_controlador_elPinEnClaroNoSeGuardaNiSeRegistra() {
        val (c, _, almacen) = nuevo()
        c.activar("73915264", "73915264")
        c.intentarPin("73915264")
        c.intentarPin("11223344")
        val config = almacen.configuracion!!
        val todo = String(config.hash!!.hash, Charsets.ISO_8859_1) + String(config.hash!!.sal, Charsets.ISO_8859_1) +
            almacen.registros.joinToString { it.toString() } + config.hash.toString()
        assertFalse(todo.contains("73915264"))
        assertFalse(todo.contains("11223344"))
        assertEquals("PBKDF2WithHmacSHA1", config.hash!!.algoritmo)
    }

    @Test
    fun K56_controlador_registraAciertosYFallosConMetodo() {
        val (c, reloj, almacen) = nuevo()
        c.activar("2580", "2580")
        c.intentarPin("0001")
        reloj.avanzar(1000)
        c.intentarPin("2580")
        reloj.avanzar(1000)
        c.registrarHuella(true)
        val r = c.registros()
        assertEquals(3, r.size)
        assertEquals(MetodoAcceso.HUELLA, r[0].metodo)
        assertTrue(r[0].exito)
        assertEquals(MetodoAcceso.PIN, r[1].metodo)
        assertTrue(r[1].exito)
        assertEquals(MetodoAcceso.PIN, r[2].metodo)
        assertFalse(r[2].exito)
        assertTrue(r[0].fecha > r[2].fecha)
        assertEquals(3, almacen.registros.size)
    }

    @Test
    fun K56_controlador_registroConservaSoloLos100MasRecientes() {
        val (c, reloj, _) = nuevo()
        c.activar("2580", "2580")
        repeat(130) {
            c.registrarHuella(true)
            reloj.avanzar(1)
        }
        val r = c.registros()
        assertEquals(100, r.size)
        assertTrue(r.zipWithNext().all { (a, b) -> a.fecha > b.fecha })
        assertTrue(c.borrarRegistros("0001") is ResultadoOperacion.Rechazado)
        assertEquals(100, c.registros().size)
        assertEquals(ResultadoOperacion.Hecho, c.borrarRegistros("2580"))
        assertTrue(c.registros().none { it.metodo == MetodoAcceso.HUELLA })
    }

    @Test
    fun K56_controlador_borrarRegistroPidePinYSinBloqueoSeRechaza() {
        val (c, _, almacen) = nuevo()
        assertTrue(c.borrarRegistros("2580") is ResultadoOperacion.Rechazado)
        c.activar("2580", "2580")
        c.registrarHuella(true)
        assertTrue(c.borrarRegistros("1111") is ResultadoOperacion.Rechazado)
        assertEquals(1, almacen.registros.count { it.metodo == MetodoAcceso.HUELLA })
        repeat(4) { c.borrarRegistros("0001") }
        // Cinco fallos en total activan la espera: ni el PIN correcto borra durante ella.
        assertTrue(c.borrarRegistros("2580") is ResultadoOperacion.Esperar)
    }

    @Test
    fun K56_controlador_cambiarPinPideElActualYValidaElNuevo() {
        val (c, _, almacen) = nuevo()
        c.activar("2580", "2580")
        c.usarHuella(true)
        assertTrue(c.cambiarPin("0001", "1357", "1357") is ResultadoOperacion.Rechazado)
        assertEquals(1, c.estado().fallos)
        assertEquals(ResultadoOperacion.Rechazado(ValidadorPin.MENSAJE_IGUALES), c.cambiarPin("2580", "5555", "5555"))
        assertEquals(ResultadoOperacion.Rechazado(ValidadorPin.MENSAJE_NO_COINCIDEN), c.cambiarPin("2580", "1357", "1358"))
        val antes = almacen.configuracion!!.hash
        assertEquals(ResultadoOperacion.Hecho, c.cambiarPin("2580", "1357", "1357"))
        assertNotEquals(antes, almacen.configuracion!!.hash)
        assertEquals(ResultadoPin.Incorrecto(1, 4, 0L), c.intentarPin("2580"))
        assertEquals(ResultadoPin.Correcto, c.intentarPin("1357"))
        // La huella elegida se conserva al cambiar el PIN.
        assertTrue(c.estado().tieneHuella)
    }

    @Test
    fun K56_controlador_desactivarPidePinYBorraHashSalYRegistro() {
        val (c, _, almacen) = nuevo()
        c.activar("2580", "2580")
        c.intentarPin("2580")
        assertTrue(almacen.registros.isNotEmpty())
        val rechazo = c.desactivar("0001")
        assertTrue(rechazo is ResultadoOperacion.Rechazado)
        assertTrue(c.estado().activado)
        assertEquals(ResultadoOperacion.Hecho, c.desactivar("2580"))
        assertNull(almacen.configuracion)
        assertTrue(almacen.registros.isEmpty())
        assertEquals(EstadoBloqueo.APAGADO, c.estado())
    }

    @Test
    fun K56_controlador_desactivarDuranteEsperaNoDejaAdivinar() {
        val (c, _, _) = nuevo()
        c.activar("2580", "2580")
        repeat(5) { c.intentarPin("0001") }
        assertEquals(ResultadoOperacion.Esperar(30_000L), c.desactivar("2580"))
        assertTrue(c.estado().activado)
    }

    @Test
    fun K56_controlador_huellaSePermiteDuranteLaEsperaYReiniciaLosFallos() {
        val (c, _, _) = nuevo()
        c.activar("2580", "2580")
        c.usarHuella(true)
        repeat(5) { c.intentarPin("0001") }
        assertFalse(c.espera().permitido)
        c.registrarHuella(true)
        assertTrue(c.espera().permitido)
        assertEquals(0, c.estado().fallos)
    }

    @Test
    fun K56_controlador_huellaFallidaSoloSeRegistra() {
        val (c, _, _) = nuevo()
        c.activar("2580", "2580")
        c.registrarHuella(false)
        assertEquals(0, c.estado().fallos)
        assertFalse(c.registros().single().exito)
    }

    @Test
    fun K56_controlador_registrarHuellaConBloqueoApagadoNoHaceNada() {
        val (c, _, almacen) = nuevo()
        c.registrarHuella(true)
        assertTrue(almacen.registros.isEmpty())
    }

    @Test
    fun K56_controlador_elCoreNoImportaAndroid() {
        val dir = File("src/main/java/io/github/cake/visordetexto/core/bloqueo")
        val archivos = dir.listFiles { f -> f.extension == "kt" }!!
        assertTrue(archivos.size >= 5)
        for (f in archivos) {
            val t = f.readText(Charsets.UTF_8)
            assertFalse("${f.name} importa android.*", Regex("""^\s*import\s+android\.""", RegexOption.MULTILINE).containsMatchIn(t))
            assertFalse("${f.name} importa androidx.*", Regex("""^\s*import\s+androidx\.""", RegexOption.MULTILINE).containsMatchIn(t))
            assertFalse("${f.name} usa System.currentTimeMillis", t.contains("System.currentTimeMillis"))
            assertFalse("${f.name} usa nanoTime", t.contains("System.nanoTime"))
        }
        assertNotNull(dir)
    }

    // ---------------- A5/A6: cuándo se bloquea y el intent retenido ----------------

    @Test
    fun K56_guardia_bloqueaEnFrioSoloSiEstaActivado() {
        val g = GuardiaSesion<String>()
        g.alCrear(activado = false)
        assertFalse(g.bloqueada)
        g.alCrear(activado = true)
        assertTrue(g.bloqueada)
    }

    @Test
    fun K56_guardia_bloqueaAlVolverTras60sOMas() {
        val g = GuardiaSesion<String>()
        g.alCrear(false)
        g.alDetener(1_000L)
        assertFalse(g.alIniciar(1_000L + 59_999L, activado = true))
        assertFalse(g.bloqueada)
        g.alDetener(1_000L)
        assertTrue(g.alIniciar(1_000L + 60_000L, activado = true))
        assertTrue(g.bloqueada)
    }

    @Test
    fun K56_guardia_sinBloqueoActivadoNuncaBloquea() {
        val g = GuardiaSesion<String>()
        g.alCrear(false)
        g.alDetener(0L)
        assertFalse(g.alIniciar(10_000_000L, activado = false))
        assertFalse(g.bloqueada)
    }

    @Test
    fun K56_guardia_umbralInyectableYAlIniciarEsIdempotente() {
        val g = GuardiaSesion<String>(umbralMs = 0L)
        g.alCrear(false)
        g.alDetener(5L)
        assertTrue(g.alIniciar(5L, true))
        g.desbloquear()
        // Una segunda llamada (por ejemplo onNewIntent y luego onStart) no vuelve a bloquear.
        assertFalse(g.alIniciar(99_999L, true))
        assertFalse(g.bloqueada)
    }

    @Test
    fun K56_guardia_relojQueRetrocedeSeTrataComoTiempoAgotado() {
        val g = GuardiaSesion<String>()
        g.alCrear(false)
        g.alDetener(900_000L)
        assertTrue(g.alIniciar(100L, true))
    }

    @Test
    fun K56_guardia_retieneElIntentYLoEntregaUnaSolaVezAlDesbloquear() {
        val g = GuardiaSesion<String>()
        g.alCrear(activado = true)
        g.retener("content://doc/1")
        g.retener("content://doc/2")
        assertTrue(g.bloqueada)
        assertEquals("content://doc/2", g.pendiente)
        assertEquals("content://doc/2", g.desbloquear())
        assertFalse(g.bloqueada)
        assertNull(g.desbloquear())
        assertNull(g.pendiente)
    }

    @Test
    fun K56_guardia_desactivarElBloqueoLiberaYOlvidaLoRetenido() {
        val g = GuardiaSesion<String>()
        g.alCrear(true)
        g.retener("x")
        g.alCambiarActivado(false)
        assertFalse(g.bloqueada)
        assertNull(g.pendiente)
    }
}
