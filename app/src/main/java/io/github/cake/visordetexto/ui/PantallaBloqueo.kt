package io.github.cake.visordetexto.ui

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.cake.visordetexto.core.bloqueo.ValidadorPin
import kotlinx.coroutines.delay

/*
 * K-56: pantalla de bloqueo y teclado numérico propio. El teclado es de la app (no el del sistema) para que el
 * PIN no pase por teclados de terceros. Esta pantalla no muestra el nombre del último archivo ni la lista de
 * recientes: reemplaza por completo al contenido de la app mientras está bloqueada.
 *
 * Los dígitos escritos viven solo en memoria de esta pantalla (remember, no rememberSaveable): nunca se guardan
 * en el estado de la actividad ni se exponen a los lectores de pantalla (solo se anuncia cuántos hay).
 */

/** Fila de puntos: uno relleno por dígito escrito; siempre al menos [minimo] huecos. */
@Composable
fun PuntosPin(escritos: Int, minimo: Int = ValidadorPin.LARGO_MINIMO, modifier: Modifier = Modifier) {
    val total = maxOf(minimo, escritos)
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .testTag("puntos_pin")
            .clearAndSetSemantics { contentDescription = descripcionDigitos(escritos) },
    ) {
        for (i in 0 until total) {
            val lleno = i < escritos
            Box(
                Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(if (lleno) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
            )
        }
    }
}

/**
 * Teclado numérico de 4 filas. [alDigito] recibe '0'..'9'; [alBorrar] y [alEntrar] son las acciones.
 * Cada tecla mide al menos 56 dp de alto (zona táctil amplia). Con [habilitado] = false no responde.
 */
@Composable
fun TecladoPin(
    alDigito: (Char) -> Unit,
    alBorrar: () -> Unit,
    alEntrar: () -> Unit,
    habilitado: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier.widthIn(max = 320.dp).fillMaxWidth()) {
        for (fila in FILAS_TECLADO_PIN) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                for (tecla in fila) {
                    val esDigito = tecla.length == 1
                    val etiqueta = when (tecla) {
                        "BORRAR" -> "Borrar"
                        "ENTRAR" -> "Entrar"
                        else -> tecla
                    }
                    val etiquetaProp = when (tecla) {
                        "BORRAR" -> "tecla_borrar"
                        "ENTRAR" -> "tecla_entrar"
                        else -> "tecla_$tecla"
                    }
                    OutlinedButton(
                        onClick = {
                            when (tecla) {
                                "BORRAR" -> alBorrar()
                                "ENTRAR" -> alEntrar()
                                else -> alDigito(tecla[0])
                            }
                        },
                        enabled = habilitado,
                        shape = RoundedCornerShape(4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 56.dp)
                            .testTag(etiquetaProp),
                    ) {
                        Text(
                            etiqueta,
                            style = if (esDigito) MaterialTheme.typography.titleLarge else MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Pantalla de bloqueo.
 *
 * @param mensaje último resultado (por ejemplo "PIN incorrecto..."), o `null`.
 * @param esperaHastaMs instante (reloj [ahora]) en que termina la espera por intentos fallidos; 0 si no hay.
 * @param ahora reloj monotónico; se inyecta para las pruebas.
 * @param verificando `true` mientras se comprueba un PIN (el teclado se deshabilita).
 * @param huellaDisponible si se ofrece el botón de huella.
 * @param alConfirmar recibe el PIN escrito; la pantalla borra lo escrito de inmediato.
 */
@Composable
fun PantallaBloqueo(
    mensaje: String?,
    esperaHastaMs: Long,
    verificando: Boolean,
    huellaDisponible: Boolean,
    alConfirmar: (String) -> Unit,
    alHuella: () -> Unit,
    modifier: Modifier = Modifier,
    ahora: () -> Long = { SystemClock.elapsedRealtime() },
) {
    var digitos by remember { mutableStateOf("") }
    // Reloj de la cuenta regresiva: solo late mientras hay una espera.
    val instante by produceState(initialValue = ahora(), esperaHastaMs) {
        while (true) {
            value = ahora()
            if (esperaHastaMs <= value) break
            delay(250L)
        }
    }
    val faltan = (esperaHastaMs - instante).coerceAtLeast(0L)
    val enEspera = faltan > 0L
    val teclado = !enEspera && !verificando

    Surface(modifier = modifier.fillMaxSize().testTag("pantalla_bloqueo"), color = MaterialTheme.colorScheme.background) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
        ) {
            LogoGafas(modifier = Modifier.size(width = 128.dp, height = 56.dp))
            Spacer(Modifier.height(8.dp))
            Text(
                "Visor de Texto",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                "Escribe tu PIN para continuar",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("bloqueo_instruccion"),
            )
            Spacer(Modifier.height(16.dp))
            PuntosPin(escritos = digitos.length)
            Spacer(Modifier.height(8.dp))
            // Aviso de resultado o de espera; se anuncia a los lectores de pantalla cuando cambia.
            val aviso = if (enEspera) textoEsperaPin(faltan) else mensaje
            Box(Modifier.heightIn(min = 48.dp).semantics { liveRegion = LiveRegionMode.Polite }, contentAlignment = Alignment.Center) {
                if (aviso != null) {
                    Text(
                        aviso,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("bloqueo_mensaje"),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            TecladoPin(
                alDigito = { if (teclado) digitos = agregarDigito(digitos, it, ValidadorPin.LARGO_MAXIMO) },
                alBorrar = { if (teclado) digitos = borrarUltimo(digitos) },
                alEntrar = {
                    if (teclado && digitos.length >= ValidadorPin.LARGO_MINIMO) {
                        val pin = digitos
                        digitos = ""
                        alConfirmar(pin)
                    }
                },
                habilitado = teclado,
            )
            if (huellaDisponible) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = alHuella,
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier.widthIn(max = 320.dp).fillMaxWidth().heightIn(min = 48.dp).testTag("boton_huella"),
                ) { Text("Usar huella") }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                TEXTO_OLVIDE_PIN,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 320.dp).testTag("bloqueo_olvide"),
            )
        }
    }
}
