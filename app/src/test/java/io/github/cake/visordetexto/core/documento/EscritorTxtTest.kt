package io.github.cake.visordetexto.core.documento

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EscritorTxtTest {

    @Test
    fun K03_txt_encabezado() {
        assertEquals("Título\n\n", escribirTxt(doc(Encabezado(2, listOf(t("Título"))))))
    }

    @Test
    fun K03_txt_parrafo() {
        assertEquals("Hola mundo\n\n", escribirTxt(doc(Parrafo(listOf(t("Hola "), Tramo("mundo", negrita = true))))))
    }

    @Test
    fun K03_txt_listaConVinetas() {
        val d = doc(Lista(false, listOf(elemento("uno"), elemento("dos"))))
        assertEquals("- uno\n- dos\n\n", escribirTxt(d))
    }

    @Test
    fun K03_txt_listaOrdenadaYAnidada() {
        val d = doc(
            Lista(
                true,
                listOf(
                    ElementoLista(listOf(parrafo("uno"), Lista(false, listOf(elemento("x"), elemento("y"))))),
                    elemento("dos"),
                ),
            ),
        )
        assertEquals("1. uno\n  - x\n  - y\n2. dos\n\n", escribirTxt(d))
    }

    @Test
    fun K03_txt_tablaConTabuladores() {
        val d = doc(
            Tabla(
                listOf(
                    listOf(Celda(listOf(t("A"))), Celda(listOf(t("B")))),
                    listOf(Celda(listOf(t("1"))), Celda(listOf(t("2")))),
                ),
                true,
            ),
        )
        assertEquals("A\tB\n1\t2\n\n", escribirTxt(d))
    }

    @Test
    fun K03_txt_codigoTalCual() {
        assertEquals("a *b*\n  c\n\n", escribirTxt(doc(BloqueCodigo("a *b*\n  c", "kotlin"))))
    }

    @Test
    fun K03_txt_imagen() {
        assertEquals("[Imagen: Gráfico]\n\n", escribirTxt(doc(Imagen("Gráfico"))))
        assertEquals("[Imagen]\n\n", escribirTxt(doc(Imagen(null))))
    }

    @Test
    fun K03_txt_separador() {
        assertEquals("----\n\n", escribirTxt(doc(Separador)))
    }

    @Test
    fun K03_txt_normalizaSaltosDeLinea_A7() {
        val d = doc(Parrafo(listOf(t("a\r\nb\rc"))), BloqueCodigo("x\r\ny"))
        val s = escribirTxt(d)
        assertFalse(s.contains('\r'))
        assertEquals("a\nb\nc\n\nx\ny\n\n", s)
    }

    @Test
    fun K03_txt_sinBomYEnUtf8() {
        val s = SalidaQueRegistraCierre()
        EscritorTxt().escribir(doc(parrafo("ñ")), s)
        val b = s.toByteArray()
        assertEquals(listOf(0xC3, 0xB1, 0x0A, 0x0A), b.map { it.toInt() and 0xFF })
    }

    @Test
    fun K03_txt_noCierraLaSalida_A8() {
        val s = SalidaQueRegistraCierre()
        EscritorTxt().escribir(documentoReferencia(), s)
        assertFalse(s.cerrada)
        assertTrue(s.size() > 0)
    }

    @Test
    fun K03_txt_documentoVacioNoEscribeNada() {
        assertEquals("", escribirTxt(doc()))
    }

    @Test
    fun K03_txt_formatoEsTxt() {
        assertEquals(FormatoDocumento.TXT, EscritorTxt().formato)
    }
}
