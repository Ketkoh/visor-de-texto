package io.github.cake.visordetexto.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.github.cake.visordetexto.R
import io.github.cake.visordetexto.core.AjustesLectura
import io.github.cake.visordetexto.core.FuenteLectura
import io.github.cake.visordetexto.ui.theme.Tema
import io.github.cake.visordetexto.ui.theme.familiaDe
import java.util.Locale
import kotlin.math.roundToInt

// Posiciones intermedias de cada Slider (sin contar los dos extremos): 12..32 paso 2 -> 9; 1,0..2,0 paso 0,25 -> 3.
private const val PASOS_TAMANO =
    (AjustesLectura.TAMANO_FUENTE_MAX - AjustesLectura.TAMANO_FUENTE_MIN) / AjustesLectura.TAMANO_FUENTE_PASO - 1

private val PASOS_INTERLINEADO =
    ((AjustesLectura.INTERLINEADO_MAX - AjustesLectura.INTERLINEADO_MIN) / AjustesLectura.INTERLINEADO_PASO).roundToInt() - 1

/**
 * Panel "Ajustes de lectura" (K-18 / RF-09), con el mismo formato de diálogo que el panel de K-15.
 * No guarda estado propio: muestra [ajustes] y pide cada cambio con [onCambio], que lo aplica sobre
 * el estado vigente (AjustesViewModel.actualizar). Su apertura la controla quien lo llama; en
 * PantallaVisor va en rememberSaveable para que siga abierto al rotar.
 *
 * El panel conserva su propia presentación: los ajustes solo afectan al área de lectura.
 *
 * K-35/K-47: agrega la fila "Tema" (Sistema, Café, Claro, Oscuro y Negro, excluyentes). Tampoco guarda
 * estado: muestra [tema] y pide el cambio con [onTema]; quien lo llama lo aplica al instante y lo persiste.
 * El tema es del aspecto de la app, no un ajuste de lectura: no pasa por [AjustesLectura].
 *
 * K-47: la fila "Fuente" (4 opciones) sí es un ajuste de lectura: usa [AjustesLectura.fuente] y [onCambio].
 */
@Composable
fun PanelAjustesLectura(
    ajustes: AjustesLectura,
    onCambio: ((AjustesLectura) -> AjustesLectura) -> Unit,
    onCerrar: () -> Unit,
    tema: Tema = Tema.SISTEMA,
    onTema: (Tema) -> Unit = {},
    // K-ola5: preferencias de la interfaz (PreferenciasInterfaz); con null no se muestran.
    numerosLineaTxt: Boolean? = null,
    onNumerosLineaTxt: (Boolean) -> Unit = {},
    ajustarCodigo: Boolean? = null,
    onAjustarCodigo: (Boolean) -> Unit = {},
    informacionDetallada: Boolean? = null,
    onInformacionDetallada: (Boolean) -> Unit = {},
    // K-56: sección extra al final (en la app, "Bloqueo de la app"); con null no se muestra nada.
    seccionExtra: (@Composable () -> Unit)? = null,
) {
    var ayuda by rememberSaveable { mutableStateOf<TemaAyuda?>(null) }
    ayuda?.let { t -> DialogoAyuda(TextosAyuda.de(t)) { ayuda = null } }
    AlertDialog(
        onDismissRequest = onCerrar,
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        title = { Text("Ajustes de lectura") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                ControlDeslizante(
                    nombre = "Tamaño de fuente",
                    descripcionValor = "${ajustes.tamanoFuente} sp",
                    valor = ajustes.tamanoFuente.toFloat(),
                    rango = AjustesLectura.TAMANO_FUENTE_MIN.toFloat()..AjustesLectura.TAMANO_FUENTE_MAX.toFloat(),
                    posicionesIntermedias = PASOS_TAMANO,
                    onValor = { v -> onCambio { it.copy(tamanoFuente = v.roundToInt()) } },
                )
                ControlDeslizante(
                    nombre = "Interlineado",
                    descripcionValor = textoInterlineado(ajustes.interlineado),
                    valor = ajustes.interlineado,
                    rango = AjustesLectura.INTERLINEADO_MIN..AjustesLectura.INTERLINEADO_MAX,
                    posicionesIntermedias = PASOS_INTERLINEADO,
                    onValor = { v -> onCambio { it.copy(interlineado = v) } },
                )
                ControlInterruptor(
                    etiqueta = "Alto contraste",
                    activo = ajustes.altoContraste,
                    onCambio = { activo -> onCambio { it.copy(altoContraste = activo) } },
                )
                ControlInterruptor(
                    etiqueta = "Lectura biónica",
                    activo = ajustes.lecturaBionica,
                    onCambio = { activa -> onCambio { it.copy(lecturaBionica = activa) } },
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                        .height(1.dp)
                        .background(MaterialTheme.colorScheme.outline),
                )
                ControlFuente(
                    fuente = ajustes.fuente,
                    onFuente = { f -> onCambio { it.copy(fuente = f) } },
                    alAyuda = { ayuda = TemaAyuda.TEMAS_Y_FUENTES },
                )
                Spacer(modifier = Modifier.height(8.dp))
                ControlTema(tema = tema, onTema = onTema)
                if (numerosLineaTxt != null || ajustarCodigo != null || informacionDetallada != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                            .height(1.dp)
                            .background(MaterialTheme.colorScheme.outline),
                    )
                }
                if (numerosLineaTxt != null) {
                    ControlInterruptor(
                        etiqueta = "Números de línea en TXT",
                        activo = numerosLineaTxt,
                        onCambio = onNumerosLineaTxt,
                        modifier = Modifier.testTag("interruptor_numeros_txt"),
                    )
                }
                if (ajustarCodigo != null) {
                    ControlInterruptor(
                        etiqueta = "Ajustar líneas largas en código",
                        activo = ajustarCodigo,
                        onCambio = onAjustarCodigo,
                        modifier = Modifier.testTag("interruptor_ajustar_codigo"),
                    )
                }
                if (informacionDetallada != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ControlInterruptor(
                            etiqueta = "Información detallada",
                            activo = informacionDetallada,
                            onCambio = onInformacionDetallada,
                            modifier = Modifier.weight(1f).testTag("interruptor_informacion_detallada"),
                        )
                        BotonAyuda(
                            etiqueta = "Información detallada",
                            alPulsar = { ayuda = TemaAyuda.INFORMACION_DETALLADA },
                        )
                    }
                }
                if (seccionExtra != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                            .height(1.dp)
                            .background(MaterialTheme.colorScheme.outline),
                    )
                    seccionExtra()
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onCerrar, shape = RoundedCornerShape(4.dp)) { Text("Cerrar") }
        },
    )
}

