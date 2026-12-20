package io.github.cake.visordetexto.core.documento

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class K44EnrutadorTest {

    private val mb = 1024L * 1024

    // ---- A1: decidirVista ----

    @Test fun K44_decidirVista_pdfSiempreVisorPdf() {
        assertEquals(VistaDestino.PDF, decidirVista(FormatoDocumento.PDF, 0))
        assertEquals(VistaDestino.PDF, decidirVista(FormatoDocumento.PDF, 500 * mb))
    }

    @Test fun K44_decidirVista_docxEnElTopeEsBloques() {
        assertEquals(VistaDestino.BLOQUES, decidirVista(FormatoDocumento.DOCX, 20 * mb))
    }

    @Test fun K44_decidirVista_docxUnByteMasEsDemasiadoGrande() {
        assertEquals(VistaDestino.DEMASIADO_GRANDE, decidirVista(FormatoDocumento.DOCX, 20 * mb + 1))
    }

    @Test fun K44_decidirVista_odtEnElTopeYSobreElTope() {
        assertEquals(VistaDestino.BLOQUES, decidirVista(FormatoDocumento.ODT, 20 * mb))
        assertEquals(VistaDestino.DEMASIADO_GRANDE, decidirVista(FormatoDocumento.ODT, 20 * mb + 1))
    }

    @Test fun K44_decidirVista_htmlEnElTopeYSobreElTope() {
        assertEquals(VistaDestino.BLOQUES, decidirVista(FormatoDocumento.HTML, 20 * mb))
        assertEquals(VistaDestino.DEMASIADO_GRANDE, decidirVista(FormatoDocumento.HTML, 20 * mb + 1))
    }

    @Test fun K44_decidirVista_csvEnElTopeYSobreElTope() {
        assertEquals(VistaDestino.BLOQUES, decidirVista(FormatoDocumento.CSV, 5 * mb))
        assertEquals(VistaDestino.TEXTO, decidirVista(FormatoDocumento.CSV, 5 * mb + 1))
    }

    @Test fun K44_decidirVista_jsonEnElTopeYSobreElTope() {
        assertEquals(VistaDestino.BLOQUES, decidirVista(FormatoDocumento.JSON, 5 * mb))
        assertEquals(VistaDestino.TEXTO, decidirVista(FormatoDocumento.JSON, 5 * mb + 1))
    }

    @Test fun K44_decidirVista_mdEnElTopeYSobreElTope() {
        assertEquals(VistaDestino.BLOQUES, decidirVista(FormatoDocumento.MD, 1 * mb))
        assertEquals(VistaDestino.TEXTO, decidirVista(FormatoDocumento.MD, 1 * mb + 1))
    }

    @Test fun K44_decidirVista_txtYRtfVanATexto() {
        assertEquals(VistaDestino.TEXTO, decidirVista(FormatoDocumento.TXT, 0))
        assertEquals(VistaDestino.TEXTO, decidirVista(FormatoDocumento.TXT, 900 * mb))
        assertEquals(VistaDestino.BLOQUES, decidirVista(FormatoDocumento.RTF, 10))
        assertEquals(VistaDestino.BLOQUES, decidirVista(FormatoDocumento.RTF, 0))
        assertEquals(VistaDestino.BLOQUES, decidirVista(FormatoDocumento.RTF, 20 * mb))
        assertEquals(VistaDestino.DEMASIADO_GRANDE, decidirVista(FormatoDocumento.RTF, 20 * mb + 1))
    }

    @Test fun K44_decidirVista_desconocidoVaATexto() {
        assertEquals(VistaDestino.TEXTO, decidirVista(null, 0))
        assertEquals(VistaDestino.TEXTO, decidirVista(null, 100 * mb))
    }

    @Test fun K44_decidirVista_tamanoDesconocidoEnOficinaEsBloques() {
        for (f in listOf(FormatoDocumento.DOCX, FormatoDocumento.ODT, FormatoDocumento.HTML)) {
            assertEquals("formato $f", VistaDestino.BLOQUES, decidirVista(f, 0))
        }
    }

    @Test fun K44_decidirVista_tamanoDesconocidoEnMdCsvJsonEsTexto() {
        for (f in listOf(FormatoDocumento.CSV, FormatoDocumento.JSON, FormatoDocumento.MD)) {
            assertEquals("formato $f", VistaDestino.TEXTO, decidirVista(f, 0))
            assertEquals("formato $f 1 byte", VistaDestino.BLOQUES, decidirVista(f, 1))
        }
    }

    // ---- A2: opcionesConversion ----

    @Test fun K44_opciones_docx() {
        assertEquals(listOf(FormatoDocumento.TXT, FormatoDocumento.MD, FormatoDocumento.PDF), opcionesConversion(FormatoDocumento.DOCX))
    }

    @Test fun K44_opciones_odt() {
        assertEquals(listOf(FormatoDocumento.TXT, FormatoDocumento.MD, FormatoDocumento.PDF), opcionesConversion(FormatoDocumento.ODT))
    }

    @Test fun K44_opciones_html() {
        assertEquals(listOf(FormatoDocumento.TXT, FormatoDocumento.MD), opcionesConversion(FormatoDocumento.HTML))
    }

    @Test fun K44_opciones_csv() {
        assertEquals(listOf(FormatoDocumento.TXT, FormatoDocumento.MD), opcionesConversion(FormatoDocumento.CSV))
    }

    @Test fun K44_opciones_json() {
        assertEquals(listOf(FormatoDocumento.TXT, FormatoDocumento.MD), opcionesConversion(FormatoDocumento.JSON))
    }

    @Test fun K44_opciones_mdNoOfreceMd() {
        assertEquals(listOf(FormatoDocumento.TXT), opcionesConversion(FormatoDocumento.MD))
    }

    @Test fun K44_opciones_pdfTxtYRtfSinConversion() {
        assertEquals(emptyList<FormatoDocumento>(), opcionesConversion(FormatoDocumento.PDF))
        assertEquals(emptyList<FormatoDocumento>(), opcionesConversion(FormatoDocumento.TXT))
        assertEquals(listOf(FormatoDocumento.TXT, FormatoDocumento.MD), opcionesConversion(FormatoDocumento.RTF))
    }

    @Test fun K44_opciones_ningunOrigenOfreceSuPropioFormato() {
        for (f in FormatoDocumento.entries) assertFalse("formato $f", f in opcionesConversion(f))
    }

    // ---- A3: nombreSalida ----

    @Test fun K44_nombreSalida_cambiaExtension() {
        assertEquals("informe.pdf", nombreSalida("informe.docx", FormatoDocumento.PDF))
    }

    @Test fun K44_nombreSalida_quitaSoloLaUltimaExtension() {
        assertEquals("a.b.txt", nombreSalida("a.b.odt", FormatoDocumento.TXT))
    }

    @Test fun K44_nombreSalida_sinNombre() {
        assertEquals("documento.md", nombreSalida(null, FormatoDocumento.MD))
        assertEquals("documento.txt", nombreSalida("", FormatoDocumento.TXT))
    }

    @Test fun K44_nombreSalida_limpiaCaracteresInvalidos() {
        val r = nombreSalida("x/y:z.html", FormatoDocumento.MD)
        assertEquals("x_y_z.md", r)
        for (c in "/\\:*?\"<>|") assertFalse("contiene $c", r.contains(c))
        val r2 = nombreSalida("a*b?c\"d<e>f|g\\h.docx", FormatoDocumento.TXT)
        assertEquals("a_b_c_d_e_f_g_h.txt", r2)
    }

    @Test fun K44_nombreSalida_sinExtension() {
        assertEquals("sinext.md", nombreSalida("sinext", FormatoDocumento.MD))
    }

    @Test fun K44_nombreSalida_soloExtensionUsaDocumento() {
        assertEquals("documento.txt", nombreSalida(".docx", FormatoDocumento.TXT))
    }

    // ---- lectorPara y mensajes ----

    @Test fun K44_lectorPara_formatosConLectorDeclaranSuFormato() {
        for (f in listOf(
            FormatoDocumento.DOCX, FormatoDocumento.ODT, FormatoDocumento.HTML,
            FormatoDocumento.CSV, FormatoDocumento.JSON, FormatoDocumento.MD,
        )) {
            val lector = lectorPara(f)
            assertNotNull("formato $f", lector)
            assertEquals(true, f in lector!!.formatos)
        }
    }

    @Test fun K44_lectorPara_sinLectorDevuelveNull() {
        assertNull(lectorPara(FormatoDocumento.TXT))
        assertNotNull(lectorPara(FormatoDocumento.RTF))
        assertNull(lectorPara(FormatoDocumento.PDF))
        assertNull(lectorPara(null))
    }

    @Test fun K44_mensajeParaError_textosExactos() {
        assertEquals("El archivo está dañado o no se pudo leer", mensajeParaError(CodigoError.DANADO))
        assertEquals("El archivo está protegido (contraseña o DRM) y no se puede abrir", mensajeParaError(CodigoError.CIFRADO))
        assertEquals("El archivo supera los límites de la aplicación", mensajeParaError(CodigoError.LIMITE_EXCEDIDO))
        assertEquals("Formato no compatible", mensajeParaError(CodigoError.NO_SOPORTADO))
    }

    // ---- troceo y preparación de filas ----

    @Test fun K44_trocear_lineaLargaSeCortaEnTrozosDe2000() {
        val filas = trocearCodigo("x".repeat(5000))
        assertEquals(1, filas.size)
        assertEquals(listOf(2000, 2000, 1000), filas[0].split('\n').map { it.length })
    }

    @Test fun K44_trocear_repartePorLineasPorFila() {
        val texto = (1..250).joinToString("\n") { "l$it" }
        val filas = trocearCodigo(texto)
        assertEquals(listOf(100, 100, 50), filas.map { it.split('\n').size })
        assertEquals(texto, filas.joinToString("\n"))
    }

    @Test fun K44_trocear_textoCortoQuedaIgualYVacioDaUnaFila() {
        assertEquals(listOf("a\nb"), trocearCodigo("a\nb"))
        assertEquals(listOf(""), trocearCodigo(""))
        assertEquals(listOf("a\n"), trocearCodigo("a\n"))
    }

    @Test fun K44_trocear_noPartePareSustituto() {
        val texto = "a" + "\uD83D\uDE00".repeat(3) // 1 + 6 caracteres
        val filas = trocearCodigo(texto, maxLinea = 4).single().split('\n')
        for (parte in filas) {
            assertFalse(parte.isNotEmpty() && Character.isLowSurrogate(parte.first()))
            assertFalse(parte.isNotEmpty() && Character.isHighSurrogate(parte.last()))
        }
        assertEquals(texto, filas.joinToString(""))
    }

    @Test fun K44_preparar_tablaAnchaSeRecortaA100ColumnasConAviso() {
        val fila = List(150) { Celda(listOf(Tramo("c$it"))) }
        val doc = Documento(Metadatos(FormatoDocumento.CSV), listOf(Tabla(listOf(fila, fila), true)), emptyList())
        val filas = prepararFilas(doc)
        assertEquals("Se muestran 100 de 150 columnas", (filas[0] as FilaPreparada.AvisoColumnas).texto)
        val t = filas[1] as FilaPreparada.DeTabla
        assertEquals(100, t.celdas.size)
        assertEquals(100, t.columnas)
        assertEquals(true, t.encabezado)
        assertEquals(3, filas.size)
    }

    @Test fun K44_preparar_tablaConPocasColumnasNoLlevaAviso() {
        val fila = List(100) { Celda(listOf(Tramo("c"))) }
        val doc = Documento(Metadatos(FormatoDocumento.CSV), listOf(Tabla(listOf(fila), false)), emptyList())
        val filas = prepararFilas(doc)
        assertEquals(1, filas.size)
        assertEquals(true, filas[0] is FilaPreparada.DeTabla)
    }

    @Test fun K44_preparar_codigoYBloquesComunes() {
        val doc = Documento(
            Metadatos(FormatoDocumento.JSON),
            listOf(BloqueCodigo("a\nb"), Separador, Parrafo(listOf(Tramo("p")))),
            emptyList(),
        )
        val filas = prepararFilas(doc)
        assertEquals(3, filas.size)
        assertEquals("a\nb", (filas[0] as FilaPreparada.DeCodigo).texto)
        assertEquals(true, filas[1] is FilaPreparada.DeBloque)
    }
}