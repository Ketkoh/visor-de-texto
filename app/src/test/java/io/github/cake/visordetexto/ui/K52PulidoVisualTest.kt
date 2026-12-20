package io.github.cake.visordetexto.ui

import io.github.cake.visordetexto.core.documento.FormatoDocumento
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** K-52: ayuda compacta con límites destacados, glifos, acción "Abrir" e ícono de la app. */
class K52PulidoVisualTest {

    private val garantia = Regex("""\bsegur[oa]s?\b""", RegexOption.IGNORE_CASE)

    @Test
    fun K52_cadaTemaTieneLimitesCortosYDeUnaFrase() {
        for ((tema, a) in TextosAyuda.todos) {
            assertTrue("$tema sin límites", a.limites.isNotEmpty())
            assertTrue("$tema: demasiados límites", a.limites.size <= 4)
            for (l in a.limites) {
                assertTrue("$tema: '$l' no termina en punto", l.endsWith("."))
                assertTrue("$tema: '$l' es largo (${l.length})", l.length <= 140)
                assertFalse("$tema: '$l' promete seguridad", garantia.containsMatchIn(l))
            }
        }
    }

    @Test
    fun K52_limitesYaNoSeRepitenEnElDetalle() {
        // Cada límite se muestra una sola vez: en el recuadro, no también escondido en el párrafo.
        for ((tema, a) in TextosAyuda.todos) {
            for (l in a.limites) assertFalse("$tema repite '$l'", a.detalle.contains(l))
        }
    }

    @Test
    fun K52_completoUneDetalleYLimitesEnOrden() {
        val a = TextosAyuda.ANALISIS
        assertTrue(a.completo.startsWith(a.detalle))
        assertTrue(a.completo.endsWith(a.limites.last()))
    }

    @Test
    fun K52_limitesClaveDeAnalisisSeVenDestacados() {
        val l = TextosAyuda.ANALISIS.limites.joinToString(" ")
        assertTrue(l.contains("no significa que el archivo esté libre de peligros"))
        assertTrue(l.contains("color de fondo"))
        assertTrue(TextosAyuda.GUARDAR_PDF.limites.any { it.contains("No reproduce fielmente") })
        assertTrue(TextosAyuda.NARRADOR.limites.any { it.contains("PDF") })
    }

    @Test
    fun K52_frasesQueSeConservaronAlCompactar() {
        assertTrue(TextosAyuda.REPARAR.completo.contains("no infalible"))
        assertTrue(TextosAyuda.VISTA_PAGINA_HTML.completo.contains("como la diseñó su autor"))
    }

    @Test
    fun K52_formatosDelInicioCubrenCadaFormatoReconocido() {
        val nombres = mapOf(FormatoDocumento.MD to "Markdown")
        for (f in FormatoDocumento.values()) {
            val n = nombres[f] ?: f.name
            assertTrue("Falta $n", TEXTO_FORMATOS.contains(n))
        }
        // Sin nombres comerciales que hagan pensar en .doc/.xls/.ppt (no se abren).
        for (n in listOf("Word", "Excel", "PowerPoint")) assertFalse(n, TEXTO_FORMATOS.contains(n))
    }

    @Test
    fun K52_abrirSoloTrasUnGuardadoCorrectoSinAvisos() {
        assertTrue(ofreceAbrirGuardado("Guardado como a.txt", null, hayDestino = true))
        assertFalse(ofreceAbrirGuardado("Guardado como a.txt", null, hayDestino = false))
        // Con aviso, manda "Ver" (el usuario debe poder leerlo).
        assertFalse(ofreceAbrirGuardado("Guardado como a.txt (con avisos)", "Guardado como a.txt. Aviso.", hayDestino = true))
        assertFalse(ofreceAbrirGuardado("No se pudo guardar la copia: sin espacio", null, hayDestino = true))
        assertFalse(ofreceAbrirGuardado("Reparación deshecha", null, hayDestino = true))
        // Modo detallado: el aviso ya va completo en el texto, nada queda escondido, así que se ofrece "Abrir".
        val detallado = TextosAyuda.mensajeGuardado("a.txt", "Se unificaron los saltos de línea.", detallado = true)
        assertTrue(detallado.texto.contains("saltos de línea"))
        assertTrue(ofreceAbrirGuardado(detallado.texto, detallado.detalle, hayDestino = true))
        // Modo básico con aviso importante: manda "Ver".
        val basico = TextosAyuda.mensajeGuardado("a.txt", "Se unificaron los saltos de línea.", detallado = false)
        assertFalse(ofreceAbrirGuardado(basico.texto, basico.detalle, hayDestino = true))
    }

    @Test
    fun K52_inicioSinLeyendaYConFormatos() {
        val strings = File("src/main/res/values/strings.xml").readText(Charsets.UTF_8)
        assertFalse(strings.contains("vacio_lema"))
    }

    @Test
    fun K52_iconoVectorialConCapaMonocromaYSinPlantilla() {
        val res = File("src/main/res")
        val webp = res.walkTopDown().filter { it.name.startsWith("ic_launcher") && it.extension == "webp" }.toList()
        assertTrue("Quedan íconos de plantilla: $webp", webp.isEmpty())
        for (n in listOf("ic_launcher.xml", "ic_launcher_round.xml")) {
            val adaptativo = File(res, "mipmap-anydpi-v26/$n").readText(Charsets.UTF_8)
            assertTrue(adaptativo.contains("@drawable/ic_launcher_monochrome"))
            assertTrue("Falta el ícono para Android 7: $n", File(res, "mipmap-anydpi/$n").isFile)
        }
        val frente = File(res, "drawable/ic_launcher_foreground.xml").readText(Charsets.UTF_8)
        assertTrue(frente.contains("android:scaleX=\"0.89\""))
    }
}
