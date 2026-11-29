package io.github.cake.visordetexto.core

import java.util.concurrent.CyclicBarrier
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * K-04b: pruebas de [CacheLineas]. Kotlin puro, sin dependencias de Android.
 * Archivo sintético: la línea n es "L" + n con 9 dígitos + "|" (L000000001|, ...).
 */
class CacheLineasTest {

    /** Fuente en memoria que cuenta las lecturas, para comprobar qué bloques se vuelven a leer. */
    private class FuenteContada(
        private val datos: ByteArray,
        /** Si es > 0, la primera lectura espera estos milisegundos (para que otros hilos lleguen). */
        private val retardoPrimeraLecturaMs: Long = 0L,
    ) : FuenteBytes {
        val lecturas = AtomicInteger(0)
        override val tamano: Long = datos.size.toLong()
        override fun leer(desde: Long, destino: ByteArray, cantidad: Int): Int {
            if (lecturas.incrementAndGet() == 1 && retardoPrimeraLecturaMs > 0) Thread.sleep(retardoPrimeraLecturaMs)
            if (desde >= tamano || cantidad == 0) return 0
            val n = minOf(cantidad.toLong(), tamano - desde).toInt()
            System.arraycopy(datos, desde.toInt(), destino, 0, n)
            return n
        }
    }

    /** Envuelve una fuente y hace esperar a la primera lectura que pase por ella. */
    private class FuenteLenta(private val base: FuenteContada, private val ms: Long) : FuenteBytes {
        private val primera = java.util.concurrent.atomic.AtomicBoolean(true)
        override val tamano: Long get() = base.tamano
        override fun leer(desde: Long, destino: ByteArray, cantidad: Int): Int {
            if (primera.compareAndSet(true, false)) Thread.sleep(ms)
            return base.leer(desde, destino, cantidad)
        }
    }

    private fun texto(n: Long) = "L%09d|".format(n)

    private fun crear(
        totalLineas: Int,
        terminadorFinal: Boolean = true,
        retardoPrimeraLecturaMs: Long = 0L,
    ): FuenteContada {
        val sb = StringBuilder()
        for (n in 1..totalLineas) {
            sb.append(texto(n.toLong()))
            if (n < totalLineas || terminadorFinal) sb.append('\n')
        }
        return FuenteContada(sb.toString().toByteArray(Charsets.UTF_8), retardoPrimeraLecturaMs)
    }

    private fun cacheDe(fuente: FuenteContada, lineasPorBloque: Int = 128, maxBloques: Int = 16): CacheLineas {
        val indice = IndiceLineas(fuente, intervalo = 50, bloque = 1024)
        indice.construir()
        return CacheLineas(LectorDeLineas(fuente, indice), lineasPorBloque, maxBloques)
    }

    @Test(timeout = 60_000)
    fun k04b_nuncaMasDe16Bloques() {
        val cache = cacheDe(crear(128 * 40))
        for (bloque in 0 until 40) {
            val numero = bloque * 128L + 1L
            assertEquals(texto(numero), cache.linea(numero)!!.texto)
            assertTrue("bloques=${cache.bloquesEnCache}", cache.bloquesEnCache <= 16)
        }
        assertEquals(16, cache.bloquesEnCache)
        // Acceso al azar (semilla fija): el máximo se respeta en todo momento.
        val azar = java.util.Random(42)
        repeat(500) {
            val n = 1L + azar.nextInt(128 * 40)
            assertEquals(texto(n), cache.linea(n)!!.texto)
            assertTrue(cache.bloquesEnCache <= 16)
        }
    }

    @Test(timeout = 60_000)
    fun k04b_mapeoEnElLimiteEntreBloques() {
        val cache = cacheDe(crear(300))
        for (n in longArrayOf(1, 2, 127, 128, 129, 130, 255, 256, 257)) {
            val l = cache.linea(n)!!
            assertEquals(n, l.numero)
            assertEquals(texto(n), l.texto)
            assertFalse(l.truncada)
        }
        assertEquals(128L, cache.bloque(0).last().numero)
        assertEquals(129L, cache.bloque(1).first().numero)
    }

