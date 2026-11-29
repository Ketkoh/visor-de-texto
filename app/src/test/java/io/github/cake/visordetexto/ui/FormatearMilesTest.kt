package io.github.cake.visordetexto.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatearMilesTest {

    @Test
    fun `K-17b formatearMiles formatea numeros con punto sin Locale`() {
        assertEquals("0", formatearMiles(0L))
        assertEquals("999", formatearMiles(999L))
        assertEquals("1.000", formatearMiles(1_000L))
        assertEquals("5.000.000", formatearMiles(5_000_000L))
        assertEquals("10.000.000", formatearMiles(10_000_000L))
        assertEquals("-1.000", formatearMiles(-1_000L))
        assertEquals("-9.223.372.036.854.775.808", formatearMiles(Long.MIN_VALUE))
    }
}
