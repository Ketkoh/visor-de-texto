package io.github.cake.visordetexto.core.documento

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class K48ArchivoCodigoTest {

    @Test
    fun K48_codigo_extensionesDeCodigoSinImportarMayusculas() {
        val extensiones = "py js mjs ts tsx jsx kt kts java c h cpp hpp cc cs go rs rb php swift sh bash bat cmd ps1 sql css scss yaml yml toml ini gradle properties lua r m dart vue".split(" ")
        assertEquals(39, extensiones.size)
        for (e in extensiones) {
            assertTrue(e, esArchivoDeCodigo("archivo.$e", null))
            assertTrue(e, esArchivoDeCodigo("ARCHIVO.${e.uppercase()}", FormatoDocumento.TXT))
        }
    }

    @Test
    fun K48_codigo_jsonYXmlPorFormatoAunSinNombre() {
        assertTrue(esArchivoDeCodigo(null, FormatoDocumento.JSON))
        assertTrue(esArchivoDeCodigo("datos.txt", FormatoDocumento.XML))
    }

    @Test
    fun K48_codigo_textoPlanoYDocumentosNoSonCodigo() {
        assertFalse(esArchivoDeCodigo("a.txt", FormatoDocumento.TXT))
        assertFalse(esArchivoDeCodigo("a.md", FormatoDocumento.MD))
        assertFalse(esArchivoDeCodigo("a.html", FormatoDocumento.HTML))
        assertFalse(esArchivoDeCodigo("a.csv", FormatoDocumento.CSV))
        assertFalse(esArchivoDeCodigo("LEEME", null))
        assertFalse(esArchivoDeCodigo(null, null))
        assertFalse(esArchivoDeCodigo("Makefile", FormatoDocumento.TXT))
        assertFalse(esArchivoDeCodigo("py", null))
        assertFalse(esArchivoDeCodigo("carpeta.py/LEEME", null))
    }

    @Test
    fun K48_codigo_anchoNumeroLinea() {
        assertEquals(2, anchoNumeroLinea(0))
        assertEquals(2, anchoNumeroLinea(1))
        assertEquals(2, anchoNumeroLinea(99))
        assertEquals(3, anchoNumeroLinea(100))
        assertEquals(3, anchoNumeroLinea(999))
        assertEquals(4, anchoNumeroLinea(1000))
        assertEquals(7, anchoNumeroLinea(1_234_567))
        assertEquals(2, anchoNumeroLinea(-5))
        assertEquals(19, anchoNumeroLinea(Long.MAX_VALUE))
    }
}