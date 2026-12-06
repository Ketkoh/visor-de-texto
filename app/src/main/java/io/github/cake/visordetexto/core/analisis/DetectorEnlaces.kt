package io.github.cake.visordetexto.core.analisis

import io.github.cake.visordetexto.core.documento.Bloque
import io.github.cake.visordetexto.core.documento.Documento
import io.github.cake.visordetexto.core.documento.Encabezado
import io.github.cake.visordetexto.core.documento.Lista
import io.github.cake.visordetexto.core.documento.Parrafo
import io.github.cake.visordetexto.core.documento.Tabla
import io.github.cake.visordetexto.core.documento.Tramo
import java.net.IDN
import java.util.Locale

/**
 * Revisa los enlaces del [Documento] y avisa de los que pueden engañar (RF-12). Es reducción de
 * riesgo: la app nunca abre enlaces y que no haya avisos no significa que los enlaces sean seguros.
 *
 * Usa un analizador de URL propio y tolerante (no `java.net.URI`), lineal en el tamaño de la URL.
 * Nunca lanza excepciones por contenido malo. Agrupa por código y host de destino (máximo 50).
 */
class DetectorEnlaces : DetectorDocumento {
    override val nombre: String = "Enlaces engañosos"

    override fun detectar(documento: Documento): List<Hallazgo> {
        val grupos = LinkedHashMap<String, K21Grupo>()
        try {
            recorrer(documento) { enlace ->
                for (s in evaluar(enlace)) {
                    val clave = s.codigo + "|" + s.host
                    val g = grupos[clave]
                    if (g != null) {
                        g.ocurrencias++
                    } else if (grupos.size < MAX_CLAVES) {
                        grupos[clave] = K21Grupo(s, enlace.ubicacion)
                    }
                }
            }
        } catch (e: Exception) {
            // Se devuelve lo reunido hasta aquí.
        }
        return grupos.values
            .map { g ->
                Hallazgo(
                    categoria = CategoriaHallazgo.ENLACE_ENGANOSO,
                    gravedad = g.senal.gravedad,
                    codigo = g.senal.codigo,
                    titulo = g.senal.titulo,
                    detalle = g.senal.detalle,
                    ubicacion = g.ubicacion,
                    muestra = g.senal.muestra,
                    ocurrencias = g.ocurrencias,
                )
            }
            .sortedByDescending { it.gravedad.ordinal }
            .take(MAX_HALLAZGOS)
    }
}

private const val MAX_HALLAZGOS = 50
private const val MAX_CLAVES = 1000
private const val MAX_TEXTO_VISIBLE = 5000
private const val CONSEJO = " Antes de abrirlo en otro programa, comprueba el destino real."

private class K21Grupo(val senal: K21Senal, val ubicacion: String) {
    var ocurrencias = 1
}

private class K21Senal(
    val codigo: String,
    val gravedad: Gravedad,
    val titulo: String,
    val detalle: String,
    val host: String,
    val muestra: String,
)

private class K21EnlaceVisible(val url: String, val texto: String, val ubicacion: String)

private class K21Pendiente(val numero: Int, val tipo: String, val bloque: Bloque)

/** Recorre el documento de forma iterativa y entrega cada enlace (tramos consecutivos con la misma URL). */
private fun recorrer(documento: Documento, alEncontrar: (K21EnlaceVisible) -> Unit) {
    val pila = ArrayDeque<K21Pendiente>()
    for (i in documento.bloques.indices.reversed()) {
        val b = documento.bloques[i]
        val tipo = when (b) {
            is Parrafo -> "párrafo"
            is Encabezado -> "título"
            is Lista -> "lista"
            is Tabla -> "tabla"
            else -> continue
        }
        pila.addLast(K21Pendiente(i + 1, tipo, b))
    }
    while (pila.isNotEmpty()) {
        val p = pila.removeLast()
        val ubicacion = "Bloque ${p.numero} (${p.tipo})"
        when (val b = p.bloque) {
            is Parrafo -> unirTramos(b.tramos, ubicacion, alEncontrar)
            is Encabezado -> unirTramos(b.tramos, ubicacion, alEncontrar)
            is Tabla -> for (fila in b.filas) for (celda in fila) unirTramos(celda.tramos, ubicacion, alEncontrar)
            is Lista -> for (e in b.elementos.asReversed()) {
                for (h in e.bloques.asReversed()) pila.addLast(K21Pendiente(p.numero, p.tipo, h))
            }
            else -> Unit
        }
    }
}

