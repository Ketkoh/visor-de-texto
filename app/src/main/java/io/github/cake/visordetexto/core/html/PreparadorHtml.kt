package io.github.cake.visordetexto.core.html

import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.documento.lectores.ResultadoTexto
import io.github.cake.visordetexto.core.documento.lectores.leerTexto
import java.io.ByteArrayInputStream

/** Tamaño máximo de HTML que se ofrece en la vista de página (5 MiB). */
const val HTML_TOPE_VISTA_PAGINA: Int = 5 * 1024 * 1024

/** Política CSP que se inserta al inicio del documento (reducción de riesgo, K-50). */
const val HTML_POLITICA_CSP: String =
    "default-src 'none'; img-src data:; style-src 'unsafe-inline'; font-src data:; " +
        "media-src 'none'; frame-src 'none'; form-action 'none'; base-uri 'none'"

/**
 * Elementos del HTML que la vista de página no mostrará o no ejecutará.
 *
 * @property scripts etiquetas `<script>` (no se ejecutan).
 * @property recursosExternos recursos con ruta distinta de `data:` que no se cargan: imágenes
 *   (`src`, `srcset`), hojas de estilo, `iframe`, `embed`, `object data`, `video`, `audio`,
 *   `source`, y los `url()` y `@import` de CSS. Es un conteo aproximado, no un análisis completo.
 * @property formularios etiquetas `<form>` (no se envían).
 */
data class AvisosHtmlPagina(
    val scripts: Int = 0,
    val recursosExternos: Int = 0,
    val formularios: Int = 0,
)

/** Resultado de preparar un HTML para la vista de página. */
sealed interface HtmlPreparado {
    /** HTML listo para cargar, con la CSP insertada, y lo que no se mostrará. */
    data class Listo(val html: String, val avisos: AvisosHtmlPagina) : HtmlPreparado

    /** La vista de página no se ofrece; [motivo] está pensado para mostrarse al usuario. */
    data class NoDisponible(val motivo: String) : HtmlPreparado
}

private val HTML_OPCIONES = setOf(RegexOption.IGNORE_CASE)

private val HTML_RE_HTTP_EQUIV = Regex("(?<![\\w-])http-equiv(?=[\\s=/>])", HTML_OPCIONES)
private val HTML_RE_BASE = Regex("<base(?=[\\s/>])", HTML_OPCIONES)
private val HTML_RE_SCRIPT = Regex("<script(?=[\\s/>])", HTML_OPCIONES)
private val HTML_RE_FORM = Regex("<form(?=[\\s/>])", HTML_OPCIONES)
private val HTML_RE_ESTILO = Regex("(?<![\\w-])rel\\s*=\\s*[\"']?[^\"'>]*stylesheet", HTML_OPCIONES)
private val HTML_RE_URL_CSS = Regex("url\\(\\s*([\"']?)\\s*([^)\"']*)", HTML_OPCIONES)
private val HTML_RE_IMPORT = Regex("@import(?![\\w-])", HTML_OPCIONES)

private val HTML_META_CSP = "<meta http-equiv=\"Content-Security-Policy\" content=\"$HTML_POLITICA_CSP\">"

/** Pares (etiqueta, atributos que cargan recursos) que se cuentan como recursos externos. */
private val HTML_ATRIBUTOS_RECURSO: List<Pair<String, List<String>>> = listOf(
    "img" to listOf("src", "srcset"),
    "iframe" to listOf("src"),
    "embed" to listOf("src"),
    "object" to listOf("data"),
    "video" to listOf("src", "poster"),
    "audio" to listOf("src"),
    "source" to listOf("src", "srcset"),
)

/**
 * Prepara [bytes] de un archivo HTML para mostrarlo como página en un WebView aislado.
 *
 * Decodifica con el detector de codificación del proyecto (igual que `LectorHtml`; la etiqueta
 * `meta charset` se ignora porque el texto ya llega decodificado), neutraliza `http-equiv` y `<base>` y antepone una política CSP: siempre al inicio, tras los
 * espacios ASCII iniciales y un doctype opcional (sin saltar comentarios), sin buscar `<head>` (el analizador crea
 * el `html` y el `head` implícitos y deja el `meta` primero). No sanea el resto del HTML: la
 * contención real la dan la configuración del WebView y la CSP (reducción de riesgo, no una
 * garantía).
 *
 * @param tope tamaño máximo en bytes; si se supera, devuelve [HtmlPreparado.NoDisponible].
 */
