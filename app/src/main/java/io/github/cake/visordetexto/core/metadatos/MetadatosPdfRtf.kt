package io.github.cake.visordetexto.core.metadatos

import io.github.cake.visordetexto.core.documento.Limites
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.Charset

private const val MAX_RTF = 8 * 1024 * 1024
private const val MAX_DICCIONARIO_PDF = 1_000_000
private const val ORIGEN_PDF = "PDF /Info"
private const val ORIGEN_RTF = "RTF \\info"

/** Utilidades de búsqueda lineal sobre bytes (sin expresiones regulares). */
private object MetaBytes {
    fun leerHasta(entrada: InputStream, tope: Int): Pair<ByteArray, Int> {
        var buf = ByteArray(minOf(tope, 1 shl 16).coerceAtLeast(1))
        var n = 0
        while (n < tope) {
            if (n == buf.size) buf = buf.copyOf(minOf(buf.size.toLong() * 2, tope.toLong()).toInt())
            val r = entrada.read(buf, n, buf.size - n)
            if (r < 0) break
            n += r
        }
        return Pair(buf, n)
    }

    fun ascii(s: String): ByteArray = s.toByteArray(Charsets.ISO_8859_1)

    fun indice(d: ByteArray, n: Int, p: ByteArray, desde: Int = 0): Int {
        val ultimo = n - p.size
        val p0 = p[0]
        var i = desde
        while (i <= ultimo) {
            if (d[i] == p0) {
                var k = 1
                while (k < p.size && d[i + k] == p[k]) k++
                if (k == p.size) return i
            }
            i++
        }
        return -1
    }

    /** Última posición `i` con `i + p.size <= fin` donde aparece [p], o -1. */
    fun ultimoIndice(d: ByteArray, fin: Int, p: ByteArray): Int {
        var i = fin - p.size
        val p0 = p[0]
        while (i >= 0) {
            if (d[i] == p0) {
                var k = 1
                while (k < p.size && d[i + k] == p[k]) k++
                if (k == p.size) return i
            }
            i--
        }
        return -1
    }

    fun esEspacio(c: Int) = c == 0x20 || c == 0x09 || c == 0x0A || c == 0x0D || c == 0x0C || c == 0x00

    fun esDigito(c: Int) = c in '0'.code..'9'.code

    fun esLetra(c: Int) = c in 'a'.code..'z'.code || c in 'A'.code..'Z'.code

    fun hex(c: Int): Int = when (c) {
        in '0'.code..'9'.code -> c - '0'.code
        in 'a'.code..'f'.code -> c - 'a'.code + 10
        in 'A'.code..'F'.code -> c - 'A'.code + 10
        else -> -1
    }
}

/**
 * Lectura de los metadatos de un PDF por escaneo de bytes. No se descomprime nada: lo que esté dentro
 * de flujos comprimidos (por ejemplo `/ObjStm`) no se ve y se avisa en las observaciones.
 */
internal object MetaPdf {
    private class Clave(val nombre: String, val clave: String, val etiqueta: String, val fecha: Boolean = false)

    private val CLAVES = listOf(
        Clave("Title", "titulo", "Título"),
        Clave("Author", "autor", "Autor"),
        Clave("Subject", "asunto", "Asunto"),
        Clave("Keywords", "palabrasClave", "Palabras clave"),
        Clave("Creator", "aplicacion", "Aplicación"),
        Clave("Producer", "productor", "Productor"),
        Clave("CreationDate", "creado", "Creado", fecha = true),
        Clave("ModDate", "modificado", "Modificado", fecha = true),
    )
    private val NOMBRES = CLAVES.map { it.nombre }.toSet()

    private const val GUARDA = 1 shl 20
    private const val BLOQUE = 64 * 1024
    private const val ATRAS = 64
    private const val MAX_OBJETOS = 20_000

    private val P_INFO = MetaBytes.ascii("/Info")
    private val P_META = MetaBytes.ascii("/Metadata")
    private val P_OBJSTM = MetaBytes.ascii("/ObjStm")
    private val P_OBJ = MetaBytes.ascii("obj")
    private val P_CAB = MetaBytes.ascii("%PDF-")

