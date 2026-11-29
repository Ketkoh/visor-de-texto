package io.github.cake.visordetexto.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.charset.Charset
import java.util.Locale
import kotlin.random.Random

class BuscadorTextoTest {

    private class FuenteMemoria(
        private val datos: ByteArray,
        private val maxPorLectura: Int = Int.MAX_VALUE,
    ) : FuenteBytes {
        var lecturas: Int = 0
            private set

        override val tamano: Long = datos.size.toLong()

        override fun leer(desde: Long, destino: ByteArray, cantidad: Int): Int {
            lecturas++
            if (desde >= tamano || cantidad == 0) return 0
            val n = minOf(cantidad, maxPorLectura, (tamano - desde).toInt())
            System.arraycopy(datos, desde.toInt(), destino, 0, n)
            return n
        }
    }

    // --- Criterio A3: Casos fijos deterministas ---

    @Test
    fun K17a_casosFijosDeBusqueda() {
        val charsetUtf8 = Charsets.UTF_8
        val charsetWin1252 = Charset.forName("windows-1252")

        // 1. Coincidencia al inicio
        val fuente1 = FuenteMemoria("inicio del archivo de prueba".toByteArray(charsetUtf8))
        assertEquals(
            ResultadoBusqueda.Encontrado(0L),
            buscarSiguiente(fuente1, "inicio", charsetUtf8, 0L, ignorarMayusculasAscii = false, tamanoBloque = 8),
        )

        // 2. Coincidencia al final
        val textoFinal = "prefijo largo antes de FIN"
        val bytesFinal = textoFinal.toByteArray(charsetUtf8)
        assertEquals(
            ResultadoBusqueda.Encontrado((bytesFinal.size - 3).toLong()),
            buscarSiguiente(FuenteMemoria(bytesFinal), "FIN", charsetUtf8, 0L, ignorarMayusculasAscii = false, tamanoBloque = 5),
        )

        // 3. Coincidencia cruzando el límite de bloque
        val bytesCruce = "012345MARCADOR6789".toByteArray(charsetUtf8) // "MARCADOR" en offset 6..13
        assertEquals(
            ResultadoBusqueda.Encontrado(6L),
            buscarSiguiente(FuenteMemoria(bytesCruce), "MARCADOR", charsetUtf8, 0L, ignorarMayusculasAscii = false, tamanoBloque = 8),
        )

        // 4. Consulta de 1 byte
        assertEquals(
            ResultadoBusqueda.Encontrado(4L),
            buscarSiguiente(FuenteMemoria("abcdXefg".toByteArray(charsetUtf8)), "X", charsetUtf8, 0L, ignorarMayusculasAscii = false, tamanoBloque = 2),
        )

        // 5. Consulta igual al archivo completo
        val completo = "exactamente todo".toByteArray(charsetUtf8)
        assertEquals(
            ResultadoBusqueda.Encontrado(0L),
            buscarSiguiente(FuenteMemoria(completo), "exactamente todo", charsetUtf8, 0L, ignorarMayusculasAscii = false, tamanoBloque = 4),
        )

        // 6. No encontrada
        assertEquals(
            ResultadoBusqueda.NoEncontrado,
            buscarSiguiente(FuenteMemoria("texto cualquiera".toByteArray(charsetUtf8)), "inexistente", charsetUtf8, 0L, ignorarMayusculasAscii = false, tamanoBloque = 4),
        )

        // 7. desdeByte == tamaño -> NoEncontrado
        assertEquals(
            ResultadoBusqueda.NoEncontrado,
            buscarSiguiente(FuenteMemoria(completo), "todo", charsetUtf8, completo.size.toLong(), ignorarMayusculasAscii = false),
        )

        // 8. Consulta vacía -> ConsultaInvalida
        assertTrue(
            buscarSiguiente(FuenteMemoria(completo), "", charsetUtf8, 0L, ignorarMayusculasAscii = false) is ResultadoBusqueda.ConsultaInvalida,
        )

        // 9. Consulta con "ñ" en UTF-8 y en windows-1252
        val fraseEnie = "año nuevo en España"
        val bytesEnieUtf8 = fraseEnie.toByteArray(charsetUtf8)
        val bytesEnie1252 = fraseEnie.toByteArray(charsetWin1252)
        assertEquals(
            ResultadoBusqueda.Encontrado(1L),
            buscarSiguiente(FuenteMemoria(bytesEnieUtf8), "ño", charsetUtf8, 0L, ignorarMayusculasAscii = false, tamanoBloque = 3),
        )
        assertEquals(
            ResultadoBusqueda.Encontrado(1L),
            buscarSiguiente(FuenteMemoria(bytesEnie1252), "ño", charsetWin1252, 0L, ignorarMayusculasAscii = false, tamanoBloque = 3),
        )

        // 10. Charset no admitido -> ConsultaInvalida
        assertTrue(
            buscarSiguiente(FuenteMemoria(completo), "todo", Charsets.ISO_8859_1, 0L, ignorarMayusculasAscii = false) is ResultadoBusqueda.ConsultaInvalida,
        )
    }

