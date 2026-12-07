package io.github.cake.visordetexto.android

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import io.github.cake.visordetexto.core.narrador.FragmentoNarracion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/** Estado del narrador con la voz del sistema (K-23). Los índices de fragmento empiezan en 0. */
sealed interface EstadoNarrador {
    data object Inactivo : EstadoNarrador
    data object Preparando : EstadoNarrador
    data object Listo : EstadoNarrador
    data class Hablando(val indiceFragmento: Int, val total: Int) : EstadoNarrador
    data class EnPausa(val indiceFragmento: Int, val total: Int) : EstadoNarrador
    data class Error(val mensaje: String) : EstadoNarrador
}

/** Mensaje cuando el motor de voz no se pudo iniciar. */
const val MENSAJE_SIN_MOTOR_VOZ =
    "No hay un motor de voz disponible en el dispositivo. Puedes instalar uno desde los ajustes de Android"

private const val MAX_ADELANTE = 3
private const val AVISO_IDIOMA = "El motor de voz no soporta el idioma del dispositivo ni el español; se usa su idioma por defecto."

/**
 * Envoltorio de [TextToSpeech] (K-23). Usa solo el motor de voz instalado en el sistema.
 *
 * Reglas de uso: crear y llamar [preparar] desde el hilo principal. Mantiene en el motor como máximo
 * [MAX_ADELANTE] fragmentos pendientes (contando el que suena) y agrega el siguiente desde `onDone`,
 * para no llenar la cola del motor. Cada [narrar], [pausar], [reanudar] y [detener] abre una nueva
 * generación: los callbacks de una generación anterior se ignoran. Los callbacks llegan en un hilo
 * del motor, por eso el estado interno se protege con un candado y se publica en un [StateFlow].
 */
class Narrador(contexto: Context) {

    private val contexto = contexto.applicationContext
    private val candado = Any()

    private val _estado = MutableStateFlow<EstadoNarrador>(EstadoNarrador.Inactivo)

    /** Estado actual; seguro de leer desde cualquier hilo. */
    val estado: StateFlow<EstadoNarrador> = _estado.asStateFlow()

    private val _aviso = MutableStateFlow<String?>(null)

    /** Aviso no fatal (por ejemplo, que se usa el idioma por defecto del motor). */
    val aviso: StateFlow<String?> = _aviso.asStateFlow()

    private var tts: TextToSpeech? = null
    private var generacion = 0
    private var fragmentos: List<FragmentoNarracion> = emptyList()
    private var actual = 0
    private var siguienteAEncolar = 0
    private var velocidad = 1.0f
    private var pendiente: Pair<List<FragmentoNarracion>, Int>? = null

    /** Inicializa el motor. Si falla o no hay motor, el estado pasa a [EstadoNarrador.Error]. */
    fun preparar() {
        synchronized(candado) {
            if (_estado.value is EstadoNarrador.Preparando) return
            if (tts != null && _estado.value !is EstadoNarrador.Error) return
            descartarMotor()
            _estado.value = EstadoNarrador.Preparando
            try {
                tts = TextToSpeech(contexto) { codigo -> alIniciar(codigo) }
            } catch (e: Exception) {
                tts = null
                fallar(MENSAJE_SIN_MOTOR_VOZ)
            }
        }
    }

    private fun alIniciar(codigo: Int) {
        synchronized(candado) {
            val motor = tts
            if (motor == null || codigo != TextToSpeech.SUCCESS) {
                descartarMotor()
                fallar(MENSAJE_SIN_MOTOR_VOZ)
                return
            }
            try {
                motor.setOnUtteranceProgressListener(oyente)
                configurarIdioma(motor)
                motor.setSpeechRate(velocidad)
            } catch (e: Exception) {
                descartarMotor()
                fallar(MENSAJE_SIN_MOTOR_VOZ)
                return
            }
            _estado.value = EstadoNarrador.Listo
            val p = pendiente
            pendiente = null
            if (p != null) iniciar(p.first, p.second)
        }
    }

    private fun configurarIdioma(motor: TextToSpeech) {
        _aviso.value = null
        val candidatos = listOf(Locale.getDefault(), Locale.forLanguageTag("es"))
        for (loc in candidatos) {
            val r = motor.isLanguageAvailable(loc)
            if (r >= TextToSpeech.LANG_AVAILABLE && motor.setLanguage(loc) >= TextToSpeech.LANG_AVAILABLE) return
        }
        _aviso.value = AVISO_IDIOMA
    }

    /**
     * Narra [fragmentos] desde el índice [desde]. Si el motor aún no está listo, espera a estarlo.
     * Reemplaza cualquier narración anterior.
     */
    fun narrar(fragmentos: List<FragmentoNarracion>, desde: Int = 0) {
        if (fragmentos.isEmpty()) return
        synchronized(candado) {
            when (_estado.value) {
                is EstadoNarrador.Inactivo -> {
                    pendiente = fragmentos to desde
                    preparar()
                }
                is EstadoNarrador.Preparando -> pendiente = fragmentos to desde
                is EstadoNarrador.Error -> Unit
                else -> iniciar(fragmentos, desde)
            }
        }
    }

