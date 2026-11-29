package io.github.cake.visordetexto.core

import org.junit.Assert.assertEquals
import org.junit.Test

/** Pruebas de K-15 (RF-20) para [contarSaltos]. */
class ConteoSaltosTest {

    /** Cada char del texto es un byte (ISO-8859-1), así que "\r" y "\n" son exactamente 0D y 0A. */
    private fun contar(texto: String): ConteoSaltos = contarSaltos(texto.toByteArray(Charsets.ISO_8859_1))

    // --- Casos obligatorios del encargo ---

    @Test fun K15_muestra_vacia_da_todo_en_cero() {
        assertEquals(ConteoSaltos(lf = 0, crlf = 0, cr = 0), contarSaltos(ByteArray(0)))
    }

    @Test fun K15_mixto_a_CRLF_b_LF_c_CR_d() {
        assertEquals(ConteoSaltos(lf = 1, crlf = 1, cr = 1), contar("a\r\nb\nc\rd"))
    }

    @Test fun K15_CR_CR_LF_es_un_CR_y_un_CRLF() {
        assertEquals(ConteoSaltos(lf = 0, crlf = 1, cr = 1), contar("\r\r\n"))
    }

    // --- Casos adicionales ---

    @Test fun K15_sin_saltos() {
        assertEquals(ConteoSaltos(0, 0, 0), contar("abc def"))
    }

    @Test fun K15_solo_LF() {
        assertEquals(ConteoSaltos(lf = 3, crlf = 0, cr = 0), contar("\n\na\n"))
    }

    @Test fun K15_solo_CRLF_no_cuenta_CR_ni_LF() {
        assertEquals(ConteoSaltos(lf = 0, crlf = 2, cr = 0), contar("a\r\nb\r\n"))
    }

    @Test fun K15_solo_CR() {
        assertEquals(ConteoSaltos(lf = 0, crlf = 0, cr = 3), contar("a\rb\r\rc"))
    }

    @Test fun K15_LF_seguido_de_CR_no_es_CRLF() {
        assertEquals(ConteoSaltos(lf = 1, crlf = 0, cr = 1), contar("a\n\rb"))
    }

    @Test fun K15_CR_al_final_de_la_muestra_cuenta_como_CR_limite_conocido() {
        // Si en el archivo completo seguía un "\n", aquí no se puede saber: se cuenta CR.
        assertEquals(ConteoSaltos(lf = 0, crlf = 0, cr = 1), contar("abc\r"))
    }

    @Test fun K15_CRLF_completo_al_final_cuenta_como_CRLF() {
        assertEquals(ConteoSaltos(lf = 0, crlf = 1, cr = 0), contar("abc\r\n"))
    }

    @Test fun K15_LF_despues_de_CRLF_y_CRLF_consecutivos() {
        assertEquals(ConteoSaltos(lf = 1, crlf = 2, cr = 0), contar("\r\n\r\n\n"))
    }

    @Test fun K15_bytes_altos_UTF8_no_se_confunden_con_saltos() {
        // "é\n" en UTF-8 = C3 A9 0A: los bytes negativos no deben afectar al conteo.
        val bytes = "é\r\né\n".toByteArray(Charsets.UTF_8)
        assertEquals(ConteoSaltos(lf = 1, crlf = 1, cr = 0), contarSaltos(bytes))
    }

    @Test fun K15_muestra_grande_de_64_KiB_con_CRLF() {
        val bytes = ByteArray(64 * 1024) { i -> if (i % 2 == 0) 0x0D.toByte() else 0x0A.toByte() }
        assertEquals(ConteoSaltos(lf = 0, crlf = 32 * 1024, cr = 0), contarSaltos(bytes))
    }

    @Test fun K15_utf16le_cuenta_bytes_y_no_reconoce_CRLF_limite_conocido() {
        // "a\r\n" en UTF-16LE = 61 00 0D 00 0A 00: 0D y 0A no son contiguos (hay un 00 entre ambos).
        val bytes = byteArrayOf(0x61, 0x00, 0x0D, 0x00, 0x0A, 0x00)
        assertEquals(ConteoSaltos(lf = 1, crlf = 0, cr = 1), contarSaltos(bytes))
    }
}