    // --- Criterio A4: Regla R4 (ignorarMayusculasAscii) ---

    @Test
    fun K17a_ignorarMayusculasSoloAscii() {
        val utf8 = Charsets.UTF_8
        val datos = FuenteMemoria("saludo: hola mundo y ñandú".toByteArray(utf8))

        // "HOLA" encuentra "hola" con ignorarMayusculasAscii = true, y no lo encuentra con false
        assertEquals(
            ResultadoBusqueda.Encontrado(8L),
            buscarSiguiente(datos, "HOLA", utf8, 0L, ignorarMayusculasAscii = true, tamanoBloque = 4),
        )
        assertEquals(
            ResultadoBusqueda.NoEncontrado,
            buscarSiguiente(datos, "HOLA", utf8, 0L, ignorarMayusculasAscii = false, tamanoBloque = 4),
        )

        // "Ñ" NO encuentra "ñ" incluso con ignorarMayusculasAscii = true (limitación v0 documentada)
        assertEquals(
            ResultadoBusqueda.NoEncontrado,
            buscarSiguiente(datos, "Ñ", utf8, 0L, ignorarMayusculasAscii = true, tamanoBloque = 4),
        )
    }

    // --- Criterio A5: Cancelación tras el primer bloque (máx. 2 lecturas) ---

    @Test
    fun K17a_cancelacionTrasPrimerBloqueMaximoDosLecturas() {
        val datos = ByteArray(1024) { 'a'.code.toByte() }
        val fuente = FuenteMemoria(datos)
        var cancelarYa = false

        val resultado = buscarSiguiente(
            fuente = fuente,
            consulta = "ZZZZ",
            charset = Charsets.UTF_8,
            desdeByte = 0L,
            ignorarMayusculasAscii = false,
            tamanoBloque = 64,
            cancelado = {
                if (fuente.lecturas >= 1) {
                    cancelarYa = true
                }
                cancelarYa
            },
        )

        assertEquals(ResultadoBusqueda.Cancelado, resultado)
        assertTrue("Se esperaban <= 2 lecturas, hubo ${fuente.lecturas}", fuente.lecturas <= 2)
    }

    // --- Criterio A2: Prueba diferencial contra búsqueda ingenua (2.000 casos aleatorios) ---

    @Test
    fun K17a_pruebaDiferencialContraReferencia2000Casos() {
        val rng = Random(1707)
        val alfabeto = "abcABCñÑ01\n "
        val bloques = listOf(1, 2, 3, 7, 64)

        for (caso in 1..2000) {
            val lenDatos = rng.nextInt(0, 140)
            val texto = buildString(lenDatos) {
                repeat(lenDatos) { append(alfabeto[rng.nextInt(alfabeto.length)]) }
            }
            val lenConsulta = rng.nextInt(1, 12)
            val consulta = buildString(lenConsulta) {
                repeat(lenConsulta) { append(alfabeto[rng.nextInt(alfabeto.length)]) }
            }

            val charset = if (rng.nextBoolean()) Charsets.UTF_8 else Charset.forName("windows-1252")
            val bytesDatos = texto.toByteArray(charset)
            val bytesConsulta = consulta.toByteArray(charset)
            val desde = if (bytesDatos.isEmpty()) 0 else rng.nextInt(0, bytesDatos.size + 1)
            val ignorarAscii = rng.nextBoolean()
            val bloque = bloques[caso % bloques.size]

            val esperado = busquedaIngenua(bytesDatos, bytesConsulta, desde, ignorarAscii)
            val obtenido = buscarSiguiente(
                fuente = FuenteMemoria(bytesDatos),
                consulta = consulta,
                charset = charset,
                desdeByte = desde.toLong(),
                ignorarMayusculasAscii = ignorarAscii,
                tamanoBloque = bloque,
            )
            assertEquals("Discrepancia en caso=$caso (bloque=$bloque, ignorar=$ignorarAscii)", esperado, obtenido)
        }
    }

