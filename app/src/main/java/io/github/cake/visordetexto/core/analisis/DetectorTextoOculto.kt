package io.github.cake.visordetexto.core.analisis

import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.documento.lectores.EntidadesHtml
import io.github.cake.visordetexto.core.documento.lectores.ResultadoTexto
import io.github.cake.visordetexto.core.documento.lectores.XmlSeguro
import io.github.cake.visordetexto.core.documento.lectores.ZipSeguro
import io.github.cake.visordetexto.core.documento.lectores.leerTexto
import java.io.InputStream
import java.io.PushbackInputStream
import java.util.concurrent.CancellationException
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler

private const val K20O_OCULTO_DOCX = "K20_OCULTO_DOCX"
private const val K20O_OCULTO_ODT = "K20_OCULTO_ODT"
private const val K20O_OCULTO_HTML = "K20_OCULTO_HTML"
private const val K20O_TEXTO_BLANCO = "K20_TEXTO_BLANCO"
private const val K20O_TEXTO_DIMINUTO = "K20_TEXTO_DIMINUTO"

private const val K20O_MUESTRA = 40
private const val K20O_PROFUNDIDAD_HTML = 10_000
private const val K20O_BUSQUEDA_CIERRE = 32

// Bits de las propiedades que ocultan texto.
private const val K20O_OCULTO = 1
private const val K20O_BLANCO = 2
private const val K20O_DIMINUTO = 4
private const val K20O_IGNORAR = 8

/** Código de hallazgo y su texto para un tipo de ocultamiento. */
private class K20OcDef(val codigo: String, val gravedad: Gravedad, val titulo: String, val detalle: String)

private fun k20oDefs(formato: String, codigoOculto: String, graveOculto: Gravedad, nota: String): Array<K20OcDef> = arrayOf(
    K20OcDef(
        codigoOculto, graveOculto, "Texto oculto en $formato",
        "Hay texto marcado como oculto: no se ve al leer, pero sigue dentro del archivo. Puede esconder " +
            "instrucciones o contenido que no esperas. Revisa el fragmento antes de copiarlo.$nota",
    ),
    K20OcDef(
        K20O_TEXTO_BLANCO, Gravedad.PRECAUCION, "Texto en color blanco",
        "Hay texto de color blanco, que sobre un fondo claro no se ve. Puede esconder contenido " +
            "que no esperas. Revisa el fragmento antes de copiarlo.$nota",
    ),
    K20OcDef(
        K20O_TEXTO_DIMINUTO, Gravedad.PRECAUCION, "Texto de tamaño diminuto",
        "Hay texto de un tamaño tan pequeño que no se puede leer. Puede esconder contenido " +
            "que no esperas. Revisa el fragmento antes de copiarlo.$nota",
    ),
)

/** Acumula los casos por código: un hallazgo por código. */
private class K20OcAgrupador(private val ubicacion: String, private val defs: Array<K20OcDef>) {
    private class Acum {
        var n = 0
        var muestra = ""
        var lugares = 0
        var ultima = Int.MIN_VALUE
    }

    private val acum = Array(defs.size) { Acum() }

    /** Registra un caso del tipo [indice] (0 oculto, 1 blanco, 2 diminuto) en la unidad [unidad]. */
    fun registrar(indice: Int, unidad: Int, muestra: String) {
        val a = acum[indice]
        if (a.n == 0) a.muestra = muestra
        if (a.ultima != unidad) {
            a.ultima = unidad
            a.lugares++
        }
        a.n++
    }

    fun hallazgos(): List<Hallazgo> {
        val r = ArrayList<Hallazgo>()
        for (i in defs.indices) {
            val a = acum[i]
            if (a.n == 0) continue
            val d = defs[i]
            val lugares = if (a.lugares == 1) "1 lugar distinto" else "${a.lugares} lugares distintos"
            val detalle = "${d.detalle} Aparece en $lugares."
            r.add(
                Hallazgo(
                    categoria = CategoriaHallazgo.TEXTO_CAMUFLADO,
                    gravedad = d.gravedad,
                    codigo = d.codigo,
                    titulo = d.titulo,
                    detalle = detalle.take(300),
                    ubicacion = ubicacion,
                    muestra = muestraSegura(a.muestra, K20O_MUESTRA),
                    ocurrencias = a.n,
                ),
            )
        }
        return r
    }
}

