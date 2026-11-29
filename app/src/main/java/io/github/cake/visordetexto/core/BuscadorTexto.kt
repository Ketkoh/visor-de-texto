package io.github.cake.visordetexto.core

import java.nio.charset.Charset

/**
 * Resultado de una búsqueda literal en [FuenteBytes] (K-17a, RF-07).
 */
sealed interface ResultadoBusqueda {
    /** Coincidencia encontrada en el desplazamiento en bytes [offset] (base 0). */
    data class Encontrado(val offset: Long) : ResultadoBusqueda

    /** No se encontró ninguna coincidencia desde el desplazamiento indicado. */
    data object NoEncontrado : ResultadoBusqueda

    /** La búsqueda fue detenida porque [cancelado] devolvió `true`. */
    data object Cancelado : ResultadoBusqueda

    /** Los parámetros de entrada no son válidos (consulta vacía, offset fuera de rango o charset no soportado). */
    data class ConsultaInvalida(val motivo: String) : ResultadoBusqueda
}

private val CHARSET_UTF8: Charset = Charsets.UTF_8
private val CHARSET_WINDOWS_1252: Charset = Charset.forName("windows-1252")

/**
 * Busca la primera aparición literal de [consulta] en [fuente] a partir de [desdeByte],
 * recorriendo la fuente por bloques sin cargarla completa en memoria (K-17a, RF-07).
 *
 * Limitación v0 (R4): cuando [ignorarMayusculasAscii] es `true`, únicamente los caracteres
 * ASCII `A`–`Z` equivalen a `a`–`z` tanto en la consulta como en los datos; no se pliegan
 * tildes ni `ñ`.
 */
fun buscarSiguiente(
    fuente: FuenteBytes,
    consulta: String,
    charset: Charset,
    desdeByte: Long,
    ignorarMayusculasAscii: Boolean,
    tamanoBloque: Int = 1_048_576,
    cancelado: () -> Boolean = { false },
): ResultadoBusqueda {
    // R1. Charset admitido: UTF-8 y windows-1252; otro -> ConsultaInvalida
    if (charset != CHARSET_UTF8 && charset != CHARSET_WINDOWS_1252) {
        return ResultadoBusqueda.ConsultaInvalida("Charset no admitido en v0: ${charset.name()}")
    }

    // R2. Consulta vacía, desdeByte < 0 o desdeByte > tamaño -> ConsultaInvalida
    if (consulta.isEmpty()) {
        return ResultadoBusqueda.ConsultaInvalida("La consulta no puede estar vacía")
    }
    val tamanoFuente = fuente.tamano
    if (desdeByte < 0L || desdeByte > tamanoFuente) {
        return ResultadoBusqueda.ConsultaInvalida("desdeByte ($desdeByte) fuera de rango [0, $tamanoFuente]")
    }
    if (tamanoBloque < 1) {
        return ResultadoBusqueda.ConsultaInvalida("tamanoBloque ($tamanoBloque) debe ser >= 1")
    }

    // R2. desdeByte == tamaño -> NoEncontrado
    if (desdeByte == tamanoFuente) {
        return ResultadoBusqueda.NoEncontrado
    }

    val patron = consulta.toByteArray(charset)
    if (patron.isEmpty()) {
        return ResultadoBusqueda.ConsultaInvalida("La consulta codificada está vacía")
    }
    if (ignorarMayusculasAscii) {
        for (i in patron.indices) {
            patron[i] = plegarAscii(patron[i])
        }
    }

    val m = patron.size
    if (tamanoFuente - desdeByte < m.toLong()) {
        return ResultadoBusqueda.NoEncontrado
    }

    // R3 y R6. Bloque efectivo >= m; único buffer de tamanoBloqueEfectivo + (m - 1)
    val bloqueEfectivo = maxOf(tamanoBloque, m)
    val solapamiento = m - 1
    val buffer = ByteArray(bloqueEfectivo + solapamiento)

    var posicionLectura = desdeByte
    var bytesEnBuffer = 0

    while (posicionLectura < tamanoFuente) {
        // R5. Se consulta cancelado() antes de leer cada bloque
        if (cancelado()) {
            return ResultadoBusqueda.Cancelado
        }

        val aLeer = minOf(bloqueEfectivo.toLong(), tamanoFuente - posicionLectura).toInt()
        val leidos = if (bytesEnBuffer == 0) {
            fuente.leer(posicionLectura, buffer, aLeer)
        } else {
            // Resguardar temporalmente el prefijo solapado [0..bytesEnBuffer-1] al final del único buffer
            // para que fuente.leer escriba en [0..aLeer-1] sin pisarlo y sin asignar memoria extra.
            val inicioTempPrefijo = buffer.size - bytesEnBuffer
            System.arraycopy(buffer, 0, buffer, inicioTempPrefijo, bytesEnBuffer)
            val n = fuente.leer(posicionLectura, buffer, aLeer)
            if (n > 0) {
                rotarIzquierdaEnBuffer(buffer, inicioTempPrefijo, bytesEnBuffer, n)
            }
            n
        }

        if (leidos <= 0) {
            break
        }

        val totalValido = bytesEnBuffer + leidos
        val limiteBusqueda = totalValido - m
        val offsetBaseBuffer = posicionLectura - bytesEnBuffer.toLong()

        var i = 0
        while (i <= limiteBusqueda) {
            if (coincideEn(buffer, i, patron, ignorarMayusculasAscii)) {
                return ResultadoBusqueda.Encontrado(offsetBaseBuffer + i.toLong())
            }
            i++
        }

        posicionLectura += leidos.toLong()
        if (posicionLectura >= tamanoFuente) {
            break
        }

        // R3. Conservar los últimos (m - 1) bytes para el solapamiento del siguiente bloque
        if (solapamiento > 0) {
            val conservar = minOf(solapamiento, totalValido)
            System.arraycopy(buffer, totalValido - conservar, buffer, 0, conservar)
            bytesEnBuffer = conservar
        } else {
            bytesEnBuffer = 0
        }
    }

    return ResultadoBusqueda.NoEncontrado
}

private fun coincideEn(
    buffer: ByteArray,
    inicio: Int,
    patron: ByteArray,
    ignorarMayusculasAscii: Boolean,
): Boolean {
    for (k in patron.indices) {
        val b = if (ignorarMayusculasAscii) plegarAscii(buffer[inicio + k]) else buffer[inicio + k]
        if (b != patron[k]) return false
    }
    return true
}

private fun plegarAscii(b: Byte): Byte {
    val v = b.toInt() and 0xFF
    return if (v in 0x41..0x5A) (v + 0x20).toByte() else b
}

private fun rotarIzquierdaEnBuffer(
    buffer: ByteArray,
    inicioPrefijo: Int,
    lenPrefijo: Int,
    sigLeidos: Int,
) {
    if (inicioPrefijo > sigLeidos) {
        System.arraycopy(buffer, inicioPrefijo, buffer, sigLeidos, lenPrefijo)
    }
    val total = sigLeidos + lenPrefijo
    invertir(buffer, 0, sigLeidos - 1)
    invertir(buffer, sigLeidos, total - 1)
    invertir(buffer, 0, total - 1)
}

private fun invertir(arr: ByteArray, desde: Int, hasta: Int) {
    var i = desde
    var j = hasta
    while (i < j) {
        val tmp = arr[i]
        arr[i] = arr[j]
        arr[j] = tmp
        i++
        j--
    }
}
