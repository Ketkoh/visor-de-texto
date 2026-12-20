package io.github.cake.visordetexto.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import io.github.cake.visordetexto.core.documento.muestreoParaImagen
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.cake.visordetexto.EstadoDocumento
import io.github.cake.visordetexto.VisorPdfViewModel
import io.github.cake.visordetexto.core.AjustesLectura
import io.github.cake.visordetexto.core.documento.Aviso
import io.github.cake.visordetexto.core.documento.Bloque
import io.github.cake.visordetexto.core.documento.BloqueCodigo
import io.github.cake.visordetexto.core.documento.Celda
import io.github.cake.visordetexto.core.documento.Documento
import io.github.cake.visordetexto.core.documento.FilaPreparada
import io.github.cake.visordetexto.core.documento.MAX_COLUMNAS_TABLA
import io.github.cake.visordetexto.core.documento.prepararFilas
import io.github.cake.visordetexto.core.documento.textoColumnasRecortadas
import io.github.cake.visordetexto.core.documento.trocearCodigo
import io.github.cake.visordetexto.core.documento.Encabezado
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.Imagen
import io.github.cake.visordetexto.core.documento.Lista
import io.github.cake.visordetexto.core.documento.Parrafo
import io.github.cake.visordetexto.core.documento.Separador
import io.github.cake.visordetexto.core.documento.Tabla
import io.github.cake.visordetexto.core.documento.Tramo
import io.github.cake.visordetexto.core.pdf.AVISO_FIDELIDAD_PDF
import io.github.cake.visordetexto.ui.theme.familiaDe

/** Tamaño y color con que se dibuja el texto; sale de los ajustes de lectura (K-18). */
private class EstiloLectura(val tamano: Float, val interlineado: Float, val color: Color, val familia: FontFamily)

private val ANCHO_CELDA = 160.dp
private const val MAX_AVISOS_VISIBLES = 50

/** Texto con estilo de una lista de tramos. Los enlaces se subrayan pero NO se pueden pulsar. */
private fun anotado(tramos: List<Tramo>, fondoCodigo: Color): AnnotatedString = buildAnnotatedString {
    for (t in tramos) {
        val estilo = SpanStyle(
            fontWeight = if (t.negrita) FontWeight.Bold else null,
            fontStyle = if (t.cursiva) FontStyle.Italic else null,
            fontFamily = if (t.monoespaciado) FontFamily.Monospace else null,
            background = if (t.monoespaciado) fondoCodigo else Color.Unspecified,
            textDecoration = if (t.enlace != null) TextDecoration.Underline else null,
        )
        withStyle(estilo) { append(t.texto) }
    }
}

private fun factorEncabezado(nivel: Int): Float = when (nivel) {
    1 -> 1.75f
    2 -> 1.5f
    3 -> 1.3f
    4 -> 1.15f
    5 -> 1.05f
    else -> 1.0f
}

/**
 * Vista de bloques de un [Documento] (K-44): una fila por bloque. Respeta el tamaño de fuente y el
 * interlineado de [ajustes] y su fuente (K-47; el código sigue en monoespaciada). [colorTexto] y [colorFondo] se usan en alto contraste; con
 * `Color.Unspecified` se usan los del tema.
 */
