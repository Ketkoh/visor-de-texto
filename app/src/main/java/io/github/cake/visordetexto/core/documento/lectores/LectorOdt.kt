package io.github.cake.visordetexto.core.documento.lectores

import io.github.cake.visordetexto.core.documento.Aviso
import io.github.cake.visordetexto.core.documento.Bloque
import io.github.cake.visordetexto.core.documento.Celda
import io.github.cake.visordetexto.core.documento.CodigoAviso
import io.github.cake.visordetexto.core.documento.CodigoError
import io.github.cake.visordetexto.core.documento.Documento
import io.github.cake.visordetexto.core.documento.ElementoLista
import io.github.cake.visordetexto.core.documento.Encabezado
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.Imagen
import io.github.cake.visordetexto.core.documento.LectorDocumento
import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.documento.Lista
import io.github.cake.visordetexto.core.documento.Metadatos
import io.github.cake.visordetexto.core.documento.Parrafo
import io.github.cake.visordetexto.core.documento.ResultadoLectura
import io.github.cake.visordetexto.core.documento.Tabla
import io.github.cake.visordetexto.core.documento.Tramo
import java.io.InputStream
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler

/** Tipo MIME que identifica un documento de texto OpenDocument. */
internal const val MIME_ODT = "application/vnd.oasis.opendocument.text"

/**
 * Lector de ODT (OpenDocument Text) a bloques. Usa solo el JDK (ZIP y SAX).
 *
 * No cierra la entrada y no lanza excepciones por contenido malo: devuelve [ResultadoLectura.Error].
 */
class LectorOdt : LectorDocumento {
    override val formatos: Set<FormatoDocumento> = setOf(FormatoDocumento.ODT)

    override fun leer(entrada: InputStream, limites: Limites): ResultadoLectura =
        protegido { leerInterno(entrada, limites) }

    private fun leerInterno(entrada: InputStream, limites: Limites): ResultadoLectura {
        val zip = ZipSeguro(entrada, limites).leerSeleccion { it in NECESARIAS }
        if (zip.nombres.isEmpty()) {
            return ResultadoLectura.Error(CodigoError.DANADO, "El archivo no es un ZIP válido")
        }
        val mime = zip.contenidos["mimetype"]?.toString(Charsets.UTF_8)?.trim()
        if (mime != MIME_ODT) {
            return ResultadoLectura.Error(CodigoError.NO_SOPORTADO, "El archivo no es un documento de texto ODT")
        }
        // Búsqueda de texto en el manifiesto: su DOCTYPE (ODF antiguo) no debe romper la lectura.
        val manifiesto = zip.contenidos["META-INF/manifest.xml"]
        if (manifiesto != null && String(manifiesto, Charsets.ISO_8859_1).contains("encryption-data")) {
            return ResultadoLectura.Error(CodigoError.CIFRADO, "El documento está cifrado o protegido con contraseña")
        }
        val contenido = zip.contenidos["content.xml"]
            ?: return ResultadoLectura.Error(CodigoError.DANADO, "Falta content.xml")

        val estilos = EstilosOdt()
        zip.contenidos["styles.xml"]?.let { XmlSeguro.analizar(it, ManejadorSoloEstilos(estilos)) }
        val meta = ManejadorMeta()
        zip.contenidos["meta.xml"]?.let { XmlSeguro.analizar(it, meta) }

        val m = ManejadorContenido(limites, estilos)
        XmlSeguro.analizar(contenido, m)

        val avisos = ArrayList<Aviso>()
        val omitido = CodigoAviso.CONTENIDO_OMITIDO
        if (m.notas) avisos.add(Aviso(omitido, "Se omitieron las notas al pie y notas finales"))
        if (m.comentarios) avisos.add(Aviso(omitido, "Se omitieron los comentarios"))
        if (m.cuadros) avisos.add(Aviso(omitido, "Se omitió el contenido de cuadros de texto"))
        if (m.tablaAnidada) {
            avisos.add(Aviso(CodigoAviso.ESTILO_SIMPLIFICADO, "Las tablas anidadas se aplanaron a texto"))
        }
        if (m.salida.truncado) {
            avisos.add(Aviso(CodigoAviso.LIMITE_ALCANZADO, "El documento se cortó al alcanzar el máximo de bloques"))
        }
        return ResultadoLectura.Exito(
            Documento(
                Metadatos(FormatoDocumento.ODT, meta.titulo?.takeIf { it.isNotBlank() }, meta.autor?.takeIf { it.isNotBlank() }),
                m.salida.bloques,
                avisos,
            ),
        )
    }

