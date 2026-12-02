package io.github.cake.visordetexto.core.documento

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class EscritorMarkdownTest {

    @Test
    fun K03_md_encabezado() {
        assertEquals("### Título\n\n", escribirMd(doc(Encabezado(3, listOf(t("Título"))))))
    }

    @Test
    fun K03_md_parrafoConEstilos() {
        val d = doc(
            Parrafo(
                listOf(
                    Tramo("a", negrita = true),
                    t(" "),
                    Tramo("b", cursiva = true),
                    t(" "),
                    Tramo("c", negrita = true, cursiva = true),
                    t(" "),
                    Tramo("d", monoespaciado = true),
                    t(" "),
                    Tramo("e", enlace = "https://x.org/a b"),
                ),
            ),
        )
        assertEquals("**a** *b* ***c*** `d` [e](https://x.org/a%20b)\n\n", escribirMd(d))
    }

    @Test
    fun K03_md_lista() {
        val d = doc(Lista(false, listOf(elemento("uno"), elemento("dos"))))
        assertEquals("- uno\n- dos\n\n", escribirMd(d))
        val o = doc(Lista(true, listOf(elemento("uno"), elemento("dos"))))
        assertEquals("1. uno\n2. dos\n\n", escribirMd(o))
    }

    @Test
    fun K03_md_tablaConEncabezado() {
        val d = doc(
            Tabla(
                listOf(
                    listOf(Celda(listOf(t("A"))), Celda(listOf(t("B")))),
                    listOf(Celda(listOf(t("1"))), Celda(listOf(t("2")))),
                ),
                true,
            ),
        )
        assertEquals("| A | B |\n| --- | --- |\n| 1 | 2 |\n\n", escribirMd(d))
    }

    @Test
    fun K03_md_tablaSinEncabezadoAgregaCabeceraVacia() {
        val d = doc(Tabla(listOf(listOf(Celda(listOf(t("1"))), Celda(listOf(t("2"))))), false))
        assertEquals("|  |  |\n| --- | --- |\n| 1 | 2 |\n\n", escribirMd(d))
    }

    @Test
    fun K03_md_bloqueCodigo() {
        assertEquals("```kotlin\nval x = 1\n```\n\n", escribirMd(doc(BloqueCodigo("val x = 1", "kotlin"))))
        assertEquals("```\na\n```\n\n", escribirMd(doc(BloqueCodigo("a"))))
    }

    @Test
    fun K03_md_imagen() {
        assertEquals("*[Imagen: Gráfico]*\n\n", escribirMd(doc(Imagen("Gráfico"))))
        assertEquals("*[Imagen]*\n\n", escribirMd(doc(Imagen(null))))
    }

    @Test
    fun K03_md_separador() {
        assertEquals("---\n\n", escribirMd(doc(Separador)))
    }

    @Test
    fun K03_md_escapaCaracteresEspeciales() {
        assertEquals(
            "\\* \\_ \\# \\[ \\] \\< \\> \\` \\\\\n\n",
            escribirMd(doc(parrafo("* _ # [ ] < > ` \\"))),
        )
    }

    @Test
    fun K03_md_escapaBarraSoloEnTablas() {
        val d = doc(Tabla(listOf(listOf(Celda(listOf(t("a|b"))))), true))
        assertTrue(escribirMd(d).startsWith("| a\\|b |\n"))
        assertEquals("a|b\n\n", escribirMd(doc(parrafo("a|b"))))
    }

    @Test
    fun K03_md_vallaMasLargaQueLaRachaDelCodigo() {
        val d = doc(BloqueCodigo("antes\n```\ndentro\n```\ndespués"))
        assertEquals("````\nantes\n```\ndentro\n```\ndespués\n````\n\n", escribirMd(d))
    }

    @Test
    fun K03_md_codigoEnLineaConAcentosGraves() {
        val d = doc(Parrafo(listOf(Tramo("a`b", monoespaciado = true))))
        assertEquals("``a`b``\n\n", escribirMd(d))
    }

    @Test
    fun K03_md_normalizaSaltosDeLinea_A7() {
        val s = escribirMd(doc(Parrafo(listOf(t("a\r\nb\rc"))), BloqueCodigo("x\r\ny")))
        assertFalse(s.contains('\r'))
        assertEquals("a\nb\nc\n\n```\nx\ny\n```\n\n", s)
    }

    @Test
    fun K03_md_noCierraLaSalida_A8() {
        val s = SalidaQueRegistraCierre()
        EscritorMarkdown().escribir(documentoReferencia(), s)
        assertFalse(s.cerrada)
        assertTrue(s.size() > 0)
    }

    @Test
    fun K03_md_salidaDeReferenciaCoincideByteAByte_A5_A11() {
        val esperado = EscritorMarkdownTest::class.java.getResourceAsStream("/k03/referencia.md")
            ?.use { it.readBytes() }
        assertNotNull("falta el fixture k03/referencia.md", esperado)
        val s = ByteArrayOutputStream()
        EscritorMarkdown().escribir(documentoReferencia(), s)
        val obtenido = s.toByteArray()
        assertArrayEquals(esperado, obtenido)
        // A11: UTF-8 sin BOM y solo \n.
        assertFalse(obtenido.size >= 3 && obtenido[0] == 0xEF.toByte() && obtenido[1] == 0xBB.toByte())
        assertFalse(obtenido.contains(0x0D.toByte()))
    }

    @Test
    fun K03_md_formatoEsMd() {
        assertEquals(FormatoDocumento.MD, EscritorMarkdown().formato)
    }
}
