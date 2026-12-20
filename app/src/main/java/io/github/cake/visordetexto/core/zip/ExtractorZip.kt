package io.github.cake.visordetexto.core.zip

import java.io.ByteArrayInputStream
import java.io.EOFException
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.SequenceInputStream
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
 * @property maxBytesComprimidos máximo de bytes comprimidos de la propia entrada (el salto hasta su offset no cuenta).
 */
data class LimitesExtraccion(
    val maxBytesArchivo: Long = 20L * 1024 * 1024,
    val maxRazonCompresion: Int = 100,
    val maxBytesComprimidos: Long = 50L * 1024 * 1024,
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
private const val SIG_LOCAL = 0x04034B50L

/** Motivo cuando el contenido del ZIP no coincide con su directorio central. */
const val MOTIVO_NO_COINCIDE_ZIP: String =
    "El contenido del ZIP no coincide con su índice; por reducción de riesgo no se abre."

private class FalloExtraccion(val codigo: CodigoErrorExtraccion, motivo: String) : RuntimeException(motivo)

/** Cuenta (y limita) los bytes que se leen o saltan del ZIP. No cierra el flujo original. */
private class EntradaContada(entrada: InputStream, private val maximo: Long) : FilterInputStream(entrada) {
    var consumidos = 0L
        private set

    private fun contar(n: Long): Long {
        if (n > 0) {
            consumidos += n
            if (consumidos > maximo) {
                throw FalloExtraccion(
                    CodigoErrorExtraccion.LIMITE_EXCEDIDO,
                    "El ZIP supera el tamaño que se recorre; por reducción de riesgo no se abre.",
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

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        val n = super.read(b, off, len)
        if (n > 0) contar(n.toLong())
        return n
    }

    override fun skip(n: Long): Long = contar(super.skip(n))

    override fun close() = Unit
}

private fun escribir(salida: OutputStream, b: ByteArray, n: Int) {
    try {
        salida.write(b, 0, n)
    } catch (e: IOException) {
        throw FalloExtraccion(CodigoErrorExtraccion.ERROR_ESCRITURA, "No se pudo escribir el archivo extraído.")
    }
}

private fun noCoincide() = FalloExtraccion(CodigoErrorExtraccion.DANADO, MOTIVO_NO_COINCIDE_ZIP)

/** Salta exactamente [n] bytes (lectura secuencial, sin descomprimir nada); si el flujo termina antes, el ZIP no coincide con su índice. */
private fun saltar(entrada: InputStream, n: Long) {
    var falta = n
    while (falta > 0) {
        val s = entrada.skip(falta)
        if (s > 0) {
            falta -= s
        } else {
            if (entrada.read() < 0) throw noCoincide()
            falta--
        }
    }
}

private fun leerExacto(entrada: InputStream, n: Int): ByteArray {
    val b = ByteArray(n)
    var leidos = 0
    while (leidos < n) {
        val k = entrada.read(b, leidos, n - leidos)
        if (k < 0) throw EOFException()
        leidos += k
    }
    return b
}

private fun u16(b: ByteArray, p: Int): Int = (b[p].toInt() and 0xFF) or ((b[p + 1].toInt() and 0xFF) shl 8)
private fun u32(b: ByteArray, p: Int): Long = u16(b, p).toLong() or (u16(b, p + 2).toLong() shl 16)

/**
 * Extrae en flujo una sola entrada de un ZIP: salta (sin descomprimir) hasta el offset de su cabecera local según el
 * directorio central y copia sus bytes a [salida] sin cargarla entera en memoria. No cierra [entrada] ni [salida].
 *
 * La entrada en ese offset debe coincidir con [objetivo]: mismo nombre (bytes exactos, con la codificación del
 * directorio central), mismo método, mismo CRC32 y mismo tamaño real. Si algo no coincide devuelve un error DANADO
 * con [MOTIVO_NO_COINCIDE_ZIP]. Cuenta los bytes REALES descomprimidos (no confía en la cabecera) y se detiene al
 * superar [limites]. Rechaza carpetas, entradas cifradas y métodos distintos de 0 y 8. Si falla a mitad de camino,
 * [salida] puede tener bytes parciales: quien llama debe descartarlos.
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
            "crc" in mensaje -> MOTIVO_NO_COINCIDE_ZIP
            // Android rechaza los nombres con ".." (recorrido de rutas), también en la propia entrada.
            ("traversal" in mensaje || "invalid zip entry path" in mensaje) ->
                "La ruta del archivo no es segura; por reducción de riesgo no se abre."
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
    if (objetivo.offsetLocal < 0) throw noCoincide()

    // El salto es lectura secuencial acotada por el offset del índice: no descomprime nada y no cuenta contra el tope.
    saltar(entrada, objetivo.offsetLocal)
    val contada = EntradaContada(entrada, limites.maxBytesComprimidos)

    // Cabecera local: se valida con los bytes crudos antes de dársela a ZipInputStream.
    val fija = try { leerExacto(contada, 30) } catch (e: EOFException) { throw noCoincide() }
    if (u32(fija, 0) != SIG_LOCAL) throw noCoincide()
    val flagsLocal = u16(fija, 6)
    val metodoLocal = u16(fija, 8)
    val largoNombre = u16(fija, 26)
    if (flagsLocal and 1 != 0) {
        throw FalloExtraccion(CodigoErrorExtraccion.CIFRADO, "El archivo está cifrado o protegido con contraseña; no se puede abrir.")
    }
    if (metodoLocal != objetivo.metodo) throw noCoincide()
    val nombreLocal = try { leerExacto(contada, largoNombre) } catch (e: EOFException) { throw noCoincide() }
    val esperado = objetivo.nombre.toByteArray(if (objetivo.utf8) StandardCharsets.UTF_8 else CODIFICACION_ZIP_CLASICA)
    if (!nombreLocal.contentEquals(esperado)) throw noCoincide()
    // La marca UTF-8 solo importa si el nombre tiene bytes no ASCII: en ASCII puro ambas codificaciones coinciden.
    val soloAscii = esperado.all { it >= 0 }
    if (!soloAscii && ((flagsLocal and 0x800) != 0) != objetivo.utf8) throw noCoincide()

    val inicio = contada.consumidos
    val zip = ZipInputStream(
        SequenceInputStream(ByteArrayInputStream(fija + nombreLocal), contada),
        if (objetivo.utf8) StandardCharsets.UTF_8 else CODIFICACION_ZIP_CLASICA,
    )
    zip.nextEntry ?: throw noCoincide()

    val buffer = ByteArray(8192)
    var escritos = 0L
    val crc = CRC32()
    while (true) {
        val n = zip.read(buffer, 0, buffer.size)
        if (n < 0) break
        escritos += n
        if (escritos > limites.maxBytesArchivo) throw excedeArchivo(limites)
        val comprimidos = contada.consumidos - inicio + 512 // margen por lo leído por adelantado
        if (escritos > UN_MIB && escritos > comprimidos * limites.maxRazonCompresion.toLong()) {
            throw FalloExtraccion(
                CodigoErrorExtraccion.LIMITE_EXCEDIDO,
                "La razón de compresión del archivo es sospechosa; por reducción de riesgo no se abre.",
            )
        }
        crc.update(buffer, 0, n)
        escribir(salida, buffer, n)
    }
    // ZipInputStream ya comparó el CRC y el tamaño con los de la cabecera local o el descriptor.
    if (escritos != objetivo.sinComprimir || crc.value != objetivo.crc32) throw noCoincide()
    return ResultadoExtraccion.Exito(escritos, crc.value)
}

private fun excedeArchivo(limites: LimitesExtraccion): FalloExtraccion {
    val mib = limites.maxBytesArchivo / UN_MIB
    return FalloExtraccion(
        CodigoErrorExtraccion.LIMITE_EXCEDIDO,
        "El archivo supera $mib MiB descomprimido; por reducción de riesgo no se abre.",
    )
}
