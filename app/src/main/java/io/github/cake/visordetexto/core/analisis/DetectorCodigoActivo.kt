package io.github.cake.visordetexto.core.analisis

import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.documento.lectores.EntidadesHtml
import io.github.cake.visordetexto.core.documento.lectores.ResultadoTexto
import io.github.cake.visordetexto.core.documento.lectores.leerTexto
import java.io.InputStream
import java.util.concurrent.CancellationException

/**
 * Detector de código activo (K-22, RF-21): avisa si el archivo trae scripts, macros, acciones automáticas
 * u objetos incrustados que se ejecutarían al abrirlo en otro programa.
 *
 * La app nunca ejecuta ni interpreta lo que encuentra: solo busca nombres y marcas conocidas. Es una
 * reducción de riesgo; que no haya hallazgos no significa que el archivo sea seguro. Es lineal, respeta
 * [Limites], no cierra la entrada y no lanza excepciones por contenido malo: devuelve lo reunido.
 * El PDF no se descomprime, así que el análisis de un PDF comprimido es parcial.
 */
class DetectorCodigoActivo internal constructor(private val tamanoTrozo: Int) : DetectorArchivo {

    constructor() : this(K22_TROZO)

    override val nombre: String = "Código activo"

    override val formatos: Set<FormatoDocumento> = setOf(
        FormatoDocumento.HTML,
        FormatoDocumento.DOCX,
        FormatoDocumento.XLSX,
        FormatoDocumento.PPTX,
        FormatoDocumento.ODT,
        FormatoDocumento.ODS,
        FormatoDocumento.ODP,
        FormatoDocumento.PDF,
        FormatoDocumento.RTF,
    )

    override fun detectar(entrada: InputStream, limites: Limites): List<Hallazgo> = detectarPorCabecera(entrada, limites)

