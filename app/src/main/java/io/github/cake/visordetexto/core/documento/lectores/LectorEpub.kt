package io.github.cake.visordetexto.core.documento.lectores

import io.github.cake.visordetexto.core.documento.Aviso
import io.github.cake.visordetexto.core.documento.Bloque
import io.github.cake.visordetexto.core.documento.CodigoAviso
import io.github.cake.visordetexto.core.documento.CodigoError
import io.github.cake.visordetexto.core.documento.DatosImagen
import io.github.cake.visordetexto.core.documento.DetectorImagen
import io.github.cake.visordetexto.core.documento.Documento
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.LectorDocumento
import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.documento.Metadatos
import io.github.cake.visordetexto.core.documento.ResultadoLectura
import io.github.cake.visordetexto.core.documento.Separador
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler

/**
 * Tope local (K-55) de la suma de bytes de texto que [LectorEpub] guarda en memoria (container, OPF,
 * encryption y documentos xhtml, html, htm, xml): 64 MiB. Al superarlo la lectura da LIMITE_EXCEDIDO.
 * Va aparte de [io.github.cake.visordetexto.core.documento.Limites] y es una reducción de riesgo.
 */
const val MAX_BYTES_TEXTO_EPUB: Long = 64L * 1024 * 1024

/**
 * Lector de EPUB 2 y 3 sin DRM (K-55). Usa solo el JDK (ZIP y SAX) y reutiliza [LectorHtml] para los capítulos.
 *
 * Recorre el ZIP una sola vez con [ZipSeguro] (mismos límites que DOCX), localiza el OPF con
 * `META-INF/container.xml`, toma el orden de lectura del `spine` y concatena los bloques de cada capítulo
 * con un [Separador] entre ellos. Las hojas de estilo, las fuentes y los scripts se ignoran; nunca se
 * resuelve un recurso externo (http, https, file, data). Las imágenes incrustadas del paquete se muestran
 * con los topes de K-54. Es una reducción de riesgo, no una garantía.
 *
 * Un libro con DRM (`META-INF/encryption.xml` que cifra algo más que fuentes ofuscadas) no se abre:
 * devuelve [CodigoError.CIFRADO]. No cierra la entrada y no lanza excepciones por contenido malo.
 */
class LectorEpub(private val maxBytesTexto: Long = MAX_BYTES_TEXTO_EPUB) : LectorDocumento {
    override val formatos: Set<FormatoDocumento> = setOf(FormatoDocumento.EPUB)

    override fun leer(entrada: InputStream, limites: Limites): ResultadoLectura =
        protegido { leerInterno(entrada, limites) }

