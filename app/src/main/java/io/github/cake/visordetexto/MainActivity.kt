package io.github.cake.visordetexto

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import io.github.cake.visordetexto.android.DisponibilidadHuella
import io.github.cake.visordetexto.android.HuellaBiometrica
import io.github.cake.visordetexto.ui.PantallaBloqueo
import io.github.cake.visordetexto.ui.SeccionBloqueo
import io.github.cake.visordetexto.android.esElOrigen
import io.github.cake.visordetexto.android.mismoArchivo
import io.github.cake.visordetexto.ui.AccionEnlace
import io.github.cake.visordetexto.ui.AvisoVistaPagina
import io.github.cake.visordetexto.ui.BarraVerExplorador
import io.github.cake.visordetexto.ui.DialogoEnlace
import io.github.cake.visordetexto.ui.ExploradorZip
import io.github.cake.visordetexto.ui.MENSAJE_PAGINA_FALLO
import io.github.cake.visordetexto.ui.MENSAJE_SIN_APP_ENLACE
import io.github.cake.visordetexto.ui.ModoHtml
import io.github.cake.visordetexto.ui.OrdenZip
import io.github.cake.visordetexto.ui.SelectorVistaHtml
import io.github.cake.visordetexto.ui.VistaPaginaHtml
import io.github.cake.visordetexto.ui.accionEnlace
import io.github.cake.visordetexto.ui.textoAvisosPagina
import io.github.cake.visordetexto.ui.tituloDesdeZip
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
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
import androidx.compose.runtime.SideEffect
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.github.cake.visordetexto.ui.columnaDeCoincidencia
import io.github.cake.visordetexto.ui.desplazamientoParaCoincidencia
import io.github.cake.visordetexto.ui.limiteTextoSinAjustePx
import io.github.cake.visordetexto.ui.MARCA_LINEA_CORTADA
import io.github.cake.visordetexto.ui.ANCHO_MAXIMO_SIN_AJUSTE_PX
import kotlin.math.ceil
import androidx.compose.material3.LocalTextStyle
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.IntrinsicSize
import io.github.cake.visordetexto.ui.RegistroDesplazamiento
import android.os.SystemClock
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.IntOffset
import io.github.cake.visordetexto.ui.anchoSinAjustePx
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.ViewModelProvider
import io.github.cake.visordetexto.android.CrearDocumentoEnCarpeta
import io.github.cake.visordetexto.android.MetadatosArchivo
import io.github.cake.visordetexto.android.PreferenciaTema
import io.github.cake.visordetexto.android.PreferenciasInterfaz
import io.github.cake.visordetexto.android.SolicitudGuardado
import io.github.cake.visordetexto.core.AjustesLectura
import io.github.cake.visordetexto.core.Codificacion
import io.github.cake.visordetexto.core.DatosIntentEntrada
import io.github.cake.visordetexto.core.EstadoBusqueda
import io.github.cake.visordetexto.core.Linea
import io.github.cake.visordetexto.core.MAX_CARACTERES_BIONICA
import io.github.cake.visordetexto.core.TipoArchivo
import io.github.cake.visordetexto.core.coloresAltoContraste
import io.github.cake.visordetexto.core.documento.FilaPreparada
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.esArchivoDeCodigo
import io.github.cake.visordetexto.core.documento.nombreSalida
import io.github.cake.visordetexto.core.documento.opcionesConversion
import io.github.cake.visordetexto.core.EntradaExterna
import io.github.cake.visordetexto.core.MENSAJE_URI_EXTERNA_RECHAZADA
import io.github.cake.visordetexto.core.evaluarEntradaExterna
import android.content.ContentResolver
import android.content.res.Configuration
import androidx.annotation.VisibleForTesting
import androidx.compose.ui.platform.LocalConfiguration
import io.github.cake.visordetexto.core.formatearTamano
import io.github.cake.visordetexto.core.limiteBionica
import io.github.cake.visordetexto.core.rangosNegrita
import io.github.cake.visordetexto.ui.BarraBusqueda
import io.github.cake.visordetexto.ui.BarraInferiorLectura
import io.github.cake.visordetexto.ui.BarraSuperiorLectura
import io.github.cake.visordetexto.ui.BotonAnalisis
import io.github.cake.visordetexto.ui.ContenidoDocumento
import io.github.cake.visordetexto.ui.ControlesNarrador
import io.github.cake.visordetexto.ui.DatosInformacion
import io.github.cake.visordetexto.ui.DialogoAvisoPdf
import io.github.cake.visordetexto.ui.DialogoConvertir
import io.github.cake.visordetexto.ui.DialogoDescartarCambios
import io.github.cake.visordetexto.ui.Herramienta
import io.github.cake.visordetexto.ui.HojaHerramientas
import io.github.cake.visordetexto.ui.PanelAjustesLectura
import io.github.cake.visordetexto.ui.PanelAnalisis
import io.github.cake.visordetexto.ui.PanelMetadatos
import io.github.cake.visordetexto.ui.PantallaEditor
import io.github.cake.visordetexto.ui.PantallaInicio
import io.github.cake.visordetexto.ui.ResultadoBusquedaFilas
import io.github.cake.visordetexto.ui.RutaVista
import io.github.cake.visordetexto.ui.barrasVisibles
import io.github.cake.visordetexto.ui.buscarEnFilas
import io.github.cake.visordetexto.ui.camposInformacion
import io.github.cake.visordetexto.ui.estadoHerramientas
import io.github.cake.visordetexto.ui.formatearMiles
import io.github.cake.visordetexto.ui.indiceParaRestaurar
import io.github.cake.visordetexto.ui.digitosNumeroLinea
import io.github.cake.visordetexto.ui.mimeDe
import io.github.cake.visordetexto.ui.mostrarMensaje
import io.github.cake.visordetexto.ui.mostrarMensajeGuardado
import io.github.cake.visordetexto.ui.DURACION_FUNDIDO_MS
import io.github.cake.visordetexto.ui.mostrarNumerosDeLinea
import io.github.cake.visordetexto.ui.nombreConSufijo
import io.github.cake.visordetexto.ui.nombreTipo
import io.github.cake.visordetexto.ui.posicionParaGuardar
import io.github.cake.visordetexto.ui.rememberLectorPantallaActivo
import io.github.cake.visordetexto.ui.textoDeFilaPreparada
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