private fun unirTramos(tramos: List<Tramo>, ubicacion: String, alEncontrar: (K21EnlaceVisible) -> Unit) {
    var url: String? = null
    val texto = StringBuilder()
    fun cerrar() {
        val u = url
        if (u != null && u.isNotBlank()) alEncontrar(K21EnlaceVisible(u, texto.toString(), ubicacion))
        url = null
        texto.setLength(0)
    }
    for (t in tramos) {
        if (t.enlace != url) cerrar()
        if (t.enlace != null) {
            url = t.enlace
            if (texto.length < MAX_TEXTO_VISIBLE) texto.append(t.texto)
        }
    }
    cerrar()
}

private class K21UrlAnalizada(
    val esquema: String?,
    val hayAutoridad: Boolean,
    val usuario: Boolean,
    val host: String,
)

private fun esControl(c: Char) = c.isISOControl()

private fun limpiar(url: String): String {
    var ini = 0
    var fin = url.length
    while (ini < fin && (url[ini] <= ' ' || esControl(url[ini]) || url[ini].isWhitespace())) ini++
    while (fin > ini && (url[fin - 1] <= ' ' || esControl(url[fin - 1]) || url[fin - 1].isWhitespace())) fin--
    val sb = StringBuilder(fin - ini)
    for (i in ini until fin) if (!esControl(url[i])) sb.append(url[i])
    return sb.toString()
}

private fun esLetraAscii(c: Char) = c in 'a'..'z' || c in 'A'..'Z'

private fun analizar(limpia: String): K21UrlAnalizada {
    var esquema: String? = null
    var resto = limpia
    if (limpia.isNotEmpty() && esLetraAscii(limpia[0])) {
        var i = 1
        while (i < limpia.length &&
            (esLetraAscii(limpia[i]) || limpia[i] in '0'..'9' || limpia[i] == '+' || limpia[i] == '-' || limpia[i] == '.')
        ) i++
        if (i < limpia.length && limpia[i] == ':') {
            esquema = limpia.substring(0, i).lowercase(Locale.ROOT)
            resto = limpia.substring(i + 1)
        }
    }
    if (!resto.startsWith("//") && !resto.startsWith("\\\\")) {
        return K21UrlAnalizada(esquema, false, false, "")
    }
    var fin = 2
    while (fin < resto.length && resto[fin] != '/' && resto[fin] != '?' && resto[fin] != '#' && resto[fin] != '\\') fin++
    val autoridad = resto.substring(2, fin)
    val arroba = autoridad.lastIndexOf('@')
    val sinUsuario = if (arroba >= 0) autoridad.substring(arroba + 1) else autoridad
    val host = quitarPuerto(sinUsuario).lowercase(Locale.ROOT).trimEnd('.')
    return K21UrlAnalizada(esquema, true, arroba >= 0, host)
}

private fun quitarPuerto(h: String): String {
    if (h.startsWith("[")) {
        val c = h.indexOf(']')
        return if (c >= 0) h.substring(0, c + 1) else h
    }
    val i = h.lastIndexOf(':')
    if (i < 0) return h
    for (k in i + 1 until h.length) if (h[k] !in '0'..'9') return h
    return h.substring(0, i)
}

private val ESQUEMAS_PELIGROSOS = setOf("javascript", "vbscript", "data", "file")
private val ESQUEMAS_IGNORADOS = setOf("mailto", "tel")
private val ACORTADORES = setOf(
    "bit.ly", "tinyurl.com", "t.co", "goo.gl", "ow.ly", "is.gd", "cutt.ly", "rebrand.ly", "buff.ly", "shorturl.at",
)
private val SEGUNDO_NIVEL = setOf("com", "net", "org", "gob", "gov", "edu", "co", "ac", "mil")

