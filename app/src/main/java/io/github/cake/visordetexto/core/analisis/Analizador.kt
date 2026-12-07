package io.github.cake.visordetexto.core.analisis

import io.github.cake.visordetexto.core.documento.Documento
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.reparacion.DetectorMojibakeDocumento
import io.github.cake.visordetexto.core.reparacion.DetectorMojibakeTxt
import java.io.IOException
import java.io.InputStream
import java.util.Locale

/**
 * Resultado del análisis. [completo] es falso si hubo algún hallazgo de análisis incompleto
 * (detector que falló, archivo cortado, demasiados hallazgos) o si se canceló.
 */
data class ResultadoAnalisis(val hallazgos: List<Hallazgo>, val completo: Boolean)

/** Detectores que usa la app sobre el [Documento] leído. K-20, K-21 y K-22 los agregan aquí. */
fun detectoresDocumentoRegistrados(): List<DetectorDocumento> = listOf(
    DetectorTextoCamuflado(), // K-20
    DetectorEnlaces(), // K-21
    DetectorMojibakeDocumento(), // K-16
)

/** Detectores que usa la app sobre los bytes del archivo. K-20, K-21 y K-22 los agregan aquí. */
fun detectoresArchivoRegistrados(): List<DetectorArchivo> = listOf(
    DetectorTextoCamufladoPlano(), // K-20
    DetectorTextoOculto(), // K-20
    DetectorCodigoActivo(), // K-22
    DetectorMojibakeTxt(), // K-16
)

/**
 * Motor de análisis (reducción de riesgo, RF-05 reducido). Corre los detectores uno tras otro, de
 * forma protegida: ningún detector puede romper el análisis ni a los demás. Nunca ejecuta nada del
 * archivo y nunca escribe en él.
 */