    private fun leerInterno(entrada: InputStream, limites: Limites): ResultadoLectura {
        val paquete = leerPaquete(ZipSeguro(entrada, limites), limites)
        if (paquete.nombres.isEmpty()) {
            return ResultadoLectura.Error(CodigoError.DANADO, "El archivo no es un ZIP válido")
        }

        val xmlContenedor = paquete.contenidos[CONTENEDOR]
            ?: return ResultadoLectura.Error(CodigoError.DANADO, "Falta META-INF/container.xml: no es un EPUB válido")
        val contenedor = ManejadorContenedor()
        XmlSeguro.analizar(xmlContenedor, contenedor)
        val rutaOpf = contenedor.rutaOpf?.let { rutaEpub("", it) }
            ?: return ResultadoLectura.Error(CodigoError.DANADO, "container.xml no indica un archivo OPF válido")
        val xmlOpf = paquete.contenidos[rutaOpf]
            ?: return ResultadoLectura.Error(CodigoError.DANADO, "Falta el archivo OPF del libro")
        val opf = ManejadorOpf()
        XmlSeguro.analizar(xmlOpf, opf)
        if (opf.spine.isEmpty()) {
            return ResultadoLectura.Error(CodigoError.DANADO, "El libro no tiene capítulos (spine vacío)")
        }

        val carpetaOpf = rutaOpf.substringBeforeLast('/', "")
        val capitulos = opf.spine.map { idref ->
            val item = opf.manifiesto[idref]
            if (item == null) null else CapituloEpub(rutaEpub(carpetaOpf, item.href), item.tipo)
        }

        if (esConDrm(paquete, capitulos)) {
            return ResultadoLectura.Error(CodigoError.CIFRADO, "El libro está protegido con DRM y no se puede abrir")
        }

        val resolutor = ResolutorImagenes(paquete)
        val bloques = ArrayList<Bloque>()
        val avisos = LinkedHashMap<String, Aviso>()
        var omitidos = 0
        var leidos = 0
        var truncado = false
        // K-55 (C1): cada ruta del spine se analiza una sola vez (los itemref repetidos se ignoran) y el total
        // de bytes analizados por LectorHtml no supera el tope de texto.
        val rutasVistas = HashSet<String>()
        var bytesAnalizados = 0L
        for (cap in capitulos) {
            val rutaCap = cap?.ruta
            if (rutaCap != null && !rutasVistas.add(rutaCap)) continue
            val bytes = if (cap == null || rutaCap == null || !esTipoHtml(cap.tipo)) null else paquete.contenidos[rutaCap]
            if (rutaCap == null || bytes == null || tieneSubconjuntoDtd(bytes)) {
                omitidos++
                continue
            }
            bytesAnalizados += bytes.size
            if (bytesAnalizados > maxBytesTexto) {
                return ResultadoLectura.Error(CodigoError.LIMITE_EXCEDIDO, "El texto del libro supera el máximo permitido")
            }
            val reserva = if (bloques.isEmpty()) 0 else 1
            val restante = limites.maxBloques - bloques.size - reserva
            if (restante <= 0) {
                truncado = true
                break
            }
            val carpeta = rutaCap.substringBeforeLast('/', "")
            val resultado = LectorHtml().leerConImagenes(
                ByteArrayInputStream(bytes),
                limites.copy(maxBloques = restante),
                { src -> resolutor.resolver(carpeta, src) },
            )
            val doc = (resultado as? ResultadoLectura.Exito)?.documento
            if (doc == null) {
                omitidos++
                continue
            }
            leidos++
            if (doc.bloques.isNotEmpty()) {
                if (bloques.isNotEmpty()) bloques.add(Separador)
                bloques.addAll(doc.bloques)
            }
            for (a in doc.avisos) {
                if (a.codigo == CodigoAviso.LIMITE_ALCANZADO && a.detalle == DETALLE_MAX_BLOQUES_HTML) {
                    truncado = true
                } else {
                    avisos.putIfAbsent(a.detalle, a)
                }
            }
            if (truncado) break
        }
        if (leidos == 0) {
            return ResultadoLectura.Error(CodigoError.DANADO, "No se pudo leer ningún capítulo del libro")
        }

        val omitido = CodigoAviso.CONTENIDO_OMITIDO
        if (omitidos > 0) {
            val texto = if (omitidos == 1) "Se omitió 1 capítulo que no se pudo leer" else "Se omitieron $omitidos capítulos que no se pudieron leer"
            avisos[texto] = Aviso(omitido, texto)
        }
        if (resolutor.externas) {
            val t = "Se omitieron imágenes externas: la app no descarga nada"
            avisos[t] = Aviso(omitido, t)
        }
        if (resolutor.noSoportadas) {
            val t = "Algunas imágenes no se muestran por su formato (por ejemplo SVG) o porque no están en el libro"
            avisos[t] = Aviso(omitido, t)
        }
        if (resolutor.grandes) {
            val t = "Algunas imágenes no se muestran por superar los límites de tamaño o cantidad"
            avisos[t] = Aviso(CodigoAviso.LIMITE_ALCANZADO, t)
        }
        if (truncado) {
            val t = "El libro se cortó al alcanzar el máximo de bloques"
            avisos[t] = Aviso(CodigoAviso.LIMITE_ALCANZADO, t)
        }
        return ResultadoLectura.Exito(
            Documento(
                Metadatos(
                    FormatoDocumento.EPUB,
                    opf.titulo?.takeIf { it.isNotBlank() },
                    opf.autores.filter { it.isNotBlank() }.joinToString(", ").ifBlank { null },
                ),
                bloques,
                avisos.values.toList(),
            ),
        )
    }

