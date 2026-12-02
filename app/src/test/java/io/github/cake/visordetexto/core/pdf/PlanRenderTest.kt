package io.github.cake.visordetexto.core.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanRenderTest {

    @Test fun K13_tamanoBitmap_verticalA4() {
        val (w, h) = tamanoBitmap(595, 842, 1000)
        assertEquals(1000, w)
        assertEquals(1415, h)
    }

    @Test fun K13_tamanoBitmap_horizontal() {
        assertEquals(1000 to 500, tamanoBitmap(800, 400, 1000))
    }

    @Test fun K13_tamanoBitmap_cuadrada() {
        assertEquals(300 to 300, tamanoBitmap(100, 100, 300))
    }

    @Test fun K13_tamanoBitmap_topeDeLadoVertical() {
        val (w, h) = tamanoBitmap(100, 400, 1000, maxLadoPx = 2000, maxBytes = Long.MAX_VALUE / 8)
        assertEquals(2000, h)
        assertEquals(500, w)
    }

    @Test fun K13_tamanoBitmap_topeDeLadoHorizontal() {
        val (w, h) = tamanoBitmap(400, 100, 8000, maxLadoPx = 4096, maxBytes = Long.MAX_VALUE / 8)
        assertEquals(4096, w)
        assertEquals(1024, h)
    }

    @Test fun K13_tamanoBitmap_topeDeBytes() {
        val maxBytes = 1_000_000L
        val (w, h) = tamanoBitmap(100, 100, 3000, maxLadoPx = 10_000, maxBytes = maxBytes)
        assertTrue(w.toLong() * h * 4 <= maxBytes)
        assertTrue(w.toLong() * h * 4 > maxBytes * 9 / 10)
        assertEquals(w, h)
    }

    @Test fun K13_tamanoBitmap_topePorDefectoNoSuperaTreintaYDosMb() {
        val (w, h) = tamanoBitmap(595, 842, 4096)
        assertTrue(w.toLong() * h * 4 <= 32L * 1024 * 1024)
        assertTrue(maxOf(w, h) <= 4096)
    }

    @Test fun K13_tamanoBitmap_anchoCeroDaMinimoUnoPorUno() {
        assertEquals(1 to 1, tamanoBitmap(100, 100, 0))
    }

    @Test fun K13_tamanoBitmap_anchoNegativoDaMinimoUnoPorUno() {
        assertEquals(1 to 1, tamanoBitmap(100, 100, -50))
        assertEquals(1 to 1, tamanoBitmap(1, 1, Int.MIN_VALUE))
    }

    @Test fun K13_tamanoBitmap_paginaDeUnPunto() {
        assertEquals(500 to 500, tamanoBitmap(1, 1, 500))
        assertEquals(1 to 1, tamanoBitmap(1, 1, 1))
    }

    @Test fun K13_tamanoBitmap_paginaMuyAlargadaNuncaBajaDeUno() {
        val (w, h) = tamanoBitmap(1, 10_000, 10)
        assertTrue(w >= 1 && h >= 1)
        assertTrue(h <= 4096)
    }

    @Test fun K13_tamanoBitmap_medidasDePaginaInvalidasSeTratanComoUno() {
        assertEquals(10 to 10, tamanoBitmap(0, -5, 10))
    }

    @Test fun K13_cacheLru_desalojaElMenosUsado() {
        val c = CacheLru<Int, String>(2)
        c.poner(1, "a"); c.poner(2, "b"); c.poner(3, "c")
        assertNull(c.obtener(1))
        assertEquals("b", c.obtener(2))
        assertEquals("c", c.obtener(3))
    }

    @Test fun K13_cacheLru_obtenerRefrescaUso() {
        val c = CacheLru<Int, String>(2)
        c.poner(1, "a"); c.poner(2, "b")
        c.obtener(1)
        c.poner(3, "c")
        assertEquals("a", c.obtener(1))
        assertNull(c.obtener(2))
    }

    @Test fun K13_cacheLru_alDesalojarUnaVezPorElemento() {
        val c = CacheLru<Int, String>(2)
        val vistos = mutableListOf<String>()
        c.alDesalojar = { vistos.add(it) }
        c.poner(1, "a"); c.poner(2, "b"); c.poner(3, "c"); c.poner(4, "d")
        assertEquals(listOf("a", "b"), vistos)
        c.limpiar()
        assertEquals(listOf("a", "b", "c", "d"), vistos)
        c.limpiar()
        assertEquals(4, vistos.size)
    }

    @Test fun K13_cacheLru_respetaCapacidad() {
        val c = CacheLru<Int, Int>(6)
        for (i in 0 until 100) c.poner(i, i)
        assertEquals(6, c.tamano)
        assertNull(c.obtener(93))
        assertEquals(94, c.obtener(94))
    }

    @Test fun K13_cacheLru_reemplazarClaveDesalojaValorPrevioUnaVez() {
        val c = CacheLru<Int, String>(3)
        val vistos = mutableListOf<String>()
        c.alDesalojar = { vistos.add(it) }
        c.poner(1, "a")
        c.poner(1, "A")
        assertEquals(listOf("a"), vistos)
        c.poner(1, c.obtener(1)!!)
        assertEquals(listOf("a"), vistos)
        assertEquals(1, c.tamano)
    }

    @Test fun K13_cacheLru_capacidadMinimaEsUno() {
        val c = CacheLru<Int, Int>(0)
        c.poner(1, 1); c.poner(2, 2)
        assertEquals(1, c.tamano)
        assertEquals(2, c.obtener(2))
    }
}