    /**
     * La interfaz no informa el formato, así que se deduce de la cabecera: `%PDF`, `{\rtf`, `PK` (ZIP)
     * o, si no, HTML. Dentro del ZIP se distingue OOXML de ODF por sus entradas.
     */
    private fun detectarPorCabecera(entrada: InputStream, limites: Limites): List<Hallazgo> {
        val r = K22Reunidor()
        try {
            val cab = ByteArray(1024)
            val envuelta = java.io.PushbackInputStream(entrada, cab.size)
            var n = 0
            while (n < cab.size) {
                val k = envuelta.read(cab, n, cab.size - n)
                if (k < 0) break
                n += k
            }
            if (n > 0) envuelta.unread(cab, 0, n)
            val inicio = String(cab, 0, n, Charsets.ISO_8859_1)
            when {
                inicio.take(16).contains("%PDF-") -> escanearPdf(envuelta, limites, r)
                inicio.trimStart().startsWith("{\\rtf") -> escanearRtf(envuelta, limites, r)
                inicio.startsWith("PK") -> escanearZip(envuelta, limites, r)
                else -> escanearHtmlEntrada(envuelta, limites, r)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Archivo dañado: se devuelve lo reunido.
        } catch (e: OutOfMemoryError) {
        } catch (e: StackOverflowError) {
        }
        return r.resultado()
    }

    // ---------------------------------------------------------------- HTML

    private fun escanearHtmlEntrada(entrada: InputStream, limites: Limites, r: K22Reunidor) {
        val t = leerTexto(entrada, limites)
        if (t is ResultadoTexto.Texto) escanearHtml(t.texto, r)
    }

    // ---------------------------------------------------------------- ZIP

    private fun escanearZip(entrada: InputStream, limites: Limites, r: K22Reunidor) {
        val zip = K22ZipLector(entrada, limites)
        try {
            while (true) {
                val nombre = zip.siguiente() ?: break
                revisarEntradaZip(nombre, zip, r)
            }
        } catch (e: K22ZipCortado) {
            // Límite de ZipSeguro o archivo truncado: se conserva lo reunido.
        }
    }

    private fun revisarEntradaZip(nombre: String, zip: K22ZipLector, r: K22Reunidor) {
        val bajo = nombre.lowercase().replace('\\', '/')
        val esDir = bajo.endsWith("/")
        val segmentos = bajo.split('/').filter { it.isNotEmpty() }
        // Carpetas de ODF (Basic/, Scripts/, Object N/)
        if (segmentos.isNotEmpty()) {
            val primero = segmentos[0]
            if (primero == "scripts" && !esDir) {
                r.agregar("K22_MACRO_ODF", "Scripts/", nombre)
            } else if (primero == "basic" && !esDir && segmentos.size >= 3 && bajo.endsWith(".xml")) {
                val ultimo = segmentos.last()
                if (ultimo != "script-lb.xml" && ultimo != "dialog-lb.xml") {
                    r.agregar("K22_MACRO_ODF", nombre.substring(0, nombre.lastIndexOf('/') + 1), nombre)
                }
            } else if (primero.startsWith("object ")) {
                r.agregar("K22_OBJETO_INCRUSTADO", nombre.substring(0, nombre.indexOf('/').let { if (it < 0) nombre.length else it + 1 }), nombre)
            }
        }
        if (!esDir && segmentos.isNotEmpty() && segmentos.last().endsWith("vbaproject.bin")) {
            r.agregar("K22_MACRO_VBA", nombre, nombre)
        }
        if (("/$bajo").contains("/activex/") && !esDir) {
            r.agregar("K22_ACTIVEX", carpetaHasta(nombre, "activex/"), nombre)
        }
        if (("/$bajo").contains("/embeddings/") && !esDir) {
            r.agregar("K22_OBJETO_INCRUSTADO", carpetaHasta(nombre, "embeddings/"), nombre)
        }
        if (esDir) return
        when {
            bajo == "[content_types].xml" -> {
                val texto = String(zip.prefijo(K22_MAX_PARTE), Charsets.UTF_8).lowercase()
                if (texto.contains("macroenabled") || texto.contains("vbaproject")) {
                    r.agregar("K22_MACRO_VBA", nombre, "[Content_Types].xml")
                }
            }
            bajo.endsWith(".rels") -> revisarRels(nombre, String(zip.prefijo(K22_MAX_PARTE), Charsets.UTF_8), r)
            esParteDde(bajo) -> revisarDde(nombre, String(zip.prefijo(K22_MAX_XML), Charsets.UTF_8), r)
            bajo == "content.xml" -> {
                val texto = String(zip.prefijo(K22_MAX_XML), Charsets.UTF_8)
                val m = when {
                    texto.contains("office:event-listeners") -> "office:event-listeners"
                    texto.contains("script:event-listener") -> "script:event-listener"
                    else -> null
                }
                if (m != null) r.agregar("K22_EVENTOS_ODF", nombre, m)
            }
        }
    }

    private fun esParteDde(bajo: String): Boolean =
        bajo == "word/document.xml" || bajo == "word/footnotes.xml" || bajo == "word/endnotes.xml" ||
            (bajo.startsWith("word/header") && bajo.endsWith(".xml")) ||
            (bajo.startsWith("word/footer") && bajo.endsWith(".xml"))

    /** Devuelve la ruta de [nombre] hasta e incluyendo la carpeta [carpeta] (sin distinguir mayúsculas). */
    private fun carpetaHasta(nombre: String, carpeta: String): String {
        val i = nombre.lowercase().indexOf(carpeta)
        return if (i < 0) nombre else nombre.substring(0, i + carpeta.length)
    }

    private fun revisarRels(ubicacion: String, xml: String, r: K22Reunidor) {
        var i = 0
        while (true) {
            val ini = xml.indexOf("<Relationship ", i, ignoreCase = true)
            if (ini < 0) return
            val fin = xml.indexOf('>', ini)
            if (fin < 0) return
            i = fin
            if (fin - ini > K22_MAX_ETIQUETA) continue // etiqueta demasiado larga: se descarta
            var tipo = ""
            var modo = ""
            var destino = ""
            val et = xml.substring(ini, fin)
            var pos = 0
            while (pos < et.length) {
                val eq = et.indexOf('=', pos)
                if (eq < 0) break
                var a = eq
                while (a > pos && et[a - 1] == ' ') a--
                var c = a
                while (c > pos && (et[c - 1].isLetter() || et[c - 1] == ':')) c--
                val clave = et.substring(c, a).lowercase()
                var v = eq + 1
                while (v < et.length && et[v] == ' ') v++
                if (v >= et.length || (et[v] != '"' && et[v] != '\'')) {
                    pos = eq + 1
                    continue
                }
                val cierre = et.indexOf(et[v], v + 1)
                if (cierre < 0) break
                val valor = et.substring(v + 1, cierre)
                when (clave) {
                    "type" -> tipo = valor
                    "targetmode" -> modo = valor
                    "target" -> destino = valor
                }
                pos = cierre + 1
            }
            if (!modo.equals("External", ignoreCase = true)) continue
            val t = tipo.lowercase()
            if (t.endsWith("/attachedtemplate")) {
                r.agregar("K22_PLANTILLA_EXTERNA", ubicacion, destino)
            } else if (t.endsWith("/oleobject")) {
                r.agregar("K22_OBJETO_EXTERNO", ubicacion, destino)
            }
        }
    }

    /** Busca campos DDE en w:instrText y en el atributo w:instr de w:fldSimple, de forma lineal. */
    private fun revisarDde(ubicacion: String, xml: String, r: K22Reunidor) {
        var i = 0
        while (true) {
            val ini = xml.indexOf("<w:instrText", i)
            if (ini < 0) break
            val gt = xml.indexOf('>', ini)
            if (gt < 0) break
            if (xml[gt - 1] == '/') {
                i = gt + 1
                continue
            }
            val fin = xml.indexOf("</w:instrText>", gt)
            if (fin < 0) break
            if (fin - gt <= K22_MAX_ETIQUETA) anotarDde(ubicacion, xml.substring(gt + 1, fin), r)
            i = fin + 14
        }
        i = 0
        while (true) {
            val ini = xml.indexOf("w:instr", i)
            if (ini < 0) break
            var j = ini + 7
            i = j
            while (j < xml.length && xml[j] == ' ') j++
            if (j >= xml.length || xml[j] != '=') continue
            j++
            while (j < xml.length && xml[j] == ' ') j++
            if (j >= xml.length || (xml[j] != '"' && xml[j] != '\'')) continue
            val fin = xml.indexOf(xml[j], j + 1)
            if (fin < 0) break
            if (fin - j <= K22_MAX_ETIQUETA) anotarDde(ubicacion, xml.substring(j + 1, fin), r)
            i = fin + 1
        }
    }

    private fun anotarDde(ubicacion: String, instr: String, r: K22Reunidor) {
        var k = 0
        while (k < instr.length) {
            val c = instr[k]
            if (c == ' ' || c == '\t' || c == '\n' || c == '\r' || c == '"' || c == '\'') {
                k++
            } else if (instr.startsWith("&quot;", k) || instr.startsWith("&apos;", k)) {
                k += 6
            } else {
                break
            }
        }
        var f = k
        while (f < instr.length && instr[f].isLetter()) f++
        val palabra = instr.substring(k, f).lowercase()
        if (palabra == "dde" || palabra == "ddeauto") r.agregar("K22_DDE", ubicacion, instr.trim())
    }
    // ---------------------------------------------------------------- PDF

    private fun escanearPdf(entrada: InputStream, limites: Limites, r: K22Reunidor) {
        val buf = ByteArray(tamanoTrozo.coerceAtLeast(1))
        val nombre = ByteArray(K22_MAX_NOMBRE_PDF)
        var largo = 0
        var enNombre = false
        var desbordado = false
        var total = 0L
        var comprimidoVisto = false

        fun cerrar() {
            if (enNombre && !desbordado && largo > 0) {
                val s = decodificarNombrePdf(nombre, largo)
                val codigo = when (s) {
                    "/JavaScript", "/JS" -> "K22_JAVASCRIPT_PDF"
                    "/Launch" -> "K22_LANZAR_PDF"
                    "/OpenAction", "/AA" -> "K22_ACCION_AUTOMATICA_PDF"
                    "/EmbeddedFile", "/EmbeddedFiles" -> "K22_ADJUNTO_PDF"
                    "/SubmitForm", "/ImportData" -> "K22_FORMULARIO_PDF"
                    "/RichMedia", "/XFA" -> "K22_CONTENIDO_ACTIVO_PDF"
                    "/ObjStm", "/FlateDecode" -> {
                        if (!comprimidoVisto) {
                            comprimidoVisto = true
                            r.agregar("K22_PDF_COMPRIMIDO", "PDF", s)
                        }
                        null
                    }
                    else -> null
                }
                if (codigo != null) r.agregar(codigo, "PDF", s)
            }
            enNombre = false
            largo = 0
            desbordado = false
        }

        while (total < limites.maxBytesEntrada) {
            val n = entrada.read(buf)
            if (n < 0) break
            total += n
            for (k in 0 until n) {
                val b = buf[k].toInt() and 0xFF
                if (b == '/'.code) {
                    cerrar()
                    enNombre = true
                    nombre[0] = b.toByte()
                    largo = 1
                } else if (enNombre) {
                    if (esDelimitadorPdf(b)) {
                        cerrar()
                    } else if (largo < nombre.size) {
                        nombre[largo++] = b.toByte()
                    } else {
                        desbordado = true
                    }
                }
            }
        }
        cerrar()
    }

    private fun esDelimitadorPdf(b: Int): Boolean = when (b) {
        0, 9, 10, 12, 13, 32, '('.code, ')'.code, '<'.code, '>'.code, '['.code, ']'.code, '{'.code, '}'.code, '%'.code -> true
        else -> false
    }

    /** Decodifica los escapes `#xx` de un nombre PDF (`/J#61vaScript` es `/JavaScript`). */
    private fun decodificarNombrePdf(bytes: ByteArray, largo: Int): String {
        val sb = StringBuilder(largo)
        var i = 0
        while (i < largo) {
            val c = bytes[i].toInt() and 0xFF
            if (c == '#'.code && i + 2 < largo) {
                val h = Character.digit(bytes[i + 1].toInt() and 0xFF, 16)
                val l = Character.digit(bytes[i + 2].toInt() and 0xFF, 16)
                if (h >= 0 && l >= 0) {
                    sb.append((h * 16 + l).toChar())
                    i += 3
                    continue
                }
            }
            sb.append(c.toChar())
            i++
        }
        return sb.toString()
    }

    // ---------------------------------------------------------------- RTF

    private fun escanearRtf(entrada: InputStream, limites: Limites, r: K22Reunidor) {
        val buf = ByteArray(tamanoTrozo.coerceAtLeast(1))
        val palabra = ByteArray(K22_MAX_PALABRA_RTF)
        var largo = 0
        var estado = 0 // 0 normal, 1 tras '\', 2 dentro de una palabra de control
        var total = 0L

        fun cerrar() {
            if (largo in 1..palabra.size) {
                val s = String(palabra, 0, largo, Charsets.ISO_8859_1)
                when (s) {
                    "object", "objdata" -> r.agregar("K22_OBJETO_RTF", "RTF", "\\$s")
                    "objupdate", "objautlink" -> r.agregar("K22_OBJETO_AUTOMATICO_RTF", "RTF", "\\$s")
                }
            }
            largo = 0
        }

        while (total < limites.maxBytesEntrada) {
            val n = entrada.read(buf)
            if (n < 0) break
            total += n
            for (k in 0 until n) {
                val b = buf[k].toInt() and 0xFF
                val letra = (b in 'a'.code..'z'.code) || (b in 'A'.code..'Z'.code)
                when (estado) {
                    0 -> if (b == '\\'.code) estado = 1
                    1 -> if (letra) {
                        estado = 2
                        largo = 0
                        palabra[largo++] = b.toByte()
                    } else {
                        estado = 0 // símbolo de control (`\\`, `\{`...): consume este carácter
                    }
                    else -> if (letra) {
                        if (largo < palabra.size) palabra[largo++] = b.toByte() else largo = palabra.size + 1
                    } else {
                        cerrar()
                        estado = if (b == '\\'.code) 1 else 0
                    }
                }
            }
        }
        if (estado == 2) cerrar()
    }
}

// ====================================================================== apoyo privado

private const val K22_TROZO = 64 * 1024
private const val K22_MAX_PARTE = 1024 * 1024
private const val K22_MAX_XML = 8 * 1024 * 1024
private const val K22_MAX_NOMBRE_PDF = 64
private const val K22_MAX_PALABRA_RTF = 32
private const val K22_MAX_HALLAZGOS = 50
private const val K22_MAX_ETIQUETA = 4096
private const val K22_AVISO =
    " La app no lo ejecuta. Si abres el archivo en otro programa, no habilites macros ni contenido activo si no confías en el origen."


/** Se lanza cuando el ZIP no se puede seguir leyendo (límite o truncado). */
private class K22ZipCortado : RuntimeException()

/** Envoltura de ZipSeguro que convierte sus fallos en [K22ZipCortado]. */
private class K22ZipLector(entrada: InputStream, limites: Limites) {
    private val zip = io.github.cake.visordetexto.core.documento.lectores.ZipSeguro(entrada, limites)

