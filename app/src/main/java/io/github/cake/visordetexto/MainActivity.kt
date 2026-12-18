package io.github.cake.visordetexto

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider
import io.github.cake.visordetexto.android.CrearDocumentoConMime
import io.github.cake.visordetexto.android.PreferenciaTema
import io.github.cake.visordetexto.core.AjustesLectura
import io.github.cake.visordetexto.core.Codificacion
import io.github.cake.visordetexto.core.DatosIntentEntrada
import io.github.cake.visordetexto.core.EstadoBusqueda
import io.github.cake.visordetexto.core.Linea
import io.github.cake.visordetexto.core.MAX_CARACTERES_BIONICA
import io.github.cake.visordetexto.core.TipoArchivo
import io.github.cake.visordetexto.core.coloresAltoContraste
import io.github.cake.visordetexto.core.extraerUriDesdeIntent
import io.github.cake.visordetexto.core.formatearTamano
import io.github.cake.visordetexto.core.limiteBionica
import io.github.cake.visordetexto.core.rangosNegrita
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.nombreSalida
import io.github.cake.visordetexto.core.documento.opcionesConversion
import io.github.cake.visordetexto.ui.BarraBusqueda
import io.github.cake.visordetexto.ui.ContenidoDocumento
import io.github.cake.visordetexto.ui.ControlesNarrador
import io.github.cake.visordetexto.ui.EntradaHerramienta
import io.github.cake.visordetexto.ui.DialogoDescartarCambios
import io.github.cake.visordetexto.ui.PanelMetadatos
import io.github.cake.visordetexto.ui.PantallaEditor
import io.github.cake.visordetexto.ui.RutaVista
import io.github.cake.visordetexto.ui.entradasHerramientas
import io.github.cake.visordetexto.ui.mimeDe
import io.github.cake.visordetexto.ui.nombreConSufijo
import io.github.cake.visordetexto.ui.DialogoAvisoPdf
import io.github.cake.visordetexto.ui.LogoGafas
import io.github.cake.visordetexto.ui.BotonAnalisis
import io.github.cake.visordetexto.ui.MenuConvertir
import io.github.cake.visordetexto.ui.PanelAnalisis
import io.github.cake.visordetexto.ui.PanelAjustesLectura
import io.github.cake.visordetexto.ui.theme.Tema
import io.github.cake.visordetexto.ui.theme.VisorDeTextoTheme
import io.github.cake.visordetexto.ui.theme.esTemaOscuro
import io.github.cake.visordetexto.ui.theme.familiaDe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.charset.Charset

private const val SUFIJO_TRUNCADA = "… [línea truncada]"

/** K-35: esquinas de botones; ninguna esquina de la app supera 8 dp. */
private val FormaControl = RoundedCornerShape(4.dp)

/** K-35: altura de la barra superior. */
private val ALTO_BARRA_SUPERIOR = 56.dp

private const val MENSAJE_BUSQUEDA_NO_DISPONIBLE = "Búsqueda no disponible para esta codificación"
private val CHARSET_WINDOWS_1252: Charset = Charset.forName("windows-1252")

/**
 * K-17b / I5: charset con el que se busca según la detección de K-15, o null si la búsqueda no está
 * disponible.
 *  - [informacion] null: la detección aún no terminó -> UTF-8 provisional (único caso permitido).
 *  - terminó sin análisis válido (analisis == null) o con un tipo que no es texto -> null.
 *  - UTF-8 y UTF-8 con BOM -> UTF-8; Windows-1252 -> windows-1252; UTF-16LE/BE o sin codificación -> null.
 */
internal fun charsetDeBusqueda(informacion: InformacionArchivo?): Charset? {
    if (informacion == null) return Charsets.UTF_8
    val deteccion = informacion.analisis?.deteccion ?: return null
    if (deteccion.tipo != TipoArchivo.TEXTO) return null
    return when (deteccion.codificacion) {
        Codificacion.UTF8, Codificacion.UTF8_CON_BOM -> Charsets.UTF_8
        Codificacion.WINDOWS_1252 -> CHARSET_WINDOWS_1252
        Codificacion.UTF16LE, Codificacion.UTF16BE, null -> null
    }
}

class MainActivity : ComponentActivity() {
    private lateinit var visor: VisorViewModel
    private lateinit var ajustesVm: AjustesViewModel
    private lateinit var preferenciaTema: PreferenciaTema
    private lateinit var documentoVm: DocumentoViewModel
    private lateinit var pdfVm: VisorPdfViewModel
    private lateinit var narradorVm: NarradorViewModel
    private lateinit var metadatosVm: MetadatosViewModel
    private lateinit var edicionVm: EdicionViewModel

