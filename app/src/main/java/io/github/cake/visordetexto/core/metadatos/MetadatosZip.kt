package io.github.cake.visordetexto.core.metadatos

import io.github.cake.visordetexto.core.documento.CodigoError
import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.documento.lectores.ErrorLectura
import io.github.cake.visordetexto.core.documento.lectores.XmlSeguro
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.FilterInputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.concurrent.CancellationException
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler

private const val MAX_VALOR = 500
private const val MAX_PARTE = 4 * 1024 * 1024
private const val TAM_ANILLO = 70_000

private const val XML_CORE_VACIO =
    "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
        "<cp:coreProperties xmlns:cp=\"http://schemas.openxmlformats.org/package/2006/metadata/core-properties\" " +
        "xmlns:dc=\"http://purl.org/dc/elements/1.1/\" xmlns:dcterms=\"http://purl.org/dc/terms/\" " +
        "xmlns:dcmitype=\"http://purl.org/dc/dcmitype/\" xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\"/>"
private const val XML_APP_VACIO =
    "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
        "<Properties xmlns=\"http://schemas.openxmlformats.org/officeDocument/2006/extended-properties\" " +
        "xmlns:vt=\"http://schemas.openxmlformats.org/officeDocument/2006/docPropsVTypes\"/>"
private const val XML_CUSTOM_VACIO =
    "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
        "<Properties xmlns=\"http://schemas.openxmlformats.org/officeDocument/2006/custom-properties\" " +
        "xmlns:vt=\"http://schemas.openxmlformats.org/officeDocument/2006/docPropsVTypes\"/>"

private val ORDEN_PARTES =
    listOf("docProps/core.xml", "docProps/app.xml", "docProps/custom.xml", "xl/workbook.xml", "meta.xml")

/** Recorta [valor] a 500 caracteres sin partir un par sustituto; devuelve el texto sin espacios en los bordes. */
internal fun recortarValor(valor: String): String {
    val t = valor.trim()
    if (t.length <= MAX_VALOR) return t
    var fin = MAX_VALOR
    if (Character.isHighSurrogate(t[fin - 1])) fin--
    return t.substring(0, fin)
}

/** Crea un campo, o `null` si el valor queda vacío (los campos vacíos no se listan). */
internal fun campoNuevo(clave: String, etiqueta: String, valor: String, origen: String): CampoMetadato? {
    val v = recortarValor(valor)
    return if (v.isEmpty()) null else CampoMetadato(clave, etiqueta, v, origen)
}

private fun esDigito(c: Char) = c in '0'..'9'

private fun digitos(t: String, desde: Int, hasta: Int): Boolean {
    if (hasta > t.length) return false
    for (i in desde until hasta) if (!esDigito(t[i])) return false
    return true
}

/** Convierte una zona "+HH:MM", "+HHMM" o "+HH" en "+HH:MM", o `null` si no se entiende. */
private fun zonaLegible(z: String): String? {
    if (z.isEmpty() || (z[0] != '+' && z[0] != '-')) return null
    val r = z.substring(1)
    return when {
        r.length == 2 && digitos(r, 0, 2) -> "${z[0]}$r:00"
        r.length == 4 && digitos(r, 0, 4) -> "${z[0]}${r.substring(0, 2)}:${r.substring(2)}"
        r.length == 5 && r[2] == ':' && digitos(r, 0, 2) && digitos(r, 3, 5) -> z
        else -> null
    }
}

/**
 * Formatea una fecha ISO 8601: `2024-05-01T10:20:00Z` pasa a `2024-05-01 10:20 UTC`.
 * Si no se puede interpretar devuelve el texto crudo.
 */
internal fun formatearFechaIso(texto: String): String {
    val t = texto.trim()
    if (t.length < 10 || !digitos(t, 0, 4) || t[4] != '-' || !digitos(t, 5, 7) || t[7] != '-' || !digitos(t, 8, 10)) return t
    val fecha = t.substring(0, 10)
    if (t.length == 10) return fecha
    if (t[10] != 'T' && t[10] != ' ') return t
    if (t.length < 16 || !digitos(t, 11, 13) || t[13] != ':' || !digitos(t, 14, 16)) return t
    val base = "$fecha ${t.substring(11, 16)}"
    var i = 16
    if (i < t.length && t[i] == ':') {
        if (!digitos(t, i + 1, i + 3)) return t
        i += 3
        if (i < t.length && (t[i] == '.' || t[i] == ',')) {
            i++
            while (i < t.length && esDigito(t[i])) i++
        }
    }
    val resto = t.substring(i)
    return when {
        resto.isEmpty() -> base
        resto == "Z" || resto == "z" -> "$base UTC"
        else -> zonaLegible(resto)?.let { "$base ($it)" } ?: t
    }
}