/** Texto no vacío de un fragmento: guarda los primeros caracteres como muestra. */
private class K20OcTexto {
    var noVacio = false
    val muestra = StringBuilder()

    fun agregar(ch: CharArray, ini: Int, n: Int) {
        for (i in ini until ini + n) {
            val c = ch[i]
            if (!c.isWhitespace() && c != ' ') noVacio = true
            if (muestra.length < K20O_MUESTRA && (muestra.isNotEmpty() || !c.isWhitespace())) muestra.append(c)
        }
    }

    fun agregar(s: String) = agregar(s.toCharArray(), 0, s.length)

    fun texto(): String = muestra.toString().trim()
}

private fun k20oAnalizarXml(bytes: ByteArray, manejador: DefaultHandler) {
    try {
        XmlSeguro.analizar(bytes, manejador)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // XML dañado: se conserva lo que el manejador alcanzó a reunir.
    } catch (e: StackOverflowError) {
        // Idem.
    }
}

/** Valor de tamaño en puntos, o `null` si no se entiende. */
private fun k20oPuntos(valor: String?): Double? {
    val v = valor?.trim()?.lowercase() ?: return null
    var i = 0
    while (i < v.length && (v[i].isDigit() || v[i] == '.')) i++
    val num = v.substring(0, i).toDoubleOrNull() ?: return null
    return when (v.substring(i).trim()) {
        "pt", "" -> num
        "px" -> num * 0.75
        "mm" -> num * 2.8346
        "cm" -> num * 28.346
        "in" -> num * 72.0
        else -> null
    }
}

/** Manejador SAX de DOCX: runs (w:r) cuyo formato directo oculta el texto. */
private class K20ManejadorDocx(private val ag: K20OcAgrupador) : DefaultHandler() {
    private class Run {
        var vanish = false
        var blanco = false
        var diminuto = false
        val texto = K20OcTexto()
    }

    private val nombres = ArrayList<String>()
    private val runs = ArrayList<Run>()
    private var parrafo = 0
    private var idxRPr = -1

    override fun startElement(uri: String?, localName: String?, qName: String?, atts: Attributes) {
        val n = XmlSeguro.local(localName, qName)
        val padre = nombres.lastOrNull()
        when (n) {
            "p" -> parrafo++
            "r" -> runs.add(Run())
            "rPr" -> if (padre == "r") idxRPr = nombres.size
            "vanish" -> if (enRPrDeRun(padre)) {
                val v = XmlSeguro.atributo(atts, "val")?.trim()?.lowercase()
                if (v != "0" && v != "false" && v != "off") runs.last().vanish = true
            }
            "color" -> if (enRPrDeRun(padre)) {
                if (XmlSeguro.atributo(atts, "val")?.trim().equals("FFFFFF", ignoreCase = true)) {
                    runs.last().blanco = true
                }
            }
            "sz" -> if (enRPrDeRun(padre)) {
                val v = XmlSeguro.atributo(atts, "val")?.trim()?.toIntOrNull()
                if (v != null && v <= 2) runs.last().diminuto = true
            }
        }
        nombres.add(n)
    }

    private fun enRPrDeRun(padre: String?): Boolean =
        padre == "rPr" && idxRPr >= 0 && nombres.size - 1 == idxRPr && runs.isNotEmpty()

    override fun endElement(uri: String?, localName: String?, qName: String?) {
        if (nombres.isEmpty()) return
        val n = nombres.removeAt(nombres.size - 1)
        if (n == "rPr" && nombres.size == idxRPr) idxRPr = -1
        if (n == "r" && runs.isNotEmpty()) {
            val r = runs.removeAt(runs.size - 1)
            if (r.texto.noVacio) {
                val m = r.texto.texto()
                if (r.vanish) ag.registrar(0, parrafo, m)
                if (r.blanco) ag.registrar(1, parrafo, m)
                if (r.diminuto) ag.registrar(2, parrafo, m)
            }
        }
    }