@Composable
fun VistaBloques(
    documento: Documento,
    ajustes: AjustesLectura,
    modifier: Modifier = Modifier,
    colorTexto: Color = Color.Unspecified,
    colorFondo: Color = Color.Unspecified,
    filas: List<FilaPreparada>? = null,
    // K-ola5: estado elevado para buscar, guardar y restaurar la posición de lectura.
    estadoLista: LazyListState = rememberLazyListState(),
) {
    val filasVista = filas ?: remember(documento) { prepararFilas(documento) }
    val desplazamientos = remember(filasVista) { HashMap<Int, ScrollState>() }
    val color = if (colorTexto == Color.Unspecified) MaterialTheme.colorScheme.onBackground else colorTexto
    val estilo = EstiloLectura(ajustes.tamanoFuente.toFloat(), ajustes.interlineado, color, familiaDe(ajustes.fuente))
    val fondo = if (colorFondo == Color.Unspecified) Modifier else Modifier.background(colorFondo)
    LazyColumn(
        state = estadoLista,
        modifier = modifier.fillMaxSize().then(fondo).testTag("vista_bloques"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    ) {
        items(filasVista.size) { i ->
            Box(modifier = Modifier.padding(vertical = 4.dp)) {
                when (val f = filasVista[i]) {
                    is FilaPreparada.DeBloque -> BloqueVista(f.bloque, estilo, 0)
                    is FilaPreparada.DeTabla ->
                        FilaTablaVista(f.celdas, f.columnas, f.encabezado, desplazamientos.getOrPut(f.grupo) { ScrollState(0) }, estilo)
                    is FilaPreparada.DeCodigo ->
                        CodigoVista(f.texto, desplazamientos.getOrPut(f.grupo) { ScrollState(0) }, estilo)
                    is FilaPreparada.AvisoColumnas -> TextoEstilado(AnnotatedString(f.texto), estilo)
                }
            }
        }
    }
}

@Composable
private fun TextoEstilado(
    texto: AnnotatedString,
    e: EstiloLectura,
    modifier: Modifier = Modifier,
    factor: Float = 1f,
    negrita: Boolean = false,
    monoespaciado: Boolean = false,
    ajustarLinea: Boolean = true,
) {
    val tamano = e.tamano * factor
    Text(
        text = texto,
        modifier = modifier,
        color = e.color,
        fontSize = tamano.sp,
        lineHeight = (tamano * e.interlineado).sp,
        fontWeight = if (negrita) FontWeight.Bold else null,
        fontFamily = if (monoespaciado) FontFamily.Monospace else e.familia,
        softWrap = ajustarLinea,
    )
}

@Composable
private fun BloqueVista(bloque: Bloque, e: EstiloLectura, nivelLista: Int) {
    val fondoCodigo = MaterialTheme.colorScheme.surfaceVariant
    when (bloque) {
        is Encabezado -> TextoEstilado(
            texto = anotado(bloque.tramos, fondoCodigo),
            e = e,
            modifier = Modifier.semantics { heading() },
            factor = factorEncabezado(bloque.nivel),
            negrita = true,
        )
        is Parrafo -> TextoEstilado(anotado(bloque.tramos, fondoCodigo), e)
        is Lista -> Column {
            bloque.elementos.forEachIndexed { i, elemento ->
                Row {
                    val marca = if (bloque.ordenada) "${i + 1}." else if (nivelLista % 2 == 0) "•" else "◦"
                    TextoEstilado(AnnotatedString(marca), e, Modifier.widthIn(min = 28.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        for (hijo in elemento.bloques) BloqueVista(hijo, e, nivelLista + 1)
                    }
                }
            }
        }
        // Dentro de una lista se dibujan completos; en el nivel superior los reparte aplanar().
        is Tabla -> {
            val total = bloque.filas.maxOfOrNull { it.size } ?: 0
            val columnas = minOf(total, MAX_COLUMNAS_TABLA)
            val scroll = rememberScrollState()
            Column {
                if (total > MAX_COLUMNAS_TABLA) TextoEstilado(AnnotatedString(textoColumnasRecortadas(total)), e)
                bloque.filas.forEachIndexed { i, f ->
                    FilaTablaVista(if (f.size > columnas) f.subList(0, columnas) else f, columnas, bloque.primeraFilaEsEncabezado && i == 0, scroll, e)
                }
            }
        }
        is BloqueCodigo -> {
            val scroll = rememberScrollState()
            Column { for (t in remember(bloque) { trocearCodigo(bloque.texto) }) CodigoVista(t, scroll, e) }
        }
        is Imagen -> ImagenVista(bloque, e)
        Separador -> HorizontalDivider()
    }
}

private fun marcadorImagen(bloque: Imagen): String =
    if (bloque.textoAlternativo.isNullOrBlank()) "[Imagen]" else "[Imagen: ${bloque.textoAlternativo}]"

/** Resultado de decodificar una imagen incrustada (K-54). */
private sealed interface EstadoImagen {
    data object Cargando : EstadoImagen
    data object Fallo : EstadoImagen
    class Listo(val bitmap: ImageBitmap) : EstadoImagen
}

/** Lado mayor máximo, en píxeles, del bitmap decodificado. */
private const val LADO_MAXIMO_DECODIFICADO = 2048

/**
 * Caché pequeña de bitmaps para no decodificar de nuevo al volver a una imagen en el scroll.
 * La clave es el id numérico de [DatosImagen]: no referencia los bytes, así que la caché solo retiene
 * bitmaps (acotados por capacidad) y nunca los bytes de documentos ya cerrados.
 * Capacidad: el menor entre 32 MiB y 1/8 de la memoria máxima de la app.
 */
private val cacheImagenes = object : LruCache<Long, Bitmap>(
    minOf(32L * 1024 * 1024, Runtime.getRuntime().maxMemory() / 8).toInt().coerceAtLeast(1),
) {
    override fun sizeOf(key: Long, value: Bitmap): Int = value.allocationByteCount.coerceAtLeast(1)
}

/** Como mucho dos decodificaciones a la vez, para no saturar memoria ni CPU al hacer scroll rápido. */
private val permisosDecodificacion = Semaphore(2)

/**
 * Decodifica [bytes] con inSampleSize (potencia de 2) para que el lado mayor quede en
 * [LADO_MAXIMO_DECODIFICADO] píxeles o menos. Devuelve `null` si no se puede decodificar.
 * Debe llamarse fuera del hilo principal.
 */
private fun decodificarImagen(bytes: ByteArray): Bitmap? {
    try {
        val medidas = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, medidas)
        val muestreo = muestreoParaImagen(medidas.outWidth, medidas.outHeight, LADO_MAXIMO_DECODIFICADO) ?: return null
        val opciones = BitmapFactory.Options().apply { inSampleSize = muestreo }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opciones)
    } catch (e: Exception) {
        return null
    } catch (e: OutOfMemoryError) {
        return null
    }
}