    /** Primera aparición de [p] con inicio en [desde, hasta), o -1. */
    private fun buscar(d: ByteArray, n: Int, p: ByteArray, desde: Int, hasta: Int): Int {
        if (desde >= hasta) return -1
        val i = MetaBytes.indice(d, n, p, desde)
        return if (i in 0 until hasta) i else -1
    }

    /**
     * Lee en bloques de 64 KiB con una ventana de solapamiento de 1 MiB, de modo que nunca hay más
     * de ~1,2 MiB del PDF en memoria. Recuerda la última referencia o diccionario /Info y los
     * diccionarios de objeto con claves de interés (hasta 20 000), y al final resuelve la referencia.
     */
    fun leer(entrada: InputStream, limites: Limites): InformeMetadatos? {
        val tope = limites.maxBytesEntrada.coerceAtLeast(1L)
        val buf = ByteArray(GUARDA + BLOQUE + ATRAS + 16)
        var len = 0
        var desde = 0
        var total = 0L
        var cabeceraRevisada = false
        var xmp = false
        var objstm = false
        var ultimaRef: String? = null
        var ultimoInline: Map<String, ByteArray>? = null
        val objetos = HashMap<String, Map<String, ByteArray>>()
        while (true) {
            val max = minOf(BLOQUE.toLong(), (buf.size - len).toLong(), tope - total).toInt()
            val n = if (max <= 0) -1 else entrada.read(buf, len, max)
            if (n > 0) {
                len += n
                total += n
            }
            val eof = n <= 0
            if (!cabeceraRevisada && (len >= 1024 || eof)) {
                if (MetaBytes.indice(buf, minOf(len, 1024), P_CAB) < 0 || len == 0) return null
                cabeceraRevisada = true
            }
            val limite = if (eof) len else len - GUARDA
            if (limite > desde) {
                if (!xmp) xmp = buscar(buf, len, P_META, desde, limite) >= 0
                if (!objstm) objstm = buscar(buf, len, P_OBJSTM, desde, limite) >= 0
                var p = buscar(buf, len, P_INFO, desde, limite)
                while (p >= 0) {
                    var i = p + P_INFO.size
                    while (i < len && MetaBytes.esEspacio(buf[i].toInt() and 0xFF)) i++
                    if (i + 1 < len && buf[i] == '<'.code.toByte() && buf[i + 1] == '<'.code.toByte()) {
                        ultimoInline = parsearDiccionario(buf, len, i)
                        ultimaRef = null
                    } else if (i > p + P_INFO.size) {
                        val ref = leerReferencia(buf, len, i)
                        if (ref != null) {
                            ultimaRef = ref
                            ultimoInline = null
                        }
                    }
                    p = buscar(buf, len, P_INFO, p + 1, limite)
                }
                p = buscar(buf, len, P_OBJ, desde, limite)
                while (p >= 0) {
                    val clave = claveObjeto(buf, p)
                    if (clave != null && objetos.size < MAX_OBJETOS) {
                        var i = p + P_OBJ.size
                        while (i < len && MetaBytes.esEspacio(buf[i].toInt() and 0xFF)) i++
                        if (i + 1 < len && buf[i] == '<'.code.toByte() && buf[i + 1] == '<'.code.toByte()) {
                            val m = parsearDiccionario(buf, len, i)
                            if (m.isNotEmpty()) objetos[clave] = m
                        }
                    }
                    p = buscar(buf, len, P_OBJ, p + 1, limite)
                }
            }
            if (eof) break
            if (limite > desde) {
                val keep = maxOf(0, limite - ATRAS)
                if (keep > 0) {
                    buf.copyInto(buf, 0, keep, len)
                    len -= keep
                }
                desde = limite - keep
            }
        }
        val valores = ultimoInline ?: ultimaRef?.let { objetos[it] }
        val campos = ArrayList<CampoMetadato>()
        if (valores != null) {
            for (c in CLAVES) {
                val bytes = valores[c.nombre] ?: continue
                val texto = decodificar(bytes)
                val v = if (c.fecha) formatearFechaPdf(texto) else texto
                campoNuevo(c.clave, c.etiqueta, v, ORIGEN_PDF)?.let { campos.add(it) }
            }
        }
        val obs = ArrayList<String>()
        if (xmp) obs.add("El PDF tiene metadatos XMP que no se muestran")
        if (valores == null || objstm) {
            obs.add("Parte del PDF está comprimida; puede haber metadatos que no se muestran")
        }
        return InformeMetadatos(campos, obs, false)
    }

