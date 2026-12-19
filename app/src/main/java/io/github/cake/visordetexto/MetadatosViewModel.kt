package io.github.cake.visordetexto

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.cake.visordetexto.android.DestinoEsOrigenException
import io.github.cake.visordetexto.android.MetadatosArchivo
import io.github.cake.visordetexto.core.analisis.muestraSegura
import io.github.cake.visordetexto.ui.MensajeGuardado
import io.github.cake.visordetexto.ui.TextosAyuda
import io.github.cake.visordetexto.android.abrirSalidaSegura
import io.github.cake.visordetexto.android.borrarDestinoSaf
import io.github.cake.visordetexto.android.esElOrigen
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.metadatos.InformeMetadatos
import io.github.cake.visordetexto.core.metadatos.LectorMetadatos
import io.github.cake.visordetexto.core.metadatos.LimpiadorMetadatos
import io.github.cake.visordetexto.core.metadatos.ResultadoLimpieza
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Estado del panel "Metadatos del documento" (K-19). */
sealed interface EstadoMetadatos {
    /** Leyendo el archivo. */
    data object Cargando : EstadoMetadatos

    /** Informe listo para mostrar. */
    class Listo(val informe: InformeMetadatos) : EstadoMetadatos

    /** El formato no se soporta o el archivo está dañado sin nada legible. */
    data object NoDisponible : EstadoMetadatos
}

/**
 * Lee los metadatos del archivo abierto y guarda la copia sin metadatos (K-19). La lectura y la
 * escritura corren en [Dispatchers.IO]. Nunca escribe en el archivo de origen: la copia va a un
 * [Uri] nuevo elegido por el usuario con el selector del sistema, y un destino igual al origen se rechaza.
 */
class MetadatosViewModel(application: Application) : AndroidViewModel(application) {

    private val _estado = MutableStateFlow<EstadoMetadatos?>(null)

    /** null = el panel está cerrado. */
    val estado: StateFlow<EstadoMetadatos?> = _estado.asStateFlow()

    private val _mensaje = MutableStateFlow<String?>(null)

    /** Texto pendiente para el Snackbar; llamar a [mensajeMostrado] al mostrarlo. */
    val mensaje: StateFlow<String?> = _mensaje.asStateFlow()

    private val _detalleMensaje = MutableStateFlow<String?>(null)

    /** K-ola5: texto completo del último [mensaje] para la acción "Ver"; null si el mensaje ya lo dice todo. */
    val detalleMensaje: StateFlow<String?> = _detalleMensaje.asStateFlow()

    private var archivo: ArchivoActual? = null
    private var trabajoLectura: Job? = null
    private var trabajoGuardado: Job? = null

    /** K-ola5: nivel de los mensajes de guardado (ver DocumentoViewModel.informacionDetallada). */
    @Volatile
    var informacionDetallada: Boolean = false

    fun mensajeMostrado() {
        _mensaje.value = null
        _detalleMensaje.value = null
    }

    /** Abre el panel y lee los metadatos de [actual] en segundo plano. */
    fun abrir(actual: ArchivoActual) {
        val formato = actual.formato ?: return
        archivo = actual
        trabajoLectura?.cancel()
        _estado.value = EstadoMetadatos.Cargando
        trabajoLectura = viewModelScope.launch {
            val resultado: EstadoMetadatos = try {
                withContext(Dispatchers.IO) {
                    val entrada = getApplication<Application>().contentResolver.openInputStream(actual.uri)
                    val informe = entrada?.use { LectorMetadatos.leer(formato, it) }
                    if (informe == null) EstadoMetadatos.NoDisponible else EstadoMetadatos.Listo(informe)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                EstadoMetadatos.NoDisponible
            }
            _estado.value = resultado
        }
    }

    /** Cierra el panel y cancela la lectura en curso. No cancela un guardado ya iniciado. */
    fun cerrar() {
        trabajoLectura?.cancel()
        _estado.value = null
    }

    /**
     * Escribe en [destino] una copia sin metadatos del archivo del panel. Rechaza un destino igual al
     * origen; si falla, borra el destino a medias.
     */
    fun guardarCopia(destino: Uri) {
        val actual = archivo
        val formato = actual?.formato
        if (actual == null || formato == null) {
            _mensaje.value = "No hay archivo para guardar"
            borrarDestinoSaf(getApplication<Application>().contentResolver, destino)
            return
        }
        if (esElOrigen(destino, actual.uri)) {
            _mensaje.value = "No se puede sobrescribir el archivo original"
            return
        }
        if (trabajoGuardado?.isActive == true) {
            _mensaje.value = "Ya hay un guardado en curso"
            borrarDestinoSaf(getApplication<Application>().contentResolver, destino)
            return
        }
        cerrar()
        trabajoGuardado = viewModelScope.launch {
            val texto = try {
                withContext(Dispatchers.IO) { escribirCopia(actual, formato, destino) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                MensajeGuardado("No se pudo guardar la copia", null)
            }
            _detalleMensaje.value = texto.detalle
            _mensaje.value = texto.texto
        }
    }

    private fun escribirCopia(
        actual: ArchivoActual,
        formato: FormatoDocumento,
        destino: Uri,
    ): MensajeGuardado {
        val resolver = getApplication<Application>().contentResolver
        try {
            val entrada = resolver.openInputStream(actual.uri) ?: throw java.io.IOException("sin entrada")
            val salida = try {
                abrirSalidaSegura(resolver, actual.uri, destino) ?: throw java.io.IOException("sin salida")
            } catch (e: Throwable) {
                entrada.close()
                throw e
            }
            val resultado = entrada.use { e -> salida.use { s -> LimpiadorMetadatos.limpiar(formato, e, s) } }
            when (resultado) {
                is ResultadoLimpieza.Exito -> {
                    val observar = if (resultado.observaciones.isNotEmpty()) " Revisa las observaciones del panel." else ""
                    val aviso = "Se quitaron ${resultado.camposQuitados} campos de metadatos.$observar"
                    val nombre = MetadatosArchivo.consultar(resolver, destino).nombre
                        ?: destino.lastPathSegment ?: "copia"
                    // Solo las observaciones son un aviso; el recuento de campos quitados no.
                    return TextosAyuda.mensajeGuardado(
                        muestraSegura(nombre, 80), aviso, informacionDetallada,
                        importante = resultado.observaciones.isNotEmpty(),
                    )
                }
                is ResultadoLimpieza.Error -> {
                    borrarDestinoSaf(resolver, destino)
                    return MensajeGuardado("No se pudo guardar la copia: ${resultado.detalle}", null)
                }
            }
        } catch (e: DestinoEsOrigenException) {
            return MensajeGuardado("No se puede sobrescribir el archivo original", null) // nunca se borra: es el original
        } catch (e: Throwable) {
            borrarDestinoSaf(resolver, destino)
            if (e is CancellationException) throw e
            return MensajeGuardado("No se pudo guardar la copia", null)
        }
    }
}