    /**
     * K-44: punto único de apertura (selector e intents). El enrutador decide si el archivo va al
     * visor de texto de siempre, al visor de PDF o a la vista de bloques.
     */
    private fun abrirDocumento(uri: Uri?) {
        // K-24: con cambios sin guardar en el editor se pide confirmación antes de abrir otro archivo.
        if (uri != null && edicionVm.hayCambios()) {
            edicionVm.pedirConfirmacionAbrir(uri)
            return
        }
        // Abrir otro archivo cierra el editor, detiene la narración y cierra el panel de metadatos del anterior.
        edicionVm.cerrar()
        narradorVm.detener()
        metadatosVm.cerrar()
        documentoVm.abrir(
            uri,
            alTexto = visor::abrirArchivo,
            alPdf = pdfVm::abrir,
            alSalirDeTexto = visor::cerrarArchivo,
            alSalirDePdf = pdfVm::cerrar,
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        visor = ViewModelProvider(this)[VisorViewModel::class.java]
        documentoVm = ViewModelProvider(this)[DocumentoViewModel::class.java]
        pdfVm = ViewModelProvider(this)[VisorPdfViewModel::class.java]
        narradorVm = ViewModelProvider(this)[NarradorViewModel::class.java]
        metadatosVm = ViewModelProvider(this)[MetadatosViewModel::class.java]
        edicionVm = ViewModelProvider(this)[EdicionViewModel::class.java]
        // K-18: ajustes de lectura, en su propio ViewModel (no toca la gestión de sesiones de K-04b/K-15).
        ajustesVm = ViewModelProvider(this)[AjustesViewModel::class.java]
        // K-35: el modo de tema vive en su propia preferencia (no toca AjustesLectura ni core/).
        preferenciaTema = PreferenciaTema(this)
        // Tras una rotación savedInstanceState != null: el ViewModel ya tiene el archivo abierto.
        if (savedInstanceState == null) {
            procesarIntentExterno(intent)
        }
        setContent {
            // K-35: tras rotar o reabrir se vuelve a leer de las preferencias; el cambio desde el panel
            // actualiza este estado (efecto inmediato, sin reiniciar) y además se guarda.
            var tema by remember { mutableStateOf(preferenciaTema.cargar()) }
            val oscuro = esTemaOscuro(tema)

            // Barras del sistema coherentes con el tema elegido (no con el del sistema): íconos claros
            // sobre fondo oscuro e íconos oscuros sobre fondo claro. Las barras son transparentes y la
            // app pinta detrás de ellas (ver BarraSuperior y BarraEstado).
            DisposableEffect(oscuro) {
                val transparente = android.graphics.Color.TRANSPARENT
                val estilo = if (oscuro) {
                    SystemBarStyle.dark(transparente)
                } else {
                    SystemBarStyle.light(transparente, transparente)
                }
                enableEdgeToEdge(statusBarStyle = estilo, navigationBarStyle = estilo)
                onDispose { }
            }

            VisorDeTextoTheme(tema = tema) {
                // Los márgenes del sistema los resuelve PantallaVisor, para que las barras pinten bajo ellos.
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    contentWindowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
                ) { _ ->
                    VisorApp(
                        visor = visor,
                        ajustesVm = ajustesVm,
                        documentoVm = documentoVm,
                        pdfVm = pdfVm,
                        narradorVm = narradorVm,
                        metadatosVm = metadatosVm,
                        edicionVm = edicionVm,
                        onAbrirUri = ::abrirDocumento,
                        tema = tema,
                        onTemaCambio = { nuevo ->
                            tema = nuevo
                            preferenciaTema.guardar(nuevo)
                        },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        procesarIntentExterno(intent)
    }

    /** Apertura desde otras apps (K-08 / RF-13): extrae la URI y llama a abrirArchivo. */
    private fun procesarIntentExterno(intent: Intent?) {
        val accion = intent?.action
        if (accion != Intent.ACTION_VIEW && accion != Intent.ACTION_SEND) return

        val streamUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        val clipUri: Uri? = intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri

        val uriTexto = extraerUriDesdeIntent(
            DatosIntentEntrada(
                accion = accion,
                uriVista = intent.data?.toString(),
                uriEnvio = streamUri?.toString(),
                uriClip = clipUri?.toString(),
            )
        )
        val uriResuelta = uriTexto?.let { runCatching { Uri.parse(it) }.getOrNull() }
        abrirDocumento(uriResuelta)
    }
}

/** Conecta el ViewModel con la pantalla y con el selector de documentos del sistema. */
@Composable
private fun VisorApp(
    visor: VisorViewModel,
    ajustesVm: AjustesViewModel,
    documentoVm: DocumentoViewModel,
    pdfVm: VisorPdfViewModel,
    narradorVm: NarradorViewModel,
    metadatosVm: MetadatosViewModel,
    edicionVm: EdicionViewModel,
    onAbrirUri: (Uri) -> Unit,
    tema: Tema,
    onTemaCambio: (Tema) -> Unit,
    modifier: Modifier = Modifier,
) {
    val estado by visor.estado.collectAsState()
    val ajustes by ajustesVm.ajustes.collectAsState()
    val estadoBusqueda by visor.estadoBusqueda.collectAsState()
    val estadoDoc by documentoVm.estado.collectAsState()
    val mensajeDoc by documentoVm.mensaje.collectAsState()
    val selector = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        // Si se cancela el selector, uri es null y no pasa nada.
        if (uri != null) {
            onAbrirUri(uri)
        }
    }

    // K-44: guardar una conversión. Un selector por formato (CreateDocument fija el MIME al crearse).
    val guardarTxt = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) documentoVm.guardar(uri, FormatoDocumento.TXT)
    }
    val guardarMd = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { uri ->
        if (uri != null) documentoVm.guardar(uri, FormatoDocumento.MD)
    }
    val guardarPdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) documentoVm.guardar(uri, FormatoDocumento.PDF)
    }
    var avisoPdfVisible by rememberSaveable { mutableStateOf(false) }
    val listo = estadoDoc as? EstadoDocumento.Listo
    val lanzarGuardado: (FormatoDocumento) -> Unit = { formato ->
        val sugerido = nombreSalida(listo?.nombre, formato)
        when (formato) {
            FormatoDocumento.TXT -> guardarTxt.launch(sugerido)
            FormatoDocumento.MD -> guardarMd.launch(sugerido)
            FormatoDocumento.PDF -> guardarPdf.launch(sugerido)
            else -> Unit
        }
    }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(mensajeDoc) {
        mensajeDoc?.let {
            snackbar.showSnackbar(it)
            documentoVm.mensajeMostrado()
        }
    }

    // K-ola3: menú "Más herramientas" (narrador K-23, reparar caracteres K-16, metadatos K-19).
    val archivo by documentoVm.archivo.collectAsState()
    val hayOriginalReparado by documentoVm.hayOriginalReparado.collectAsState()
    val estadoNarrador by narradorVm.estado.collectAsState()
    val velocidadNarrador by narradorVm.velocidadActual.collectAsState()
    val avisoNarrador by narradorVm.aviso.collectAsState()
    val estadoMetadatos by metadatosVm.estado.collectAsState()
    val mensajeMetadatos by metadatosVm.mensaje.collectAsState()
    val estadoLista = rememberLazyListState()
    val guardarReparado = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) documentoVm.repararTxt(uri)
    }
    val guardarCopiaSinMetadatos = rememberLauncherForActivityResult(CrearDocumentoConMime()) { uri ->
        if (uri != null) metadatosVm.guardarCopia(uri)
    }
    LaunchedEffect(mensajeMetadatos) {
        mensajeMetadatos?.let {
            snackbar.showSnackbar(it)
            metadatosVm.mensajeMostrado()
        }
    }
    LaunchedEffect(avisoNarrador) {
        avisoNarrador?.let {
            snackbar.showSnackbar(it)
            narradorVm.avisoMostrado()
        }
    }
    // K-24 / K-25: editor mínimo con copia y revisión ortográfica.
    val estadoEdicion by edicionVm.estado.collectAsState()
    val estadoOrtografia by edicionVm.ortografia.collectAsState()
    val mensajeEdicion by edicionVm.mensaje.collectAsState()
    val abrirPendiente by edicionVm.abrirPendiente.collectAsState()
    val guardando by edicionVm.guardando.collectAsState()
    val alcanceEdicion = rememberCoroutineScope()
    val guardarCopiaEditada = rememberLauncherForActivityResult(CrearDocumentoConMime()) { uri ->
        if (uri != null) edicionVm.guardarCopia(uri) else edicionVm.cancelarGuardado()
    }
    LaunchedEffect(mensajeEdicion) {
        mensajeEdicion?.let {
            snackbar.showSnackbar(it)
            edicionVm.mensajeMostrado()
        }
    }
    LaunchedEffect(estadoEdicion) {
        val e = estadoEdicion
        if (e is EstadoEdicion.NoEditable) {
            // El Snackbar va en otro alcance: cerrar() cambia el estado y cancelaría este efecto.
            edicionVm.cerrar()
            alcanceEdicion.launch { snackbar.showSnackbar(e.mensaje) }
        }
    }
    abrirPendiente?.let { uriPendiente ->
        DialogoDescartarCambios(
            alDescartar = {
                edicionVm.cerrar()
                onAbrirUri(uriPendiente)
            },
            alSeguirEditando = edicionVm::cancelarAbrirPendiente,
        )
    }
    val rutaVista = when {
        estadoDoc is EstadoDocumento.Pdf -> RutaVista.PDF
        estadoDoc is EstadoDocumento.Listo -> RutaVista.BLOQUES
        // Sin lista de líneas (cargando, error, vacío) no hay nada que leer en voz alta ni reparar.
        estadoDoc is EstadoDocumento.Texto && estado.mostrandoLineas -> RutaVista.TEXTO
        else -> RutaVista.OTRA
    }
    val entradasMenu = archivo?.let { entradasHerramientas(rutaVista, it.formato, hayOriginalReparado) }.orEmpty()
    val menuHerramientas: (@Composable () -> Unit)? = if (entradasMenu.isEmpty()) {
        null
    } else {
        {
            MenuMasHerramientas(entradasMenu) { entrada ->
                val actual = archivo
                when (entrada) {
                    EntradaHerramienta.LEER_EN_VOZ_ALTA ->
                        if (rutaVista == RutaVista.BLOQUES) {
                            listo?.let { narradorVm.narrarDocumento(it.documento) }
                        } else {
                            // TXT: desde la primera línea visible, leyendo en flujo (sin cargar todo el archivo).
                            narradorVm.narrarLineas(visor.lineasDesde(estadoLista.firstVisibleItemIndex + 1L))
                        }
                    EntradaHerramienta.REPARAR_CARACTERES ->
                        if (rutaVista == RutaVista.BLOQUES) {
                            narradorVm.detener()
                            documentoVm.repararCaracteres()
                        } else {
                            guardarReparado.launch(nombreConSufijo(actual?.nombre, FormatoDocumento.TXT, "_reparado"))
                        }
                    EntradaHerramienta.DESHACER_REPARACION -> {
                        narradorVm.detener()
                        documentoVm.deshacerReparacion()
                    }
                    EntradaHerramienta.METADATOS -> actual?.let { metadatosVm.abrir(it) }
                    EntradaHerramienta.EDITAR -> actual?.let {
                        narradorVm.detener()
                        edicionVm.abrir(it)
                    }
                }
            }
        }
    }
    val informeAbierto = estadoMetadatos
    if (informeAbierto != null) {
        PanelMetadatos(
            estado = informeAbierto,
            alGuardarCopia = {
                val a = archivo
                val formato = a?.formato
                if (a != null && formato != null) {
                    guardarCopiaSinMetadatos.launch(mimeDe(formato) to nombreConSufijo(a.nombre, formato, "_sin_metadatos"))
                }
            },
            alCerrar = metadatosVm::cerrar,
        )
    }
    if (avisoPdfVisible) {
        // K-44 A7: el aviso de fidelidad va SIEMPRE antes de abrir el selector de guardado del PDF.
        DialogoAvisoPdf(
            alContinuar = {
                avisoPdfVisible = false
                lanzarGuardado(FormatoDocumento.PDF)
            },
            alCancelar = { avisoPdfVisible = false },
        )
    }
    val altoContraste = if (ajustes.altoContraste) coloresAltoContraste(esTemaOscuro(tema)) else null
    val contenidoAlterno: (@Composable () -> Unit)? = if (estadoDoc is EstadoDocumento.Texto) {
        null
    } else {
        {
            ContenidoDocumento(
                estado = estadoDoc,
                ajustes = ajustes,
                visorPdf = pdfVm,
                alAbrirComoTexto = { uri -> documentoVm.abrirComoTexto(uri, visor::abrirArchivo) },
                colorTexto = altoContraste?.let { Color(it.texto) } ?: Color.Unspecified,
                colorFondo = altoContraste?.let { Color(it.fondo) } ?: Color.Unspecified,
            )
        }
    }
    val opciones = listo?.let { opcionesConversion(it.formato) }.orEmpty()
    val menuConvertir: (@Composable () -> Unit)? = if (opciones.isEmpty()) {
        null
    } else {
        {
            MenuConvertir(opciones) { formato ->
                if (formato == FormatoDocumento.PDF) avisoPdfVisible = true else lanzarGuardado(formato)
            }
        }
    }
    // K-07r: botón y panel "Análisis". El panel solo existe con un resultado; no bloquea la vista.
    val estadoAnalisis by documentoVm.analisis.collectAsState()
    var panelAnalisisVisible by rememberSaveable { mutableStateOf(false) }
    val botonAnalisis: (@Composable () -> Unit)? = if (estadoAnalisis is EstadoAnalisis.Inactivo) {
        null
    } else {
        { BotonAnalisis(estadoAnalisis) { panelAnalisisVisible = true } }
    }
    val resultadoAnalisis = (estadoAnalisis as? EstadoAnalisis.Listo)?.resultado
    LaunchedEffect(resultadoAnalisis == null) {
        // Un panel abierto no debe reaparecer con el análisis del archivo siguiente.
        if (resultadoAnalisis == null) panelAnalisisVisible = false
    }
    if (panelAnalisisVisible && resultadoAnalisis != null) {
        PanelAnalisis(resultadoAnalisis) { panelAnalisisVisible = false }
    }
    Box(modifier = modifier.fillMaxSize()) {
    val editando = estadoEdicion as? EstadoEdicion.Editando
    ConmutadorEditorVisor(
        editando = editando != null,
        editor = {
        if (editando != null) key(editando.uri) {
        PantallaEditor(
            nombre = editando.nombre,
            avisos = editando.avisos,
            textoInicial = edicionVm.textoActual,
            ortografia = estadoOrtografia,
            reemplazos = edicionVm.reemplazos,
            hayCambios = edicionVm::hayCambios,
            alCambiarTexto = edicionVm::textoCambiado,
            alGuardarCopia = {
                // La copia se serializa ANTES del selector: si el texto se rechaza no se crea ningún archivo.
                if (edicionVm.pedirGuardado()) {
                    guardarCopiaEditada.launch(
                        mimeDe(editando.formato) to nombreConSufijo(editando.nombre, editando.formato, "_editado"),
                    )
                }
            },
            alRevisarOrtografia = edicionVm::revisarOrtografia,
            alAplicarSugerencia = edicionVm::aplicarSugerencia,
            alIgnorar = edicionVm::ignorar,
            alCerrarOrtografia = edicionVm::cerrarOrtografia,
            alCerrar = edicionVm::cerrar,
            guardando = guardando,
            alReemplazoRechazado = edicionVm::reemplazoRechazado,
        )
        }
        },
        visor = {
    PantallaVisor(
        contenidoAlterno = contenidoAlterno,
        menuConvertir = menuConvertir,
        botonAnalisis = botonAnalisis,
        menuHerramientas = menuHerramientas,
        estadoLista = estadoLista,
        estado = estado,
        onAbrir = { selector.launch(arrayOf("*/*")) },
        resolverSalto = visor::resolverSalto,
        obtenerLinea = visor::obtenerLinea,
        lineaEnCache = visor::lineaEnCache,
        prepararSalto = visor::prepararSalto,
        ajustes = ajustes,
        onAjustesCambio = ajustesVm::actualizar,
        tema = tema,
        onTemaCambio = onTemaCambio,
        estadoBusqueda = estadoBusqueda,
        onBuscar = visor::buscarTexto,
        onSiguiente = visor::siguienteCoincidencia,
        onCancelarBusqueda = visor::cancelarBusqueda,
        onReiniciarBusqueda = visor::reiniciarBusqueda,
    )
        },
    )
    if (estadoEdicion is EstadoEdicion.Cargando) {
        CircularProgressIndicator(
            modifier = Modifier
                .align(Alignment.Center)
                .semantics { contentDescription = "Cargando el editor" },
        )
    }
    // Controles del narrador sobre el Snackbar; solo se dibujan mientras el estado no es Inactivo ni Listo.
    Column(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .then(if (editando != null) Modifier.imePadding() else Modifier),
    ) {
        ControlesNarrador(
            estado = estadoNarrador,
            alPausar = narradorVm::pausar,
            alReanudar = narradorVm::reanudar,
            alDetener = narradorVm::detener,
            alCambiarVelocidad = narradorVm::velocidad,
            velocidad = velocidadNarrador,
        )
        SnackbarHost(hostState = snackbar)
    }
    }
}

