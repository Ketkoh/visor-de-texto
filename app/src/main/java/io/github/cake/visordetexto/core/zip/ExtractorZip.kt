package io.github.cake.visordetexto.core.zip

import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.concurrent.CancellationException
import java.util.zip.CRC32
import java.util.zip.ZipException
import java.util.zip.ZipInputStream

/**
 * Límites de la extracción de una entrada. Son reducción de riesgo frente a bombas de compresión, no garantía.
 *
 * @property maxBytesArchivo máximo de bytes REALES descomprimidos de la entrada (no lo que diga la cabecera).
 * @property maxRazonCompresion razón máxima descomprimido/comprimido de la entrada (se aplica desde 1 MiB).
 * @property maxEntradasRecorridas máximo de entradas que se recorren hasta llegar a la buscada.
 * @property maxBytesComprimidos máximo de bytes comprimidos que se consumen del ZIP.
 * @property maxBytesRecorridos máximo de bytes descomprimidos de TODAS las entradas recorridas (las saltadas también se descomprimen).
 */
data class LimitesExtraccion(
    val maxBytesArchivo: Long = 20L * 1024 * 1024,
    val maxRazonCompresion: Int = 100,
    val maxEntradasRecorridas: Int = 10_000,
    val maxBytesComprimidos: Long = 50L * 1024 * 1024,
    val maxBytesRecorridos: Long = 200L * 1024 * 1024,
)

/** Motivo de fallo de [extraerEntrada]. */
enum class CodigoErrorExtraccion {
    LIMITE_EXCEDIDO, CIFRADO, CARPETA, NO_SOPORTADO, NO_ENCONTRADO, DANADO, ERROR_ESCRITURA
}

/** Resultado de [extraerEntrada]. */
sealed interface ResultadoExtraccion {
    /** @property bytesEscritos bytes entregados a la salida. @property crc32 CRC32 de esos bytes. */
    data class Exito(val bytesEscritos: Long, val crc32: Long) : ResultadoExtraccion

    /** Fallo con un [motivo] legible en español. Si ya se escribió algo en la salida, quien llama debe descartarlo. */
    data class Error(val codigo: CodigoErrorExtraccion, val motivo: String) : ResultadoExtraccion
}

private const val UN_MIB = 1L shl 20

private class FalloExtraccion(val codigo: CodigoErrorExtraccion, motivo: String) : RuntimeException(motivo)

/** Cuenta (y limita) los bytes comprimidos que se leen. No cierra el flujo original. */
private class EntradaContada(entrada: InputStream, private val maximo: Long) : FilterInputStream(entrada) {
    var consumidos = 0L
        private set

    private fun contar(n: Int): Int {
        if (n > 0) {
            consumidos += n
            if (consumidos > maximo) {
                throw FalloExtraccion(
                    CodigoErrorExtraccion.LIMITE_EXCEDIDO,
                    "El ZIP supera el tamaño comprimido que se recorre; por reducción de riesgo no se abre.",
                )
            }
        }
        return n
    }

