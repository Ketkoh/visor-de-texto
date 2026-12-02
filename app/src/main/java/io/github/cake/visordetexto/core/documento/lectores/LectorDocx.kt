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
import java.io.PushbackInputStream
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler

/**
 * Lector de DOCX (Office Open XML) a bloques. Usa solo el JDK (ZIP y SAX).
 *
 * No cierra la entrada y no lanza excepciones por contenido malo: devuelve [ResultadoLectura.Error].
 */
class LectorDocx : LectorDocumento {
    override val formatos: Set<FormatoDocumento> = setOf(FormatoDocumento.DOCX)

    override fun leer(entrada: InputStream, limites: Limites): ResultadoLectura =
        protegido { leerInterno(entrada, limites) }

    private fun leerInterno(entrada: InputStream, limites: Limites): ResultadoLectura {
        val atras = PushbackInputStream(entrada, 4)
        val cabecera = ByteArray(4)
        var n = 0
        while (n < 4) {
            val k = atras.read(cabecera, n, 4 - n)
            if (k < 0) break
            n += k
        }
        if (n > 0) atras.unread(cabecera, 0, n)
        if (n == 4 && cabecera.contentEquals(FIRMA_OLE)) {
            return ResultadoLectura.Error(CodigoError.CIFRADO, "El documento está cifrado o protegido con contraseña")
        }

        val zip = ZipSeguro(atras, limites).leerSeleccion { it in NECESARIAS }
        if (zip.nombres.isEmpty()) {
            return ResultadoLectura.Error(CodigoError.DANADO, "El archivo no es un ZIP válido")
        }
        val xmlDocumento = zip.contenidos[DOCUMENTO]
            ?: return ResultadoLectura.Error(CodigoError.DANADO, "Falta word/document.xml")

        val estilos = ManejadorEstilos()
        zip.contenidos[ESTILOS]?.let { XmlSeguro.analizar(it, estilos) }
        val numeracion = ManejadorNumeracion()
        zip.contenidos[NUMERACION]?.let { XmlSeguro.analizar(it, numeracion) }
        val rels = ManejadorRelaciones()
        zip.contenidos[RELACIONES]?.let { XmlSeguro.analizar(it, rels) }
        val core = ManejadorCore()
        zip.contenidos[CORE]?.let { XmlSeguro.analizar(it, core) }

        val m = ManejadorDocumento(limites, estilos.nombres, numeracion, rels.destinos)
        XmlSeguro.analizar(xmlDocumento, m)

        val avisos = ArrayList<Aviso>()
        val omitido = CodigoAviso.CONTENIDO_OMITIDO
        if (m.notas) avisos.add(Aviso(omitido, "Se omitieron las notas al pie y notas finales"))
        if (m.comentarios || DOCX_COMENTARIOS in zip.nombres) {
            avisos.add(Aviso(omitido, "Se omitieron los comentarios"))
        }
        if (m.encabezados || zip.nombres.any { ENCABEZADO_PIE.matches(it) }) {
            avisos.add(Aviso(omitido, "Se omitieron los encabezados y pies de página"))
        }
        if (m.cuadros) avisos.add(Aviso(omitido, "Se omitió el contenido de cuadros de texto"))
        if (m.tablaAnidada) {
            avisos.add(Aviso(CodigoAviso.ESTILO_SIMPLIFICADO, "Las tablas anidadas se aplanaron a texto"))
        }
        if (m.salida.truncado) {
            avisos.add(Aviso(CodigoAviso.LIMITE_ALCANZADO, "El documento se cortó al alcanzar el máximo de bloques"))
        }
        return ResultadoLectura.Exito(
            Documento(
                Metadatos(FormatoDocumento.DOCX, core.titulo?.takeIf { it.isNotBlank() }, core.autor?.takeIf { it.isNotBlank() }),
                m.salida.bloques,
                avisos,
            ),
        )
    }