    fun siguiente(): String? = protegido { zip.siguiente() }

    fun prefijo(max: Int): ByteArray = protegido { zip.leerPrefijo(max) }

    private inline fun <T> protegido(bloque: () -> T): T =
        try {
            bloque()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw K22ZipCortado()
        }
}

private class K22Info(val gravedad: Gravedad, val titulo: String, val queEs: String)

private val K22_INFO: Map<String, K22Info> = mapOf(
    "K22_SCRIPT_HTML" to K22Info(Gravedad.PRECAUCION, "Scripts dentro del HTML", "El archivo trae etiquetas script que un navegador ejecutaría."),
    "K22_EVENTOS_HTML" to K22Info(Gravedad.PRECAUCION, "Acciones automáticas en etiquetas HTML", "Hay atributos como onclick u onerror que ejecutan código."),
    "K22_INCRUSTADO_HTML" to K22Info(Gravedad.PRECAUCION, "Contenido incrustado en el HTML", "Hay iframe, object, embed o applet que cargan contenido externo."),
    "K22_REDIRECCION_HTML" to K22Info(Gravedad.PRECAUCION, "Redirección automática en el HTML", "Una etiqueta meta refresh lleva a otra página sin que lo pidas."),
    "K22_ENLACE_SCRIPT_HTML" to K22Info(Gravedad.PELIGRO, "Enlace que ejecuta código", "Un enlace o destino usa javascript:, vbscript: o data:text/html, que ejecutan código al activarse."),
    "K22_MACRO_VBA" to K22Info(Gravedad.PELIGRO, "Macros de VBA", "El archivo contiene o declara macros de VBA."),
    "K22_ACTIVEX" to K22Info(Gravedad.PELIGRO, "Controles ActiveX", "El archivo incluye controles ActiveX."),
    "K22_OBJETO_INCRUSTADO" to K22Info(Gravedad.PRECAUCION, "Objetos incrustados", "El archivo lleva objetos o documentos incrustados."),
    "K22_PLANTILLA_EXTERNA" to K22Info(Gravedad.PELIGRO, "Plantilla externa enlazada", "El documento pide cargar una plantilla externa, que podría traer macros."),
    "K22_OBJETO_EXTERNO" to K22Info(Gravedad.PELIGRO, "Objeto OLE externo enlazado", "El documento enlaza un objeto OLE externo."),
    "K22_DDE" to K22Info(Gravedad.PELIGRO, "Campos DDE", "Hay campos DDE, que pueden ejecutar comandos al actualizarse."),
    "K22_MACRO_ODF" to K22Info(Gravedad.PELIGRO, "Macros en el documento", "El documento incluye macros (Basic o scripts)."),
    "K22_EVENTOS_ODF" to K22Info(Gravedad.PRECAUCION, "Acciones asociadas a eventos", "El contenido enlaza acciones a eventos, como abrir o hacer clic."),
    "K22_JAVASCRIPT_PDF" to K22Info(Gravedad.PELIGRO, "JavaScript en el PDF", "El PDF contiene JavaScript."),
    "K22_LANZAR_PDF" to K22Info(Gravedad.PELIGRO, "El PDF puede lanzar programas", "El PDF tiene una acción Launch para abrir programas o archivos."),
    "K22_ACCION_AUTOMATICA_PDF" to K22Info(Gravedad.PRECAUCION, "Acción automática en el PDF", "El PDF define acciones que se ejecutan al abrirlo o por eventos."),
    "K22_ADJUNTO_PDF" to K22Info(Gravedad.PRECAUCION, "Archivos adjuntos en el PDF", "El PDF lleva archivos incrustados."),
    "K22_FORMULARIO_PDF" to K22Info(Gravedad.PRECAUCION, "Envío o importación de datos en el PDF", "El PDF tiene acciones que envían o importan datos de formularios."),
    "K22_CONTENIDO_ACTIVO_PDF" to K22Info(Gravedad.INFORMATIVO, "Contenido interactivo en el PDF", "El PDF trae contenido interactivo (RichMedia o XFA)."),
    "K22_PDF_COMPRIMIDO" to K22Info(Gravedad.INFORMATIVO, "Análisis parcial del PDF", "Parte del PDF está comprimida y no se revisó; el análisis es parcial."),
    "K22_OBJETO_RTF" to K22Info(Gravedad.PRECAUCION, "Objetos incrustados en el RTF", "El RTF lleva objetos incrustados."),
    "K22_OBJETO_AUTOMATICO_RTF" to K22Info(Gravedad.PELIGRO, "Objeto RTF que se actualiza al abrir", "El RTF tiene un objeto que se actualiza solo al abrirlo."),
)

/** Agrupa por código y ubicación, suma ocurrencias y conserva la muestra del primer caso. */
private class K22Reunidor {
    private class Fila(val codigo: String, val ubicacion: String, val muestra: String?, var n: Int)