/**
 * Alterna entre el editor y el visor. El visor vive dentro de un SaveableStateProvider: al abrir el
 * editor su estado local (búsqueda y su consulta, último resultado desplazado, desplazamiento del texto,
 * paneles de Información y Ajustes) se guarda y se restaura al volver, en vez de perderse.
 */
@Composable
internal fun ConmutadorEditorVisor(
    editando: Boolean,
    editor: @Composable () -> Unit,
    visor: @Composable () -> Unit,
) {
    val almacen = rememberSaveableStateHolder()
    if (editando) {
        editor()
    } else {
        almacen.SaveableStateProvider("visor") { visor() }
    }
}

@Composable
fun PantallaVisor(
    estado: EstadoVisor,
    onAbrir: () -> Unit,
    resolverSalto: (String) -> ResultadoSalto,
    obtenerLinea: (Int, Long) -> Linea?,
    lineaEnCache: (Int, Long) -> Linea?,
    prepararSalto: (Int, Long) -> Unit,
    ajustes: AjustesLectura = AjustesLectura(),
    onAjustesCambio: ((AjustesLectura) -> AjustesLectura) -> Unit = {},
    tema: Tema = Tema.SISTEMA,
    onTemaCambio: (Tema) -> Unit = {},
    estadoBusqueda: EstadoBusqueda = EstadoBusqueda.Inactiva,
    onBuscar: (String, Charset, Boolean) -> Unit = { _, _, _ -> },
    onSiguiente: () -> Unit = {},
    onCancelarBusqueda: () -> Unit = {},
    onReiniciarBusqueda: () -> Unit = {},
    modifier: Modifier = Modifier,
    // K-44: si no es null, reemplaza al visor de texto (PDF, vista de bloques, error o cargando).
    contenidoAlterno: (@Composable () -> Unit)? = null,
    // K-44: botón "Convertir" de la barra superior (null = oculto).
    menuConvertir: (@Composable () -> Unit)? = null,
    // K-07r: botón "Análisis" de la barra superior (null = oculto).
    botonAnalisis: (@Composable () -> Unit)? = null,
    // K-ola3: menú "Más herramientas" de la barra superior (null = oculto).
    menuHerramientas: (@Composable () -> Unit)? = null,
    // K-ola3: estado de la lista, elevado para saber cuál es la primera línea visible (narrador).
    estadoLista: LazyListState = rememberLazyListState(),
) {
    val textoActivo = contenidoAlterno == null
    var campo by rememberSaveable { mutableStateOf("") }
    var mensaje by rememberSaveable { mutableStateOf<String?>(null) }
    var sesionVista by rememberSaveable { mutableIntStateOf(0) }
    // K-15: guardado con rememberSaveable para que el panel siga abierto al rotar la pantalla.
    var mostrarInformacion by rememberSaveable { mutableStateOf(false) }
    // K-18: igual que el panel de K-15, guardado con rememberSaveable para que siga abierto al rotar.
    var mostrarAjustes by rememberSaveable { mutableStateOf(false) }
    val desplazamientoTexto = rememberScrollState()
    val alcance = rememberCoroutineScope()
    var saltoEnCurso by remember { mutableStateOf<Job?>(null) }
    // La sesión vigente, siempre al día: un salto tardío la compara con la que lo inició.
    val sesionVigente by rememberUpdatedState(estado.sesionId)

    // K-17b (I7): consulta, opción y visibilidad del panel sobreviven a la rotación. El estado de la
    // búsqueda propiamente dicho vive en el ViewModel.
    var consultaBusqueda by rememberSaveable { mutableStateOf("") }
    var ignorarMayusculas by rememberSaveable { mutableStateOf(false) }
    var mostrarBusqueda by rememberSaveable { mutableStateOf(false) }
    // Offset del último resultado ya desplazado: impide repetir el salto al recomponer o rotar.
    var ultimoResultadoDesplazado by rememberSaveable { mutableStateOf<Long?>(null) }
    // Sesión en la que se lanzó la búsqueda vigente: un resultado solo desplaza si es de la sesión actual.
    var sesionDeBusqueda by rememberSaveable { mutableIntStateOf(0) }
    // Huella (opción|consulta) de la solicitud en curso, para no lanzar dos veces la misma.
    var solicitudEnCurso by rememberSaveable { mutableStateOf<String?>(null) }

    // Hay información que mostrar si se abrió (o se está abriendo) un archivo sin error.
    val hayArchivo = textoActivo &&
        estado.sesionId > 0 &&
        !estado.error &&
        !estado.cargando

    // Al abrir un archivo distinto: volver al inicio y limpiar el mensaje. La comparación con
    // sesionVista (guardada) evita volver al inicio al rotar la pantalla.
    LaunchedEffect(estado.sesionId) {
        if (estado.sesionId != sesionVista) {
            sesionVista = estado.sesionId
            mensaje = null
            // Un salto pendiente del archivo anterior no debe desplazar el nuevo.
            saltoEnCurso?.cancel()
            // K-17b: el ViewModel ya reinició el controlador en abrirArchivo; aquí se limpia la parte de la UI.
            consultaBusqueda = ""
            mostrarBusqueda = false
            ultimoResultadoDesplazado = null
            sesionDeBusqueda = 0
            solicitudEnCurso = null
            onReiniciarBusqueda()
            estadoLista.scrollToItem(0)
            desplazamientoTexto.scrollTo(0)
        }
    }

    // Si ya no hay archivo válido (p. ej. una apertura posterior falló), el panel no debe quedar
    // pendiente para reaparecer con el siguiente archivo.
    LaunchedEffect(hayArchivo) {
        if (!hayArchivo) mostrarInformacion = false
    }

    // K-18: presentación del área de lectura. Alto contraste usa colores literales (core/Contraste.kt).
    // K-35: el par (negro/blanco) sigue al tema elegido en la app (Sistema, Claro u Oscuro), no solo al
    // del sistema. No cambia botones, campos ni diálogos. Ningún ajuste entra en las claves de
    // produceState: cambiarlos no vuelve a leer el archivo.
    val temaOscuro = esTemaOscuro(tema)
    val colores = if (ajustes.altoContraste) coloresAltoContraste(temaOscuro) else null
    val colorTexto = if (colores != null) Color(colores.texto) else Color.Unspecified
    val fondoLectura = if (colores != null) Modifier.background(Color(colores.fondo)) else Modifier
    val tamanoSp = ajustes.tamanoFuente.sp
    val interlineadoSp = (ajustes.tamanoFuente * ajustes.interlineado).sp

    // K-17b (I6): UN solo procedimiento de salto, con la entrada como parámetro. Lo usan el campo
    // "Ir a línea" (irALinea) y los resultados de la búsqueda; no hay otra navegación.
    val saltarALinea: (String) -> Unit = { entrada ->
        when (val r = resolverSalto(entrada)) {
            is ResultadoSalto.Desplazar -> {
                mensaje = null
                val idSesion = estado.sesionId
                saltoEnCurso?.cancel()
                saltoEnCurso = alcance.launch {
                    // Primero se traen a la caché los bloques que rodean a la línea (máx. 3) y
                    // recién después se desplaza: así las filas que quedan a la vista ya tienen su
                    // texto real en el primer cuadro y la lista no cambia de alto bajo el destino.
                    withContext(Dispatchers.IO) { prepararSalto(idSesion, r.indice + 1L) }
                    // Si el archivo se reemplazó mientras se precargaba, no se desplaza el nuevo.
                    if (sesionVigente == idSesion) estadoLista.scrollToItem(r.indice)
                }
            }
            is ResultadoSalto.Mensaje -> mensaje = r.texto
        }
    }
    val irALinea: () -> Unit = { saltarALinea(campo) }

    // ---- K-17b: búsqueda ----
    // Disponible solo con un archivo abierto con lectura por ventanas (I3).
    val busquedaAccesible = textoActivo && estado.sesionId > 0 && !estado.cargando && !estado.error &&
        !estado.sinLecturaPorVentanas
    // Charset según la detección de K-15; null = codificación no compatible (I5).
    val charsetBusqueda = charsetDeBusqueda(estado.informacion)

    // Botón Buscar y tecla Buscar del teclado ejecutan ESTA misma función. Si ya hay una búsqueda en
    // curso con la misma consulta y opción, no se lanza otra (el controlador reiniciaría la lectura).
    val iniciarBusqueda: () -> Unit = {
        val charset = charsetBusqueda
        if (busquedaAccesible && charset != null) {
            val solicitud = "${if (ignorarMayusculas) 1 else 0}|$consultaBusqueda"
            val duplicada = estadoBusqueda is EstadoBusqueda.Buscando && solicitudEnCurso == solicitud
            if (!duplicada) {
                ultimoResultadoDesplazado = null
                sesionDeBusqueda = estado.sesionId
                solicitudEnCurso = solicitud
                onBuscar(consultaBusqueda, charset, ignorarMayusculas)
            }
        }
    }
    val irASiguiente: () -> Unit = {
        if (busquedaAccesible && charsetBusqueda != null) {
            ultimoResultadoDesplazado = null
            sesionDeBusqueda = estado.sesionId
            onSiguiente()
        }
    }
    // Abrir/cerrar el panel (I4). Al cerrar: cancelar(), reiniciar() y ocultar. No toca la lista.
    val alternarBusqueda: () -> Unit = {
        if (mostrarBusqueda) {
            onCancelarBusqueda()
            onReiniciarBusqueda()
            ultimoResultadoDesplazado = null
            mostrarBusqueda = false
        } else {
            mostrarBusqueda = true
        }
    }

    // Si ya no hay archivo con lectura por ventanas, o la detección dice que la codificación no es
    // compatible, se cancela y reinicia la búsqueda en curso (y el panel no puede quedar abierto sin archivo).
    LaunchedEffect(busquedaAccesible, charsetBusqueda) {
        if (!busquedaAccesible) mostrarBusqueda = false
        if (!busquedaAccesible || charsetBusqueda == null) {
            onCancelarBusqueda()
            onReiniciarBusqueda()
            ultimoResultadoDesplazado = null
        }
    }

    // I6: Encontrada(linea, offset) desplaza UNA vez por resultado, con el mismo procedimiento de
    // "Ir a línea". No se repite al recomponer ni al rotar (el offset ya desplazado se guarda), y un
    // resultado solo desplaza si pertenece a la sesión actual. EncontradaSinLineaAun no desplaza.
    LaunchedEffect(estadoBusqueda) {
        val e = estadoBusqueda
        if (e is EstadoBusqueda.Encontrada &&
            e.offset != ultimoResultadoDesplazado &&
            sesionDeBusqueda == estado.sesionId
        ) {
            ultimoResultadoDesplazado = e.offset
            saltarALinea(e.linea.toString())
        }
    }

    // Solo los márgenes laterales (muescas, barra en horizontal) se aplican aquí; los de arriba y abajo
    // los toman las barras, que así pintan su fondo bajo las barras del sistema.
    Column(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
    ) {
        BarraSuperior(
            hayArchivo = hayArchivo,
            buscarHabilitado = busquedaAccesible,
            onBuscar = alternarBusqueda,
            onAbrir = onAbrir,
            onInformacion = { mostrarInformacion = true },
            onAjustes = { mostrarAjustes = true },
            menuConvertir = menuConvertir,
            botonAnalisis = botonAnalisis,
            menuHerramientas = menuHerramientas,
        )

        // Panel colapsable justo debajo de la barra superior y encima de la lista. Es un `if` propio:
        // abrirlo o cerrarlo no reconstruye la lista (su estado de desplazamiento está elevado) ni la mueve.
        if (mostrarBusqueda && busquedaAccesible) {
            Column(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
                BarraBusqueda(
                    consulta = consultaBusqueda,
                    alCambiarConsulta = { consultaBusqueda = it },
                    ignorarMayusculas = ignorarMayusculas,
                    alCambiarIgnorar = { ignorarMayusculas = it },
                    estado = estadoBusqueda,
                    alBuscar = iniciarBusqueda,
                    alSiguiente = irASiguiente,
                    alCancelar = onCancelarBusqueda,
                    busquedaHabilitada = charsetBusqueda != null,
                    mensajeNoDisponible = if (charsetBusqueda == null) MENSAJE_BUSQUEDA_NO_DISPONIBLE else null,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
                Separador()
            }
        }

        if (textoActivo && estado.mostrandoLineas) {
            FilaIrALinea(
                campo = campo,
                onCampo = { nuevo -> campo = nuevo.filter { c -> c in '0'..'9' }.take(19) },
                mensaje = mensaje,
                onIr = irALinea,
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .then(if (textoActivo && estado.mostrandoLineas) Modifier else Modifier.navigationBarsPadding()),
        ) {
            when {
                contenidoAlterno != null -> contenidoAlterno()
                estado.sesionId == 0 -> PantallaVacia(onAbrir = onAbrir)
                estado.error -> MensajeCentrado("No se pudo abrir el archivo", esError = true)
                estado.cargando -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                estado.sinLecturaPorVentanas -> {
                    val texto = estado.textoInicio.orEmpty()
                    if (texto.isEmpty()) {
                        MensajeCentrado("Archivo vacío")
                    } else {
                        Column {
                            Text(
                                text = "Este origen no admite lectura por ventanas: se muestran solo los primeros 8 KiB.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            )
                            Text(
                                text = MENSAJE_BUSQUEDA_NO_DISPONIBLE,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                            )
                            Text(
                                text = texto,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .then(fondoLectura)
                                    .verticalScroll(desplazamientoTexto)
                                    .padding(horizontal = 16.dp),
                                color = colorTexto,
                                fontSize = tamanoSp,
                                lineHeight = interlineadoSp,
                                fontFamily = familiaDe(ajustes.fuente),
                            )
                        }
                    }
                }
                estado.vacio -> MensajeCentrado("Archivo vacío")
                estado.mostrandoLineas -> {
                    val cantidad = estado.lineasConocidas.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                    // Zona de lectura: sobre el fondo, padding horizontal de 16 dp y sin rayas alternas.
                    LazyColumn(
                        state = estadoLista,
                        modifier = Modifier.fillMaxSize().then(fondoLectura),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                    ) {
                        items(count = cantidad) { indice ->
                            FilaLinea(
                                idSesion = estado.sesionId,
                                numero = indice + 1L,
                                obtenerLinea = obtenerLinea,
                                lineaEnCache = lineaEnCache,
                                ajustes = ajustes,
                                colorTexto = colorTexto,
                            )
                        }
                    }
                }
            }
        }

        if (textoActivo && estado.mostrandoLineas) {
            BarraEstado(estado = estado)
        }
    }

    if (mostrarInformacion && hayArchivo) {
        PanelInformacion(estado = estado, onCerrar = { mostrarInformacion = false })
    }

    if (mostrarAjustes) {
        PanelAjustesLectura(
            ajustes = ajustes,
            onCambio = onAjustesCambio,
            onCerrar = { mostrarAjustes = false },
            tema = tema,
            onTema = onTemaCambio,
        )
    }
}

/** Línea fina de 1 dp, como el filete de un libro. Solo decorativa: es el único uso de "contorno". */
@Composable
private fun Separador(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(MaterialTheme.colorScheme.outline),
    )
}

/**
 * Barra superior (56 dp, fondo superficie, línea inferior de 1 dp): logo y título a la izquierda;
 * a la derecha, las tres acciones que ya existían. Cada una conserva su texto accesible exacto
 * ("Abrir archivo", "Información", "Ajustes de lectura") y su comportamiento.
 */
@Composable
private fun BarraSuperior(
    hayArchivo: Boolean,
    buscarHabilitado: Boolean,
    onBuscar: () -> Unit,
    onAbrir: () -> Unit,
    onInformacion: () -> Unit,
    onAjustes: () -> Unit,
    menuConvertir: (@Composable () -> Unit)? = null,
    botonAnalisis: (@Composable () -> Unit)? = null,
    menuHerramientas: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(ALTO_BARRA_SUPERIOR)
                .padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LogoGafas(modifier = Modifier.size(28.dp), color = MaterialTheme.colorScheme.onSurface)
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleMedium, // Serif SemiBold 18 sp, letterSpacing 0,5 sp
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconoBarra(
                descripcion = "Buscar en el archivo",
                onClick = onBuscar,
                enabled = buscarHabilitado,
                dibujo = ::dibujarLupa,
            )
            botonAnalisis?.invoke()
            menuConvertir?.invoke()
            menuHerramientas?.invoke()
            IconoBarra(descripcion = "Abrir archivo", onClick = onAbrir, dibujo = ::dibujarCarpeta)
            IconoBarra(
                descripcion = "Información",
                onClick = onInformacion,
                enabled = hayArchivo,
                dibujo = ::dibujarInformacion,
            )
            IconoBarra(descripcion = "Ajustes de lectura", onClick = onAjustes, dibujo = ::dibujarAjustes)
        }
        Separador()
    }
}