/**
 * Formatea una fecha PDF: `D:20240501102000+02'00'` pasa a `2024-05-01 10:20 (+02:00)`.
 * Si no se puede interpretar devuelve el texto crudo.
 */
internal fun formatearFechaPdf(texto: String): String {
    val t = texto.trim()
    var s = if (t.startsWith("D:")) t.substring(2) else t
    if (s.length < 8 || !digitos(s, 0, 8)) return t
    val fecha = "${s.substring(0, 4)}-${s.substring(4, 6)}-${s.substring(6, 8)}"
    s = s.substring(8)
    var hora = "00"
    var min = "00"
    if (s.length >= 2 && digitos(s, 0, 2)) {
        hora = s.substring(0, 2)
        s = s.substring(2)
        if (s.length >= 2 && digitos(s, 0, 2)) {
            min = s.substring(0, 2)
            s = s.substring(2)
            if (s.length >= 2 && digitos(s, 0, 2)) s = s.substring(2) // segundos
        }
    }
    val base = "$fecha $hora:$min"
    if (s.isEmpty()) return base
    if (s[0] == 'Z' || s[0] == 'z') return "$base UTC"
    if (s[0] != '+' && s[0] != '-') return t
    val sinComillas = s.substring(1).replace("'", "")
    if (sinComillas.length < 2 || !digitos(sinComillas, 0, sinComillas.length)) return t
    val hh = sinComillas.substring(0, 2)
    val mm = if (sinComillas.length >= 4) sinComillas.substring(2, 4) else "00"
    return "$base (${s[0]}$hh:$mm)"
}

/** Busca un patrón en un flujo por bloques, sin guardar el flujo (algoritmo KMP, tiempo lineal). */
/** Algo que recibe un flujo por bloques. */
internal interface AlimentaBloques {
    /** Procesa los primeros [n] bytes de [b]. */
    fun alimentar(b: ByteArray, n: Int)
}

/** Busca un patrón en un flujo por bloques (KMP). */
internal class BuscadorKmp(patron: String) : AlimentaBloques {
    private val p = patron.toByteArray(Charsets.ISO_8859_1)
    private val fallo = IntArray(p.size)
    private var k = 0

    /** `true` en cuanto el patrón apareció en algún bloque alimentado. */
    var encontrado = false
        private set

    init {
        var j = 0
        for (i in 1 until p.size) {
            while (j > 0 && p[i] != p[j]) j = fallo[j - 1]
            if (p[i] == p[j]) j++
            fallo[i] = j
        }
    }

    /** Olvida una coincidencia parcial (al empezar otra entrada); conserva `encontrado`. */
    fun reiniciar() {
        k = 0
    }

    override fun alimentar(b: ByteArray, n: Int) {
        if (encontrado) return
        for (i in 0 until n) {
            while (k > 0 && b[i] != p[k]) k = fallo[k - 1]
            if (b[i] == p[k]) k++
            if (k == p.size) {
                encontrado = true
                return
            }
        }
    }
}

/**
 * Acumula lo que se ve al recorrer un ZIP y que no se quita: comentarios, cambios registrados,
 * imágenes y miniatura. Todo con búsquedas lineales.
 */
internal class PistasZip {
    private var comentariosPorNombre = false
    private var imagenes = 0
    private var miniatura = false
    private var customXml = false
    private var impresora = false
    private val buscaCambios = BuscadorKmp("w:author=")
    private val buscaAnotaciones = BuscadorKmp("office:annotation")
    private val buscaOdfCambios = BuscadorKmp("text:tracked-changes")
    private var usaAnotaciones = false

