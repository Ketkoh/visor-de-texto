package io.github.cake.visordetexto.ui

/*
 * K-51: datos y lógica pura de la pantalla "Acerca de" (sin android.* ni androidx.*, se prueba con JUnit local).
 */

/** Carpeta de assets donde están los textos completos de las licencias. */
const val CARPETA_LICENCIAS = "licencias"

/** Dirección del código fuente, mostrada como texto en "Acerca de". */
const val URL_CODIGO_FUENTE = "https://github.com/Ketkoh/visor-de-texto"

/** Frase de identidad de la app. */
const val FRASE_ACERCA_DE =
    "Lector y convertidor de documentos para Android. Gratuito, sin anuncios y sin acceso a Internet."

/** Autores de la app. */
const val TEXTO_AUTORES = "Camilo y Kevin"

/** Nota sobre el uso de inteligencia artificial en el desarrollo. */
const val NOTA_ASISTENCIA_IA = "Desarrollado con asistencia de inteligencia artificial."

/** Licencia de la app. */
const val TEXTO_LICENCIA_APP = "Software libre bajo la GNU AGPL-3.0"

/** Archivo (dentro de [CARPETA_LICENCIAS]) con el texto de la licencia de la app. */
const val ASSET_LICENCIA_APP = "AGPL-3.0.txt"

/** Mensaje cuando no se puede leer el texto de una licencia. */
const val MENSAJE_LICENCIA_NO_DISPONIBLE = "No se pudo cargar el texto de la licencia."

/**
 * Componente de terceros que se distribuye con la app.
 *
 * @property nombre nombre mostrado.
 * @property detalle titular o alcance (quién lo publica o qué incluye).
 * @property licencia nombre corto de la licencia.
 * @property asset archivo con el texto completo, dentro de [CARPETA_LICENCIAS].
 */
data class ComponenteLicencia(
    val nombre: String,
    val detalle: String,
    val licencia: String,
    val asset: String,
)

/** Componentes de terceros que se listan en "Acerca de", cada uno con su texto de licencia. */
val COMPONENTES_TERCEROS: List<ComponenteLicencia> = listOf(
    ComponenteLicencia(
        nombre = "Atkinson Hyperlegible",
        detalle = "Braille Institute of America",
        licencia = "SIL OFL 1.1",
        asset = "OFL-AtkinsonHyperlegible.txt",
    ),
    ComponenteLicencia(
        nombre = "commonmark-java 0.33.0",
        detalle = "Atlassian Pty Ltd",
        licencia = "BSD-2-Clause",
        asset = "commonmark-BSD-2-Clause.txt",
    ),
    ComponenteLicencia(
        nombre = "AndroidX, Jetpack Compose y Kotlin",
        detalle = "Google y JetBrains",
        licencia = "Apache-2.0",
        asset = "Apache-2.0.txt",
    ),
)

/** Todos los assets de licencia que usa la pantalla (la licencia de la app y los de terceros), sin repetir. */
fun assetsDeLicencias(): List<String> = (listOf(ASSET_LICENCIA_APP) + COMPONENTES_TERCEROS.map { it.asset }).distinct()

/** Ruta del asset de [archivo] para abrirlo con AssetManager. */
fun rutaAssetLicencia(archivo: String): String = "$CARPETA_LICENCIAS/$archivo"

/** Título mostrado para el asset [archivo] (la app o un componente); si no se conoce, el propio nombre. */
fun tituloDeLicencia(archivo: String): String =
    if (archivo == ASSET_LICENCIA_APP) "GNU AGPL-3.0" else COMPONENTES_TERCEROS.firstOrNull { it.asset == archivo }?.nombre ?: archivo

/** Texto de la línea de versión; con [version] nula o vacía no inventa un número. */
fun textoVersion(version: String?): String =
    if (version.isNullOrBlank()) "Versión no disponible" else "Versión $version"

/**
 * Divide el texto de una licencia en párrafos (separados por líneas en blanco) para mostrarlos sin crear un solo
 * bloque de texto enorme. Quita saltos de línea de Windows y descarta párrafos vacíos.
 */
fun dividirParrafos(texto: String): List<String> =
    texto.replace("\r\n", "\n").split(Regex("\n[ \t]*\n")).map { it.trimEnd('\n') }.filter { it.isNotBlank() }
