package io.github.cake.visordetexto.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import io.github.cake.visordetexto.android.DisponibilidadHuella
import io.github.cake.visordetexto.core.bloqueo.EstadoBloqueo
import io.github.cake.visordetexto.core.bloqueo.RegistroAcceso
import io.github.cake.visordetexto.core.bloqueo.ValidadorPin

/*
 * K-56: sección "Bloqueo de la app" dentro de Ajustes. Apagada por defecto. Para activarla se crea un PIN
 * (se escribe dos veces); con el bloqueo activo se puede cambiar el PIN, usar la huella, ver el registro de
 * accesos y desactivar el bloqueo (siempre pidiendo el PIN). Los PIN se escriben con el teclado numérico propio
 * de la app y los cuadros usan ventana segura (sin capturas de pantalla).
 */

/** Operaciones que la sección pide a quien la use (en la app, el BloqueoViewModel). Los resultados llegan en el hilo principal. */
interface AccionesBloqueo {
    /** Crea el bloqueo; [alTerminar] recibe `null` si salió bien o el mensaje de error. */
    fun activar(pin: String, repetido: String, alTerminar: (String?) -> Unit)
    fun cambiarPin(actual: String, nuevo: String, repetido: String, alTerminar: (String?) -> Unit)
    fun desactivar(pin: String, alTerminar: (String?) -> Unit)
    fun usarHuella(activa: Boolean, alTerminar: (String?) -> Unit)
    fun cargarRegistro(alTerminar: (List<RegistroAcceso>) -> Unit)
    /** Borra el registro de accesos; pide el PIN igual que desactivar. [alTerminar] recibe `null` o el mensaje de error. */
    fun borrarRegistro(pin: String, alTerminar: (String?) -> Unit)
}

private enum class DialogoBloqueo { NINGUNO, ACTIVAR, OFRECER_HUELLA, CAMBIAR, DESACTIVAR, REGISTRO }

/** Un paso de captura de PIN: [validar] aplica las reglas del PIN nuevo; [igualA] pide repetir el PIN del paso indicado. */
internal data class PasoPin(val etiqueta: String, val validar: Boolean = false, val igualA: Int? = null)

internal val PASOS_ACTIVAR = listOf(
    PasoPin("Crea un PIN de 4 a 8 dígitos", validar = true),
    PasoPin("Repite el PIN", igualA = 0),
)
internal val PASOS_CAMBIAR = listOf(
    PasoPin("Escribe tu PIN actual"),
    PasoPin("Escribe el PIN nuevo (4 a 8 dígitos)", validar = true),
    PasoPin("Repite el PIN nuevo", igualA = 1),
)
internal val PASOS_DESACTIVAR = listOf(PasoPin("Escribe tu PIN para desactivar el bloqueo"))
internal val PASOS_BORRAR_REGISTRO = listOf(PasoPin("Escribe tu PIN para borrar el registro"))

