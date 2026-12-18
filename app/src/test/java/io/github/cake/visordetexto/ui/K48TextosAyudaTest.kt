package io.github.cake.visordetexto.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class K48TextosAyudaTest {

    private val garantia = Regex("""\bsegur[oa]s?\b""", RegexOption.IGNORE_CASE)

    @Test
    fun K48_ayuda_todosLosTemasTienenTextos() {
        assertEquals(TemaAyuda.values().toList(), TextosAyuda.todos.keys.toList())
        for (tema in TemaAyuda.values()) {
            val a = TextosAyuda.de(tema)
            assertTrue("$tema titulo", a.titulo.isNotBlank())
            assertTrue("$tema corto", a.corto.isNotBlank())
            assertTrue("$tema detalle", a.detalle.isNotBlank())
        }
    }

    @Test
    fun K48_ayuda_ningunTextoPrometeSeguridad() {
        for ((tema, a) in TextosAyuda.todos) {
            for (texto in listOf(a.titulo, a.corto, a.detalle)) {
                assertFalse("$tema: $texto", garantia.containsMatchIn(texto))
                assertFalse("$tema exclamacion", texto.contains('!') || texto.contains('¡'))
            }
        }
    }

    @Test
    fun K48_ayuda_detalleTieneEntre3y8Oraciones() {
        for ((tema, a) in TextosAyuda.todos) {
            val oraciones = a.detalle.split(Regex("""(?<=[.?])\s+""")).filter { it.isNotBlank() }.size
            assertTrue("$tema: $oraciones", oraciones in 3..8)
        }
    }

    @Test
    fun K48_ayuda_cortoEsUnaFrase() {
        for ((tema, a) in TextosAyuda.todos) {
            assertTrue("$tema", a.corto.endsWith("."))
            assertEquals("$tema", 1, a.corto.count { it == '.' })
        }
        assertEquals(
            "Busca señales comunes de engaño en el archivo, sin abrir enlaces ni ejecutar nada.",
            TextosAyuda.ANALISIS.corto,
        )
    }

    @Test
    fun K48_ayuda_detallesIncluyenSusLimitesConocidos() {
        assertTrue(TextosAyuda.ANALISIS.detalle.contains("reducción de riesgo"))
        assertTrue(TextosAyuda.ANALISIS.detalle.contains("color de fondo"))
        assertTrue(TextosAyuda.METADATOS.detalle.contains("comentarios"))
        assertTrue(TextosAyuda.EDITAR_COPIA.detalle.contains("UTF-8"))
        assertTrue(TextosAyuda.GUARDAR_PDF.detalle.contains("No reproduce fielmente"))
        assertTrue(TextosAyuda.PRIVACIDAD.detalle.contains("Internet"))
        assertTrue(TextosAyuda.PRIVACIDAD.detalle.contains("selector"))
    }

    @Test
    fun K48_ayuda_mensajeGuardadoBasicoYDetallado() {
        assertEquals("Guardado como a.txt", TextosAyuda.mensajeGuardado("a.txt", "Aviso.", false))
        assertEquals("Guardado como a.txt", TextosAyuda.mensajeGuardado("a.txt", null, true))
        assertEquals("Guardado como a.txt", TextosAyuda.mensajeGuardado("a.txt", "  ", true))
        assertEquals("Guardado como a.txt. Aviso.", TextosAyuda.mensajeGuardado("a.txt", "Aviso.", true))
    }
}