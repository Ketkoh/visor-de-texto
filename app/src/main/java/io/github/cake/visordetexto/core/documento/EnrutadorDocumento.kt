package io.github.cake.visordetexto.core.documento

import io.github.cake.visordetexto.core.documento.lectores.LectorCsv
import io.github.cake.visordetexto.core.documento.lectores.LectorDocx
import io.github.cake.visordetexto.core.documento.lectores.LectorEpub
import io.github.cake.visordetexto.core.documento.lectores.LectorHtml
import io.github.cake.visordetexto.core.documento.lectores.LectorJson
import io.github.cake.visordetexto.core.documento.lectores.LectorMarkdown
import io.github.cake.visordetexto.core.documento.lectores.LectorOdp
import io.github.cake.visordetexto.core.documento.lectores.LectorOds
import io.github.cake.visordetexto.core.documento.lectores.LectorOdt
import io.github.cake.visordetexto.core.documento.lectores.LectorPptx
import io.github.cake.visordetexto.core.documento.lectores.LectorRtf
import io.github.cake.visordetexto.core.documento.lectores.LectorXlsx
import io.github.cake.visordetexto.core.documento.lectores.LectorXml
import io.github.cake.visordetexto.core.documento.lectores.LectorZip

/** Tope para mostrar DOCX, ODT, RTF, HTML, XLSX, ODS, PPTX, ODP y EPUB con formato: 20 MiB. */
const val LIMITE_VISTA_OFICINA_BYTES: Long = 20L * 1024 * 1024

/**
 * Tope para mostrar un ZIP como lista de archivos: 2 GiB. LectorZip lee en flujo y solo guarda los
 * últimos 16 MiB (donde está el directorio central), así que el tope acota el tiempo de lectura, no la memoria.
 */
const val LIMITE_VISTA_ZIP_BYTES: Long = 2L * 1024 * 1024 * 1024

/** Tope para mostrar CSV, JSON y XML con formato: 5 MiB. */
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
 * DOCX, ODT, RTF, HTML, XLSX, ODS, PPTX, ODP y EPUB (tope 20 MiB) y ZIP (tope 2 GiB) por encima de su tope
 * dan [VistaDestino.DEMASIADO_GRANDE]; MD (1 MiB), CSV, JSON y XML (5 MiB) por encima del suyo van a
 * [VistaDestino.TEXTO]. TXT y `null` van a texto.
 *
 * Si [lectorPara] devuelve `null` para el formato (por ejemplo, mientras un formato nuevo no tenga
 * lector), el documento se abre como texto en el visor de texto.
 *
 * @param formato formato detectado, o `null` si no se pudo determinar.
 * @param tamano tamaño del archivo en bytes. 0 significa "desconocido": MD, CSV, JSON y XML van entonces
 * a texto (lectura por ventanas, segura sin conocer el tamaño); los demás formatos con formato siguen a
 * bloques y sus lectores aplican sus propios límites.
 */
fun decidirVista(formato: FormatoDocumento?, tamano: Long): VistaDestino = when (formato) {
    FormatoDocumento.PDF -> VistaDestino.PDF
    FormatoDocumento.DOCX, FormatoDocumento.ODT, FormatoDocumento.HTML, FormatoDocumento.RTF,
    FormatoDocumento.XLSX, FormatoDocumento.ODS, FormatoDocumento.PPTX, FormatoDocumento.ODP, FormatoDocumento.EPUB ->
        if (tamano <= LIMITE_VISTA_OFICINA_BYTES) VistaDestino.BLOQUES else VistaDestino.DEMASIADO_GRANDE
    FormatoDocumento.ZIP ->
        if (tamano <= LIMITE_VISTA_ZIP_BYTES) VistaDestino.BLOQUES else VistaDestino.DEMASIADO_GRANDE
    FormatoDocumento.CSV, FormatoDocumento.JSON, FormatoDocumento.XML ->
        if (tamano in 1..LIMITE_VISTA_DATOS_BYTES) VistaDestino.BLOQUES else VistaDestino.TEXTO
    FormatoDocumento.MD ->
        if (tamano in 1..LIMITE_VISTA_MARKDOWN_BYTES) VistaDestino.BLOQUES else VistaDestino.TEXTO
    FormatoDocumento.TXT, null -> VistaDestino.TEXTO
}