    /** Clave "N G" del objeto cuya palabra "obj" empieza en [pos], mirando hacia atrás; `null` si no es una definición. */
    private fun claveObjeto(d: ByteArray, pos: Int): String? {
        var i = pos - 1
        fun salta(): Int {
            val f = i
            while (i >= 0 && MetaBytes.esEspacio(d[i].toInt() and 0xFF)) i--
            return f - i
        }
        fun digitosAtras(): String? {
            val f = i
            while (i >= 0 && MetaBytes.esDigito(d[i].toInt() and 0xFF)) i--
            val c = f - i
            return if (c in 1..10) String(d, i + 1, c, Charsets.ISO_8859_1) else null
        }
        if (salta() == 0) return null
        val gen = digitosAtras() ?: return null
        if (salta() == 0) return null
        val num = digitosAtras() ?: return null
        return "$num $gen"
    }

    /** Lee "N G R" en [desde] y devuelve "N G", o `null` si no es una referencia. */
    private fun leerReferencia(d: ByteArray, n: Int, desde: Int): String? {
        var i = desde
        val a = i
        while (i < n && MetaBytes.esDigito(d[i].toInt() and 0xFF)) i++
        if (i == a || i - a > 10) return null
        val num = String(d, a, i - a, Charsets.ISO_8859_1)
        val b0 = i
        while (i < n && MetaBytes.esEspacio(d[i].toInt() and 0xFF)) i++
        if (i == b0) return null
        val g = i
        while (i < n && MetaBytes.esDigito(d[i].toInt() and 0xFF)) i++
        if (i == g || i - g > 5) return null
        val gen = String(d, g, i - g, Charsets.ISO_8859_1)
        val c0 = i
        while (i < n && MetaBytes.esEspacio(d[i].toInt() and 0xFF)) i++
        if (i == c0 || i >= n || d[i] != 'R'.code.toByte()) return null
        return "$num $gen"
    }
    private fun esDelimitador(c: Int) =
        MetaBytes.esEspacio(c) || c == '('.code || c == ')'.code || c == '<'.code || c == '>'.code ||
            c == '['.code || c == ']'.code || c == '{'.code || c == '}'.code || c == '/'.code || c == '%'.code

    /** Recorre el diccionario que empieza en [inicio] ("<<") y recoge las claves de interés de primer nivel. */
    private fun parsearDiccionario(d: ByteArray, n: Int, inicio: Int): Map<String, ByteArray> {
        val r = HashMap<String, ByteArray>()
        val limite = minOf(n.toLong(), inicio.toLong() + MAX_DICCIONARIO_PDF).toInt()
        var i = inicio + 2
        var nivel = 1
        while (i < limite && nivel > 0) {
            val c = d[i].toInt() and 0xFF
            val sig = if (i + 1 < limite) d[i + 1].toInt() and 0xFF else -1
            when {
                c == '<'.code && sig == '<'.code -> {
                    nivel++
                    i += 2
                }
                c == '>'.code && sig == '>'.code -> {
                    nivel--
                    i += 2
                }
                c == '('.code -> i = leerLiteral(d, limite, i, null)
                c == '<'.code -> i = leerHex(d, limite, i, null)
                c == '/'.code -> {
                    val ini = i + 1
                    var j = ini
                    while (j < limite && !esDelimitador(d[j].toInt() and 0xFF)) j++
                    val nombre = String(d, ini, j - ini, Charsets.ISO_8859_1)
                    i = j
                    if (nivel == 1 && nombre in NOMBRES) {
                        while (i < limite && MetaBytes.esEspacio(d[i].toInt() and 0xFF)) i++
                        if (i < limite) {
                            val v = d[i].toInt() and 0xFF
                            val v2 = if (i + 1 < limite) d[i + 1].toInt() and 0xFF else -1
                            val salida = ByteArrayOutputStream()
                            if (v == '('.code) {
                                i = leerLiteral(d, limite, i, salida)
                                r[nombre] = salida.toByteArray()
                            } else if (v == '<'.code && v2 != '<'.code) {
                                i = leerHex(d, limite, i, salida)
                                r[nombre] = salida.toByteArray()
                            }
                        }
                    }
                }
                else -> i++
            }
        }
        return r
    }

