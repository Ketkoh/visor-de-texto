package io.github.cake.visordetexto.core.documento.lectores

import io.github.cake.visordetexto.core.Codificacion
import io.github.cake.visordetexto.core.TipoArchivo
import io.github.cake.visordetexto.core.detectar
import io.github.cake.visordetexto.core.documento.CodigoError
import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.documento.ResultadoLectura
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.Charset
import kotlin.coroutines.cancellation.CancellationException

/** Resultado de leer una entrada como texto: el texto decodificado o un error de lectura. */
sealed interface ResultadoTexto {
    /** Texto decodificado, sin BOM y con saltos normalizados a `\n`. */
    data class Texto(val texto: String) : ResultadoTexto

    /** La entrada no se pudo leer como texto. */
    data class Fallo(val error: ResultadoLectura.Error) : ResultadoTexto
}

/**
 * Lee [entrada] completa como texto, respetando [Limites.maxBytesEntrada].
 *
 * Detecta la codificación con [detectar] (UTF-8, UTF-8 con BOM, UTF-16 LE/BE y Windows-1252),
 * quita el BOM y normaliza los saltos de línea a `\n`. No cierra la entrada y no lanza
 * excepciones salvo [CancellationException].
 */
fun leerTexto(entrada: InputStream, limites: Limites): ResultadoTexto {
    val bytes: ByteArray
    try {
        val salida = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0L
        while (true) {
            val n = entrada.read(buffer)
            if (n < 0) break
            total += n
            if (total > limites.maxBytesEntrada) {
                return fallo(CodigoError.LIMITE_EXCEDIDO, "la entrada supera ${limites.maxBytesEntrada} bytes")
            }
            salida.write(buffer, 0, n)
        }
        bytes = salida.toByteArray()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        return fallo(CodigoError.DANADO, "no se pudo leer la entrada")
    } catch (e: OutOfMemoryError) {
        return fallo(CodigoError.LIMITE_EXCEDIDO, "memoria insuficiente")
    } catch (e: StackOverflowError) {
        return fallo(CodigoError.LIMITE_EXCEDIDO, "pila agotada")
    }

    val deteccion = detectar(bytes, muestraTruncada = false)
    val cod = when (deteccion.tipo) {
        TipoArchivo.VACIO -> return ResultadoTexto.Texto("")
        TipoArchivo.TEXTO -> deteccion.codificacion ?: Codificacion.UTF8
        else -> return fallo(CodigoError.NO_SOPORTADO, "el contenido no es texto")
    }
    val charset = when (cod) {
        Codificacion.UTF8, Codificacion.UTF8_CON_BOM -> Charsets.UTF_8
        Codificacion.UTF16LE -> Charsets.UTF_16LE
        Codificacion.UTF16BE -> Charsets.UTF_16BE
        Codificacion.WINDOWS_1252 -> Charset.forName("windows-1252")
    }
    val texto = try {
        String(bytes, charset)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        return fallo(CodigoError.DANADO, "no se pudo decodificar el texto")
    }
    val sinBom = texto.removePrefix("\uFEFF")
    return ResultadoTexto.Texto(sinBom.replace("\r\n", "\n").replace('\r', '\n'))
}

private fun fallo(codigo: CodigoError, detalle: String): ResultadoTexto =
    ResultadoTexto.Fallo(ResultadoLectura.Error(codigo, detalle))
/**
 * Ejecuta [bloque] sin dejar escapar fallos (R2): cualquier `Exception` es `DANADO`; `OutOfMemoryError` y
 * `StackOverflowError` son `LIMITE_EXCEDIDO`. Solo se propaga [CancellationException].
 */
internal inline fun protegido(bloque: () -> ResultadoLectura): ResultadoLectura = try {
    bloque()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    ResultadoLectura.Error(CodigoError.DANADO, "fallo inesperado al leer")
} catch (e: OutOfMemoryError) {
    ResultadoLectura.Error(CodigoError.LIMITE_EXCEDIDO, "memoria insuficiente")
} catch (e: StackOverflowError) {
    ResultadoLectura.Error(CodigoError.LIMITE_EXCEDIDO, "anidamiento demasiado profundo")
}