/**
 * Imagen incrustada de un DOCX. Si no hay datos, o no se puede decodificar, se muestra el marcador de texto.
 * La decodificación ocurre fuera del hilo principal y se guarda en una caché pequeña.
 */
@Composable
private fun ImagenVista(bloque: Imagen, e: EstiloLectura) {
    val datos = bloque.datos
    if (datos == null) {
        TextoEstilado(AnnotatedString(marcadorImagen(bloque)), e)
        return
    }
    val estado by produceState<EstadoImagen>(EstadoImagen.Cargando, datos) {
        val guardada = cacheImagenes.get(datos.id)
        value = if (guardada != null) {
            EstadoImagen.Listo(guardada.asImageBitmap())
        } else {
            val bitmap = withContext(Dispatchers.Default) {
                permisosDecodificacion.withPermit { decodificarImagen(datos.bytes) }
            }
            if (bitmap == null) {
                EstadoImagen.Fallo
            } else {
                cacheImagenes.put(datos.id, bitmap)
                EstadoImagen.Listo(bitmap.asImageBitmap())
            }
        }
    }
    when (val s = estado) {
        EstadoImagen.Fallo -> TextoEstilado(AnnotatedString(marcadorImagen(bloque)), e)
        else -> {
            // Sin agrandar más allá del tamaño original en dp; con el ancho del contenedor como tope.
            val anchoMaximo = with(LocalDensity.current) { datos.ancho.toDp() }
            val proporcion = datos.ancho.toFloat() / datos.alto.toFloat()
            val medidas = Modifier.widthIn(max = anchoMaximo).fillMaxWidth().aspectRatio(proporcion)
            if (s is EstadoImagen.Listo) {
                Image(
                    bitmap = s.bitmap,
                    contentDescription = bloque.textoAlternativo?.takeIf { it.isNotBlank() } ?: "Imagen sin descripción",
                    modifier = medidas.testTag("imagen_docx"),
                    contentScale = ContentScale.Fit,
                )
            } else {
                Box(modifier = medidas)
            }
        }
    }
}

@Composable
private fun FilaTablaVista(celdas: List<Celda>, columnas: Int, encabezado: Boolean, scroll: ScrollState, e: EstiloLectura) {
    val borde = MaterialTheme.colorScheme.outline
    val fondoCodigo = MaterialTheme.colorScheme.surfaceVariant
    Row(modifier = Modifier.horizontalScroll(scroll).height(IntrinsicSize.Min)) {
        for (c in 0 until columnas) {
            val celda = celdas.getOrNull(c)
            Box(
                modifier = Modifier
                    .width(ANCHO_CELDA)
                    .fillMaxHeight()
                    .then(if (encabezado) Modifier.background(fondoCodigo) else Modifier)
                    .border(1.dp, borde)
                    .padding(8.dp),
            ) {
                if (celda != null) TextoEstilado(anotado(celda.tramos, fondoCodigo), e, negrita = encabezado)
            }
        }
    }
}

