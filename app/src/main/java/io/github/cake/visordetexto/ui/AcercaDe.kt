package io.github.cake.visordetexto.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * K-51: pantalla "Acerca de" (identidad de la app, autores, licencias y componentes de terceros) y visor de
 * licencias que lee el texto completo desde assets/licencias. Atrás del sistema vuelve del visor a "Acerca de"
 * y de "Acerca de" a quien la abrió.
 */

/** Versión de la app leída del sistema (PackageManager); null si no se puede consultar. */
@Suppress("DEPRECATION")
private fun versionDelSistema(contexto: Context): String? =
    try {
        contexto.packageManager.getPackageInfo(contexto.packageName, 0).versionName
    } catch (e: Exception) {
        null
    }

/** Lee el texto completo de una licencia desde assets; null si el archivo no se puede leer. */
private suspend fun leerLicencia(contexto: Context, archivo: String): String? = withContext(Dispatchers.IO) {
    try {
        contexto.assets.open(rutaAssetLicencia(archivo)).bufferedReader(Charsets.UTF_8).use { it.readText() }
    } catch (e: Exception) {
        null
    }
}

/** Copia [url] al portapapeles del sistema. */
private fun copiarUrl(contexto: Context, url: String) {
    val gestor = contexto.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    gestor.setPrimaryClip(ClipData.newPlainText("Código fuente", url))
}

/** Abre [url] en el navegador (ACTION_VIEW con CATEGORY_BROWSABLE). Devuelve un mensaje si no hay app que lo abra. */
private fun abrirEnNavegador(contexto: Context, url: String): String? {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
    return try {
        contexto.startActivity(intent)
        null
    } catch (e: ActivityNotFoundException) {
        MENSAJE_SIN_APP_ENLACE
    } catch (e: SecurityException) {
        MENSAJE_SIN_APP_ENLACE
    }
}

/**
 * Pantalla "Acerca de". [alVolver] se llama al pulsar "Atrás" (botón o gesto del sistema) estando en la pantalla
 * principal; dentro del visor de licencia, Atrás vuelve a "Acerca de". El archivo de la licencia abierta se
 * conserva al rotar.
 */
@Composable
fun PantallaAcercaDe(alVolver: () -> Unit, modifier: Modifier = Modifier) {
    var licencia by rememberSaveable { mutableStateOf<String?>(null) }
    val atras: () -> Unit = { if (licencia != null) licencia = null else alVolver() }
    BackHandler(enabled = true, onBack = atras)

    val snackbar = remember { SnackbarHostState() }
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                val abierta = licencia
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                    TextButton(
                        onClick = atras,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("acerca_atras")
                            .semantics { contentDescription = if (abierta != null) "Atrás, volver a Acerca de" else "Atrás, volver al inicio" },
                    ) { Text("Atrás") }
                    Text(
                        if (abierta != null) tituloDeLicencia(abierta) else "Acerca de",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(start = 8.dp).semantics { heading() }.testTag("acerca_titulo"),
                    )
                }
                if (abierta != null) {
                    VisorLicencia(abierta)
                } else {
                    ContenidoAcercaDe(alVerLicencia = { licencia = it }, snackbar = snackbar)
                }
            }
            SnackbarHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp))
        }
    }
}

