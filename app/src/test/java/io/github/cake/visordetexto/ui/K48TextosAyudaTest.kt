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
    fun K48_ayuda_temasNuevosDeTemasYRecientes() {
        val t = TextosAyuda.de(TemaAyuda.TEMAS_Y_FUENTES).detalle
        for (s in listOf("Sistema", "Café", "Claro", "Oscuro", "Negro", "Sans", "Serif", "Monoespaciada", "Atkinson Hyperlegible", "Braille Institute", "SIL OFL 1.1")) {
            assertTrue(s, t.contains(s))
        }
        assertTrue(t.contains("No hay una fuente comprobada como la mejor"))
        val r = TextosAyuda.de(TemaAyuda.RECIENTES).detalle
        for (s in listOf("nombre", "posición de lectura", "solo en el dispositivo", "Puedes quitar", "se borra")) assertTrue(s, r.contains(s))
    }

    @Test
    fun K48_ayuda_textosVerificadosContraElCodigo() {
        assertTrue(TextosAyuda.GUARDAR_PDF.detalle.contains("Las imágenes no se incluyen: en su lugar aparece una marca con su texto alternativo."))
        assertTrue(TextosAyuda.ORTOGRAFIA.detalle.contains("Si el corrector no marca nada, el panel indica cuántas palabras revisó; si marca errores, indica cuántos."))
        assertTrue(TextosAyuda.REPARAR.detalle.contains("el archivo se lee como UTF-8"))
        assertTrue(TextosAyuda.REPARAR.detalle.contains("bloques de caracteres plausibles"))
        assertTrue(TextosAyuda.PRIVACIDAD.detalle.contains("permiso de lectura persistente"))
        assertTrue(TextosAyuda.NARRADOR.detalle.contains("en un TXT las líneas de más de 4096 caracteres se leen cortadas"))
    }

    @Test
    fun K48_ayuda_mensajeGuardadoBasicoYDetallado() {
        assertEquals("Guardado como a.txt", TextosAyuda.mensajeGuardado("a.txt", "Aviso.", false, importante = false).texto)
        assertEquals("Guardado como a.txt", TextosAyuda.mensajeGuardado("a.txt", null, true).texto)
        assertEquals("Guardado como a.txt", TextosAyuda.mensajeGuardado("a.txt", "  ", true).texto)
        assertEquals("Guardado como a.txt. Aviso.", TextosAyuda.mensajeGuardado("a.txt", "Aviso.", true).texto)
    }
}