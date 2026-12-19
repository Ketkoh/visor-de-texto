package io.github.cake.visordetexto.ui

import android.content.Context
import android.graphics.Typeface
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.doOnPreDraw
import androidx.core.widget.doAfterTextChanged
import io.github.cake.visordetexto.EstadoOrtografia
import io.github.cake.visordetexto.R
import io.github.cake.visordetexto.ReemplazoEnEditor
import io.github.cake.visordetexto.core.FuenteLectura
import io.github.cake.visordetexto.core.analisis.muestraSegura
import io.github.cake.visordetexto.core.ortografia.ErrorOrtografico
import kotlinx.coroutines.flow.Flow

/*
 * K-24 / K-25 (ola 4): pantalla del editor mínimo con copia y panel de ortografía. La lógica pura
 * (textos del panel y fragmentos de contexto) está en funciones de nivel superior para probarla con
 * JUnit local. El texto del EditText NO es un estado de Compose: se fija una vez al crear la vista y
 * cada cambio se informa por callback, así no hay recomposición por tecla.
 */

/** Franja fija bajo la barra: la copia es un archivo nuevo. */
const val TEXTO_COPIA_NO_CAMBIA_ORIGINAL = "Se guarda como copia; el original no cambia."

/** Texto del panel cuando el corrector no marcó ninguna palabra. */
fun textoListaVacia(palabrasRevisadas: Int, completa: Boolean): String {
    val base = when {
        palabrasRevisadas <= 0 -> "El corrector del sistema no revisó ninguna palabra."
        palabrasRevisadas == 1 -> "El corrector del sistema no marcó la única palabra revisada."
        else -> "El corrector del sistema no marcó ninguna de las $palabrasRevisadas palabras."
    }
    return if (completa) base else "$base La revisión quedó incompleta."
}

/** Texto del encabezado del panel cuando hay errores. */
fun textoListaConErrores(cantidad: Int, completa: Boolean): String {
    val base = if (cantidad == 1) "1 posible error" else "$cantidad posibles errores"
    return if (completa) base else "$base. La revisión quedó incompleta."
}

/**
 * Fragmento de [texto] alrededor de [inicio, fin) con hasta [radio] caracteres a cada lado, filtrado
 * con [muestraSegura] (reducción de riesgo: saltos y caracteres raros no se muestran tal cual).
 */
fun fragmentoContexto(texto: CharSequence, inicio: Int, fin: Int, radio: Int = 30): String {
    if (inicio < 0 || fin > texto.length || inicio > fin) return ""
    var desde = maxOf(0, inicio - radio)
    var hasta = minOf(texto.length, fin + radio)
    if (desde in 1 until texto.length && Character.isLowSurrogate(texto[desde])) desde--
    if (hasta in 1 until texto.length && Character.isHighSurrogate(texto[hasta - 1])) hasta++
    val cuerpo = muestraSegura(texto.subSequence(desde, hasta).toString(), 200)
    val prefijo = if (desde > 0) "…" else ""
    val sufijo = if (hasta < texto.length && !cuerpo.endsWith("…")) "…" else ""
    return prefijo + cuerpo + sufijo
}

/** Sugerencias que se pueden mostrar tal cual (las que [muestraSegura] alteraría se descartan). */
fun sugerenciasMostrables(sugerencias: List<String>): List<String> =
    sugerencias.filter { it.isNotBlank() && muestraSegura(it, 200) == it }

/**
 * K-ola5: tipografía del EditText. Usa la fuente de lectura elegida; en archivos de código, siempre
 * monoespaciada. Si Atkinson no se puede cargar, queda la sans del sistema.
 */
fun tipografiaEditor(contexto: Context, fuente: FuenteLectura, esCodigo: Boolean): Typeface {
    if (esCodigo) return Typeface.MONOSPACE
    return when (fuente) {
        FuenteLectura.SANS -> Typeface.SANS_SERIF
        FuenteLectura.SERIF -> Typeface.SERIF
        FuenteLectura.MONO -> Typeface.MONOSPACE
        FuenteLectura.ATKINSON -> try {
            ResourcesCompat.getFont(contexto, R.font.atkinson_hyperlegible_regular) ?: Typeface.SANS_SERIF
        } catch (e: Exception) {
            Typeface.SANS_SERIF
        }
    }
}