@Composable
fun SeccionBloqueo(
    estado: EstadoBloqueo,
    disponibilidadHuella: DisponibilidadHuella,
    acciones: AccionesBloqueo,
    modifier: Modifier = Modifier,
) {
    var dialogo by rememberSaveable { mutableStateOf(DialogoBloqueo.NINGUNO) }
    var aviso by remember { mutableStateOf<String?>(null) }

    Column(modifier = modifier.fillMaxWidth().testTag("seccion_bloqueo")) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(top = 4.dp).semantics(mergeDescendants = true) { heading() },
        ) {
            Glifo(::dibujarCandado, MaterialTheme.colorScheme.primary, tamano = 20.dp)
            Spacer(Modifier.width(8.dp))
            Text(TITULO_SECCION_BLOQUEO, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        }
        Text(
            TEXTO_SECCION_BLOQUEO,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
        InterruptorBloqueo(
            etiqueta = "Bloquear con PIN",
            activo = estado.activado,
            habilitado = true,
            onCambio = { quiere -> dialogo = if (quiere) DialogoBloqueo.ACTIVAR else DialogoBloqueo.DESACTIVAR },
            modifier = Modifier.testTag("interruptor_bloqueo"),
        )
        if (estado.activado) {
            OutlinedButton(
                onClick = { dialogo = DialogoBloqueo.CAMBIAR },
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("boton_cambiar_pin"),
            ) { Text("Cambiar PIN") }
            if (disponibilidadHuella != DisponibilidadHuella.NO_SOPORTADA) {
                val puede = disponibilidadHuella == DisponibilidadHuella.DISPONIBLE
                InterruptorBloqueo(
                    etiqueta = "Usar huella",
                    activo = estado.tieneHuella && puede,
                    habilitado = puede,
                    onCambio = { activa -> acciones.usarHuella(activa) { aviso = it } },
                    modifier = Modifier.testTag("interruptor_huella"),
                )
                val motivo = disponibilidadHuella.motivo
                if (motivo != null) {
                    Text(
                        motivo,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("motivo_huella"),
                    )
                }
            }
            OutlinedButton(
                onClick = { dialogo = DialogoBloqueo.REGISTRO },
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("boton_ver_registro"),
            ) { Text("Ver registro de accesos") }
            TextButton(
                onClick = { dialogo = DialogoBloqueo.DESACTIVAR },
                modifier = Modifier.heightIn(min = 48.dp).testTag("boton_desactivar_bloqueo"),
            ) { Text("Desactivar bloqueo") }
        }
        aviso?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("aviso_bloqueo"))
        }
        Text(
            TEXTO_LIMITES_BLOQUEO,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp).testTag("limites_bloqueo"),
        )
        Text(
            TEXTO_NOTA_ABRIR_CON,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp).testTag("nota_abrir_con"),
        )
    }

    val cerrar = { dialogo = DialogoBloqueo.NINGUNO }
    when (dialogo) {
        DialogoBloqueo.NINGUNO -> Unit
        DialogoBloqueo.ACTIVAR -> DialogoPines(
            titulo = "Activar bloqueo",
            pasos = PASOS_ACTIVAR,
            nota = "El PIN no se puede recuperar. Si lo olvidas, tendrás que borrar los datos de la app desde los ajustes de Android.",
            alTerminar = { l, resultado -> acciones.activar(l[0], l[1], resultado) },
            alCerrar = cerrar,
            alExito = {
                // Tras crear el PIN se ofrece la huella solo si el teléfono la permite.
                dialogo = if (disponibilidadHuella == DisponibilidadHuella.DISPONIBLE) DialogoBloqueo.OFRECER_HUELLA else DialogoBloqueo.NINGUNO
            },
            etiquetaPrueba = "dialogo_activar",
        )
        DialogoBloqueo.OFRECER_HUELLA -> AlertDialog(
            onDismissRequest = cerrar,
            properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
            title = { Text("¿Usar la huella?") },
            text = { Text("Puedes desbloquear con tu huella en lugar del PIN. El PIN siempre funciona.") },
            confirmButton = {
                TextButton(onClick = {
                    acciones.usarHuella(true) { aviso = it }
                    cerrar()
                }, modifier = Modifier.testTag("aceptar_huella")) { Text("Usar huella") }
            },
            dismissButton = { TextButton(onClick = cerrar, modifier = Modifier.testTag("rechazar_huella")) { Text("Ahora no") } },
        )
        DialogoBloqueo.CAMBIAR -> DialogoPines(
            titulo = "Cambiar PIN",
            pasos = PASOS_CAMBIAR,
            nota = null,
            alTerminar = { l, resultado -> acciones.cambiarPin(l[0], l[1], l[2], resultado) },
            alCerrar = cerrar,
            alExito = cerrar,
            etiquetaPrueba = "dialogo_cambiar",
        )
        DialogoBloqueo.DESACTIVAR -> DialogoPines(
            titulo = "Desactivar bloqueo",
            pasos = PASOS_DESACTIVAR,
            nota = "Se borrarán el PIN y el registro de accesos.",
            alTerminar = { l, resultado -> acciones.desactivar(l[0], resultado) },
            alCerrar = cerrar,
            alExito = cerrar,
            etiquetaPrueba = "dialogo_desactivar",
        )
        DialogoBloqueo.REGISTRO -> DialogoRegistro(acciones = acciones, alCerrar = cerrar)
    }
}

/** Fila táctil completa con interruptor; con [habilitado] = false se ve atenuada y no responde. */
@Composable
private fun InterruptorBloqueo(
    etiqueta: String,
    activo: Boolean,
    habilitado: Boolean,
    onCambio: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = activo, enabled = habilitado, role = Role.Switch, onValueChange = onCambio)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = etiqueta,
            style = MaterialTheme.typography.labelLarge,
            color = if (habilitado) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = activo,
            onCheckedChange = null,
            enabled = habilitado,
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
 * Cuadro que pide uno o varios PIN, uno por [pasos], con el teclado propio. Al terminar el último paso llama a
 * [alTerminar] con todos los PIN; su resultado `null` cierra el cuadro ([alExito]) y un mensaje reinicia los pasos.
 * Los PIN escritos viven solo en memoria de este cuadro.
 */