    private companion object {
        val NECESARIAS = setOf("mimetype", "META-INF/manifest.xml", "content.xml", "styles.xml", "meta.xml")
    }
}

/** Estilos de texto y de lista de un documento ODT (de styles.xml y de los automáticos de content.xml). */
private class EstilosOdt {
    private class Estilo(val padre: String?) {
        var negrita: Boolean? = null
        var cursiva: Boolean? = null
    }

    private val estilos = HashMap<String, Estilo>()
    private val nivelesNumerados = HashMap<String, MutableSet<Int>>()
    private var actual: Estilo? = null
    private var claveActual: String? = null
    private var listaActual: String? = null

    /** Resuelve (negrita, cursiva) de un estilo siguiendo la cadena de padres. */
    fun formato(familia: String, nombre: String?): Pair<Boolean, Boolean> {
        var negrita: Boolean? = null
        var cursiva: Boolean? = null
        var n = nombre
        var vueltas = 0
        while (n != null && vueltas++ < 16) {
            val e = estilos["$familia:$n"] ?: break
            if (negrita == null) negrita = e.negrita
            if (cursiva == null) cursiva = e.cursiva
            n = e.padre
        }
        return Pair(negrita ?: false, cursiva ?: false)
    }

    /** `true` si el nivel [nivel] de la lista [nombre] es numerado. */
    fun listaOrdenada(nombre: String?, nivel: Int): Boolean =
        nombre != null && nivelesNumerados[nombre]?.contains(nivel) == true

    fun inicio(local: String, a: Attributes) {
        when (local) {
            "style" -> {
                val nombre = XmlSeguro.atributo(a, "name")
                val familia = XmlSeguro.atributo(a, "family")
                if (nombre != null && familia != null) {
                    actual = Estilo(XmlSeguro.atributo(a, "parent-style-name"))
                    claveActual = "$familia:$nombre"
                }
            }
            "text-properties" -> actual?.let { e ->
                XmlSeguro.atributo(a, "font-weight")?.let { e.negrita = it == "bold" || (it.toIntOrNull() ?: 0) >= 600 }
                XmlSeguro.atributo(a, "font-style")?.let { e.cursiva = it == "italic" || it == "oblique" }
            }
            "list-style" -> listaActual = XmlSeguro.atributo(a, "name")
            "list-level-style-number" -> listaActual?.let { l ->
                val nivel = XmlSeguro.atributo(a, "level")?.toIntOrNull() ?: 1
                nivelesNumerados.getOrPut(l) { HashSet() }.add(nivel)
            }
        }
    }

    fun fin(local: String) {
        when (local) {
            "style" -> {
                val e = actual
                val c = claveActual
                if (e != null && c != null) estilos[c] = e
                actual = null
                claveActual = null
            }
            "list-style" -> listaActual = null
        }
    }
}

private class ManejadorSoloEstilos(private val estilos: EstilosOdt) : DefaultHandler() {
    override fun startElement(uri: String?, localName: String?, qName: String?, a: Attributes) =
        estilos.inicio(XmlSeguro.local(localName, qName), a)

    override fun endElement(uri: String?, localName: String?, qName: String?) =
        estilos.fin(XmlSeguro.local(localName, qName))
}

/** Título y autor de meta.xml. */
private class ManejadorMeta : DefaultHandler() {
    var titulo: String? = null
    var autor: String? = null
    private var actual: String? = null
    private val texto = StringBuilder()

    override fun startElement(uri: String?, localName: String?, qName: String?, a: Attributes) {
        val n = XmlSeguro.local(localName, qName)
        if (n == "title" || n == "creator") {
            actual = n
            texto.setLength(0)
        }
    }

    override fun characters(ch: CharArray, start: Int, length: Int) {
        if (actual != null) texto.append(ch, start, length)
    }

    override fun endElement(uri: String?, localName: String?, qName: String?) {
        val n = XmlSeguro.local(localName, qName)
        if (n == actual) {
            if (n == "title") titulo = texto.toString() else autor = texto.toString()
            actual = null
        }
    }
}

