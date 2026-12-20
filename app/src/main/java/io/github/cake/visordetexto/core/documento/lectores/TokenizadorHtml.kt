package io.github.cake.visordetexto.core.documento.lectores

/** Unidad léxica producida por [TokenizadorHtml]. */
internal sealed interface TokenHtml {
    /** Texto ya con las entidades decodificadas. */
    data class Texto(val texto: String) : TokenHtml

    /**
     * Etiqueta de apertura. [nombre] va en minúsculas. Solo se conservan los atributos
     * `href`, `alt` y `src` (ya decodificados); el resto se descarta.
     */
    class Apertura(val nombre: String, val href: String?, val alt: String?, val src: String? = null) : TokenHtml

    /** Etiqueta de cierre, con el nombre en minúsculas. */
    data class Cierre(val nombre: String) : TokenHtml
}

/**
 * Tokenizador de HTML tolerante, sin dependencias y lineal sobre el tamaño del texto.
 *
 * Reglas: etiquetas sin distinguir mayúsculas; atributos con comillas dobles, simples o sin comillas;
 * los comentarios, `<!DOCTYPE>` e instrucciones `<? ?>` se descartan; CDATA se entrega como texto; el
 * contenido de script, style y title es texto crudo hasta su primera etiqueta de cierre.
 * Un `<` que no inicia una etiqueta se trata como texto. Nunca lanza por contenido mal formado.
 */
internal class TokenizadorHtml(private val s: String) {
    private var pos = 0
    private var crudo: String? = null

    /** Devuelve el siguiente token o `null` al terminar. */
    fun siguiente(): TokenHtml? {
        while (pos < s.length) {
            val c = crudo
            if (c != null) {
                crudo = null
                val fin = buscarCierreCrudo(c)
                if (fin > pos) {
                    val t = s.substring(pos, fin)
                    pos = fin
                    return TokenHtml.Texto(if (c == "title") EntidadesHtml.decodificar(t) else t)
                }
                continue
            }
            val token = if (esInicioEtiqueta(pos)) etiqueta() else texto()
            if (token != null) return token
        }
        return null
    }

    private fun esInicioEtiqueta(j: Int): Boolean {
        if (s[j] != '<' || j + 1 >= s.length) return false
        val n = s[j + 1]
        return esLetra(n) || n == '!' || n == '?' || (n == '/' && j + 2 < s.length && esLetra(s[j + 2]))
    }

    private fun texto(): TokenHtml {
        var i = pos + 1
        var fin: Int
        while (true) {
            val j = s.indexOf('<', i)
            if (j < 0) {
                fin = s.length
                break
            }
            if (esInicioEtiqueta(j)) {
                fin = j
                break
            }
            i = j + 1
        }
        val t = s.substring(pos, fin)
        pos = fin
        return TokenHtml.Texto(EntidadesHtml.decodificar(t))
    }

    /** Procesa la construcción que empieza en [pos] (`<`). Devuelve `null` si no produce token. */
    private fun etiqueta(): TokenHtml? {
        val n = s[pos + 1]
        if (n == '!') {
            if (s.startsWith("<!--", pos)) {
                val e = s.indexOf("-->", pos + 4)
                pos = if (e < 0) s.length else e + 3
                return null
            }
            if (s.startsWith("<![CDATA[", pos)) {
                val e = s.indexOf("]]>", pos + 9)
                val texto = s.substring(pos + 9, if (e < 0) s.length else e)
                pos = if (e < 0) s.length else e + 3
                return if (texto.isEmpty()) null else TokenHtml.Texto(texto)
            }
            return saltarHastaCierre()
        }
        if (n == '?') return saltarHastaCierre()
        if (n == '/') {
            val fin = finNombre(pos + 2)
            val nombre = s.substring(pos + 2, fin).lowercase()
            val e = s.indexOf('>', fin)
            pos = if (e < 0) s.length else e + 1
            return TokenHtml.Cierre(nombre)
        }
        return apertura()
    }

    private fun saltarHastaCierre(): TokenHtml? {
        val e = s.indexOf('>', pos + 2)
        pos = if (e < 0) s.length else e + 1
        return null
    }

    private fun apertura(): TokenHtml? {
        val n = s.length
        val finNombre = finNombre(pos + 1)
        val nombre = s.substring(pos + 1, finNombre).lowercase()
        var i = finNombre
        var href: String? = null
        var alt: String? = null
        var src: String? = null
        var cerrada = false
        while (true) {
            while (i < n && (esEspacio(s[i]) || s[i] == '/')) i++
            if (i >= n) break
            if (s[i] == '>') {
                i++
                cerrada = true
                break
            }
            val ini = i
            while (i < n && !esEspacio(s[i]) && s[i] != '=' && s[i] != '/' && s[i] != '>') i++
            if (i == ini) i++ // un '=' suelto al inicio: se avanza para no ciclar
            val largo = i - ini
            val esHref = largo == 4 && s.regionMatches(ini, "href", 0, 4, ignoreCase = true)
            val esAlt = largo == 3 && s.regionMatches(ini, "alt", 0, 3, ignoreCase = true)
            val esSrc = largo == 3 && s.regionMatches(ini, "src", 0, 3, ignoreCase = true)
            while (i < n && esEspacio(s[i])) i++
            if (i < n && s[i] == '=') {
                i++
                while (i < n && esEspacio(s[i])) i++
                var vi = i
                var vf = i
                if (i < n && (s[i] == '"' || s[i] == '\'')) {
                    val q = s[i]
                    vi = i + 1
                    val e = s.indexOf(q, vi)
                    if (e < 0) {
                        // Comilla sin cerrar: el valor llega hasta el próximo '>' para no tragar el documento.
                        val g = s.indexOf('>', vi)
                        vf = if (g < 0) n else g
                        i = vf
                    } else {
                        vf = e
                        i = e + 1
                    }
                } else {
                    while (i < n && !esEspacio(s[i]) && s[i] != '>') i++
                    vf = i
                }
                if (esHref) href = EntidadesHtml.decodificar(s.substring(vi, vf))
                if (esAlt) alt = EntidadesHtml.decodificar(s.substring(vi, vf))
                if (esSrc) src = EntidadesHtml.decodificar(s.substring(vi, vf))
            }
        }
        pos = i
        if (!cerrada) return null // etiqueta cortada por el fin del texto: se descarta
        if (nombre == "script" || nombre == "style" || nombre == "title") crudo = nombre
        return TokenHtml.Apertura(nombre, href, alt, src)
    }

    /** Busca `</nombre` (sin distinguir mayúsculas) desde [pos]; devuelve su índice o el fin del texto. */
    private fun buscarCierreCrudo(nombre: String): Int {
        var i = pos
        while (true) {
            val j = s.indexOf("</", i)
            if (j < 0) return s.length
            val k = j + 2 + nombre.length
            if (s.regionMatches(j + 2, nombre, 0, nombre.length, ignoreCase = true) &&
                (k >= s.length || esEspacio(s[k]) || s[k] == '/' || s[k] == '>')
            ) {
                return j
            }
            i = j + 2
        }
    }

    private fun finNombre(desde: Int): Int {
        var i = desde
        while (i < s.length && !esEspacio(s[i]) && s[i] != '/' && s[i] != '>') i++
        return i
    }

    private fun esLetra(c: Char): Boolean = c in 'a'..'z' || c in 'A'..'Z'

    private fun esEspacio(c: Char): Boolean = c == ' ' || c == '\n' || c == '\t' || c == '\r' || c == '\u000C'
}
