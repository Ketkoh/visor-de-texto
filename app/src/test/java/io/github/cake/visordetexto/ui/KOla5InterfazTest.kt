package io.github.cake.visordetexto.ui

import io.github.cake.visordetexto.core.analisis.CategoriaHallazgo
import io.github.cake.visordetexto.core.analisis.Gravedad
import io.github.cake.visordetexto.core.analisis.Hallazgo
import io.github.cake.visordetexto.core.documento.BloqueCodigo
import io.github.cake.visordetexto.core.documento.Celda
import io.github.cake.visordetexto.core.documento.ElementoLista
import io.github.cake.visordetexto.core.documento.Encabezado
import io.github.cake.visordetexto.core.documento.FilaPreparada
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.Lista
import io.github.cake.visordetexto.core.documento.Parrafo
import io.github.cake.visordetexto.core.documento.Tramo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** K-ola5: lógica pura de la interfaz de lectura. */
class KOla5InterfazTest {

    // ---- Barras ----

    @Test
    fun KOla5_barras_visiblesSalvoQueElUsuarioLasOculte() {
        assertTrue(barrasVisibles(ocultasPorUsuario = false, lectorPantallaActivo = false))
        assertFalse(barrasVisibles(ocultasPorUsuario = true, lectorPantallaActivo = false))
    }

    @Test
    fun KOla5_barras_conLectorDePantallaQuedanSiempreVisibles() {
        assertTrue(barrasVisibles(ocultasPorUsuario = true, lectorPantallaActivo = true))
        assertTrue(barrasVisibles(ocultasPorUsuario = false, lectorPantallaActivo = true))
    }

    // ---- Hoja de herramientas ----

    @Test
    fun KOla5_hoja_quitaLeerEnVozAltaYConservaElRestoEnOrden() {
        val estados = estadoHerramientas(RutaVista.BLOQUES, FormatoDocumento.DOCX, false, null)
        val hoja = herramientasDeHoja(estados)
        assertEquals(estados.size - 1, hoja.size)
        assertTrue(hoja.none { it.herramienta == Herramienta.LEER_EN_VOZ_ALTA })
        assertEquals(
            listOf(
                Herramienta.CONVERTIR, Herramienta.GUARDAR_PDF, Herramienta.REPARAR,
                Herramienta.METADATOS, Herramienta.EDITAR, Herramienta.INFORMACION,
            ),
            hoja.map { it.herramienta },
        )
    }

    @Test
    fun KOla5_hoja_siempreMuestraLaListaCompletaAunqueNadaEsteDisponible() {
        // PDF: casi nada aplica, pero la hoja sigue mostrando las seis filas (opacas con motivo).
        val hoja = herramientasDeHoja(estadoHerramientas(RutaVista.PDF, FormatoDocumento.PDF, false, null))
        assertEquals(6, hoja.size)
        for (e in hoja.filter { !it.disponible }) assertNotNull(e.motivo)
    }

    @Test
    fun KOla5_hoja_descripcionAccesibleDiceNoDisponible() {
        val conv = estadoHerramientas(RutaVista.PDF, FormatoDocumento.PDF, false, null).first { it.herramienta == Herramienta.CONVERTIR }
        assertEquals("Convertir, no disponible", descripcionHerramienta(conv))
        val info = estadoHerramientas(RutaVista.PDF, FormatoDocumento.PDF, false, null).first { it.herramienta == Herramienta.INFORMACION }
        assertEquals("Información del archivo", descripcionHerramienta(info))
        assertEquals("Información sobre Convertir", descripcionAyuda("Convertir"))
    }