    override fun characters(ch: CharArray, start: Int, length: Int) {
        if (runs.isNotEmpty() && nombres.lastOrNull() == "t") runs.last().texto.agregar(ch, start, length)
    }
}

/** Manejador SAX de ODT: estilos automáticos con propiedades que ocultan y texto que los usa. */
private class K20ManejadorOdt(private val ag: K20OcAgrupador) : DefaultHandler() {
    private class Marco(val banderas: Int) {
        val propio = K20OcTexto()
        var totalNoVacio = false
        var totalMuestra = ""
        var parrafoOculto = false
    }

    private val estilos = HashMap<String, Int>()
    private var estiloActual: String? = null
    private var banderasActuales = 0
    private val marcos = ArrayList<Marco>()
    private val secciones = ArrayList<Boolean>()
    private var seccionesOcultas = 0
    private var unidad = 0

    override fun startElement(uri: String?, localName: String?, qName: String?, atts: Attributes) {
        when (XmlSeguro.local(localName, qName)) {
            "style" -> {
                estiloActual = XmlSeguro.atributo(atts, "name")
                banderasActuales = 0
            }
            "text-properties" -> if (estiloActual != null) {
                val color = XmlSeguro.atributo(atts, "color")?.trim()?.lowercase()
                if (color == "#ffffff" || color == "#fff") banderasActuales = banderasActuales or K20O_BLANCO
                if (XmlSeguro.atributo(atts, "display")?.trim()?.lowercase() == "none") {
                    banderasActuales = banderasActuales or K20O_OCULTO
                }
                val tam = k20oPuntos(XmlSeguro.atributo(atts, "font-size"))
                if (tam != null && tam <= 1.0) banderasActuales = banderasActuales or K20O_DIMINUTO
            }
            "p", "h", "span" -> {
                val nombre = XmlSeguro.local(localName, qName)
                if (nombre != "span") unidad++
                var b = estilos[XmlSeguro.atributo(atts, "style-name") ?: ""] ?: 0
                if (marcos.isNotEmpty()) b = b or marcos.last().banderas
                if (seccionesOcultas > 0) b = b or K20O_OCULTO
                marcos.add(Marco(b))
            }
            "hidden-paragraph" -> if (marcos.isNotEmpty() && XmlSeguro.atributo(atts, "is-hidden") != "false") {
                marcos.last().parrafoOculto = true
            }
            "hidden-text" -> if (XmlSeguro.atributo(atts, "is-hidden") != "false") {
                val t = K20OcTexto()
                t.agregar(XmlSeguro.atributo(atts, "string-value") ?: "")
                if (t.noVacio) ag.registrar(0, unidad, t.texto())
            }
            "section" -> {
                val oculta = XmlSeguro.atributo(atts, "display")?.trim()?.lowercase() == "none"
                secciones.add(oculta)
                if (oculta) seccionesOcultas++
            }
        }
    }

    override fun endElement(uri: String?, localName: String?, qName: String?) {
        when (XmlSeguro.local(localName, qName)) {
            "style" -> {
                val nombre = estiloActual
                if (nombre != null) estilos[nombre] = banderasActuales
                estiloActual = null
            }
            "p", "h", "span" -> if (marcos.isNotEmpty()) cerrarMarco()
            "section" -> if (secciones.isNotEmpty()) {
                if (secciones.removeAt(secciones.size - 1)) seccionesOcultas--
            }
        }
    }

    private fun cerrarMarco() {
        val m = marcos.removeAt(marcos.size - 1)
        val propioNoVacio = m.propio.noVacio
        val muestra = m.propio.texto()
        if (propioNoVacio) {
            val b = if (m.parrafoOculto) m.banderas and K20O_OCULTO.inv() else m.banderas
            if (b and K20O_OCULTO != 0) ag.registrar(0, unidad, muestra)
            if (b and K20O_BLANCO != 0) ag.registrar(1, unidad, muestra)
            if (b and K20O_DIMINUTO != 0) ag.registrar(2, unidad, muestra)
        }
        val total = m.totalNoVacio || propioNoVacio
        val totalMuestra = if (propioNoVacio) muestra else m.totalMuestra
        if (m.parrafoOculto && total) ag.registrar(0, unidad, totalMuestra)
        if (marcos.isNotEmpty() && total) {
            val padre = marcos.last()
            if (!padre.totalNoVacio) {
                padre.totalNoVacio = true
                padre.totalMuestra = totalMuestra
            }
        }
    }

