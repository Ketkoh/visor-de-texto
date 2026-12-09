package io.github.cake.visordetexto

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import io.github.cake.visordetexto.android.FuenteDescriptor
import io.github.cake.visordetexto.android.MetadatosArchivo
import io.github.cake.visordetexto.android.OrigenSinLecturaPorVentanasException
import io.github.cake.visordetexto.core.CacheLineas
import io.github.cake.visordetexto.core.ConteoSaltos
import io.github.cake.visordetexto.core.ControladorBusqueda
import io.github.cake.visordetexto.core.EstadoBusqueda
import io.github.cake.visordetexto.core.FuenteBytes
import io.github.cake.visordetexto.core.IndiceLineas
import io.github.cake.visordetexto.core.LectorDeLineas
import io.github.cake.visordetexto.core.Linea
import io.github.cake.visordetexto.core.MAX_BYTES_DETECCION
import io.github.cake.visordetexto.core.MAX_BYTES_INICIO
import io.github.cake.visordetexto.core.ResultadoDeteccion
import io.github.cake.visordetexto.core.contarSaltos
import io.github.cake.visordetexto.core.detectar
import io.github.cake.visordetexto.core.leerInicio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.nio.charset.Charset

/**
 * Análisis de la muestra inicial del archivo (K-15, usando el detector de K-05).
 *
 * @property bytesAnalizados tamaño real de la muestra (hasta 64 KiB, o hasta 8 KiB con respaldo).
 * @property porRespaldo true si el origen usa el respaldo de K-02 y la muestra es de 8 KiB.
 */
data class AnalisisMuestra(
    val deteccion: ResultadoDeteccion,
    val saltos: ConteoSaltos,
    val bytesAnalizados: Int,
    val porRespaldo: Boolean,
)

/**
 * Datos del panel "Información" (K-15). Las líneas no están aquí: se leen en vivo de [EstadoVisor]
 * (lineasConocidas / indexadoCompleto / totalLineas) para que crezcan mientras indexa.
 *
 * @property nombre null = el proveedor no lo informa ("desconocido").
 * @property tamano bytes exactos; null = el origen no lo informa ("desconocido").
 * @property mime null = el proveedor no lo informa ("no informado").
 * @property analisis null = no se pudo leer la muestra.
 */
data class InformacionArchivo(
    val nombre: String?,
    val tamano: Long?,
    val mime: String?,
    val analisis: AnalisisMuestra?,
)

/** Estado observable del visor (K-04b). Cada archivo abierto tiene su propio [sesionId]. */
data class EstadoVisor(
    /** 0 = todavía no se abrió nada. Aumenta con cada llamada a abrirArchivo. */
    val sesionId: Int = 0,
    val cargando: Boolean = false,
    val error: Boolean = false,
    val vacio: Boolean = false,
    /** Líneas cuyo inicio ya se encontró; es la cantidad de filas de la lista. */
    val lineasConocidas: Long = 0L,
    /** Bytes recorridos por el índice / tamaño, entre 0 y 1. */
    val progreso: Float = 0f,
    val indexadoCompleto: Boolean = false,
    val totalLineas: Long? = null,
    /** El origen no admite lectura por ventanas: solo se muestra [textoInicio]. */
    val sinLecturaPorVentanas: Boolean = false,
    val textoInicio: String? = null,
    /** K-15: null mientras se calcula (y en cada archivo nuevo hasta que termine su cálculo). */
    val informacion: InformacionArchivo? = null,
) {
    /** true si corresponde mostrar la lista de líneas y el campo "Ir a línea". */
    val mostrandoLineas: Boolean
        get() = sesionId > 0 && !cargando && !error && !vacio && !sinLecturaPorVentanas
}

/** Resultado de pedir un salto a una línea. */
sealed interface ResultadoSalto {
    /** Desplazar la lista hasta la fila [indice] (desde 0). */
    data class Desplazar(val indice: Int) : ResultadoSalto

    /** No se puede saltar; mostrar [texto]. */
    data class Mensaje(val texto: String) : ResultadoSalto
}