    /** Lee una cadena literal que empieza en '(' y devuelve la posición siguiente. Si [salida] no es `null`, recoge los bytes. */
    private fun leerLiteral(d: ByteArray, limite: Int, desde: Int, salida: ByteArrayOutputStream?): Int {
        var i = desde + 1
        var nivel = 1
        while (i < limite) {
            val c = d[i].toInt() and 0xFF
            when {
                c == '\\'.code -> {
                    i++
                    if (i >= limite) break
                    val e = d[i].toInt() and 0xFF
                    when {
                        e == 'n'.code -> salida?.write(0x0A)
                        e == 'r'.code -> salida?.write(0x0D)
                        e == 't'.code -> salida?.write(0x09)
                        e == 'b'.code -> salida?.write(0x08)
                        e == 'f'.code -> salida?.write(0x0C)
                        e in '0'.code..'7'.code -> {
                            var v = e - '0'.code
                            var k = 1
                            while (k < 3 && i + 1 < limite && (d[i + 1].toInt() and 0xFF) in '0'.code..'7'.code) {
                                v = v * 8 + ((d[i + 1].toInt() and 0xFF) - '0'.code)
                                i++
                                k++
                            }
                            salida?.write(v and 0xFF)
                        }
                        e == 0x0D -> if (i + 1 < limite && d[i + 1] == 0x0A.toByte()) i++ // continuación de línea
                        e == 0x0A -> Unit
                        else -> salida?.write(e)
                    }
                    i++
                }
                c == '('.code -> {
                    nivel++
                    salida?.write(c)
                    i++
                }
                c == ')'.code -> {
                    nivel--
                    i++
                    if (nivel == 0) return i
                    salida?.write(c)
                }
                else -> {
                    salida?.write(c)
                    i++
                }
            }
        }
        return limite
    }

    /** Lee una cadena hexadecimal que empieza en '<' y devuelve la posición siguiente. */
    private fun leerHex(d: ByteArray, limite: Int, desde: Int, salida: ByteArrayOutputStream?): Int {
        var i = desde + 1
        var alto = -1
        while (i < limite) {
            val c = d[i].toInt() and 0xFF
            if (c == '>'.code) {
                if (alto >= 0) salida?.write(alto * 16)
                return i + 1
            }
            val h = MetaBytes.hex(c)
            if (h >= 0) {
                if (alto < 0) {
                    alto = h
                } else {
                    salida?.write(alto * 16 + h)
                    alto = -1
                }
            }
            i++
        }
        return limite
    }

    private fun decodificar(b: ByteArray): String {
        val t = when {
            b.size >= 2 && b[0] == 0xFE.toByte() && b[1] == 0xFF.toByte() -> String(b, 2, b.size - 2, Charsets.UTF_16BE)
            b.size >= 2 && b[0] == 0xFF.toByte() && b[1] == 0xFE.toByte() -> String(b, 2, b.size - 2, Charsets.UTF_16LE)
            b.size >= 3 && b[0] == 0xEF.toByte() && b[1] == 0xBB.toByte() && b[2] == 0xBF.toByte() ->
                String(b, 3, b.size - 3, Charsets.UTF_8)
            else -> String(b, Charsets.ISO_8859_1)
        }
        return t.replace("\u0000", "")
    }
}

/** Lectura del grupo `{\info ...}` de un RTF. */
internal object MetaRtf {
    private class Dato(val palabra: String, val clave: String, val etiqueta: String)