/**
 * Acción de la barra: glifo de línea fina (mismo trazo que el logo), dibujado con Canvas porque no
 * se agrega material-icons-extended ni se asume qué íconos trae la dependencia actual. El texto
 * accesible es [descripcion], igual al texto del botón que reemplaza.
 */
@Composable
private fun IconoBarra(
    descripcion: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    dibujo: DrawScope.(color: Color, trazo: Stroke, u: Float) -> Unit,
) {
    val base = MaterialTheme.colorScheme.onSurface
    val color = if (enabled) base else base.copy(alpha = 0.38f)
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.semantics { contentDescription = descripcion },
    ) {
        Canvas(modifier = Modifier.size(24.dp)) {
            val u = size.width / 24f
            dibujo(color, Stroke(width = 1.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round), u)
        }
    }
}

/** Carpeta abierta (Abrir archivo). Rejilla de 24. */
private fun dibujarCarpeta(escena: DrawScope, color: Color, trazo: Stroke, u: Float) {
    val ruta = Path().apply {
        moveTo(3f * u, 6f * u)
        lineTo(9f * u, 6f * u)
        lineTo(11f * u, 8.5f * u)
        lineTo(21f * u, 8.5f * u)
        lineTo(21f * u, 19f * u)
        lineTo(3f * u, 19f * u)
        close()
    }
    escena.drawPath(path = ruta, color = color, style = trazo)
}

