package io.github.cake.visordetexto.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** K-51: datos y lógica pura de la pantalla "Acerca de". El directorio de assets se lee desde el repositorio. */
class K51AcercaDeTest {

    private val directorio = File("src/main/assets/$CARPETA_LICENCIAS")

    @Test
    fun K51_cadaLicenciaApuntaAUnAssetExistenteYNoVacio() {
        assertTrue("No existe ${directorio.absolutePath}", directorio.isDirectory)
        assetsDeLicencias().forEach { nombre ->
            val f = File(directorio, nombre)
            assertTrue("Falta el asset $nombre", f.isFile)
            assertTrue("El asset $nombre está vacío", f.readText(Charsets.UTF_8).isNotBlank())
        }
    }

    @Test
    fun K51_losCuatroAssetsEsperadosEstanListados() {
        assertEquals(
            setOf("AGPL-3.0.txt", "OFL-AtkinsonHyperlegible.txt", "commonmark-BSD-2-Clause.txt", "Apache-2.0.txt"),
            assetsDeLicencias().toSet(),
        )
        assertEquals(4, assetsDeLicencias().size)
    }

    @Test
    fun K51_componentesTercerosSonTresYSinAssetsRepetidos() {
        assertEquals(3, COMPONENTES_TERCEROS.size)
        assertEquals(3, COMPONENTES_TERCEROS.map { it.asset }.toSet().size)
        assertTrue(COMPONENTES_TERCEROS.all { it.nombre.isNotBlank() && it.licencia.isNotBlank() })
    }

    @Test
    fun K51_textosDeLasLicenciasSonLosCompletos() {
        fun leer(n: String) = File(directorio, n).readText(Charsets.UTF_8)
        assertTrue(leer("Apache-2.0.txt").contains("Apache License"))
        assertTrue(leer("Apache-2.0.txt").contains("END OF TERMS AND CONDITIONS"))
        assertTrue(leer("commonmark-BSD-2-Clause.txt").contains("Copyright (c) 2015, Atlassian Pty Ltd"))
        assertTrue(leer("commonmark-BSD-2-Clause.txt").contains("DAMAGE."))
        assertTrue(leer("AGPL-3.0.txt").contains("GNU AFFERO GENERAL PUBLIC LICENSE"))
        assertTrue(leer("OFL-AtkinsonHyperlegible.txt").contains("SIL OPEN FONT LICENSE"))
    }

    @Test
    fun K51_rutaYTituloDeLicencia() {
        assertEquals("licencias/Apache-2.0.txt", rutaAssetLicencia("Apache-2.0.txt"))
        assertEquals("GNU AGPL-3.0", tituloDeLicencia(ASSET_LICENCIA_APP))
        assertEquals("commonmark-java 0.33.0", tituloDeLicencia("commonmark-BSD-2-Clause.txt"))
        assertEquals("otro.txt", tituloDeLicencia("otro.txt"))
    }

    @Test
    fun K51_textoVersionNoInventaNumero() {
        assertEquals("Versión 1.0", textoVersion("1.0"))
        assertEquals("Versión no disponible", textoVersion(null))
        assertEquals("Versión no disponible", textoVersion(" "))
    }

    @Test
    fun K51_urlDelCodigoFuenteEsHttpsYSeAbreEnElNavegador() {
        assertEquals("https://github.com/Ketkoh/visor-de-texto", URL_CODIGO_FUENTE)
        assertEquals(AccionEnlace.NAVEGADOR, accionEnlace(URL_CODIGO_FUENTE))
    }

    @Test
    fun K51_dividirParrafosSeparaPorLineasEnBlancoYDescartaVacios() {
        assertEquals(listOf("a\nb", "c"), dividirParrafos("a\r\nb\r\n\r\n\n\nc\n"))
        assertTrue(dividirParrafos("").isEmpty())
        val agpl = File(directorio, "AGPL-3.0.txt").readText(Charsets.UTF_8)
        assertTrue(dividirParrafos(agpl).size > 50)
    }

    @Test
    fun K51_textosSinExclamacionesYSinGarantiasAbsolutas() {
        val textos = listOf(FRASE_ACERCA_DE, TEXTO_AUTORES, NOTA_ASISTENCIA_IA, TEXTO_LICENCIA_APP, MENSAJE_LICENCIA_NO_DISPONIBLE)
        assertTrue(textos.none { it.contains('!') || it.contains('¡') || it.contains("seguro", ignoreCase = true) })
    }
}