fun prepararHtmlParaPagina(bytes: ByteArray, tope: Int = HTML_TOPE_VISTA_PAGINA): HtmlPreparado {
    if (bytes.size > tope) {
        return HtmlPreparado.NoDisponible(
            "Por reducción de riesgo, la vista de página solo se ofrece para HTML de hasta ${htmlTopeLegible(tope)}.",
        )
    }
    val texto = when (val r = leerTexto(ByteArrayInputStream(bytes), Limites())) {
        is ResultadoTexto.Texto -> r.texto
        is ResultadoTexto.Fallo ->
            return HtmlPreparado.NoDisponible("No se pudo leer el archivo como texto HTML.")
    }
    return try {
        val avisos = AvisosHtmlPagina(
            scripts = HTML_RE_SCRIPT.findAll(texto).count(),
            recursosExternos = htmlContarRecursosExternos(texto),
            formularios = HTML_RE_FORM.findAll(texto).count(),
        )
        // Neutralización lineal sobre todo el texto, sin interpretar etiquetas ni comillas: ningún
        // `http-equiv` queda activo (los nombres de atributo no aceptan entidades) y `<base` deja de serlo.
        val neutro = HTML_RE_BASE.replace(HTML_RE_HTTP_EQUIV.replace(texto, "data-k50-http-equiv"), "<k50-base")
        val corte = htmlPuntoDeInsercionCsp(neutro)
        HtmlPreparado.Listo(neutro.substring(0, corte) + HTML_META_CSP + neutro.substring(corte), avisos)
    } catch (e: StackOverflowError) {
        HtmlPreparado.NoDisponible("El HTML es demasiado complejo para la vista de página.")
    }
}

/**
 * Posición donde se inserta la CSP: tras los espacios iniciales y un doctype opcional que esté al
 * principio. No se saltan comentarios (los comentarios abruptos `<!-->`, `<!--->` o `--!>` se
 * interpretan distinto según el analizador); un comentario inicial antes del doctype hace que la
 * página pase a modo quirks, costo aceptado. Recorrido lineal, sin regex con grupos repetidos.
 */
private fun htmlPuntoDeInsercionCsp(html: String): Int {
    var i = 0
    // Solo espacio ASCII del HTML: un nbsp u otro espacio Unicode ya cuenta como texto para el analizador.
    while (i < html.length && (html[i] == ' ' || html[i] == '\t' || html[i] == '\n' || html[i] == '\u000C' || html[i] == '\r')) i++
    if (html.startsWith("<!doctype", i, ignoreCase = true)) {
        val fin = html.indexOf('>', i)
        if (fin >= 0) return fin + 1
    }
    return i
}

private fun htmlTopeLegible(tope: Int): String {
    val mib = 1024 * 1024
    return if (tope >= mib && tope % mib == 0) "${tope / mib} MiB" else "$tope bytes"
}

/**
 * Recorre en una sola pasada las etiquetas `<nombre ...>` respetando comillas en los atributos.
 * Si una etiqueta queda sin cerrar hasta el final del texto se detiene (el analizador tampoco la
 * trata como etiqueta), lo que mantiene el costo lineal.
 */
private fun htmlEtiquetas(html: String, nombre: String): List<IntRange> {
    val resultado = ArrayList<IntRange>()
    val inicio = Regex("<$nombre(?=[\\s/>])", HTML_OPCIONES)
    var desde = 0
    for (m in inicio.findAll(html)) {
        if (m.range.first < desde) continue
        var i = m.range.last + 1
        var fin = -1
        while (i < html.length) {
            val c = html[i]
            if (c == '"' || c == '\'') {
                val cierre = html.indexOf(c, i + 1)
                if (cierre < 0) return resultado
                i = cierre + 1
            } else if (c == '>') {
                fin = i
                break
            } else {
                i++
            }
        }
        if (fin < 0) return resultado
        resultado.add(m.range.first..fin)
        desde = fin + 1
    }
    return resultado
}

private fun htmlContarRecursosExternos(html: String): Int {
    var n = 0
    for ((etiqueta, atributos) in HTML_ATRIBUTOS_RECURSO) {
        for (r in htmlEtiquetas(html, etiqueta)) {
            val tag = html.substring(r.first, r.last + 1)
            if (atributos.any { htmlEsExterno(htmlAtributo(it, tag)) }) n++
        }
    }
    for (r in htmlEtiquetas(html, "link")) {
        val tag = html.substring(r.first, r.last + 1)
        if (HTML_RE_ESTILO.containsMatchIn(tag) && htmlEsExterno(htmlAtributo("href", tag))) n++
    }
    for (m in HTML_RE_URL_CSS.findAll(html)) if (htmlEsExterno(m.groupValues[2].trim())) n++
    n += HTML_RE_IMPORT.findAll(html).count()
    return n
}

private fun htmlAtributo(nombre: String, etiqueta: String): String? {
    val re = Regex("(?<![\\w-])$nombre\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))", HTML_OPCIONES)
    val g = re.find(etiqueta)?.groupValues ?: return null
    return (g[1].ifEmpty { g[2] }.ifEmpty { g[3] }).trim()
}

private fun htmlEsExterno(valor: String?): Boolean =
    !valor.isNullOrEmpty() && !valor.startsWith("data:", ignoreCase = true) && !valor.startsWith("#")