/** K-ola5: duración de la animación de las barras (breve, para no distraer). */
private const val MS_ANIMACION_BARRAS = 150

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
    private lateinit var preferenciasInterfaz: PreferenciasInterfaz
    private lateinit var documentoVm: DocumentoViewModel
    private lateinit var pdfVm: VisorPdfViewModel
    private lateinit var narradorVm: NarradorViewModel
    private lateinit var metadatosVm: MetadatosViewModel
    private lateinit var edicionVm: EdicionViewModel
    private lateinit var inicioVm: InicioViewModel
    private lateinit var zipVm: ExploradorZipViewModel

    /** K-56: bloqueo local opcional (apagado por defecto). */
    private lateinit var bloqueoVm: BloqueoViewModel

    /** K-56: cuadro de huella del sistema en curso (para cancelarlo al salir de la app). */
    private var senalHuella: android.os.CancellationSignal? = null

    /** K-56: cuenta las veces que la actividad pasó a primer plano (reactiva la huella tras volver). */
    private var arranques by mutableIntStateOf(0)

    /** K-ola6: origen de la apertura en curso (lo usa [abrirSinConfirmar] tras confirmar el editor). */
    private var origenEnCurso: OrigenApertura = OrigenApertura.EXTERNO

    /** K-ola6 (ronda 2): nombre visible forzado de la apertura en curso (solo lo usa [abrirParaPrueba]). */
    private var nombreEnCurso: String? = null

    /**
     * K-44: punto único de apertura (selector, recientes e intents). El enrutador decide si el archivo
     * va al visor de texto, al visor de PDF o a la vista de bloques.
     *
     * K-ola5: antes de cambiar de archivo se guarda la posición del actual; [origen] decide si la
     * apertura se registra en recientes (solo selector y recientes; nunca VIEW/SEND ni archivos de un ZIP).
     */
    private fun abrirDocumento(
        uri: Uri?,
        origen: OrigenApertura = OrigenApertura.EXTERNO,
        posicion: Long = 0L,
        nombre: String? = null,
    ) {
        inicioVm.guardarPosicionActual()
        inicioVm.antesDeAbrir(uri, origen, posicion)
        origenEnCurso = origen
        nombreEnCurso = nombre
        // K-24: con cambios sin guardar en el editor se pide confirmación antes de abrir otro archivo.
        if (uri != null && edicionVm.hayCambios()) {
            edicionVm.pedirConfirmacionAbrir(uri)
            return
        }
        abrirSinConfirmar(uri)
    }

    /** Abre [uri] sin preguntar (el usuario ya confirmó descartar los cambios, o no los hay). */
    private fun abrirSinConfirmar(uri: Uri?) {
        // Abrir otro archivo cierra el editor, detiene la narración y cierra el panel de metadatos del anterior.
        edicionVm.cerrar()
        narradorVm.detener()
        metadatosVm.cerrar()
        inicioVm.anotarPosicion(null, null)
        // K-ola6: un archivo que no sale del ZIP cierra el ZIP (y limpia la caché) antes de mostrarse.
        if (origenEnCurso != OrigenApertura.ZIP) zipVm.cerrar()
        documentoVm.abrir(
            uri,
            alTexto = visor::abrirArchivo,
            alPdf = pdfVm::abrir,
            alSalirDeTexto = visor::cerrarArchivo,
            alSalirDePdf = pdfVm::cerrar,
            nombre = nombreEnCurso ?: uri?.let(zipVm::nombrePara),
        )
    }

    /**
     * K-ola6: desde un archivo extraído (o desde la raíz de un ZIP que salió de otro) vuelve al explorador del
     * ZIP, en la carpeta en que estaba. Si no hay ZIP al que volver, vuelve al inicio.
     */
    private fun volverAlZip() {
        val nivel = zipVm.volverAlZip() ?: return volverAlInicio()
        abrirDocumento(nivel.uri, OrigenApertura.ZIP)
    }

    /** K-ola6: abre en el visor normal un archivo recién extraído de un ZIP (no se registra en recientes). */
    private fun abrirExtraido(uri: Uri) {
        abrirDocumento(uri, OrigenApertura.ZIP)
    }

    /** K-ola5: cierra el archivo abierto (sin escribir nada) y vuelve a la pantalla de inicio. */
    private fun volverAlInicio() {
        inicioVm.guardarPosicionActual()
        inicioVm.antesDeAbrir(null, OrigenApertura.EXTERNO)
        inicioVm.anotarPosicion(null, null)
        edicionVm.cerrar()
        narradorVm.detener()
        metadatosVm.cerrar()
        // K-ola6: volver al inicio cierra el ZIP y limpia la caché en segundo plano.
        zipVm.cerrar()
        documentoVm.abrir(
            null,
            alTexto = { visor.cerrarArchivo() },
            alPdf = pdfVm::abrir,
            alSalirDeTexto = visor::cerrarArchivo,
            alSalirDePdf = pdfVm::cerrar,
        )
        inicioVm.refrescar()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        visor = ViewModelProvider(this)[VisorViewModel::class.java]
        documentoVm = ViewModelProvider(this)[DocumentoViewModel::class.java]
        pdfVm = ViewModelProvider(this)[VisorPdfViewModel::class.java]
        narradorVm = ViewModelProvider(this)[NarradorViewModel::class.java]
        metadatosVm = ViewModelProvider(this)[MetadatosViewModel::class.java]
        edicionVm = ViewModelProvider(this)[EdicionViewModel::class.java]
        inicioVm = ViewModelProvider(this)[InicioViewModel::class.java]
        // K-ola6: dueño de la única instancia de CacheZip de la app.
        zipVm = ViewModelProvider(this)[ExploradorZipViewModel::class.java]
        // K-18: ajustes de lectura, en su propio ViewModel (no toca la gestión de sesiones de K-04b/K-15).
        ajustesVm = ViewModelProvider(this)[AjustesViewModel::class.java]
        // K-56: bloqueo local. Con el bloqueo activo la ventana es segura (sin capturas ni miniatura en "recientes").
        bloqueoVm = ViewModelProvider(this)[BloqueoViewModel::class.java]
        aplicarPantallaSegura(bloqueoVm.activado.value)
        // K-35: el modo de tema vive en su propia preferencia (no toca AjustesLectura ni core/).
        preferenciaTema = PreferenciaTema(this)
        // K-ola5: nivel de información y opciones de la interfaz (K-48).
        preferenciasInterfaz = PreferenciasInterfaz(this)
        aplicarInformacionDetallada(preferenciasInterfaz.informacionDetallada)
        // Tras una rotación savedInstanceState != null: el ViewModel ya tiene el archivo abierto.
        if (savedInstanceState == null) {
            inicioVm.limpiarAlIniciar()
            // K-ola6 (Z4): la caché de archivos extraídos se borra al iniciar, en segundo plano.
            zipVm.limpiarAlIniciar()
            procesarIntentExterno(intent)
        } else {
            inicioVm.refrescar()
        }
        setContent {
            // K-35: tras rotar o reabrir se vuelve a leer de las preferencias; el cambio desde el panel
            // actualiza este estado (efecto inmediato, sin reiniciar) y además se guarda.
            var tema by remember { mutableStateOf(preferenciaTema.cargar()) }
            val oscuro = esTemaOscuro(tema)

            // Barras del sistema coherentes con el tema elegido (no con el del sistema).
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

            // K-56: FLAG_SECURE solo mientras el bloqueo esté activado.
            val bloqueoActivado by bloqueoVm.activado.collectAsState()
            SideEffect { aplicarPantallaSegura(bloqueoActivado) }
            val bloqueada by bloqueoVm.bloqueada.collectAsState()
            val estadoBloqueo by bloqueoVm.estado.collectAsState()
            val esperaHasta by bloqueoVm.esperaHasta.collectAsState()
            val mensajeBloqueo by bloqueoVm.mensaje.collectAsState()
            val verificandoPin by bloqueoVm.verificando.collectAsState()
            val contextoHuella = LocalContext.current
            val huellaLista = remember(bloqueada, estadoBloqueo.tieneHuella) {
                bloqueada && estadoBloqueo.tieneHuella &&
                    HuellaBiometrica.disponibilidad(contextoHuella) == DisponibilidadHuella.DISPONIBLE
            }
            // La huella se pide sola, una vez por bloqueo (el botón permite repetirla).
            LaunchedEffect(huellaLista, arranques) {
                if (huellaLista && !bloqueoVm.huellaPedida) {
                    bloqueoVm.huellaPedida = true
                    pedirHuella()
                }
            }
            // Al bloquear, la lectura en voz alta se pausa: no debe seguir hablando con la app bloqueada.
            LaunchedEffect(bloqueada) { if (bloqueada) narradorVm.pausar() }
            val retenedorEstado = rememberSaveableStateHolder()

            VisorDeTextoTheme(tema = tema) {
                if (bloqueada) {
                    // Mientras está bloqueada no se compone nada del contenido: ni nombre de archivo ni recientes.
                    PantallaBloqueo(
                        mensaje = mensajeBloqueo,
                        esperaHastaMs = esperaHasta,
                        verificando = verificandoPin,
                        huellaDisponible = huellaLista,
                        alConfirmar = { pin -> bloqueoVm.intentarPin(pin, ::alDesbloquear) },
                        alHuella = ::pedirHuella,
                    )
                } else retenedorEstado.SaveableStateProvider("visor") {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    contentWindowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
                ) { _ ->
                    VisorApp(
                        bloqueoVm = bloqueoVm,
                        visor = visor,
                        ajustesVm = ajustesVm,
                        documentoVm = documentoVm,
                        pdfVm = pdfVm,
                        narradorVm = narradorVm,
                        metadatosVm = metadatosVm,
                        edicionVm = edicionVm,
                        inicioVm = inicioVm,
                        zipVm = zipVm,
                        preferencias = preferenciasInterfaz,
                        onAbrirUri = ::abrirDocumento,
                        onVolverAlZip = ::volverAlZip,
                        onAbrirExtraido = ::abrirExtraido,
                        onContinuarApertura = ::abrirSinConfirmar,
                        onVolverInicio = ::volverAlInicio,
                        onInformacionDetallada = ::aplicarInformacionDetallada,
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
    }

    /** K-56: ventana segura (sin capturas ni miniatura en "recientes") solo con el bloqueo activado. */
    private fun aplicarPantallaSegura(activa: Boolean) {
        if (activa) {
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    /** K-56: tras desbloquear, abre el archivo que llegó (VIEW/SEND) mientras la app estaba bloqueada. */
    private fun alDesbloquear(retenido: Intent?) {
        if (retenido != null) procesarIntentExterno(retenido)
    }

    /** K-56: muestra el cuadro de huella del sistema (Android 9 o superior, con huella registrada). */
    private fun pedirHuella() {
        if (senalHuella != null) return
        senalHuella = HuellaBiometrica.autenticar(
            this,
            titulo = "Desbloquear Visor de Texto",
            textoPin = "Usar PIN",
            escucha = object : HuellaBiometrica.Escucha {
                override fun alAcertar() {
                    senalHuella = null
                    bloqueoVm.huellaCorrecta(::alDesbloquear)
                }

                override fun alFallar() = bloqueoVm.huellaFallida()

                override fun alTerminarSinAcierto(cancelado: Boolean) {
                    senalHuella = null
                }
            },
        )
    }

    /** K-ola5: guarda la preferencia y la pasa a los ViewModels que redactan mensajes de guardado. */
    private fun aplicarInformacionDetallada(detallado: Boolean) {
        preferenciasInterfaz.informacionDetallada = detallado
        documentoVm.informacionDetallada = detallado
        metadatosVm.informacionDetallada = detallado
        edicionVm.informacionDetallada = detallado
        zipVm.informacionDetallada = detallado
    }

    override fun onStart() {
        super.onStart()
        // K-56: al volver tras 60 s o más en segundo plano, se pide el PIN.
        bloqueoVm.alIniciar()
        arranques++
    }

    override fun onStop() {
        super.onStop()
        // K-ola5 (S1): al salir de la app se guarda la posición de lectura del archivo abierto.
        inicioVm.guardarPosicionActual()
        // K-56: se anota cuándo salió y se cierra el cuadro de huella si seguía abierto.
        bloqueoVm.alDetener()
        senalHuella?.cancel()
        senalHuella = null
        bloqueoVm.huellaPedida = false
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // K-56: onNewIntent llega antes de onStart; se revisa el tiempo fuera ya, para que el archivo recibido espere al PIN.
        bloqueoVm.alIniciar()
        procesarIntentExterno(intent)
    }

    /** Apertura desde otras apps (K-08 / RF-13): extrae la URI y la abre. No se registra en recientes. */
    private fun procesarIntentExterno(intent: Intent?) {
        val accion = intent?.action
        if (accion != Intent.ACTION_VIEW && accion != Intent.ACTION_SEND) return
        // K-56: con la app bloqueada el intent se retiene (no se pierde) y se abre al desbloquear.
        if (intent != null && bloqueoVm.bloqueada.value) {
            bloqueoVm.retener(intent)
            return
        }

        val streamUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        val clipUri: Uri? = intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri

        val entrada = evaluarEntradaExterna(
            DatosIntentEntrada(
                accion = accion,
                uriVista = intent.data?.toString(),
                uriEnvio = streamUri?.toString(),
                uriClip = clipUri?.toString(),
            ),
            paquete = packageName,
        )
        when (entrada) {
            // Sin URI: se conserva el comportamiento anterior (el visor informa que no hay archivo).
            EntradaExterna.Ninguna -> abrirDocumento(null, OrigenApertura.EXTERNO)
            // K-ola6 (ronda 2): file:// y URIs propias nunca se abren; el archivo abierto (si hay) no cambia.
            is EntradaExterna.Rechazada -> zipVm.avisar(entrada.motivo)
            is EntradaExterna.Aceptada -> {
                val uri = runCatching { Uri.parse(entrada.uri) }.getOrNull()
                if (uri == null || uri.scheme != ContentResolver.SCHEME_CONTENT) {
                    zipVm.avisar(MENSAJE_URI_EXTERNA_RECHAZADA)
                } else {
                    abrirDocumento(uri, OrigenApertura.EXTERNO)
                }
            }
        }
    }

    /**
     * K-ola6 (ronda 2): apertura interna para pruebas instrumentadas, que ya no pueden usar VIEW con file://.
     * Abre como lo haría un archivo externo (no se registra en recientes) y fuerza [nombre] como nombre visible.
     */
    @VisibleForTesting
    internal fun abrirParaPrueba(uri: Uri, nombre: String) {
        abrirDocumento(uri, OrigenApertura.EXTERNO, nombre = nombre)
    }
}

/** Activity que contiene a [contexto] (o null). */
private fun buscarActividad(contexto: Context): Activity? {
    var c: Context? = contexto
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/** Conecta los ViewModels con las pantallas y con los selectores de documentos del sistema. */
@Composable
private fun VisorApp(
    bloqueoVm: BloqueoViewModel,
    visor: VisorViewModel,
    ajustesVm: AjustesViewModel,
    documentoVm: DocumentoViewModel,
    pdfVm: VisorPdfViewModel,
    narradorVm: NarradorViewModel,
    metadatosVm: MetadatosViewModel,
    edicionVm: EdicionViewModel,
    inicioVm: InicioViewModel,
    zipVm: ExploradorZipViewModel,
    preferencias: PreferenciasInterfaz,
    onAbrirUri: (Uri, OrigenApertura, Long) -> Unit,
    onVolverAlZip: () -> Unit,
    onAbrirExtraido: (Uri) -> Unit,
    onContinuarApertura: (Uri) -> Unit,
    onVolverInicio: () -> Unit,
    onInformacionDetallada: (Boolean) -> Unit,
    tema: Tema,
    onTemaCambio: (Tema) -> Unit,
    modifier: Modifier = Modifier,
) {
    val estado by visor.estado.collectAsState()
    val ajustes by ajustesVm.ajustes.collectAsState()
    val estadoBusqueda by visor.estadoBusqueda.collectAsState()
    val estadoDoc by documentoVm.estado.collectAsState()
    val mensajeDoc by documentoVm.mensaje.collectAsState()
    val recientes by inicioVm.recientes.collectAsState()
    val mensajeInicio by inicioVm.mensaje.collectAsState()
    val posicionPendiente by inicioVm.posicionPendiente.collectAsState()
    val resolver = LocalContext.current.contentResolver
    val selector = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        // Si se cancela el selector, uri es null y no pasa nada.
        if (uri != null) onAbrirUri(uri, OrigenApertura.SELECTOR, 0L)
    }

    // K-ola5: preferencias de la interfaz, con efecto inmediato.
    var detallado by rememberSaveable { mutableStateOf(preferencias.informacionDetallada) }
    var numerosTxt by rememberSaveable { mutableStateOf(preferencias.numerosLineaTxt) }
    var ajustarCodigo by rememberSaveable { mutableStateOf(preferencias.ajustarCodigo) }

    // K-ola5 (I8): todos los selectores de guardado abren en la carpeta del último destino.
    val contratoGuardado = remember {
        CrearDocumentoEnCarpeta { preferencias.ultimoDestino?.let { runCatching { Uri.parse(it) }.getOrNull() } }
    }
    val recordarDestino: (Uri) -> Unit = { preferencias.ultimoDestino = it.toString() }

    // K-44: guardar una conversión (el MIME va en cada pedido).
    val guardarConversion = remember { mutableStateOf(FormatoDocumento.TXT) }
    val snackbar = remember { SnackbarHostState() }
    val alcance = rememberCoroutineScope()

    // ---- K-ola6: ZIP navegable ----
    val pilaZip by zipVm.pila.collectAsState()
    val extraido by zipVm.extraido.collectAsState()
    val extrayendo by zipVm.extrayendo.collectAsState()
    val mensajeZip by zipVm.mensaje.collectAsState()
    val copiaPendiente by zipVm.copiaPendiente.collectAsState()
    val archivoActual by documentoVm.archivo.collectAsState()
    // ZIP original del archivo extraído que se muestra: también se protege al guardar (además de la caché).
    val zipOriginal = extraido?.takeIf { archivoActual?.uri == it.uri }?.uriZip
    /**
     * Ejecuta [accion] con el destino elegido salvo que sea el ZIP original del archivo extraído (comparando el
     * texto y, en IO, la identidad con [mismoArchivo]). En ese caso no escribe ni borra nada. Fuera de un ZIP
     * llama a [accion] directamente.
     */
    val conDestinoProtegido: (Uri, () -> Unit, (Uri) -> Unit) -> Unit = { destino, alRechazar, accion ->
        val zipUri = zipOriginal
        if (zipUri == null) {
            accion(destino)
        } else {
            alcance.launch {
                val mismo = withContext(Dispatchers.IO) {
                    esElOrigen(destino, zipUri) || mismoArchivo(resolver, destino, zipUri) == true
                }
                if (mismo) {
                    alRechazar()
                    snackbar.showSnackbar(MENSAJE_ZIP_ORIGINAL)
                } else {
                    accion(destino)
                }
            }
        }
    }

    // K-52: destino del último guardado correcto, para la acción "Abrir" del mensaje.
    var ultimoGuardado by remember { mutableStateOf<Uri?>(null) }
    // Se captura el destino al mostrar el mensaje: si después se guarda otro archivo, "Abrir" sigue abriendo este.
    val accionAbrir: () -> (() -> Unit)? = { ultimoGuardado?.let { u -> { onAbrirUri(u, OrigenApertura.SELECTOR, 0L) } } }
    val guardarDocumento = rememberLauncherForActivityResult(contratoGuardado) { uri ->
        if (uri != null) {
            recordarDestino(uri)
            conDestinoProtegido(uri, {}) { ultimoGuardado = uri; documentoVm.guardar(it, guardarConversion.value) }
        }
    }
    var avisoPdfVisible by rememberSaveable { mutableStateOf(false) }
    var convertirVisible by rememberSaveable { mutableStateOf(false) }
    val listo = estadoDoc as? EstadoDocumento.Listo
    val lanzarGuardado: (FormatoDocumento) -> Unit = { formato ->
        val mime = when (formato) {
            FormatoDocumento.TXT -> "text/plain"
            FormatoDocumento.MD -> "text/markdown"
            FormatoDocumento.PDF -> "application/pdf"
            else -> null
        }
        if (mime != null) {
            guardarConversion.value = formato
            guardarDocumento.launch(SolicitudGuardado(mime, nombreSalida(listo?.nombre, formato)))
        }
    }
    // K-ola5 (P4): un guardado con avisos en modo básico dice "(con avisos)" y ofrece "Ver".
    var detalleGuardado by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(mensajeDoc) {
        mensajeDoc?.let {
            val detalle = documentoVm.detalleMensaje.value
            mostrarMensajeGuardado(snackbar, it, detalle, accionAbrir())?.let { d -> detalleGuardado = d }
            documentoVm.mensajeMostrado()
        }
    }
    LaunchedEffect(mensajeInicio) {
        mensajeInicio?.let {
            snackbar.showSnackbar(it)
            inicioVm.mensajeMostrado()
        }
    }

    val archivo by documentoVm.archivo.collectAsState()
    val hayOriginalReparado by documentoVm.hayOriginalReparado.collectAsState()
    val estadoNarrador by narradorVm.estado.collectAsState()
    val velocidadNarrador by narradorVm.velocidadActual.collectAsState()
    val avisoNarrador by narradorVm.aviso.collectAsState()
    val estadoMetadatos by metadatosVm.estado.collectAsState()
    val mensajeMetadatos by metadatosVm.mensaje.collectAsState()
    val estadoLista = rememberLazyListState()
    val estadoBloques = rememberLazyListState()
    val guardarReparado = rememberLauncherForActivityResult(contratoGuardado) { uri ->
        if (uri != null) {
            recordarDestino(uri)
            conDestinoProtegido(uri, {}) { ultimoGuardado = uri; documentoVm.repararTxt(it) }
        }
    }
    val guardarCopiaSinMetadatos = rememberLauncherForActivityResult(contratoGuardado) { uri ->
        if (uri != null) {
            recordarDestino(uri)
            conDestinoProtegido(uri, {}) { ultimoGuardado = uri; metadatosVm.guardarCopia(it) }
        }
    }
    // K-ola6 (Z3): copia de un archivo del ZIP; el selector se lanza una sola vez por copia pendiente.
    val guardarCopiaZip = rememberLauncherForActivityResult(contratoGuardado) { uri ->
        if (uri != null) {
            ultimoGuardado = uri
            recordarDestino(uri)
            zipVm.guardarCopia(uri)
        } else {
            zipVm.cancelarCopia()
        }
    }
    LaunchedEffect(copiaPendiente) {
        val p = copiaPendiente
        if (p != null && !p.lanzada) {
            zipVm.copiaLanzada()
            guardarCopiaZip.launch(SolicitudGuardado(p.mime, p.nombre))
        }
    }
    LaunchedEffect(mensajeZip) {
        mensajeZip?.let {
            snackbar.currentSnackbarData?.dismiss()
            // El Snackbar va en otro alcance: mensajeMostrado() cambia la clave y cancelaría la espera de "Abrir".
            // Efecto aceptado: tras una rotación este mensaje ya no se repite.
            val abrir = accionAbrir()
            alcance.launch { mostrarMensajeGuardado(snackbar, it, null, abrir) }
            zipVm.mensajeMostrado()
        }
    }
    LaunchedEffect(mensajeMetadatos) {
        mensajeMetadatos?.let {
            val detalle = metadatosVm.detalleMensaje.value
            mostrarMensajeGuardado(snackbar, it, detalle, accionAbrir())?.let { d -> detalleGuardado = d }
            metadatosVm.mensajeMostrado()
        }
    }
    LaunchedEffect(avisoNarrador) {
        avisoNarrador?.let {
            snackbar.showSnackbar(it)
            narradorVm.avisoMostrado()
        }
    }
    // K-ola5: un archivo abierto con el selector o desde recientes se registra al terminar de clasificarse.
    LaunchedEffect(archivo) {
        archivo?.let {
            inicioVm.archivoAbierto(it.uri, it.nombre, it.formato?.name)
            // K-ola6: el explorador decide si es un ZIP (nuevo, el mismo o uno de adentro) o si cierra el ZIP.
            zipVm.archivoMostrado(it.uri, it.formato, it.nombre)
        }
    }

    // K-24 / K-25: editor mínimo con copia y revisión ortográfica.
    val estadoEdicion by edicionVm.estado.collectAsState()
    val estadoOrtografia by edicionVm.ortografia.collectAsState()
    val mensajeEdicion by edicionVm.mensaje.collectAsState()
    val abrirPendiente by edicionVm.abrirPendiente.collectAsState()
    val guardando by edicionVm.guardando.collectAsState()
    val guardarCopiaEditada = rememberLauncherForActivityResult(contratoGuardado) { uri ->
        if (uri != null) {
            recordarDestino(uri)
            conDestinoProtegido(uri, edicionVm::cancelarGuardado) { edicionVm.guardarCopia(it) }
        } else {
            edicionVm.cancelarGuardado()
        }
    }
    LaunchedEffect(mensajeEdicion) {
        mensajeEdicion?.let {
            val detalle = edicionVm.detalleMensaje.value
            mostrarMensaje(snackbar, it, detalle)?.let { d -> detalleGuardado = d }
            edicionVm.mensajeMostrado()
        }
    }
    LaunchedEffect(estadoEdicion) {
        val e = estadoEdicion
        if (e is EstadoEdicion.NoEditable) {
            // El Snackbar va en otro alcance: cerrar() cambia el estado y cancelaría este efecto.
            edicionVm.cerrar()
            alcance.launch { snackbar.showSnackbar(e.mensaje) }
        }
    }
    detalleGuardado?.let { d ->
        AlertDialog(
            onDismissRequest = { detalleGuardado = null },
            title = { Text("Avisos del guardado") },
            text = { Text(d, modifier = Modifier.testTag("detalle_guardado")) },
            confirmButton = { TextButton(onClick = { detalleGuardado = null }) { Text("Cerrar") } },
        )
    }
    abrirPendiente?.let { uriPendiente ->
        DialogoDescartarCambios(
            alDescartar = {
                edicionVm.cerrar()
                onContinuarApertura(uriPendiente)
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
    val enInicio = estadoDoc is EstadoDocumento.Texto && estado.sesionId == 0
    val esCodigo = esArchivoDeCodigo(archivo?.nombre ?: estado.informacion?.nombre, archivo?.formato)

    // K-ola5 (I3): disponibilidad de todas las herramientas, con su motivo.
    val tamanoArchivo = if (rutaVista == RutaVista.TEXTO) estado.informacion?.tamano else null
    // K-ola6: el archivo mostrado salió de un ZIP (habilita "Guardar copia del archivo").
    val desdeZip = zipOriginal != null
    val estadosHerramientas = estadoHerramientas(rutaVista, archivo?.formato, hayOriginalReparado, tamanoArchivo, desdeZip)

    // ---- K-ola6: explorador ZIP y vista de página HTML ----
    val nivelZip = pilaZip.lastOrNull()
    val esZipListo = listo != null && listo.formato == FormatoDocumento.ZIP && nivelZip?.uri == listo.uri
    var verComoTabla by rememberSaveable(listo?.uri?.toString()) { mutableStateOf(false) }
    val explorando = esZipListo && !verComoTabla
    var filtroVisible by rememberSaveable(nivelZip?.uri?.toString(), nivelZip?.ruta) { mutableStateOf(false) }
    var filtroZip by rememberSaveable(nivelZip?.uri?.toString(), nivelZip?.ruta) { mutableStateOf("") }
    var ordenZip by rememberSaveable { mutableStateOf(OrdenZip.NOMBRE) }

    val estadoPagina by documentoVm.pagina.collectAsState()
    val esHtmlListo = listo != null && listo.formato == FormatoDocumento.HTML
    var modoHtml by rememberSaveable(listo?.uri?.toString()) { mutableStateOf(ModoHtml.TEXTO) }
    val enPagina = esHtmlListo && modoHtml == ModoHtml.PAGINA
    // K-ola6 (ronda 2, P5): en horizontal, selector compacto y aviso en la misma fila (una línea).
    val horizontal = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    var enlacePendiente by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(enPagina) {
        if (enPagina) documentoVm.prepararPagina() else enlacePendiente = null
    }
    LaunchedEffect(estadoPagina, enPagina) {
        val p = estadoPagina
        if (enPagina && p is EstadoPaginaHtml.NoDisponible) {
            modoHtml = ModoHtml.TEXTO
            // En otro alcance: volver a Texto cambia las claves de este efecto y lo cancelaría.
            alcance.launch {
                snackbar.currentSnackbarData?.dismiss()
                snackbar.showSnackbar(p.motivo)
            }
        }
    }
    val alFallarPagina: () -> Unit = {
        modoHtml = ModoHtml.TEXTO
        enlacePendiente = null
        documentoVm.descartarPagina()
        alcance.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(MENSAJE_PAGINA_FALLO)
        }
    }
    val contextoApp = LocalContext.current
    enlacePendiente?.let { url ->
        DialogoEnlace(
            url = url,
            alCopiar = {
                enlacePendiente = null
                copiarAlPortapapeles(contextoApp, url)
                alcance.launch { snackbar.showSnackbar("Enlace copiado") }
            },
            alAbrir = {
                enlacePendiente = null
                val motivo = abrirEnlaceFuera(contextoApp, url)
                if (motivo != null) alcance.launch { snackbar.showSnackbar(motivo) }
            },
            alCancelar = { enlacePendiente = null },
        )
    }
    extrayendo?.let { nombre ->
        DialogoExtrayendo(nombre = nombre, alCancelar = zipVm::cancelarExtraccion)
    }
    var hojaVisible by rememberSaveable { mutableStateOf(false) }
    var informacionVisible by rememberSaveable { mutableStateOf(false) }
    var mostrarAjustes by rememberSaveable { mutableStateOf(false) }

    val leerEnVozAlta: () -> Unit = {
        if (rutaVista == RutaVista.BLOQUES) {
            listo?.let { narradorVm.narrarDocumento(it.documento) }
        } else if (rutaVista == RutaVista.TEXTO) {
            // TXT: desde la primera línea visible, leyendo en flujo (sin cargar todo el archivo).
            narradorVm.narrarLineas(visor.lineasDesde(estadoLista.firstVisibleItemIndex + 1L))
        }
    }
    val ejecutarHerramienta: (Herramienta) -> Unit = { h ->
        val actual = archivo
        when (h) {
            Herramienta.CONVERTIR -> convertirVisible = true
            Herramienta.GUARDAR_PDF -> avisoPdfVisible = true
            Herramienta.REPARAR ->
                if (rutaVista == RutaVista.BLOQUES) {
                    narradorVm.detener()
                    documentoVm.repararCaracteres()
                } else {
                    guardarReparado.launch(
                        SolicitudGuardado("text/plain", nombreConSufijo(actual?.nombre, FormatoDocumento.TXT, "_reparado")),
                    )
                }
            Herramienta.DESHACER_REPARACION -> {
                narradorVm.detener()
                documentoVm.deshacerReparacion()
            }
            Herramienta.METADATOS -> actual?.let { metadatosVm.abrir(it) }
            Herramienta.EDITAR -> actual?.let {
                narradorVm.detener()
                edicionVm.abrir(it)
            }
            Herramienta.GUARDAR_COPIA_ZIP -> zipVm.pedirCopiaDelExtraido()
            Herramienta.INFORMACION -> informacionVisible = true
            Herramienta.LEER_EN_VOZ_ALTA -> leerEnVozAlta()
        }
    }
    if (hojaVisible && !enInicio) {
        HojaHerramientas(
            estados = estadosHerramientas,
            alElegir = { h ->
                hojaVisible = false
                ejecutarHerramienta(h)
            },
            alCerrar = { hojaVisible = false },
        )
    }
    val opcionesConvertir = listo?.let { l -> opcionesConversion(l.formato).filter { it != FormatoDocumento.PDF } }.orEmpty()
    if (convertirVisible && opcionesConvertir.isNotEmpty()) {
        DialogoConvertir(
            opciones = opcionesConvertir,
            alElegir = { formato ->
                convertirVisible = false
                lanzarGuardado(formato)
            },
            alCancelar = { convertirVisible = false },
        )
    }
    val informeAbierto = estadoMetadatos
    if (informeAbierto != null) {
        PanelMetadatos(
            estado = informeAbierto,
            alGuardarCopia = {
                val a = archivo
                val formato = a?.formato
                if (a != null && formato != null) {
                    guardarCopiaSinMetadatos.launch(SolicitudGuardado(mimeDe(formato), nombreConSufijo(a.nombre, formato, "_sin_metadatos")))
                }
            },
            alCerrar = metadatosVm::cerrar,
            formato = archivo?.formato,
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
    // K-ola5: la información técnica (codificación, MIME, saltos) vive en la herramienta Información.
    val archivoInfo = archivo
    val metaNoTexto by produceState<MetadatosArchivo?>(null, archivoInfo?.uri, informacionVisible, rutaVista) {
        value = null
        val uri = archivoInfo?.uri
        if (informacionVisible && uri != null && rutaVista != RutaVista.TEXTO) {
            value = withContext(Dispatchers.IO) { runCatching { MetadatosArchivo.consultar(resolver, uri) }.getOrNull() }
        }
    }
    LaunchedEffect(enInicio) { if (enInicio) informacionVisible = false }
    if (informacionVisible && archivoInfo != null) {
        val datos = if (rutaVista == RutaVista.TEXTO) {
            datosInformacionTexto(estado, archivoInfo.nombre, archivoInfo.formato, esCodigo)
        } else {
            datosInformacionDocumento(metaNoTexto, archivoInfo.nombre, archivoInfo.formato, rutaVista)
        }
        PanelInformacion(datos = datos, detallado = detallado, onCerrar = { informacionVisible = false })
    }
    val altoContraste = if (ajustes.altoContraste) coloresAltoContraste(esTemaOscuro(tema)) else null
    val contenidoAlterno: (@Composable () -> Unit)? = if (estadoDoc is EstadoDocumento.Texto) {
        null
    } else {
        {
            when {
                // K-ola6 (Z1): un ZIP se muestra como explorador de carpetas; la tabla queda en "Ver como tabla".
                explorando -> ExploradorZip(
                    nombreZip = nivelZip.nombre,
                    ruta = nivelZip.ruta,
                    indice = nivelZip.indice,
                    filtroVisible = filtroVisible,
                    filtro = filtroZip,
                    alCambiarFiltro = { filtroZip = it },
                    alCerrarFiltro = {
                        filtroVisible = false
                        filtroZip = ""
                    },
                    orden = ordenZip,
                    alCambiarOrden = { ordenZip = it },
                    alIrA = zipVm::irA,
                    alAbrir = { e -> zipVm.abrirEntrada(e) { uri, _ -> onAbrirExtraido(uri) } },
                    alGuardarCopia = zipVm::pedirCopiaDeEntrada,
                    alVerComoTabla = { verComoTabla = true },
                )
                // K-ola6 (H1): vista de página del HTML en el WebView aislado de K-50.
                enPagina -> ContenidoPaginaHtml(
                    mostrarAviso = !horizontal,
                    estado = estadoPagina,
                    tamanoLetraSp = ajustes.tamanoFuente.toFloat(),
                    alTocarEnlace = { enlacePendiente = it },
                    alFallar = alFallarPagina,
                )
                else -> Column(Modifier.fillMaxSize()) {
                    if (esZipListo && verComoTabla) BarraVerExplorador(alVolver = { verComoTabla = false })
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        ContenidoDocumento(
                            estado = estadoDoc,
                            ajustes = ajustes,
                            visorPdf = pdfVm,
                            alAbrirComoTexto = { uri -> documentoVm.abrirComoTexto(uri, visor::abrirArchivo) },
                            colorTexto = altoContraste?.let { Color(it.texto) } ?: Color.Unspecified,
                            colorFondo = altoContraste?.let { Color(it.fondo) } ?: Color.Unspecified,
                            estadoBloques = estadoBloques,
                        )
                    }
                }
            }
        }
    }
    // K-07r: botón y panel "Análisis". El panel solo existe con un resultado; no bloquea la vista.
    val estadoAnalisis by documentoVm.analisis.collectAsState()
    var panelAnalisisVisible by rememberSaveable { mutableStateOf(false) }
    val botonAnalisis: (@Composable (Modifier) -> Unit)? = if (estadoAnalisis is EstadoAnalisis.Inactivo) {
        null
    } else {
        { m: Modifier -> BotonAnalisis(estadoAnalisis, m) { panelAnalisisVisible = true } }
    }
    val resultadoAnalisis = (estadoAnalisis as? EstadoAnalisis.Listo)?.resultado
    LaunchedEffect(resultadoAnalisis == null) {
        // Un panel abierto no debe reaparecer con el análisis del archivo siguiente.
        if (resultadoAnalisis == null) panelAnalisisVisible = false
    }
    if (panelAnalisisVisible && resultadoAnalisis != null) {
        PanelAnalisis(resultadoAnalisis, detallado = detallado) { panelAnalisisVisible = false }
    }
    if (mostrarAjustes) {
        PanelAjustesLectura(
            ajustes = ajustes,
            onCambio = ajustesVm::actualizar,
            onCerrar = { mostrarAjustes = false },
            tema = tema,
            onTema = onTemaCambio,
            numerosLineaTxt = numerosTxt,
            onNumerosLineaTxt = {
                numerosTxt = it
                preferencias.numerosLineaTxt = it
            },
            ajustarCodigo = ajustarCodigo,
            onAjustarCodigo = {
                ajustarCodigo = it
                preferencias.ajustarCodigo = it
            },
            informacionDetallada = detallado,
            onInformacionDetallada = {
                detallado = it
                onInformacionDetallada(it)
            },
            // K-56: "Bloqueo de la app" (apagado por defecto).
            seccionExtra = {
                val contextoBloqueo = LocalContext.current
                val disponibilidadHuella = remember { HuellaBiometrica.disponibilidad(contextoBloqueo) }
                val estadoBloqueo by bloqueoVm.estado.collectAsState()
                val activadoBloqueo by bloqueoVm.activado.collectAsState()
                SeccionBloqueo(
                    estado = estadoBloqueo.copy(activado = activadoBloqueo),
                    disponibilidadHuella = disponibilidadHuella,
                    acciones = bloqueoVm,
                )
            },
        )
    }

    // ---- K-ola5 (S1): posición de lectura ----
    // Se anota la primera fila visible del archivo abierto; se guarda al salir o al cambiar de archivo.
    val uriAbierta = archivo?.uri
    LaunchedEffect(uriAbierta, rutaVista) {
        if (uriAbierta == null) return@LaunchedEffect
        val lista = if (rutaVista == RutaVista.BLOQUES) estadoBloques else estadoLista
        snapshotFlow { lista.firstVisibleItemIndex }.collect { indice ->
            // Mientras falta restaurar la posición guardada no se anota (se perdería la guardada).
            if (inicioVm.posicionPendiente.value?.uri != uriAbierta) {
                inicioVm.anotarPosicion(uriAbierta, posicionParaGuardar(rutaVista, indice))
            }
        }
    }
    // Vista de bloques: un documento nuevo empieza arriba, salvo que haya que restaurar su posición.
    LaunchedEffect(listo?.uri) {
        val uri = listo?.uri ?: return@LaunchedEffect
        if (inicioVm.posicionPendiente.value?.uri != uri) estadoBloques.scrollToItem(0)
    }

    val lectorPantallaActivo = rememberLectorPantallaActivo()
    var barrasVisiblesAhora by remember { mutableStateOf(true) }
    // Cada archivo empieza con las barras visibles (también las del sistema).
    LaunchedEffect(enInicio) { if (enInicio) barrasVisiblesAhora = true }
    val editando = estadoEdicion as? EstadoEdicion.Editando

    // K-ola5 (S2): con las barras propias ocultas también se ocultan las del sistema (modo inmersivo).
    // Un deslizamiento desde el borde las muestra un momento, y el gesto de volver sigue funcionando.
    val vista = LocalView.current
    val inmersivo = !enInicio && editando == null && !barrasVisiblesAhora
    DisposableEffect(inmersivo) {
        val ventana = buscarActividad(vista.context)?.window
        val control = if (ventana != null) WindowCompat.getInsetsController(ventana, vista) else null
        if (control != null) {
            if (inmersivo) {
                control.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                control.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                control.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        // K-56: si el contenido sale de la composición (la app se bloquea), las barras del sistema vuelven a verse.
        onDispose { if (inmersivo) control?.show(WindowInsetsCompat.Type.systemBars()) }
    }
    // K-ola6: dentro de un ZIP, Atrás (y la flecha) sube una carpeta; desde un archivo extraído (o la raíz de un
    // ZIP que salió de otro) vuelve al ZIP, en la misma carpeta; en la raíz hace lo de siempre (inicio).
    val volver: () -> Unit = {
        when {
            explorando && nivelZip.ruta.isNotEmpty() -> zipVm.subir()
            zipVm.hayZipAnterior() -> onVolverAlZip()
            else -> onVolverInicio()
        }
    }
    val descripcionVolver = when {
        explorando && nivelZip.ruta.isNotEmpty() -> "Subir a la carpeta anterior"
        extraido != null -> "Volver a ${extraido?.nombreZip}"
        pilaZip.size > 1 -> "Volver a ${pilaZip[pilaZip.size - 2].nombre}"
        else -> "Volver al inicio"
    }
    val tituloVisor = extraido?.let { tituloDesdeZip(it.nombreVisible, it.nombreZip) }
        ?: nivelZip?.takeIf { esZipListo && it.contenedor != null }?.let { tituloDesdeZip(it.nombre, it.contenedor!!) }
        ?: archivo?.nombre ?: estado.informacion?.nombre
    // Atrás en el modo lectura vuelve al inicio (el panel de búsqueda, si está abierto, se cierra antes).
    BackHandler(enabled = !enInicio && editando == null) { volver() }

    Box(modifier = modifier.fillMaxSize()) {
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
                                    SolicitudGuardado(
                                        mimeDe(editando.formato),
                                        nombreConSufijo(editando.nombre, editando.formato, "_editado"),
                                    ),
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
                        fuente = ajustes.fuente,
                        esCodigo = esArchivoDeCodigo(editando.nombre, editando.formato),
                    )
                }
            },
            visor = {
                // K-52: fundido corto al pasar del inicio al lector y de vuelta (respeta la escala de animaciones del sistema).
                Crossfade(targetState = enInicio, animationSpec = tween(DURACION_FUNDIDO_MS), label = "inicioVisor") { mostrarInicio ->
                if (mostrarInicio) {
                    PantallaInicio(
                        recientes = recientes,
                        alAbrir = { selector.launch(arrayOf("*/*")) },
                        alAbrirReciente = { r ->
                            inicioVm.abrirReciente(r) { uri -> onAbrirUri(uri, OrigenApertura.RECIENTE, r.posicion) }
                        },
                        alQuitarReciente = { r -> runCatching { Uri.parse(r.uri) }.getOrNull()?.let(inicioVm::olvidar) },
                        modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing),
                        alAjustes = { mostrarAjustes = true },
                    )
                } else {
                    val leer = estadosHerramientas.firstOrNull { it.herramienta == Herramienta.LEER_EN_VOZ_ALTA }
                    PantallaVisor(
                        contenidoAlterno = contenidoAlterno,
                        estadoLista = estadoLista,
                        estado = estado,
                        onAbrir = { selector.launch(arrayOf("*/*")) },
                        resolverSalto = visor::resolverSalto,
                        obtenerLinea = visor::obtenerLinea,
                        lineaEnCache = visor::lineaEnCache,
                        prepararSalto = visor::prepararSalto,
                        ajustes = ajustes,
                        tema = tema,
                        estadoBusqueda = estadoBusqueda,
                        onBuscar = visor::buscarTexto,
                        onSiguiente = visor::siguienteCoincidencia,
                        onCancelarBusqueda = visor::cancelarBusqueda,
                        onReiniciarBusqueda = visor::reiniciarBusqueda,
                        nombreArchivo = tituloVisor,
                        onVolver = volver,
                        descripcionVolver = descripcionVolver,
                        debajoBarraSuperior = if (esHtmlListo) {
                            {
                                if (horizontal) {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        SelectorVistaHtml(
                                            modo = modoHtml,
                                            alCambiar = { modoHtml = it },
                                            modifier = Modifier.width(260.dp),
                                            compacto = true,
                                        )
                                        val p = estadoPagina
                                        if (enPagina && p is EstadoPaginaHtml.Lista) {
                                            AvisoVistaPagina(textoAvisosPagina(p.avisos), Modifier.weight(1f), unaLinea = true)
                                        }
                                    }
                                } else {
                                    SelectorVistaHtml(modo = modoHtml, alCambiar = { modoHtml = it })
                                }
                            }
                        } else {
                            null
                        },
                        // Explorador: Buscar filtra la carpeta actual. Página: Buscar deshabilitado (la búsqueda
                        // trabaja sobre el texto de los bloques, en la vista Texto).
                        buscarPropio = when {
                            explorando -> BuscarPropio(true) {
                                if (filtroVisible) filtroZip = ""
                                filtroVisible = !filtroVisible
                            }
                            enPagina -> BuscarPropio(false) {}
                            else -> null
                        },
                        barrasFijas = enPagina,
                        barraInferior = {
                            BarraInferiorLectura(
                                leer = leer,
                                alLeer = leerEnVozAlta,
                                alLeerNoDisponible = { motivo ->
                                    alcance.launch {
                                        snackbar.currentSnackbarData?.dismiss()
                                        snackbar.showSnackbar(motivo)
                                    }
                                },
                                alAjustes = { mostrarAjustes = true },
                                botonAnalisis = botonAnalisis,
                                alHerramientas = { hojaVisible = true },
                            )
                        },
                        sobreBarraInferior = {
                            ControlesNarrador(
                                estado = estadoNarrador,
                                alPausar = narradorVm::pausar,
                                alReanudar = narradorVm::reanudar,
                                alDetener = narradorVm::detener,
                                alCambiarVelocidad = narradorVm::velocidad,
                                velocidad = velocidadNarrador,
                            )
                        },
                        lectorPantallaActivo = lectorPantallaActivo,
                        filasBusqueda = if (explorando || enPagina) null else listo?.filas,
                        estadoListaBloques = estadoBloques,
                        esCodigo = esCodigo,
                        numerosTxt = numerosTxt,
                        ajustarCodigo = ajustarCodigo,
                        claveArchivo = uriAbierta?.toString(),
                        alCambiarVisibilidadBarras = { barrasVisiblesAhora = it },
                    )
                }
                }
            },
        )
        // ---- K-ola5 (S1): restaurar la posición al abrir desde recientes ----
        // Van DESPUÉS del visor en la composición: así corren tras el "volver al inicio" de cada sesión nueva.
        val pendiente = posicionPendiente
        val lineaAlcanzada = pendiente != null && rutaVista == RutaVista.TEXTO && archivo?.uri == pendiente.uri &&
            (estado.lineasConocidas >= pendiente.posicion || estado.indexadoCompleto)
        LaunchedEffect(lineaAlcanzada, estado.sesionId) {
            val p = pendiente
            if (!lineaAlcanzada || p == null) return@LaunchedEffect
            val total = estado.lineasConocidas
            if (total > 0L) {
                val indice = indiceParaRestaurar(RutaVista.TEXTO, p.posicion)
                    .coerceAtMost((total - 1L).coerceAtMost((Int.MAX_VALUE - 1).toLong()).toInt())
                val sesion = estado.sesionId
                withContext(Dispatchers.IO) { visor.prepararSalto(sesion, indice + 1L) }
                estadoLista.scrollToItem(indice)
            }
            inicioVm.posicionRestaurada()
        }
        LaunchedEffect(pendiente, listo) {
            val p = pendiente ?: return@LaunchedEffect
            val l = listo
            if (l != null && l.uri == p.uri) {
                if (l.filas.isNotEmpty()) {
                    estadoBloques.scrollToItem(indiceParaRestaurar(RutaVista.BLOQUES, p.posicion).coerceAtMost(l.filas.size - 1))
                }
                inicioVm.posicionRestaurada()
            } else if (archivo?.uri == p.uri && rutaVista == RutaVista.PDF) {
                inicioVm.posicionRestaurada() // el visor de PDF no guarda posición
            }
        }

        if (estadoEdicion is EstadoEdicion.Cargando) {
            CircularProgressIndicator(
                modifier = Modifier
                    .align(Alignment.Center)
                    .semantics { contentDescription = "Cargando el editor" },
            )
        }
        val margenInferior = if (!enInicio && editando == null && barrasVisiblesAhora) 64.dp else 0.dp
        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .then(if (editando != null) Modifier.imePadding() else Modifier)
                .padding(bottom = margenInferior),
        )
    }
}

/**
 * Alterna entre el editor y el visor. El visor vive dentro de un SaveableStateProvider: al abrir el
 * editor su estado local (búsqueda y su consulta, último resultado desplazado, desplazamiento del texto,
 * barras) se guarda y se restaura al volver, en vez de perderse.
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

/**
 * Modo lectura (K-ola5): el texto ocupa toda la pantalla. Arriba, la barra con volver, el nombre del
 * archivo y Buscar (el panel de búsqueda, con "Ir a línea" en TEXTO, se abre debajo); abajo, la barra
 * [barraInferior]. Un toque en el área del texto muestra u oculta las dos barras; con un lector de
 * pantalla activo quedan siempre visibles. Los controles del narrador ([sobreBarraInferior]) se ven
 * siempre que el narrador esté activo, aunque las barras estén ocultas.
 */
@Composable
fun PantallaVisor(
    estado: EstadoVisor,
    onAbrir: () -> Unit,
    resolverSalto: (String) -> ResultadoSalto,
    obtenerLinea: (Int, Long) -> Linea?,
    lineaEnCache: (Int, Long) -> Linea?,
    prepararSalto: (Int, Long) -> Unit,
    ajustes: AjustesLectura = AjustesLectura(),
    tema: Tema = Tema.SISTEMA,
    estadoBusqueda: EstadoBusqueda = EstadoBusqueda.Inactiva,
    onBuscar: (String, Charset, Boolean) -> Unit = { _, _, _ -> },
    onSiguiente: () -> Unit = {},
    onCancelarBusqueda: () -> Unit = {},
    onReiniciarBusqueda: () -> Unit = {},
    modifier: Modifier = Modifier,
    // K-44: si no es null, reemplaza al visor de texto (PDF, vista de bloques, error o cargando).
    contenidoAlterno: (@Composable () -> Unit)? = null,
    // K-ola3: estado de la lista, elevado para saber cuál es la primera línea visible (narrador).
    estadoLista: LazyListState = rememberLazyListState(),
    nombreArchivo: String? = null,
    onVolver: () -> Unit = {},
    barraInferior: (@Composable () -> Unit)? = null,
    sobreBarraInferior: (@Composable () -> Unit)? = null,
    lectorPantallaActivo: Boolean = false,
    // K-ola5: búsqueda en la vista de bloques (filas ya preparadas y su lista).
    filasBusqueda: List<FilaPreparada>? = null,
    estadoListaBloques: LazyListState? = null,
    esCodigo: Boolean = false,
    numerosTxt: Boolean = false,
    // K-ola5 (a): false = el código no se parte; las líneas largas se recorren en horizontal.
    ajustarCodigo: Boolean = true,
    // Cambia con cada archivo: las barras vuelven a verse al abrir otro.
    claveArchivo: String? = null,
    alCambiarVisibilidadBarras: (Boolean) -> Unit = {},
    // K-ola6: descripción de la flecha (dentro de un ZIP vuelve a la carpeta o al ZIP, no al inicio).
    descripcionVolver: String = "Volver al inicio",
    // K-ola6: fila debajo de la barra superior (selector "Texto | Página"); se oculta junto con las barras.
    debajoBarraSuperior: (@Composable () -> Unit)? = null,
    // K-ola6: Buscar propio de la vista (filtro del explorador ZIP, o deshabilitado en la vista Página).
    buscarPropio: BuscarPropio? = null,
    // K-ola6: true = las barras quedan visibles y un toque no las oculta (vista Página: el WebView recibe los toques).
    barrasFijas: Boolean = false,
) {
    val textoActivo = contenidoAlterno == null
    var campo by rememberSaveable { mutableStateOf("") }
    var mensaje by rememberSaveable { mutableStateOf<String?>(null) }
    var sesionVista by rememberSaveable { mutableIntStateOf(0) }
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

    // K-ola5: barras. Empiezan visibles con cada archivo; con lector de pantalla no se ocultan.
    var barrasOcultas by rememberSaveable(claveArchivo) { mutableStateOf(false) }
    val visibles = barrasVisibles(barrasOcultas, lectorPantallaActivo || barrasFijas)
    LaunchedEffect(visibles) { alCambiarVisibilidadBarras(visibles) }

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

    // K-18 / K-35: presentación del área de lectura. Alto contraste usa colores literales (core/Contraste.kt).
    val temaOscuro = esTemaOscuro(tema)
    val colores = if (ajustes.altoContraste) coloresAltoContraste(temaOscuro) else null
    val colorTexto = if (colores != null) Color(colores.texto) else Color.Unspecified
    val fondoLectura = if (colores != null) Modifier.background(Color(colores.fondo)) else Modifier
    val tamanoSp = ajustes.tamanoFuente.sp
    val interlineadoSp = (ajustes.tamanoFuente * ajustes.interlineado).sp
    // K-ola5 (I5): el código va en monoespaciada aunque la fuente elegida sea otra.
    val familiaLectura = if (esCodigo) FontFamily.Monospace else familiaDe(ajustes.fuente)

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
                    // recién después se desplaza.
                    withContext(Dispatchers.IO) { prepararSalto(idSesion, r.indice + 1L) }
                    if (sesionVigente == idSesion) estadoLista.scrollToItem(r.indice)
                }
            }
            is ResultadoSalto.Mensaje -> mensaje = r.texto
        }
    }
    val irALinea: () -> Unit = { saltarALinea(campo) }

    // ---- K-17b: búsqueda en el visor de texto ----
    val busquedaAccesible = textoActivo && estado.sesionId > 0 && !estado.cargando && !estado.error &&
        !estado.sinLecturaPorVentanas
    val charsetBusqueda = charsetDeBusqueda(estado.informacion)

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

    // ---- K-ola5: búsqueda en la vista de bloques (en memoria, sobre las filas ya preparadas) ----
    val busquedaBloquesAccesible = !textoActivo && filasBusqueda != null && estadoListaBloques != null
    var estadoBusquedaBloques by remember(filasBusqueda) { mutableStateOf<EstadoBusqueda>(EstadoBusqueda.Inactiva) }
    var ultimaFila by remember(filasBusqueda) { mutableStateOf<Int?>(null) }
    var textosFilas by remember(filasBusqueda) { mutableStateOf<List<String>?>(null) }
    val buscarEnBloques: (Boolean) -> Unit = { siguiente ->
        val filas = filasBusqueda
        val lista = estadoListaBloques
        if (filas != null && lista != null) {
            alcance.launch {
                val textos = textosFilas ?: withContext(Dispatchers.Default) { filas.map(::textoDeFilaPreparada) }
                    .also { textosFilas = it }
                when (val r = buscarEnFilas(textos, consultaBusqueda, ignorarMayusculas, if (siguiente) ultimaFila else null)) {
                    is ResultadoBusquedaFilas.Encontrada -> {
                        ultimaFila = r.indice
                        estadoBusquedaBloques = EstadoBusqueda.Encontrada(r.indice + 1L, r.indice.toLong())
                        lista.scrollToItem(r.indice)
                    }
                    ResultadoBusquedaFilas.AlFinal -> {
                        ultimaFila = null
                        estadoBusquedaBloques = EstadoBusqueda.LlegoAlFinal
                    }
                    ResultadoBusquedaFilas.SinResultados -> {
                        ultimaFila = null
                        estadoBusquedaBloques = EstadoBusqueda.NoEncontrada
                    }
                    ResultadoBusquedaFilas.ConsultaVacia ->
                        estadoBusquedaBloques = EstadoBusqueda.Error("Escribe un texto para buscar")
                }
            }
        }
    }

    // Abrir/cerrar el panel (I4). Al cerrar: cancelar(), reiniciar() y ocultar. No toca la lista.
    val alternarBusqueda: () -> Unit = {
        if (mostrarBusqueda) {
            onCancelarBusqueda()
            onReiniciarBusqueda()
            ultimoResultadoDesplazado = null
            estadoBusquedaBloques = EstadoBusqueda.Inactiva
            ultimaFila = null
            mostrarBusqueda = false
        } else {
            mostrarBusqueda = true
        }
    }
    BackHandler(enabled = mostrarBusqueda) { alternarBusqueda() }
    // K-ola5 (P5): con el panel abierto pero las barras ocultas, Atrás primero muestra las barras (no cierra
    // un panel que no se ve). Se declara después: el último BackHandler activo tiene prioridad.
    BackHandler(enabled = mostrarBusqueda && !visibles) { barrasOcultas = false }

    // Si ya no hay dónde buscar, el panel se cierra; si la codificación no es compatible, se cancela.
    LaunchedEffect(busquedaAccesible, busquedaBloquesAccesible, charsetBusqueda) {
        if (!busquedaAccesible && !busquedaBloquesAccesible) mostrarBusqueda = false
        if (!busquedaAccesible || charsetBusqueda == null) {
            onCancelarBusqueda()
            onReiniciarBusqueda()
            ultimoResultadoDesplazado = null
        }
    }

    // K-ola5 (R6): en código sin ajuste, la fila del resultado ubica la coincidencia y se desplaza en horizontal.
    var objetivoHorizontal by remember(claveArchivo) { mutableStateOf<ObjetivoHorizontal?>(null) }

    // I6: Encontrada(linea, offset) desplaza UNA vez por resultado, con el mismo procedimiento de
    // "Ir a línea". No se repite al recomponer ni al rotar, y solo si es de la sesión actual.
    LaunchedEffect(estadoBusqueda) {
        val e = estadoBusqueda
        if (e is EstadoBusqueda.Encontrada &&
            e.offset != ultimoResultadoDesplazado &&
            sesionDeBusqueda == estado.sesionId
        ) {
            ultimoResultadoDesplazado = e.offset
            objetivoHorizontal = ObjetivoHorizontal(e.linea, e.offset, consultaBusqueda, ignorarMayusculas)
            saltarALinea(e.linea.toString())
        }
    }

    // ---- K-ola5 (I5): números de línea ----
    val conNumeros = textoActivo && estado.mostrandoLineas && mostrarNumerosDeLinea(esCodigo, numerosTxt)
    val medidor = rememberTextMeasurer()
    val densidad = LocalDensity.current
    // K-ola5 (P6): el ancho no salta mientras se indexa: parte de un mínimo estable y solo crece.
    var digitosPrevios by remember(claveArchivo) { mutableIntStateOf(0) }
    val digitos = digitosNumeroLinea(estado.totalLineas, estado.lineasConocidas, estado.progreso, digitosPrevios)
    SideEffect { digitosPrevios = digitos }
    val anchoNumero: Dp? = if (conNumeros) {
        remember(digitos, ajustes.tamanoFuente, densidad) {
            val px = medidor.measure(
                "0".repeat(digitos),
                TextStyle(fontFamily = FontFamily.Monospace, fontSize = ajustes.tamanoFuente.sp),
            ).size.width
            with(densidad) { px.toDp() }
        }
    } else {
        null
    }

    // K-ola5 (a): código sin ajuste de línea (solo con números, es decir, en archivos de código).
    val sinAjuste = conNumeros && esCodigo && !ajustarCodigo
    val desplazamientoH = remember(claveArchivo) { ScrollState(0) }
    // R2: ancho real (en px, medido al dibujar cada fila) del texto más ancho visto; solo crece.
    var anchoTextoMaxPx by remember(claveArchivo, ajustes.tamanoFuente, familiaLectura) { mutableIntStateOf(0) }
    // Estilo idéntico al de las filas (incluye el espaciado entre letras del tema) para medir la marca (R7).
    val estiloFila = LocalTextStyle.current.merge(
        TextStyle(fontSize = tamanoSp, lineHeight = interlineadoSp, fontFamily = familiaLectura),
    )
    val anchoMarcaPx = remember(estiloFila) { medidor.measure(MARCA_LINEA_CORTADA, estiloFila).size.width }
    val margenDerechoPx = with(densidad) { MARGEN_DERECHO_SIN_AJUSTE.roundToPx() }
    val fijoSinAjustePx = anchoNumero?.let { with(densidad) { (it + 28.dp).roundToPx() } } ?: 0
    val limiteTextoPx = limiteTextoSinAjustePx(fijoSinAjustePx, margenDerechoPx, anchoMarcaPx)

    val animEntrada = expandVertically(tween(MS_ANIMACION_BARRAS)) + fadeIn(tween(MS_ANIMACION_BARRAS))
    val animSalida = shrinkVertically(tween(MS_ANIMACION_BARRAS)) + fadeOut(tween(MS_ANIMACION_BARRAS))
    val esquema = MaterialTheme.colorScheme

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(esquema.surface)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .statusBarsPadding(),
    ) {
        AnimatedVisibility(visible = visibles, enter = animEntrada, exit = animSalida) {
            Column(modifier = Modifier.fillMaxWidth().background(esquema.surface)) {
                BarraSuperiorLectura(
                    nombre = nombreArchivo,
                    alVolver = onVolver,
                    buscarVisible = buscarPropio != null || textoActivo || busquedaBloquesAccesible,
                    buscarHabilitado = buscarPropio?.habilitado ?: (busquedaAccesible || busquedaBloquesAccesible),
                    alBuscar = buscarPropio?.alBuscar ?: alternarBusqueda,
                    descripcionVolver = descripcionVolver,
                )
                Separador()
                debajoBarraSuperior?.invoke()
                // Panel justo debajo de la barra superior. Abrirlo no reconstruye la lista ni la mueve.
                if (mostrarBusqueda && busquedaAccesible) {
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
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
                    )
                    if (estado.mostrandoLineas) {
                        FilaIrALinea(
                            campo = campo,
                            onCampo = { nuevo -> campo = nuevo.filter { c -> c in '0'..'9' }.take(19) },
                            mensaje = mensaje,
                            onIr = irALinea,
                        )
                    }
                    Separador()
                } else if (mostrarBusqueda && busquedaBloquesAccesible) {
                    BarraBusqueda(
                        consulta = consultaBusqueda,
                        alCambiarConsulta = { consultaBusqueda = it },
                        ignorarMayusculas = ignorarMayusculas,
                        alCambiarIgnorar = { ignorarMayusculas = it },
                        estado = estadoBusquedaBloques,
                        alBuscar = { buscarEnBloques(false) },
                        alSiguiente = { buscarEnBloques(true) },
                        alCancelar = {},
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        textoEncontrada = { "Encontrado en el bloque ${formatearMiles(it)}" },
                    )
                    Separador()
                }
            }
        }

        val alternarBarras by rememberUpdatedState { barrasOcultas = !barrasOcultas }
        val desplazandose by rememberUpdatedState {
            estadoLista.isScrollInProgress || estadoListaBloques?.isScrollInProgress == true ||
                desplazamientoTexto.isScrollInProgress || desplazamientoH.isScrollInProgress
        }
        // K-ola5 (R1): en el teléfono, el desplazamiento puede terminar (o anotarse) un instante antes de
        // que llegue el toque que lo "frena"; por eso se guarda cuándo terminó el último y los toques
        // cercanos no cuentan.
        val registroDesplazamiento = remember { RegistroDesplazamiento() }
        LaunchedEffect(estadoLista, estadoListaBloques, desplazamientoTexto, desplazamientoH) {
            snapshotFlow { desplazandose() }.collect { activo ->
                registroDesplazamiento.cambio(activo, SystemClock.uptimeMillis())
            }
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(esquema.background)
                // Un toque (sin arrastre) fuera de botones y enlaces muestra u oculta las barras. Los
                // hijos que lo consumen (botones, desplazamiento) lo cancelan. K-ola5 (P2): un toque que
                // frena el desplazamiento por inercia no cuenta: se mira al bajar el dedo, en la pasada
                // Initial (antes de que la lista detenga la inercia), y tampoco cuenta si el desplazamiento
                // terminó hace menos de MARGEN_TOQUE_TRAS_DESPLAZAMIENTO_MS (R1).
                .pointerInput(lectorPantallaActivo, barrasFijas) {
                    if (!lectorPantallaActivo && !barrasFijas) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            val alterna = registroDesplazamiento.toqueAlterna(desplazandose(), SystemClock.uptimeMillis())
                            val arriba = waitForUpOrCancellation()
                            if (arriba != null && alterna) alternarBarras()
                        }
                    }
                }
                .testTag("area_lectura"),
        ) {
            when {
                contenidoAlterno != null -> contenidoAlterno()
                estado.sesionId == 0 -> Button(
                    onClick = onAbrir,
                    shape = FormaControl,
                    modifier = Modifier.align(Alignment.Center),
                ) { Text("Abrir archivo") }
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
                                color = esquema.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            )
                            Text(
                                text = MENSAJE_BUSQUEDA_NO_DISPONIBLE,
                                style = MaterialTheme.typography.bodyMedium,
                                color = esquema.onSurfaceVariant,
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
                                fontFamily = familiaLectura,
                            )
                        }
                    }
                }
                estado.vacio -> MensajeCentrado("Archivo vacío")
                estado.mostrandoLineas -> {
                    val cantidad = estado.lineasConocidas.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                    // Zona de lectura: sobre el fondo, padding horizontal de 16 dp y sin rayas alternas.
                    if (sinAjuste && anchoNumero != null) {
                        // K-ola5 (a): el código no se parte. Un solo desplazamiento horizontal envuelve la
                        // lista; su ancho sale de la línea más larga vista hasta ahora (solo crece, con
                        // tope). Los números se corren con el desplazamiento para quedar fijos a la izquierda.
                        BoxWithConstraints(modifier = Modifier.fillMaxSize().then(fondoLectura)) {
                            val anchoVista = constraints.maxWidth
                            val anchoContenidoPx = anchoSinAjustePx(
                                anchoTextoPx = anchoTextoMaxPx,
                                fijoPx = fijoSinAjustePx,
                                margenPx = margenDerechoPx,
                                anchoMarcaPx = anchoMarcaPx,
                                anchoVistaPx = anchoVista,
                            )
                            val objetivo = objetivoHorizontal
                            LazyColumn(
                                state = estadoLista,
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .horizontalScroll(desplazamientoH)
                                    .requiredWidth(with(densidad) { anchoContenidoPx.toDp() })
                                    .testTag("lista_lineas"),
                            ) {
                                items(count = cantidad) { indice ->
                                    FilaLinea(
                                        idSesion = estado.sesionId,
                                        numero = indice + 1L,
                                        obtenerLinea = obtenerLinea,
                                        lineaEnCache = lineaEnCache,
                                        ajustes = ajustes,
                                        colorTexto = colorTexto,
                                        familia = familiaLectura,
                                        anchoNumero = anchoNumero,
                                        desplazamientoH = desplazamientoH,
                                        fondoNumero = colores?.let { Color(it.fondo) } ?: esquema.background,
                                        limiteTextoPx = limiteTextoPx,
                                        alMedir = { ancho -> if (ancho > anchoTextoMaxPx) anchoTextoMaxPx = ancho },
                                        objetivo = objetivo?.takeIf { it.linea == indice + 1L },
                                        alUbicar = { inicio, fin ->
                                            val o = objetivo
                                            if (o != null && objetivoHorizontal === o) {
                                                objetivoHorizontal = null
                                                alcance.launch {
                                                    desplazamientoH.animateScrollTo(
                                                        desplazamientoParaCoincidencia(
                                                            inicioPx = inicio,
                                                            finPx = fin,
                                                            actualPx = desplazamientoH.value,
                                                            anchoVistaPx = anchoVista,
                                                            fijoPx = fijoSinAjustePx,
                                                            margenPx = margenDerechoPx,
                                                        ),
                                                    )
                                                }
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            state = estadoLista,
                            modifier = Modifier.fillMaxSize().then(fondoLectura).testTag("lista_lineas"),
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
                                    familia = familiaLectura,
                                    anchoNumero = anchoNumero,
                                )
                            }
                        }
                    }
                }
            }
        }

        sobreBarraInferior?.invoke()

        AnimatedVisibility(visible = visibles, enter = animEntrada, exit = animSalida) {
            Column(modifier = Modifier.fillMaxWidth().background(esquema.surface)) {
                Separador()
                // K-ola5 (b): la franja de estado solo se ve mientras se indexa; el total va en Información.
                if (textoActivo && estado.mostrandoLineas && !estado.indexadoCompleto) LineaEstado(estado = estado)
                barraInferior?.invoke()
            }
        }
        Spacer(modifier = Modifier.navigationBarsPadding())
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
    Column(modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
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
                modifier = Modifier.weight(1f).testTag("campo_ir_a_linea"),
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
 * Estado del índice dentro de la barra inferior (textoSec 13 sp) y, mientras se indexa, una línea de
 * progreso de 2 dp en acento. Mismos textos de antes.
 */
@Composable
private fun LineaEstado(estado: EstadoVisor) {
    val esquema = MaterialTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth()) {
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
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
    }
}

/**
 * Panel "Información" (K-15, K-ola5): nombre, tamaño y tipo; con información detallada, también los
 * datos técnicos (MIME, codificación, saltos de línea y líneas).
 */
@Composable
private fun PanelInformacion(datos: DatosInformacion, detallado: Boolean, onCerrar: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCerrar,
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        title = { Text("Información") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()).testTag("panel_informacion")) {
                for ((etiqueta, valor) in camposInformacion(datos, detallado)) CampoInformacion(etiqueta, valor)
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

private const val CALCULANDO = "Calculando…"

/** Información del visor de texto (K-15): lee [estado] en vivo, así "Líneas" crece mientras indexa. */
private fun datosInformacionTexto(
    estado: EstadoVisor,
    nombre: String?,
    formato: FormatoDocumento?,
    esCodigo: Boolean,
): DatosInformacion {
    val info = estado.informacion
    val tipo = nombreTipo(formato) + if (esCodigo) " · código" else ""
    return DatosInformacion(
        basicos = listOf(
            "Nombre" to (info?.let { it.nombre ?: nombre ?: "desconocido" } ?: CALCULANDO),
            "Tamaño" to (info?.let { textoTamano(it.tamano) } ?: CALCULANDO),
            "Tipo" to tipo,
            // K-ola5 (b): el total de líneas ya no está en la barra inferior; va entre los datos básicos.
            "Líneas" to textoLineas(estado),
        ),
        tecnicos = listOf(
            "Tipo MIME (proveedor)" to (info?.let { it.mime ?: "no informado" } ?: CALCULANDO),
            "Tipo detectado" to (info?.let { textoDeteccion(it.analisis) } ?: CALCULANDO),
            "Saltos en la muestra analizada" to (info?.let { textoSaltos(it.analisis) } ?: CALCULANDO),
        ),
    )
}

/** Información de un documento con formato o un PDF: lo que informa el proveedor del archivo. */
private fun datosInformacionDocumento(
    meta: MetadatosArchivo?,
    nombre: String?,
    formato: FormatoDocumento?,
    ruta: RutaVista,
): DatosInformacion = DatosInformacion(
    basicos = listOf(
        "Nombre" to (meta?.nombre ?: nombre ?: "desconocido"),
        "Tamaño" to (meta?.let { textoTamano(it.tamanoProveedor) } ?: CALCULANDO),
        "Tipo" to nombreTipo(formato),
    ),
    tecnicos = listOf(
        "Tipo MIME (proveedor)" to (meta?.let { it.mime ?: "no informado" } ?: CALCULANDO),
        "Formato detectado" to (formato?.name ?: "no reconocido"),
        "Vista" to when (ruta) {
            RutaVista.BLOQUES -> "Con formato (vista de bloques)"
            RutaVista.PDF -> "Visor de PDF"
            else -> "Otra"
        },
    ),
)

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
    // DESVIACIÓN D1 (K-15): sin lectura por ventanas no hay índice.
    e.sinLecturaPorVentanas -> "no disponible (origen sin lectura por ventanas)"
    e.indexadoCompleto -> formatearNumero(e.totalLineas ?: e.lineasConocidas)
    else -> "al menos ${formatearNumero(e.lineasConocidas)} (indexando…)"
}

/** Negrita de la lectura biónica (K-18). */
private val ESTILO_NEGRITA = SpanStyle(fontWeight = FontWeight.Bold)

/**
 * Texto de una fila (K-18). Sin biónica es el mismo texto de siempre (con el aviso de línea truncada).
 * Con biónica agrega negrita a los rangos de [rangosNegrita] calculados solo sobre los primeros
 * [MAX_CARACTERES_BIONICA] caracteres de la línea. El aviso de truncado nunca se resalta y el texto no
 * se modifica: solo se agregan estilos.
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

/**
 * Una fila: pide su línea a la caché (fuera del hilo principal); mientras llega, queda vacía.
 * K-ola5: con [anchoNumero] muestra el número de línea a la izquierda (monoespaciada, color secundario,
 * ancho fijo). El número no se lee con TalkBack: solo es una guía visual.
 */
@Composable
private fun FilaLinea(
    idSesion: Int,
    numero: Long,
    obtenerLinea: (Int, Long) -> Linea?,
    lineaEnCache: (Int, Long) -> Linea?,
    ajustes: AjustesLectura,
    colorTexto: Color,
    familia: FontFamily,
    anchoNumero: Dp? = null,
    // K-ola5 (a): con [desplazamientoH], la línea no se parte y el número queda fijo a la izquierda.
    desplazamientoH: ScrollState? = null,
    fondoNumero: Color = Color.Unspecified,
    // R2: recibe el ancho real del texto (px); R7: más allá de [limiteTextoPx] la fila se marca cortada.
    limiteTextoPx: Int = Int.MAX_VALUE,
    alMedir: (Int) -> Unit = {},
    // R6: si esta fila es la del resultado de búsqueda, informa dónde está la coincidencia (px).
    objetivo: ObjetivoHorizontal? = null,
    alUbicar: (Float, Float) -> Unit = { _, _ -> },
) {
    // K-18: las claves son solo (idSesion, numero); los ajustes NO van aquí para que cambiar la
    // presentación no vuelva a pedir la línea al archivo.
    val linea by produceState<Linea?>(lineaEnCache(idSesion, numero), idSesion, numero) {
        if (value == null) {
            value = withContext(Dispatchers.IO) { obtenerLinea(idSesion, numero) }
        }
    }
    val actual = linea
    val texto = remember(actual, ajustes.lecturaBionica) { textoDeFila(actual, ajustes.lecturaBionica) }
    val tamano = ajustes.tamanoFuente.sp
    val alto = (ajustes.tamanoFuente * ajustes.interlineado).sp
    if (anchoNumero != null && desplazamientoH != null) {
        var anchoReal by remember(texto) { mutableIntStateOf(0) }
        val cortada = anchoReal > limiteTextoPx
        // R3: alto intrínseco para que el fondo del número cubra toda la fila.
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            Box(
                modifier = Modifier
                    .zIndex(1f)
                    .offset { IntOffset(desplazamientoH.value, 0) }
                    .fillMaxHeight()
                    .background(fondoNumero)
                    .padding(start = 16.dp, end = 12.dp),
            ) {
                Text(
                    text = numero.toString(),
                    modifier = Modifier
                        .width(anchoNumero)
                        .clearAndSetSemantics { testTag = "numero_linea" },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = tamano,
                    lineHeight = alto,
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                )
            }
            val limiteDp = with(LocalDensity.current) { limiteTextoPx.coerceAtMost(ANCHO_MAXIMO_SIN_AJUSTE_PX).toDp() }
            Text(
                text = texto,
                modifier = Modifier.widthIn(max = limiteDp).testTag("texto_sin_ajuste"),
                color = colorTexto,
                fontSize = tamano,
                lineHeight = alto,
                fontFamily = familia,
                softWrap = false,
                onTextLayout = { r ->
                    // Ancho real de la línea completa (sin ajuste el párrafo se mide sin límite): cuenta el
                    // espaciado entre letras, los caracteres anchos (CJK, emoji) y las tabulaciones.
                    val real = ceil(r.multiParagraph.maxIntrinsicWidth).toInt()
                    if (real != anchoReal) anchoReal = real
                    alMedir(real)
                    val o = objetivo
                    if (o != null) {
                        val columna = columnaDeCoincidencia(texto.text, o.consulta, o.ignorarMayusculas)
                        if (columna != null) {
                            val fin = (columna + o.consulta.length).coerceAtMost(texto.length)
                            alUbicar(
                                r.multiParagraph.getHorizontalPosition(columna, true),
                                r.multiParagraph.getHorizontalPosition(fin, true),
                            )
                        }
                    }
                },
            )
            if (cortada) {
                Text(
                    text = MARCA_LINEA_CORTADA,
                    modifier = Modifier.testTag("marca_linea_cortada"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = tamano,
                    lineHeight = alto,
                    fontFamily = familia,
                    softWrap = false,
                    maxLines = 1,
                )
            }
        }
        return
    }
    if (anchoNumero == null) {
        Text(
            text = texto,
            modifier = Modifier.fillMaxWidth(),
            color = colorTexto,
            fontSize = tamano,
            lineHeight = alto,
            fontFamily = familia,
        )
    } else {
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = numero.toString(),
                modifier = Modifier
                    .width(anchoNumero)
                    // Sin texto accesible; solo la etiqueta de prueba.
                    .clearAndSetSemantics { testTag = "numero_linea" },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = tamano,
                lineHeight = alto,
                fontFamily = FontFamily.Monospace,
                textAlign = TextAlign.End,
                maxLines = 1,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = texto,
                modifier = Modifier.weight(1f),
                color = colorTexto,
                fontSize = tamano,
                lineHeight = alto,
                fontFamily = familia,
            )
        }
    }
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
            nombreArchivo = "ejemplo.txt",
        )
    }
}