/** Diálogo de descarte, compartido por Atrás, Cerrar y "abrir otro archivo". */
@Composable
fun DialogoDescartarCambios(alDescartar: () -> Unit, alSeguirEditando: () -> Unit) {
    AlertDialog(
        onDismissRequest = alSeguirEditando,
        title = { Text("¿Descartar los cambios?") },
        text = { Text("Los cambios que no guardaste como copia se perderán.") },
        confirmButton = {
            TextButton(onClick = alDescartar, modifier = Modifier.testTag("boton_descartar")) { Text("Descartar") }
        },
        dismissButton = {
            TextButton(onClick = alSeguirEditando, modifier = Modifier.testTag("boton_seguir_editando")) {
                Text("Seguir editando")
            }
        },
    )
}

/**
 * Pantalla del editor. No conoce el ViewModel: recibe el estado y los callbacks, para probarla con
 * estado controlado.
 *
 * @param textoInicial texto con el que se crea el EditText (se usa UNA vez, al crear la vista).
 * @param reemplazos eventos de un solo uso para reemplazar un rango del texto (aplicar sugerencia).
 * @param hayCambios consulta si hay cambios sin guardar; se llama solo al intentar cerrar.
 * @param alCambiarTexto recibe el texto completo tras cada cambio del EditText.
 * @param guardando hay un guardado en curso: "Guardar copia" queda desactivado.
 * @param alReemplazoRechazado el EditText no aplicó un reemplazo porque su texto ya no coincidía.
 */