    @Test
    fun KOla5_hoja_cadaHerramientaConAyudaApuntaAlTextoCorrecto() {
        assertEquals(TemaAyuda.CONVERTIR, temaAyudaDe(Herramienta.CONVERTIR))
        assertEquals(TemaAyuda.GUARDAR_PDF, temaAyudaDe(Herramienta.GUARDAR_PDF))
        assertEquals(TemaAyuda.REPARAR, temaAyudaDe(Herramienta.REPARAR))
        assertEquals(TemaAyuda.REPARAR, temaAyudaDe(Herramienta.DESHACER_REPARACION))
        assertEquals(TemaAyuda.METADATOS, temaAyudaDe(Herramienta.METADATOS))
        assertEquals(TemaAyuda.EDITAR_COPIA, temaAyudaDe(Herramienta.EDITAR))
        assertEquals(TemaAyuda.NARRADOR, temaAyudaDe(Herramienta.LEER_EN_VOZ_ALTA))
        assertNull(temaAyudaDe(Herramienta.INFORMACION))
    }

    // ---- Análisis ----

    private fun hallazgo(g: Gravedad, titulo: String) =
        Hallazgo(CategoriaHallazgo.CODIGO_ACTIVO, g, "KOLA5", titulo, "detalle")

    @Test
    fun KOla5_analisis_informativosVanAparteYNingunoSePierde() {
        val lista = listOf(
            hallazgo(Gravedad.INFORMATIVO, "i1"),
            hallazgo(Gravedad.PELIGRO, "p1"),
            hallazgo(Gravedad.PRECAUCION, "c1"),
            hallazgo(Gravedad.INFORMATIVO, "i2"),
        )
        val g = agruparHallazgos(lista)
        assertEquals(listOf("p1", "c1"), g.principales.map { it.titulo })
        assertEquals(listOf("i1", "i2"), g.informativos.map { it.titulo })
        assertEquals(lista.size, g.principales.size + g.informativos.size)
    }

    @Test
    fun KOla5_analisis_detalladoDespliegaLosInformativos() {
        assertTrue(informativosDesplegados(detallado = true, desplegadosPorUsuario = false))
        assertFalse(informativosDesplegados(detallado = false, desplegadosPorUsuario = false))
        assertTrue(informativosDesplegados(detallado = false, desplegadosPorUsuario = true))
        assertEquals("Ver 3 avisos informativos", textoVerInformativos(3))
        assertEquals("Ver 1 aviso informativo", textoVerInformativos(1))
    }

    // ---- Metadatos (I7) ----

    @Test
    fun KOla5_metadatos_fraseNombraElFormatoReal() {
        assertEquals(
            "En RTF no se puede guardar una copia sin metadatos; solo se pueden ver.",
            textoSoloVerMetadatos(FormatoDocumento.RTF),
        )
        assertEquals(
            "En PDF no se puede guardar una copia sin metadatos; solo se pueden ver.",
            textoSoloVerMetadatos(FormatoDocumento.PDF),
        )
        assertTrue(textoSoloVerMetadatos(null).startsWith("En este formato"))
    }

    // ---- Información (I4) ----

    @Test
    fun KOla5_informacion_basicaMuestraNombreTamanoYTipoYDetalladaAgregaLoTecnico() {
        val datos = DatosInformacion(
            basicos = listOf("Nombre" to "a.txt", "Tamaño" to "3 bytes", "Tipo" to "Texto (TXT)"),
            tecnicos = listOf("Tipo MIME (proveedor)" to "text/plain", "Líneas" to "1"),
        )
        assertEquals(listOf("Nombre", "Tamaño", "Tipo"), camposInformacion(datos, detallado = false).map { it.first })
        assertEquals(
            listOf("Nombre", "Tamaño", "Tipo", "Tipo MIME (proveedor)", "Líneas"),
            camposInformacion(datos, detallado = true).map { it.first },
        )
    }

    @Test
    fun KOla5_informacion_mensajeDeGuardadoSegunNivel() {
        assertEquals("Guardado como x.md", TextosAyuda.mensajeGuardado("x.md", "Con avisos.", false))
        assertEquals("Guardado como x.md. Con avisos.", TextosAyuda.mensajeGuardado("x.md", "Con avisos.", true))
    }

