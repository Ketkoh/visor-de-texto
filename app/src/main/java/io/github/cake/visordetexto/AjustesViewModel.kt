package io.github.cake.visordetexto

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import io.github.cake.visordetexto.android.AjustesRepositorio
import io.github.cake.visordetexto.core.AjustesLectura
import io.github.cake.visordetexto.core.FuenteLectura
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Estado de los ajustes de lectura (K-18 / RF-09).
 *
 * DESVIACIÓN aditiva de arquitectura (autorizada): el encargo no menciona este ViewModel. Se agrega
 * aparte de [VisorViewModel] para separar responsabilidades: aquel gestiona la sesión del archivo
 * (generación, cerrojo, índice, caché, K-04b/K-15) y este solo guarda cuatro preferencias. Así K-18
 * no modifica la gestión de sesiones ni la caché, y los ajustes no se reinician al abrir otro archivo.
 *
 * - Carga las preferencias una sola vez, al crearse, mediante [AjustesRepositorio] (ya normalizadas).
 * - Expone [ajustes] como StateFlow: la lista de líneas se recompone al instante, sin reabrir el archivo.
 * - Cada cambio se normaliza, se publica y se guarda. Un cambio que no altera nada no escribe.
 * - Sobrevive a la rotación (se obtiene con ViewModelProvider de la Activity). Tras la muerte del
 *   proceso se vuelve a crear y recupera el último valor guardado.
 *
 * La carga inicial es síncrona a propósito: es un archivo de cuatro valores y así la primera
 * composición ya usa los ajustes guardados, sin un primer cuadro con los valores por defecto.
 */
class AjustesViewModel(application: Application) : AndroidViewModel(application) {

    private val repositorio = AjustesRepositorio(application)
    private val cerrojo = Any()

    private val _ajustes = MutableStateFlow(repositorio.cargar())
    val ajustes: StateFlow<AjustesLectura> = _ajustes.asStateFlow()

    fun cambiarTamanoFuente(valor: Int) = actualizar { it.copy(tamanoFuente = valor) }

    fun cambiarInterlineado(valor: Float) = actualizar { it.copy(interlineado = valor) }

    fun cambiarAltoContraste(activo: Boolean) = actualizar { it.copy(altoContraste = activo) }

    fun cambiarLecturaBionica(activa: Boolean) = actualizar { it.copy(lecturaBionica = activa) }

    fun cambiarFuente(fuente: FuenteLectura) = actualizar { it.copy(fuente = fuente) }

    /**
     * Aplica [cambio] al estado actual, normaliza el resultado y, si difiere del actual, lo publica y
     * lo guarda. El cerrojo hace atómica la secuencia leer-cambiar-publicar-guardar.
     */
    fun actualizar(cambio: (AjustesLectura) -> AjustesLectura) {
        synchronized(cerrojo) {
            val actual = _ajustes.value
            val nuevo = cambio(actual).normalizado()
            if (nuevo == actual) return
            _ajustes.value = nuevo
            repositorio.guardar(nuevo)
        }
    }
}