    private companion object {
        val FIRMA_OLE = byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte())
        const val DOCUMENTO = "word/document.xml"
        const val ESTILOS = "word/styles.xml"
        const val NUMERACION = "word/numbering.xml"
        const val RELACIONES = "word/_rels/document.xml.rels"
        const val CORE = "docProps/core.xml"
        const val DOCX_COMENTARIOS = "word/comments.xml"
        val NECESARIAS = setOf(DOCUMENTO, ESTILOS, NUMERACION, RELACIONES, CORE)
        val ENCABEZADO_PIE = Regex("^word/(header|footer)\\d*\\.xml$")
    }
}

private const val NS_R = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"

/** Nombre de cada estilo (en minúsculas) por su styleId. */
private class ManejadorEstilos : DefaultHandler() {
    val nombres = HashMap<String, String>()
    private var id: String? = null

    override fun startElement(uri: String?, localName: String?, qName: String?, a: Attributes) {
        when (XmlSeguro.local(localName, qName)) {
            "style" -> id = XmlSeguro.atributo(a, "styleId")
            "name" -> id?.let { i -> XmlSeguro.atributo(a, "val")?.let { nombres[i] = it.lowercase() } }
        }
    }

    override fun endElement(uri: String?, localName: String?, qName: String?) {
        if (XmlSeguro.local(localName, qName) == "style") id = null
    }
}

/** Tipo (ordenada o no) de cada nivel de cada lista, según numbering.xml. */
private class ManejadorNumeracion : DefaultHandler() {
    private val formatos = HashMap<String, Boolean>()
    private val abstractoDeNum = HashMap<String, String>()
    private var abstracto: String? = null
    private var nivel: String? = null
    private var num: String? = null

    /** Cualquier formato distinto de "bullet" es ordenado. Lo desconocido se trata como viñeta. */
    fun ordenada(numId: String, nivel: Int): Boolean {
        val abs = abstractoDeNum[numId] ?: return false
        return formatos["$abs:$nivel"] ?: false
    }

    override fun startElement(uri: String?, localName: String?, qName: String?, a: Attributes) {
        when (XmlSeguro.local(localName, qName)) {
            "abstractNum" -> abstracto = XmlSeguro.atributo(a, "abstractNumId")
            "lvl" -> if (abstracto != null) nivel = XmlSeguro.atributo(a, "ilvl")
            "numFmt" -> {
                val abs = abstracto
                val lvl = nivel
                val v = XmlSeguro.atributo(a, "val")
                if (abs != null && lvl != null && v != null) formatos["$abs:$lvl"] = v != "bullet"
            }
            "num" -> num = XmlSeguro.atributo(a, "numId")
            "abstractNumId" -> {
                val n = num
                val v = XmlSeguro.atributo(a, "val")
                if (n != null && v != null) abstractoDeNum[n] = v
            }
        }
    }

    override fun endElement(uri: String?, localName: String?, qName: String?) {
        when (XmlSeguro.local(localName, qName)) {
            "abstractNum" -> abstracto = null
            "lvl" -> nivel = null
            "num" -> num = null
        }
    }
}

/** Destinos de hipervínculos por id de relación. */
private class ManejadorRelaciones : DefaultHandler() {
    val destinos = HashMap<String, String>()

    override fun startElement(uri: String?, localName: String?, qName: String?, a: Attributes) {
        if (XmlSeguro.local(localName, qName) != "Relationship") return
        val tipo = XmlSeguro.atributo(a, "Type") ?: return
        val id = XmlSeguro.atributo(a, "Id") ?: return
        val destino = XmlSeguro.atributo(a, "Target") ?: return
        if (tipo.endsWith("/hyperlink")) destinos[id] = destino
    }
}