    /** Pausa recordando el fragmento actual (equivale a `stop()` del motor). */
    fun pausar() {
        synchronized(candado) {
            val e = _estado.value as? EstadoNarrador.Hablando ?: return
            generacion++
            tts?.stop()
            actual = e.indiceFragmento
            _estado.value = EstadoNarrador.EnPausa(e.indiceFragmento, e.total)
        }
    }

    /** Sigue desde el fragmento en el que se pausó. */
    fun reanudar() {
        synchronized(candado) {
            val e = _estado.value as? EstadoNarrador.EnPausa ?: return
            iniciar(fragmentos, e.indiceFragmento)
        }
    }

    /** Detiene la narración y vuelve al estado [EstadoNarrador.Listo]. */
    fun detener() {
        synchronized(candado) {
            pendiente = null
            generacion++
            tts?.stop()
            fragmentos = emptyList()
            if (tts != null && _estado.value !is EstadoNarrador.Error) _estado.value = EstadoNarrador.Listo
        }
    }

    /** Fija la velocidad, entre 0.5 y 2.0. Si está hablando, reinicia el fragmento actual con ella. */
    fun velocidad(v: Float) {
        synchronized(candado) {
            velocidad = if (v.isNaN()) 1.0f else v.coerceIn(0.5f, 2.0f)
            tts?.setSpeechRate(velocidad)
            val e = _estado.value
            if (e is EstadoNarrador.Hablando) iniciar(fragmentos, e.indiceFragmento)
        }
    }

    /** Libera el motor (`shutdown()`). Después hay que volver a llamar [preparar]. */
    fun liberar() {
        synchronized(candado) {
            pendiente = null
            generacion++
            fragmentos = emptyList()
            descartarMotor()
            _estado.value = EstadoNarrador.Inactivo
        }
    }

    // Todo lo que sigue se llama con el candado tomado.

    private fun descartarMotor() {
        generacion++
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (e: Exception) {
            // El motor ya estaba caído; no hay nada más que liberar.
        }
        tts = null
    }

    private fun fallar(mensaje: String) {
        _estado.value = EstadoNarrador.Error(mensaje)
    }

    private fun iniciar(lista: List<FragmentoNarracion>, desde: Int) {
        val motor = tts ?: return
        if (lista.isEmpty()) return
        generacion++
        motor.stop()
        fragmentos = lista
        actual = desde.coerceIn(0, lista.size - 1)
        siguienteAEncolar = actual
        _estado.value = EstadoNarrador.Hablando(actual, lista.size)
        encolar()
    }

    /** Encola hasta que haya [MAX_ADELANTE] pendientes contando el que suena. */
    private fun encolar() {
        val motor = tts ?: return
        while (siguienteAEncolar < fragmentos.size && siguienteAEncolar - actual < MAX_ADELANTE) {
            val i = siguienteAEncolar
            val r = motor.speak(fragmentos[i].texto, TextToSpeech.QUEUE_ADD, null, "narr-$generacion-$i")
            if (r != TextToSpeech.SUCCESS) {
                generacion++
                motor.stop()
                fallar("No se pudo leer en voz alta. Revisa el motor de voz en los ajustes de Android")
                return
            }
            siguienteAEncolar++
        }
    }

    /** Devuelve el índice si el id es de la generación vigente; si no, `null`. */
    private fun indiceVigente(id: String?): Int? {
        val partes = id?.split('-') ?: return null
        if (partes.size != 3 || partes[0] != "narr") return null
        if (partes[1].toIntOrNull() != generacion) return null
        return partes[2].toIntOrNull()
    }

    private val oyente = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) {
            synchronized(candado) {
                val i = indiceVigente(utteranceId) ?: return
                actual = i
                _estado.value = EstadoNarrador.Hablando(i, fragmentos.size)
            }
        }

        override fun onDone(utteranceId: String?) {
            synchronized(candado) {
                val i = indiceVigente(utteranceId) ?: return
                if (i + 1 >= fragmentos.size) {
                    generacion++
                    _estado.value = EstadoNarrador.Listo
                } else {
                    actual = i + 1
                    _estado.value = EstadoNarrador.Hablando(actual, fragmentos.size)
                    encolar()
                }
            }
        }

        @Deprecated("Lo exige la clase base; se usa la versión con código.")
        override fun onError(utteranceId: String?) = alError(utteranceId)

        override fun onError(utteranceId: String?, errorCode: Int) = alError(utteranceId)
    }

    private fun alError(id: String?) {
        synchronized(candado) {
            indiceVigente(id) ?: return
            generacion++
            tts?.stop()
            fallar("El motor de voz tuvo un error al leer. Revisa el motor de voz en los ajustes de Android")
        }
    }
}