@Composable
private fun CodigoVista(texto: String, scroll: ScrollState, e: EstiloLectura) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .horizontalScroll(scroll)
            .padding(horizontal = 8.dp),
    ) {
        TextoEstilado(AnnotatedString(texto), e, factor = 0.9f, monoespaciado = true, ajustarLinea = false)
    }
}

/**
 * Franja discreta de avisos del documento; al pulsarla se despliega la lista.
 * K-ola6: [titulo] permite otro encabezado (el explorador de ZIP usa "Observaciones del ZIP (N)").
 */
@Composable
fun FranjaAvisos(avisos: List<Aviso>, modifier: Modifier = Modifier, titulo: String? = null) {
    if (avisos.isEmpty()) return
    var abierta by rememberSaveable(avisos) { mutableStateOf(false) }
    val encabezado = titulo
        ?: "Se simplificó parte del contenido (${avisos.size} ${if (avisos.size == 1) "aviso" else "avisos"})"
    Column(modifier = modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant)) {
        Text(
            text = encabezado,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = if (abierta) "Ocultar la lista de avisos" else "Mostrar la lista de avisos") {
                    abierta = !abierta
                }
                .padding(horizontal = 16.dp, vertical = 8.dp),
        )
        if (abierta) {
            if (avisos.size > MAX_AVISOS_VISIBLES) {
                Text(
                    text = "y ${avisos.size - MAX_AVISOS_VISIBLES} más",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp),
                )
            }
            for (a in avisos.take(MAX_AVISOS_VISIBLES)) {
                Text(
                    text = "• ${a.detalle}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp),
                )
            }
        }
    }
}

/** Texto de cada opción del menú "Convertir". */
fun etiquetaGuardar(formato: FormatoDocumento): String = when (formato) {
    FormatoDocumento.TXT -> "Guardar como texto (.txt)"
    FormatoDocumento.MD -> "Guardar como Markdown (.md)"
    FormatoDocumento.PDF -> "Guardar como PDF (.pdf)"
    else -> "Guardar como ${formato.name}"
}

/** Diálogo previo a guardar un PDF, con el texto exacto de [AVISO_FIDELIDAD_PDF]. */
@Composable
fun DialogoAvisoPdf(alContinuar: () -> Unit, alCancelar: () -> Unit) {
    AlertDialog(
        onDismissRequest = alCancelar,
        title = { Text("Guardar como PDF") },
        text = { Text(AVISO_FIDELIDAD_PDF) },
        confirmButton = { TextButton(onClick = alContinuar) { Text("Continuar") } },
        dismissButton = { TextButton(onClick = alCancelar) { Text("Cancelar") } },
    )
}

/**
 * Contenido del área de lectura cuando el archivo NO va al visor de texto: cargando, error, PDF,
 * demasiado grande o documento con formato.
 */
@Composable
fun ContenidoDocumento(
    estado: EstadoDocumento,
    ajustes: AjustesLectura,
    visorPdf: VisorPdfViewModel,
    alAbrirComoTexto: (android.net.Uri) -> Unit,
    colorTexto: Color = Color.Unspecified,
    colorFondo: Color = Color.Unspecified,
    estadoBloques: LazyListState? = null,
) {
    when (estado) {
        EstadoDocumento.Texto -> Unit
        EstadoDocumento.Cargando -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(modifier = Modifier.semantics { contentDescription = "Cargando documento" })
        }
        EstadoDocumento.Pdf -> VisorPdf(visorPdf)
        is EstadoDocumento.DemasiadoGrande -> Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        ) {
            Text(
                text = "El archivo es demasiado grande para mostrarlo con formato",
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
            Button(onClick = { alAbrirComoTexto(estado.uri) }, modifier = Modifier.padding(top = 16.dp)) {
                Text("Abrir como texto")
            }
        }
        is EstadoDocumento.Error -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = estado.mensaje,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(24.dp),
            )
        }
        is EstadoDocumento.Listo -> Column(Modifier.fillMaxSize()) {
            FranjaAvisos(estado.documento.avisos)
            VistaBloques(
                documento = estado.documento,
                ajustes = ajustes,
                modifier = Modifier.weight(1f),
                colorTexto = colorTexto,
                colorFondo = colorFondo,
                filas = estado.filas,
                estadoLista = estadoBloques ?: rememberLazyListState(),
            )
        }
    }
}
