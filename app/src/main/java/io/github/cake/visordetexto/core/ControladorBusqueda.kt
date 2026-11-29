package io.github.cake.visordetexto.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.nio.charset.Charset
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * Estados observables del controlador de búsqueda (K-17b, RF-07).
 */
sealed interface EstadoBusqueda {
    data object Inactiva : EstadoBusqueda
    data object Buscando : EstadoBusqueda
    data class Encontrada(val linea: Long, val offset: Long) : EstadoBusqueda
    data class EncontradaSinLineaAun(val offset: Long) : EstadoBusqueda
    data object LlegoAlFinal : EstadoBusqueda
    data object NoEncontrada : EstadoBusqueda
    data object Cancelada : EstadoBusqueda
    data class Error(val mensaje: String) : EstadoBusqueda
}

/**
 * Ejecuta búsquedas literales de K-17a fuera del hilo principal con cancelación cooperativa,
 * aislamiento de solicitudes concurrentes y cálculo de línea mediante [lineaDeOffset] (K-17b, RF-07).
 */
class ControladorBusqueda(
    private val alcance: CoroutineScope,
    private val despachador: CoroutineDispatcher = Dispatchers.IO,
    private val fuente: () -> FuenteBytes?,
    private val indice: () -> IndiceLineas?,
) {
    private data class ParametrosBusqueda(
        val consulta: String,
        val charset: Charset,
        val ignorarMayusculasAscii: Boolean,
        val longitudConsultaBytes: Int,
    )

    private val _estado = MutableStateFlow<EstadoBusqueda>(EstadoBusqueda.Inactiva)
    val estado: StateFlow<EstadoBusqueda> = _estado.asStateFlow()

    private val trabajoActual = AtomicReference<Job?>(null)
    private val generacion = AtomicLong(0L)

    @Volatile
    private var ultimaBusqueda: ParametrosBusqueda? = null

    @Volatile
    private var siguienteDesdeByte: Long = 0L

    /** Inicia una nueva búsqueda desde el byte 0 cancelando cualquier búsqueda en curso (R1, R4). */
    fun buscar(consulta: String, charset: Charset, ignorarMayusculasAscii: Boolean) {
        val gen = generacion.incrementAndGet()
        trabajoActual.getAndSet(null)?.cancel()

        if (consulta.isEmpty()) {
            ultimaBusqueda = null
            siguienteDesdeByte = 0L
            _estado.value = EstadoBusqueda.Error("Escribe un texto para buscar")
            return
        }

        val fuenteActual = fuente()
        if (fuenteActual == null) {
            ultimaBusqueda = null
            siguienteDesdeByte = 0L
            _estado.value = EstadoBusqueda.Error("Abre un archivo primero")
            return
        }

        val bytesConsulta = consulta.toByteArray(charset).size
        val params = ParametrosBusqueda(
            consulta = consulta,
            charset = charset,
            ignorarMayusculasAscii = ignorarMayusculasAscii,
            longitudConsultaBytes = bytesConsulta,
        )
        ultimaBusqueda = params
        siguienteDesdeByte = 0L
        lanzarBusqueda(gen = gen, fuenteActual = fuenteActual, params = params, desdeByte = 0L)
    }
    /** Busca la siguiente aparición sin solapamiento o reinicia desde 0 si estaba en [EstadoBusqueda.LlegoAlFinal] (R3). */
    fun siguiente() {
        val params = ultimaBusqueda ?: return
        val gen = generacion.incrementAndGet()
        trabajoActual.getAndSet(null)?.cancel()

        val fuenteActual = fuente()
        if (fuenteActual == null) {
            _estado.value = EstadoBusqueda.Error("Abre un archivo primero")
            return
        }

        val desde = if (_estado.value is EstadoBusqueda.LlegoAlFinal) 0L else siguienteDesdeByte
        lanzarBusqueda(gen = gen, fuenteActual = fuenteActual, params = params, desdeByte = desde)
    }

    /** Cancela la búsqueda en curso; si estaba buscando, publica [EstadoBusqueda.Cancelada] (R5). */
    fun cancelar() {
        generacion.incrementAndGet()
        val previo = trabajoActual.getAndSet(null)
        previo?.cancel()
        if (_estado.value is EstadoBusqueda.Buscando) {
            _estado.value = EstadoBusqueda.Cancelada
        }
    }

    /** Cancela cualquier búsqueda en curso y deja el estado en [EstadoBusqueda.Inactiva] (al cambiar de archivo). */
    fun reiniciar() {
        generacion.incrementAndGet()
        trabajoActual.getAndSet(null)?.cancel()
        ultimaBusqueda = null
        siguienteDesdeByte = 0L
        _estado.value = EstadoBusqueda.Inactiva
    }

    private fun lanzarBusqueda(
        gen: Long,
        fuenteActual: FuenteBytes,
        params: ParametrosBusqueda,
        desdeByte: Long,
    ) {
        if (generacion.get() != gen) return
        _estado.value = EstadoBusqueda.Buscando

        val job = alcance.launch(despachador) {
            try {
                val resultado = buscarSiguiente(
                    fuente = fuenteActual,
                    consulta = params.consulta,
                    charset = params.charset,
                    desdeByte = desdeByte,
                    ignorarMayusculasAscii = params.ignorarMayusculasAscii,
                    cancelado = { !isActive || generacion.get() != gen },
                )

                if (!isActive || generacion.get() != gen) return@launch

                when (resultado) {
                    is ResultadoBusqueda.Encontrado -> {
                        val offset = resultado.offset
                        siguienteDesdeByte = offset + params.longitudConsultaBytes.toLong()
                        val estadoResuelto = resolverLineaSiDisponible(fuenteActual, offset)
                        if (generacion.get() == gen) {
                            _estado.value = estadoResuelto
                        }
                    }
                    ResultadoBusqueda.NoEncontrado -> {
                        if (generacion.get() == gen) {
                            _estado.value = if (desdeByte > 0L) {
                                EstadoBusqueda.LlegoAlFinal
                            } else {
                                EstadoBusqueda.NoEncontrada
                            }
                        }
                    }
                    ResultadoBusqueda.Cancelado -> {
                        if (generacion.get() == gen && _estado.value is EstadoBusqueda.Buscando) {
                            _estado.value = EstadoBusqueda.Cancelada
                        }
                    }
                    is ResultadoBusqueda.ConsultaInvalida -> {
                        if (generacion.get() == gen) {
                            _estado.value = EstadoBusqueda.Error(resultado.motivo)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generacion.get() == gen) {
                    _estado.value = EstadoBusqueda.Error("No se pudo leer el archivo")
                }
            }
        }
        trabajoActual.set(job)
        if (generacion.get() != gen) {
            job.cancel()
        }
    }

    private fun resolverLineaSiDisponible(fuenteActual: FuenteBytes, offset: Long): EstadoBusqueda {
        val indiceActual = indice() ?: return EstadoBusqueda.EncontradaSinLineaAun(offset)
        if (indiceActual.completo) {
            val linea = lineaDeOffset(indiceActual, fuenteActual, offset)
            return EstadoBusqueda.Encontrada(linea = linea, offset = offset)
        }
        val desplazamientoCubierto = desplazamientoIndexadoHastaAhora(indiceActual)
        return if (offset <= desplazamientoCubierto) {
            val linea = lineaDeOffset(indiceActual, fuenteActual, offset)
            EstadoBusqueda.Encontrada(linea = linea, offset = offset)
        } else {
            EstadoBusqueda.EncontradaSinLineaAun(offset = offset)
        }
    }

    private fun desplazamientoIndexadoHastaAhora(indiceActual: IndiceLineas): Long {
        val conocidas = indiceActual.lineasConocidas
        if (conocidas <= 0L) return -1L
        return indiceActual.desplazamientoCercano(conocidas).desplazamiento
    }
}
