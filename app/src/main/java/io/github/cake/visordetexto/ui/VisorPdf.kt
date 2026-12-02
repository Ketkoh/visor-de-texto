package io.github.cake.visordetexto.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.cake.visordetexto.EstadoPdf
import io.github.cake.visordetexto.VisorPdfViewModel
import io.github.cake.visordetexto.core.pdf.ErrorPdf
import kotlinx.coroutines.CancellationException

/** Texto en español para cada error de PDF. Sin promesas de seguridad. */
fun mensajeErrorPdf(error: ErrorPdf): String = when (error) {
    ErrorPdf.CIFRADO -> "Este PDF está protegido con contraseña y no se puede abrir"
    ErrorPdf.DANADO -> "No se pudo leer este PDF. El archivo puede estar dañado"
    ErrorPdf.NO_BUSCABLE -> "No se puede abrir este PDF desde su ubicación actual"
}

/** Visor de PDF página por página (K-13): las páginas se dibujan a demanda al ancho de la pantalla. */
@Composable
fun VisorPdf(viewModel: VisorPdfViewModel, modifier: Modifier = Modifier) {
    val estado by viewModel.estado.collectAsState()
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when (val e = estado) {
            EstadoPdf.Cargando -> CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.semantics { contentDescription = "Cargando PDF" },
            )
            is EstadoPdf.Error -> Text(
                text = mensajeErrorPdf(e.error),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(24.dp),
            )
            is EstadoPdf.Listo -> ListaPaginas(viewModel, e.paginas)
        }
    }
}

@Composable
private fun ListaPaginas(viewModel: VisorPdfViewModel, total: Int) {
    val listState = rememberLazyListState()
    val actual by remember { derivedStateOf { listState.firstVisibleItemIndex + 1 } }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val anchoPx = with(LocalDensity.current) { maxWidth.roundToPx() }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 8.dp),
        ) {
            items(count = total) { indice ->
                PaginaPdf(viewModel, indice, total, anchoPx)
            }
        }
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp),
        ) {
            Text(
                text = "Página ${actual.coerceAtMost(total)} de $total",
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun PaginaPdf(viewModel: VisorPdfViewModel, indice: Int, total: Int, anchoPx: Int) {
    var bitmap by remember(indice, anchoPx) { mutableStateOf<Bitmap?>(null) }
    var fallo by remember(indice, anchoPx) { mutableStateOf(false) }
    LaunchedEffect(indice, anchoPx) {
        try {
            bitmap = viewModel.pagina(indice, anchoPx)
            fallo = bitmap == null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            fallo = true
        }
    }
    val descripcion = "Página ${indice + 1} de $total"
    val b = bitmap
    if (fallo) {
        Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.707f)
                .semantics { contentDescription = "No se pudo mostrar la página ${indice + 1} de $total" },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text("No se pudo mostrar esta página", textAlign = TextAlign.Center)
            }
        }
    } else if (b == null || b.isRecycled) {
        // Marcador con proporción aproximada (A4) hasta que la página esté dibujada.
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.707f)
                .semantics { contentDescription = descripcion },
        ) {}
    } else {
        Image(
            bitmap = b.asImageBitmap(),
            contentDescription = descripcion,
            contentScale = ContentScale.FillWidth,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
