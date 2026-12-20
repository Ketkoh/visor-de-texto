package io.github.cake.visordetexto

import androidx.compose.runtime.getValue
import io.github.cake.visordetexto.ui.MARGEN_TOQUE_TRAS_DESPLAZAMIENTO_MS
import io.github.cake.visordetexto.core.EstadoBusqueda
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.click
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.espresso.Espresso
import io.github.cake.visordetexto.ui.BarraSuperiorLectura
import io.github.cake.visordetexto.ui.BotonAnalisis
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.cake.visordetexto.core.AjustesLectura
import io.github.cake.visordetexto.core.Linea
import io.github.cake.visordetexto.core.analisis.CategoriaHallazgo
import io.github.cake.visordetexto.core.analisis.Gravedad
import io.github.cake.visordetexto.core.analisis.Hallazgo
import io.github.cake.visordetexto.core.analisis.ResultadoAnalisis
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.recientes.Reciente
import io.github.cake.visordetexto.ui.BarraInferiorLectura
import io.github.cake.visordetexto.ui.ContenidoHerramientas
import io.github.cake.visordetexto.ui.Herramienta
import io.github.cake.visordetexto.ui.PanelAjustesLectura
import io.github.cake.visordetexto.ui.PanelAnalisis
import io.github.cake.visordetexto.ui.PantallaInicio
import io.github.cake.visordetexto.ui.RutaVista
import io.github.cake.visordetexto.ui.TEXTO_RECIENTES_VACIO
import io.github.cake.visordetexto.ui.TextosAyuda
import io.github.cake.visordetexto.ui.estadoHerramientas
import io.github.cake.visordetexto.ui.theme.VisorDeTextoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * K-ola5: pantalla de inicio, barras de lectura, hoja de herramientas con motivo, botones "(i)",
 * interruptor de información detallada y números de línea. Con estado controlado (sin SAF ni ViewModels).
 */
@RunWith(AndroidJUnit4::class)
class KOla5InterfazTest {

    @get:Rule
    val regla = createComposeRule()

    private fun reciente(nombre: String, formato: String?) =
        Reciente("content://kola5/$nombre", nombre, formato, abiertoEnMs = 1L)

    // ---- Inicio y recientes ----

    @Test
    fun KOla5_android_inicioSinTituloConAbrirYRecientesVacio() {
        regla.setContent { VisorDeTextoTheme { PantallaInicio(emptyList(), {}, {}, {}) } }
        regla.onNodeWithText("Abrir archivo").assertIsDisplayed()
        regla.onNodeWithText("Recientes").assertIsDisplayed()
        regla.onNodeWithText(TEXTO_RECIENTES_VACIO).assertIsDisplayed()
        // Sin barra de título: el nombre de la app no aparece en el inicio.
        regla.onAllNodesWithText("Visor de Texto").assertCountEquals(0)
        regla.onNodeWithContentDescription("Información sobre Archivos recientes").performClick()
        regla.onNodeWithText(TextosAyuda.RECIENTES.corto).assertIsDisplayed()
        // K-52: los límites se ven siempre; el detalle se despliega con "Más detalles".
        regla.onNodeWithText(TextosAyuda.RECIENTES.limites.first()).assertExists()
        regla.onNodeWithTag("mas_detalles").performClick()
        regla.onNodeWithText(TextosAyuda.RECIENTES.detalle).assertExists()
    }

    @Test
    fun KOla5_android_recientesSeAbrenYSeQuitanConBotonOPresionLarga() {
        val a = reciente("informe.docx", "DOCX")
        val b = reciente("notas.txt", null)
        val abiertos = mutableListOf<Reciente>()
        val quitados = mutableListOf<Reciente>()
        regla.setContent {
            VisorDeTextoTheme { PantallaInicio(listOf(a, b), {}, { abiertos += it }, { quitados += it }) }
        }
        regla.onNodeWithText("informe.docx").assertIsDisplayed()
        regla.onNodeWithText("DOCX").assertIsDisplayed()
        regla.onNodeWithText("Texto").assertIsDisplayed()
        regla.onNodeWithTag("reciente_" + a.uri).performClick()
        assertEquals(listOf(a), abiertos)
        regla.onNodeWithContentDescription("Quitar informe.docx de recientes").performClick()
        assertEquals(listOf(a), quitados)
        regla.onNodeWithTag("reciente_" + b.uri).performTouchInput { longClick() }
        regla.waitForIdle()
        assertEquals(listOf(a, b), quitados)
        assertEquals(listOf(a), abiertos)
    }