    private val filas = LinkedHashMap<String, Fila>()

    fun agregar(codigo: String, ubicacion: String, muestra: String?, ocurrencias: Int = 1) {
        val clave = "$codigo\u0000$ubicacion"
        val f = filas[clave]
        if (f != null) {
            f.n += ocurrencias
        } else if (filas.size < K22_MAX_HALLAZGOS) {
            filas[clave] = Fila(codigo, ubicacion, muestra, ocurrencias)
        }
    }

    fun resultado(): List<Hallazgo> = filas.values.map { f ->
        val info = K22_INFO.getValue(f.codigo)
        Hallazgo(
            categoria = CategoriaHallazgo.CODIGO_ACTIVO,
            gravedad = info.gravedad,
            codigo = f.codigo,
            titulo = info.titulo,
            detalle = info.queEs + K22_AVISO,
            ubicacion = f.ubicacion,
            muestra = f.muestra?.takeIf { it.isNotEmpty() }?.let { muestraSegura(it) },
            ocurrencias = f.n,
        )
    }
}

// ---------------------------------------------------------------------- HTML

private val K22_ATRIBUTOS_ENLACE = setOf("href", "src", "action", "formaction", "xlink:href")

/** `true` si [valor] (con entidades sin decodificar) empieza por javascript:, vbscript: o data:text/html. */
private fun k22EsEnlaceScript(valor: String): Boolean {
    val dec = EntidadesHtml.decodificar(valor.take(200))
    var i = 0
    while (i < dec.length && dec[i] <= ' ') i++
    val sb = StringBuilder()
    while (i < dec.length && sb.length < 20) {
        val c = dec[i++]
        if (c == '\t' || c == '\n' || c == '\r') continue
        sb.append(c.lowercaseChar())
    }
    val s = sb.toString()
    return s.startsWith("javascript:") || s.startsWith("vbscript:") || s.startsWith("data:text/html")
}

private fun k22EsEspacio(c: Char): Boolean = c == ' ' || c == '\n' || c == '\t' || c == '\r' || c == '\u000C'

private fun k22EsLetra(c: Char): Boolean = c in 'a'..'z' || c in 'A'..'Z'

/** Busca `</nombre` sin distinguir mayúsculas desde [desde]; devuelve su índice o el fin del texto. */
private fun k22BuscarCierre(s: String, nombre: String, desde: Int): Int {
    var i = desde
    while (true) {
        val j = s.indexOf("</", i)
        if (j < 0) return s.length
        if (s.regionMatches(j + 2, nombre, 0, nombre.length, ignoreCase = true)) return j
        i = j + 2
    }
}

/** Recorre el HTML una sola vez, sin ejecutar nada, y anota scripts, eventos, incrustados y redirecciones. */
private fun escanearHtml(s: String, r: K22Reunidor) {
    val n = s.length
    var i = 0
    while (i < n) {
        val lt = s.indexOf('<', i)
        if (lt < 0 || lt + 1 >= n) return
        if (s.startsWith("<!--", lt)) {
            val e = s.indexOf("-->", lt + 4)
            i = if (e < 0) n else e + 3
            continue
        }
        if (!k22EsLetra(s[lt + 1])) {
            i = lt + 1
            continue
        }
        var j = lt + 1
        while (j < n && !k22EsEspacio(s[j]) && s[j] != '/' && s[j] != '>') j++
        val nombre = s.substring(lt + 1, j).lowercase()
        var src: String? = null
        var data: String? = null
        var contenido: String? = null
        var httpEquiv: String? = null
        var cerrada = false
        while (true) {
            while (j < n && (k22EsEspacio(s[j]) || s[j] == '/')) j++
            if (j >= n) break
            if (s[j] == '>') {
                j++
                cerrada = true
                break
            }
            val ini = j
            while (j < n && !k22EsEspacio(s[j]) && s[j] != '=' && s[j] != '/' && s[j] != '>') j++
            if (j == ini) j++
            val atributo = s.substring(ini, minOf(j, n)).lowercase()
            while (j < n && k22EsEspacio(s[j])) j++
            var valor: String? = null
            if (j < n && s[j] == '=') {
                j++
                while (j < n && k22EsEspacio(s[j])) j++
                var vi = j
                var vf = j
                if (j < n && (s[j] == '"' || s[j] == '\'')) {
                    val q = s[j]
                    vi = j + 1
                    val e = s.indexOf(q, vi)
                    if (e < 0) {
                        val g = s.indexOf('>', vi)
                        vf = if (g < 0) n else g
                        j = vf
                    } else {
                        vf = e
                        j = e + 1
                    }
                } else {
                    while (j < n && !k22EsEspacio(s[j]) && s[j] != '>') j++
                    vf = j
                }
                valor = s.substring(vi, vf)
            }
            if (valor != null && atributo in K22_ATRIBUTOS_ENLACE && k22EsEnlaceScript(valor)) {
                r.agregar("K22_ENLACE_SCRIPT_HTML", "HTML", valor.trim().take(60))
            }
            when {
                atributo.length > 2 && atributo.startsWith("on") && atributo.all { it in 'a'..'z' } ->
                    r.agregar("K22_EVENTOS_HTML", "HTML", "$atributo=${valor.orEmpty()}")
                atributo == "src" -> src = valor
                atributo == "data" -> data = valor
                atributo == "content" -> contenido = valor
                atributo == "http-equiv" -> httpEquiv = valor
            }
        }
        i = j
        if (!cerrada) return
        when (nombre) {
            "script" -> {
                val cierre = k22BuscarCierre(s, "script", j)
                val codigo = s.substring(j, cierre)
                r.agregar("K22_SCRIPT_HTML", "HTML", src?.takeIf { it.isNotBlank() } ?: codigo.trim().take(60))
                i = cierre
            }
            "style" -> i = k22BuscarCierre(s, "style", j)
            "iframe", "object", "embed", "applet" ->
                r.agregar("K22_INCRUSTADO_HTML", "HTML", src ?: data ?: "<$nombre>")
            "meta" -> if (httpEquiv?.trim().equals("refresh", ignoreCase = true)) {
                r.agregar("K22_REDIRECCION_HTML", "HTML", contenido)
            }
        }
    }
}