/**
 * Abre un archivo, construye su índice en segundo plano y atiende las lecturas de las filas.
 * Sobrevive a la rotación (ViewModel). Solo lee; nunca escribe el archivo.
 *
 * Reglas de ciclo de vida:
 * - abrirArchivo cancela el índice anterior y cierra su descriptor DESPUÉS de que la construcción
 *   se detenga (nunca se cierra el descriptor bajo un índice que sigue leyendo).
 * - onCleared hace lo mismo con el archivo vigente.
 * - K-15: la información se calcula en una corrutina HIJA del trabajo de apertura. Por eso se
 *   cancela con él al reemplazar el archivo, y el descriptor no se cierra hasta que termina
 *   (un Job no se completa mientras tenga hijos activos). Solo publica si la sesión sigue vigente.
 * - K-15, aislamiento de errores: una excepción no capturada en un hijo cancela a su padre (el
 *   trabajo de apertura y su indexación). Por eso cada paso del cálculo (muestra/detección/saltos,
 *   metadatos) va dentro de [aislar]: una excepción normal se convierte en "dato no disponible";
 *   CancellationException siempre se propaga. Los Error de la JVM (p. ej. OutOfMemoryError) no se
 *   capturan a propósito.
 */
class VisorViewModel(application: Application) : AndroidViewModel(application) {

    private class Sesion(
        val id: Int,
        val fuente: FuenteDescriptor,
        val indice: IndiceLineas,
        val cache: CacheLineas,
        /** K-23: el mismo lector que usa [cache]; sirve para narrar sin pasar por la caché. */
        val lector: LectorDeLineas,
    )

    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cerrojo = Any()

    // Protegidos por [cerrojo] (escritura); [sesion] también se lee sin cerrojo desde las filas.
    private var generacion = 0
    private var trabajoActual: Job? = null
    @Volatile
    private var sesion: Sesion? = null

    private val _estado = MutableStateFlow(EstadoVisor())
    val estado: StateFlow<EstadoVisor> = _estado.asStateFlow()

    // K-17b: búsqueda literal en el archivo abierto. Reutiliza el [alcance] de este ViewModel (no hay
    // viewModelScope aquí) y lee [sesion] al momento de buscar: la fuente y el índice son siempre los
    // de la sesión vigente, o null si no hay archivo. La interfaz no recibe la sesión ni el descriptor.
    private val controladorBusqueda = ControladorBusqueda(
        alcance = alcance,
        fuente = { sesion?.fuente },
        indice = { sesion?.indice },
    )

    /** Estado de la búsqueda (K-17b). Vuelve a Inactiva al abrir o reemplazar un archivo. */
    val estadoBusqueda: StateFlow<EstadoBusqueda> = controladorBusqueda.estado

    fun buscarTexto(consulta: String, charset: Charset, ignorarMayusculasAscii: Boolean) =
        controladorBusqueda.buscar(consulta, charset, ignorarMayusculasAscii)

    fun siguienteCoincidencia() = controladorBusqueda.siguiente()

    fun cancelarBusqueda() = controladorBusqueda.cancelar()

    fun reiniciarBusqueda() = controladorBusqueda.reiniciar()

    /** Abre [uri] reemplazando el archivo anterior. Una URI nula se informa como error. */
    fun abrirArchivo(uri: Uri?) {
        val (previo, previa) = synchronized(cerrojo) {
            generacion += 1
            val id = generacion
            val anterior = Pair(trabajoActual, sesion)
            sesion = null
            // K-17b: se cancela y se descarta la búsqueda del archivo anterior ANTES de construir el
            // nuevo índice (también si [uri] es nula). Va después de "sesion = null": una búsqueda
            // lanzada en esta ventana ve la fuente en null o es descartada por la generación del
            // controlador, así que ningún resultado tardío del archivo anterior llega a publicarse.
            controladorBusqueda.reiniciar()
            if (uri == null) {
                trabajoActual = null
                _estado.value = EstadoVisor(sesionId = id, error = true)
            } else {
                _estado.value = EstadoVisor(sesionId = id, cargando = true)
                trabajoActual = alcance.launch { procesar(uri, id) }
            }
            anterior
        }
        liberar(previo, previa)
    }

    /**
     * K-44: cierra el archivo abierto y deja el visor como antes de abrir el primero (estado vacío,
     * sin índice, sin descriptor, sin búsqueda). Cancela la indexación y cierra el descriptor
     * cuando el trabajo termina, igual que al reemplazar un archivo.
     */
    fun cerrarArchivo() {
        val (previo, previa) = synchronized(cerrojo) {
            generacion += 1
            val anterior = Pair(trabajoActual, sesion)
            trabajoActual = null
            sesion = null
            controladorBusqueda.reiniciar()
            _estado.value = EstadoVisor()
            anterior
        }
        liberar(previo, previa)
    }
    /** Línea [numero] (desde 1) de la sesión [idSesion]; null si no existe, cambió el archivo o falló. */
    fun obtenerLinea(idSesion: Int, numero: Long): Linea? {
        val actual = sesion ?: return null
        if (actual.id != idSesion) return null
        return try {
            actual.cache.linea(numero)
        } catch (e: Exception) {
            null // descriptor cerrado por un reemplazo, o error de lectura: la fila queda vacía
        }
    }

