package io.github.cake.visordetexto.core.ortografia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class K25OrtografiaTest {

    private val emoji = String(Character.toChars(0x1F600))

    /** Reconstruye el texto usando los desplazamientos; los huecos deben ser solo espacios. */
    private fun reconstruir(texto: String, trozos: List<Trozo>): String {
        val sb = StringBuilder()
        var pos = 0
        for (t in trozos) {
            val hueco = texto.substring(pos, t.inicio)
            assertTrue("hueco no blanco: '$hueco'", hueco.isBlank())
            sb.append(hueco).append(t.texto)
            pos = t.inicio + t.texto.length
        }
        val cola = texto.substring(pos)
        assertTrue(cola.isBlank())
        sb.append(cola)
        return sb.toString()
    }

    private fun err(i: Int, f: Int, p: String, s: List<String> = emptyList()) = ErrorOrtografico(i, f, p, s)

    @Test
    fun K25_trocear_textoVacio_listaVacia() {
        assertTrue(trocear("").isEmpty())
    }

    @Test
    fun K25_trocear_textoCorto_unTrozo() {
        val t = trocear("Hola mundo")
        assertEquals(listOf(Trozo(0, "Hola mundo")), t)
    }

    @Test
    fun K25_trocear_reconstruyeTextoYRespetaMaximo() {
        val texto = (1..400).joinToString(" ") { "palabra$it" } + ". Fin? Otra! Y\nmas"
        val trozos = trocear(texto, 100)
        assertTrue(trozos.size > 1)
        assertEquals(texto, reconstruir(texto, trozos))
        assertTrue(trozos.all { it.texto.length <= 100 })
    }

    @Test
    fun K25_trocear_noCortaPalabrasNormales() {
        val palabras = (1..300).map { "pal" + "a".repeat(it % 9) + "bra" }
        val texto = palabras.joinToString(" ")
        val trozos = trocear(texto, 50)
        val unidas = trozos.flatMap { it.texto.split(" ").filter { s -> s.isNotEmpty() } }
        assertEquals(palabras, unidas)
    }

    @Test
    fun K25_trocear_prefiereLimiteDeOracion() {
        val texto = "Primera oracion aqui. Segunda oracion un poco mas larga que cabe"
        val trozos = trocear(texto, 30)
        assertEquals("Primera oracion aqui. ", trozos[0].texto)
    }

    @Test
    fun K25_trocear_saltoDeLineaEsLimite() {
        val texto = "linea uno\nlinea dos sigue y sigue"
        val trozos = trocear(texto, 20)
        assertEquals("linea uno\n", trozos[0].texto)
    }

    @Test
    fun K25_trocear_palabraGigante_corteDuroSinExcepcion() {
        val texto = "a".repeat(2500)
        val trozos = trocear(texto, 1000)
        assertEquals(listOf(1000, 1000, 500), trozos.map { it.texto.length })
        assertEquals(texto, reconstruir(texto, trozos))
    }

    @Test
    fun K25_trocear_palabraGiganteTrasPalabraCorta_cortaEnEspacio() {
        val texto = "hola " + "b".repeat(30)
        val trozos = trocear(texto, 20)
        assertEquals("hola ", trozos[0].texto)
        assertEquals(texto, reconstruir(texto, trozos))
    }

    @Test
    fun K25_trocear_soloEspacios_seOmiten() {
        assertTrue(trocear("     ", 3).isEmpty())
    }

    @Test
    fun K25_trocear_trozoDeEspaciosOmitido_desplazamientosSiguenCorrectos() {
        val texto = "ab" + " ".repeat(10) + "cd"
        val trozos = trocear(texto, 4)
        assertEquals(texto, reconstruir(texto, trozos))
        trozos.forEach { assertEquals(it.texto, texto.substring(it.inicio, it.inicio + it.texto.length)) }
        assertTrue(trozos.none { it.texto.isBlank() })
    }

    @Test
    fun K25_trocear_acentosYEmojis_desplazamientosExactos() {
        val texto = "Camión árbol $emoji niño. ".repeat(40) + "Última frase con $emoji final"
        val trozos = trocear(texto, 37)
        assertEquals(texto, reconstruir(texto, trozos))
        trozos.forEach {
            assertEquals(it.texto, texto.substring(it.inicio, it.inicio + it.texto.length))
            assertTrue(it.texto.length <= 37)
        }
    }

    @Test
    fun K25_trocear_corteDuro_noPartePareSustituto() {
        val texto = emoji.repeat(30)
        val trozos = trocear(texto, 5)
        assertEquals(texto, reconstruir(texto, trozos))
        for (t in trozos) {
            assertFalse(Character.isLowSurrogate(t.texto.first()))
            assertFalse(Character.isHighSurrogate(t.texto.last()))
            assertTrue(t.texto.length <= 5)
        }
    }

    @Test
    fun K25_debeIgnorarse_casosVerdaderos() {
        listOf("abc123", "user@mail.com", "http://x.y", "www.ejemplo.com", "ONU", "a", "---", "a/b", "foo_bar", "")
            .forEach { assertTrue(it, debeIgnorarse(it)) }
    }

    @Test
    fun K25_debeIgnorarse_casosFalsos() {
        listOf("caza", "Árbol", "ESPECTACULAR", "Txto").forEach { assertFalse(it, debeIgnorarse(it)) }
    }

    @Test
    fun K25_combinarErrores_desplazamientosAbsolutosConTresTrozos() {
        val r = combinarErrores(
            listOf(
                Trozo(0, "hola txto") to listOf(err(5, 9, "txto")),
                Trozo(100, "otro herror aqui") to listOf(err(5, 11, "herror")),
                Trozo(300, "fin kasa") to listOf(err(4, 8, "kasa")),
            ),
        )
        assertEquals(listOf(5 to 9, 105 to 111, 304 to 308), r.map { it.inicio to it.fin })
    }

    @Test
    fun K25_combinarErrores_descartaInvalidosIgnorablesYSolapados() {
        val trozo = Trozo(10, "abcdefghij")
        val r = combinarErrores(
            listOf(
                trozo to listOf(
                    err(-1, 3, "xxx"),
                    err(2, 2, "vacio"),
                    err(5, 3, "reves"),
                    err(8, 20, "fuera"),
                    err(0, 3, "ONU"),
                    err(0, 3, "ab12"),
                    err(1, 5, "bcde"),
                    err(3, 7, "solapa"),
                    err(5, 9, "fghi"),
                ),
            ),
        )
        assertEquals(listOf("bcde", "fghi"), r.map { it.palabra })
        assertEquals(listOf(11, 15), r.map { it.inicio })
    }

    @Test
    fun K25_combinarErrores_ordenaPorInicio() {
        val r = combinarErrores(
            listOf(
                Trozo(50, "zzzz yyyy") to listOf(err(0, 4, "zzzz")),
                Trozo(0, "aaaa bbbb") to listOf(err(5, 9, "bbbb"), err(0, 4, "aaaa")),
            ),
        )
        assertEquals(listOf(0, 5, 50), r.map { it.inicio })
    }

    @Test
    fun K25_combinarErrores_topeDe500() {
        val texto = "ab ".repeat(600)
        val errores = (0 until 600).map { err(it * 3, it * 3 + 2, "ab") }
        val r = combinarErrores(listOf(Trozo(0, texto) to errores))
        assertEquals(MAX_ERRORES, r.size)
        assertEquals(500, r.size)
    }

    @Test
    fun K25_combinarErrores_sugerenciasMax5SinDuplicadosNiLaPalabra() {
        val s = listOf("texto", "txto", "texto", "tixto", "tuxto", "taxto", "toxto", "texxto", "")
        val r = combinarErrores(listOf(Trozo(0, "un txto") to listOf(err(3, 7, "txto", s))))
        assertEquals(listOf("texto", "tixto", "tuxto", "taxto", "toxto"), r[0].sugerencias)
    }

    @Test
    fun K25_aplicarSugerencia_reemplazaYDesplazaSiguientes() {
        val texto = "un txto y un herror"
        val errores = listOf(err(3, 7, "txto"), err(13, 19, "herror"))
        val r = assertNotNull2(aplicarSugerencia(texto, errores, 0, "texto largo"))
        assertEquals("un texto largo y un herror", r.texto)
        assertEquals(1, r.errores.size)
        assertEquals(13 + 7, r.errores[0].inicio)
        assertEquals("herror", r.texto.substring(r.errores[0].inicio, r.errores[0].fin))
    }

    @Test
    fun K25_aplicarSugerencia_sugerenciaMasCorta_desplazaNegativo() {
        val texto = "un txto y un herror"
        val errores = listOf(err(3, 7, "txto"), err(13, 19, "herror"))
        val r = assertNotNull2(aplicarSugerencia(texto, errores, 0, "t"))
        assertEquals("un t y un herror", r.texto)
        assertEquals("herror", r.texto.substring(r.errores[0].inicio, r.errores[0].fin))
    }

    @Test
    fun K25_aplicarSugerencia_errorAnteriorNoSeMueve() {
        val texto = "txto y herror"
        val errores = listOf(err(0, 4, "txto"), err(7, 13, "herror"))
        val r = assertNotNull2(aplicarSugerencia(texto, errores, 1, "error"))
        assertEquals("txto y error", r.texto)
        assertEquals(listOf(err(0, 4, "txto")), r.errores)
    }

    @Test
    fun K25_aplicarSugerencia_textoCambiado_null() {
        val errores = listOf(err(3, 7, "txto"))
        assertNull(aplicarSugerencia("un XXXX ya", errores, 0, "texto"))
    }

    @Test
    fun K25_aplicarSugerencia_indiceInvalido_null() {
        val errores = listOf(err(3, 7, "txto"))
        assertNull(aplicarSugerencia("un txto", errores, 1, "texto"))
        assertNull(aplicarSugerencia("un txto", errores, -1, "texto"))
    }

    @Test
    fun K25_aplicarSugerencia_rangoFueraDelTexto_null() {
        assertNull(aplicarSugerencia("un", listOf(err(3, 7, "txto")), 0, "texto"))
    }

    @Test
    fun K25_ignorarError_quitaSoloEse() {
        val errores = listOf(err(0, 2, "aa"), err(3, 5, "bb"), err(6, 8, "cc"))
        assertEquals(listOf(errores[0], errores[2]), ignorarError(errores, 1))
        assertNull(ignorarError(errores, 9))
        assertNull(ignorarError(errores, -1))
    }

    @Test
    fun K25_alcanzoTope_conMenosYConMasDe500() {
        val texto = "ab ".repeat(600)
        val todos = (0 until 600).map { err(it * 3, it * 3 + 2, "ab") }
        assertFalse(alcanzoTope(listOf(Trozo(0, texto) to todos.take(499))))
        assertTrue(alcanzoTope(listOf(Trozo(0, texto) to todos)))
        assertFalse(alcanzoTope(emptyList()))
    }

    private fun assertNotNull2(r: Reemplazo?): Reemplazo {
        assertNotNull(r)
        return r!!
    }
}