/** Formatos a los que se puede convertir un documento abierto desde [origen] (vacía si no hay conversión). */
fun opcionesConversion(origen: FormatoDocumento): List<FormatoDocumento> = when (origen) {
    FormatoDocumento.DOCX, FormatoDocumento.ODT ->
        listOf(FormatoDocumento.TXT, FormatoDocumento.MD, FormatoDocumento.PDF)
    FormatoDocumento.HTML, FormatoDocumento.CSV, FormatoDocumento.JSON, FormatoDocumento.RTF,
    FormatoDocumento.XLSX, FormatoDocumento.ODS, FormatoDocumento.PPTX, FormatoDocumento.ODP,
    FormatoDocumento.XML, FormatoDocumento.ZIP, FormatoDocumento.EPUB ->
        listOf(FormatoDocumento.TXT, FormatoDocumento.MD)
    FormatoDocumento.MD -> listOf(FormatoDocumento.TXT)
    FormatoDocumento.TXT, FormatoDocumento.PDF -> emptyList()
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
    FormatoDocumento.XLSX -> "xlsx"
    FormatoDocumento.ODS -> "ods"
    FormatoDocumento.PPTX -> "pptx"
    FormatoDocumento.ODP -> "odp"
    FormatoDocumento.XML -> "xml"
    FormatoDocumento.ZIP -> "zip"
    FormatoDocumento.EPUB -> "epub"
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

/** Lector de [formato], o `null` si no hay lector (TXT y PDF tienen visor propio). Cada llamada crea uno nuevo. */
fun lectorPara(formato: FormatoDocumento?): LectorDocumento? = when (formato) {
    FormatoDocumento.DOCX -> LectorDocx()
    FormatoDocumento.ODT -> LectorOdt()
    FormatoDocumento.HTML -> LectorHtml()
    FormatoDocumento.CSV -> LectorCsv()
    FormatoDocumento.JSON -> LectorJson()
    FormatoDocumento.MD -> LectorMarkdown()
    FormatoDocumento.RTF -> LectorRtf()
    FormatoDocumento.XLSX -> LectorXlsx()
    FormatoDocumento.ODS -> LectorOds()
    FormatoDocumento.PPTX -> LectorPptx()
    FormatoDocumento.ODP -> LectorOdp()
    FormatoDocumento.XML -> LectorXml()
    FormatoDocumento.ZIP -> LectorZip()
    FormatoDocumento.EPUB -> LectorEpub()
    FormatoDocumento.TXT, FormatoDocumento.PDF, null -> null
}

/** Mensaje en español para el usuario según el motivo del fallo de lectura. */
fun mensajeParaError(codigo: CodigoError): String = when (codigo) {
    CodigoError.DANADO -> "El archivo está dañado o no se pudo leer"
    CodigoError.CIFRADO -> "El archivo está protegido (contraseña o DRM) y no se puede abrir"
    CodigoError.LIMITE_EXCEDIDO -> "El archivo supera los límites de la aplicación"
    CodigoError.NO_SOPORTADO -> "Formato no compatible"
}

/** Máximo de columnas que se muestran por tabla. */
const val MAX_COLUMNAS_TABLA: Int = 100

/** Máximo de caracteres por línea en un bloque de código; las más largas se cortan en trozos de este tamaño. */
const val MAX_CARACTERES_LINEA_CODIGO: Int = 2_000

/** Líneas de código que caben en una fila de la vista. */
const val LINEAS_POR_FILA_CODIGO: Int = 100

/**
 * Fila de la vista de bloques ya preparada fuera del hilo principal. Cada tabla y cada bloque de
 * código se reparte en varias filas que comparten el mismo [grupo] (el mismo desplazamiento horizontal).
 */
sealed interface FilaPreparada {
    /** Un bloque que se dibuja tal cual. */
    class DeBloque(val bloque: Bloque) : FilaPreparada

    /** Una fila de tabla con como máximo [MAX_COLUMNAS_TABLA] columnas. */
    class DeTabla(
        val celdas: List<Celda>,
        val columnas: Int,
        val encabezado: Boolean,
        val grupo: Int,
    ) : FilaPreparada

    /** Un tramo de un bloque de código. */
    class DeCodigo(val texto: String, val grupo: Int) : FilaPreparada

    /** Línea previa a una tabla recortada: "Se muestran 100 de N columnas". */
    class AvisoColumnas(val texto: String) : FilaPreparada
}

/** Texto de la línea que avisa que una tabla se recortó. */
fun textoColumnasRecortadas(total: Int): String = "Se muestran $MAX_COLUMNAS_TABLA de $total columnas"

/**
 * Reparte [texto] en filas de hasta [lineasPorFila] líneas, cortando en trozos de [maxLinea]
 * caracteres las líneas más largas (sin partir un par sustituto). No usa split ni join de todo el texto.
 * Siempre devuelve al menos una fila.
 */
fun trocearCodigo(
    texto: String,
    maxLinea: Int = MAX_CARACTERES_LINEA_CODIGO,
    lineasPorFila: Int = LINEAS_POR_FILA_CODIGO,
): List<String> {
    val tope = maxLinea.coerceAtLeast(2)
    val porFila = lineasPorFila.coerceAtLeast(1)
    val filas = ArrayList<String>()
    val sb = StringBuilder()
    var lineasEnFila = 0
    var i = 0
    val n = texto.length
    while (true) {
        val salto = texto.indexOf('\n', i)
        val ultima = salto < 0
        val fin = if (ultima) n else salto
        var p = i
        do {
            var q = minOf(p + tope, fin)
            if (q < fin && Character.isHighSurrogate(texto[q - 1]) && Character.isLowSurrogate(texto[q])) q--
            if (lineasEnFila == porFila) {
                filas.add(sb.toString())
                sb.setLength(0)
                lineasEnFila = 0
            }
            if (lineasEnFila > 0) sb.append('\n')
            sb.append(texto, p, q)
            lineasEnFila++
            p = q
        } while (p < fin)
        if (ultima) break
        i = fin + 1
    }
    filas.add(sb.toString())
    return filas
}

/** Prepara las filas de la vista de bloques de [documento]. Pensada para correr fuera del hilo principal. */
fun prepararFilas(documento: Documento): List<FilaPreparada> {
    val filas = ArrayList<FilaPreparada>(documento.bloques.size)
    var grupo = 0
    for (b in documento.bloques) {
        when (b) {
            is Tabla -> {
                val total = b.filas.maxOfOrNull { it.size } ?: 0
                val columnas = minOf(total, MAX_COLUMNAS_TABLA)
                if (total > MAX_COLUMNAS_TABLA) filas.add(FilaPreparada.AvisoColumnas(textoColumnasRecortadas(total)))
                val g = grupo++
                b.filas.forEachIndexed { i, f ->
                    filas.add(
                        FilaPreparada.DeTabla(
                            if (f.size > columnas) f.subList(0, columnas) else f,
                            columnas,
                            b.primeraFilaEsEncabezado && i == 0,
                            g,
                        ),
                    )
                }
            }
            is BloqueCodigo -> {
                val g = grupo++
                for (t in trocearCodigo(b.texto)) filas.add(FilaPreparada.DeCodigo(t, g))
            }
            else -> filas.add(FilaPreparada.DeBloque(b))
        }
    }
    return filas
}