    private fun busquedaIngenua(
        datos: ByteArray,
        patron: ByteArray,
        desde: Int,
        ignorarAscii: Boolean,
    ): ResultadoBusqueda {
        if (desde >= datos.size) return ResultadoBusqueda.NoEncontrado
        val limite = datos.size - patron.size
        for (i in desde..limite) {
            var ok = true
            for (k in patron.indices) {
                val a = if (ignorarAscii) plegar(datos[i + k]) else datos[i + k]
                val b = if (ignorarAscii) plegar(patron[k]) else patron[k]
                if (a != b) {
                    ok = false
                    break
                }
            }
            if (ok) return ResultadoBusqueda.Encontrado(i.toLong())
        }
        return ResultadoBusqueda.NoEncontrado
    }

    private fun plegar(b: Byte): Byte {
        val v = b.toInt() and 0xFF
        return if (v in 0x41..0x5A) (v + 0x20).toByte() else b
    }

    // --- Criterio A7: Corpus grande_utf8.txt (1 GB) y tiempos ---

    @Test
    fun K17a_corpus_grandeUtf8_1GB_busquedaYLinea() {
        val carpeta = ApoyoPruebas.directorioCorpus()
        assumeTrue("VISOR_CORPUS no está definida: prueba de 1 GB omitida", carpeta != null)
        val archivo = File(carpeta, "grande_utf8.txt")
        assumeTrue("No se encontró grande_utf8.txt en VISOR_CORPUS", archivo.isFile)

        FuenteArchivo(archivo).use { fuente ->
            val indice = IndiceLineas(fuente)
            indice.construir()
            val lector = LectorDeLineas(fuente, indice)

            // 1. Buscar "L000005000000|" -> línea 5.000.000
            val t1 = System.nanoTime()
            val res5M = buscarSiguiente(fuente, "L000005000000|", Charsets.UTF_8, 0L, ignorarMayusculasAscii = false)
            val ms5M = (System.nanoTime() - t1) / 1_000_000.0
            assertTrue("Debe encontrar L000005000000|", res5M is ResultadoBusqueda.Encontrado)
            val offset5M = (res5M as ResultadoBusqueda.Encontrado).offset
            val linea5M = lineaDeOffset(indice, fuente, offset5M)
            assertEquals(5_000_000L, linea5M)
            val texto5M = lector.leerLineas(linea5M, 1).single().texto
            assertTrue(texto5M.startsWith("L000005000000|"))

            // 2. Buscar "L000010000000|" -> línea 10.000.000
            val t2 = System.nanoTime()
            val res10M = buscarSiguiente(fuente, "L000010000000|", Charsets.UTF_8, 0L, ignorarMayusculasAscii = false)
            val ms10M = (System.nanoTime() - t2) / 1_000_000.0
            assertTrue("Debe encontrar L000010000000|", res10M is ResultadoBusqueda.Encontrado)
            val offset10M = (res10M as ResultadoBusqueda.Encontrado).offset
            val linea10M = lineaDeOffset(indice, fuente, offset10M)
            assertEquals(10_000_000L, linea10M)
            val texto10M = lector.leerLineas(linea10M, 1).single().texto
            assertTrue(texto10M.startsWith("L000010000000|"))

            // 3. Búsqueda sin resultado sobre todo el archivo ("L999999999999|")
            val t3 = System.nanoTime()
            val resNo = buscarSiguiente(fuente, "L999999999999|", Charsets.UTF_8, 0L, ignorarMayusculasAscii = false)
            val msNo = (System.nanoTime() - t3) / 1_000_000.0
            assertEquals(ResultadoBusqueda.NoEncontrado, resNo)

            println(
                String.format(
                    Locale.ROOT,
                    "[K-17a] Tiempos grande_utf8.txt (1 GB): L5M=%.2f ms, L10M=%.2f ms, sin_resultado=%.2f ms",
                    ms5M,
                    ms10M,
                    msNo,
                ),
            )
        }
    }
}
