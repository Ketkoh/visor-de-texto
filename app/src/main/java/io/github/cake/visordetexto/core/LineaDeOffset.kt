package io.github.cake.visordetexto.core

/**
 * Convierte un desplazamiento en bytes [offset] (base 0) al número de línea correspondiente
 * (numerada desde 1), partiendo del punto indexado más cercano anterior o igual en [indice]
 * y contando saltos de línea con las mismas reglas exactas de [IndiceLineas] y [LectorDeLineas]
 * (K-17a, RF-07):
 *
 * - Terminadores reconocidos: `\n`, `\r\n` (cuenta como un solo salto) y `\r` suelto.
 * - Un terminador final no crea una línea vacía adicional; un archivo vacío devuelve `0L`.
 * - El byte inmediato anterior a un salto pertenece a la línea que termina; el byte inmediato
 *   posterior al salto pertenece a la nueva línea.
 */
fun lineaDeOffset(
    indice: IndiceLineas,
    fuente: FuenteBytes,
    offset: Long,
    tamanoBloque: Int = 64 * 1024,
): Long {
    val tamano = fuente.tamano
    require(offset >= 0L && offset <= tamano) {
        "offset ($offset) fuera de rango [0, $tamano]"
    }
    require(tamanoBloque >= 1) { "tamanoBloque debe ser >= 1" }

    if (tamano == 0L) return 0L

    val puntoInicio = buscarPuntoIndiceAnteriorOIgual(indice, offset)
    val buffer = ByteArray(tamanoBloque)
    var posicion = puntoInicio.desplazamiento
    var lineaActual = puntoInicio.linea - 1L
    var inicioPendiente = true
    var despuesDeCR = false

    while (posicion < tamano) {
        val aLeer = minOf(tamanoBloque.toLong(), tamano - posicion).toInt()
        val leidos = fuente.leer(posicion, buffer, aLeer)
        if (leidos <= 0) break

        var i = 0
        while (i < leidos) {
            val posByte = posicion + i.toLong()
            val b = buffer[i].toInt()

            if (inicioPendiente) {
                if (despuesDeCR && b == LF) {
                    // Segunda mitad de un \r\n: sigue perteneciendo al terminador de la línea anterior
                    if (posByte == offset) {
                        return lineaActual
                    }
                    despuesDeCR = false
                    i++
                    continue
                }
                lineaActual++
                inicioPendiente = false
                despuesDeCR = false
            }

            if (posByte == offset) {
                return lineaActual
            }

            if (b == LF) {
                inicioPendiente = true
            } else if (b == CR) {
                inicioPendiente = true
                despuesDeCR = true
            }
            i++
        }
        posicion += leidos.toLong()
    }

    // offset == tamano (fin del archivo): devuelve la última línea real del archivo
    return lineaActual
}

/**
 * Encuentra el mayor [PuntoIndice] almacenado en [indice] cuyo [PuntoIndice.desplazamiento]
 * sea `<= offset`, usando únicamente las consultas públicas de [IndiceLineas].
 */
private fun buscarPuntoIndiceAnteriorOIgual(indice: IndiceLineas, offset: Long): PuntoIndice {
    if (offset == 0L) return PuntoIndice(1L, 0L)

    val intervalo = indice.intervalo.toLong()
    // Estimar un límite superior de bloque indexado k usando líneas conocidas o expansión exponencial
    var bajo = 0L
    var alto = maxOf(1L, indice.lineasConocidas / intervalo)

    while (true) {
        val pAlto = indice.desplazamientoCercano(1L + alto * intervalo)
        val kReal = (pAlto.linea - 1L) / intervalo
        if (kReal < alto) {
            // Ya alcanzamos el máximo punto guardado en el índice
            alto = kReal
            break
        }
        if (pAlto.desplazamiento > offset) {
            break
        }
        bajo = alto
        alto *= 2L
    }

    var mejor = indice.desplazamientoCercano(1L + bajo * intervalo)
    while (bajo <= alto) {
        val medio = bajo + (alto - bajo) / 2L
        val candidato = indice.desplazamientoCercano(1L + medio * intervalo)
        if (candidato.desplazamiento <= offset) {
            mejor = candidato
            bajo = medio + 1L
        } else {
            alto = medio - 1L
        }
    }
    return mejor
}

private const val LF = 0x0A
private const val CR = 0x0D