    @Test(timeout = 60_000)
    fun k04b_ultimoBloqueIncompleto() {
        val cache = cacheDe(crear(300)) // bloques: 128 + 128 + 44
        val ultimo = cache.bloque(2)
        assertEquals(44, ultimo.size)
        assertEquals(257L, ultimo.first().numero)
        assertEquals(300L, ultimo.last().numero)
        assertEquals(texto(300), cache.linea(300)!!.texto)
        assertNull(cache.linea(301))
        assertTrue(cache.bloque(3).isEmpty())
        // Sin terminador final: la última línea sigue apareciendo.
        val sinTerminador = cacheDe(crear(300, terminadorFinal = false))
        assertEquals(texto(300), sinTerminador.linea(300)!!.texto)
        assertNull(sinTerminador.linea(301))
        // Un bloque exacto no inventa un bloque extra.
        val exacto = cacheDe(crear(256))
        assertEquals(128, exacto.bloque(1).size)
        assertTrue(exacto.bloque(2).isEmpty())
    }

    @Test(timeout = 60_000)
    fun k04b_ordenDeSalida_sale_el_menos_usado_recientemente() {
        val fuente = crear(128 * 20)
        val cache = cacheDe(fuente)
        for (b in 0L until 16L) cache.bloque(b) // 0..15, el 0 es el más antiguo
        cache.bloque(0) // se consulta el 0: ahora el más antiguo es el 1
        cache.bloque(16) // entra el 16 y debe salir el 1
        assertEquals(16, cache.bloquesEnCache)

        var antes = fuente.lecturas.get()
        cache.bloque(0)
        assertEquals("el bloque 0 debía seguir en caché", antes, fuente.lecturas.get())
        cache.bloque(2)
        assertEquals("el bloque 2 debía seguir en caché", antes, fuente.lecturas.get())
        antes = fuente.lecturas.get()
        cache.bloque(1)
        assertTrue("el bloque 1 debía haber salido", fuente.lecturas.get() > antes)
    }

    @Test(timeout = 60_000)
    fun k04b_ordenDeLasLineasDentroDelBloque() {
        val cache = cacheDe(crear(300))
        for (b in 0L..2L) {
            val bloque = cache.bloque(b)
            bloque.forEachIndexed { i, l ->
                assertEquals(b * 128L + i + 1L, l.numero)
                assertEquals(texto(l.numero), l.texto)
            }
        }
    }

    @Test(timeout = 60_000)
    fun k04b_archivoVacioNoGuardaNada() {
        val cache = cacheDe(FuenteContada(ByteArray(0)))
        assertNull(cache.linea(1))
        assertTrue(cache.bloque(0).isEmpty())
        assertEquals(0, cache.bloquesEnCache)
    }

    @Test(timeout = 60_000)
    fun k04b_parametrosInvalidos() {
        val cache = cacheDe(crear(10))
        try { cache.linea(0); fail("linea(0) debía fallar") } catch (e: IllegalArgumentException) {}
        try { cache.bloque(-1); fail("bloque(-1) debía fallar") } catch (e: IllegalArgumentException) {}
        val fuente = crear(10)
        val lector = LectorDeLineas(fuente, IndiceLineas(fuente))
        try { CacheLineas(lector, lineasPorBloque = 0); fail() } catch (e: IllegalArgumentException) {}
        try { CacheLineas(lector, maxBloques = 0); fail() } catch (e: IllegalArgumentException) {}
    }

    @Test(timeout = 60_000)
    fun k04b_variosHilosMismoBloqueLeenUnaSolaVez() {
        // Referencia: cuántas lecturas a la fuente cuesta cargar el bloque 0 con un solo hilo.
        val ref = crear(1000)
        val cacheRef = cacheDe(ref)
        val antesRef = ref.lecturas.get()
        cacheRef.bloque(0)
        val lecturasPorBloque = ref.lecturas.get() - antesRef

        // La primera lectura de datos (no la del índice) tarda 300 ms: da tiempo a que los demás
        // hilos lleguen al mismo bloque mientras se está leyendo.
        val fuente = crear(1000)
        val indice = IndiceLineas(fuente, intervalo = 50, bloque = 1024)
        indice.construir()
        val lenta = FuenteLenta(fuente, 300L)
        val cache = CacheLineas(LectorDeLineas(lenta, indice))
        val antes = fuente.lecturas.get()
        val hilos = 8
        val barrera = CyclicBarrier(hilos)
        val error = AtomicReference<Throwable?>(null)
        val lista = (1..hilos).map {
            Thread {
                try {
                    barrera.await()
                    val l = cache.linea(1)
                    if (l == null || l.texto != texto(1)) error.compareAndSet(null, AssertionError("línea 1 incorrecta: $l"))
                } catch (t: Throwable) {
                    error.compareAndSet(null, t)
                }
            }.also { it.start() }
        }
        lista.forEach { it.join(30_000) }
        error.get()?.let { throw AssertionError("falló un hilo", it) }
        assertEquals(lecturasPorBloque, fuente.lecturas.get() - antes)
    }
}