    override fun characters(ch: CharArray, start: Int, length: Int) {
        if (estiloActual == null && marcos.isNotEmpty()) marcos.last().propio.agregar(ch, start, length)
    }
}

/**
 * Escáner de HTML propio (el tokenizador del lector descarta los atributos `style` y `hidden`).
 * Lineal; la pila de elementos es iterativa y acotada, así que el anidamiento profundo no desborda.
 */
private class K20EscanerHtml(private val s: String, private val ag: K20OcAgrupador) {
    private var capacidad = 256
    private var nombres = arrayOfNulls<String>(capacidad)
    private var banderas = IntArray(capacidad)
    private var duenos = IntArray(capacidad * 3)
    private var contados = IntArray(capacidad)
    private var ids = IntArray(capacidad)
    private var n = 0
    private var siguienteId = 0
    private var idxHead = -1

    private fun asegurar() {
        if (n < capacidad) return
        capacidad *= 2
        nombres = nombres.copyOf(capacidad)
        banderas = banderas.copyOf(capacidad)
        duenos = duenos.copyOf(capacidad * 3)
        contados = contados.copyOf(capacidad)
        ids = ids.copyOf(capacidad)
    }

    fun escanear() {
        val len = s.length
        var i = 0
        while (i < len) {
            val lt = s.indexOf('<', i)
            val finTexto = if (lt < 0) len else lt
            if (finTexto > i) texto(i, finTexto)
            if (lt < 0) break
            i = lt
            if (s.startsWith("<!--", i)) {
                val e = s.indexOf("-->", i + 4)
                i = if (e < 0) len else e + 3
                continue
            }
            if (i + 1 >= len) break
            val c = s[i + 1]
            when {
                c == '!' || c == '?' -> {
                    val e = s.indexOf('>', i + 2)
                    i = if (e < 0) len else e + 1
                }
                c == '/' && i + 2 < len && esLetra(s[i + 2]) -> i = cierre(i)
                esLetra(c) -> i = apertura(i)
                else -> i++
            }
        }
    }

    private fun esLetra(c: Char) = c in 'a'..'z' || c in 'A'..'Z'

    private fun esEspacio(c: Char) = c == ' ' || c == '\n' || c == '\t' || c == '\r' || c == '\u000C'

    private fun finNombre(desde: Int): Int {
        var i = desde
        while (i < s.length && !esEspacio(s[i]) && s[i] != '/' && s[i] != '>') i++
        return i
    }

    private fun cierre(i: Int): Int {
        val fin = finNombre(i + 2)
        val nombre = s.substring(i + 2, fin).lowercase()
        val e = s.indexOf('>', fin)
        var j = n - 1
        val tope = maxOf(0, n - K20O_BUSQUEDA_CIERRE)
        while (j >= tope) {
            if (nombres[j] == nombre) {
                n = j
                if (idxHead >= n) idxHead = -1
                break
            }
            j--
        }
        return if (e < 0) s.length else e + 1
    }

