package io.github.cake.visordetexto.core

/**
 * Cantidad de saltos de línea de una muestra (K-15, RF-20), cada uno contado una sola vez.
 *
 * @property lf saltos "\n" que no forman parte de un "\r\n".
 * @property crlf pares "\r\n" (cuentan solo como CRLF, nunca como un CR más un LF).
 * @property cr saltos "\r" que no van seguidos de "\n".
 */
data class ConteoSaltos(val lf: Int, val crlf: Int, val cr: Int)

private const val LF: Byte = 0x0A
private const val CR: Byte = 0x0D

/**
 * Cuenta los saltos LF, CRLF y CR de [muestra], con la misma regla de terminadores que
 * [IndiceLineas] y [LectorDeLineas] (un "\r\n" es un solo salto).
 *
 * Límites conocidos (documentados a propósito):
 * - Un "\r" en el último byte de la muestra cuenta como CR, porque no se puede saber si el
 *   byte siguiente del archivo (fuera de la muestra) es "\n". Si en el archivo completo era
 *   un CRLF partido por el corte, aquí aparece como CR (y el CRLF no se cuenta).
 * - Se cuentan bytes, no caracteres: es exacto para UTF-8, Windows-1252 y otras codificaciones
 *   compatibles con ASCII. En UTF-16 el "\r\n" ocupa 0D 00 0A 00, así que se contaría como un CR
 *   y un LF separados (y un byte 0x0A o 0x0D puede ser parte de otro carácter). Es la misma
 *   limitación del índice de líneas (RF-11, otra tarjeta).
 */
fun contarSaltos(muestra: ByteArray): ConteoSaltos {
    var lf = 0
    var crlf = 0
    var cr = 0
    var i = 0
    val n = muestra.size
    while (i < n) {
        val b = muestra[i]
        if (b == CR) {
            if (i + 1 < n && muestra[i + 1] == LF) {
                crlf++
                i += 2
                continue
            }
            cr++
        } else if (b == LF) {
            lf++
        }
        i++
    }
    return ConteoSaltos(lf = lf, crlf = crlf, cr = cr)
}