/** K-ola5 (R6): resultado de búsqueda que la fila [linea] debe ubicar en horizontal (código sin ajuste). */
private data class ObjetivoHorizontal(
    val linea: Long,
    val offset: Long,
    val consulta: String,
    val ignorarMayusculas: Boolean,
)

/**
 * K-ola6: Buscar propio de una vista que no usa la búsqueda de texto ni la de bloques. [habilitado] false deja
 * el botón visible pero deshabilitado (vista Página de un HTML); [alBuscar] lo maneja la vista (filtro del
 * explorador ZIP).
 */
data class BuscarPropio(val habilitado: Boolean, val alBuscar: () -> Unit)

/** K-ola6: mensaje cuando el destino elegido es el ZIP del que salió el archivo mostrado. */
private const val MENSAJE_ZIP_ORIGINAL = "No se puede sobrescribir el ZIP original"

/** K-ola6 (H2): copia [url] al portapapeles del sistema. */
private fun copiarAlPortapapeles(contexto: Context, url: String) {
    val gestor = contexto.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    gestor.setPrimaryClip(ClipData.newPlainText("Enlace", url))
}

/**
 * K-ola6 (H2): abre [url] fuera de la app, solo después del diálogo. http y https con ACTION_VIEW y
 * CATEGORY_BROWSABLE; mailto con ACTION_SENDTO. Nunca usa Intent.parseUri. Devuelve el motivo para el
 * Snackbar si no se pudo abrir, o null si se abrió.
 */