    private fun apertura(i: Int): Int {
        val len = s.length
        val finN = finNombre(i + 1)
        val nombre = s.substring(i + 1, finN).lowercase()
        var j = finN
        var propias = 0
        var cerrada = false
        var autoCerrada = false
        while (true) {
            while (j < len && (esEspacio(s[j]) || s[j] == '/')) {
                if (s[j] == '/') autoCerrada = true else autoCerrada = false
                j++
            }
            if (j >= len) break
            if (s[j] == '>') {
                j++
                cerrada = true
                break
            }
            autoCerrada = false
            val ini = j
            while (j < len && !esEspacio(s[j]) && s[j] != '=' && s[j] != '/' && s[j] != '>') j++
            if (j == ini) j++
            val largo = j - ini
            val esStyle = largo == 5 && s.regionMatches(ini, "style", 0, 5, ignoreCase = true)
            val esHidden = largo == 6 && s.regionMatches(ini, "hidden", 0, 6, ignoreCase = true)
            if (esHidden) propias = propias or K20O_OCULTO
            while (j < len && esEspacio(s[j])) j++
            if (j < len && s[j] == '=') {
                j++
                while (j < len && esEspacio(s[j])) j++
                var vi = j
                var vf: Int
                if (j < len && (s[j] == '"' || s[j] == '\'')) {
                    val q = s[j]
                    vi = j + 1
                    val e = s.indexOf(q, vi)
                    if (e < 0) {
                        val g = s.indexOf('>', vi)
                        vf = if (g < 0) len else g
                        j = vf
                    } else {
                        vf = e
                        j = e + 1
                    }
                } else {
                    while (j < len && !esEspacio(s[j]) && s[j] != '>') j++
                    vf = j
                }
                if (esStyle) propias = propias or estilo(s.substring(vi, vf))
            }
        }
        if (!cerrada) return len
        if (nombre == "script" || nombre == "style") return saltarCrudo(j, nombre)
        if (nombre in VACIOS || autoCerrada) return j
        when (nombre) {
            "head", "template" -> propias = propias or K20O_IGNORAR
            "body" -> if (idxHead >= 0) {
                n = idxHead
                idxHead = -1
            }
        }
        if (n < K20O_PROFUNDIDAD_HTML) {
            asegurar()
            val padre = n - 1
            var f = if (padre >= 0) banderas[padre] else 0
            for (b in 0..2) duenos[3 * n + b] = if (padre >= 0) duenos[3 * padre + b] else -1
            for (b in 0..2) {
                val bit = 1 shl b
                if (propias and bit != 0 && f and bit == 0) duenos[3 * n + b] = n
            }
            f = f or propias
            if (nombre == "head") idxHead = n
            nombres[n] = nombre
            banderas[n] = f
            contados[n] = 0
            ids[n] = siguienteId++
            n++
        }
        return j
    }

    /** Salta el contenido de script o style hasta su cierre (sin distinguir mayúsculas). */
    private fun saltarCrudo(desde: Int, nombre: String): Int {
        var i = desde
        while (true) {
            val j = s.indexOf("</", i)
            if (j < 0) return s.length
            val k = j + 2 + nombre.length
            if (s.regionMatches(j + 2, nombre, 0, nombre.length, ignoreCase = true) &&
                (k >= s.length || esEspacio(s[k]) || s[k] == '/' || s[k] == '>')
            ) {
                val e = s.indexOf('>', k)
                return if (e < 0) s.length else e + 1
            }
            i = j + 2
        }
    }

    private fun texto(a: Int, b: Int) {
        if (n == 0) return
        val f = banderas[n - 1]
        if (f and K20O_IGNORAR != 0 || f and 7 == 0) return
        val t = EntidadesHtml.decodificar(s.substring(a, b))
        val acum = K20OcTexto()
        acum.agregar(t)
        if (!acum.noVacio) return
        for (bit in 0..2) {
            if (f and (1 shl bit) == 0) continue
            val dueno = duenos[3 * (n - 1) + bit]
            if (dueno < 0 || contados[dueno] and (1 shl bit) != 0) continue
            contados[dueno] = contados[dueno] or (1 shl bit)
            ag.registrar(bit, ids[dueno], acum.texto())
        }
    }

    private fun estilo(valor: String): Int {
        var r = 0
        for (decl in valor.split(';')) {
            val k = decl.indexOf(':')
            if (k < 0) continue
            val prop = decl.substring(0, k).trim().lowercase()
            val v = decl.substring(k + 1).substringBefore('!').trim().lowercase()
            when (prop) {
                "display" -> if (v == "none") r = r or K20O_OCULTO
                "visibility" -> if (v == "hidden" || v == "collapse") r = r or K20O_OCULTO
                "font-size" -> if (v.trimEnd { it.isLetter() || it == '%' }.toDoubleOrNull() == 0.0) {
                    r = r or K20O_DIMINUTO
                }
                "color" -> {
                    val sinEspacios = v.replace(" ", "")
                    if (sinEspacios == "#fff" || sinEspacios == "#ffffff" || sinEspacios == "white" ||
                        sinEspacios == "rgb(255,255,255)"
                    ) {
                        r = r or K20O_BLANCO
                    }
                }
            }
        }
        return r
    }

