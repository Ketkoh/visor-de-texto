package io.github.cake.visordetexto.core

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class ControladorBusquedaTest {

    private class FuenteMemoria(private val datos: ByteArray) : FuenteBytes {
        override val tamano: Long = datos.size.toLong()

        override fun leer(desde: Long, destino: ByteArray, cantidad: Int): Int {
            if (desde >= tamano || cantidad == 0) return 0
            val n = minOf(cantidad, (tamano - desde).toInt())
            System.arraycopy(datos, desde.toInt(), destino, 0, n)
            return n
        }
    }

    private fun esperarEstadoFinal(
        controlador: ControladorBusqueda,
        timeoutMs: Long = 10_000L,
    ): EstadoBusqueda {
        val limite = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < limite) {
            val e = controlador.estado.value
            if (e !is EstadoBusqueda.Buscando) return e
            Thread.sleep(5)
        }
        return controlador.estado.value
    }

    private fun esperarHastaBuscando(
        controlador: ControladorBusqueda,
        timeoutMs: Long = 5_000L,
    ) {
        val limite = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < limite) {
            if (controlador.estado.value is EstadoBusqueda.Buscando) return
            Thread.sleep(2)
        }
    }

    // --- Criterio A2: Búsqueda, siguiente sin solapamiento, LlegoAlFinal, reinicio y NoEncontrada ---

    @Test
    fun `K-17b buscar y siguiente avanzan sin solapamiento hasta LlegoAlFinal y vuelven al inicio`() = runBlocking {
        val executor = Executors.newSingleThreadExecutor()
        val dispatcher = executor.asCoroutineDispatcher()
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        try {
            val texto = "linea1\naaaa\nlinea3"
            val fuente = FuenteMemoria(texto.toByteArray(Charsets.UTF_8))
            val indice = IndiceLineas(fuente).apply { construir() }
            val ctrl = ControladorBusqueda(
                alcance = scope,
                despachador = dispatcher,
                fuente = { fuente },
                indice = { indice },
            )

            // "aa" en "linea1\naaaa\nlinea3" -> offsets 7 y 9 (ambos en línea 2)
            ctrl.buscar("aa", Charsets.UTF_8, ignorarMayusculasAscii = false)
            assertEquals(EstadoBusqueda.Encontrada(linea = 2L, offset = 7L), esperarEstadoFinal(ctrl))

            ctrl.siguiente()
            assertEquals(EstadoBusqueda.Encontrada(linea = 2L, offset = 9L), esperarEstadoFinal(ctrl))

            // Ya no hay más -> LlegoAlFinal
            ctrl.siguiente()
            assertEquals(EstadoBusqueda.LlegoAlFinal, esperarEstadoFinal(ctrl))

            // Siguiente tras LlegoAlFinal -> vuelve a la primera coincidencia (offset 7)
            ctrl.siguiente()
            assertEquals(EstadoBusqueda.Encontrada(linea = 2L, offset = 7L), esperarEstadoFinal(ctrl))

            // Sin coincidencias -> NoEncontrada
            ctrl.buscar("inexistente", Charsets.UTF_8, ignorarMayusculasAscii = false)
            assertEquals(EstadoBusqueda.NoEncontrada, esperarEstadoFinal(ctrl))
        } finally {
            scope.cancel()
            dispatcher.close()
            executor.shutdownNow()
        }
    }

    // --- Criterio A3: Cancelación con fuente bloqueada -> Cancelada y <= 2 lecturas ---

    @Test
    fun `K-17b cancelar durante fuente bloqueada publica Cancelada y realiza maximo 2 lecturas`() = runBlocking {
        val executor = Executors.newSingleThreadExecutor()
        val dispatcher = executor.asCoroutineDispatcher()
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        val primeraLecturaIniciada = CountDownLatch(1)
        val liberarLectura = CountDownLatch(1)
        val lecturas = AtomicInteger(0)

        val fuenteBloqueante = object : FuenteBytes {
            override val tamano: Long = 10_000_000L
            override fun leer(desde: Long, destino: ByteArray, cantidad: Int): Int {
                if (lecturas.incrementAndGet() == 1) {
                    primeraLecturaIniciada.countDown()
                    liberarLectura.await(5, TimeUnit.SECONDS)
                }
                val n = minOf(cantidad, 1024)
                for (i in 0 until n) destino[i] = 'x'.code.toByte()
                return n
            }
        }

        try {
            val ctrl = ControladorBusqueda(
                alcance = scope,
                despachador = dispatcher,
                fuente = { fuenteBloqueante },
                indice = { null },
            )
            ctrl.buscar("OBJETIVO", Charsets.UTF_8, ignorarMayusculasAscii = false)
            assertTrue(primeraLecturaIniciada.await(5, TimeUnit.SECONDS))
            esperarHastaBuscando(ctrl)

            ctrl.cancelar()
            liberarLectura.countDown()

            assertEquals(EstadoBusqueda.Cancelada, esperarEstadoFinal(ctrl))
            assertTrue("Se esperaban <= 2 lecturas, hubo ${lecturas.get()}", lecturas.get() <= 2)
        } finally {
            liberarLectura.countDown()
            scope.cancel()
            dispatcher.close()
            executor.shutdownNow()
        }
    }

    // --- Criterio A4: Dos buscar() seguidos; solo se publica el resultado del segundo ---

    @Test
    fun `K-17b dos buscar seguidos publican unicamente el resultado de la segunda solicitud`() = runBlocking {
        val executor = Executors.newCachedThreadPool()
        val dispatcher = executor.asCoroutineDispatcher()
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        val primeraEnLectura = CountDownLatch(1)
        val liberarPrimera = CountDownLatch(1)
        val datos = "primero y segundo".toByteArray(Charsets.UTF_8)

        val fuenteControlada = object : FuenteBytes {
            override val tamano: Long = datos.size.toLong()
            val llamadas = AtomicInteger(0)

            override fun leer(desde: Long, destino: ByteArray, cantidad: Int): Int {
                if (llamadas.incrementAndGet() == 1) {
                    primeraEnLectura.countDown()
                    liberarPrimera.await(5, TimeUnit.SECONDS)
                }
                val n = minOf(cantidad, (tamano - desde).toInt())
                System.arraycopy(datos, desde.toInt(), destino, 0, n)
                return n
            }
        }

        try {
            val indice = IndiceLineas(FuenteMemoria(datos)).apply { construir() }
            val ctrl = ControladorBusqueda(
                alcance = scope,
                despachador = dispatcher,
                fuente = { fuenteControlada },
                indice = { indice },
            )

            ctrl.buscar("primero", Charsets.UTF_8, ignorarMayusculasAscii = false)
            assertTrue(primeraEnLectura.await(5, TimeUnit.SECONDS))

            ctrl.buscar("segundo", Charsets.UTF_8, ignorarMayusculasAscii = false)
            liberarPrimera.countDown()

            val estadoFinal = esperarEstadoFinal(ctrl)
            assertEquals(EstadoBusqueda.Encontrada(linea = 1L, offset = 10L), estadoFinal)
        } finally {
            liberarPrimera.countDown()
            scope.cancel()
            dispatcher.close()
            executor.shutdownNow()
        }
    }

    // --- Criterio A5: reiniciar() durante Buscando -> Inactiva y no publica nada después ---

    @Test
    fun `K-17b reiniciar durante Buscando deja Inactiva y descarta resultados posteriores`() = runBlocking {
        val executor = Executors.newSingleThreadExecutor()
        val dispatcher = executor.asCoroutineDispatcher()
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        val lecturaIniciada = CountDownLatch(1)
        val liberarLectura = CountDownLatch(1)
        val datos = "texto encontrado".toByteArray(Charsets.UTF_8)

        val fuenteBloqueada = object : FuenteBytes {
            override val tamano: Long = datos.size.toLong()
            override fun leer(desde: Long, destino: ByteArray, cantidad: Int): Int {
                lecturaIniciada.countDown()
                liberarLectura.await(5, TimeUnit.SECONDS)
                val n = minOf(cantidad, (tamano - desde).toInt())
                System.arraycopy(datos, desde.toInt(), destino, 0, n)
                return n
            }
        }

        try {
            val ctrl = ControladorBusqueda(
                alcance = scope,
                despachador = dispatcher,
                fuente = { fuenteBloqueada },
                indice = { null },
            )
            ctrl.buscar("encontrado", Charsets.UTF_8, ignorarMayusculasAscii = false)
            assertTrue(lecturaIniciada.await(5, TimeUnit.SECONDS))

            ctrl.reiniciar()
            assertEquals(EstadoBusqueda.Inactiva, ctrl.estado.value)

            liberarLectura.countDown()
            Thread.sleep(50)
            assertEquals(EstadoBusqueda.Inactiva, ctrl.estado.value)
        } finally {
            liberarLectura.countDown()
            scope.cancel()
            dispatcher.close()
            executor.shutdownNow()
        }
    }

    // --- Criterio A6: Excepción IOException, consulta vacía y fuente null ---

    @Test
    fun `K-17b valida errores de entrada y excepciones de lectura sin propagar`() = runBlocking {
        val executor = Executors.newSingleThreadExecutor()
        val dispatcher = executor.asCoroutineDispatcher()
        val scope = CoroutineScope(SupervisorJob() + dispatcher)

        val fuenteConError = object : FuenteBytes {
            override val tamano: Long = 100L
            override fun leer(desde: Long, destino: ByteArray, cantidad: Int): Int {
                throw IOException("Fallo simulado de disco")
            }
        }

        try {
            val ctrlSinArchivo = ControladorBusqueda(scope, dispatcher, fuente = { null }, indice = { null })
            ctrlSinArchivo.buscar("", Charsets.UTF_8, false)
            assertEquals(EstadoBusqueda.Error("Escribe un texto para buscar"), ctrlSinArchivo.estado.value)

            ctrlSinArchivo.buscar("hola", Charsets.UTF_8, false)
            assertEquals(EstadoBusqueda.Error("Abre un archivo primero"), ctrlSinArchivo.estado.value)

            val ctrlErrorIo = ControladorBusqueda(scope, dispatcher, fuente = { fuenteConError }, indice = { null })
            ctrlErrorIo.buscar("hola", Charsets.UTF_8, false)
            assertEquals(EstadoBusqueda.Error("No se pudo leer el archivo"), esperarEstadoFinal(ctrlErrorIo))
        } finally {
            scope.cancel()
            dispatcher.close()
            executor.shutdownNow()
        }
    }

    // --- Criterio A7: Corpus grande_utf8.txt (1 GB) con VISOR_CORPUS ---

    @Test
    fun `K-17b corpus grande_utf8 1GB encuentra linea 5000000 pasa a LlegoAlFinal y reinicia`() = runBlocking {
        val carpeta = ApoyoPruebas.directorioCorpus()
        assumeTrue("VISOR_CORPUS no está definida: prueba de 1 GB omitida", carpeta != null)
        val archivo = File(carpeta, "grande_utf8.txt")
        assumeTrue("No se encontró grande_utf8.txt en VISOR_CORPUS", archivo.isFile)

        val executor = Executors.newSingleThreadExecutor()
        val dispatcher = executor.asCoroutineDispatcher()
        val scope = CoroutineScope(SupervisorJob() + dispatcher)

        try {
            FuenteArchivo(archivo).use { fuente ->
                val indice = IndiceLineas(fuente).apply { construir() }
                val ctrl = ControladorBusqueda(
                    alcance = scope,
                    despachador = dispatcher,
                    fuente = { fuente },
                    indice = { indice },
                )

                val inicioNs = System.nanoTime()
                ctrl.buscar("L000005000000|", Charsets.UTF_8, ignorarMayusculasAscii = false)
                val res1 = esperarEstadoFinal(ctrl, timeoutMs = 30_000L)
                val tiempoMs = (System.nanoTime() - inicioNs) / 1_000_000.0

                assertTrue("Se esperaba Encontrada, fue $res1", res1 is EstadoBusqueda.Encontrada)
                assertEquals(5_000_000L, (res1 as EstadoBusqueda.Encontrada).linea)

                ctrl.siguiente()
                assertEquals(EstadoBusqueda.LlegoAlFinal, esperarEstadoFinal(ctrl, timeoutMs = 30_000L))

                ctrl.siguiente()
                val res3 = esperarEstadoFinal(ctrl, timeoutMs = 30_000L)
                assertTrue("Se esperaba Encontrada al volver al inicio, fue $res3", res3 is EstadoBusqueda.Encontrada)
                assertEquals(5_000_000L, (res3 as EstadoBusqueda.Encontrada).linea)

                println(String.format(Locale.ROOT, "[K-17b] Tiempo primera búsqueda L000005000000| en 1 GB: %.2f ms", tiempoMs))
            }
        } finally {
            scope.cancel()
            dispatcher.close()
            executor.shutdownNow()
        }
    }
}