private fun abrirEnlaceFuera(contexto: Context, url: String): String? {
    val destino = Uri.parse(url)
    val intent = when (accionEnlace(url)) {
        AccionEnlace.NAVEGADOR -> Intent(Intent.ACTION_VIEW, destino).addCategory(Intent.CATEGORY_BROWSABLE)
        AccionEnlace.CORREO -> Intent(Intent.ACTION_SENDTO, destino)
        AccionEnlace.NO_PERMITIDO -> return "Este tipo de enlace no se abre desde la aplicación."
    }
    return try {
        contexto.startActivity(intent)
        null
    } catch (e: ActivityNotFoundException) {
        MENSAJE_SIN_APP_ENLACE
    } catch (e: SecurityException) {
        MENSAJE_SIN_APP_ENLACE
    }
}

/** K-ola6 (Z2): "Extrayendo…" con Cancelar (el resultado de la extracción cancelada se descarta). */
@Composable
private fun DialogoExtrayendo(nombre: String, alCancelar: () -> Unit) {
    AlertDialog(
        onDismissRequest = alCancelar,
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        title = { Text("Extrayendo…") },
        text = {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.testTag("dialogo_extrayendo")) {
                CircularProgressIndicator()
                Spacer(Modifier.width(16.dp))
                Text(nombre)
            }
        },
        confirmButton = { TextButton(onClick = alCancelar, shape = FormaControl) { Text("Cancelar") } },
    )
}