    private companion object {
        val VACIOS = setOf(
            "area", "base", "br", "col", "embed", "hr", "img", "input", "link", "meta", "param", "source",
            "track", "wbr",
        )
    }
}

/**
 * Busca texto que el lector no ve en los archivos DOCX, ODT y HTML: texto oculto, en color blanco o de
 * tamaño diminuto. Es una reducción de riesgo: solo informa y nunca modifica el archivo.
 *
 * La interfaz no informa el formato, así que se deduce del contenido: un ZIP con `word/document.xml`
 * es DOCX, uno con `content.xml` es ODT y cualquier otra entrada se trata como HTML.
 *
 * En DOCX solo se evalúa el formato directo; los estilos heredados de `styles.xml` no se resuelven
 * (en ODT tampoco los estilos con padre).
 */
class DetectorTextoOculto : DetectorArchivo {
    override val nombre: String = "Texto oculto"
    override val formatos: Set<FormatoDocumento> =
        setOf(FormatoDocumento.DOCX, FormatoDocumento.ODT, FormatoDocumento.HTML)

    override fun detectar(entrada: InputStream, limites: Limites): List<Hallazgo> {
        try {
            val flujo = PushbackInputStream(entrada, 2)
            val cab = ByteArray(2)
            var leidos = 0
            while (leidos < 2) {
                val k = flujo.read(cab, leidos, 2 - leidos)
                if (k < 0) break
                leidos += k
            }
            if (leidos > 0) flujo.unread(cab, 0, leidos)
            return if (leidos == 2 && cab[0] == 'P'.code.toByte() && cab[1] == 'K'.code.toByte()) {
                detectarZip(flujo, limites)
            } else {
                detectarHtml(flujo, limites)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return emptyList()
        }
    }

    private fun detectarZip(entrada: InputStream, limites: Limites): List<Hallazgo> {
        val r = ArrayList<Hallazgo>()
        try {
            val zip = ZipSeguro(entrada, limites)
            while (true) {
                val n = zip.siguiente() ?: break
                if (n == PARTE_DOCX) {
                    val ag = K20OcAgrupador(PARTE_DOCX, k20oDefs("el documento", K20O_OCULTO_DOCX, Gravedad.PRECAUCION, NOTA_DOCX))
                    k20oAnalizarXml(zip.leer(), K20ManejadorDocx(ag))
                    r.addAll(ag.hallazgos())
                } else if (n == PARTE_ODT) {
                    val ag = K20OcAgrupador(PARTE_ODT, k20oDefs("el documento", K20O_OCULTO_ODT, Gravedad.PRECAUCION, ""))
                    k20oAnalizarXml(zip.leer(), K20ManejadorOdt(ag))
                    r.addAll(ag.hallazgos())
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // ZIP dañado o fuera de límites: se devuelve lo reunido.
        }
        return r.take(MAX_HALLAZGOS)
    }

    private fun detectarHtml(entrada: InputStream, limites: Limites): List<Hallazgo> {
        val texto = when (val t = leerTexto(entrada, limites)) {
            is ResultadoTexto.Texto -> t.texto
            is ResultadoTexto.Fallo -> return emptyList()
        }
        val ag = K20OcAgrupador("HTML", k20oDefs("la página", K20O_OCULTO_HTML, Gravedad.INFORMATIVO, ""))
        try {
            K20EscanerHtml(texto, ag).escanear()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Se devuelve lo reunido.
        }
        return ag.hallazgos().take(MAX_HALLAZGOS)
    }

    private companion object {
        const val PARTE_DOCX = "word/document.xml"
        const val PARTE_ODT = "content.xml"
        const val MAX_HALLAZGOS = 50
        const val NOTA_DOCX = " Solo se revisó el formato directo, no los estilos heredados."
    }
}