    /**
     * K-23: líneas de la sesión vigente desde [numero] (desde 1), como secuencia perezosa: lee tramos de
     * 256 líneas con el lector de la sesión, sin cargar el archivo entero. Bloquea al consumirse (usar
     * fuera del hilo principal). Termina al llegar al final, si la sesión cambia o falla la lectura. Si el
     * índice aún no llegó a la línea pedida espera un poco (hasta unos 5 s sin avance).
     */
    fun lineasDesde(numero: Long): Sequence<Pair<Long, String>> {
        val actual = sesion ?: return emptySequence()
        return sequence {
            var siguiente = numero.coerceAtLeast(1L)
            var esperas = 0
            while (sesion?.id == actual.id) {
                val tramo = try {
                    actual.lector.leerLineas(siguiente, 256)
                } catch (e: Exception) {
                    break // descriptor cerrado por un reemplazo, o error de lectura
                }
                if (tramo.isEmpty()) {
                    if (actual.indice.completo || esperas++ >= 100) break
                    try {
                        Thread.sleep(50)
                    } catch (e: InterruptedException) {
                        break
                    }
                    continue
                }
                esperas = 0
                for (linea in tramo) yield(linea.numero to linea.texto)
                siguiente = tramo.last().numero + 1L
            }
        }
    }

