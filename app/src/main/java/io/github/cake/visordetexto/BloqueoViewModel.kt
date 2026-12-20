package io.github.cake.visordetexto

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.annotation.VisibleForTesting
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.cake.visordetexto.android.BaseBloqueo
import io.github.cake.visordetexto.android.RelojSistema
import io.github.cake.visordetexto.core.bloqueo.ControladorBloqueo
import io.github.cake.visordetexto.core.bloqueo.EstadoBloqueo
import io.github.cake.visordetexto.core.bloqueo.GuardiaSesion
import io.github.cake.visordetexto.core.bloqueo.RegistroAcceso
import io.github.cake.visordetexto.core.bloqueo.ResultadoOperacion
import io.github.cake.visordetexto.core.bloqueo.ResultadoPin
import io.github.cake.visordetexto.ui.AccionesBloqueo
import io.github.cake.visordetexto.ui.TEXTO_MENSAJE_GENERICO_PIN
import io.github.cake.visordetexto.ui.textoEsperaPin
import io.github.cake.visordetexto.ui.textoPinIncorrecto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * K-56: bloqueo local opcional. Es el dueño de la base [BaseBloqueo] y de [GuardiaSesion] (cuándo se bloquea).
 *
 * - Apagado por defecto: sin la marca "activado" la app arranca exactamente como antes (sin pantalla de bloqueo).
 * - La base SQLite se abre y consulta SIEMPRE en Dispatchers.IO. Para decidir al instante, sin leer la base en el
 *   hilo principal, el arranque usa una marca booleana en SharedPreferences ("bloqueo_estado"); en segundo plano
 *   se contrasta con la base y, si difieren, manda la base.
 * - El PIN en claro solo pasa por argumentos de funciones: no se guarda, no se registra y no entra en el estado.
 */
class BloqueoViewModel(application: Application) : AndroidViewModel(application), AccionesBloqueo {

    private val marca = application.getSharedPreferences(ARCHIVO_MARCA, Context.MODE_PRIVATE)
    private val base by lazy { BaseBloqueo(application) }
    private val controlador by lazy { ControladorBloqueo(base, RelojSistema) }
    private val guardia = GuardiaSesion<Intent>(umbralMs)

    /**
     * Arranque prudente: se considera activado si la marca lo dice O si existe el archivo bloqueo.db (comprobar que
     * existe es un stat barato, no abre la base). Al desactivar el bloqueo el archivo se borra, así que "existe"
     * equivale a "activado". Si la base luego dice que está apagado, se libera (nunca se muestra contenido antes).
     */
    private val _activado = MutableStateFlow(
        marca.getBoolean(CLAVE_ACTIVADO, false) || application.getDatabasePath(BaseBloqueo.NOMBRE_ARCHIVO).exists(),
    )

    /** Marca de arranque: `true` si el bloqueo está activado. */
    val activado: StateFlow<Boolean> = _activado.asStateFlow()

    private val _bloqueada = MutableStateFlow(false)

    /** `true` mientras se debe mostrar la pantalla de bloqueo. */
    val bloqueada: StateFlow<Boolean> = _bloqueada.asStateFlow()

    private val _estado = MutableStateFlow(EstadoBloqueo(activado = _activado.value))

    /** Estado leído de la base (huella elegida, fallos). Mientras carga, solo [EstadoBloqueo.activado] es fiable. */
    val estado: StateFlow<EstadoBloqueo> = _estado.asStateFlow()

    private val _esperaHasta = MutableStateFlow(0L)

    /** Instante (elapsedRealtime) en que termina la espera por intentos fallidos; 0 si no hay. */
    val esperaHasta: StateFlow<Long> = _esperaHasta.asStateFlow()

    private val _mensaje = MutableStateFlow<String?>(null)

    /** Último mensaje de la pantalla de bloqueo (PIN incorrecto, etc.). */
    val mensaje: StateFlow<String?> = _mensaje.asStateFlow()

    private val _verificando = MutableStateFlow(false)
    val verificando: StateFlow<Boolean> = _verificando.asStateFlow()

    /** La huella se pide sola una vez por bloqueo; esta marca evita repetirla al rotar la pantalla. */
    var huellaPedida: Boolean = false

    init {
        guardia.alCrear(_activado.value)
        _bloqueada.value = guardia.bloqueada
        sincronizarConLaBase()
    }

    // ---------------- Ciclo de vida ----------------