@Composable
internal fun DialogoPines(
    titulo: String,
    pasos: List<PasoPin>,
    nota: String?,
    alTerminar: (List<String>, (String?) -> Unit) -> Unit,
    alCerrar: () -> Unit,
    alExito: () -> Unit,
    etiquetaPrueba: String,
) {
    var indice by remember { mutableStateOf(0) }
    val capturados = remember { mutableStateListOf<String>() }
    var digitos by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var trabajando by remember { mutableStateOf(false) }
    val paso = pasos[indice]

    fun reiniciar(mensaje: String?) {
        capturados.clear()
        indice = 0
        digitos = ""
        error = mensaje
    }

    fun confirmar() {
        if (trabajando || digitos.isEmpty()) return
        val actual = digitos
        digitos = ""
        if (paso.validar) {
            val rechazo = ValidadorPin.validar(actual)
            if (rechazo != null) {
                error = rechazo
                return
            }
        }
        val referencia = paso.igualA
        if (referencia != null && capturados[referencia] != actual) {
            reiniciar(ValidadorPin.MENSAJE_NO_COINCIDEN)
            return
        }
        error = null
        capturados.add(actual)
        if (indice < pasos.lastIndex) {
            indice++
        } else {
            trabajando = true
            alTerminar(capturados.toList()) { resultado ->
                trabajando = false
                if (resultado == null) alExito() else reiniciar(resultado)
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!trabajando) alCerrar() },
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        modifier = Modifier.testTag(etiquetaPrueba),
        title = { Text(titulo) },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            ) {
                Text(paso.etiqueta, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, modifier = Modifier.testTag("paso_pin"))
                Spacer(Modifier.height(12.dp))
                PuntosPin(escritos = digitos.length)
                Box(Modifier.heightIn(min = 40.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    error?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center, modifier = Modifier.testTag("error_pin"))
                    }
                }
                TecladoPin(
                    alDigito = { if (!trabajando) digitos = agregarDigito(digitos, it, ValidadorPin.LARGO_MAXIMO) },
                    alBorrar = { if (!trabajando) digitos = borrarUltimo(digitos) },
                    alEntrar = ::confirmar,
                    habilitado = !trabajando,
                )
                if (nota != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(nota, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = alCerrar, enabled = !trabajando, modifier = Modifier.testTag("cancelar_pin")) { Text("Cancelar") } },
    )
}

/** Últimos 100 accesos (fecha, método y resultado) con el botón "Borrar registro". */
@Composable
private fun DialogoRegistro(acciones: AccionesBloqueo, alCerrar: () -> Unit) {
    var registros by remember { mutableStateOf<List<RegistroAcceso>?>(null) }
    var pidiendoPin by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { acciones.cargarRegistro { registros = it } }
    if (pidiendoPin) {
        DialogoPines(
            titulo = "Borrar registro",
            pasos = PASOS_BORRAR_REGISTRO,
            nota = "Se borrarán todos los accesos anotados.",
            alTerminar = { l, resultado -> acciones.borrarRegistro(l[0], resultado) },
            alCerrar = { pidiendoPin = false },
            alExito = {
                pidiendoPin = false
                registros = emptyList()
            },
            etiquetaPrueba = "dialogo_borrar_registro",
        )
    }
    AlertDialog(
        onDismissRequest = alCerrar,
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        modifier = Modifier.testTag("dialogo_registro"),
        title = { Text("Registro de accesos") },
        text = {
            val lista = registros
            when {
                lista == null -> Text("Cargando…")
                lista.isEmpty() -> Text(TEXTO_REGISTRO_VACIO, modifier = Modifier.testTag("registro_vacio"))
                else -> Column {
                    Text("Últimos ${lista.size}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyColumn(modifier = Modifier.heightIn(max = 360.dp).testTag("registro_lista")) {
                        items(lista) { r ->
                            Text(
                                textoRegistro(r),
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (r.exito) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = alCerrar, modifier = Modifier.testTag("cerrar_registro")) { Text("Cerrar") } },
        dismissButton = {
            TextButton(
                onClick = { pidiendoPin = true },
                enabled = registros?.isNotEmpty() == true,
                modifier = Modifier.testTag("boton_borrar_registro"),
            ) { Text("Borrar registro") }
        },
    )
}
