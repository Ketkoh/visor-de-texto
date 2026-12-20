package io.github.cake.visordetexto.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import kotlinx.coroutines.launch

/*
 * K-ola5: hoja "Herramientas". Muestra SIEMPRE la lista completa de [estadoHerramientas] (menos "Leer
 * en voz alta", que está en la barra inferior). Lo que no aplica se ve opaco y, al tocarlo, explica el motivo.
 */

/** Opacidad de una herramienta no disponible (38 %, la de los controles deshabilitados de Material). */
const val ALFA_NO_DISPONIBLE = 0.38f


/**
 * Contenido de la hoja, separado de [HojaHerramientas] para probarlo sin la hoja modal.
 *
 * @param estados estado de cada herramienta (normalmente [estadoHerramientas]).
 * @param alElegir se llama solo con herramientas disponibles.
 */
@Composable
fun ContenidoHerramientas(
    estados: List<EstadoHerramienta>,
    alElegir: (Herramienta) -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbar = remember { SnackbarHostState() }
    val alcance = rememberCoroutineScope()
    var ayuda by rememberSaveable { mutableStateOf<TemaAyuda?>(null) }
    Column(modifier = modifier.fillMaxWidth().testTag("hoja_herramientas")) {
        Column(modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            Text(
                "Herramientas",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            for (e in herramientasDeHoja(estados)) {
                FilaHerramienta(
                    estado = e,
                    alPulsar = {
                        if (e.disponible) {
                            alElegir(e.herramienta)
                        } else {
                            alcance.launch {
                                snackbar.currentSnackbarData?.dismiss()
                                snackbar.showSnackbar(e.motivo ?: "No disponible para este archivo.")
                            }
                        }
                    },
                    alAyuda = temaAyudaDe(e.herramienta)?.let { tema -> { ayuda = tema } },
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
        SnackbarHost(hostState = snackbar)
    }
    ayuda?.let { tema -> DialogoAyuda(TextosAyuda.de(tema)) { ayuda = null } }
}

/**
 * Fila de una herramienta. Siempre se puede tocar: si no está disponible se ve al 38 % y anuncia
 * "<etiqueta>, no disponible" con el motivo como estado.
 */
@Composable
private fun FilaHerramienta(estado: EstadoHerramienta, alPulsar: () -> Unit, alAyuda: (() -> Unit)?) {
    val h = estado.herramienta
    Row(
        modifier = Modifier.fillMaxWidth().padding(end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClick = alPulsar)
                .semantics {
                    contentDescription = descripcionHerramienta(estado)
                    val motivo = estado.motivo
                    if (!estado.disponible && motivo != null) stateDescription = motivo
                }
                .testTag("herramienta_" + h.name.lowercase())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            // K-52: glifo de la herramienta en un círculo suave, a la izquierda del nombre.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = if (estado.disponible) Modifier else Modifier.alpha(ALFA_NO_DISPONIBLE),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Glifo(glifoHerramienta(h), MaterialTheme.colorScheme.primary, tamano = 22.dp)
                }
                Spacer(modifier = Modifier.width(16.dp))
                Text(
                    h.etiqueta,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        if (alAyuda != null) BotonAyuda(etiqueta = h.etiqueta, alPulsar = alAyuda)
    }
}

/** Hoja modal "Herramientas" (ModalBottomSheet) con [ContenidoHerramientas]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HojaHerramientas(
    estados: List<EstadoHerramienta>,
    alElegir: (Herramienta) -> Unit,
    alCerrar: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = alCerrar,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
    ) {
        ContenidoHerramientas(estados, alElegir, Modifier.navigationBarsPadding())
    }
}

/** Opciones de "Convertir": crea un archivo nuevo en el formato elegido (sin PDF, que tiene su propia fila). */
@Composable
fun DialogoConvertir(opciones: List<FormatoDocumento>, alElegir: (FormatoDocumento) -> Unit, alCancelar: () -> Unit) {
    AlertDialog(
        onDismissRequest = alCancelar,
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        icon = {
            Box(
                modifier = Modifier.size(48.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Glifo(::dibujarConvertir, MaterialTheme.colorScheme.primary) }
        },
        title = { Text("Convertir") },
        text = {
            Column {
                Text(TextosAyuda.CONVERTIR.corto, style = MaterialTheme.typography.bodyMedium)
                for (f in opciones) {
                    TextButton(
                        onClick = { alElegir(f) },
                        modifier = Modifier.fillMaxWidth().testTag("convertir_" + f.name.lowercase()),
                    ) { Text(etiquetaGuardar(f), modifier = Modifier.fillMaxWidth()) }
                }
            }
        },
        confirmButton = { TextButton(onClick = alCancelar) { Text("Cancelar") } },
    )
}
