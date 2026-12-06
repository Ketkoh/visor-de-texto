package io.github.cake.visordetexto.core.documento.lectores

import io.github.cake.visordetexto.core.documento.Aviso
import io.github.cake.visordetexto.core.documento.BloqueCodigo
import io.github.cake.visordetexto.core.documento.CodigoAviso
import io.github.cake.visordetexto.core.documento.CodigoError
import io.github.cake.visordetexto.core.documento.Documento
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.LectorDocumento
import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.documento.Metadatos
import io.github.cake.visordetexto.core.documento.ResultadoLectura
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.Charset
import kotlin.coroutines.cancellation.CancellationException

/**
 * Lector de XML: muestra el documento como un [BloqueCodigo] reindentado a 2 espacios por nivel.
 *
 * No usa ningún analizador XML del sistema: un tokenizador propio e iterativo recorre el texto.
 * El DOCTYPE se trata como texto (nunca se interpreta) y las entidades `&...;` se dejan sin
 * expandir, por lo que no hay lectura de archivos ni expansión de entidades. Esto es una
 * reducción de riesgo, no una garantía.
 */
class LectorXml : LectorDocumento {
    override val formatos: Set<FormatoDocumento> = setOf(FormatoDocumento.XML)

    override fun leer(entrada: InputStream, limites: Limites): ResultadoLectura =
        protegido { leerInterno(entrada, limites) }

    private fun leerInterno(entrada: InputStream, limites: Limites): ResultadoLectura {
        val bytes: ByteArray
        try {
            val salida = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0L
            while (true) {
                val n = entrada.read(buffer)
                if (n < 0) break
                total += n
                if (total > limites.maxBytesEntrada) {
                    return ResultadoLectura.Error(
                        CodigoError.LIMITE_EXCEDIDO,
                        "la entrada supera ${limites.maxBytesEntrada} bytes",
                    )
                }
                salida.write(buffer, 0, n)
            }
            bytes = salida.toByteArray()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return ResultadoLectura.Error(CodigoError.DANADO, "no se pudo leer la entrada")
        }

        val avisos = ArrayList<Aviso>()
        val original = decodificar(bytes, avisos)
        val texto = original.replace("\r\n", "\n").replace('\r', '\n')
        val tokens = Tokens()
        val estado = analizar(texto, limites.maxProfundidad, tokens)

        var titulo: String? = null
        var salida = original
        when (estado) {
            Estado.OK -> {
                val r = reindentar(texto, tokens, maxOf(4L * texto.length, 1_000_000L))
                if (r != null) {
                    salida = r
                } else {
                    avisos.add(
                        Aviso(CodigoAviso.LIMITE_ALCANZADO, "La salida reindentada sería demasiado grande; se muestra sin formato"),
                    )
                }
                titulo = tokens.raiz
            }
            Estado.MAL_FORMADO -> {
                avisos.add(Aviso(CodigoAviso.ESTILO_SIMPLIFICADO, "XML mal formado; se muestra sin formato"))
                titulo = tokens.raiz
            }
            Estado.PROFUNDO -> {
                avisos.add(
                    Aviso(
                        CodigoAviso.LIMITE_ALCANZADO,
                        "Anidamiento mayor que ${limites.maxProfundidad}; se muestra sin formato",
                    ),
                )
                titulo = tokens.raiz
            }
        }
        if (tokens.hayEntidades) {
            avisos.add(Aviso(CodigoAviso.CONTENIDO_OMITIDO, "Contiene declaraciones de entidades (no se procesan)"))
        }
        return ResultadoLectura.Exito(
            Documento(Metadatos(FormatoDocumento.XML, titulo?.take(200)), listOf(BloqueCodigo(salida, "xml")), avisos),
        )
    }

    private enum class Estado { OK, MAL_FORMADO, PROFUNDO }

    private enum class Tipo { APERTURA, CIERRE, AUTOCERRADA, TEXTO, CRUDO }

    /** Tokens como rangos [ini, fin) sobre el texto, en arreglos paralelos. */
    private class Tokens {
        var tipo = arrayOfNulls<Tipo>(256)
        var ini = IntArray(256)
        var fin = IntArray(256)
        var n = 0
        var raiz: String? = null
        var hayEntidades = false

        fun agregar(t: Tipo, i: Int, f: Int) {
            if (n == tipo.size) {
                tipo = tipo.copyOf(n * 2)
                ini = ini.copyOf(n * 2)
                fin = fin.copyOf(n * 2)
            }
            tipo[n] = t
            ini[n] = i
            fin[n] = f
            n++
        }
    }

