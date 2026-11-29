package io.github.cake.visordetexto.core

import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class LineaDeOffsetTest {

    private class FuenteBytesArreglo(private val datos: ByteArray) : FuenteBytes {
        override val tamano: Long = datos.size.toLong()

        override fun leer(desde: Long, destino: ByteArray, cantidad: Int): Int {
            if (desde >= tamano || cantidad == 0) return 0
            val n = minOf(cantidad, (tamano - desde).toInt())
            System.arraycopy(datos, desde.toInt(), destino, 0, n)
            return n
        }
    }

    @Test
    fun K17a_saltosMixtosYCasosBorde() {
        // Archivo vacío
        val vacia = FuenteBytesArreglo(ByteArray(0))
        val indiceVacio = IndiceLineas(vacia).apply { construir() }
        assertEquals(0L, lineaDeOffset(indiceVacio, vacia, 0L))

        // Saltos mixtos: "L1\nL2\r\nL3\rL4"
        // Offsets:
        // 0:'L', 1:'1', 2:'\n' -> línea 1
        // 3:'L', 4:'2', 5:'\r', 6:'\n' -> línea 2
        // 7:'L', 8:'3', 9:'\r' -> línea 3
        // 10:'L', 11:'4' -> línea 4
        val bytes = "L1\nL2\r\nL3\rL4".toByteArray(Charsets.UTF_8)
        val fuente = FuenteBytesArreglo(bytes)
        val indice = IndiceLineas(fuente, intervalo = 2, bloque = 3).apply { construir() }

        assertEquals(1L, lineaDeOffset(indice, fuente, 0L))
        assertEquals(1L, lineaDeOffset(indice, fuente, 1L))
        assertEquals(1L, lineaDeOffset(indice, fuente, 2L)) // '\n'
        assertEquals(2L, lineaDeOffset(indice, fuente, 3L)) // 'L' tras '\n'
        assertEquals(2L, lineaDeOffset(indice, fuente, 5L)) // '\r' de \r\n
        assertEquals(2L, lineaDeOffset(indice, fuente, 6L)) // '\n' de \r\n
        assertEquals(3L, lineaDeOffset(indice, fuente, 7L)) // 'L' tras \r\n
        assertEquals(3L, lineaDeOffset(indice, fuente, 9L)) // '\r' suelto
        assertEquals(4L, lineaDeOffset(indice, fuente, 10L)) // 'L' tras '\r'
        assertEquals(4L, lineaDeOffset(indice, fuente, bytes.size.toLong()))
    }

    // --- Criterio A6: Verificación exhaustiva sobre saltos_mixtos.txt del corpus ---

    @Test
    fun K17a_corpus_saltosMixtos_antesYDespuesDeCadaSalto() {
        val carpeta = ApoyoPruebas.directorioCorpus()
        assumeTrue("VISOR_CORPUS no está definida: prueba de saltos_mixtos omitida", carpeta != null)
        val archivo = File(carpeta, "saltos_mixtos.txt")
        assumeTrue("No se encontró saltos_mixtos.txt en VISOR_CORPUS", archivo.isFile)

        val bytes = archivo.readBytes()
        FuenteArchivo(archivo).use { fuente ->
            val indice = IndiceLineas(fuente, intervalo = 2, bloque = 16)
            indice.construir()
            val lector = LectorDeLineas(fuente, indice)
            val totalLineas = indice.totalLineas ?: 0L
            val todasLasLineas = lector.leerLineas(1L, totalLineas.toInt()).associateBy { it.numero }

            var lineaEsperada = 1L
            var i = 0
            while (i < bytes.size) {
                val b = bytes[i].toInt()
                if (b == 0x0A || b == 0x0D) {
                    // Byte inmediato antes del salto (si existe) -> pertenece a lineaEsperada
                    if (i > 0) {
                        val lAntes = lineaDeOffset(indice, fuente, (i - 1).toLong(), tamanoBloque = 8)
                        assertEquals("Offset antes del salto en i=$i", lineaEsperada, lAntes)
                    }
                    // El propio byte de salto pertenece a lineaEsperada
                    assertEquals(lineaEsperada, lineaDeOffset(indice, fuente, i.toLong(), tamanoBloque = 8))

                    // Consumir \r\n como un solo salto
                    val siguiente = if (b == 0x0D && i + 1 < bytes.size && bytes[i + 1].toInt() == 0x0A) {
                        assertEquals(lineaEsperada, lineaDeOffset(indice, fuente, (i + 1).toLong(), tamanoBloque = 8))
                        i + 2
                    } else {
                        i + 1
                    }

                    // Si hay contenido tras el salto, el byte inmediato después inicia lineaEsperada + 1
                    if (siguiente < bytes.size) {
                        lineaEsperada++
                        val lDespues = lineaDeOffset(indice, fuente, siguiente.toLong(), tamanoBloque = 8)
                        assertEquals("Offset después del salto en siguiente=$siguiente", lineaEsperada, lDespues)
                        val textoLinea = todasLasLineas[lineaEsperada]?.texto
                        assertEquals(
                            "La línea $lineaEsperada debe existir en LectorDeLineas",
                            true,
                            textoLinea != null,
                        )
                    }
                    i = siguiente
                } else {
                    i++
                }
            }
        }
    }
}