@Composable
fun PantallaEditor(
    nombre: String?,
    avisos: List<String>,
    textoInicial: String,
    ortografia: EstadoOrtografia,
    reemplazos: Flow<ReemplazoEnEditor>,
    hayCambios: () -> Boolean,
    alCambiarTexto: (String) -> Unit,
    alGuardarCopia: () -> Unit,
    alRevisarOrtografia: () -> Unit,
    alAplicarSugerencia: (indice: Int, sugerencia: String) -> Unit,
    alIgnorar: (indice: Int) -> Unit,
    alCerrarOrtografia: () -> Unit,
    alCerrar: () -> Unit,
    modifier: Modifier = Modifier,
    guardando: Boolean = false,
    alReemplazoRechazado: () -> Unit = {},
    // K-ola5: fuente de lectura elegida; los archivos de código van siempre en monoespaciada.
    fuente: FuenteLectura = FuenteLectura.SANS,
    esCodigo: Boolean = false,
) {
    var confirmarDescarte by rememberSaveable { mutableStateOf(false) }
    val intentarCerrar: () -> Unit = {
        if (hayCambios()) confirmarDescarte = true else alCerrar()
    }
    // Atrás con el panel de ortografía abierto cierra primero el panel.
    val panelAbierto = ortografia !is EstadoOrtografia.Inactiva
    BackHandler(onBack = { if (panelAbierto) alCerrarOrtografia() else intentarCerrar() })

    val vista = remember { mutableStateOf<EditText?>(null) }
    val colorTexto = MaterialTheme.colorScheme.onSurface.toArgb()
    val colorFondo = MaterialTheme.colorScheme.surface.toArgb()
    val colorSeleccion = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f).toArgb()
    val alCambiarTextoVigente by rememberUpdatedState(alCambiarTexto)
    val alReemplazoRechazadoVigente by rememberUpdatedState(alReemplazoRechazado)
    val contextoFuente = LocalContext.current
    val tipografia = remember(fuente, esCodigo) { tipografiaEditor(contextoFuente, fuente, esCodigo) }
    // false hasta que el EditText termina su primer layout con el texto cargado.
    var textoListo by remember { mutableStateOf(false) }

    LaunchedEffect(reemplazos) {
        reemplazos.collect { r ->
            val ed = vista.value ?: return@collect
            val editable = ed.text
            if (r.inicio in 0..r.fin && r.fin <= editable.length &&
                editable.substring(r.inicio, r.fin) == r.esperado
            ) {
                editable.replace(r.inicio, r.fin, r.nuevo)
            } else {
                // El texto cambió: se resincroniza el texto del ViewModel y se avisa; no se reemplaza nada.
                alCambiarTextoVigente(editable.toString())
                alReemplazoRechazadoVigente()
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Text(
            text = "Editando: " + muestraSegura(nombre ?: "documento", 80),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp).testTag("titulo_editor"),
        )
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TextButton(
                onClick = alGuardarCopia,
                enabled = !guardando,
                modifier = Modifier
                    .semantics { contentDescription = "Guardar una copia del texto editado" }
                    .testTag("boton_editor_guardar"),
            ) { Text("Guardar copia") }
            TextButton(
                onClick = alRevisarOrtografia,
                modifier = Modifier
                    .semantics { contentDescription = "Revisar la ortografía con el corrector del sistema" }
                    .testTag("boton_editor_ortografia"),
            ) { Text("Ortografía") }
            TextButton(
                onClick = intentarCerrar,
                modifier = Modifier
                    .semantics { contentDescription = "Cerrar el editor" }
                    .testTag("boton_editor_cerrar"),
            ) { Text("Cerrar") }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag("franja_avisos"),
        ) {
            for (aviso in avisos) {
                Text(aviso, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            // K-ola5: frase corta; la explicación completa va en el "(i)".
            TextoConAyuda(texto = TEXTO_COPIA_NO_CAMBIA_ORIGINAL, tema = TemaAyuda.EDITAR_COPIA)
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                modifier = Modifier.fillMaxSize().testTag("editor_texto"),
                factory = { contexto ->
                    EditText(contexto).apply {
                        // Sin TYPE_TEXT_FLAG_NO_SUGGESTIONS: así el teclado puede subrayar los errores.
                        inputType = InputType.TYPE_CLASS_TEXT or
                            InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                            InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                        isSingleLine = false
                        setHorizontallyScrolling(false)
                        gravity = Gravity.TOP or Gravity.START
                        hint = "Escribe aquí"
                        contentDescription = "Texto del archivo"
                        // El texto puede ser de 1 MB: no se guarda en el estado de la vista (evita
                        // TransactionTooLargeException). Sobrevive a la rotación porque lo guarda el ViewModel.
                        isSaveEnabled = false
                        setPadding(16, 16, 16, 16)
                        vista.value = this
                        // El texto se fija UNA sola vez, después del primer cuadro, para que se vea el aviso
                        // "Preparando el editor…" mientras el EditText calcula el diseño de un texto grande.
                        post {
                            setText(textoInicial)
                            doAfterTextChanged { alCambiarTextoVigente(it?.toString().orEmpty()) }
                            doOnPreDraw { textoListo = true }
                        }
                    }
                },
                update = { ed ->
                    if (ed.typeface != tipografia) ed.typeface = tipografia
                    ed.setTextColor(colorTexto)
                    ed.setBackgroundColor(colorFondo)
                    ed.highlightColor = colorSeleccion
                },
                onRelease = { vista.value = null },
            )
            if (!textoListo) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surface)
                        .semantics(mergeDescendants = true) { contentDescription = "Preparando el editor" }
                        .testTag("aviso_preparando_editor"),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(strokeWidth = 2.dp)
                        Text("Preparando el editor…")
                    }
                }
            }
        }
        if (ortografia !is EstadoOrtografia.Inactiva) {
            PanelOrtografia(
                estado = ortografia,
                contexto = { e ->
                    vista.value?.text?.let { fragmentoContexto(it, e.inicio, e.fin) } ?: e.palabra
                },
                alSeleccionar = { e ->
                    val ed = vista.value
                    if (ed != null && e.inicio in 0..e.fin && e.fin <= ed.length() &&
                        ed.text.substring(e.inicio, e.fin) == e.palabra
                    ) {
                        ed.requestFocus()
                        ed.setSelection(e.inicio, e.fin)
                        ed.bringPointIntoView(e.inicio)
                    }
                },
                alAplicar = alAplicarSugerencia,
                alIgnorar = alIgnorar,
                alCerrar = alCerrarOrtografia,
            )
        }
    }

    if (confirmarDescarte) {
        DialogoDescartarCambios(
            alDescartar = {
                confirmarDescarte = false
                alCerrar()
            },
            alSeguirEditando = { confirmarDescarte = false },
        )
    }
}