    private val DATOS = listOf(
        Dato("title", "titulo", "Título"),
        Dato("subject", "asunto", "Asunto"),
        Dato("author", "autor", "Autor"),
        Dato("operator", "ultimoModificadoPor", "Modificado por"),
        Dato("keywords", "palabrasClave", "Palabras clave"),
        Dato("doccomm", "comentarios", "Comentarios"),
        Dato("company", "empresa", "Empresa"),
        Dato("manager", "gerente", "Gerente"),
        Dato("creatim", "creado", "Creado"),
        Dato("revtim", "modificado", "Modificado"),
    )
    private val DESTINOS = DATOS.map { it.palabra }.toSet()
    private val PARTES_FECHA = setOf("yr", "mo", "dy", "hr", "min")

    fun leer(entrada: InputStream, limites: Limites): InformeMetadatos? {
        val tope = minOf(limites.maxBytesEntrada, MAX_RTF.toLong()).coerceAtLeast(1L).toInt()
        val (d, n) = MetaBytes.leerHasta(entrada, tope)
        if (!empiezaComoRtf(d, n)) return null
        val cs = charsetDe(codificacion(d, n))
        val pos = buscarInfo(d, n)
        val campos = if (pos < 0) emptyList() else parsearInfo(d, n, pos, cs)
        return InformeMetadatos(campos, emptyList(), false)
    }

    private fun empiezaComoRtf(d: ByteArray, n: Int): Boolean {
        var i = 0
        if (n >= 3 && d[0] == 0xEF.toByte() && d[1] == 0xBB.toByte() && d[2] == 0xBF.toByte()) i = 3
        while (i < n && MetaBytes.esEspacio(d[i].toInt() and 0xFF)) i++
        val firma = MetaBytes.ascii("{\\rtf")
        if (i + firma.size > n) return false
        for (k in firma.indices) if (d[i + k] != firma[k]) return false
        return true
    }

    private fun codificacion(d: ByteArray, n: Int): Int {
        val p = MetaBytes.indice(d, n, MetaBytes.ascii("\\ansicpg"))
        if (p < 0) return 1252
        var i = p + 8
        var v = 0
        var cuantos = 0
        while (i < n && MetaBytes.esDigito(d[i].toInt() and 0xFF) && cuantos < 6) {
            v = v * 10 + ((d[i].toInt() and 0xFF) - '0'.code)
            i++
            cuantos++
        }
        return if (cuantos == 0) 1252 else v
    }

    private fun charsetDe(cp: Int): Charset {
        for (nombre in listOf("windows-$cp", "cp$cp", "windows-1252")) {
            try {
                return Charset.forName(nombre)
            } catch (_: Exception) {
                // Se prueba el siguiente nombre.
            }
        }
        return Charsets.ISO_8859_1
    }

    private fun buscarInfo(d: ByteArray, n: Int): Int {
        val patron = MetaBytes.ascii("{\\info")
        var desde = 0
        while (true) {
            val p = MetaBytes.indice(d, n, patron, desde)
            if (p < 0) return -1
            val sig = if (p + patron.size < n) d[p + patron.size].toInt() and 0xFF else -1
            if (!MetaBytes.esLetra(sig)) return p
            desde = p + 1
        }
    }

    private fun dos(v: Int) = v.toString().padStart(2, '0')

    private fun fechaDe(p: Map<String, Int>): String? {
        val yr = p["yr"] ?: return null
        val mo = p["mo"] ?: return null
        val dy = p["dy"] ?: return null
        if (yr <= 0 || mo !in 1..12 || dy !in 1..31) return null
        return "${yr.toString().padStart(4, '0')}-${dos(mo)}-${dos(dy)} ${dos(p["hr"] ?: 0)}:${dos(p["min"] ?: 0)}"
    }