/**
 * Slider con etiqueta visible "[nombre]: [descripcionValor]".
 *
 * Accesibilidad: el Slider lleva contentDescription = [nombre] (qué control es) y stateDescription =
 * [descripcionValor] (su valor con unidad, p. ej. "16 sp"), de modo que TalkBack anuncia, por
 * ejemplo, "Tamaño de fuente, 16 sp". Sin stateDescription anunciaría un porcentaje genérico. El
 * texto visible se excluye del árbol de accesibilidad para que no se lea dos veces lo mismo.
 */
@Composable
private fun ControlDeslizante(
    nombre: String,
    descripcionValor: String,
    valor: Float,
    rango: ClosedFloatingPointRange<Float>,
    posicionesIntermedias: Int,
    onValor: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Text(
            text = "$nombre: $descripcionValor",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.clearAndSetSemantics { },
        )
        Slider(
            value = valor,
            onValueChange = onValor,
            modifier = Modifier.semantics {
                contentDescription = nombre
                stateDescription = descripcionValor
            },
            valueRange = rango,
            steps = posicionesIntermedias,
            colors = SliderDefaults.colors(
                inactiveTrackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                inactiveTickColor = MaterialTheme.colorScheme.surface,
            ),
        )
    }
}

/** Toda la fila es el control (área táctil amplia y un solo elemento para TalkBack); el Switch solo muestra el estado. */
@Composable
private fun ControlInterruptor(
    etiqueta: String,
    activo: Boolean,
    onCambio: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .toggleable(value = activo, role = Role.Switch, onValueChange = onCambio)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = etiqueta, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
        Switch(
            checked = activo,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                checkedBorderColor = MaterialTheme.colorScheme.primary,
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                uncheckedTrackColor = Color.Transparent,
                uncheckedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
        )
    }
}

/**
 * Fila "Tema": cinco opciones excluyentes con RadioButton. Cada opción es una fila táctil completa
 * (selectable, role RadioButton) dentro de un grupo; el RadioButton solo muestra el estado, así
 * TalkBack lee un único elemento por opción ("Oscuro, seleccionado, botón de opción").
 */
@Composable
private fun ControlTema(tema: Tema, onTema: (Tema) -> Unit) {
    Text(
        text = stringResource(R.string.tema_titulo),
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(bottom = 4.dp),
    )
    Column(modifier = Modifier.fillMaxWidth().selectableGroup()) {
        for (opcion in Tema.entries) {
            OpcionRadio(
                seleccionada = tema == opcion,
                onSeleccionar = { onTema(opcion) },
                etiqueta = opcion.nombreVisible,
                modifier = Modifier.testTag("tema_${opcion.name}"),
            )
        }
    }
}

/**
 * Fila "Fuente" (K-47): cuatro opciones excluyentes. Cada una muestra su nombre escrito en esa
 * fuente y una muestra "Il1 O0 rn m" para comparar letras parecidas. La muestra se lee junto con el
 * nombre en un solo elemento de accesibilidad (rol de opción y estado seleccionado).
 */
@Composable
private fun ControlFuente(fuente: FuenteLectura, onFuente: (FuenteLectura) -> Unit, alAyuda: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "Fuente",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.weight(1f),
        )
        BotonAyuda(etiqueta = TextosAyuda.TEMAS_Y_FUENTES.titulo, alPulsar = alAyuda)
    }
    Column(modifier = Modifier.fillMaxWidth().selectableGroup()) {
        for (opcion in FuenteLectura.entries) {
            val familia = familiaDe(opcion)
            OpcionRadio(
                seleccionada = fuente == opcion,
                onSeleccionar = { onFuente(opcion) },
                etiqueta = opcion.nombreVisible,
                familia = familia,
                muestra = "Il1 O0 rn m",
                modifier = Modifier.testTag("fuente_${opcion.name}"),
            )
        }
    }
}

@Composable
private fun OpcionRadio(
    seleccionada: Boolean,
    onSeleccionar: () -> Unit,
    etiqueta: String,
    modifier: Modifier = Modifier,
    familia: FontFamily? = null,
    muestra: String? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(selected = seleccionada, onClick = onSeleccionar, role = Role.RadioButton),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = seleccionada, onClick = null)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            Text(text = etiqueta, style = MaterialTheme.typography.bodyLarge, fontFamily = familia)
            if (muestra != null) {
                // K-ola5: la muestra no se lee (TalkBack la deletrearía); la opción se anuncia solo por su nombre.
                Text(
                    text = muestra,
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = familia,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clearAndSetSemantics { testTag = "muestra_fuente" },
                )
            }
        }
    }
}
/** 1.25 -> "1,25" (coma decimal al estilo español, como el separador de miles de formatearNumero). */
private fun textoInterlineado(valor: Float): String =
    String.format(Locale.forLanguageTag("es"), "%.2f", valor)