private class ListaOdt(val ordenada: Boolean, val estilo: String?) {
    val elementos = ArrayList<MutableList<Bloque>>()
}

private class FormatoActivo(val negrita: Boolean, val cursiva: Boolean, val enlace: String?)

/** Convierte content.xml en bloques. */
private class ManejadorContenido(
    private val limites: Limites,
    private val estilos: EstilosOdt,
) : DefaultHandler() {
    val salida = SalidaBloques(limites.maxBloques)
    var notas = false
    var comentarios = false
    var cuadros = false
    var tablaAnidada = false

    private var profundidad = 0
    private var ignorar = 0

    // Párrafo o encabezado actual.
    private var enParrafo = false
    private var nivelEncabezado = 0 // 0 = párrafo normal
    private var tramos = ConstructorTramos()
    private val formatos = ArrayList<FormatoActivo>()
    private var base = FormatoActivo(false, false, null)
    private var imagenes = ArrayList<AltImagen>()

    // Marcos de imagen.
    private var marco: AltImagen? = null
    private var marcoTieneImagen = false
    private var marcoTitulo: String? = null
    private var marcoDescripcion: String? = null
    private var textoMarco: StringBuilder? = null
    private var campoMarco: String? = null

    // Tablas.
    private var tablaProf = 0
    private var filas = ArrayList<List<Celda>>()
    private var fila = ArrayList<Celda>()
    private var celda = ArrayList<List<Tramo>>()
    private var primeraEsEncabezado = false
    private var enEncabezadoTabla = false
    private val imagenesTabla = ArrayList<AltImagen>()

    // Listas.
    private val pila = ArrayList<ListaOdt>()

    override fun startElement(uri: String?, localName: String?, qName: String?, a: Attributes) {
        profundidad++
        if (profundidad > limites.maxProfundidad) {
            throw ErrorLectura(CodigoError.LIMITE_EXCEDIDO, "El documento tiene un anidamiento excesivo")
        }
        val n = XmlSeguro.local(localName, qName)
        estilos.inicio(n, a)
        if (ignorar > 0) {
            ignorar++
            return
        }
        when (n) {
            "note" -> {
                notas = true
                ignorar = 1
            }
            "annotation" -> {
                comentarios = true
                ignorar = 1
            }
            "text-box" -> {
                cuadros = true
                ignorar = 1
            }
            "h" -> iniciarParrafo((XmlSeguro.atributo(a, "outline-level")?.toIntOrNull() ?: 1).coerceIn(1, 6), null)
            "p" -> if (!enParrafo) iniciarParrafo(0, XmlSeguro.atributo(a, "style-name"))
            "span" -> if (enParrafo) {
                val (b, i) = estilos.formato("text", XmlSeguro.atributo(a, "style-name"))
                val p = formatos.last()
                formatos.add(FormatoActivo(p.negrita || b, p.cursiva || i, p.enlace))
            }
            "a" -> if (enParrafo) {
                val p = formatos.last()
                formatos.add(FormatoActivo(p.negrita, p.cursiva, XmlSeguro.atributo(a, "href") ?: p.enlace))
            }
            "s" -> if (enParrafo) {
                val c = (XmlSeguro.atributo(a, "c")?.toIntOrNull() ?: 1).coerceIn(0, 10_000)
                agregarTexto(" ".repeat(c))
            }
            "tab" -> if (enParrafo) agregarTexto("\t")
            "line-break" -> if (enParrafo) agregarTexto("\n")
            "frame" -> {
                marco = AltImagen()
                marcoTieneImagen = false
                marcoTitulo = null
                marcoDescripcion = null
            }
            "image" -> if (marco != null) marcoTieneImagen = true
            "title", "desc" -> if (marco != null) {
                campoMarco = n
                textoMarco = StringBuilder()
            }
            "list" -> if (tablaProf == 0) {
                val estilo = XmlSeguro.atributo(a, "style-name") ?: pila.lastOrNull()?.estilo
                pila.add(ListaOdt(estilos.listaOrdenada(estilo, pila.size + 1), estilo))
            }
            "list-item", "list-header" -> if (tablaProf == 0 && pila.isNotEmpty()) {
                pila.last().elementos.add(ArrayList())
            }
            "table" -> {
                tablaProf++
                if (tablaProf == 1) {
                    filas = ArrayList()
                    primeraEsEncabezado = false
                    imagenesTabla.clear()
                } else {
                    tablaAnidada = true
                }
            }
            "table-header-rows" -> if (tablaProf == 1) enEncabezadoTabla = true
            "table-row" -> if (tablaProf == 1) fila = ArrayList()
            "table-cell" -> if (tablaProf == 1) celda = ArrayList()
        }
    }

    override fun characters(ch: CharArray, start: Int, length: Int) {
        if (ignorar > 0) return
        val campo = textoMarco
        if (campo != null) {
            campo.append(ch, start, length)
            return
        }
        if (enParrafo && marco == null) {
            val t = String(ch, start, length).replace('\n', ' ').replace('\r', ' ').replace('\t', ' ')
            agregarTexto(t)
        }
    }

    override fun endElement(uri: String?, localName: String?, qName: String?) {
        profundidad--
        val n = XmlSeguro.local(localName, qName)
        estilos.fin(n)
        if (ignorar > 0) {
            ignorar--
            return
        }
        when (n) {
            "h", "p" -> if (enParrafo && (n == "h") == (nivelEncabezado > 0)) {
                finalizarParrafo()
                enParrafo = false
            }
            "span", "a" -> if (enParrafo && formatos.size > 1) formatos.removeAt(formatos.lastIndex)
            "title", "desc" -> if (marco != null && campoMarco == n) {
                val t = textoMarco?.toString()?.takeIf { it.isNotBlank() }
                if (n == "title") marcoTitulo = t else marcoDescripcion = t
                textoMarco = null
                campoMarco = null
            }
            "frame" -> {
                if (marcoTieneImagen) {
                    imagenes.add(AltImagen(marcoTitulo ?: marcoDescripcion))
                }
                marco = null
            }
            "list" -> if (tablaProf == 0 && pila.isNotEmpty()) cerrarLista()
            "table-header-rows" -> enEncabezadoTabla = false
            "table-cell" -> if (tablaProf == 1) fila.add(Celda(unirParrafos(celda)))
            "table-row" -> if (tablaProf == 1) {
                if (filas.isEmpty() && enEncabezadoTabla) primeraEsEncabezado = true
                filas.add(fila)
            }
            "table" -> {
                if (tablaProf == 1) {
                    if (filas.isNotEmpty()) emitir(Tabla(filas, primeraEsEncabezado))
                    imagenesTabla.forEach { emitir(Imagen(it.alt)) }
                    imagenesTabla.clear()
                }
                tablaProf--
            }
        }
    }

    private fun iniciarParrafo(nivel: Int, estilo: String?) {
        enParrafo = true
        nivelEncabezado = nivel
        tramos = ConstructorTramos()
        imagenes = ArrayList()
        formatos.clear()
        // Para encabezados no se hereda la negrita del estilo (sería ruido); para párrafos sí.
        val (b, i) = if (nivel == 0) estilos.formato("paragraph", estilo) else Pair(false, false)
        base = FormatoActivo(b, i, null)
        formatos.add(base)
    }

    private fun agregarTexto(texto: String) {
        val f = formatos.lastOrNull() ?: return
        tramos.agregar(texto, f.negrita, f.cursiva, f.enlace)
    }

    private fun finalizarParrafo() {
        val ts = tramos.construir()
        val vacio = ts.all { it.texto.isBlank() }
        if (tablaProf > 0) {
            if (!vacio) celda.add(ts)
            imagenesTabla.addAll(imagenes)
            return
        }
        if (!vacio) {
            emitir(if (nivelEncabezado > 0) Encabezado(nivelEncabezado, ts) else Parrafo(ts))
        }
        imagenes.forEach { emitir(Imagen(it.alt)) }
    }

    /** Agrega un bloque al elemento de lista abierto, o al documento si no hay lista. */
    private fun emitir(bloque: Bloque) {
        val abierta = pila.lastOrNull()
        if (abierta != null && abierta.elementos.isNotEmpty()) {
            abierta.elementos.last().add(bloque)
        } else {
            salida.agregar(bloque)
        }
    }

    private fun cerrarLista() {
        val l = pila.removeAt(pila.lastIndex)
        val lista = Lista(l.ordenada, l.elementos.map { ElementoLista(it) })
        emitir(lista)
    }
}