    // ---- Barras ----

    private var lector by mutableStateOf(false)
    private var codigo by mutableStateOf(false)
    private var numerosTxt by mutableStateOf(false)
    private var lineas by mutableStateOf(3L)
    private var completo by mutableStateOf(true)
    private var ajustar by mutableStateOf(true)
    private var largas by mutableStateOf(false)
    private var textosPropios: ((Long) -> String)? = null
    private var busqueda by mutableStateOf<EstadoBusqueda>(EstadoBusqueda.Inactiva)

    private fun textoDe(n: Long) = textosPropios?.invoke(n)
        ?: if (largas) "Línea $n " + "x".repeat(300) else "Línea $n"

    private fun mostrarLectura() {
        regla.setContent {
            VisorDeTextoTheme {
                PantallaVisor(
                    estado = EstadoVisor(
                        sesionId = 1,
                        lineasConocidas = lineas,
                        indexadoCompleto = completo,
                        totalLineas = if (completo) lineas else null,
                    ),
                    onAbrir = {},
                    resolverSalto = { ResultadoSalto.Mensaje("") },
                    obtenerLinea = { _, n -> Linea(n, textoDe(n), false) },
                    lineaEnCache = { _, n -> Linea(n, textoDe(n), false) },
                    prepararSalto = { _, _ -> },
                    nombreArchivo = "programa.kt",
                    barraInferior = {
                        BarraInferiorLectura(
                            leer = null, alLeer = {}, alLeerNoDisponible = {}, alAjustes = {},
                            botonAnalisis = null, alHerramientas = {},
                        )
                    },
                    lectorPantallaActivo = lector,
                    esCodigo = codigo,
                    numerosTxt = numerosTxt,
                    ajustarCodigo = ajustar,
                    estadoBusqueda = busqueda,
                    claveArchivo = "content://kola5/programa.kt",
                )
            }
        }
        regla.waitForIdle()
    }

    @Test
    fun KOla5_android_toqueEnElTextoMuestraYOcultaLasBarras() {
        mostrarLectura()
        regla.onNodeWithContentDescription("Volver al inicio").assertIsDisplayed()
        regla.onNodeWithText("programa.kt").assertIsDisplayed()
        regla.onNodeWithContentDescription("Buscar en el archivo").assertIsDisplayed()
        regla.onNodeWithTag("barra_inferior_lectura").assertIsDisplayed()
        regla.onNodeWithContentDescription("Ajustes de lectura").assertIsDisplayed()
        regla.onNodeWithText("Herramientas").assertIsDisplayed()

        regla.onNodeWithTag("area_lectura").performClick()
        regla.waitForIdle()
        regla.onAllNodesWithTag("barra_superior_lectura").assertCountEquals(0)
        regla.onAllNodesWithTag("barra_inferior_lectura").assertCountEquals(0)
        // El texto sigue ahí.
        regla.onNodeWithText("Línea 1").assertIsDisplayed()

        regla.onNodeWithTag("area_lectura").performClick()
        regla.waitForIdle()
        regla.onNodeWithTag("barra_superior_lectura").assertIsDisplayed()
        regla.onNodeWithTag("barra_inferior_lectura").assertIsDisplayed()
    }