    private class Doble(val a: BuscadorKmp, val b: BuscadorKmp) : AlimentaBloques {
        override fun alimentar(b: ByteArray, n: Int) {
            a.alimentar(b, n)
            this.b.alimentar(b, n)
        }
    }

    private val buscaContentOdf = Doble(buscaAnotaciones, buscaOdfCambios)

    /** Registra el nombre de una entrada. */
    fun nombre(n: String) {
        if (n.endsWith("/")) return
        if (n.startsWith("word/comments") || n.startsWith("xl/comments") || n.startsWith("xl/threadedComments") ||
            n.startsWith("ppt/comments") || n.startsWith("ppt/commentAuthors") || n == "ppt/authors.xml"
        ) {
            comentariosPorNombre = true
        }
        if (n.startsWith("word/media/") || n.startsWith("xl/media/") || n.startsWith("ppt/media/") ||
            n.startsWith("Pictures/")
        ) {
            imagenes++
        }
        if (n.startsWith("docProps/thumbnail") || n.startsWith("Thumbnails/")) miniatura = true
        if (n.startsWith("customXml/")) customXml = true
        if (n == "settings.xml") impresora = true
    }

    /** Buscador a alimentar con el contenido de la entrada [n], o `null` si no hay que mirarla por dentro. */
    fun buscador(n: String): AlimentaBloques? = when {
        n == "content.xml" -> {
            usaAnotaciones = true
            buscaAnotaciones.reiniciar()
            buscaOdfCambios.reiniciar()
            buscaContentOdf
        }
        n.startsWith("word/") && n.endsWith(".xml") && n.indexOf('/', 5) < 0 && !n.startsWith("word/comments") -> {
            buscaCambios.reiniciar()
            buscaCambios
        }
        else -> null
    }

    /** Observaciones en español, en un orden fijo. */
    fun observaciones(): List<String> {
        val o = ArrayList<String>()
        if (comentariosPorNombre || (usaAnotaciones && buscaAnotaciones.encontrado)) {
            o.add("Hay comentarios con nombres de autor que no se quitan")
        }
        if (buscaCambios.encontrado || buscaOdfCambios.encontrado) {
            o.add("Hay cambios registrados con nombres de autor que no se quitan")
        }
        if (customXml) o.add("Contiene datos XML personalizados que no se quitan")
        if (imagenes == 1) {
            o.add("Contiene 1 imagen que puede tener sus propios metadatos (por ejemplo, ubicación GPS); no se revisa")
        } else if (imagenes > 1) {
            o.add("Contiene $imagenes imágenes que pueden tener sus propios metadatos (por ejemplo, ubicación GPS); no se revisan")
        }
        if (miniatura) o.add("Tiene una miniatura de la primera página")
        if (impresora) o.add("Puede incluir el nombre de la impresora")
        return o
    }
}
/**
 * Flujo que cuenta los bytes comprimidos consumidos, recuerda la cabecera y la cola de lo leído
 * (para detectar un ZIP truncado u OLE cifrado) y respeta el tamaño máximo de entrada. No cierra el original.
 */
private class EntradaContada(entrada: InputStream, private val maximo: Long) : FilterInputStream(entrada) {
    var consumidos = 0L
        private set
    private val cabecera = ByteArray(8)
    private var cabLlena = 0
    private val anillo = ByteArray(TAM_ANILLO)
    private var pos = 0
    private var lleno = 0
    private val uno = ByteArray(1)

    private fun registrar(b: ByteArray, off: Int, n: Int) {
        consumidos += n
        if (consumidos > maximo) throw ErrorLectura(CodigoError.LIMITE_EXCEDIDO, "El archivo supera el tamaño máximo permitido")
        var k = 0
        while (cabLlena < cabecera.size && k < n) cabecera[cabLlena++] = b[off + k++]
        for (j in (if (n > TAM_ANILLO) n - TAM_ANILLO else 0) until n) {
            anillo[pos] = b[off + j]
            pos = (pos + 1) % TAM_ANILLO
        }
        lleno = minOf(TAM_ANILLO, lleno + n)
    }

    override fun read(): Int {
        val b = super.read()
        if (b >= 0) {
            uno[0] = b.toByte()
            registrar(uno, 0, 1)
        }
        return b
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        val n = super.read(b, off, len)
        if (n > 0) registrar(b, off, n)
        return n
    }