    private fun decodificar(bytes: ByteArray, avisos: MutableList<Aviso>): String {
        fun b(i: Int) = bytes[i].toInt() and 0xFF
        var inicio = 0
        var charset: Charset? = null
        if (bytes.size >= 3 && b(0) == 0xEF && b(1) == 0xBB && b(2) == 0xBF) {
            charset = Charsets.UTF_8
            inicio = 3
        } else if (bytes.size >= 2 && b(0) == 0xFF && b(1) == 0xFE) {
            charset = Charsets.UTF_16LE
            inicio = 2
        } else if (bytes.size >= 2 && b(0) == 0xFE && b(1) == 0xFF) {
            charset = Charsets.UTF_16BE
            inicio = 2
        }
        if (charset == null) {
            val cabecera = String(bytes, 0, minOf(bytes.size, 1024), Charsets.ISO_8859_1)
            val m = DECLARACION.find(cabecera)
            charset = Charsets.UTF_8
            if (m != null) {
                val nombre = m.groupValues[1]
                charset = try {
                    Charset.forName(nombre)
                } catch (e: IllegalArgumentException) {
                    avisos.add(
                        Aviso(
                            CodigoAviso.ESTILO_SIMPLIFICADO,
                            "Codificación desconocida \"$nombre\"; se usó UTF-8",
                        ),
                    )
                    Charsets.UTF_8
                }
            }
        }
        val t = String(bytes, inicio, bytes.size - inicio, charset!!)
        return t
    }

    private fun esEspacio(c: Char) = c == ' ' || c == '\t' || c == '\n' || c == '\r'

    /** Tokeniza [s] de forma iterativa y comprueba que esté bien formado. */
    private fun analizar(s: String, maxProf: Int, t: Tokens): Estado {
        val pila = ArrayList<String>()
        val len = s.length
        var pos = 0
        while (pos < len) {
            if (s[pos] != '<') {
                var fin = s.indexOf('<', pos)
                if (fin < 0) fin = len
                var vacio = true
                for (k in pos until fin) if (!esEspacio(s[k])) { vacio = false; break }
                if (!vacio) t.agregar(Tipo.TEXTO, pos, fin)
                pos = fin
                continue
            }
            when {
                s.startsWith("<!--", pos) -> {
                    val f = s.indexOf("-->", pos + 4)
                    if (f < 0) return Estado.MAL_FORMADO
                    t.agregar(Tipo.CRUDO, pos, f + 3)
                    pos = f + 3
                }
                s.startsWith("<![CDATA[", pos) -> {
                    val f = s.indexOf("]]>", pos + 9)
                    if (f < 0) return Estado.MAL_FORMADO
                    t.agregar(Tipo.CRUDO, pos, f + 3)
                    pos = f + 3
                }
                s.startsWith("<?", pos) -> {
                    val f = s.indexOf("?>", pos + 2)
                    if (f < 0) return Estado.MAL_FORMADO
                    t.agregar(Tipo.CRUDO, pos, f + 2)
                    pos = f + 2
                }
                s.startsWith("<!DOCTYPE", pos) -> {
                    val f = finDoctype(s, pos)
                    if (f < 0) return Estado.MAL_FORMADO
                    if (!t.hayEntidades) {
                        var k = pos
                        while (k < f - 7) {
                            if (s[k] == '<' && s.startsWith("<!ENTITY", k)) {
                                t.hayEntidades = true
                                break
                            }
                            k++
                        }
                    }
                    t.agregar(Tipo.CRUDO, pos, f)
                    pos = f
                }
                s.startsWith("<!", pos) -> return Estado.MAL_FORMADO
                s.startsWith("</", pos) -> {
                    val f = s.indexOf('>', pos + 2)
                    if (f < 0) return Estado.MAL_FORMADO
                    val nombre = s.substring(pos + 2, f).trim()
                    if (pila.isEmpty() || pila[pila.size - 1] != nombre) return Estado.MAL_FORMADO
                    pila.removeAt(pila.size - 1)
                    t.agregar(Tipo.CIERRE, pos, f + 1)
                    pos = f + 1
                }
                else -> {
                    var i = pos + 1
                    var comilla = '\u0000'
                    var f = -1
                    while (i < len) {
                        val c = s[i]
                        if (comilla != '\u0000') {
                            if (c == comilla) comilla = '\u0000'
                        } else if (c == '"' || c == '\'') {
                            comilla = c
                        } else if (c == '>') {
                            f = i
                            break
                        }
                        i++
                    }
                    if (f < 0) return Estado.MAL_FORMADO
                    var e = pos + 1
                    while (e < f && !esEspacio(s[e]) && s[e] != '/') e++
                    if (e == pos + 1) return Estado.MAL_FORMADO
                    val nombre = s.substring(pos + 1, e)
                    if (t.raiz == null) t.raiz = nombre
                    if (s[f - 1] == '/') {
                        t.agregar(Tipo.AUTOCERRADA, pos, f + 1)
                    } else {
                        pila.add(nombre)
                        if (pila.size > maxProf) return Estado.PROFUNDO
                        t.agregar(Tipo.APERTURA, pos, f + 1)
                    }
                    pos = f + 1
                }
            }
        }
        return if (pila.isEmpty() && t.raiz != null) Estado.OK else Estado.MAL_FORMADO
    }