    @Test
    fun KOla5_android_conLectorDePantallaLasBarrasQuedanFijas() {
        lector = true
        mostrarLectura()
        regla.onNodeWithTag("area_lectura").performClick()
        regla.waitForIdle()
        regla.onNodeWithTag("barra_superior_lectura").assertIsDisplayed()
        regla.onNodeWithTag("barra_inferior_lectura").assertIsDisplayed()
        // Si el lector se apaga, el toque vuelve a ocultarlas.
        regla.runOnIdle { lector = false }
        regla.waitForIdle()
        regla.onNodeWithTag("area_lectura").performClick()
        regla.waitForIdle()
        regla.onAllNodesWithTag("barra_superior_lectura").assertCountEquals(0)
    }

    @Test
    fun KOla5_android_numerosDeLineaEnCodigoSinLeerseYNoEnTextoComun() {
        codigo = true
        mostrarLectura()
        regla.onAllNodesWithTag("numero_linea", useUnmergedTree = true).assertCountEquals(3)
        // clearAndSetSemantics: el número no tiene texto accesible (TalkBack no lo lee en cada fila).
        regla.onAllNodesWithText("1", useUnmergedTree = true).assertCountEquals(0)
        regla.onNodeWithText("Línea 2").assertIsDisplayed()
    }

    @Test
    fun KOla5_android_numerosDeLineaEnTxtSoloConLaOpcion() {
        mostrarLectura()
        regla.onAllNodesWithTag("numero_linea", useUnmergedTree = true).assertCountEquals(0)
        regla.runOnIdle { numerosTxt = true }
        regla.waitForIdle()
        regla.onAllNodesWithTag("numero_linea", useUnmergedTree = true).assertCountEquals(3)
    }

    // ---- Hoja de herramientas ----

