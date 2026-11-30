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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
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
import io.github.cake.visordetexto.android.PreferenciaTema
import io.github.cake.visordetexto.core.AjustesLectura
import io.github.cake.visordetexto.core.Codificacion
import io.github.cake.visordetexto.core.DatosIntentEntrada
import io.github.cake.visordetexto.core.Linea
import io.github.cake.visordetexto.core.MAX_CARACTERES_BIONICA
import io.github.cake.visordetexto.core.TipoArchivo
import io.github.cake.visordetexto.core.coloresAltoContraste
import io.github.cake.visordetexto.core.extraerUriDesdeIntent
import io.github.cake.visordetexto.core.formatearTamano
import io.github.cake.visordetexto.core.limiteBionica
import io.github.cake.visordetexto.core.rangosNegrita
import io.github.cake.visordetexto.ui.LogoGafas
import io.github.cake.visordetexto.ui.PanelAjustesLectura
import io.github.cake.visordetexto.ui.theme.ModoTema
import io.github.cake.visordetexto.ui.theme.VisorDeTextoTheme
import io.github.cake.visordetexto.ui.theme.esTemaOscuro
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SUFIJO_TRUNCADA = "… [línea truncada]"

/** K-35: esquinas de botones; ninguna esquina de la app supera 8 dp. */
private val FormaControl = RoundedCornerShape(4.dp)

/** K-35: altura de la barra superior. */
private val ALTO_BARRA_SUPERIOR = 56.dp

class MainActivity : ComponentActivity() {
    private lateinit var visor: VisorViewModel
    private lateinit var ajustesVm: AjustesViewModel
    private lateinit var preferenciaTema: PreferenciaTema

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        visor = ViewModelProvider(this)[VisorViewModel::class.java]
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
            var modoTema by remember { mutableStateOf(preferenciaTema.cargar()) }
            val oscuro = esTemaOscuro(modoTema)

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

            VisorDeTextoTheme(modo = modoTema) {
                // Los márgenes del sistema los resuelve PantallaVisor, para que las barras pinten bajo ellos.
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    contentWindowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
                ) { _ ->
                    VisorApp(
                        visor = visor,
                        ajustesVm = ajustesVm,
                        modoTema = modoTema,
                        onModoTemaCambio = { nuevo ->
                            modoTema = nuevo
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
        visor.abrirArchivo(uriResuelta)
    }
}

/** Conecta el ViewModel con la pantalla y con el selector de documentos del sistema. */
@Composable
private fun VisorApp(
    visor: VisorViewModel,
    ajustesVm: AjustesViewModel,
    modoTema: ModoTema,
    onModoTemaCambio: (ModoTema) -> Unit,
    modifier: Modifier = Modifier,
) {
    val estado by visor.estado.collectAsState()
    val ajustes by ajustesVm.ajustes.collectAsState()
    val selector = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        // Si se cancela el selector, uri es null y no pasa nada.
        if (uri != null) {
            visor.abrirArchivo(uri)
        }
    }
    PantallaVisor(
        estado = estado,
        onAbrir = { selector.launch(arrayOf("*/*")) },
        resolverSalto = visor::resolverSalto,
        obtenerLinea = visor::obtenerLinea,
        lineaEnCache = visor::lineaEnCache,
        prepararSalto = visor::prepararSalto,
        ajustes = ajustes,
        onAjustesCambio = ajustesVm::actualizar,
        modoTema = modoTema,
        onModoTemaCambio = onModoTemaCambio,
        modifier = modifier,
    )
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
    modoTema: ModoTema = ModoTema.SISTEMA,
    onModoTemaCambio: (ModoTema) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var campo by rememberSaveable { mutableStateOf("") }
    var mensaje by rememberSaveable { mutableStateOf<String?>(null) }
    var sesionVista by rememberSaveable { mutableIntStateOf(0) }
    // K-15: guardado con rememberSaveable para que el panel siga abierto al rotar la pantalla.
    var mostrarInformacion by rememberSaveable { mutableStateOf(false) }
    // K-18: igual que el panel de K-15, guardado con rememberSaveable para que siga abierto al rotar.
    var mostrarAjustes by rememberSaveable { mutableStateOf(false) }
    val estadoLista = rememberLazyListState()
    val desplazamientoTexto = rememberScrollState()
    val alcance = rememberCoroutineScope()
    var saltoEnCurso by remember { mutableStateOf<Job?>(null) }

    // Hay información que mostrar si se abrió (o se está abriendo) un archivo sin error.
    val hayArchivo = estado.sesionId > 0 &&
        !estado.error &&
        !estado.cargando

    // Al abrir un archivo distinto: volver al inicio y limpiar el mensaje. La comparación con
    // sesionVista (guardada) evita volver al inicio al rotar la pantalla.
    LaunchedEffect(estado.sesionId) {
        if (estado.sesionId != sesionVista) {
            sesionVista = estado.sesionId
            mensaje = null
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
    val temaOscuro = esTemaOscuro(modoTema)
    val colores = if (ajustes.altoContraste) coloresAltoContraste(temaOscuro) else null
    val colorTexto = if (colores != null) Color(colores.texto) else Color.Unspecified
    val fondoLectura = if (colores != null) Modifier.background(Color(colores.fondo)) else Modifier
    val tamanoSp = ajustes.tamanoFuente.sp
    val interlineadoSp = (ajustes.tamanoFuente * ajustes.interlineado).sp

    val irALinea: () -> Unit = {
        when (val r = resolverSalto(campo)) {
            is ResultadoSalto.Desplazar -> {
                mensaje = null
                val idSesion = estado.sesionId
                saltoEnCurso?.cancel()
                saltoEnCurso = alcance.launch {
                    // Primero se traen a la caché los bloques que rodean a la línea (máx. 3) y
                    // recién después se desplaza: así las filas que quedan a la vista ya tienen su
                    // texto real en el primer cuadro y la lista no cambia de alto bajo el destino.
                    withContext(Dispatchers.IO) { prepararSalto(idSesion, r.indice + 1L) }
                    estadoLista.scrollToItem(r.indice)
                }
            }
            is ResultadoSalto.Mensaje -> mensaje = r.texto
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
            onAbrir = onAbrir,
            onInformacion = { mostrarInformacion = true },
            onAjustes = { mostrarAjustes = true },
        )

        if (estado.mostrandoLineas) {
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
                .then(if (estado.mostrandoLineas) Modifier else Modifier.navigationBarsPadding()),
        ) {
            when {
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

        if (estado.mostrandoLineas) {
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
            modoTema = modoTema,
            onModoTema = onModoTemaCambio,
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
    onAbrir: () -> Unit,
    onInformacion: () -> Unit,
    onAjustes: () -> Unit,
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
    dibujo: DrawScope.(color: Color, trazo: Stroke, u: Float) -> Unit,
) {
    val base = MaterialTheme.colorScheme.onSurface
    val color = if (enabled) base else base.copy(alpha = 0.38f)
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.semantics { contentDescription = descripcion },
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