    private fun parsearInfo(d: ByteArray, n: Int, inicio: Int, cs: Charset): List<CampoMetadato> {
        val textos = HashMap<String, String>()
        val sb = StringBuilder()
        val pend = ByteArrayOutputStream()
        val fecha = HashMap<String, Int>()
        var nombre: String? = null
        var profundidad = 0
        var uc = 1
        var saltar = 0

        fun vaciar() {
            if (pend.size() > 0) {
                sb.append(String(pend.toByteArray(), cs))
                pend.reset()
            }
        }

        var i = inicio
        while (i < n) {
            val c = d[i].toInt() and 0xFF
            if (c == '{'.code) {
                vaciar()
                profundidad++
                if (profundidad == 2) {
                    nombre = null
                    sb.setLength(0)
                    fecha.clear()
                }
                i++
            } else if (c == '}'.code) {
                vaciar()
                val w = nombre
                if (profundidad == 2 && w != null) {
                    if (w == "creatim" || w == "revtim") {
                        fechaDe(fecha)?.let { textos[w] = it }
                    } else {
                        val t = sb.toString().trim()
                        if (t.isNotEmpty()) textos[w] = t
                    }
                }
                profundidad--
                i++
                if (profundidad <= 0) break
            } else if (c == '\\'.code) {
                i++
                if (i >= n) break
                val s = d[i].toInt() and 0xFF
                if (MetaBytes.esLetra(s)) {
                    val ini = i
                    while (i < n && MetaBytes.esLetra(d[i].toInt() and 0xFF)) i++
                    val palabra = String(d, ini, i - ini, Charsets.ISO_8859_1)
                    var negativo = false
                    if (i + 1 < n && d[i] == '-'.code.toByte() && MetaBytes.esDigito(d[i + 1].toInt() and 0xFF)) {
                        negativo = true
                        i++
                    }
                    val ps = i
                    var v = 0L
                    while (i < n && MetaBytes.esDigito(d[i].toInt() and 0xFF)) {
                        if (v < 100_000_000L) v = v * 10 + ((d[i].toInt() and 0xFF) - '0'.code)
                        i++
                    }
                    val param: Int? = if (i > ps) (if (negativo) -v else v).toInt() else null
                    if (i < n && d[i] == ' '.code.toByte()) i++
                    if (palabra == "uc" && param != null) uc = param.coerceIn(0, 8)
                    if (profundidad == 2) {
                        val w = nombre
                        if (w == null) {
                            if (palabra in DESTINOS) nombre = palabra
                        } else if (palabra == "u" && param != null) {
                            var cp = param
                            if (cp < 0) cp += 65536
                            vaciar()
                            sb.append((cp and 0xFFFF).toChar())
                            saltar = uc
                        } else if (palabra in PARTES_FECHA && param != null) {
                            fecha[palabra] = param
                        } else if (palabra == "par" || palabra == "line") {
                            vaciar()
                            sb.append('\n')
                        } else if (palabra == "tab") {
                            vaciar()
                            sb.append(' ')
                        }
                    }
                } else {
                    if (s == '\''.code) {
                        val alto = if (i + 1 < n) MetaBytes.hex(d[i + 1].toInt() and 0xFF) else -1
                        val bajo = if (i + 2 < n) MetaBytes.hex(d[i + 2].toInt() and 0xFF) else -1
                        i += 3
                        if (alto >= 0 && bajo >= 0) {
                            if (saltar > 0) {
                                saltar--
                            } else if (profundidad == 2 && nombre != null) {
                                pend.write(alto * 16 + bajo)
                            }
                        }
                    } else {
                        if (s == '\\'.code || s == '{'.code || s == '}'.code || s == '~'.code) {
                            if (saltar > 0) {
                                saltar--
                            } else if (profundidad == 2 && nombre != null) {
                                pend.write(if (s == '~'.code) ' '.code else s)
                            }
                        }
                        i++
                    }
                }
            } else if (c == 0x0D || c == 0x0A) {
                i++
            } else {
                if (saltar > 0) {
                    saltar--
                } else if (profundidad == 2 && nombre != null) {
                    pend.write(c)
                }
                i++
            }
        }
        val r = ArrayList<CampoMetadato>()
        for (dato in DATOS) {
            val t = textos[dato.palabra] ?: continue
            campoNuevo(dato.clave, dato.etiqueta, t, ORIGEN_RTF)?.let { r.add(it) }
        }
        return r
    }
}