    @Test
    fun KOla5_android_hojaMuestraTodoYLoNoDisponibleDaElMotivo() {
        val elegidas = mutableListOf<Herramienta>()
        val estados = estadoHerramientas(RutaVista.PDF, FormatoDocumento.PDF, false, null)
        regla.setContent { VisorDeTextoTheme { ContenidoHerramientas(estados, { elegidas += it }) } }
        for (h in listOf("convertir", "guardar_pdf", "reparar", "metadatos", "editar", "informacion")) {
            regla.onNodeWithTag("herramienta_$h").assertExists()
        }
        regla.onAllNodesWithTag("herramienta_leer_en_voz_alta").assertCountEquals(0)
        val motivo = "Los PDF no se pueden convertir."
        regla.onNodeWithTag("herramienta_convertir")
            .assert(hasContentDescription("Convertir, no disponible"))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, motivo))
        regla.onNodeWithTag("herramienta_convertir").performClick()
        regla.onNodeWithText(motivo).assertIsDisplayed()
        assertTrue(elegidas.isEmpty())
        regla.onNodeWithTag("herramienta_metadatos").assert(hasContentDescription("Metadatos"))
        regla.onNodeWithTag("herramienta_metadatos").performClick()
        regla.onNodeWithTag("herramienta_informacion").performClick()
        assertEquals(listOf(Herramienta.METADATOS, Herramienta.INFORMACION), elegidas)
    }

    @Test
    fun KOla5_android_botonesAyudaAbrenElTextoCorrecto() {
        val estados = estadoHerramientas(RutaVista.BLOQUES, FormatoDocumento.DOCX, false, null)
        regla.setContent { VisorDeTextoTheme { ContenidoHerramientas(estados, {}) } }
        regla.onNodeWithContentDescription("Información sobre Convertir").performClick()
        // El título "Convertir" también es el rótulo de la fila (detrás del diálogo): se comprueba dentro del diálogo.
        regla.onNode(hasText(TextosAyuda.CONVERTIR.titulo) and hasAnyAncestor(isDialog())).assertIsDisplayed()
        regla.onNodeWithText(TextosAyuda.CONVERTIR.corto).assertIsDisplayed()
        regla.onNodeWithText(TextosAyuda.CONVERTIR.limites.first()).assertExists()
        regla.onNodeWithTag("mas_detalles").performClick()
        regla.onNodeWithText(TextosAyuda.CONVERTIR.detalle).assertExists()
        regla.onNodeWithText("Cerrar").performClick()
        regla.onNodeWithContentDescription("Información sobre Editar").performClick()
        regla.onNodeWithText(TextosAyuda.EDITAR_COPIA.corto).assertIsDisplayed()
        regla.onNodeWithText("Cerrar").performClick()
        // K-52: Privacidad y permisos pasó a "Acerca de"; ya no está en Herramientas.
        regla.onAllNodesWithText(TextosAyuda.PRIVACIDAD.titulo).assertCountEquals(0)
    }

    // ---- Información detallada ----

    @Test
    fun KOla5_android_interruptoresDelPanelAaSeGuardanYTienenAyuda() {
        var detallado by mutableStateOf(false)
        var numeros by mutableStateOf(false)
        regla.setContent {
            VisorDeTextoTheme {
                PanelAjustesLectura(
                    ajustes = AjustesLectura(),
                    onCambio = {},
                    onCerrar = {},
                    numerosLineaTxt = numeros,
                    onNumerosLineaTxt = { numeros = it },
                    informacionDetallada = detallado,
                    onInformacionDetallada = { detallado = it },
                )
            }
        }
        regla.onNodeWithTag("interruptor_informacion_detallada").performScrollTo().assertIsOff().performClick()
        regla.onNodeWithTag("interruptor_informacion_detallada").assertIsOn()
        assertTrue(detallado)
        regla.onNodeWithTag("interruptor_numeros_txt").performScrollTo().assertIsOff().performClick()
        assertTrue(numeros)
        regla.onNodeWithContentDescription("Información sobre Información detallada").performScrollTo().performClick()
        regla.onNodeWithText(TextosAyuda.INFORMACION_DETALLADA.corto).assertIsDisplayed()
    }

    @Test
    fun KOla5_android_muestraDeFuenteNoSeLeeCaracterACaracter() {
        regla.setContent { VisorDeTextoTheme { PanelAjustesLectura(ajustes = AjustesLectura(), onCambio = {}, onCerrar = {}) } }
        regla.onAllNodesWithText("Il1 O0 rn m", useUnmergedTree = true).assertCountEquals(0)
        regla.onAllNodesWithTag("muestra_fuente", useUnmergedTree = true).assertCountEquals(4)
        regla.onNodeWithTag("fuente_ATKINSON").performScrollTo()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Text, listOf(androidx.compose.ui.text.AnnotatedString("Atkinson Hyperlegible"))))
    }

    private fun hallazgo(g: Gravedad, titulo: String) =
        Hallazgo(CategoriaHallazgo.CODIGO_ACTIVO, g, "KOLA5", titulo, "Detalle de $titulo")

    private val resultado = ResultadoAnalisis(
        listOf(
            hallazgo(Gravedad.PELIGRO, "Macro"),
            hallazgo(Gravedad.INFORMATIVO, "Nota uno"),
            hallazgo(Gravedad.INFORMATIVO, "Nota dos"),
        ),
        completo = true,
    )

    @Test
    fun KOla5_android_analisisBasicoPliegaInformativosSinPerderlos() {
        regla.setContent { VisorDeTextoTheme { PanelAnalisis(resultado, detallado = false) {} } }
        regla.onNodeWithText("Peligro (1)").assertExists()
        regla.onAllNodesWithText("Informativo (2)").assertCountEquals(0)
        regla.onNodeWithText("Ver 2 avisos informativos").performScrollTo().performClick()
        regla.onNodeWithText("Informativo (2)").assertExists()
        regla.onNodeWithText("Informativo: Nota dos").assertExists()
        regla.onNodeWithContentDescription("Información sobre Análisis de riesgo").assertExists()
    }

    @Test
    fun KOla5_android_analisisDetalladoMuestraInformativosDesplegados() {
        regla.setContent { VisorDeTextoTheme { PanelAnalisis(resultado, detallado = true) {} } }
        regla.onNodeWithText("Informativo (2)").assertExists()
        regla.onAllNodesWithTag("desplegar_informativos").assertCountEquals(0)
    }

    @Test
    fun KOla5_android_barraInferiorLeerNoDisponibleDaElMotivo() {
        var motivo: String? = null
        var leidas = 0
        val leer = estadoHerramientas(RutaVista.PDF, FormatoDocumento.PDF, false, null)
            .first { it.herramienta == Herramienta.LEER_EN_VOZ_ALTA }
        regla.setContent {
            VisorDeTextoTheme {
                BarraInferiorLectura(leer, { leidas++ }, { motivo = it }, {}, null, {})
            }
        }
        regla.onNodeWithTag("boton_leer").assert(hasContentDescription("Leer en voz alta, no disponible")).performClick()
        assertEquals("La lectura en voz alta no está disponible para PDF.", motivo)
        assertEquals(0, leidas)
    }

    // ---- Ronda 2 ----

    @Test
    fun KOla5_android_ronda2_barrasConLetraAl200PorCiento() {
        // P1: con la letra del sistema al 200 %, los cuatro botones caben, se ven y responden.
        val pulsados = mutableListOf<String>()
        val leer = estadoHerramientas(RutaVista.TEXTO, FormatoDocumento.TXT, false, 10L)
            .first { it.herramienta == Herramienta.LEER_EN_VOZ_ALTA }
        val anchoDp = 360
        regla.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale = 2f)) {
                VisorDeTextoTheme {
                    Column(modifier = Modifier.width(anchoDp.dp)) {
                        BarraSuperiorLectura(
                            nombre = "un_nombre_de_archivo_bastante_largo_para_la_barra.txt",
                            alVolver = { pulsados += "volver" },
                            buscarVisible = true,
                            buscarHabilitado = true,
                            alBuscar = { pulsados += "buscar" },
                        )
                        BarraInferiorLectura(
                            leer = leer,
                            alLeer = { pulsados += "leer" },
                            alLeerNoDisponible = {},
                            alAjustes = { pulsados += "ajustes" },
                            botonAnalisis = { m -> BotonAnalisis(EstadoAnalisis.Listo(resultado), m) { pulsados += "analisis" } },
                            alHerramientas = { pulsados += "herramientas" },
                        )
                    }
                }
            }
        }
        val limite = with(regla.density) { anchoDp.dp.toPx() } + 1f
        for (tag in listOf("boton_leer", "boton_ajustes", "boton_analisis", "boton_herramientas")) {
            val nodo = regla.onNodeWithTag(tag)
            nodo.assertIsDisplayed()
            val borde = nodo.fetchSemanticsNode().boundsInRoot
            assertTrue("$tag se sale: ${borde.right} > $limite", borde.right <= limite)
            nodo.performClick()
        }
        regla.onNodeWithTag("insignia_analisis", useUnmergedTree = true).assertExists()
        // Descripciones completas aunque la etiqueta sea corta.
        regla.onNodeWithTag("boton_ajustes").assert(hasContentDescription("Ajustes de lectura"))
        regla.onNodeWithTag("boton_analisis").assert(hasContentDescription("Análisis de riesgo, 1 para revisar"))
        // Barra superior: el nombre largo se recorta y la lupa sigue dentro de la pantalla.
        val lupa = regla.onNodeWithContentDescription("Buscar en el archivo")
        lupa.assertIsDisplayed()
        assertTrue(lupa.fetchSemanticsNode().boundsInRoot.right <= limite)
        lupa.performClick()
        regla.onNodeWithContentDescription("Volver al inicio").performClick()
        assertEquals(listOf("leer", "ajustes", "analisis", "herramientas", "buscar", "volver"), pulsados)
    }

    @Test
    fun KOla5_android_ronda2_toqueQueFrenaLaInerciaNoAlternaBarras() {
        // P2: un toque que detiene el desplazamiento por inercia no oculta las barras.
        lineas = 3000
        mostrarLectura()
        regla.mainClock.autoAdvance = false
        regla.onNodeWithTag("lista_lineas").performTouchInput { swipeUp(durationMillis = 80) }
        regla.mainClock.advanceTimeByFrame()
        regla.onNodeWithTag("lista_lineas").performTouchInput { click(center) }
        regla.mainClock.autoAdvance = true
        regla.waitForIdle()
        regla.onNodeWithTag("barra_superior_lectura").assertIsDisplayed()
        regla.onNodeWithTag("barra_inferior_lectura").assertIsDisplayed()
        // Con la lista quieta (pasado el margen de R1), el mismo toque sí oculta las barras.
        Thread.sleep(MARGEN_TOQUE_TRAS_DESPLAZAMIENTO_MS + 200)
        regla.onNodeWithTag("area_lectura").performClick()
        regla.waitForIdle()
        regla.onAllNodesWithTag("barra_superior_lectura").assertCountEquals(0)
    }

    @Test
    fun KOla5_android_ronda2_ayudaDeRecientesSiempreVisible() {
        // P3: el "(i)" está junto al título también con la lista llena.
        regla.setContent {
            VisorDeTextoTheme { PantallaInicio(listOf(reciente("a.txt", "TXT")), {}, {}, {}) }
        }
        regla.onNodeWithContentDescription("Información sobre Archivos recientes").assertIsDisplayed().performClick()
        regla.onNodeWithText(TextosAyuda.RECIENTES.corto).assertIsDisplayed()
        regla.onAllNodesWithText(TEXTO_RECIENTES_VACIO).assertCountEquals(0)
    }

    @Test
    fun KOla5_android_ronda2_atrasConBusquedaYBarrasOcultasMuestraLasBarras() {
        // P5: Atrás no cierra un panel invisible; primero vuelve a mostrar las barras.
        mostrarLectura()
        regla.onNodeWithContentDescription("Buscar en el archivo").performClick()
        regla.onNodeWithTag("campo_ir_a_linea").assertExists()
        regla.onNodeWithTag("area_lectura").performClick()
        regla.waitForIdle()
        regla.onAllNodesWithTag("barra_superior_lectura").assertCountEquals(0)
        Espresso.pressBack()
        regla.waitForIdle()
        regla.onNodeWithTag("barra_superior_lectura").assertIsDisplayed()
        regla.onNodeWithTag("campo_ir_a_linea").assertIsDisplayed()
        // El segundo Atrás ya cierra el panel, que ahora sí se ve.
        Espresso.pressBack()
        regla.waitForIdle()
        regla.onAllNodesWithTag("campo_ir_a_linea").assertCountEquals(0)
    }

    @Test
    fun KOla5_android_ronda2_franjaDeLineasSoloMientrasSeIndexa() {
        // b: "Total: N líneas" ya no ocupa la barra; mientras se indexa se ve el progreso.
        completo = false
        lineas = 40
        mostrarLectura()
        regla.onNodeWithText("Indexando… 40 líneas encontradas").assertIsDisplayed()
        regla.runOnIdle { completo = true }
        regla.waitForIdle()
        regla.onAllNodesWithText("Indexando", substring = true).assertCountEquals(0)
        regla.onAllNodesWithText("Total:", substring = true).assertCountEquals(0)
    }

    @Test
    fun KOla5_android_ronda2_anchoDeNumerosEstableMientrasSeIndexa() {
        // P6: el ancho de la columna de números no cambia mientras crecen las líneas conocidas.
        codigo = true
        completo = false
        lineas = 9
        mostrarLectura()
        val ancho1 = regla.onAllNodesWithTag("numero_linea", useUnmergedTree = true)[0].fetchSemanticsNode().size.width
        regla.runOnIdle { lineas = 120 }
        regla.waitForIdle()
        val ancho2 = regla.onAllNodesWithTag("numero_linea", useUnmergedTree = true)[0].fetchSemanticsNode().size.width
        assertEquals(ancho1, ancho2)
    }

    @Test
    fun KOla5_android_ronda2_codigoSinAjusteSeDesplazaConNumerosFijos() {
        // a: con "Ajustar líneas largas en código" apagado, la línea larga ocupa una sola línea, se
        // recorre en horizontal y el número de línea no se mueve.
        codigo = true
        largas = true
        ajustar = false
        lineas = 30
        mostrarLectura()
        val numero = regla.onAllNodesWithTag("numero_linea", useUnmergedTree = true)[0]
        val texto = regla.onAllNodesWithTag("texto_sin_ajuste", useUnmergedTree = true)[0]
        val altoNumero = numero.fetchSemanticsNode().size.height
        assertEquals(altoNumero, texto.fetchSemanticsNode().size.height)
        val izquierdaNumero = numero.fetchSemanticsNode().boundsInRoot.left
        val izquierdaTexto = texto.fetchSemanticsNode().boundsInRoot.left
        regla.onNodeWithTag("lista_lineas").performTouchInput { swipeLeft() }
        regla.waitForIdle()
        assertEquals(izquierdaNumero, numero.fetchSemanticsNode().boundsInRoot.left, 1f)
        assertTrue(texto.fetchSemanticsNode().boundsInRoot.left < izquierdaTexto - 50f)
        // Con el interruptor encendido vuelve el ajuste de línea de siempre.
        regla.runOnIdle { ajustar = true }
        regla.waitForIdle()
        regla.onAllNodesWithTag("texto_sin_ajuste", useUnmergedTree = true).assertCountEquals(0)
        regla.onAllNodesWithTag("numero_linea", useUnmergedTree = true)[0].assertExists()
    }

    @Test
    fun KOla5_android_ronda2_interruptorAjustarCodigoEnElPanel() {
        var ajustarCodigo by mutableStateOf(false)
        regla.setContent {
            VisorDeTextoTheme {
                PanelAjustesLectura(
                    ajustes = AjustesLectura(), onCambio = {}, onCerrar = {},
                    ajustarCodigo = ajustarCodigo, onAjustarCodigo = { ajustarCodigo = it },
                )
            }
        }
        regla.onNodeWithTag("interruptor_ajustar_codigo").performScrollTo().assertIsOff().performClick()
        assertTrue(ajustarCodigo)
    }

    @Test
    fun KOla5_android_ronda3_toqueJustoTrasDeslizarRapidoNoAlternaBarras() {
        // R1: deslizar rápido y tocar enseguida (la inercia ya terminó o está por terminar) no alterna
        // las barras; con la vista quieta un rato, el toque sí las alterna.
        lineas = 3000
        mostrarLectura()
        regla.onNodeWithTag("lista_lineas").performTouchInput { swipeUp(durationMillis = 60) }
        regla.onNodeWithTag("lista_lineas").performTouchInput { click(center) }
        regla.waitForIdle()
        regla.onNodeWithTag("barra_superior_lectura").assertIsDisplayed()
        regla.onNodeWithTag("barra_inferior_lectura").assertIsDisplayed()
        Thread.sleep(MARGEN_TOQUE_TRAS_DESPLAZAMIENTO_MS + 200)
        regla.onNodeWithTag("lista_lineas").performTouchInput { click(center) }
        regla.waitForIdle()
        regla.onAllNodesWithTag("barra_superior_lectura").assertCountEquals(0)
    }

    /** Desliza a la izquierda hasta que el texto de la fila [indice] deja de moverse. */
    private fun desplazarAlFinalHorizontal(indice: Int) {
        var anterior = Float.NaN
        repeat(60) {
            // positionInRoot no se recorta al área visible (boundsInRoot sí).
            val izquierda = regla.onAllNodesWithTag("texto_sin_ajuste", useUnmergedTree = true)[indice]
                .fetchSemanticsNode().positionInRoot.x
            if (izquierda == anterior) return
            anterior = izquierda
            regla.onNodeWithTag("lista_lineas").performTouchInput { swipeLeft() }
            regla.waitForIdle()
        }
    }

    /** Bordes completos (sin recortar al área visible) y layout del texto de la fila [indice]. */
    private fun layoutDe(indice: Int): Pair<androidx.compose.ui.geometry.Rect, TextLayoutResult> {
        val nodo = regla.onAllNodesWithTag("texto_sin_ajuste", useUnmergedTree = true)[indice].fetchSemanticsNode()
        val resultados = mutableListOf<TextLayoutResult>()
        nodo.config[SemanticsActions.GetTextLayoutResult].action?.invoke(resultados)
        val p = nodo.positionInRoot
        val bordes = androidx.compose.ui.geometry.Rect(p.x, p.y, p.x + nodo.size.width, p.y + nodo.size.height)
        return bordes to resultados.first()
    }

    @Test
    fun KOla5_android_ronda3_finDeLineasLargasVisibleAlDesplazarAlFinal() {
        // R2: el ancho se mide con el texto real (espaciado entre letras, CJK, emoji, tabulaciones): al
        // llegar al final del desplazamiento horizontal, el último carácter de cada línea se ve.
        codigo = true
        ajustar = false
        lineas = 3
        textosPropios = { n ->
            when (n) {
                1L -> "inicio\tmedio\t" + "abcdefghij".repeat(40) + "FIN1"
                2L -> "漢字かな".repeat(60) + "😀FIN2"
                else -> "corta"
            }
        }
        mostrarLectura()
        val lista = regla.onNodeWithTag("lista_lineas").fetchSemanticsNode()
        val derechaVista = regla.onNodeWithTag("area_lectura").fetchSemanticsNode().boundsInRoot.right
        for (indice in 0..1) {
            desplazarAlFinalHorizontal(indice)
            val (bordes, layout) = layoutDe(indice)
            val finTexto = layout.multiParagraph.getLineRight(0)
            // El texto no quedó recortado por un contenedor angosto...
            assertTrue("fila $indice recortada: ${bordes.width} < $finTexto", bordes.width >= finTexto - 1f)
            // ...y su final está dentro de la pantalla.
            assertTrue(
                "fila $indice: el final (${bordes.left + finTexto}) queda fuera de $derechaVista",
                bordes.left + finTexto <= derechaVista + 1f,
            )
            assertTrue(lista.boundsInRoot.width > 0f)
        }
        regla.onAllNodesWithTag("marca_linea_cortada", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun KOla5_android_ronda3_lineaMasAnchaQueElTopeMuestraLaMarca() {
        // R7: una línea que no cabe en el tope de ancho se marca como cortada.
        codigo = true
        ajustar = false
        lineas = 2
        textosPropios = { n -> if (n == 1L) "漢".repeat(4096) else "corta" }
        mostrarLectura()
        regla.onAllNodesWithTag("marca_linea_cortada", useUnmergedTree = true).assertCountEquals(1)
        desplazarAlFinalHorizontal(0)
        regla.onAllNodesWithTag("marca_linea_cortada", useUnmergedTree = true)[0].assertIsDisplayed()
    }

    @Test
    fun KOla5_android_ronda3_resultadoDeBusquedaSeVeEnCodigoSinAjuste() {
        // R6: al saltar a una coincidencia lejos del comienzo de la línea, se desplaza en horizontal.
        codigo = true
        ajustar = false
        lineas = 3
        textosPropios = { n -> if (n == 2L) "x".repeat(500) + "AGUJA" + "y".repeat(50) else "línea $n" }
        mostrarLectura()
        regla.onNodeWithContentDescription("Buscar en el archivo").performClick()
        regla.onAllNodes(hasSetTextAction())[0].performTextInput("AGUJA")
        regla.onNodeWithText("Buscar").performClick()
        regla.runOnIdle { busqueda = EstadoBusqueda.Encontrada(linea = 2, offset = 509) }
        regla.waitForIdle()
        val (bordes, layout) = layoutDe(1)
        val inicio = bordes.left + layout.multiParagraph.getHorizontalPosition(500, true)
        val fin = bordes.left + layout.multiParagraph.getHorizontalPosition(505, true)
        val derechaVista = regla.onNodeWithTag("area_lectura").fetchSemanticsNode().boundsInRoot.right
        val derechaNumero = regla.onAllNodesWithTag("numero_linea", useUnmergedTree = true)[1]
            .fetchSemanticsNode().boundsInRoot.right
        assertTrue("la coincidencia empieza en $inicio, tapada por el número ($derechaNumero)", inicio >= derechaNumero)
        assertTrue("la coincidencia termina en $fin, fuera de la vista ($derechaVista)", fin <= derechaVista)
    }
}