/** Círculo con una "i" (Información). */
private fun dibujarInformacion(escena: DrawScope, color: Color, trazo: Stroke, u: Float) {
    escena.drawCircle(color = color, radius = 9f * u, center = Offset(12f * u, 12f * u), style = trazo)
    escena.drawLine(color, Offset(12f * u, 11f * u), Offset(12f * u, 17f * u), strokeWidth = trazo.width, cap = StrokeCap.Round)
    escena.drawCircle(color = color, radius = 1.1f * u, center = Offset(12f * u, 7.6f * u))
}

/** Dos reguladores (Ajustes de lectura). */
private fun dibujarAjustes(escena: DrawScope, color: Color, trazo: Stroke, u: Float) {
    fun linea(x1: Float, x2: Float, y: Float) =
        escena.drawLine(color, Offset(x1 * u, y * u), Offset(x2 * u, y * u), strokeWidth = trazo.width, cap = StrokeCap.Round)
    linea(4f, 6.8f, 8f); linea(11.2f, 20f, 8f)
    linea(4f, 12.8f, 16f); linea(17.2f, 20f, 16f)
    escena.drawCircle(color = color, radius = 2.2f * u, center = Offset(9f * u, 8f * u), style = trazo)
    escena.drawCircle(color = color, radius = 2.2f * u, center = Offset(15f * u, 16f * u), style = trazo)
}

