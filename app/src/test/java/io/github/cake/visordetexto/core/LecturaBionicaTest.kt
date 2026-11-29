package io.github.cake.visordetexto.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LecturaBionicaTest {

    // U+1D49C (letra matematica A en cursiva): 2 unidades UTF-16 (un par sustituto). Se escribe con
    // escapes para que el archivo no dependa de su codificacion.
    private val letraDoble = "\uD835\uDC9C"

    // "n con tilde" como un solo caracter (NFC), escrito con escape por la misma razon.
    private val enie = "\u00F1"

    // ---- Casos obligatorios del encargo ----

    @Test
    fun `K-18 Hola mundo`() {
        assertEquals(listOf(0..1, 5..7), rangosNegrita("Hola mundo"))
    }

    @Test
    fun `K-18 una letra`() {
        assertEquals(listOf(0..0), rangosNegrita("a"))
    }

    @Test
    fun `K-18 cadena vacia`() {
        assertEquals(emptyList<IntRange>(), rangosNegrita(""))
    }

    @Test
    fun `K-18 anos con enie`() {
        assertEquals(listOf(0..1), rangosNegrita("a${enie}os"))
    }

    @Test
    fun `K-18 guion separa palabras`() {
        assertEquals(listOf(0..0, 3..3), rangosNegrita("ab-cd"))
    }

    @Test
    fun `K-18 a mas letra de dos chars se extiende para no dividir el par`() {
        assertEquals(listOf(0..2), rangosNegrita("a$letraDoble"))
    }

    // ---- Casos adicionales ----

    @Test
    fun `K-18 los digitos cuentan como parte de la palabra`() {
        assertEquals(listOf(0..2), rangosNegrita("abc123"))
    }

    @Test
    fun `K-18 espacios multiples y extremos`() {
        // "doble" ocupa 2..6 (L=5, resalta 3) y "espacio" 10..16 (L=7, resalta 4).
        assertEquals(listOf(2..4, 10..13), rangosNegrita("  doble   espacio  "))
    }

    @Test
    fun `K-18 apostrofo separa palabras`() {
        assertEquals(listOf(0..0, 3..3), rangosNegrita("it's"))
    }

    @Test
    fun `K-18 solo signos no produce rangos`() {
        assertEquals(emptyList<IntRange>(), rangosNegrita("!!! ???"))
    }

    @Test
    fun `K-18 tabulacion separa palabras`() {
        assertEquals(listOf(0..0, 2..2), rangosNegrita("a\tb"))
    }

    @Test
    fun `K-18 palabra acentuada de cinco caracteres`() {
        assertEquals(listOf(0..2), rangosNegrita("${enie}and\u00FA"))
    }

    @Test
    fun `K-18 par sustituto en medio de la palabra se extiende`() {
        // a b [par] c => L=5, resalta 3: el corte cae dentro del par y se extiende hasta 0..3.
        assertEquals(listOf(0..3), rangosNegrita("ab${letraDoble}c"))
    }

    @Test
    fun `K-18 par sustituto despues del corte no se toca`() {
        // a b c [par] => L=5, resalta 3 (abc): el corte cae justo antes del par.
        assertEquals(listOf(0..2), rangosNegrita("abc$letraDoble"))
    }

    @Test
    fun `K-18 dos letras dobles seguidas`() {
        // L=4, resalta 2: el corte cae entre las dos letras, no dentro de un par.
        assertEquals(listOf(0..1), rangosNegrita("$letraDoble$letraDoble"))
    }

    @Test
    fun `K-18 una sola letra doble se resalta completa`() {
        assertEquals(listOf(0..1), rangosNegrita(letraDoble))
    }

    @Test
    fun `K-18 sustituto suelto no es letra y separa palabras`() {
        assertEquals(emptyList<IntRange>(), rangosNegrita("\uD835"))
        assertEquals(listOf(0..0, 2..2), rangosNegrita("a\uD835b"))
    }

    @Test
    fun `K-18 fila de ejemplo con el prefijo de numeracion`() {
        // "L000005000000" tiene 13 caracteres (resalta 7) y "texto" 5 (resalta 3).
        assertEquals(listOf(0..6, 14..16), rangosNegrita("L000005000000|texto"))
    }

    @Test
    fun `K-18 invariantes de los rangos`() {
        val muestras = listOf(
            "Hola mundo", "a", "", "a${enie}os", "ab-cd", "a$letraDoble", "ab${letraDoble}c",
            "abc$letraDoble", "$letraDoble$letraDoble", letraDoble, "\uD835", "a\uD835b",
            "x$letraDoble$letraDoble${letraDoble}y z", "  !! ab12 -- cd34ef ",
        )
        for (s in muestras) {
            var finPrevio = -1
            for (r in rangosNegrita(s)) {
                assertFalse("rango vacio en '$s'", r.isEmpty())
                assertTrue("rango fuera de limites en '$s'", r.first >= 0 && r.last < s.length)
                assertTrue("rangos desordenados o solapados en '$s'", r.first > finPrevio)
                assertFalse("termina partiendo un par en '$s'", Character.isHighSurrogate(s[r.last]))
                assertFalse("empieza en mitad de un par en '$s'", Character.isLowSurrogate(s[r.first]))
                finPrevio = r.last
            }
        }
    }

    // ---- Limite de caracteres (limiteBionica) ----

    @Test
    fun `K-18 el limite por defecto es 5000`() {
        assertEquals(5_000, MAX_CARACTERES_BIONICA)
    }

    @Test
    fun `K-18 linea corta o igual al limite no se recorta`() {
        assertEquals(3, limiteBionica("abc"))
        assertEquals(4, limiteBionica("abcd", maximo = 4))
        assertEquals(0, limiteBionica(""))
    }

    @Test
    fun `K-18 linea larga se recorta al limite`() {
        assertEquals(4, limiteBionica("abcdefg", maximo = 4))
        assertEquals(5_000, limiteBionica("a".repeat(6_000)))
    }

    @Test
    fun `K-18 limite que cae dentro de un par se extiende una posicion`() {
        // a b c [par] d: con maximo 4 el corte cae entre las dos mitades del par.
        assertEquals(5, limiteBionica("abc${letraDoble}d", maximo = 4))
        assertEquals(3, limiteBionica("abc${letraDoble}d", maximo = 3))
        assertEquals(5, limiteBionica("abc${letraDoble}d", maximo = 5))
    }

    @Test
    fun `K-18 par justo en el limite de 5000 no queda incompleto`() {
        val linea = "a".repeat(4_999) + letraDoble + "zzz"
        val fin = limiteBionica(linea)
        assertEquals(5_001, fin)
        assertFalse(Character.isHighSurrogate(linea[fin - 1]))
    }

    @Test
    fun `K-18 limite cero o negativo no toma nada`() {
        assertEquals(0, limiteBionica("abc", maximo = 0))
        assertEquals(0, limiteBionica("abc", maximo = -7))
    }

    @Test
    fun `K-18 solo se resalta dentro del prefijo limitado`() {
        val linea = "ab ".repeat(3_000) // 9.000 caracteres
        val fin = limiteBionica(linea)
        val rangos = rangosNegrita(linea.substring(0, fin))
        assertTrue(rangos.isNotEmpty())
        assertTrue(rangos.all { it.last < MAX_CARACTERES_BIONICA })
    }
}