@Composable
private fun PanelOrtografia(
    estado: EstadoOrtografia,
    contexto: (ErrorOrtografico) -> String,
    alSeleccionar: (ErrorOrtografico) -> Unit,
    alAplicar: (Int, String) -> Unit,
    alIgnorar: (Int) -> Unit,
    alCerrar: () -> Unit,
) {
    var ayudaOrtografia by rememberSaveable { mutableStateOf(false) }
    if (ayudaOrtografia) DialogoAyuda(TextosAyuda.ORTOGRAFIA) { ayudaOrtografia = false }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 280.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .testTag("panel_ortografia"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Ortografía", style = MaterialTheme.typography.titleSmall)
                BotonAyuda(etiqueta = TextosAyuda.ORTOGRAFIA.titulo, alPulsar = { ayudaOrtografia = true })
            }
            TextButton(
                onClick = alCerrar,
                modifier = Modifier
                    .semantics { contentDescription = "Cerrar el panel de ortografía" }
                    .testTag("boton_cerrar_panel_ortografia"),
            ) { Text("Cerrar panel") }
        }
        when (estado) {
            is EstadoOrtografia.Inactiva -> Unit
            is EstadoOrtografia.Revisando -> {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.semantics { contentDescription = "Revisando la ortografía" },
                        strokeWidth = 2.dp,
                    )
                    Text(textoRevisando(estado.hechos, estado.total), modifier = Modifier.testTag("texto_revisando"))
                }
            }
            is EstadoOrtografia.NoDisponible ->
                Text(
                    estado.mensaje,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).testTag("texto_ortografia_no_disponible"),
                )
            is EstadoOrtografia.Lista -> {
                if (estado.errores.isEmpty()) {
                    Text(
                        textoListaVacia(estado.palabrasRevisadas, estado.completa),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).testTag("texto_ortografia_vacia"),
                    )
                } else {
                    Text(
                        textoListaConErrores(estado.errores.size, estado.completa),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 16.dp).testTag("texto_ortografia_cuenta"),
                    )
                    LazyColumn(modifier = Modifier.fillMaxWidth()) {
                        itemsIndexed(estado.errores) { indice, error ->
                            FilaError(indice, error, contexto(error), alSeleccionar, alAplicar, alIgnorar)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilaError(
    indice: Int,
    error: ErrorOrtografico,
    contexto: String,
    alSeleccionar: (ErrorOrtografico) -> Unit,
    alAplicar: (Int, String) -> Unit,
    alIgnorar: (Int) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Text(
            text = muestraSegura(error.palabra, 60),
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .clickable { alSeleccionar(error) }
                .semantics { contentDescription = "Ir a la palabra ${muestraSegura(error.palabra, 60)} en el texto" }
                .testTag("error_$indice"),
        )
        Text(contexto, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val sugerencias = sugerenciasMostrables(error.sugerencias)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            sugerencias.forEachIndexed { j, s ->
                OutlinedButton(
                    onClick = { alAplicar(indice, s) },
                    modifier = Modifier
                        .semantics { contentDescription = descripcionReemplazo(error.palabra, s) }
                        .testTag("sugerencia_${indice}_$j"),
                ) {
                    Text(s)
                }
            }
            if (sugerencias.isEmpty()) {
                Text("Sin sugerencias", style = MaterialTheme.typography.bodySmall)
            }
            TextButton(
                onClick = { alIgnorar(indice) },
                modifier = Modifier
                    .semantics { contentDescription = descripcionIgnorar(error.palabra) }
                    .testTag("ignorar_$indice"),
            ) {
                Text("Ignorar")
            }
        }
    }
}