/** Tres puntos verticales (Más herramientas). */
private fun dibujarTresPuntos(escena: DrawScope, color: Color, trazo: Stroke, u: Float) {
    for (y in listOf(5f, 12f, 19f)) escena.drawCircle(color = color, radius = 1.7f * u, center = Offset(12f * u, y * u))
}

/** Botón de tres puntos con la lista de herramientas que aplican al archivo abierto. */
@Composable
private fun MenuMasHerramientas(entradas: List<EntradaHerramienta>, alElegir: (EntradaHerramienta) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    Box {
        IconoBarra(
            descripcion = "Más herramientas",
            onClick = { abierto = true },
            modifier = Modifier.testTag("boton_mas_herramientas"),
            dibujo = ::dibujarTresPuntos,
        )
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            for (entrada in entradas) {
                DropdownMenuItem(
                    text = { Text(entrada.etiqueta) },
                    onClick = {
                        abierto = false
                        alElegir(entrada)
                    },
                    modifier = Modifier.testTag("menu_" + entrada.name.lowercase()),
                )
            }
        }
    }
}

/** Lupa (Buscar en el archivo). */
private fun dibujarLupa(escena: DrawScope, color: Color, trazo: Stroke, u: Float) {
    escena.drawCircle(color = color, radius = 5.8f * u, center = Offset(10.5f * u, 10.5f * u), style = trazo)
    escena.drawLine(color, Offset(14.8f * u, 14.8f * u), Offset(20f * u, 20f * u), strokeWidth = trazo.width, cap = StrokeCap.Round)
}