private fun esNumeroDeIp(etiqueta: String): Boolean {
    if (etiqueta.isEmpty()) return false
    if (etiqueta.length > 2 && etiqueta[0] == '0' && (etiqueta[1] == 'x' || etiqueta[1] == 'X')) {
        for (i in 2 until etiqueta.length) {
            val c = etiqueta[i]
            if (!(c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F')) return false
        }
        return true
    }
    for (c in etiqueta) if (c !in '0'..'9') return false
    return true
}

private fun esHostIp(host: String): Boolean {
    if (host.startsWith("[")) return true
    if (host.isEmpty() || host.length > 100) return false
    val etiquetas = host.split('.')
    if (etiquetas.size > 4) return false
    return etiquetas.all { esNumeroDeIp(it) }
}

private fun dominioRegistrable(host: String): String {
    val h = host.lowercase(Locale.ROOT).trimEnd('.').removePrefix("www.")
    val e = h.split('.')
    val n = e.size
    if (n <= 2) return h
    val ultima = e[n - 1]
    val penultima = e[n - 2]
    return if (ultima.length == 2 && penultima in SEGUNDO_NIVEL) {
        e.subList(n - 3, n).joinToString(".")
    } else {
        e.subList(n - 2, n).joinToString(".")
    }
}

private fun cabeza(t: String): String {
    var i = 0
    while (i < t.length && t[i] != '/' && t[i] != '?' && t[i] != '#') i++
    return t.substring(0, i)
}

private val TLD_GENERICOS = setOf(
    "com", "net", "org", "edu", "gov", "gob", "mil", "int", "info", "biz", "io", "app", "dev", "xyz",
    "online", "site", "top", "shop", "store", "tech", "ai", "me", "tv", "cloud",
)
private val EXTENSIONES_DE_ARCHIVO = setOf("md", "py", "sh", "js", "ts", "rs", "cs", "db", "gz", "ps", "pl", "rb", "go", "kt", "h", "cc")

/** Acepta TLD genéricos conocidos o de 2 letras que no sean extensiones de archivo comunes. */
private fun esTldAceptado(tld: String): Boolean =
    tld in TLD_GENERICOS || (tld.length == 2 && tld !in EXTENSIONES_DE_ARCHIVO)

private fun pareceDireccion(t: String): Boolean {
    if (t.isEmpty()) return false
    val bajo = t.take(8).lowercase(Locale.ROOT)
    if (bajo.startsWith("http://") || bajo.startsWith("https://") || bajo.startsWith("www.")) return true
    val c = cabeza(t)
    if (c.isEmpty() || c.any { it.isWhitespace() }) return false
    val etiquetas = quitarPuerto(c).split('.')
    if (etiquetas.size < 2) return false
    for (e in etiquetas) {
        if (e.isEmpty()) return false
        if (!e.all { it.isLetterOrDigit() || it == '-' }) return false
    }
    val tld = etiquetas.last()
    return tld.length in 2..24 && tld.all { it.isLetter() } && esTldAceptado(tld.lowercase(Locale.ROOT))
}

private fun hostDelTexto(t: String): String {
    val bajo = t.lowercase(Locale.ROOT)
    val base = if (bajo.startsWith("http://") || bajo.startsWith("https://")) {
        val r = bajo.substring(bajo.indexOf("://") + 3)
        var fin = 0
        while (fin < r.length && r[fin] != '/' && r[fin] != '?' && r[fin] != '#' && r[fin] != '\\') fin++
        r.substring(0, fin).substringAfterLast('@')
    } else {
        cabeza(bajo)
    }
    return quitarPuerto(base).trimEnd('.')
}

private fun escritura(cp: Int): Character.UnicodeScript? =
    try {
        Character.UnicodeScript.of(cp)
    } catch (e: IllegalArgumentException) {
        null
    }

private fun mezclaAlfabetos(host: String): Boolean {
    if (host.none { it.code > 127 }) return false
    var latino = false
    var otro = false
    var i = 0
    while (i < host.length) {
        val cp = host.codePointAt(i)
        i += Character.charCount(cp)
        if (!Character.isLetter(cp)) continue
        when (escritura(cp)) {
            Character.UnicodeScript.LATIN -> latino = true
            Character.UnicodeScript.CYRILLIC, Character.UnicodeScript.GREEK -> otro = true
            else -> Unit
        }
        if (latino && otro) return true
    }
    return false
}

private fun aUnicode(host: String): String =
    if (host.length > 1000) {
        host
    } else {
        try {
            IDN.toUnicode(host)
        } catch (e: Exception) {
            host
        }
    }

private fun evaluar(enlace: K21EnlaceVisible): List<K21Senal> {
    val limpia = limpiar(enlace.url)
    if (limpia.isEmpty() || limpia.startsWith("#")) return emptyList()
    val u = analizar(limpia)
    val esquema = u.esquema
    if (esquema != null && esquema in ESQUEMAS_IGNORADOS) return emptyList()
    val texto = enlace.texto
    val salida = ArrayList<K21Senal>(2)
    fun muestra(destino: String) = muestraSegura("«$texto» → $destino")
    fun agregar(codigo: String, g: Gravedad, titulo: String, detalle: String, host: String, destino: String) {
        salida.add(K21Senal(codigo, g, titulo, detalle, host, muestra(destino)))
    }

    if (esquema != null && esquema in ESQUEMAS_PELIGROSOS) {
        agregar(
            "K21_ESQUEMA_PELIGROSO", Gravedad.PELIGRO, "Enlace con esquema peligroso",
            "El enlace usa «$esquema:», que puede ejecutar código o leer archivos locales al abrirlo." + CONSEJO,
            esquema, limpia,
        )
        return salida
    }
    if (!u.hayAutoridad) return emptyList()

    val host = u.host
    if (u.usuario) {
        agregar(
            "K21_USUARIO_EN_URL", Gravedad.PELIGRO, "Enlace con usuario antes del dominio",
            "Lo que va antes de «@» es solo un usuario: el destino real es lo que va después. " +
                "Es un truco común para aparentar otro sitio." + CONSEJO,
            host, limpia,
        )
    }
    val textoVisible = texto.trim()
    if (host.isNotEmpty() && pareceDireccion(textoVisible)) {
        val th = hostDelTexto(textoVisible)
        if (th.isNotEmpty() && dominioRegistrable(th) != dominioRegistrable(host)) {
            agregar(
                "K21_TEXTO_DISTINTO", Gravedad.PELIGRO, "El texto del enlace no coincide con su destino",
                "El texto parece una dirección, pero el enlace lleva a otro dominio. " +
                    "Puede ser una suplantación." + CONSEJO,
                host, limpia,
            )
        }
    }
    if (esHostIp(host)) {
        agregar(
            "K21_IP", Gravedad.PRECAUCION, "Enlace a una dirección IP",
            "El destino es una dirección numérica y no un nombre de sitio. Los sitios legítimos casi " +
                "nunca se enlazan así." + CONSEJO,
            host, limpia,
        )
    }
    var unicode = host
    if (host.split('.').any { it.startsWith("xn--") }) {
        unicode = aUnicode(host)
        agregar(
            "K21_PUNYCODE", Gravedad.PRECAUCION, "Enlace con dominio codificado (punycode)",
            "El dominio usa codificación punycode, que puede imitar letras de otro sitio. " +
                "Se muestra también su forma legible." + CONSEJO,
            host, "$host (Unicode: $unicode)",
        )
    }
    if (host.any { it.code > 127 }) {
        unicode = host
    }
    if (mezclaAlfabetos(unicode)) {
        agregar(
            "K21_HOST_MEZCLADO", Gravedad.PELIGRO, "Dominio con alfabetos mezclados",
            "El dominio mezcla letras latinas con cirílicas o griegas que se ven iguales. " +
                "Es un truco típico de suplantación." + CONSEJO,
            host, limpia,
        )
    } else if (host.any { it.code > 127 }) {
        agregar(
            "K21_HOST_INTERNACIONAL", Gravedad.PRECAUCION, "Enlace con caracteres internacionales",
            "El dominio tiene caracteres no ASCII, que pueden parecerse a letras comunes." + CONSEJO,
            host, limpia,
        )
    }
    if (host.removePrefix("www.") in ACORTADORES) {
        agregar(
            "K21_ACORTADOR", Gravedad.INFORMATIVO, "Enlace acortado",
            "Es un acortador de enlaces: oculta el destino real." + CONSEJO,
            host, limpia,
        )
    }
    return salida
}