    /** Hay DRM si encryption.xml cifra algo que no sean fuentes ofuscadas, o cifra un capítulo del spine. */
    private fun esConDrm(paquete: PaqueteEpub, capitulos: List<CapituloEpub?>): Boolean {
        val xml = paquete.contenidos[ENCRIPTACION] ?: return false
        val m = ManejadorEncriptacion()
        XmlSeguro.analizar(xml, m)
        val rutasSpine = capitulos.mapNotNull { it?.ruta }.toSet()
        for (d in m.datos) {
            if (d.algoritmo == null || d.algoritmo !in OFUSCACION_FUENTES) return true
            val ruta = d.uri?.let { rutaEpub("", it) }
            if (ruta != null && ruta in rutasSpine) return true
        }
        return false
    }

    /**
     * Una sola pasada por el ZIP: guarda container.xml, encryption.xml, los OPF y los documentos
     * (xhtml, html, htm, xml), más las imágenes que respetan los topes de [Limites] (K-54). Una imagen que
     * los supera se descarta (se cuenta, no se guarda) sin abortar. El total descomprimido lo acota [ZipSeguro].
     */
    private fun leerPaquete(zs: ZipSeguro, limites: Limites): PaqueteEpub {
        val contenidos = HashMap<String, ByteArray>()
        val nombres = LinkedHashSet<String>()
        val medios = HashMap<String, ByteArray>()
        val descartados = HashSet<String>()
        var totalImagenes = 0L
        var totalTexto = 0L
        while (true) {
            val nombre = zs.siguiente() ?: break
            nombres.add(nombre)
            if (nombre.endsWith("/")) continue
            val extension = nombre.substringAfterLast('.', "").lowercase()
            if (nombre == CONTENEDOR || nombre == ENCRIPTACION || extension in EXTENSIONES_TEXTO) {
                if (nombre !in contenidos) {
                    // K-55 (C3): tope local de texto guardado en memoria; leerAcotado no guarda más que el resto permitido.
                    val datos = zs.leerAcotado((maxBytesTexto - totalTexto).coerceAtLeast(0L))
                        ?: throw ErrorLectura(CodigoError.LIMITE_EXCEDIDO, "El texto del libro supera el máximo permitido")
                    contenidos[nombre] = datos
                    totalTexto += datos.size
                }
            } else if (extension in EXTENSIONES_IMAGEN && nombre !in medios && nombre !in descartados) {
                val restante = limites.maxBytesImagenesTotal - totalImagenes
                if (medios.size >= limites.maxImagenes || restante <= 0) {
                    descartados.add(nombre)
                    continue
                }
                val datos = zs.leerAcotado(minOf(limites.maxBytesImagen, restante))
                if (datos == null) {
                    descartados.add(nombre)
                } else {
                    medios[nombre] = datos
                    totalImagenes += datos.size
                }
            }
        }
        return PaqueteEpub(contenidos, nombres, medios, descartados)
    }

    private class PaqueteEpub(
        val contenidos: Map<String, ByteArray>,
        val nombres: Set<String>,
        val medios: Map<String, ByteArray>,
        val descartados: Set<String>,
    )

    private class CapituloEpub(val ruta: String?, val tipo: String?)

    /** Da los datos de las imágenes del paquete a [LectorHtml] y lleva la cuenta de lo que no se pudo mostrar. */
    private class ResolutorImagenes(private val paquete: PaqueteEpub) {
        var externas = false
        var noSoportadas = false
        var grandes = false
        private val deteccion = HashMap<String, DatosImagen?>()