    /**
     * Línea [numero] de la sesión [idSesion] solo si ya está en la caché; nunca lee del archivo.
     * Sirve para componer una fila con su texto real desde el primer cuadro (misma altura que
     * tendrá después), sin pasar por una fila vacía de una sola línea.
     */
    fun lineaEnCache(idSesion: Int, numero: Long): Linea? {
        val actual = sesion ?: return null
        if (actual.id != idSesion) return null
        return try {
            actual.cache.lineaSiEstaEnCache(numero)
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Trae a la caché los bloques que rodean a [numero] (como máximo 3). Bloquea: llamar fuera del
     * hilo principal, y esperar su fin antes de desplazar la lista.
     */
    fun prepararSalto(idSesion: Int, numero: Long) {
        val actual = sesion ?: return
        if (actual.id != idSesion) return
        try {
            actual.cache.precargar(numero)
        } catch (e: Exception) {
            // Sin precarga el salto igual funciona: las filas piden su línea una a una.
        }
    }

    /** Decide qué hacer con el texto del campo "Ir a línea" según el estado actual. */
    fun resolverSalto(entrada: String): ResultadoSalto {
        val e = _estado.value
        val n = entrada.trim().toLongOrNull()
        if (n == null || n < 1L) return ResultadoSalto.Mensaje("Número de línea no válido (entero desde 1)")
        if (n <= e.lineasConocidas) {
            return ResultadoSalto.Desplazar((n - 1L).coerceAtMost((Int.MAX_VALUE - 1).toLong()).toInt())
        }
        return if (e.indexadoCompleto) {
            ResultadoSalto.Mensaje("El archivo tiene ${formatearNumero(e.totalLineas ?: e.lineasConocidas)} líneas")
        } else {
            ResultadoSalto.Mensaje("Aún disponible hasta la línea ${formatearNumero(e.lineasConocidas)}")
        }
    }

    override fun onCleared() {
        val (previo, previa) = synchronized(cerrojo) {
            generacion += 1
            val anterior = Pair(trabajoActual, sesion)
            trabajoActual = null
            sesion = null
            anterior
        }
        liberar(previo, previa)
        alcance.cancel()
    }

    /** Cancela [trabajo] y cierra el descriptor de [previa] cuando el trabajo ya terminó. */
    private fun liberar(trabajo: Job?, previa: Sesion?) {
        trabajo?.cancel()
        if (previa != null) {
            if (trabajo != null) {
                trabajo.invokeOnCompletion { previa.fuente.close() }
            } else {
                previa.fuente.close()
            }
        }
    }

    /** Cuerpo del trabajo de apertura e indexado. Bloquea; corre en Dispatchers.IO. */
    private fun CoroutineScope.procesar(uri: Uri, id: Int) {
        val resolver = getApplication<Application>().contentResolver
        val fuente = try {
            FuenteDescriptor.abrir(resolver, uri)
        } catch (e: OrigenSinLecturaPorVentanasException) {
            mostrarRespaldo(uri, id)
            return
        } catch (e: CancellationException) {
            throw e // una cancelación no es un error de apertura
        } catch (e: Exception) {
            fallar(id)
            return
        }

        val indice = IndiceLineas(fuente)
        val lector = LectorDeLineas(fuente, indice)
        val nueva = Sesion(id, fuente, indice, CacheLineas(lector), lector)
        val publicada = synchronized(cerrojo) {
            if (generacion == id) {
                sesion = nueva
                true
            } else {
                false
            }
        }
        if (!publicada) { // otro archivo reemplazó a este mientras se abría
            fuente.close()
            return
        }
        _estado.update { if (it.sesionId == id) it.copy(cargando = false) else it }

        // K-15: la información corre en paralelo (otra tarea de Dispatchers.IO). Es hija de este
        // trabajo: se cancela con él y no deja cerrar el descriptor hasta que termina. Usa lecturas
        // posicionales de FuenteDescriptor (sin cursor compartido) y no toca el índice ni la caché.
        // calcularInformacion no deja escapar excepciones normales (ver aislar): no puede cancelar
        // este trabajo ni la indexación que sigue.
        launch { calcularInformacion(uri, id, fuente) }

        try {
            indice.construir(
                cancelado = { !isActive },
                progreso = { bytes -> publicarProgreso(id, indice, fuente.tamano, bytes) },
            )
        } catch (e: Exception) {
            if (isActive) fallar(id) // si se canceló, el cierre es normal y no es un error
            return
        }
        if (!isActive || !indice.completo) return
        val total = indice.totalLineas
        _estado.update {
            if (it.sesionId == id) {
                it.copy(
                    lineasConocidas = indice.lineasConocidas,
                    progreso = 1f,
                    indexadoCompleto = true,
                    totalLineas = total,
                    vacio = total == 0L,
                )
            } else {
                it
            }
        }
    }

    private fun publicarProgreso(id: Int, indice: IndiceLineas, tamano: Long, bytes: Long) {
        val fraccion = if (tamano > 0L) (bytes.toDouble() / tamano.toDouble()).toFloat().coerceIn(0f, 1f) else 1f
        val conocidas = indice.lineasConocidas
        _estado.update {
            if (it.sesionId == id && !it.error) it.copy(lineasConocidas = conocidas, progreso = fraccion) else it
        }
    }

    /**
     * K-15, origen con lectura por ventanas: analiza hasta los primeros 64 KiB y consulta los
     * metadatos al proveedor. El tamaño exacto es el del descriptor ya abierto (no se abre otro).
     *
     * Aislamiento: si falla la lectura/detección, "analisis" queda null ("no disponible"); si falla
     * la consulta de metadatos, quedan en null ("desconocido" / "no informado"). En ambos casos se
     * publica igual y la indexación no se entera. CancellationException se propaga.
     * Si la sesión cambió mientras tanto, [publicarInformacion] descarta el resultado.
     */
    private fun CoroutineScope.calcularInformacion(uri: Uri, id: Int, fuente: FuenteDescriptor) {
        val analisis: AnalisisMuestra? = aislar(null) {
            val muestra = leerMuestra(fuente, MAX_BYTES_DETECCION)
            // Truncada si lo realmente leído es menos que el archivo completo.
            val muestraTruncada = muestra.size.toLong() < fuente.tamano
            analizarMuestra(muestra, muestraTruncada = muestraTruncada, porRespaldo = false)
        }
        if (!isActive) return
        val meta = aislar(METADATOS_VACIOS) {
            MetadatosArchivo.consultar(getApplication<Application>().contentResolver, uri)
        }
        if (!isActive) return
        publicarInformacion(id, InformacionArchivo(meta.nombre, fuente.tamano, meta.mime, analisis))
    }

    /**
     * Respaldo de K-02: los primeros 8 KiB con leerInicio y un aviso en la interfaz.
     *
     * K-15 necesita los bytes crudos para el detector (leerInicio solo devuelve texto ya
     * decodificado). Por eso se leen aquí una sola vez MAX_BYTES_INICIO + 1 bytes (lo mismo que
     * lee leerInicio por dentro) y se le pasan a leerInicio: el texto mostrado es idéntico.
     * El byte adicional (el nº 8193) solo sirve para que leerInicio decida "truncado"; el detector
     * y el conteo de saltos reciben como máximo los primeros MAX_BYTES_INICIO (8 KiB).
     * El texto se publica ANTES de consultar los metadatos, para no retrasarlo.
     * Los pasos de información están aislados (ver [aislar]) igual que en [calcularInformacion].
     */
    private fun CoroutineScope.mostrarRespaldo(uri: Uri, id: Int) {
        val resolver = getApplication<Application>().contentResolver
        val crudo: ByteArray? = try {
            resolver.openInputStream(uri)?.use { leerBytes(it, MAX_BYTES_INICIO + 1) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        if (crudo == null) {
            fallar(id)
            return
        }
        val texto = leerInicio(ByteArrayInputStream(crudo)).texto
        _estado.update {
            if (it.sesionId == id) {
                it.copy(cargando = false, sinLecturaPorVentanas = true, textoInicio = texto)
            } else {
                it
            }
        }

        if (!isActive) return
        // Truncada si se leyó el byte adicional (hay más archivo después de los 8 KiB). Se calcula
        // ANTES de descartarlo.
        val muestraTruncada = crudo.size > MAX_BYTES_INICIO
        // Tope de 8 KiB: se descarta el byte adicional (si existe) antes de detectar y contar.
        val muestra = crudo.copyOf(minOf(crudo.size, MAX_BYTES_INICIO))
        val analisis: AnalisisMuestra? = aislar(null) {
            analizarMuestra(muestra, muestraTruncada = muestraTruncada, porRespaldo = true)
        }
        val meta = aislar(METADATOS_VACIOS) { MetadatosArchivo.consultar(resolver, uri) }
        if (!isActive) return
        publicarInformacion(
            id,
            InformacionArchivo(
                nombre = meta.nombre,
                tamano = meta.tamanoProveedor, // sin descriptor no hay tamaño propio: el del proveedor, si lo informa
                mime = meta.mime,
                analisis = analisis,
            ),
        )
    }

    /** Publica [info] solo si [id] sigue siendo la sesión vigente (nunca la de un archivo anterior). */
    private fun publicarInformacion(id: Int, info: InformacionArchivo) {
        _estado.update { if (it.sesionId == id) it.copy(informacion = info) else it }
    }

    private fun fallar(id: Int) {
        _estado.update { if (it.sesionId == id) it.copy(cargando = false, error = true) else it }
    }
}

/** Metadatos "sin datos": lo que se publica si la consulta al proveedor falla. */
private val METADATOS_VACIOS = MetadatosArchivo(nombre = null, tamanoProveedor = null, mime = null)

/**
 * Ejecuta [bloque] y devuelve [siFalla] si lanza una excepción normal. CancellationException se
 * vuelve a lanzar: `catch (e: Exception)` la capturaría también (es una IllegalStateException) y
 * ocultaría la cancelación de la corrutina. Sirve para que un fallo de K-15 no cancele al padre.
 */
private inline fun <T> aislar(siFalla: T, bloque: () -> T): T =
    try {
        bloque()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        siFalla
    }

/** Detector de K-05 y conteo de saltos de K-15 sobre la misma muestra. */
private fun analizarMuestra(
    muestra: ByteArray,
    muestraTruncada: Boolean,
    porRespaldo: Boolean,
): AnalisisMuestra =
    AnalisisMuestra(
        deteccion = detectar(muestra, muestraTruncada = muestraTruncada),
        saltos = contarSaltos(muestra),
        bytesAnalizados = muestra.size,
        porRespaldo = porRespaldo,
    )

/**
 * Lee hasta [maximo] bytes desde el inicio de [fuente] (menos si el archivo es más corto).
 * FuenteBytes.leer puede devolver menos de lo pedido, así que se repite hasta completar o llegar al final.
 */
private fun leerMuestra(fuente: FuenteBytes, maximo: Int): ByteArray {
    val objetivo = minOf(maximo.toLong(), fuente.tamano).toInt()
    val muestra = ByteArray(objetivo)
    val temporal = ByteArray(objetivo)
    var total = 0
    while (total < objetivo) {
        val n = fuente.leer(total.toLong(), temporal, objetivo - total)
        if (n <= 0) break
        System.arraycopy(temporal, 0, muestra, total, n)
        total += n
    }
    return if (total == objetivo) muestra else muestra.copyOf(total)
}

/** Lee hasta [maximo] bytes de [entrada] (menos si el flujo termina antes). No la cierra. */
private fun leerBytes(entrada: InputStream, maximo: Int): ByteArray {
    val buffer = ByteArray(maximo)
    var total = 0
    while (total < maximo) {
        val n = entrada.read(buffer, total, maximo - total)
        if (n < 0) break
        total += n
    }
    return if (total == maximo) buffer else buffer.copyOf(total)
}

/** Separador de miles al estilo español: 10000000 -> "10.000.000". */
internal fun formatearNumero(n: Long): String =
    java.text.NumberFormat.getIntegerInstance(java.util.Locale.forLanguageTag("es")).format(n)