@Composable
private fun ContenidoAcercaDe(alVerLicencia: (String) -> Unit, snackbar: SnackbarHostState) {
    val contexto = LocalContext.current
    val alcance = rememberCoroutineScope()
    val version = remember(contexto) { versionDelSistema(contexto) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 8.dp)
            .testTag("acerca_contenido"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // K-52: encabezado con el logo y el nombre centrados.
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            LogoGafas(modifier = Modifier.size(width = 112.dp, height = 56.dp), color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(8.dp))
            Text("Visor de Texto", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.testTag("acerca_nombre"))
            Text(
                textoVersion(version),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("acerca_version"),
            )
            Spacer(Modifier.height(8.dp))
            Text(FRASE_ACERCA_DE, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        }

        // K-52: "Privacidad y permisos" se mudó aquí desde Herramientas: es información, no una herramienta.
        Seccion(TextosAyuda.PRIVACIDAD.titulo, ::dibujarCandado)
        Text(TextosAyuda.PRIVACIDAD.corto, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.testTag("acerca_privacidad"))
        Text(TextosAyuda.PRIVACIDAD.detalle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        RecuadroLimites(TextosAyuda.PRIVACIDAD.limites)

        Seccion("Autores")
        Text(TEXTO_AUTORES, style = MaterialTheme.typography.bodyLarge)
        Text(NOTA_ASISTENCIA_IA, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

        Seccion("Licencia")
        Text(TEXTO_LICENCIA_APP, style = MaterialTheme.typography.bodyLarge)
        BotonVerLicencia(
            descripcion = "Ver licencia GNU AGPL-3.0",
            etiqueta = "app",
            alPulsar = { alVerLicencia(ASSET_LICENCIA_APP) },
        )

        Seccion("Código fuente")
        SelectionContainer {
            Text(URL_CODIGO_FUENTE, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.testTag("acerca_url"))
        }
        OutlinedButton(
            onClick = {
                copiarUrl(contexto, URL_CODIGO_FUENTE)
                alcance.launch { snackbar.currentSnackbarData?.dismiss(); snackbar.showSnackbar("Enlace copiado") }
            },
            shape = RoundedCornerShape(4.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("acerca_copiar"),
        ) { Text("Copiar") }
        OutlinedButton(
            onClick = {
                val motivo = abrirEnNavegador(contexto, URL_CODIGO_FUENTE)
                if (motivo != null) alcance.launch { snackbar.currentSnackbarData?.dismiss(); snackbar.showSnackbar(motivo) }
            },
            shape = RoundedCornerShape(4.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("acerca_abrir_navegador"),
        ) { Text("Abrir en el navegador") }

        Seccion("Componentes de terceros")
        COMPONENTES_TERCEROS.forEach { c ->
            // K-52: cada componente en una tarjeta suave; "Ver licencia" pasa a botón de texto discreto.
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                    .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
            ) {
                Text(c.nombre, style = MaterialTheme.typography.titleMedium)
                Text("${c.detalle}, ${c.licencia}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                BotonVerLicencia(
                    descripcion = "Ver licencia de ${c.nombre}",
                    etiqueta = c.asset,
                    alPulsar = { alVerLicencia(c.asset) },
                )
            }
        }
        Spacer(Modifier.padding(bottom = 16.dp))
    }
}

@Composable
private fun Seccion(titulo: String, glifo: DibujoGlifo? = null) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = 16.dp).semantics(mergeDescendants = true) { heading() },
    ) {
        if (glifo != null) {
            Glifo(glifo, MaterialTheme.colorScheme.primary, tamano = 20.dp)
            Spacer(Modifier.width(8.dp))
        }
        Text(titulo, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun BotonVerLicencia(descripcion: String, etiqueta: String, alPulsar: () -> Unit) {
    TextButton(
        onClick = alPulsar,
        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 8.dp),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("ver_licencia_$etiqueta")
            .semantics { contentDescription = descripcion },
    ) { Text("Ver licencia") }
}

/** Visor del texto completo de una licencia: desplazable, monoespaciado y con selección de texto. */
@Composable
private fun VisorLicencia(archivo: String) {
    val contexto = LocalContext.current
    val texto by produceState<String?>(null, archivo) { value = leerLicencia(contexto, archivo) ?: MENSAJE_LICENCIA_NO_DISPONIBLE }
    val cargado = texto
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("visor_licencia"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (cargado != null) {
            SelectionContainer {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    dividirParrafos(cargado).forEach { p ->
                        Text(p, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }
    }
}
