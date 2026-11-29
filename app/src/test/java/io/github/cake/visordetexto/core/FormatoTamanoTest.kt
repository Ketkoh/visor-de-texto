package io.github.cake.visordetexto.core

import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

/** Pruebas de K-15 (RF-20) para [formatearTamano]. */
class FormatoTamanoTest {

    // --- Casos obligatorios del encargo ---

    @Test fun K15_cero_bytes() = assertEquals("0 B", formatearTamano(0L))

    @Test fun K15_1023_bytes_sigue_en_bytes() = assertEquals("1023 B", formatearTamano(1023L))

    @Test fun K15_1024_es_un_KiB() = assertEquals("1,0 KiB", formatearTamano(1024L))

    @Test fun K15_1536_es_uno_coma_cinco_KiB() = assertEquals("1,5 KiB", formatearTamano(1536L))

    @Test fun K15_1048575_asciende_a_MiB_por_redondeo() = assertEquals("1,0 MiB", formatearTamano(1_048_575L))

    @Test fun K15_1048576_es_un_MiB() = assertEquals("1,0 MiB", formatearTamano(1_048_576L))

    @Test fun K15_1073741824_es_un_GiB() = assertEquals("1,0 GiB", formatearTamano(1_073_741_824L))

    // --- Redondeo half-up ---

    @Test fun K15_half_up_en_empate_exacto_1280_da_1_3_y_no_1_2() {
        // 1280 / 1024 = 1,25 exacto: half-up -> 1,3 (half-even daría 1,2).
        assertEquals("1,3 KiB", formatearTamano(1280L))
    }

    @Test fun K15_half_up_en_empates_exactos_2304_y_1792() {
        assertEquals("2,3 KiB", formatearTamano(2304L)) // 2,25
        assertEquals("1,8 KiB", formatearTamano(1792L)) // 1,75
    }

    @Test fun K15_redondeo_alrededor_de_un_decimo_en_KiB() {
        assertEquals("1,0 KiB", formatearTamano(1075L)) // 1,0498
        assertEquals("1,1 KiB", formatearTamano(1076L)) // 1,0508
        assertEquals("1,0 KiB", formatearTamano(1025L)) // 1,0009
    }

    // --- Ascenso de unidad por redondeo a 1024,0 ---

    @Test fun K15_ascenso_KiB_a_MiB_en_el_umbral_del_redondeo() {
        // 1023,95 KiB redondea a 1024,0 -> "1,0 MiB"; 1023,94 KiB queda en "1023,9 KiB".
        assertEquals("1,0 MiB", formatearTamano(1023L * 1024L + 973L)) // 1023,950...
        assertEquals("1023,9 KiB", formatearTamano(1023L * 1024L + 972L)) // 1023,949...
    }

    @Test fun K15_ascenso_MiB_a_GiB_y_GiB_a_TiB() {
        assertEquals("1,0 GiB", formatearTamano(1_073_741_823L))
        assertEquals("1,0 TiB", formatearTamano(1_099_511_627_775L))
        assertEquals("1,0 TiB", formatearTamano(1_099_511_627_776L))
    }

    // --- Valores típicos, límites y errores ---

    @Test fun K15_valores_tipicos() {
        assertEquals("10,0 KiB", formatearTamano(10_240L))
        assertEquals("1,5 MiB", formatearTamano(1_572_864L))
        assertEquals("2,5 GiB", formatearTamano(2_684_354_560L))
        assertEquals("1023,0 KiB", formatearTamano(1023L * 1024L))
    }

    @Test fun K15_TiB_es_la_unidad_maxima_y_Long_MAX_no_desborda() {
        assertEquals("1024,0 TiB", formatearTamano(1L shl 50))
        assertEquals("8388608,0 TiB", formatearTamano(Long.MAX_VALUE))
    }

    @Test fun K15_negativo_lanza_IllegalArgumentException() {
        for (valor in longArrayOf(-1L, Long.MIN_VALUE)) {
            try {
                formatearTamano(valor)
                fail("Debía lanzar IllegalArgumentException para $valor")
            } catch (e: IllegalArgumentException) {
                // esperado
            }
        }
    }
}