    override fun skip(n: Long): Long {
        // Se lee en vez de saltar para que los contadores vean todos los bytes.
        val tmp = ByteArray(minOf(n, 4096L).toInt().coerceAtLeast(1))
        val r = read(tmp, 0, tmp.size)
        return if (r < 0) 0 else r.toLong()
    }

    /** No cierra el flujo original. */
    override fun close() = Unit

    /** `true` si la cabecera es la de un archivo OLE (documento de Office cifrado). */
    fun esOle(): Boolean {
        val ole = byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte(), 0xA1.toByte(), 0xB1.toByte(), 0x1A, 0xE1.toByte())
        return cabLlena == 8 && cabecera.contentEquals(ole)
    }

    /**
     * Lee lo que quede de la entrada (contándolo contra el tamaño máximo) y devuelve `true` si en los
     * últimos bytes aparece el registro de fin del directorio central (PK 05 06). Sin él, el ZIP está truncado.
     */
    fun terminaConDirectorioCentral(): Boolean {
        val tmp = ByteArray(8192)
        while (read(tmp, 0, tmp.size) >= 0) {
            // Solo se recorre para que el anillo guarde la cola.
        }
        if (lleno < 22) return false
        val lin = ByteArray(lleno)
        val ini = (pos - lleno + TAM_ANILLO) % TAM_ANILLO
        for (j in 0 until lleno) lin[j] = anillo[(ini + j) % TAM_ANILLO]
        for (j in lleno - 22 downTo 0) {
            if (lin[j] == 'P'.code.toByte() && lin[j + 1] == 'K'.code.toByte() &&
                lin[j + 2].toInt() == 5 && lin[j + 3].toInt() == 6
            ) {
                return true
            }
        }
        return false
    }
}

/**
 * Recorre un ZIP en flujo con los mismos límites que ZipSeguro: entradas, total descomprimido y razón
 * de compresión (sobre bytes reales, no sobre la cabecera). No cierra la entrada.
 */
internal class RecorridoZip(entrada: InputStream, private val limites: Limites) {
    private val contada = EntradaContada(entrada, limites.maxBytesEntrada)
    private val zip = ZipInputStream(contada)
    private var total = 0L
    private var actual: ZipEntry? = null
    private var inicio = 0L
    private val buf = ByteArray(16 * 1024)

    /** Entradas vistas hasta ahora. */
    var entradas = 0
        private set

    /** Avanza a la siguiente entrada (descartando lo que quede de la actual) o devuelve `null` al final. */
    fun siguiente(): ZipEntry? {
        if (actual != null) descartar()
        val e = zip.nextEntry ?: return null
        entradas++
        if (entradas > limites.maxEntradasZip) throw ErrorLectura(CodigoError.LIMITE_EXCEDIDO, "El ZIP tiene demasiadas entradas")
        actual = e
        inicio = contada.consumidos
        return e
    }

    /** Lee el resto de la entrada actual y entrega cada bloque a [destino], contando contra los límites. */
    fun leerEntrada(destino: (ByteArray, Int) -> Unit) {
        val e = actual ?: return
        var leido = 0L
        while (true) {
            val n = zip.read(buf, 0, buf.size)
            if (n < 0) break
            total += n
            leido += n
            if (total > limites.maxBytesDescomprimidos) {
                throw ErrorLectura(CodigoError.LIMITE_EXCEDIDO, "El contenido descomprimido supera el máximo")
            }
            val comprimido = if (e.compressedSize > 0) e.compressedSize else contada.consumidos - inicio
            if (comprimido > 0 && leido > comprimido * limites.maxRazonCompresion.toLong()) {
                throw ErrorLectura(CodigoError.LIMITE_EXCEDIDO, "Razón de compresión sospechosa")
            }
            destino(buf, n)
        }
        actual = null
    }

    /** Descarta el resto de la entrada actual (contándolo). */
    fun descartar() = leerEntrada { _, _ -> }

    /** Lee la entrada actual en memoria, guardando como máximo [max] bytes (el resto se cuenta y se descarta). */
    fun leerAcotado(max: Int): ByteArray {
        val o = ByteArrayOutputStream()
        leerEntrada { b, n ->
            val libre = max - o.size()
            if (libre > 0) o.write(b, 0, minOf(n, libre))
        }
        return o.toByteArray()
    }

