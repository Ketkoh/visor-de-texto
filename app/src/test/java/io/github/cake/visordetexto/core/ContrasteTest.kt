package io.github.cake.visordetexto.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContrasteTest {

    // Literales ARGB escritos aquí a propósito, independientes de ColoresLectura.
    private val negro = 0xFF000000.toInt()
    private val blanco = 0xFFFFFFFF.toInt()
    private val gris767676 = 0xFF767676.toInt()
    private val gris777777 = 0xFF777777.toInt()

    @Test
    fun `K-18 negro sobre blanco es 21`() {
        assertEquals(21.0, relacionContraste(negro, blanco), 0.01)
    }

    @Test
    fun `K-18 el orden de los argumentos no cambia el resultado`() {
        assertEquals(relacionContraste(negro, blanco), relacionContraste(blanco, negro), 0.0)
        assertEquals(relacionContraste(gris767676, blanco), relacionContraste(blanco, gris767676), 0.0)
    }

    @Test
    fun `K-18 mismo color es 1`() {
        for (c in listOf(negro, blanco, gris767676, 0xFF123456.toInt(), 0xFFFF0000.toInt())) {
            assertEquals(1.0, relacionContraste(c, c), 0.0)
        }
    }

    @Test
    fun `K-18 gris 767676 sobre blanco es aproximadamente 4 punto 54`() {
        assertEquals(4.54, relacionContraste(gris767676, blanco), 0.01)
    }

    @Test
    fun `K-18 gris 777777 sobre blanco queda bajo 4 punto 5`() {
        assertTrue(relacionContraste(gris777777, blanco) < 4.5)
    }

    @Test
    fun `K-18 el alfa se ignora`() {
        assertEquals(relacionContraste(0xFF000000.toInt(), blanco), relacionContraste(0x00000000, blanco), 0.0)
        assertEquals(relacionContraste(negro, 0xFFFFFFFF.toInt()), relacionContraste(negro, 0x80FFFFFF.toInt()), 0.0)
    }

    @Test
    fun `K-18 alto contraste claro usa negro puro sobre blanco puro`() {
        val p = coloresAltoContraste(temaOscuro = false)
        assertEquals(negro, p.texto)
        assertEquals(blanco, p.fondo)
    }

    @Test
    fun `K-18 alto contraste oscuro usa blanco puro sobre negro puro`() {
        val p = coloresAltoContraste(temaOscuro = true)
        assertEquals(blanco, p.texto)
        assertEquals(negro, p.fondo)
    }

    @Test
    fun `K-18 alto contraste da al menos 7 en tema claro y oscuro`() {
        for (oscuro in listOf(false, true)) {
            val p = coloresAltoContraste(oscuro)
            val relacion = relacionContraste(p.texto, p.fondo)
            assertTrue("temaOscuro=$oscuro relacion=$relacion", relacion >= 7.0)
        }
    }
}