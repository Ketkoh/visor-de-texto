package io.github.cake.visordetexto.core.documento.lectores

/**
 * Decodificador de entidades HTML (K-42).
 *
 * Soporta las cinco básicas, el conjunto Latin-1 de HTML 4 (nbsp..yuml), algunas de uso común
 * (hellip, mdash, ndash, lsquo, rsquo, ldquo, rdquo, euro, trade y bull) y las numéricas `&#N;` y
 * `&#xH;`. Las entidades con nombre exigen el punto y coma; las numéricas lo admiten ausente.
 * Una entidad desconocida se deja literal y un código numérico inválido da U+FFFD.
 */
internal object EntidadesHtml {
    private const val REEMPLAZO = '�'
    private const val MAX_LARGO_NOMBRE = 10

    /** Nombres de los códigos 160 a 255, en orden. */
    private const val LATIN1 =
        "nbsp iexcl cent pound curren yen brvbar sect uml copy ordf laquo not shy reg macr " +
            "deg plusmn sup2 sup3 acute micro para middot cedil sup1 ordm raquo frac14 frac12 frac34 iquest " +
            "Agrave Aacute Acirc Atilde Auml Aring AElig Ccedil Egrave Eacute Ecirc Euml Igrave Iacute Icirc Iuml " +
            "ETH Ntilde Ograve Oacute Ocirc Otilde Ouml times Oslash Ugrave Uacute Ucirc Uuml Yacute THORN szlig " +
            "agrave aacute acirc atilde auml aring aelig ccedil egrave eacute ecirc euml igrave iacute icirc iuml " +
            "eth ntilde ograve oacute ocirc otilde ouml divide oslash ugrave uacute ucirc uuml yacute thorn yuml"

    private val nombradas: Map<String, String> = HashMap<String, String>().apply {
        put("amp", "&")
        put("lt", "<")
        put("gt", ">")
        put("quot", "\"")
        put("apos", "'")
        LATIN1.split(' ').forEachIndexed { i, nombre -> put(nombre, (160 + i).toChar().toString()) }
        put("hellip", "…")
        put("mdash", "—")
        put("ndash", "–")
        put("lsquo", "‘")
        put("rsquo", "’")
        put("ldquo", "“")
        put("rdquo", "”")
        put("euro", "€")
        put("trade", "™")
        put("bull", "•")
    }

    /** Cantidad de entidades con nombre reconocidas (para pruebas). */
    val cantidadNombradas: Int get() = nombradas.size

    /** Reemplaza las entidades de [s] en una sola pasada (lineal). */
    fun decodificar(s: String): String {
        var i = s.indexOf('&')
        if (i < 0) return s
        val sb = StringBuilder(s.length)
        var ultimo = 0
        while (i >= 0) {
            sb.append(s, ultimo, i)
            val fin = decodificarEn(s, i, sb)
            if (fin > i) {
                ultimo = fin
            } else {
                sb.append('&')
                ultimo = i + 1
            }
            i = s.indexOf('&', ultimo)
        }
        sb.append(s, ultimo, s.length)
        return sb.toString()
    }

    /** Intenta decodificar la entidad que empieza en [i] (un `&`). Devuelve el índice siguiente o [i] si no es entidad. */
    private fun decodificarEn(s: String, i: Int, sb: StringBuilder): Int {
        val n = s.length
        if (i + 1 >= n) return i
        if (s[i + 1] == '#') {
            var j = i + 2
            val hex = j < n && (s[j] == 'x' || s[j] == 'X')
            if (hex) j++
            val inicio = j
            var valor = 0L
            while (j < n) {
                val d = digito(s[j], hex)
                if (d < 0) break
                valor = minOf(valor * (if (hex) 16 else 10) + d, 0x110000L)
                j++
            }
            if (j == inicio) return i
            if (j < n && s[j] == ';') j++
            val codigo = valor.toInt()
            if (codigo == 0 || codigo > 0x10FFFF || codigo in 0xD800..0xDFFF) {
                sb.append(REEMPLAZO)
            } else {
                sb.appendCodePoint(codigo)
            }
            return j
        }
        var j = i + 1
        while (j < n && j - i - 1 <= MAX_LARGO_NOMBRE && esAlfanumerico(s[j])) j++
        if (j < n && j > i + 1 && s[j] == ';') {
            val valor = nombradas[s.substring(i + 1, j)] ?: return i
            sb.append(valor)
            return j + 1
        }
        return i
    }

    private fun digito(c: Char, hex: Boolean): Int = when (c) {
        in '0'..'9' -> c - '0'
        in 'a'..'f' -> if (hex) c - 'a' + 10 else -1
        in 'A'..'F' -> if (hex) c - 'A' + 10 else -1
        else -> -1
    }

    private fun esAlfanumerico(c: Char): Boolean = c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9'
}