    /** `true` si el ZIP termina con su directorio central (no está truncado). Consume el resto de la entrada. */
    fun terminoCompleto(): Boolean = contada.terminaConDirectorioCentral()

    /** `true` si el archivo parece un contenedor OLE (documento de Office cifrado con contraseña). */
    fun esOle(): Boolean = contada.esOle()
}

private class Elemento(val local: String, val texto: String, val nombre: String?, val href: String?)

/** Recoge los elementos de una profundidad dada con su texto (incluido el de sus hijos) y atributos name/href. */
private class ManejadorHojas(private val profundidad: Int) : DefaultHandler() {
    val elementos = ArrayList<Elemento>()
    private var nivel = 0
    private var local = ""
    private var nombre: String? = null
    private var href: String? = null
    private val sb = StringBuilder()

    override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes) {
        nivel++
        if (nivel == profundidad) {
            local = XmlSeguro.local(localName, qName)
            nombre = XmlSeguro.atributo(attributes, "name")
            href = XmlSeguro.atributo(attributes, "href")
            sb.setLength(0)
        }
    }

    override fun characters(ch: CharArray, start: Int, length: Int) {
        if (nivel >= profundidad && sb.length < 4 * MAX_VALOR) sb.append(ch, start, length)
    }

    override fun endElement(uri: String?, localName: String?, qName: String?) {
        if (nivel == profundidad) elementos.add(Elemento(local, sb.toString(), nombre, href))
        nivel--
    }
}

private class Def(
    val local: String,
    val clave: String,
    val etiqueta: String,
    val fecha: Boolean = false,
    val usaHref: Boolean = false,
    val unir: Boolean = false,
)

private val DEFS_CORE = listOf(
    Def("title", "titulo", "Título"),
    Def("subject", "asunto", "Asunto"),
    Def("creator", "autor", "Autor"),
    Def("lastModifiedBy", "ultimoModificadoPor", "Modificado por"),
    Def("keywords", "palabrasClave", "Palabras clave"),
    Def("description", "comentarios", "Comentarios"),
    Def("created", "creado", "Creado", fecha = true),
    Def("modified", "modificado", "Modificado", fecha = true),
    Def("revision", "revision", "Revisión"),
    Def("category", "categoria", "Categoría"),
    Def("contentStatus", "estado", "Estado del contenido"),
)

private val DEFS_APP = listOf(
    Def("Application", "aplicacion", "Aplicación"),
    Def("AppVersion", "versionAplicacion", "Versión de la aplicación"),
    Def("Company", "empresa", "Empresa"),
    Def("Manager", "gerente", "Gerente"),
    Def("Template", "plantilla", "Plantilla"),
    Def("TotalTime", "tiempoEdicion", "Tiempo de edición (min)"),
)

private val DEFS_ODF = listOf(
    Def("title", "titulo", "Título"),
    Def("subject", "asunto", "Asunto"),
    Def("initial-creator", "autor", "Autor"),
    Def("creator", "ultimoModificadoPor", "Modificado por"),
    Def("keyword", "palabrasClave", "Palabras clave", unir = true),
    Def("description", "comentarios", "Comentarios"),
    Def("creation-date", "creado", "Creado", fecha = true),
    Def("date", "modificado", "Modificado", fecha = true),
    Def("generator", "aplicacion", "Aplicación"),
    Def("template", "plantilla", "Plantilla", usaHref = true),
    Def("editing-cycles", "revision", "Revisión"),
    Def("editing-duration", "tiempoEdicion", "Tiempo de edición"),
)

/** Lectura de las partes XML de metadatos de OOXML y ODF. Todas devuelven `null` si el XML no se pudo leer. */
private object MetaXml {
    private fun elementos(bytes: ByteArray, profundidad: Int): List<Elemento>? =
        try {
            val m = ManejadorHojas(profundidad)
            XmlSeguro.analizar(bytes, m)
            m.elementos
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }

