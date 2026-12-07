package io.github.cake.visordetexto

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.cake.visordetexto.android.EstadoNarrador
import io.github.cake.visordetexto.android.Narrador
import io.github.cake.visordetexto.core.documento.Documento
import io.github.cake.visordetexto.core.narrador.FragmentadorNarracion
import io.github.cake.visordetexto.core.narrador.FragmentoNarracion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * ViewModel del narrador con la voz del sistema (K-23, fase A: aún no está conectado a la interfaz).
 *
 * El [Narrador] se crea en la primera narración. La fragmentación corre en [Dispatchers.Default] y
 * el motor de voz se libera en [onCleared].
 */
class NarradorViewModel(application: Application) : AndroidViewModel(application) {

    private val _estado = MutableStateFlow<EstadoNarrador>(EstadoNarrador.Inactivo)

    /** Estado del narrador; es [EstadoNarrador.Inactivo] hasta la primera narración. */
    val estado: StateFlow<EstadoNarrador> = _estado.asStateFlow()

    private val _aviso = MutableStateFlow<String?>(null)

    /** Aviso no fatal del narrador (por ejemplo, idioma por defecto del motor). */
    val aviso: StateFlow<String?> = _aviso.asStateFlow()

    private var narrador: Narrador? = null
    private var trabajo: Job? = null
    private var velocidadElegida = 1.0f

    private fun obtenerNarrador(): Narrador {
        narrador?.let { return it }
        val nuevo = Narrador(getApplication())
        narrador = nuevo
        nuevo.velocidad(velocidadElegida)
        viewModelScope.launch { nuevo.estado.collect { _estado.value = it } }
        viewModelScope.launch { nuevo.aviso.collect { _aviso.value = it } }
        return nuevo
    }

    /** Narra todo el [doc] desde el principio. */
    fun narrarDocumento(doc: Documento) = fragmentarYNarrar(0) { FragmentadorNarracion.desdeDocumento(doc) }

    /** Narra texto plano. [desde] es el índice del fragmento con el que se empieza. */
    fun narrarLineas(lineas: Sequence<Pair<Long, String>>, desde: Int = 0) =
        fragmentarYNarrar(desde) { FragmentadorNarracion.desdeLineas(lineas) }

    private fun fragmentarYNarrar(desde: Int, fragmentar: () -> List<FragmentoNarracion>) {
        trabajo?.cancel()
        trabajo = viewModelScope.launch {
            val fragmentos = withContext(Dispatchers.Default) { fragmentar() }
            if (fragmentos.isNotEmpty()) obtenerNarrador().narrar(fragmentos, desde)
        }
    }

    fun pausar() {
        narrador?.pausar()
    }

    fun reanudar() {
        narrador?.reanudar()
    }

    fun detener() {
        trabajo?.cancel()
        narrador?.detener()
    }

    /** Cambia la velocidad de lectura (0.5 a 2.0). */
    fun velocidad(v: Float) {
        velocidadElegida = v
        narrador?.velocidad(v)
    }

    override fun onCleared() {
        trabajo?.cancel()
        narrador?.liberar()
        narrador = null
        super.onCleared()
    }
}
