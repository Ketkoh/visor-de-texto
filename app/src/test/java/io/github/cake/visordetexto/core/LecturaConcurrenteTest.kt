package io.github.cake.visordetexto.core

import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * K-04b: un hilo construye el índice (bloque pequeño) mientras otro llama a leerLineas
 * repetidamente para líneas ya conocidas. Todas las lecturas deben ser correctas y no debe
 * haber excepciones en ninguno de los dos hilos. Kotlin puro, sin dependencias de Android.
 */
class LecturaConcurrenteTest {
    @get:Rule
    val carpeta = TemporaryFolder()

    private fun texto(n: Long) = "L%09d|".format(n)

    private fun crearArchivo(totalLineas: Int): File {
        val f = carpeta.newFile("concurrente.txt")
        f.bufferedWriter(Charsets.UTF_8).use { w ->
            for (n in 1..totalLineas) {
                w.write(texto(n.toLong()))
                // Mezcla los tres terminadores para ejercitar \r\n partido entre bloques.
                w.write(when (n % 3) { 0 -> "\r\n"; 1 -> "\n"; else -> "\r" })
            }
        }
        return f
    }

    @Test(timeout = 120_000)
    fun k04b_leerLineasConocidasMientrasSeConstruyeElIndice() {
        val total = 60_000
        FuenteArchivo(crearArchivo(total)).use { fuente ->
            val indice = IndiceLineas(fuente, intervalo = 50, bloque = 256) // bloque pequeño
            val lector = LectorDeLineas(fuente, indice)

            val error = AtomicReference<Throwable?>(null)
            val estacionado = CountDownLatch(1) // el constructor llegó a la mitad y se detuvo
            val liberar = CountDownLatch(1)
            val lecturasConIndiceIncompleto = AtomicInteger(0)
            val lecturasTotales = AtomicInteger(0)

            val constructor = Thread {
                try {
                    var estacionadoYa = false
                    indice.construir(progreso = { bytes ->
                        if (!estacionadoYa && bytes >= fuente.tamano / 2) {
                            estacionadoYa = true
                            estacionado.countDown()
                            // Mantiene el índice incompleto hasta que el lector haya trabajado.
                            if (!liberar.await(60, TimeUnit.SECONDS)) throw AssertionError("nadie liberó al constructor")
                        }
                    })
                } catch (t: Throwable) {
                    error.compareAndSet(null, t)
                    estacionado.countDown()
                }
            }

            fun verificar(azar: java.util.Random) {
                val conocidas = indice.lineasConocidas
                if (conocidas < 1L) return
                val desde = 1L + (azar.nextDouble() * conocidas).toLong().coerceAtMost(conocidas - 1L)
                val pedidas = 5
                val incompletoAntes = !indice.completo
                val lineas = lector.leerLineas(desde, pedidas)
                val esperadas = minOf(pedidas.toLong(), total - desde + 1L).toInt()
                assertEquals("desde=$desde", esperadas, lineas.size)
                lineas.forEachIndexed { i, l ->
                    assertEquals(desde + i, l.numero)
                    assertEquals(texto(desde + i), l.texto)
                }
                lecturasTotales.incrementAndGet()
                if (incompletoAntes) lecturasConIndiceIncompleto.incrementAndGet()
            }

            val lector1 = Thread {
                try {
                    val azar = java.util.Random(7)
                    // Fase 1: índice detenido a la mitad (incompleto de forma garantizada).
                    if (!estacionado.await(60, TimeUnit.SECONDS)) throw AssertionError("el constructor no llegó a la mitad")
                    repeat(2000) { verificar(azar) }
                    liberar.countDown()
                    // Fase 2: el índice termina mientras se sigue leyendo.
                    while (!indice.completo) verificar(azar)
                    repeat(500) { verificar(azar) }
                } catch (t: Throwable) {
                    error.compareAndSet(null, t)
                    liberar.countDown()
                }
            }

            constructor.start()
            lector1.start()
            constructor.join(90_000)
            lector1.join(90_000)
            assertTrue("el constructor no terminó", !constructor.isAlive)
            assertTrue("el lector no terminó", !lector1.isAlive)
            error.get()?.let { throw AssertionError("falló un hilo: ${it.message}", it) }

            assertTrue(indice.completo)
            assertEquals(total.toLong(), indice.totalLineas)
            assertEquals(total.toLong(), indice.lineasConocidas)
            assertTrue("sin lecturas con el índice incompleto", lecturasConIndiceIncompleto.get() >= 2000)
            assertTrue(lecturasTotales.get() >= 2500)
            // Después de terminar, el último tramo también es correcto.
            val ultimas = lector.leerLineas(total - 2L, 10)
            assertEquals(3, ultimas.size)
            assertEquals(texto(total.toLong()), ultimas.last().texto)
            assertNull(lector.leerLineas(total + 1L, 1).firstOrNull())
        }
    }

    @Test(timeout = 120_000)
    fun k04b_cacheYConstruccionAlMismoTiempo() {
        val total = 30_000
        FuenteArchivo(crearArchivo(total)).use { fuente ->
            val indice = IndiceLineas(fuente, intervalo = 50, bloque = 256)
            val cache = CacheLineas(LectorDeLineas(fuente, indice))
            val error = AtomicReference<Throwable?>(null)

            val constructor = Thread {
                try { indice.construir() } catch (t: Throwable) { error.compareAndSet(null, t) }
            }
            val lectores = (1..4).map { id ->
                Thread {
                    try {
                        val azar = java.util.Random(id.toLong())
                        var vueltas = 0
                        while (!indice.completo || vueltas < 1000) {
                            vueltas++
                            val conocidas = indice.lineasConocidas
                            if (conocidas < 1L) continue
                            val n = 1L + (azar.nextDouble() * conocidas).toLong().coerceAtMost(conocidas - 1L)
                            val l = cache.linea(n)
                            assertEquals(n, l!!.numero)
                            assertEquals(texto(n), l.texto)
                            assertTrue(cache.bloquesEnCache <= 16)
                        }
                    } catch (t: Throwable) {
                        error.compareAndSet(null, t)
                    }
                }
            }
            constructor.start()
            lectores.forEach { it.start() }
            constructor.join(90_000)
            lectores.forEach { it.join(90_000) }
            assertTrue(!constructor.isAlive && lectores.none { it.isAlive })
            error.get()?.let { throw AssertionError("falló un hilo: ${it.message}", it) }
            assertEquals(total.toLong(), indice.totalLineas)
        }
    }
}