/** Título y autor de docProps/core.xml. */
private class ManejadorCore : DefaultHandler() {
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

private class NivelLista(val ordenada: Boolean) {
    val elementos = ArrayList<MutableList<Bloque>>()
}

/** Convierte word/document.xml en bloques. */
private class ManejadorDocumento(
    private val limites: Limites,
    private val estilos: Map<String, String>,
    private val numeracion: ManejadorNumeracion,
    private val destinos: Map<String, String>,
) : DefaultHandler() {
    val salida = SalidaBloques(limites.maxBloques)
    var notas = false
    var comentarios = false
    var encabezados = false
    var cuadros = false
    var tablaAnidada = false

    private var profundidad = 0
    private var ignorar = 0

    // Párrafo actual.
    private var enParrafo = false
    private var estiloId: String? = null
    private var esquema: Int? = null
    private var numId: String? = null
    private var nivelLista = 0
    private var tramos = ConstructorTramos()
    private var imagenes = ArrayList<AltImagen>()
    private var enPPr = 0

    // Tramo (w:r) actual.
    private var enRun = false
    private var enRPr = false
    private var negrita = false
    private var cursiva = false
    private var enT = false
    private val textoRun = StringBuilder()
    private var enlace: String? = null
    private var dibujo: AltImagen? = null

    // Tablas.
    private var tablaProf = 0
    private var filas = ArrayList<List<Celda>>()
    private var fila = ArrayList<Celda>()
    private var celda = ArrayList<List<Tramo>>()
    private var primeraEsEncabezado = false
    private val imagenesTabla = ArrayList<AltImagen>()

    // Listas abiertas (la última es la más profunda).
    private val pila = ArrayList<NivelLista>()

    override fun startElement(uri: String?, localName: String?, qName: String?, a: Attributes) {
        profundidad++
        if (profundidad > limites.maxProfundidad) {
            throw ErrorLectura(CodigoError.LIMITE_EXCEDIDO, "El documento tiene un anidamiento excesivo")
        }
        if (ignorar > 0) {
            ignorar++
            return
        }
        when (XmlSeguro.local(localName, qName)) {
            "txbxContent" -> {
                cuadros = true
                ignorar = 1
            }
            "Fallback" -> ignorar = 1
            "footnoteReference", "endnoteReference" -> notas = true
            "commentReference" -> comentarios = true
            "headerReference", "footerReference" -> encabezados = true
            "p" -> iniciarParrafo()
            "pPr" -> if (enParrafo) enPPr++
            "pStyle" -> if (enPPr > 0) estiloId = XmlSeguro.atributo(a, "val")
            "outlineLvl" -> if (enPPr > 0) esquema = XmlSeguro.atributo(a, "val")?.toIntOrNull()
            "ilvl" -> if (enPPr > 0) nivelLista = (XmlSeguro.atributo(a, "val")?.toIntOrNull() ?: 0).coerceIn(0, 8)
            "numId" -> if (enPPr > 0) numId = XmlSeguro.atributo(a, "val")
            "r" -> if (enParrafo) {
                enRun = true
                negrita = false
                cursiva = false
                textoRun.setLength(0)
            }
            "rPr" -> if (enRun && enPPr == 0) enRPr = true
            "b" -> if (enRPr) negrita = activo(a)
            "i" -> if (enRPr) cursiva = activo(a)
            "t" -> if (enRun) enT = true
            "tab" -> if (enRun && enPPr == 0) textoRun.append('\t')
            "br", "cr" -> if (enRun) textoRun.append('\n')
            "hyperlink" -> if (enParrafo) {
                enlace = XmlSeguro.atributoNs(a, NS_R, "id")?.let { destinos[it] }
            }
            "drawing", "pict" -> if (enParrafo) {
                dibujo = AltImagen().also { imagenes.add(it) }
            }
            "docPr" -> dibujo?.let { d ->
                if (d.alt == null) d.alt = XmlSeguro.atributo(a, "descr")?.takeIf { it.isNotBlank() }
            }
            "tbl" -> {
                tablaProf++
                if (tablaProf == 1) {
                    cerrarListas()
                    filas = ArrayList()
                    primeraEsEncabezado = false
                    imagenesTabla.clear()
                } else {
                    tablaAnidada = true
                }
            }
            "tr" -> if (tablaProf == 1) fila = ArrayList()
            "tblHeader" -> if (tablaProf == 1 && filas.isEmpty()) primeraEsEncabezado = true
            "tc" -> if (tablaProf == 1) celda = ArrayList()
        }
    }

    override fun characters(ch: CharArray, start: Int, length: Int) {
        if (ignorar == 0 && enT && enRun) textoRun.append(ch, start, length)
    }

    override fun endElement(uri: String?, localName: String?, qName: String?) {
        profundidad--
        if (ignorar > 0) {
            ignorar--
            return
        }
        when (XmlSeguro.local(localName, qName)) {
            "p" -> if (enParrafo) {
                finalizarParrafo()
                enParrafo = false
            }
            "pPr" -> if (enPPr > 0) enPPr--
            "rPr" -> enRPr = false
            "r" -> if (enRun) {
                tramos.agregar(textoRun.toString(), negrita, cursiva, enlace)
                enRun = false
            }
            "t" -> enT = false
            "hyperlink" -> enlace = null
            "drawing", "pict" -> dibujo = null
            "tc" -> if (tablaProf == 1) fila.add(Celda(unirParrafos(celda)))
            "tr" -> if (tablaProf == 1) filas.add(fila)
            "tbl" -> {
                if (tablaProf == 1) {
                    if (filas.isNotEmpty()) salida.agregar(Tabla(filas, primeraEsEncabezado))
                    imagenesTabla.forEach { salida.agregar(Imagen(it.alt)) }
                    imagenesTabla.clear()
                }
                tablaProf--
            }
        }
    }

    override fun endDocument() {
        cerrarListas()
    }

    /** `w:b` y `w:i` están activos salvo que w:val sea 0, false u off. */
    private fun activo(a: Attributes): Boolean {
        val v = XmlSeguro.atributo(a, "val")?.lowercase() ?: return true
        return v != "0" && v != "false" && v != "off"
    }

    private fun iniciarParrafo() {
        enParrafo = true
        estiloId = null
        esquema = null
        numId = null
        nivelLista = 0
        tramos = ConstructorTramos()
        imagenes = ArrayList()
        enPPr = 0
        enRun = false
        enRPr = false
        enT = false
        enlace = null
        dibujo = null
    }

    private fun finalizarParrafo() {
        val ts = tramos.construir()
        val vacio = ts.all { it.texto.isBlank() }
        if (tablaProf > 0) {
            if (!vacio) celda.add(ts)
            imagenesTabla.addAll(imagenes)
            return
        }
        val nivel = nivelEncabezado()
        val enLista = nivel == null && numId != null && numId != "0"
        if (enLista) {
            if (vacio && imagenes.isEmpty()) return
            val bloques = ArrayList<Bloque>()
            if (!vacio) bloques.add(Parrafo(ts))
            imagenes.forEach { bloques.add(Imagen(it.alt)) }
            agregarElemento(numeracion.ordenada(numId!!, nivelLista), nivelLista, bloques)
            return
        }
        cerrarListas()
        if (!vacio) salida.agregar(if (nivel != null) Encabezado(nivel, ts) else Parrafo(ts))
        imagenes.forEach { salida.agregar(Imagen(it.alt)) }
    }

    /** Nivel de encabezado (1 a 6) del párrafo actual, o `null` si no es encabezado. */
    private fun nivelEncabezado(): Int? {
        val o = esquema
        if (o != null && o in 0..8) return minOf(o + 1, 6)
        val id = estiloId ?: return null
        val nombre = estilos[id] ?: id.lowercase()
        if (nombre == "title") return 1
        val m = ENCABEZADO.matchEntire(nombre) ?: return null
        return m.groupValues[1].toInt().coerceIn(1, 6)
    }

    private fun agregarElemento(ordenada: Boolean, nivel: Int, bloques: MutableList<Bloque>) {
        val d = minOf(nivel, pila.size)
        while (pila.size > d + 1) cerrarNivel()
        if (pila.size == d + 1 && pila.last().ordenada != ordenada) cerrarNivel()
        if (pila.size == d) pila.add(NivelLista(ordenada))
        pila.last().elementos.add(bloques)
    }

    private fun cerrarNivel() {
        val n = pila.removeAt(pila.lastIndex)
        val lista = Lista(n.ordenada, n.elementos.map { ElementoLista(it) })
        if (pila.isEmpty()) salida.agregar(lista) else pila.last().elementos.last().add(lista)
    }

    private fun cerrarListas() {
        while (pila.isNotEmpty()) cerrarNivel()
    }

    private companion object {
        val ENCABEZADO = Regex("^heading\\s*(\\d)$")
    }
}