    /** Devuelve el índice posterior al `>` que cierra el DOCTYPE, o -1 si no cierra. */
    private fun finDoctype(s: String, desde: Int): Int {
        var i = desde
        var corchetes = 0
        var comilla = '\u0000'
        while (i < s.length) {
            val c = s[i]
            if (comilla != '\u0000') {
                if (c == comilla) comilla = '\u0000'
            } else if (c == '"' || c == '\'') {
                comilla = c
            } else if (c == '<' && s.startsWith("<!--", i)) {
                val f = s.indexOf("-->", i + 4)
                if (f < 0) return -1
                i = f + 3
                continue
            } else if (c == '[') {
                corchetes++
            } else if (c == ']') {
                if (corchetes > 0) corchetes--
            } else if (c == '>' && corchetes == 0) {
                return i + 1
            }
            i++
        }
        return -1
    }

    /** Devuelve el texto reindentado, o null si supera [maxSalida] caracteres. */
    private fun reindentar(s: String, t: Tokens, maxSalida: Long): String? {
        val sb = StringBuilder(s.length + s.length / 8)
        var nivel = 0

        fun sangria(n: Int) {
            for (k in 0 until minOf(n, MAX_SANGRIA)) sb.append("  ")
        }

        fun linea(texto: String, n: Int) {
            if (sb.isNotEmpty()) sb.append('\n')
            sangria(n)
            sb.append(texto)
        }

        /** Contenido tal cual; solo se indenta la primera línea. */
        fun crudo(texto: String, n: Int) = linea(texto, n)

        var i = 0
        while (i < t.n) {
            if (sb.length > maxSalida) return null
            val ini = t.ini[i]
            val fin = t.fin[i]
            when (t.tipo[i]) {
                Tipo.APERTURA -> {
                    val sig = if (i + 1 < t.n) t.tipo[i + 1] else null
                    if (sig == Tipo.CIERRE) {
                        linea(s.substring(ini, fin) + s.substring(t.ini[i + 1], t.fin[i + 1]), nivel)
                        i += 2
                        continue
                    }
                    if (sig == Tipo.TEXTO && i + 2 < t.n && t.tipo[i + 2] == Tipo.CIERRE) {
                        val corto = s.substring(t.ini[i + 1], t.fin[i + 1]).trim()
                        if (corto.length <= MAX_INLINE && !corto.contains('\n')) {
                            linea(s.substring(ini, fin) + corto + s.substring(t.ini[i + 2], t.fin[i + 2]), nivel)
                            i += 3
                            continue
                        }
                    }
                    linea(s.substring(ini, fin), nivel)
                    nivel++
                }
                Tipo.CIERRE -> {
                    if (nivel > 0) nivel--
                    linea(s.substring(ini, fin), nivel)
                }
                Tipo.AUTOCERRADA -> linea(s.substring(ini, fin), nivel)
                Tipo.TEXTO -> {
                    for (l in s.substring(ini, fin).split('\n')) {
                        val x = l.trim()
                        if (x.isNotEmpty()) linea(x, nivel)
                    }
                }
                Tipo.CRUDO -> crudo(s.substring(ini, fin), nivel)
                null -> {}
            }
            i++
        }
        return sb.toString()
    }

    private companion object {
        const val MAX_INLINE = 80
        const val MAX_SANGRIA = 40
        val DECLARACION = Regex("^\\s*<\\?xml[^>]*?encoding\\s*=\\s*[\"']([^\"']+)[\"']")
    }
}