/**
 * K-ola6 (H1): contenido de la vista Página: aviso compacto con sus conteos y "(i)", y la página en el WebView
 * aislado de K-50. Mientras se prepara, un indicador.
 */
@Composable
private fun ContenidoPaginaHtml(
    estado: EstadoPaginaHtml,
    tamanoLetraSp: Float,
    alTocarEnlace: (String) -> Unit,
    alFallar: () -> Unit,
    // K-ola6 (ronda 2, P5): en horizontal el aviso va junto al selector, en la misma fila.
    mostrarAviso: Boolean = true,
) {
    Column(Modifier.fillMaxSize().testTag("contenido_pagina_html")) {
        when (estado) {
            is EstadoPaginaHtml.Lista -> {
                if (mostrarAviso) AvisoVistaPagina(textoAvisosPagina(estado.avisos))
                VistaPaginaHtml(
                    html = estado.html,
                    tamanoLetraSp = tamanoLetraSp,
                    alTocarEnlace = alTocarEnlace,
                    alFallar = alFallar,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }
            else -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.semantics { contentDescription = "Preparando la vista de página" })
            }
        }
    }
}

/** K-ola5 (R2): margen a la derecha del texto más ancho en el código sin ajuste. */
private val MARGEN_DERECHO_SIN_AJUSTE = 16.dp