class Analizador(
    private val detectoresDocumento: List<DetectorDocumento>,
    private val detectoresArchivo: List<DetectorArchivo>,
    private val maxBytesArchivo: Long = 50L * 1024 * 1024,
    private val maxHallazgos: Int = 200,
) {
    /**
     * @param formato formato detectado del archivo, o null si no se conoce.
     * @param documento Documento leído con bloques, o null (TXT, PDF).
     * @param abrir abre una entrada NUEVA del archivo original en cada llamada.
     * @param cancelado se consulta antes de cada detector.
     */
    fun analizar(
        formato: FormatoDocumento?,
        documento: Documento?,
        abrir: () -> InputStream?,
        limites: Limites = Limites(),
        cancelado: () -> Boolean = { false },
    ): ResultadoAnalisis {
        val reunidos = ArrayList<Hallazgo>()
        var cancelacion = false

        if (documento != null) {
            for (detector in detectoresDocumento) {
                if (cancelado()) { cancelacion = true; break }
                protegido(detector.nombre, reunidos) { reunidos.addAll(detector.detectar(documento)) }
            }
        }
        if (!cancelacion && formato != null) {
            for (detector in detectoresArchivo) {
                if (formato !in detector.formatos) continue
                if (cancelado()) { cancelacion = true; break }
                correrDetectorArchivo(detector, abrir, limites, reunidos)
            }
        }

        // Estable: los empates conservan el orden de llegada.
        val ordenados = reunidos.sortedByDescending { it.gravedad }
        val completoAntesDeCortar = !cancelacion && ordenados.none { it.categoria == CategoriaHallazgo.ANALISIS_INCOMPLETO }
        val finales = if (ordenados.size > maxHallazgos) {
            ordenados.take(maxHallazgos) + hallazgoMotor(
                "MOTOR_DEMASIADOS",
                "Demasiados hallazgos",
                "Se muestran solo los $maxHallazgos más graves. Hay más señales que no se listan.",
            )
        } else {
            ordenados
        }
        val completo = completoAntesDeCortar && finales.size == ordenados.size
        return ResultadoAnalisis(finales, completo)
    }

    private fun correrDetectorArchivo(
        detector: DetectorArchivo,
        abrir: () -> InputStream?,
        limites: Limites,
        reunidos: MutableList<Hallazgo>,
    ) {
        protegido(detector.nombre, reunidos) {
            val base = abrir() ?: throw IOException("No se pudo abrir el archivo")
            val entrada = EntradaAcotada(base, maxBytesArchivo)
            try {
                reunidos.addAll(detector.detectar(entrada, limites))
                if (entrada.seCorto()) {
                    reunidos.add(
                        hallazgoMotor(
                            "MOTOR_ARCHIVO_CORTADO",
                            "Archivo analizado en parte",
                            "Solo se analizaron los primeros ${mib(maxBytesArchivo)} MiB del archivo " +
                                "(\"${recortar(detector.nombre, 60)}\"). El resto no se revisó.",
                        ),
                    )
                }
            } finally {
                try { entrada.close() } catch (e: Exception) { /* nada más que hacer */ }
            }
        }
    }

    /** Corre [bloque]; si falla (incluidos OutOfMemoryError y StackOverflowError) agrega MOTOR_DETECTOR_FALLO. */
    private inline fun protegido(nombre: String, reunidos: MutableList<Hallazgo>, bloque: () -> Unit) {
        try {
            bloque()
        } catch (e: Exception) {
            reunidos.add(falloDetector(nombre))
        } catch (e: OutOfMemoryError) {
            reunidos.add(falloDetector(nombre))
        } catch (e: StackOverflowError) {
            reunidos.add(falloDetector(nombre))
        }
    }

    private fun falloDetector(nombre: String) = hallazgoMotor(
        "MOTOR_DETECTOR_FALLO",
        "Una revisión no pudo completarse",
        "La revisión \"${recortar(nombre, 100)}\" no pudo terminar, así que el análisis es parcial.",
    )

    private fun hallazgoMotor(codigo: String, titulo: String, detalle: String) = Hallazgo(
        categoria = CategoriaHallazgo.ANALISIS_INCOMPLETO,
        gravedad = Gravedad.INFORMATIVO,
        codigo = codigo,
        titulo = titulo,
        detalle = detalle,
    )

    private fun mib(bytes: Long): String = String.format(Locale.ROOT, "%.1f", bytes / (1024.0 * 1024.0))

    private fun recortar(s: String, max: Int) = muestraSegura(s, max)
}

/**
 * Entrada acotada a [limite] bytes. Si el archivo tiene más, [seCorto] devuelve verdadero. Con
 * exactamente [limite] bytes no se considera cortado. El byte extra se sondea dentro de read() en cuanto
 * se alcanza el límite; [seCorto] nunca lee del flujo, así que es seguro llamarlo tras cerrar.
 */
internal class EntradaAcotada(private val base: InputStream, private val limite: Long) : InputStream() {
    private var leidos = 0L
    private var cortado = false
    private var sondeado = false
    private var cerrado = false

    fun seCorto(): Boolean = cortado

    private fun sondearSiLlego() {
        if (sondeado || cerrado || leidos < limite) return
        sondeado = true
        cortado = base.read() != -1
    }

    override fun read(): Int {
        if (leidos >= limite) { sondearSiLlego(); return -1 }
        val b = base.read()
        if (b >= 0) { leidos++; sondearSiLlego() }
        return b
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (len == 0) return 0
        if (leidos >= limite) { sondearSiLlego(); return -1 }
        val permitido = minOf(len.toLong(), limite - leidos).toInt()
        val n = base.read(b, off, permitido)
        if (n > 0) { leidos += n; sondearSiLlego() }
        return n
    }

    override fun available(): Int =
        if (cerrado) 0 else minOf(base.available().toLong(), limite - leidos).toInt().coerceAtLeast(0)

    override fun close() {
        cerrado = true
        base.close()
    }
}