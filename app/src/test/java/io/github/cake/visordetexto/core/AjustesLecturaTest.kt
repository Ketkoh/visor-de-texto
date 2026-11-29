package io.github.cake.visordetexto.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AjustesLecturaTest {

    private fun tam(valor: Int): Int = AjustesLectura(tamanoFuente = valor).normalizado().tamanoFuente

    private fun inter(valor: Float): Float = AjustesLectura(interlineado = valor).normalizado().interlineado

    @Test
    fun `K-18 valores por defecto`() {
        val a = AjustesLectura()
        assertEquals(16, a.tamanoFuente)
        assertEquals(1.0f, a.interlineado, 0f)
        assertFalse(a.altoContraste)
        assertFalse(a.lecturaBionica)
    }

    @Test
    fun `K-18 tamano valido no cambia`() {
        for (v in 12..32 step 2) assertEquals(v, tam(v))
    }

    @Test
    fun `K-18 tamano fuera de rango se limita al minimo o al maximo`() {
        assertEquals(12, tam(11))
        assertEquals(12, tam(0))
        assertEquals(12, tam(-100))
        assertEquals(12, tam(Int.MIN_VALUE))
        assertEquals(32, tam(33))
        assertEquals(32, tam(1000))
        assertEquals(32, tam(Int.MAX_VALUE))
    }

    @Test
    fun `K-18 tamano empates redondean hacia arriba`() {
        assertEquals(14, tam(13))
        assertEquals(16, tam(15))
        assertEquals(18, tam(17))
        assertEquals(32, tam(31))
    }

    @Test
    fun `K-18 tamano siempre queda en la rejilla y es idempotente`() {
        for (v in -50..80) {
            val r = tam(v)
            assertTrue("tamano $v -> $r", r in 12..32 && r % 2 == 0)
            assertEquals(r, tam(r))
        }
    }

    @Test
    fun `K-18 interlineado valido no cambia`() {
        for (v in listOf(1.0f, 1.25f, 1.5f, 1.75f, 2.0f)) assertEquals(v, inter(v), 0f)
    }

    @Test
    fun `K-18 interlineado fuera de rango se limita al minimo o al maximo`() {
        assertEquals(1.0f, inter(0.5f), 0f)
        assertEquals(1.0f, inter(-3f), 0f)
        assertEquals(2.0f, inter(2.5f), 0f)
        assertEquals(2.0f, inter(1000f), 0f)
    }

    @Test
    fun `K-18 interlineado se ajusta al paso mas cercano`() {
        assertEquals(1.0f, inter(1.1f), 0f)
        assertEquals(1.25f, inter(1.2f), 0f)
        assertEquals(1.25f, inter(1.374f), 0f)
        assertEquals(1.5f, inter(1.376f), 0f)
    }

    @Test
    fun `K-18 interlineado empates redondean hacia arriba`() {
        assertEquals(1.25f, inter(1.125f), 0f)
        assertEquals(1.5f, inter(1.375f), 0f)
        assertEquals(1.75f, inter(1.625f), 0f)
        assertEquals(2.0f, inter(1.875f), 0f)
    }

    @Test
    fun `K-18 interlineado no finito usa el valor por defecto`() {
        assertEquals(1.0f, inter(Float.NaN), 0f)
        assertEquals(1.0f, inter(Float.POSITIVE_INFINITY), 0f)
        assertEquals(1.0f, inter(Float.NEGATIVE_INFINITY), 0f)
    }

    @Test
    fun `K-18 interlineado siempre queda en la rejilla`() {
        var v = -1f
        while (v < 4f) {
            val r = inter(v)
            val pasos = (r - 1.0f) / 0.25f
            assertTrue("interlineado $v -> $r", r in 1.0f..2.0f && pasos == Math.rint(pasos.toDouble()).toFloat())
            v += 0.0173f
        }
    }

    @Test
    fun `K-18 normalizado conserva los booleanos`() {
        val n = AjustesLectura(tamanoFuente = 99, interlineado = 9f, altoContraste = true, lecturaBionica = true).normalizado()
        assertEquals(AjustesLectura(32, 2.0f, altoContraste = true, lecturaBionica = true), n)
    }

    @Test
    fun `K-18 normalizado es idempotente`() {
        val una = AjustesLectura(tamanoFuente = 13, interlineado = 1.625f, altoContraste = true).normalizado()
        assertEquals(una, una.normalizado())
    }
}