/** Pantalla sin archivo: logo, nombre, lema, frase en cursiva y el botón "Abrir archivo" en acento. */
@Composable
private fun PantallaVacia(onAbrir: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        LogoGafas(modifier = Modifier.size(72.dp), color = MaterialTheme.colorScheme.onBackground)
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineMedium, // Serif SemiBold 28 sp
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.vacio_lema),
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.vacio_frase),
            fontFamily = FontFamily.Serif,
            fontStyle = FontStyle.Italic,
            fontSize = 15.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(40.dp))
        Button(onClick = onAbrir, shape = FormaControl) { Text("Abrir archivo") }
    }
}

/** Mensajes existentes ("Archivo vacío", "No se pudo abrir el archivo"): mismo texto, estilo sobrio. */
@Composable
private fun BoxScope.MensajeCentrado(texto: String, esError: Boolean = false) {
    Text(
        text = texto,
        style = MaterialTheme.typography.bodyLarge,
        color = if (esError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.align(Alignment.Center).padding(horizontal = 32.dp),
    )
}

/** Campo "Ir a línea" y botón "Ir", con el mensaje del salto debajo. Misma lógica que antes. */
@Composable
private fun FilaIrALinea(
    campo: String,
    onCampo: (String) -> Unit,
    mensaje: String?,
    onIr: () -> Unit,
) {
    val esquema = MaterialTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = campo,
                onValueChange = onCampo,
                label = { Text("Ir a línea") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Go,
                ),
                keyboardActions = KeyboardActions(onGo = { onIr() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = esquema.primary,
                    unfocusedBorderColor = esquema.onSurfaceVariant,
                    focusedLabelColor = esquema.primary,
                    unfocusedLabelColor = esquema.onSurfaceVariant,
                    cursorColor = esquema.primary,
                ),
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(onClick = onIr, shape = FormaControl) { Text("Ir") }
        }
        mensaje?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodyMedium,
                color = esquema.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

/**
 * Barra inferior de estado (fondo superficie, línea superior de 1 dp): estado del índice en
 * textoSec 13 sp y, mientras se indexa, una línea de progreso de 2 dp en acento. Mismos textos de antes.
 */
@Composable
private fun BarraEstado(estado: EstadoVisor) {
    val esquema = MaterialTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth()) {
        Separador()
        Column(modifier = Modifier.fillMaxWidth().background(esquema.surface).navigationBarsPadding()) {
            if (!estado.indexadoCompleto) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .semantics { progressBarRangeInfo = ProgressBarRangeInfo(estado.progreso, 0f..1f) },
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(estado.progreso.coerceIn(0f, 1f))
                            .fillMaxHeight()
                            .background(esquema.primary),
                    )
                }
            }
            Text(
                text = if (estado.indexadoCompleto) {
                    "Total: ${formatearNumero(estado.totalLineas ?: estado.lineasConocidas)} líneas"
                } else {
                    "Indexando… ${formatearNumero(estado.lineasConocidas)} líneas encontradas"
                },
                fontSize = 13.sp,
                color = esquema.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }
    }
}

/**
 * Panel "Información" (K-15): los seis campos del encargo, en este orden. Lee [estado] en vivo,
 * así que "Líneas" se actualiza mientras indexa; abrirlo no toca el índice ni la caché.
 */
@Composable
private fun PanelInformacion(estado: EstadoVisor, onCerrar: () -> Unit) {
    val info = estado.informacion
    val calculando = "Calculando…"
    AlertDialog(
        onDismissRequest = onCerrar,
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        title = { Text("Información") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                CampoInformacion("Nombre", info?.let { it.nombre ?: "desconocido" } ?: calculando)
                CampoInformacion("Tamaño", info?.let { textoTamano(it.tamano) } ?: calculando)
                CampoInformacion("Tipo MIME (proveedor)", info?.let { it.mime ?: "no informado" } ?: calculando)
                CampoInformacion("Tipo detectado", info?.let { textoDeteccion(it.analisis) } ?: calculando)
                CampoInformacion("Saltos en la muestra analizada", info?.let { textoSaltos(it.analisis) } ?: calculando)
                CampoInformacion("Líneas", textoLineas(estado))
            }
        },
        confirmButton = { TextButton(onClick = onCerrar, shape = FormaControl) { Text("Cerrar") } },
    )
}

