package io.github.cake.visordetexto.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

class ModoTemaTest {

    @Test
    fun `K-35 desdeTexto con null da SISTEMA`() {
        assertEquals(ModoTema.SISTEMA, ModoTema.desdeTexto(null))
    }

    @Test
    fun `K-35 desdeTexto con OSCURO da OSCURO`() {
        assertEquals(ModoTema.OSCURO, ModoTema.desdeTexto("OSCURO"))
    }

    @Test
    fun `K-35 desdeTexto con texto desconocido da SISTEMA`() {
        assertEquals(ModoTema.SISTEMA, ModoTema.desdeTexto("xyz"))
        assertEquals(ModoTema.SISTEMA, ModoTema.desdeTexto(""))
        assertEquals(ModoTema.SISTEMA, ModoTema.desdeTexto("oscuro")) // distingue mayúsculas: no es un valor guardado
    }

    @Test
    fun `K-35 ida y vuelta con nombreGuardado para los tres valores`() {
        for (modo in ModoTema.entries) {
            assertEquals(modo, ModoTema.desdeTexto(modo.nombreGuardado))
        }
        assertEquals(3, ModoTema.entries.size)
    }
}