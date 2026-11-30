package io.github.cake.visordetexto.ui.theme

import io.github.cake.visordetexto.core.relacionContraste
import org.junit.Assert.assertTrue
import org.junit.Test

/** K-35 / A2: relaciones de contraste mínimas de ambas paletas, con relacionContraste de K-18. */
class PaletaContrasteTest {

    private fun exige(minimo: Double, nombre: String, a: Int, b: Int) {
        val r = relacionContraste(a, b)
        assertTrue("K-35 $nombre: $r < $minimo", r >= minimo)
    }

    @Test
    fun `K-35 paleta oscura cumple los contrastes`() = with(PaletaOscura) {
        exige(7.0, "oscuro texto/fondo", TEXTO, FONDO)
        exige(7.0, "oscuro texto/superficie", TEXTO, SUPERFICIE)
        exige(7.0, "oscuro texto/superficie2", TEXTO, SUPERFICIE2)
        exige(4.5, "oscuro textoSec/fondo", TEXTO_SEC, FONDO)
        exige(4.5, "oscuro textoSec/superficie", TEXTO_SEC, SUPERFICIE)
        exige(4.5, "oscuro textoSec/superficie2", TEXTO_SEC, SUPERFICIE2)
        exige(4.5, "oscuro acento/fondo", ACENTO, FONDO)
        exige(4.5, "oscuro acento/superficie", ACENTO, SUPERFICIE)
        exige(4.5, "oscuro sobreAcento/acento", SOBRE_ACENTO, ACENTO)
        exige(4.5, "oscuro error/fondo", ERROR, FONDO)
    }

    @Test
    fun `K-35 paleta clara cumple los contrastes`() = with(PaletaClara) {
        exige(7.0, "claro texto/fondo", TEXTO, FONDO)
        exige(7.0, "claro texto/superficie", TEXTO, SUPERFICIE)
        exige(7.0, "claro texto/superficie2", TEXTO, SUPERFICIE2)
        exige(4.5, "claro textoSec/fondo", TEXTO_SEC, FONDO)
        exige(4.5, "claro textoSec/superficie", TEXTO_SEC, SUPERFICIE)
        exige(4.5, "claro textoSec/superficie2", TEXTO_SEC, SUPERFICIE2)
        exige(4.5, "claro acento/fondo", ACENTO, FONDO)
        exige(4.5, "claro acento/superficie", ACENTO, SUPERFICIE)
        exige(4.5, "claro sobreAcento/acento", SOBRE_ACENTO, ACENTO)
        exige(4.5, "claro error/fondo", ERROR, FONDO)
    }
}