@Composable
private fun CampoInformacion(etiqueta: String, valor: String) {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Text(
            text = etiqueta,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(text = valor, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Bytes exactos (solo dígitos, para compararlos con `stat -c %s`) y su forma legible. */
private fun textoTamano(bytes: Long?): String =
    if (bytes == null) "desconocido" else "$bytes bytes (${formatearTamano(bytes)})"

private fun textoMuestra(a: AnalisisMuestra): String =
    if (a.porRespaldo) {
        "Muestra: primeros ${a.bytesAnalizados} bytes (origen en respaldo de K-02: máx. 8 KiB)"
    } else {
        "Muestra: primeros ${a.bytesAnalizados} bytes (máx. 64 KiB)"
    }

private fun textoDeteccion(analisis: AnalisisMuestra?): String {
    if (analisis == null) return "no disponible (no se pudo leer la muestra)"
    val d = analisis.deteccion
    val codificacion = d.codificacion
    return buildString {
        append(d.tipo.name)
        if (d.tipo == TipoArchivo.TEXTO && codificacion != null) {
            append("\nCodificación: ").append(nombreCodificacion(codificacion))
            append("\nConfianza: ").append(d.confianza.name)
        }
        append("\n").append(textoMuestra(analisis))
    }
}

private fun nombreCodificacion(c: Codificacion): String = when (c) {
    Codificacion.UTF8 -> "UTF-8 (UTF8)"
    Codificacion.UTF8_CON_BOM -> "UTF-8 con BOM (UTF8_CON_BOM)"
    Codificacion.UTF16LE -> "UTF-16 LE (UTF16LE)"
    Codificacion.UTF16BE -> "UTF-16 BE (UTF16BE)"
    Codificacion.WINDOWS_1252 -> "Windows-1252 (WINDOWS_1252)"
}

/**
 * Conteo sobre bytes de la muestra (K-15). Limitación conocida y aceptada: en UTF-16 un CRLF
 * (0D 00 0A 00) cuenta como un CR y un LF (RF-11 es otra tarjeta; no se corrige aquí).
 */
private fun textoSaltos(analisis: AnalisisMuestra?): String {
    if (analisis == null) return "no disponible (no se pudo leer la muestra)"
    val s = analisis.saltos
    return "LF: ${s.lf}\nCRLF: ${s.crlf}\nCR: ${s.cr}\n${textoMuestra(analisis)}\n" +
        "No representa necesariamente todos los saltos del archivo."
}

private fun textoLineas(e: EstadoVisor): String = when {
    // DESVIACIÓN D1 (K-15, registrada para revisión posterior de la coordinadora): sin lectura por
    // ventanas no hay índice, y el encargo solo define "N" y "al menos N (indexando…)". Se muestra
    // este texto para no mostrar nunca "al menos 0 (indexando…)".
    e.sinLecturaPorVentanas -> "no disponible (origen sin lectura por ventanas)"
    e.indexadoCompleto -> formatearNumero(e.totalLineas ?: e.lineasConocidas)
    else -> "al menos ${formatearNumero(e.lineasConocidas)} (indexando…)"
}

/** Negrita de la lectura biónica (K-18). */
private val ESTILO_NEGRITA = SpanStyle(fontWeight = FontWeight.Bold)

/**
 * Texto de una fila (K-18). Sin biónica es el mismo texto de siempre (con el aviso de línea truncada).
 * Con biónica agrega negrita a los rangos de [rangosNegrita] calculados solo sobre los primeros
 * [MAX_CARACTERES_BIONICA] caracteres de la línea (límite con
 * [limiteBionica], que no deja un par sustituto partido). El aviso de truncado nunca se resalta y el
 * texto no se modifica: solo se agregan estilos.
 */
private fun textoDeFila(linea: Linea?, bionica: Boolean): AnnotatedString {
    if (linea == null) return AnnotatedString(" ")
    val base = linea.texto
    val completo = if (linea.truncada) base + SUFIJO_TRUNCADA else base
    // " " en vez de "": una fila vacía conserva la altura de una línea.
    if (completo.isEmpty()) return AnnotatedString(" ")
    if (!bionica) return AnnotatedString(completo)
    val rangos = rangosNegrita(base.substring(0, limiteBionica(base, MAX_CARACTERES_BIONICA)))
    return buildAnnotatedString {
        append(completo)
        for (r in rangos) addStyle(ESTILO_NEGRITA, r.first, r.last + 1)
    }
}

/** Una fila: pide su línea a la caché (fuera del hilo principal); mientras llega, queda vacía. */
@Composable
private fun FilaLinea(
    idSesion: Int,
    numero: Long,
    obtenerLinea: (Int, Long) -> Linea?,
    lineaEnCache: (Int, Long) -> Linea?,
    ajustes: AjustesLectura,
    colorTexto: Color,
) {
    // Valor inicial: la línea si ya está en caché (consulta sin leer del archivo). Solo si no está
    // se pide en segundo plano y la fila queda vacía mientras llega.
    // K-18: las claves son solo (idSesion, numero); los ajustes NO van aquí para que cambiar la
    // presentación no vuelva a pedir la línea al archivo.
    val linea by produceState<Linea?>(lineaEnCache(idSesion, numero), idSesion, numero) {
        if (value == null) {
            value = withContext(Dispatchers.IO) { obtenerLinea(idSesion, numero) }
        }
    }
    val actual = linea
    // K-18: la biónica se calcula aquí, dentro de la fila, y LazyColumn solo compone las visibles; no
    // se precalcula para el resto ni se guarda en la caché. Se rehace solo si cambia la línea o el modo.
    val texto = remember(actual, ajustes.lecturaBionica) { textoDeFila(actual, ajustes.lecturaBionica) }
    Text(
        text = texto,
        modifier = Modifier.fillMaxWidth(),
        color = colorTexto,
        fontSize = ajustes.tamanoFuente.sp,
        lineHeight = (ajustes.tamanoFuente * ajustes.interlineado).sp,
        fontFamily = familiaDe(ajustes.fuente),
    )
}

@Preview(showBackground = true)
@Composable
fun PantallaVisorPreview() {
    VisorDeTextoTheme {
        PantallaVisor(
            estado = EstadoVisor(sesionId = 1, lineasConocidas = 3, indexadoCompleto = true, totalLineas = 3),
            onAbrir = {},
            resolverSalto = { ResultadoSalto.Mensaje("") },
            obtenerLinea = { _, n -> Linea(n, "Línea de ejemplo $n", false) },
            lineaEnCache = { _, n -> Linea(n, "Línea de ejemplo $n", false) },
            prepararSalto = { _, _ -> },
        )
    }
}