    private fun construir(elems: List<Elemento>, defs: List<Def>, origen: String): ArrayList<CampoMetadato> {
        val r = ArrayList<CampoMetadato>()
        for (d in defs) {
            val candidatos = elems.filter { it.local == d.local }
            val valor = when {
                d.unir -> candidatos.map { it.texto.trim() }.filter { it.isNotEmpty() }.joinToString(", ")
                d.usaHref -> candidatos.firstNotNullOfOrNull { it.href?.trim()?.takeIf { h -> h.isNotEmpty() } } ?: ""
                else -> candidatos.firstOrNull { it.texto.isNotBlank() }?.texto ?: ""
            }
            val v = if (d.fecha) formatearFechaIso(valor) else valor
            campoNuevo(d.clave, d.etiqueta, v, origen)?.let { r.add(it) }
        }
        return r
    }

    fun core(bytes: ByteArray): List<CampoMetadato>? =
        elementos(bytes, 2)?.let { construir(it, DEFS_CORE, "docProps/core.xml") }

    fun app(bytes: ByteArray): List<CampoMetadato>? =
        elementos(bytes, 2)?.let { construir(it, DEFS_APP, "docProps/app.xml") }

    fun custom(bytes: ByteArray): List<CampoMetadato>? {
        val elems = elementos(bytes, 2) ?: return null
        val r = ArrayList<CampoMetadato>()
        for (e in elems) {
            if (e.local != "property") continue
            val etiqueta = e.nombre?.trim().takeUnless { it.isNullOrEmpty() } ?: "Propiedad personalizada"
            campoNuevo("propiedadPersonalizada", etiqueta, e.texto, "docProps/custom.xml")?.let { r.add(it) }
        }
        return r
    }

    fun odf(bytes: ByteArray): List<CampoMetadato>? {
        val elems = elementos(bytes, 3) ?: return null
        val r = construir(elems, DEFS_ODF, "meta.xml")
        for (e in elems) {
            if (e.local != "user-defined") continue
            val etiqueta = e.nombre?.trim().takeUnless { it.isNullOrEmpty() } ?: "Propiedad personalizada"
            campoNuevo("propiedadPersonalizada", etiqueta, e.texto, "meta.xml")?.let { r.add(it) }
        }
        return r
    }

    /** Posición [inicio, fin) del valor del atributo `url` de `x15ac:absPath` (como bytes), o `null`. Búsqueda lineal. */
    fun rangoAbsPath(bytes: ByteArray): IntRange? {
        val t = String(bytes, Charsets.ISO_8859_1)
        var desde = 0
        while (true) {
            val p = t.indexOf("absPath", desde)
            if (p < 0) return null
            desde = p + 1
            val ini = t.lastIndexOf('<', p)
            if (ini < 0 || t.indexOf('>', ini) < p) continue
            val fin = t.indexOf('>', p)
            if (fin < 0) return null
            val u = t.indexOf("url=", p)
            if (u < 0 || u > fin) continue
            val q = u + 4
            if (q >= t.length || (t[q] != '"' && t[q] != '\'')) continue
            val cierre = t.indexOf(t[q], q + 1)
            if (cierre < 0 || cierre > fin) continue
            return (q + 1) until cierre
        }
    }

    fun workbook(bytes: ByteArray): List<CampoMetadato>? {
        val r = rangoAbsPath(bytes) ?: return emptyList()
        val valor = String(bytes, r.first, r.last + 1 - r.first, Charsets.UTF_8)
        return listOfNotNull(campoNuevo("rutaArchivo", "Ruta del archivo en el equipo", valor, "xl/workbook.xml"))
    }

    /** Copia de [bytes] con el valor de `absPath url` vacío; el resto queda igual byte a byte. */
    fun workbookSinRuta(bytes: ByteArray): ByteArray {
        val r = rangoAbsPath(bytes) ?: return bytes
        return bytes.copyOfRange(0, r.first) + bytes.copyOfRange(r.last + 1, bytes.size)
    }

    /** Valor de `office:version` del original (solo dígitos y puntos), o "1.2". */
    fun versionOdf(bytes: ByteArray): String {
        val t = String(bytes, 0, minOf(bytes.size, 8192), Charsets.ISO_8859_1)
        val marca = "office:version=\""
        val k = t.indexOf(marca)
        if (k < 0) return "1.2"
        val ini = k + marca.length
        val fin = t.indexOf('"', ini)
        if (fin < 0 || fin - ini > 8 || fin == ini) return "1.2"
        val v = t.substring(ini, fin)
        return if (v.all { it.isDigit() || it == '.' }) v else "1.2"
    }

