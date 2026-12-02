package io.github.cake.visordetexto.core.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaginadorPdfTest {

    private fun total(r: List<IntRange>) = r.sumOf { it.count() }

    @Test
    fun K45_paginar_todoCabeEnUnaPagina() {
        assertEquals(listOf(0..4), paginarPdf(List(5) { 10f }, 100f))
    }

    @Test
    fun K45_paginar_corteExactoEnElBorde() {
        // 5 líneas de 10 en 50: caben exactas; la sexta pasa a la página siguiente.
        assertEquals(listOf(0..4), paginarPdf(List(5) { 10f }, 50f))
        assertEquals(listOf(0..4, 5..5), paginarPdf(List(6) { 10f }, 50f))
    }

    @Test
    fun K45_paginar_lineaMasAltaQueLaPaginaVaSola() {
        val r = paginarPdf(listOf(10f, 200f, 10f), 100f)
        assertEquals(listOf(0..0, 1..1, 2..2), r)
    }

    @Test
    fun K45_paginar_listaVaciaDevuelveVacio() {
        assertTrue(paginarPdf(emptyList(), 100f).isEmpty())
    }

    @Test
    fun K45_paginar_inicioOcupadoReduceLaPrimeraPagina() {
        assertEquals(listOf(0..1, 2..5), paginarPdf(List(6) { 10f }, 50f, inicioOcupado = 30f).let {
            // 30 usado + 2 líneas = 50; las 4 restantes caben en página nueva.
            it
        })
    }

    @Test
    fun K45_paginar_inicioOcupadoSinEspacioEmpiezaPaginaNueva() {
        val r = paginarPdf(listOf(10f, 10f), 50f, inicioOcupado = 45f)
        assertEquals(listOf(IntRange.EMPTY, 0..1), r)
        assertTrue(r[0].isEmpty())
    }

    @Test
    fun K45_paginar_altoUtilCeroONegativoUnaLineaPorPagina() {
        assertEquals(listOf(0..0, 1..1, 2..2), paginarPdf(listOf(5f, 5f, 5f), 0f))
        assertEquals(listOf(0..0, 1..1), paginarPdf(listOf(5f, 5f), -10f))
    }

    @Test
    fun K45_paginar_alturasNaNInfinitasYNegativasCuentanCero() {
        val altos = listOf(Float.NaN, Float.POSITIVE_INFINITY, -5f, 0f, 10f)
        assertEquals(listOf(0..4), paginarPdf(altos, 10f))
    }

    @Test
    fun K45_paginar_altoUtilNaNSeTrataComoCero() {
        assertEquals(listOf(0..0, 1..1), paginarPdf(listOf(5f, 5f), Float.NaN))
        assertEquals(listOf(0..0), paginarPdf(listOf(5f), 100f, Float.NaN))
    }

    @Test
    fun K45_paginar_alturasCeroNoGeneranPaginas() {
        assertEquals(listOf(0..2), paginarPdf(listOf(0f, 0f, 0f), 0f))
    }

    @Test
    fun K45_paginar_diezMilLineasEsLineal() {
        val ini = System.nanoTime()
        val r = paginarPdf(List(10_000) { 12f }, 100f)
        val ms = (System.nanoTime() - ini) / 1_000_000
        assertEquals(10_000, total(r))
        assertEquals(1250, r.size) // 8 líneas por página (96 de 100)
        assertTrue("tardó $ms ms", ms < 2000)
    }

    @Test
    fun K45_paginar_rangosContiguosSinHuecos() {
        val altos = List(137) { (it % 7 + 1).toFloat() }
        val r = paginarPdf(altos, 40f)
        var esperado = 0
        for (rango in r) {
            assertEquals(esperado, rango.first)
            esperado = rango.last + 1
        }
        assertEquals(altos.size, esperado)
    }

    @Test
    fun K45_aviso_noPrometeFidelidad() {
        val a = AVISO_FIDELIDAD_PDF.lowercase()
        assertTrue(a.isNotBlank())
        assertFalse(a.contains("garantiza"))
        assertFalse(a.contains("idéntico"))
        assertFalse(a.contains("exacto"))
        assertTrue(a.contains("no reproduce fielmente"))
    }

    @Test
    fun K45_opciones_valoresPorDefectoA4() {
        val o = OpcionesPdf()
        assertEquals(595, o.anchoPt)
        assertEquals(842, o.altoPt)
        assertEquals(56, o.margenPt)
        assertEquals(500, o.maxPaginas)
    }
}
