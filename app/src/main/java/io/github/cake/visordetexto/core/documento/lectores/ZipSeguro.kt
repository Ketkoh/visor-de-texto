package io.github.cake.visordetexto.core.documento.lectores

import io.github.cake.visordetexto.core.documento.CodigoError
import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.documento.ResultadoLectura
import java.io.ByteArrayOutputStream
import java.io.FilterInputStream
import java.io.InputStream
import java.util.concurrent.CancellationException
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

/** Fallo interno de lectura con su código. Los lectores lo convierten en [ResultadoLectura.Error]. */
internal class ErrorLectura(val codigo: CodigoError, detalle: String) : RuntimeException(detalle)

/**
 * Ejecuta [bloque] y convierte cualquier fallo en [ResultadoLectura.Error] (regla R2 de K-03).
 * Solo se propaga [CancellationException].
 */
internal inline fun protegido(bloque: () -> ResultadoLectura): ResultadoLectura =
    try {
        bloque()
    } catch (e: ErrorLectura) {
        ResultadoLectura.Error(e.codigo, e.message ?: "Error de lectura")
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        ResultadoLectura.Error(CodigoError.DANADO, "Archivo dañado: ${e.javaClass.simpleName}")
    } catch (e: OutOfMemoryError) {
        ResultadoLectura.Error(CodigoError.LIMITE_EXCEDIDO, "El archivo necesita demasiada memoria")
    } catch (e: StackOverflowError) {
        ResultadoLectura.Error(CodigoError.LIMITE_EXCEDIDO, "El archivo tiene un anidamiento excesivo")
    }

/** Limita los bytes comprimidos que se consumen del flujo de entrada. No cierra el flujo original. */
private class EntradaLimitada(entrada: InputStream, private val maximo: Long) : FilterInputStream(entrada) {
    private var consumidos = 0L

    private fun contar(n: Int): Int {
        if (n > 0) {
            consumidos += n
            if (consumidos > maximo) {
                throw ErrorLectura(CodigoError.LIMITE_EXCEDIDO, "El archivo supera el tamaño máximo permitido")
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

    /** No cierra el flujo original: el contrato dice que el lector no lo cierra. */
    override fun close() = Unit
}

/**
 * Recorre un ZIP en secuencia y aplica límites como reducción de riesgo frente a bombas de compresión.
 *
 * Cuenta los bytes REALES descomprimidos, sin confiar en los tamaños de la cabecera. No cierra [entrada].
 * Lanza [ErrorLectura] con [CodigoError.LIMITE_EXCEDIDO] al superar un límite.
 */
internal class ZipSeguro(entrada: InputStream, private val limites: Limites) {
    private val zip = ZipInputStream(EntradaLimitada(entrada, limites.maxBytesEntrada))
    private var entradas = 0
    private var total = 0L
    private var actual: ZipEntry? = null
    private var leidoActual = 0L

    /** Cantidad de entradas vistas hasta ahora. */
    val cantidadEntradas: Int get() = entradas

    /** Avanza a la siguiente entrada y devuelve su nombre, o `null` si ya no hay más. */
    fun siguiente(): String? {
        if (actual != null) descartar()
        val e = zip.nextEntry ?: return null
        entradas++
        if (entradas > limites.maxEntradasZip) {
            throw ErrorLectura(CodigoError.LIMITE_EXCEDIDO, "El ZIP tiene demasiadas entradas")
        }
        actual = e
        leidoActual = 0
        return e.name
    }

    /** Lee el resto de la entrada actual en memoria, respetando los límites. */
    fun leer(): ByteArray {
        val salida = ByteArrayOutputStream()
        consumir(salida)
        return salida.toByteArray()
    }

    /** Lee como máximo [max] bytes de la entrada actual y descarta el resto (contándolo). */
    fun leerPrefijo(max: Int): ByteArray {
        val salida = ByteArrayOutputStream()
        consumir(salida, max)
        return salida.toByteArray()
    }

    /**
     * Lectura acotada (K-54): guarda la entrada actual si mide como mucho [max] bytes y devuelve `null`
     * si es mayor. En ambos casos consume toda la entrada, contando los bytes contra los límites globales
     * (que siguen abortando), pero sin guardar más de [max] bytes.
     */
    fun leerAcotado(max: Long): ByteArray? {
        val tope = max.coerceIn(0L, Int.MAX_VALUE.toLong() - 8).toInt()
        val datos = leerPrefijo(tope)
        return if (leidoActual > tope) null else datos
    }

    /** Descarta el resto de la entrada actual contando los bytes descomprimidos. */
    fun descartar() {
        consumir(null)
    }

    private fun consumir(salida: ByteArrayOutputStream?, guardarHasta: Int = Int.MAX_VALUE) {
        val entrada = actual ?: return
        val buf = ByteArray(8192)
        var guardados = 0
        while (true) {
            val n = zip.read(buf, 0, buf.size)
            if (n < 0) break
            total += n
            leidoActual += n
            if (total > limites.maxBytesDescomprimidos) {
                throw ErrorLectura(CodigoError.LIMITE_EXCEDIDO, "El contenido descomprimido supera el máximo")
            }
            val comprimido = entrada.compressedSize
            if (comprimido > 0 && leidoActual > comprimido * limites.maxRazonCompresion.toLong()) {
                throw ErrorLectura(CodigoError.LIMITE_EXCEDIDO, "Razón de compresión sospechosa")
            }
            if (salida != null && guardados < guardarHasta) {
                val k = minOf(n, guardarHasta - guardados)
                salida.write(buf, 0, k)
                guardados += k
            }
        }
        actual = null
    }

    /**
     * Lee las entradas cuyo nombre cumple [quiere] y devuelve también todos los nombres vistos.
     */
    fun leerSeleccion(quiere: (String) -> Boolean): ZipLeido {
        val contenidos = HashMap<String, ByteArray>()
        val nombres = LinkedHashSet<String>()
        while (true) {
            val nombre = siguiente() ?: break
            nombres.add(nombre)
            if (quiere(nombre) && nombre !in contenidos) contenidos[nombre] = leer()
        }
        return ZipLeido(contenidos, nombres)
    }
}

/** Resultado de [ZipSeguro.leerSeleccion]. */
internal class ZipLeido(val contenidos: Map<String, ByteArray>, val nombres: Set<String>)