    fun alDetener() {
        guardia.alDetener(SystemClock.elapsedRealtime())
    }

    /** Al volver a primer plano: bloquea si estuvo 60 s o más fuera. Idempotente. */
    fun alIniciar() {
        if (guardia.alIniciar(SystemClock.elapsedRealtime(), _activado.value)) {
            huellaPedida = false
            _mensaje.value = null
            _bloqueada.value = true
            refrescarEspera()
        }
    }

    /** Retiene el intent (por ejemplo "Abrir con") hasta desbloquear; no se pierde. */
    fun retener(intent: Intent) {
        guardia.retener(intent)
    }

    // ---------------- Pantalla de bloqueo ----------------

    /** Comprueba [pin]. Si es correcto desbloquea y entrega a [alDesbloquear] el intent retenido (o `null`). */
    fun intentarPin(pin: String, alDesbloquear: (Intent?) -> Unit) {
        if (_verificando.value) return
        _verificando.value = true
        viewModelScope.launch {
            val resultado = try {
                withContext(Dispatchers.IO) { controlador.intentarPin(pin) }
            } catch (e: Exception) {
                null
            }
            _verificando.value = false
            when (resultado) {
                null -> _mensaje.value = TEXTO_MENSAJE_GENERICO_PIN
                ResultadoPin.Correcto, ResultadoPin.SinBloqueo -> liberar(alDesbloquear)
                is ResultadoPin.Incorrecto -> {
                    if (resultado.esperaMs > 0L) {
                        _esperaHasta.value = SystemClock.elapsedRealtime() + resultado.esperaMs
                        _mensaje.value = null
                    } else {
                        _mensaje.value = textoPinIncorrecto(resultado.restantes)
                    }
                    publicarEstado()
                }
                is ResultadoPin.Esperar -> {
                    _esperaHasta.value = SystemClock.elapsedRealtime() + resultado.faltanMs
                    _mensaje.value = null
                }
            }
        }
    }

