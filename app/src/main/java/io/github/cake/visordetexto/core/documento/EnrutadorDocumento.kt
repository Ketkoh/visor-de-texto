package io.github.cake.visordetexto.core.documento

import io.github.cake.visordetexto.core.documento.lectores.LectorCsv
import io.github.cake.visordetexto.core.documento.lectores.LectorDocx
import io.github.cake.visordetexto.core.documento.lectores.LectorHtml
import io.github.cake.visordetexto.core.documento.lectores.LectorJson
import io.github.cake.visordetexto.core.documento.lectores.LectorMarkdown
import io.github.cake.visordetexto.core.documento.lectores.LectorOdt

/** Tope para mostrar DOCX, ODT y HTML con formato: 20 MiB. */
const val LIMITE_VISTA_OFICINA_BYTES: Long = 20L * 1024 * 1024

/** Tope para mostrar CSV y JSON con formato: 5 MiB. */
const val LIMITE_VISTA_DATOS_BYTES: Long = 5L * 1024 * 1024

/** Tope para mostrar Markdown con formato: 1 MiB. */
const val LIMITE_VISTA_MARKDOWN_BYTES: Long = 1L * 1024 * 1024

/** Pantalla que corresponde a un archivo al abrirlo. */
enum class VistaDestino {
    /** Visor de PDF por páginas. */
    PDF,

    /** Vista de bloques (documento leído con formato). */
    BLOQUES,

    /** Visor de texto por ventanas. */
    TEXTO,

    /** Demasiado grande para mostrarlo con formato; se ofrece abrirlo como texto. */
    DEMASIADO_GRANDE,
}

/**
 * Decide qué pantalla usar. Un tamaño igual al tope todavía entra; un byte más no.
 * DOCX, ODT y HTML por encima de su tope dan [VistaDestino.DEMASIADO_GRANDE]; MD, CSV y JSON por
 * encima del suyo van a [VistaDestino.TEXTO]. TXT, RTF (aún sin lector) y `null` van a texto.
 *
 * @param formato formato detectado, o `null` si no se pudo determinar.
 * @param tamano tamaño del archivo en bytes (0 si se desconoce; los lectores aplican sus propios límites).
 */
fun decidirVista(formato: FormatoDocumento?, tamano: Long): VistaDestino = when (formato) {
    FormatoDocumento.PDF -> VistaDestino.PDF
    FormatoDocumento.DOCX, FormatoDocumento.ODT, FormatoDocumento.HTML ->
        if (tamano <= LIMITE_VISTA_OFICINA_BYTES) VistaDestino.BLOQUES else VistaDestino.DEMASIADO_GRANDE
    FormatoDocumento.CSV, FormatoDocumento.JSON ->
        if (tamano <= LIMITE_VISTA_DATOS_BYTES) VistaDestino.BLOQUES else VistaDestino.TEXTO
    FormatoDocumento.MD ->
        if (tamano <= LIMITE_VISTA_MARKDOWN_BYTES) VistaDestino.BLOQUES else VistaDestino.TEXTO
    FormatoDocumento.TXT, FormatoDocumento.RTF, null -> VistaDestino.TEXTO
}

/** Formatos a los que se puede convertir un documento abierto desde [origen] (vacía si no hay conversión). */
fun opcionesConversion(origen: FormatoDocumento): List<FormatoDocumento> = when (origen) {
    FormatoDocumento.DOCX, FormatoDocumento.ODT ->
        listOf(FormatoDocumento.TXT, FormatoDocumento.MD, FormatoDocumento.PDF)
    FormatoDocumento.HTML, FormatoDocumento.CSV, FormatoDocumento.JSON ->
        listOf(FormatoDocumento.TXT, FormatoDocumento.MD)
    FormatoDocumento.MD -> listOf(FormatoDocumento.TXT)
    FormatoDocumento.TXT, FormatoDocumento.RTF, FormatoDocumento.PDF -> emptyList()
}

/** Extensión de archivo (sin punto) de cada formato. */
fun extensionDe(formato: FormatoDocumento): String = when (formato) {
    FormatoDocumento.TXT -> "txt"
    FormatoDocumento.MD -> "md"
    FormatoDocumento.HTML -> "html"
    FormatoDocumento.CSV -> "csv"
    FormatoDocumento.JSON -> "json"
    FormatoDocumento.RTF -> "rtf"
    FormatoDocumento.DOCX -> "docx"
    FormatoDocumento.ODT -> "odt"
    FormatoDocumento.PDF -> "pdf"
}

private val CARACTERES_INVALIDOS = Regex("""[/\\:*?"<>|\u0000-\u001F]""")

/**
 * Nombre sugerido para el archivo convertido: quita la última extensión de [nombreOriginal], cambia
 * por `_` los caracteres `/ \ : * ? " < > |` (y los de control) y agrega la extensión de [destino].
 * Sin nombre (o con un nombre que queda vacío) usa "documento".
 */
fun nombreSalida(nombreOriginal: String?, destino: FormatoDocumento): String {
    val sinExtension = nombreOriginal?.let {
        val punto = it.lastIndexOf('.')
        if (punto >= 0) it.substring(0, punto) else it
    }.orEmpty()
    val limpio = CARACTERES_INVALIDOS.replace(sinExtension, "_").trim()
    val base = if (limpio.isEmpty()) "documento" else limpio
    return base + "." + extensionDe(destino)
}

/** Lector de [formato], o `null` si todavía no hay lector (TXT, RTF, PDF). Cada llamada crea uno nuevo. */
fun lectorPara(formato: FormatoDocumento?): LectorDocumento? = when (formato) {
    FormatoDocumento.DOCX -> LectorDocx()
    FormatoDocumento.ODT -> LectorOdt()
    FormatoDocumento.HTML -> LectorHtml()
    FormatoDocumento.CSV -> LectorCsv()
    FormatoDocumento.JSON -> LectorJson()
    FormatoDocumento.MD -> LectorMarkdown()
    FormatoDocumento.TXT, FormatoDocumento.RTF, FormatoDocumento.PDF, null -> null
}

/** Mensaje en español para el usuario según el motivo del fallo de lectura. */
fun mensajeParaError(codigo: CodigoError): String = when (codigo) {
    CodigoError.DANADO -> "El archivo está dañado o no se pudo leer"
    CodigoError.CIFRADO -> "El archivo está protegido con contraseña"
    CodigoError.LIMITE_EXCEDIDO -> "El archivo supera los límites de seguridad de la aplicación"
    CodigoError.NO_SOPORTADO -> "Formato no compatible"
}
