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
 * @property recursosExternos imágenes y hojas de estilo con ruta http, https, relativa u otra
 *   distinta de `data:` (no se cargan).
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
private val HTML_RE_HEAD = Regex("<head(?=[\\s/>])[^>]*>", HTML_OPCIONES)
private val HTML_RE_HTML = Regex("<html(?=[\\s/>])[^>]*>", HTML_OPCIONES)
private val HTML_RE_DOCTYPE = Regex("^\\s*<!doctype[^>]*>", HTML_OPCIONES)
private val HTML_RE_BASE = Regex("<base(?=[\\s/>])[^>]*>", HTML_OPCIONES)
private val HTML_RE_META = Regex("<meta(?=[\\s/>])[^>]*>", HTML_OPCIONES)
private val HTML_RE_REFRESH = Regex("http-equiv\\s*=\\s*[\"']?\\s*refresh", HTML_OPCIONES)
private val HTML_RE_SCRIPT = Regex("<script(?=[\\s/>])", HTML_OPCIONES)
private val HTML_RE_FORM = Regex("<form(?=[\\s/>])", HTML_OPCIONES)
private val HTML_RE_IMG = Regex("<img(?=[\\s/>])[^>]*>", HTML_OPCIONES)
private val HTML_RE_LINK = Regex("<link(?=[\\s/>])[^>]*>", HTML_OPCIONES)
private val HTML_RE_SRC = Regex("(?<![\\w-])src\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))", HTML_OPCIONES)
private val HTML_RE_HREF = Regex("(?<![\\w-])href\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))", HTML_OPCIONES)
private val HTML_RE_ESTILO = Regex("(?<![\\w-])rel\\s*=\\s*[\"']?[^\"'>]*stylesheet", HTML_OPCIONES)

private val HTML_META_CSP = "<meta http-equiv=\"Content-Security-Policy\" content=\"$HTML_POLITICA_CSP\">"

/**
 * Prepara [bytes] de un archivo HTML para mostrarlo como página en un WebView aislado.
 *
 * Decodifica con el detector de codificación del proyecto (igual que `LectorHtml`; la etiqueta
 * `meta charset` se ignora porque el texto ya llega decodificado), quita las etiquetas `<base>` y
 * `<meta http-equiv="refresh">` e inserta al principio una política CSP. No sanea el resto del
 * HTML: la contención real la dan la configuración del WebView y la CSP (reducción de riesgo,
 * no una garantía).
 *
 * @param tope tamaño máximo en bytes; si se supera, devuelve [HtmlPreparado.NoDisponible].
 */
fun prepararHtmlParaPagina(bytes: ByteArray, tope: Int = HTML_TOPE_VISTA_PAGINA): HtmlPreparado {
    if (bytes.size > tope) {
        return HtmlPreparado.NoDisponible(
            "Por reducción de riesgo, la vista de página solo se ofrece para HTML de hasta 5 MiB.",
        )
    }
    val texto = when (val r = leerTexto(ByteArrayInputStream(bytes), Limites())) {
        is ResultadoTexto.Texto -> r.texto
        is ResultadoTexto.Fallo ->
            return HtmlPreparado.NoDisponible("No se pudo leer el archivo como texto HTML.")
    }
    val avisos = AvisosHtmlPagina(
        scripts = HTML_RE_SCRIPT.findAll(texto).count(),
        recursosExternos = htmlContarRecursosExternos(texto),
        formularios = HTML_RE_FORM.findAll(texto).count(),
    )
    var html = HTML_RE_BASE.replace(texto, "")
    html = HTML_RE_META.replace(html) { m ->
        if (HTML_RE_REFRESH.containsMatchIn(m.value)) "" else m.value
    }
    return HtmlPreparado.Listo(htmlInsertarCsp(html), avisos)
}

private fun htmlInsertarCsp(html: String): String {
    HTML_RE_HEAD.find(html)?.let { m ->
        return html.substring(0, m.range.last + 1) + HTML_META_CSP + html.substring(m.range.last + 1)
    }
    HTML_RE_HTML.find(html)?.let { m ->
        return html.substring(0, m.range.last + 1) + "<head>$HTML_META_CSP</head>" +
            html.substring(m.range.last + 1)
    }
    // Sin <html> ni <head>: se antepone la política (tras un doctype, para no cambiar el modo de
    // renderizado); el navegador la ubica en un <head> implícito.
    val doctype = HTML_RE_DOCTYPE.find(html)
    val corte = if (doctype != null) doctype.range.last + 1 else 0
    return html.substring(0, corte) + "<head>$HTML_META_CSP</head>" + html.substring(corte)
}

private fun htmlContarRecursosExternos(html: String): Int {
    var n = 0
    for (m in HTML_RE_IMG.findAll(html)) {
        if (htmlEsExterno(htmlAtributo(HTML_RE_SRC, m.value))) n++
    }
    for (m in HTML_RE_LINK.findAll(html)) {
        if (HTML_RE_ESTILO.containsMatchIn(m.value) && htmlEsExterno(htmlAtributo(HTML_RE_HREF, m.value))) n++
    }
    return n
}

private fun htmlAtributo(re: Regex, etiqueta: String): String? {
    val g = re.find(etiqueta)?.groupValues ?: return null
    return (g[1].ifEmpty { g[2] }.ifEmpty { g[3] }).trim()
}

private fun htmlEsExterno(valor: String?): Boolean =
    !valor.isNullOrEmpty() && !valor.startsWith("data:", ignoreCase = true)