        fun resolver(carpeta: String, src: String): DatosImagen? {
            val s = src.trim()
            if (s.isEmpty()) return null
            val esquema = ESQUEMA.find(s)?.groupValues?.get(1)?.lowercase()
            if (esquema != null) {
                // data: no se decodifica; http, https, file y demás nunca se cargan.
                if (esquema == "data") noSoportadas = true else externas = true
                return null
            }
            if (s.startsWith("//")) {
                externas = true
                return null
            }
            val ruta = rutaEpub(carpeta, s)
            if (ruta == null) {
                noSoportadas = true
                return null
            }
            if (ruta in paquete.descartados) {
                grandes = true
                return null
            }
            val bytes = paquete.medios[ruta]
            if (bytes == null) {
                noSoportadas = true
                return null
            }
            if (ruta !in deteccion) deteccion[ruta] = DetectorImagen.detectar(bytes)
            val datos = deteccion[ruta]
            return when {
                datos == null -> {
                    noSoportadas = true
                    null
                }
                !datos.dentroDeTopes() -> {
                    grandes = true
                    null
                }
                else -> datos
            }
        }
    }

    private companion object {
        const val CONTENEDOR = "META-INF/container.xml"
        const val ENCRIPTACION = "META-INF/encryption.xml"
        val EXTENSIONES_TEXTO = setOf("opf", "xhtml", "html", "htm", "xml")
        val EXTENSIONES_IMAGEN = setOf("png", "jpg", "jpeg", "gif", "bmp", "webp")
        val ESQUEMA = Regex("^([A-Za-z][A-Za-z0-9+.-]*):")
        val SUBCONJUNTO_DTD = Regex("<!DOCTYPE[^>]*\\[", RegexOption.IGNORE_CASE)

        /** Algoritmos de ofuscación de fuentes (IDPF y Adobe): no son DRM. */
        val OFUSCACION_FUENTES = setOf(
            "http://www.idpf.org/2008/embedding",
            "http://ns.adobe.com/pdf/enc#RC",
        )

        fun esTipoHtml(tipo: String?): Boolean =
            tipo == null || tipo.isBlank() || tipo.trim().lowercase().let { it == "application/xhtml+xml" || it == "text/html" }

        /**
         * `true` si el DOCTYPE del capítulo declara un subconjunto interno (`[ ... ]`, donde viven las
         * entidades). Ese capítulo se omite: reducción de riesgo frente a XXE y entidades expandidas.
         */
        fun tieneSubconjuntoDtd(bytes: ByteArray): Boolean {
            val n = minOf(bytes.size, 8192)
            return SUBCONJUNTO_DTD.containsMatchIn(String(bytes, 0, n, Charsets.ISO_8859_1))
        }
    }
}

/**
 * Ruta normalizada dentro del paquete de [href] (relativa a [carpeta]): quita el fragmento y la consulta,
 * decodifica `%xx` y descarta lo que escape de la raíz o tenga esquema. Devuelve `null` si no es válida.
 */
internal fun rutaEpub(carpeta: String, href: String): String? {
    val limpio = href.trim().substringBefore('#').substringBefore('?')
    if (limpio.isEmpty()) return null
    return resolverRutaPaquete(carpeta, decodificarPorcentaje(limpio))
}

/** Decodifica `%xx` como bytes UTF-8 (no convierte "+" en espacio). Un `%` mal formado se deja tal cual. */
internal fun decodificarPorcentaje(s: String): String {
    if (s.indexOf('%') < 0) return s
    val salida = ByteArrayOutputStream(s.length)
    var i = 0
    while (i < s.length) {
        val c = s[i]
        if (c == '%' && i + 2 < s.length && esHex(s[i + 1]) && esHex(s[i + 2])) {
            salida.write(Character.digit(s[i + 1], 16) * 16 + Character.digit(s[i + 2], 16))
            i += 3
        } else {
            val cp = s.codePointAt(i)
            salida.write(String(Character.toChars(cp)).toByteArray(Charsets.UTF_8))
            i += Character.charCount(cp)
        }
    }
    return String(salida.toByteArray(), Charsets.UTF_8)
}

