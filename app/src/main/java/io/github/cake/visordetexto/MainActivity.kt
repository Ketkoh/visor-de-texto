package io.github.cake.visordetexto

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import io.github.cake.visordetexto.core.Codificacion
import io.github.cake.visordetexto.core.DatosIntentEntrada
import io.github.cake.visordetexto.core.Linea
import io.github.cake.visordetexto.core.TipoArchivo
import io.github.cake.visordetexto.core.extraerUriDesdeIntent
import io.github.cake.visordetexto.core.formatearTamano
import io.github.cake.visordetexto.ui.theme.VisorDeTextoTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SUFIJO_TRUNCADA = "… [línea truncada]"

class MainActivity : ComponentActivity() {
    private lateinit var visor: VisorViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        visor = ViewModelProvider(this)[VisorViewModel::class.java]
        // Tras una rotación savedInstanceState != null: el ViewModel ya tiene el archivo abierto.
        if (savedInstanceState == null) {
            procesarIntentExterno(intent)
        }
        enableEdgeToEdge()
        setContent {
            VisorDeTextoTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    VisorApp(visor = visor, modifier = Modifier.padding(innerPadding))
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
private fun VisorApp(visor: VisorViewModel, modifier: Modifier = Modifier) {
    val estado by visor.estado.collectAsState()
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
    modifier: Modifier = Modifier,
) {
    var campo by rememberSaveable { mutableStateOf("") }
    var mensaje by rememberSaveable { mutableStateOf<String?>(null) }
    var sesionVista by rememberSaveable { mutableIntStateOf(0) }
    // K-15: guardado con rememberSaveable para que el panel siga abierto al rotar la pantalla.
    var mostrarInformacion by rememberSaveable { mutableStateOf(false) }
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

    Column(modifier = modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = onAbrir) { Text("Abrir archivo") }
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedButton(
                onClick = { mostrarInformacion = true },
                enabled = hayArchivo,
            ) { Text("Información") }
        }

        if (estado.mostrandoLineas) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = campo,
                    onValueChange = { nuevo -> campo = nuevo.filter { c -> c in '0'..'9' }.take(19) },
                    label = { Text("Ir a línea") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Go,
                    ),
                    keyboardActions = KeyboardActions(onGo = { irALinea() }),
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(onClick = irALinea) { Text("Ir") }
            }
            mensaje?.let { Text(text = it, modifier = Modifier.padding(top = 4.dp)) }
            Spacer(modifier = Modifier.height(8.dp))
            if (estado.indexadoCompleto) {
                Text("Total: ${formatearNumero(estado.totalLineas ?: estado.lineasConocidas)} líneas")
            } else {
                LinearProgressIndicator(
                    progress = { estado.progreso },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Indexando… ${formatearNumero(estado.lineasConocidas)} líneas encontradas")
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                estado.error -> Text("No se pudo abrir el archivo")
                estado.cargando -> CircularProgressIndicator()
                estado.sinLecturaPorVentanas -> {
                    val texto = estado.textoInicio.orEmpty()
                    if (texto.isEmpty()) {
                        Text("Archivo vacío")
                    } else {
                        Column {
                            Text("Este origen no admite lectura por ventanas: se muestran solo los primeros 8 KiB.")
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = texto,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .verticalScroll(desplazamientoTexto),
                            )
                        }
                    }
                }
                estado.vacio -> Text("Archivo vacío")
                estado.mostrandoLineas -> {
                    val cantidad = estado.lineasConocidas.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                    LazyColumn(state = estadoLista, modifier = Modifier.fillMaxSize()) {
                        items(count = cantidad) { indice ->
                            FilaLinea(
                                idSesion = estado.sesionId,
                                numero = indice + 1L,
                                obtenerLinea = obtenerLinea,
                                lineaEnCache = lineaEnCache,
                            )
                        }
                    }
                }
            }
        }
    }

    if (mostrarInformacion && hayArchivo) {
        PanelInformacion(estado = estado, onCerrar = { mostrarInformacion = false })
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
        confirmButton = { TextButton(onClick = onCerrar) { Text("Cerrar") } },
    )
}

@Composable
private fun CampoInformacion(etiqueta: String, valor: String) {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Text(text = etiqueta, style = MaterialTheme.typography.labelLarge)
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

/** Una fila: pide su línea a la caché (fuera del hilo principal); mientras llega, queda vacía. */
@Composable
private fun FilaLinea(
    idSesion: Int,
    numero: Long,
    obtenerLinea: (Int, Long) -> Linea?,
    lineaEnCache: (Int, Long) -> Linea?,
) {
    // Valor inicial: la línea si ya está en caché (consulta sin leer del archivo). Solo si no está
    // se pide en segundo plano y la fila queda vacía mientras llega.
    val linea by produceState<Linea?>(lineaEnCache(idSesion, numero), idSesion, numero) {
        if (value == null) {
            value = withContext(Dispatchers.IO) { obtenerLinea(idSesion, numero) }
        }
    }
    val actual = linea
    val texto = when {
        actual == null -> ""
        actual.truncada -> actual.texto + SUFIJO_TRUNCADA
        else -> actual.texto
    }
    // " " en vez de "": una fila vacía conserva la altura de una línea.
    Text(text = texto.ifEmpty { " " }, modifier = Modifier.fillMaxWidth())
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