    // ---- Números de línea (I5) ----

    @Test
    fun KOla5_numeros_codigoSiempreYTextoSoloConLaOpcion() {
        assertTrue(mostrarNumerosDeLinea(esCodigo = true, opcionNumerosTxt = false))
        assertTrue(mostrarNumerosDeLinea(esCodigo = false, opcionNumerosTxt = true))
        assertFalse(mostrarNumerosDeLinea(esCodigo = false, opcionNumerosTxt = false))
    }

    // ---- Posición de lectura (S1) ----

    @Test
    fun KOla5_posicion_textoGuardaLineaYBloquesGuardaIndice() {
        assertEquals(1L, posicionParaGuardar(RutaVista.TEXTO, 0))
        assertEquals(120L, posicionParaGuardar(RutaVista.TEXTO, 119))
        assertEquals(7L, posicionParaGuardar(RutaVista.BLOQUES, 7))
        assertNull(posicionParaGuardar(RutaVista.PDF, 3))
        assertEquals(119, indiceParaRestaurar(RutaVista.TEXTO, 120L))
        assertEquals(0, indiceParaRestaurar(RutaVista.TEXTO, 0L))
        assertEquals(7, indiceParaRestaurar(RutaVista.BLOQUES, 7L))
    }

    // ---- Búsqueda en bloques (I2) ----

    @Test
    fun KOla5_busquedaBloques_encuentraSiguienteYLlegaAlFinal() {
        val textos = listOf("Hola mundo", "nada", "otro Mundo", "fin")
        assertEquals(ResultadoBusquedaFilas.Encontrada(0), buscarEnFilas(textos, "mundo", false, null))
        assertEquals(ResultadoBusquedaFilas.AlFinal, buscarEnFilas(textos, "mundo", false, 0))
        assertEquals(ResultadoBusquedaFilas.Encontrada(2), buscarEnFilas(textos, "mundo", true, 0))
        assertEquals(ResultadoBusquedaFilas.AlFinal, buscarEnFilas(textos, "mundo", true, 2))
        assertEquals(ResultadoBusquedaFilas.SinResultados, buscarEnFilas(textos, "zzz", true, null))
        assertEquals(ResultadoBusquedaFilas.ConsultaVacia, buscarEnFilas(textos, "", true, null))
    }

    @Test
    fun KOla5_busquedaBloques_ignorarMayusculasSoloAfectaAZ() {
        // Igual que en el visor de texto: "Ignorar mayúsculas (solo A-Z)"; la Ñ no se pliega.
        assertEquals(ResultadoBusquedaFilas.SinResultados, buscarEnFilas(listOf("AÑO"), "año", true, null))
        assertEquals(ResultadoBusquedaFilas.Encontrada(0), buscarEnFilas(listOf("AñO"), "año", true, null))
    }

    @Test
    fun KOla5_busquedaBloques_textoDeFilasIncluyeTablasListasYCodigo() {
        assertEquals("Título", textoDeFilaPreparada(FilaPreparada.DeBloque(Encabezado(1, listOf(Tramo("Título"))))))
        assertEquals("ab", textoDeFilaPreparada(FilaPreparada.DeBloque(Parrafo(listOf(Tramo("a"), Tramo("b", negrita = true))))))
        assertEquals("x y", textoDeFilaPreparada(FilaPreparada.DeTabla(listOf(Celda(listOf(Tramo("x"))), Celda(listOf(Tramo("y")))), 2, false, 0)))
        assertEquals("val a = 1", textoDeFilaPreparada(FilaPreparada.DeCodigo("val a = 1", 0)))
        val lista = Lista(false, listOf(ElementoLista(listOf(Parrafo(listOf(Tramo("uno"))))), ElementoLista(listOf(BloqueCodigo("dos")))))
        assertEquals("uno\ndos", textoDeFilaPreparada(FilaPreparada.DeBloque(lista)))
    }
}
