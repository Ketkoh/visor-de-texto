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
                // K-ola6: "Guardar copia del archivo" va después de Editar (no disponible fuera de un ZIP).
                Herramienta.METADATOS, Herramienta.EDITAR, Herramienta.GUARDAR_COPIA_ZIP, Herramienta.INFORMACION,
            ),
            hoja.map { it.herramienta },
        )
    }

    @Test
    fun KOla5_hoja_siempreMuestraLaListaCompletaAunqueNadaEsteDisponible() {
        // PDF: casi nada aplica, pero la hoja sigue mostrando las siete filas (opacas con motivo; K-ola6 sumó una).
        val hoja = herramientasDeHoja(estadoHerramientas(RutaVista.PDF, FormatoDocumento.PDF, false, null))
        assertEquals(7, hoja.size)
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
        assertEquals(
            MensajeGuardado("Guardado como x.md. Con avisos.", null),
            TextosAyuda.mensajeGuardado("x.md", "Con avisos.", true),
        )
        assertEquals(MensajeGuardado("Guardado como x.md", null), TextosAyuda.mensajeGuardado("x.md", null, false))
    }

    @Test
    fun KOla5_ronda2_basicoNoOcultaAvisosImportantes() {
        // P4: en modo básico el aviso no se pierde: "(con avisos)" y el texto completo para "Ver".
        val m = TextosAyuda.mensajeGuardado("copia.txt", "Se guardó en UTF-8 (el original era Windows-1252).", false)
        assertEquals("Guardado como copia.txt (con avisos)", m.texto)
        assertEquals("Guardado como copia.txt. Se guardó en UTF-8 (el original era Windows-1252).", m.detalle)
        // Un simple recuento no es un aviso: en básico basta el nombre, sin "Ver".
        val r = TextosAyuda.mensajeGuardado("a.txt", "Se repararon 3 fragmentos.", false, importante = false)
        assertEquals(MensajeGuardado("Guardado como a.txt", null), r)
        // En detallado el aviso va en el propio mensaje y no hace falta "Ver".
        assertNull(TextosAyuda.mensajeGuardado("a.txt", "Aviso.", true).detalle)
    }

    @Test
    fun KOla5_ronda2_anchoDeNumerosNoSaltaAlIndexar() {
        // P6: sin progreso útil se reservan 4 dígitos.
        assertEquals(4, digitosNumeroLinea(null, 12, 0f, 0))
        // Con progreso se estima el total: 900 líneas al 10 % ≈ 9000 → 4 dígitos.
        assertEquals(4, digitosNumeroLinea(null, 900, 0.1f, 4))
        // 50 000 líneas al 50 % ≈ 100 000 → 6 dígitos; solo crece.
        assertEquals(6, digitosNumeroLinea(null, 50_000, 0.5f, 4))
        assertEquals(6, digitosNumeroLinea(127, 127, 1f, 6))
        // Archivo chico ya indexado desde el principio: el ancho justo.
        assertEquals(3, digitosNumeroLinea(127, 127, 1f, 0))
        // La secuencia real de un indexado nunca baja.
        var previo = 0
        for ((conocidas, progreso) in listOf(10L to 0f, 500L to 0.02f, 9_000L to 0.3f, 30_000L to 1f)) {
            val d = digitosNumeroLinea(if (progreso >= 1f) conocidas else null, conocidas, progreso, previo)
            assertTrue(d >= previo)
            previo = d
        }
        assertEquals(5, previo)
    }

    @Test
    fun KOla5_ronda3_anchoRealDelCodigoSinAjuste() {
        // R2: el ancho sale del texto medido (px), más la parte fija y el margen derecho.
        assertEquals(1080, anchoSinAjustePx(anchoTextoPx = 300, fijoPx = 200, margenPx = 48, anchoMarcaPx = 500, anchoVistaPx = 1080))
        assertEquals(2248, anchoSinAjustePx(anchoTextoPx = 2000, fijoPx = 200, margenPx = 48, anchoMarcaPx = 500, anchoVistaPx = 1080))
        // Nunca pasa del tope, ni aunque la vista sea más ancha.
        assertEquals(ANCHO_MAXIMO_SIN_AJUSTE_PX, anchoSinAjustePx(0, 0, 0, 0, 100_000))
    }

    @Test
    fun KOla5_ronda3_lineaMasAnchaQueElTopeReservaLaMarca() {
        // R7: el texto se limita para que la marca de línea cortada quepa dentro del tope.
        val limite = limiteTextoSinAjustePx(fijoPx = 200, margenPx = 48, anchoMarcaPx = 500)
        assertEquals(ANCHO_MAXIMO_SIN_AJUSTE_PX - 748, limite)
        val ancho = anchoSinAjustePx(anchoTextoPx = 250_000, fijoPx = 200, margenPx = 48, anchoMarcaPx = 500, anchoVistaPx = 1080)
        assertEquals(ANCHO_MAXIMO_SIN_AJUSTE_PX, ancho)
        assertTrue(200 + limite + 500 + 48 <= ancho)
        assertEquals(0, limiteTextoSinAjustePx(70_000, 0, 0))
    }

    @Test
    fun KOla5_ronda3_toqueTrasDesplazamientoNoAlternaHastaElMargen() {
        // R1: mientras hay desplazamiento y hasta 300 ms después, el toque no muestra ni oculta las barras.
        val r = RegistroDesplazamiento()
        assertTrue(r.toqueAlterna(desplazandoAhora = false, ahoraMs = 1_000))
        assertFalse(r.toqueAlterna(desplazandoAhora = true, ahoraMs = 1_000))
        r.cambio(activo = true, ahoraMs = 1_000)
        assertFalse(r.toqueAlterna(false, 1_500))
        r.cambio(activo = false, ahoraMs = 2_000)
        assertFalse(r.toqueAlterna(false, 2_057))
        assertFalse(r.toqueAlterna(false, 2_299))
        assertTrue(r.toqueAlterna(false, 2_300))
        // Un "fin" repetido sin inicio no corre el plazo.
        r.cambio(activo = false, ahoraMs = 5_000)
        assertTrue(r.toqueAlterna(false, 5_001))
    }

    @Test
    fun KOla5_ronda3_desplazamientoParaVerLaCoincidencia() {
        // R6: con vista de 1080 y 200 fijos, el texto visible va de actual a actual + 880.
        assertEquals(0, desplazamientoParaCoincidencia(100f, 160f, 0, 1080, 200, 48))
        assertEquals(2952, desplazamientoParaCoincidencia(3000f, 3060f, 0, 1080, 200, 48))
        assertEquals(2952, desplazamientoParaCoincidencia(3000f, 3060f, 2952, 1080, 200, 48))
        assertEquals(0, desplazamientoParaCoincidencia(10f, 60f, 500, 1080, 200, 48))
        assertEquals(3, columnaDeCoincidencia("ab FIN", "fin", ignorarMayusculas = true))
        assertNull(columnaDeCoincidencia("ab FIN", "fin", ignorarMayusculas = false))
        assertNull(columnaDeCoincidencia("ab", "", ignorarMayusculas = true))
    }

    @Test
    fun KOla5_ronda2_leerEnVozAltaConTextoSinFormato() {
        // e: un .py (formato null) en el visor de texto se puede leer en voz alta.
        val leer = estadoHerramientas(RutaVista.TEXTO, null, false, 100L).first { it.herramienta == Herramienta.LEER_EN_VOZ_ALTA }
        assertTrue(leer.disponible)
        // El menú clásico queda coherente con la hoja.
        assertTrue(EntradaHerramienta.LEER_EN_VOZ_ALTA in entradasHerramientas(RutaVista.TEXTO, null, false))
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