private fun esHex(c: Char): Boolean = c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F'

/** Ruta del OPF según META-INF/container.xml (el primer `rootfile`). */
private class ManejadorContenedor : DefaultHandler() {
    var rutaOpf: String? = null

    override fun startElement(uri: String?, localName: String?, qName: String?, a: Attributes) {
        if (rutaOpf == null && XmlSeguro.local(localName, qName) == "rootfile") {
            rutaOpf = XmlSeguro.atributo(a, "full-path")?.takeIf { it.isNotBlank() }
        }
    }
}

/** Elemento del manifest del OPF. */
private class ItemOpf(val href: String, val tipo: String?)

/** Manifest, spine, título y autores del OPF. */
private class ManejadorOpf : DefaultHandler() {
    val manifiesto = HashMap<String, ItemOpf>()
    val spine = ArrayList<String>()
    var titulo: String? = null
    val autores = ArrayList<String>()

    private var enManifiesto = false
    private var enSpine = false
    private var enMetadatos = false
    private var capturando: String? = null
    private val texto = StringBuilder()

    override fun startElement(uri: String?, localName: String?, qName: String?, a: Attributes) {
        when (XmlSeguro.local(localName, qName)) {
            "manifest" -> enManifiesto = true
            "spine" -> enSpine = true
            "metadata" -> enMetadatos = true
            "item" -> if (enManifiesto) {
                val id = XmlSeguro.atributo(a, "id")
                val href = XmlSeguro.atributo(a, "href")
                if (id != null && href != null && id !in manifiesto) {
                    manifiesto[id] = ItemOpf(href, XmlSeguro.atributo(a, "media-type"))
                }
            }
            "itemref" -> if (enSpine) XmlSeguro.atributo(a, "idref")?.let { spine.add(it) }
            "title", "creator" -> if (enMetadatos && capturando == null) {
                val n = XmlSeguro.local(localName, qName)
                // Solo el primer título; todos los autores.
                if (n == "creator" || titulo == null) {
                    capturando = n
                    texto.setLength(0)
                }
            }
        }
    }

    override fun characters(ch: CharArray, start: Int, length: Int) {
        if (capturando != null) texto.append(ch, start, length)
    }

    override fun endElement(uri: String?, localName: String?, qName: String?) {
        val n = XmlSeguro.local(localName, qName)
        when (n) {
            "manifest" -> enManifiesto = false
            "spine" -> enSpine = false
            "metadata" -> enMetadatos = false
            "title", "creator" -> if (n == capturando) {
                val t = texto.toString().trim().replace(Regex("\\s+"), " ")
                if (n == "title") titulo = t else autores.add(t)
                capturando = null
            }
        }
    }
}

/** Un `EncryptedData` de META-INF/encryption.xml con su algoritmo y el recurso que cifra. */
private class DatoCifrado(val algoritmo: String?, val uri: String?)

/** Lista los `EncryptedData` de encryption.xml. Solo sirve para detectar DRM: nunca se descifra nada. */
private class ManejadorEncriptacion : DefaultHandler() {
    val datos = ArrayList<DatoCifrado>()
    private var dentro = false
    private var algoritmo: String? = null
    private var uriRecurso: String? = null

    override fun startElement(uri: String?, localName: String?, qName: String?, a: Attributes) {
        when (XmlSeguro.local(localName, qName)) {
            "EncryptedData" -> {
                dentro = true
                algoritmo = null
                uriRecurso = null
            }
            "EncryptionMethod" -> if (dentro && algoritmo == null) algoritmo = XmlSeguro.atributo(a, "Algorithm")?.trim()
            "CipherReference" -> if (dentro && uriRecurso == null) uriRecurso = XmlSeguro.atributo(a, "URI")
        }
    }

    override fun endElement(uri: String?, localName: String?, qName: String?) {
        if (XmlSeguro.local(localName, qName) == "EncryptedData" && dentro) {
            datos.add(DatoCifrado(algoritmo, uriRecurso))
            dentro = false
        }
    }
}
