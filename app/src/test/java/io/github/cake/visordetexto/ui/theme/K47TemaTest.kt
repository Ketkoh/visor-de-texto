package io.github.cake.visordetexto.ui.theme

import io.github.cake.visordetexto.core.relacionContraste
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** K-47: modelo del tema (migración, nombres, esOscuro) y paletas. */
class K47TemaTest {

    @Test
    fun `K47_desdeTexto null y desconocido dan SISTEMA`() {
        assertEquals(Tema.SISTEMA, Tema.desdeTexto(null))
        assertEquals(Tema.SISTEMA, Tema.desdeTexto("xyz"))
        assertEquals(Tema.SISTEMA, Tema.desdeTexto("negro")) // distingue mayúsculas
    }

    @Test
    fun `K47_ida y vuelta de los cinco valores`() {
        assertEquals(5, Tema.entries.size)
        for (t in Tema.entries) assertEquals(t, Tema.desdeTexto(t.nombreGuardado))
    }

    @Test
    fun `K47_nombres visibles`() {
        assertEquals(listOf("Sistema", "Café", "Claro", "Oscuro", "Negro"), Tema.entries.map { it.nombreVisible })
    }

    @Test
    fun `K47_migracion desde modo_tema antiguo`() {
        assertEquals(Tema.SISTEMA, Tema.desdeModoTemaAntiguo("SISTEMA"))
        assertEquals(Tema.CAFE, Tema.desdeModoTemaAntiguo("CLARO"))
        assertEquals(Tema.OSCURO, Tema.desdeModoTemaAntiguo("OSCURO"))
        assertEquals(Tema.SISTEMA, Tema.desdeModoTemaAntiguo("raro"))
        assertEquals(Tema.SISTEMA, Tema.desdeModoTemaAntiguo(null))
    }

    @Test
    fun `K47_esOscuro por tema`() {
        for (sistema in listOf(false, true)) {
            assertFalse(esOscuro(Tema.CAFE, sistema))
            assertFalse(esOscuro(Tema.CLARO, sistema))
            assertTrue(esOscuro(Tema.OSCURO, sistema))
            assertTrue(esOscuro(Tema.NEGRO, sistema))
            assertEquals(sistema, esOscuro(Tema.SISTEMA, sistema))
        }
    }

    @Test
    fun `K47_CAFE y OSCURO conservan los valores ARGB de K-35`() {
        assertEquals(0xFFF6EFE6.toInt(), paletaDe(Tema.CAFE, false).FONDO)
        assertEquals(0xFF2B1D14.toInt(), paletaDe(Tema.CAFE, false).TEXTO)
        assertEquals(0xFF8A5A2B.toInt(), paletaDe(Tema.CAFE, false).ACENTO)
        assertEquals(0xFF1B1411.toInt(), paletaDe(Tema.OSCURO, false).FONDO)
        assertEquals(0xFFEDE0D0.toInt(), paletaDe(Tema.OSCURO, false).TEXTO)
        assertEquals(0xFFC8925B.toInt(), paletaDe(Tema.OSCURO, false).ACENTO)
        assertEquals(PaletaCafe, paletaDe(Tema.SISTEMA, false))
        assertEquals(PaletaOscura, paletaDe(Tema.SISTEMA, true))
    }

    @Test
    fun `K47_NEGRO tiene fondo negro puro y texto no blanco puro`() {
        assertEquals(0xFF000000.toInt(), PaletaNegro.FONDO)
        assertTrue(PaletaNegro.TEXTO != 0xFFFFFFFF.toInt())
    }

    private fun exige(minimo: Double, nombre: String, a: Int, b: Int) {
        val r = relacionContraste(a, b)
        assertTrue("K47 $nombre: $r < $minimo", r >= minimo)
    }

    @Test
    fun `K47_contraste de las cuatro paletas`() {
        val paletas = mapOf("cafe" to PaletaCafe, "claro" to PaletaClaro, "oscuro" to PaletaOscura, "negro" to PaletaNegro)
        for ((n, p) in paletas) {
            exige(4.5, "$n texto/fondo", p.TEXTO, p.FONDO)
            exige(4.5, "$n texto/superficie", p.TEXTO, p.SUPERFICIE)
            exige(4.5, "$n texto/superficie2", p.TEXTO, p.SUPERFICIE2)
            exige(4.5, "$n textoSec/fondo", p.TEXTO_SEC, p.FONDO)
            exige(3.0, "$n acento/fondo", p.ACENTO, p.FONDO)
            exige(4.5, "$n sobreAcento/acento", p.SOBRE_ACENTO, p.ACENTO)
            exige(4.5, "$n error/fondo", p.ERROR, p.FONDO)
        }
    }
}