    override fun read(): Int {
        val b = super.read()
        if (b >= 0) contar(1)
        return b
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int = contar(super.read(b, off, len))

    override fun skip(n: Long): Long {
        val s = super.skip(n)
        if (s > 0) contar(s.toInt().coerceAtLeast(1))
        return s
    }

    override fun close() = Unit
}

/** Canal de salida que convierte los fallos de escritura en [CodigoErrorExtraccion.ERROR_ESCRITURA]. */
private fun escribir(salida: OutputStream, b: ByteArray, n: Int) {
    try {
        salida.write(b, 0, n)
    } catch (e: IOException) {
        throw FalloExtraccion(CodigoErrorExtraccion.ERROR_ESCRITURA, "No se pudo escribir el archivo extraído.")
    }
}

/** El nombre local (leído como ISO-8859-1) coincide con el nombre del directorio central. */
private fun coincide(local: String, nombre: String): Boolean {
    if (local == nombre) return true
    val bytes = local.toByteArray(StandardCharsets.ISO_8859_1)
    return String(bytes, CODIFICACION_ZIP_CLASICA) == nombre || String(bytes, StandardCharsets.UTF_8) == nombre
}

/**
 * Extrae en flujo una sola entrada de un ZIP: recorre [entrada] con `ZipInputStream` hasta la entrada con el mismo
 * nombre y la misma ocurrencia que [objetivo] y copia sus bytes a [salida] sin cargarla entera en memoria.
 * No cierra [entrada] ni [salida].
 *
 * Cuenta los bytes REALES descomprimidos (no confía en la cabecera) y se detiene al superar algún límite de
 * [limites]. Rechaza carpetas, entradas cifradas y métodos distintos de 0 y 8. Verifica el CRC32 contra el de la
 * cabecera local y lo devuelve calculado. Si falla a mitad de camino, [salida] puede tener bytes parciales:
 * quien llama debe descartarlos.
 */
fun extraerEntrada(
    entrada: InputStream,
    objetivo: EntradaZip,
    salida: OutputStream,
    limites: LimitesExtraccion = LimitesExtraccion(),
): ResultadoExtraccion =
    try {
        extraer(entrada, objetivo, salida, limites)
    } catch (e: FalloExtraccion) {
        ResultadoExtraccion.Error(e.codigo, e.message ?: "No se pudo extraer el archivo.")
    } catch (e: CancellationException) {
        throw e
    } catch (e: ZipException) {
        val mensaje = e.message.orEmpty().lowercase()
        val motivo = when {
            "crc" in mensaje -> "Archivo dañado: la suma de comprobación (CRC) no coincide con la del ZIP."
            // Android rechaza al recorrer nombres con ".." (recorrido de rutas).
            "traversal" in mensaje ->
                "El ZIP contiene rutas no seguras que impiden recorrerlo; por reducción de riesgo no se abre."
            else -> "Archivo dañado dentro del ZIP."
        }
        ResultadoExtraccion.Error(CodigoErrorExtraccion.DANADO, motivo)
    } catch (e: IOException) {
        ResultadoExtraccion.Error(CodigoErrorExtraccion.DANADO, "El ZIP está dañado o incompleto.")
    } catch (e: RuntimeException) {
        ResultadoExtraccion.Error(CodigoErrorExtraccion.DANADO, "El ZIP está dañado.")
    }

private fun extraer(
    entrada: InputStream,
    objetivo: EntradaZip,
    salida: OutputStream,
    limites: LimitesExtraccion,
): ResultadoExtraccion {
    if (objetivo.carpeta) throw FalloExtraccion(CodigoErrorExtraccion.CARPETA, "Una carpeta no se puede abrir como archivo.")
    if (objetivo.cifrado) {
        throw FalloExtraccion(
            CodigoErrorExtraccion.CIFRADO,
            "El archivo está cifrado o protegido con contraseña; no se puede abrir.",
        )
    }
    if (objetivo.metodo != 0 && objetivo.metodo != 8) {
        throw FalloExtraccion(
            CodigoErrorExtraccion.NO_SOPORTADO,
            "El archivo usa un método de compresión no soportado (${objetivo.metodo}).",
        )
    }
    if (objetivo.sinComprimir > limites.maxBytesArchivo) throw excedeArchivo(limites)

    val contada = EntradaContada(entrada, limites.maxBytesComprimidos)
    // ISO-8859-1 conserva los bytes de nombres sin la marca UTF-8; `coincide` los reinterpreta.
    val zip = ZipInputStream(contada, StandardCharsets.ISO_8859_1)
    val buffer = ByteArray(8192)
    var recorridas = 0
    var vistasConNombre = 0
    var totalRecorrido = 0L
    while (true) {
        val e = zip.nextEntry ?: throw noEncontrado()
        recorridas++
        if (recorridas > limites.maxEntradasRecorridas) {
            throw FalloExtraccion(
                CodigoErrorExtraccion.LIMITE_EXCEDIDO,
                "El ZIP tiene demasiadas entradas; por reducción de riesgo no se abre.",
            )
        }
        val esElNombre = coincide(e.name, objetivo.nombre)
        val esObjetivo = esElNombre && vistasConNombre++ == objetivo.ocurrencia
        val inicio = contada.consumidos
        var escritos = 0L
        val crc = CRC32()
        while (true) {
            val n = zip.read(buffer, 0, buffer.size)
            if (n < 0) break
            totalRecorrido += n
            if (totalRecorrido > limites.maxBytesRecorridos) {
                throw FalloExtraccion(
                    CodigoErrorExtraccion.LIMITE_EXCEDIDO,
                    "El ZIP descomprimido supera el máximo que se recorre; por reducción de riesgo no se abre.",
                )
            }
            if (!esObjetivo) continue
            escritos += n
            if (escritos > limites.maxBytesArchivo) throw excedeArchivo(limites)
            val comprimidos = contada.consumidos - inicio + 512 // el último bloque leído puede venir del anterior
            if (escritos > UN_MIB && escritos > comprimidos * limites.maxRazonCompresion.toLong()) {
                throw FalloExtraccion(
                    CodigoErrorExtraccion.LIMITE_EXCEDIDO,
                    "La razón de compresión del archivo es sospechosa; por reducción de riesgo no se abre.",
                )
            }
            crc.update(buffer, 0, n)
            escribir(salida, buffer, n)
        }
        if (esObjetivo) {
            // ZipInputStream ya comparó el CRC con el de la cabecera: si no coincidía lanzó ZipException.
            return ResultadoExtraccion.Exito(escritos, crc.value)
        }
    }
}

private fun excedeArchivo(limites: LimitesExtraccion): FalloExtraccion {
    val mib = limites.maxBytesArchivo / UN_MIB
    return FalloExtraccion(
        CodigoErrorExtraccion.LIMITE_EXCEDIDO,
        "El archivo supera $mib MiB descomprimido; por reducción de riesgo no se abre.",
    )
}

private fun noEncontrado() = FalloExtraccion(CodigoErrorExtraccion.NO_ENCONTRADO, "No se encontró el archivo dentro del ZIP")