    /** La huella la verificó el sistema: se anota el acceso y se desbloquea (también durante una espera por PIN). */
    fun huellaCorrecta(alDesbloquear: (Intent?) -> Unit) {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { controlador.registrarHuella(true) } }
            liberar(alDesbloquear)
        }
    }

    /** Una huella no reconocida: solo se anota en el registro. */
    fun huellaFallida() {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { controlador.registrarHuella(false) } }
        }
    }

    private fun liberar(alDesbloquear: (Intent?) -> Unit) {
        _mensaje.value = null
        _esperaHasta.value = 0L
        huellaPedida = false
        val retenido = guardia.desbloquear()
        _bloqueada.value = false
        publicarEstado()
        alDesbloquear(retenido)
    }

    // ---------------- Ajustes (AccionesBloqueo) ----------------

    override fun activar(pin: String, repetido: String, alTerminar: (String?) -> Unit) =
        operar(alTerminar, { controlador.activar(pin, repetido) }) { cambiarActivado(true) }

    override fun cambiarPin(actual: String, nuevo: String, repetido: String, alTerminar: (String?) -> Unit) =
        operar(alTerminar, { controlador.cambiarPin(actual, nuevo, repetido) }) { }

    override fun desactivar(pin: String, alTerminar: (String?) -> Unit) =
        operar(
            alTerminar,
            {
                val r = controlador.desactivar(pin)
                // Tras borrar los datos se borra también el archivo (y restos -wal/-journal).
                if (r == ResultadoOperacion.Hecho) borrarArchivoDeLaBase()
                r
            },
        ) { cambiarActivado(false) }

    /** Cierra la base y borra el archivo bloqueo.db con sus archivos auxiliares. Solo en Dispatchers.IO. */
    private fun borrarArchivoDeLaBase() {
        base.close()
        getApplication<Application>().deleteDatabase(BaseBloqueo.NOMBRE_ARCHIVO)
    }

    override fun usarHuella(activa: Boolean, alTerminar: (String?) -> Unit) =
        operar(alTerminar, { controlador.usarHuella(activa) }) { }

    override fun cargarRegistro(alTerminar: (List<RegistroAcceso>) -> Unit) {
        viewModelScope.launch {
            val lista = runCatching { withContext(Dispatchers.IO) { controlador.registros() } }.getOrDefault(emptyList())
            alTerminar(lista)
        }
    }

    override fun borrarRegistro(pin: String, alTerminar: (String?) -> Unit) =
        operar(alTerminar, { controlador.borrarRegistros(pin) }) { }

    private fun operar(
        alTerminar: (String?) -> Unit,
        trabajo: () -> ResultadoOperacion,
        alExito: () -> Unit,
    ) {
        viewModelScope.launch {
            val resultado = try {
                withContext(Dispatchers.IO) { trabajo() }
            } catch (e: Exception) {
                ResultadoOperacion.Rechazado("No se pudo completar la operación. Inténtalo de nuevo.")
            }
            when (resultado) {
                ResultadoOperacion.Hecho -> {
                    alExito()
                    publicarEstado()
                    alTerminar(null)
                }
                is ResultadoOperacion.Rechazado -> alTerminar(resultado.mensaje)
                is ResultadoOperacion.Esperar -> alTerminar(textoEsperaPin(resultado.faltanMs))
            }
        }
    }

    private fun cambiarActivado(valor: Boolean) {
        marca.edit().putBoolean(CLAVE_ACTIVADO, valor).apply()
        _activado.value = valor
        guardia.alCambiarActivado(valor)
        _bloqueada.value = guardia.bloqueada
    }

    // ---------------- Sincronización con la base ----------------

    private fun sincronizarConLaBase() {
        // Instalación limpia (bloqueo nunca creado): no hay nada que leer y no se crea ningún archivo.
        if (!_activado.value && !getApplication<Application>().getDatabasePath(BaseBloqueo.NOMBRE_ARCHIVO).exists()) return
        viewModelScope.launch {
            val leido = runCatching {
                withContext(Dispatchers.IO) { controlador.estado() to controlador.espera() }
            }.getOrNull()
            if (leido == null) return@launch
            val (estadoBase, espera) = leido
            _estado.value = estadoBase
            // La base manda: se alinea la marca con lo que ella dice.
            marca.edit().putBoolean(CLAVE_ACTIVADO, estadoBase.activado).apply()
            if (estadoBase.activado != _activado.value) {
                _activado.value = estadoBase.activado
                if (estadoBase.activado) {
                    guardia.alCrear(true)
                    _bloqueada.value = true
                } else {
                    guardia.alCambiarActivado(false)
                    _bloqueada.value = false
                }
            }
            // Apagado pero con un archivo sobrante (por ejemplo vacío): se borra para que "existe" siga significando "activado".
            if (!estadoBase.activado) runCatching { withContext(Dispatchers.IO) { borrarArchivoDeLaBase() } }
            if (!espera.permitido) _esperaHasta.value = SystemClock.elapsedRealtime() + espera.faltanMs
        }
    }

    private fun refrescarEspera() {
        viewModelScope.launch {
            val espera = runCatching { withContext(Dispatchers.IO) { controlador.espera() } }.getOrNull() ?: return@launch
            _esperaHasta.value = if (espera.permitido) 0L else SystemClock.elapsedRealtime() + espera.faltanMs
            publicarEstado()
        }
    }

    private fun publicarEstado() {
        // Apagado: no se abre la base (abrirla volvería a crear el archivo que se acaba de borrar).
        if (!_activado.value) {
            _estado.value = EstadoBloqueo.APAGADO
            return
        }
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { controlador.estado() } }.getOrNull()?.let { _estado.value = it }
        }
    }

    companion object {
        private const val ARCHIVO_MARCA = "bloqueo_estado"
        private const val CLAVE_ACTIVADO = "activado"

        /**
         * Tiempo en segundo plano que dispara el bloqueo. Fijo en 60 s en la app; las pruebas instrumentadas lo
         * bajan para no esperar un minuto real. Se lee al crear el ViewModel.
         */
        @VisibleForTesting
        @Volatile
        var umbralMs: Long = GuardiaSesion.UMBRAL_POR_DEFECTO_MS

        /** Para pruebas instrumentadas: olvida la marca de arranque. */
        @VisibleForTesting
        fun borrarMarca(contexto: Context) {
            contexto.applicationContext.getSharedPreferences(ARCHIVO_MARCA, Context.MODE_PRIVATE).edit().clear().commit()
        }

        @VisibleForTesting
        fun fijarMarca(contexto: Context, activado: Boolean) {
            contexto.applicationContext.getSharedPreferences(ARCHIVO_MARCA, Context.MODE_PRIVATE)
                .edit().putBoolean(CLAVE_ACTIVADO, activado).commit()
        }
    }
}