    fun odfVacio(original: ByteArray): ByteArray =
        ("<?xml version=\"1.0\" encoding=\"UTF-8\"?><office:document-meta " +
            "xmlns:office=\"urn:oasis:names:tc:opendocument:xmlns:office:1.0\" office:version=\"${versionOdf(original)}\">" +
            "<office:meta/></office:document-meta>").toByteArray(Charsets.UTF_8)
}

/** Lectura y limpieza de metadatos de paquetes ZIP (OOXML y ODF). */
internal object MetaZip {
    private val FECHA_FIJA: Long by lazy {
        GregorianCalendar(1980, Calendar.JANUARY, 1, 0, 0, 0).also { it.set(Calendar.MILLISECOND, 0) }.timeInMillis
    }

    private fun analizadorDe(odf: Boolean, nombre: String): ((ByteArray) -> List<CampoMetadato>?)? =
        if (odf) {
            if (nombre == "meta.xml") MetaXml::odf else null
        } else {
            when (nombre) {
                "docProps/core.xml" -> MetaXml::core
                "docProps/app.xml" -> MetaXml::app
                "docProps/custom.xml" -> MetaXml::custom
                "xl/workbook.xml" -> MetaXml::workbook
                else -> null
            }
        }

    fun leer(entrada: InputStream, limites: Limites, odf: Boolean): InformeMetadatos? {
        val rec = RecorridoZip(entrada, limites)
        val partes = HashMap<String, List<CampoMetadato>>()
        val fallidas = ArrayList<String>()
        val vistas = HashSet<String>()
        val pistas = PistasZip()
        var dano = false
        try {
            while (true) {
                val e = rec.siguiente() ?: break
                val nombre = e.name
                pistas.nombre(nombre)
                val analizador = if (e.isDirectory) null else analizadorDe(odf, nombre)
                val buscador = pistas.buscador(nombre)
                if (analizador != null && vistas.add(nombre)) {
                    val c = analizador(rec.leerAcotado(MAX_PARTE))
                    if (c == null) fallidas.add(nombre) else partes[nombre] = c
                } else if (buscador != null) {
                    rec.leerEntrada { b, n -> buscador.alimentar(b, n) }
                } else {
                    rec.descartar()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            dano = true
        } catch (e: OutOfMemoryError) {
            dano = true
        } catch (e: StackOverflowError) {
            dano = true
        }
        if (rec.entradas == 0) return null
        val campos = ORDEN_PARTES.flatMap { partes[it] ?: emptyList() }
        if (dano && campos.isEmpty()) return null
        val obs = ArrayList<String>()
        for (f in fallidas) obs.add("No se pudo leer $f")
        obs.addAll(pistas.observaciones())
        if (dano) obs.add("El archivo está dañado o supera un límite; la lista puede estar incompleta")
        return InformeMetadatos(campos, obs, true)
    }

    private fun entradaNueva(nombre: String): ZipEntry = ZipEntry(nombre).also { it.time = FECHA_FIJA }

    fun limpiar(entrada: InputStream, salida: OutputStream, limites: Limites, odf: Boolean): ResultadoLimpieza {
        val rec = RecorridoZip(entrada, limites)
        val buffer = BufferedOutputStream(salida, 64 * 1024)
        val zout = ZipOutputStream(buffer)
        val pistas = PistasZip()
        var quitados = 0
        while (true) {
            val e = rec.siguiente() ?: break
            val nombre = e.name
            if (rec.entradas == 1 && odf && nombre != "mimetype") {
                return ResultadoLimpieza.Error(CodigoError.DANADO, "Falta la entrada mimetype al inicio del archivo")
            }
            if (nombre == "EncryptionInfo" || nombre == "EncryptedPackage") {
                return ResultadoLimpieza.Error(CodigoError.CIFRADO, "El documento está cifrado o protegido con contraseña")
            }
            pistas.nombre(nombre)
            if (e.isDirectory) {
                zout.putNextEntry(entradaNueva(nombre))
                zout.closeEntry()
                rec.descartar()
                continue
            }
            if (odf && nombre == "mimetype") {
                val datos = rec.leerAcotado(64 * 1024 + 1)
                if (datos.size > 64 * 1024) return ResultadoLimpieza.Error(CodigoError.DANADO, "La entrada mimetype es demasiado grande")
                val crc = CRC32().also { it.update(datos) }
                val m = ZipEntry("mimetype")
                m.method = ZipEntry.STORED
                m.size = datos.size.toLong()
                m.compressedSize = datos.size.toLong()
                m.crc = crc.value
                zout.putNextEntry(m)
                zout.write(datos)
                zout.closeEntry()
                continue
            }
            val reemplazo: ((ByteArray) -> ByteArray)? = when {
                !odf && nombre == "docProps/core.xml" -> { _ -> XML_CORE_VACIO.toByteArray(Charsets.UTF_8) }
                !odf && nombre == "docProps/app.xml" -> { _ -> XML_APP_VACIO.toByteArray(Charsets.UTF_8) }
                !odf && nombre == "docProps/custom.xml" -> { _ -> XML_CUSTOM_VACIO.toByteArray(Charsets.UTF_8) }
                !odf && nombre == "xl/workbook.xml" -> MetaXml::workbookSinRuta
                odf && nombre == "meta.xml" -> MetaXml::odfVacio
                else -> null
            }
            if (reemplazo != null) {
                val original = rec.leerAcotado(MAX_PARTE + 1)
                if (original.size > MAX_PARTE && nombre == "xl/workbook.xml") {
                    return ResultadoLimpieza.Error(CodigoError.LIMITE_EXCEDIDO, "xl/workbook.xml es demasiado grande para limpiarlo")
                }
                quitados += analizadorDe(odf, nombre)?.invoke(original)?.size ?: 0
                zout.putNextEntry(entradaNueva(nombre))
                zout.write(reemplazo(original))
                zout.closeEntry()
                continue
            }
            val buscador = pistas.buscador(nombre)
            zout.putNextEntry(entradaNueva(nombre))
            rec.leerEntrada { b, n ->
                zout.write(b, 0, n)
                buscador?.alimentar(b, n)
            }
            zout.closeEntry()
        }
        if (rec.entradas == 0) {
            return if (rec.esOle()) {
                ResultadoLimpieza.Error(CodigoError.CIFRADO, "El documento está cifrado o protegido con contraseña")
            } else {
                ResultadoLimpieza.Error(CodigoError.DANADO, "El archivo no es un ZIP válido")
            }
        }
        if (!rec.terminoCompleto()) {
            return ResultadoLimpieza.Error(CodigoError.DANADO, "El archivo ZIP está truncado")
        }
        zout.finish()
        buffer.flush()
        return ResultadoLimpieza.Exito(quitados, pistas.observaciones())
    }

    /** Convierte cualquier fallo en un error con el código que corresponde. */
    fun traducir(e: Throwable): ResultadoLimpieza.Error = when (e) {
        is ErrorLectura -> ResultadoLimpieza.Error(e.codigo, e.message ?: "Error de lectura")
        is ZipException ->
            if (e.message?.contains("ncrypt", ignoreCase = true) == true) {
                ResultadoLimpieza.Error(CodigoError.CIFRADO, "El documento está cifrado o protegido con contraseña")
            } else if (e.message?.contains("duplicate", ignoreCase = true) == true) {
                ResultadoLimpieza.Error(CodigoError.DANADO, "El archivo tiene entradas repetidas; no se puede crear una copia segura")
            } else {
                ResultadoLimpieza.Error(CodigoError.DANADO, "Archivo ZIP dañado")
            }
        is OutOfMemoryError -> ResultadoLimpieza.Error(CodigoError.LIMITE_EXCEDIDO, "El archivo necesita demasiada memoria")
        is StackOverflowError -> ResultadoLimpieza.Error(CodigoError.LIMITE_EXCEDIDO, "El archivo tiene un anidamiento excesivo")
        else -> ResultadoLimpieza.Error(CodigoError.DANADO, "Archivo dañado o error de escritura: ${e.javaClass.simpleName}")
    }
}
