package io.github.cake.visordetexto.core.documento.lectores

import io.github.cake.visordetexto.core.documento.Aviso
import io.github.cake.visordetexto.core.documento.Bloque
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
import io.github.cake.visordetexto.core.documento.Tramo
import java.io.InputStream
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler

/**
 * Lector de ODP (presentación OpenDocument) a bloques. Usa solo el JDK.
 *
 * Cada `draw:page` da un [Encabezado] de nivel 2 seguido de sus párrafos, listas, tablas e imágenes
 * (como marcador). Las notas del orador se omiten. No cierra la entrada.
 */
class LectorOdp : LectorDocumento {
    override val formatos: Set<FormatoDocumento> = setOf(FormatoDocumento.ODP)

    override fun leer(entrada: InputStream, limites: Limites): ResultadoLectura =
        protegido { leerInterno(entrada, limites) }

    private fun leerInterno(entrada: InputStream, limites: Limites): ResultadoLectura {
        val zip = oficinaLeerZip(entrada, limites) { it == "mimetype" || it == "META-INF/manifest.xml" || it == "content.xml" }
        val mime = zip.contenidos["mimetype"]?.toString(Charsets.UTF_8)?.trim()
        if (mime != null && mime != MIME) {
            return ResultadoLectura.Error(CodigoError.NO_SOPORTADO, "El archivo no es una presentación ODP")
        }
        oficinaRechazarCifradoOdf(zip)
        val contenido = zip.contenidos["content.xml"]
            ?: return ResultadoLectura.Error(CodigoError.DANADO, "Falta content.xml")

        val presupuesto = OficinaPresupuesto(limites.maxBloques)
        val m = Manejador(presupuesto, limites)
        XmlSeguro.analizar(contenido, m)

        val avisos = ArrayList<Aviso>()
        avisos.addAll(oficinaAvisosComunes(presupuesto))
        if (m.hayImagenes) avisos.add(Aviso(CodigoAviso.CONTENIDO_OMITIDO, "Se omitieron las imágenes"))
        if (m.hayNotas) avisos.add(Aviso(CodigoAviso.CONTENIDO_OMITIDO, "Se omitieron las notas del orador"))
        if (presupuesto.truncado) {
            avisos.add(Aviso(CodigoAviso.LIMITE_ALCANZADO, "El documento se cortó al alcanzar el máximo de bloques"))
        }
        return ResultadoLectura.Exito(Documento(Metadatos(FormatoDocumento.ODP), m.bloques, avisos))
    }

    private class ListaEnCurso(val ordenada: Boolean, val estilo: String?) {
        val elementos = ArrayList<MutableList<Bloque>>()
    }

    private class Manejador(private val presupuesto: OficinaPresupuesto, private val limites: Limites) : DefaultHandler() {
        val bloques = ArrayList<Bloque>()
        var hayImagenes = false
            private set
        var hayNotas = false
            private set

        private val tabla = OficinaTablaOdf(presupuesto)
        private var profundidad = 0
        private var ignorar = 0
        private var paginas = 0
        private var enPagina = false
        private var tablaReservada = false

        // Párrafo actual.
        private var parrafo: StringBuilder? = null
        private var profundidadParrafo = 0
        private var imagenesPendientes = 0

        // Listas.
        private val pila = ArrayList<ListaEnCurso>()
        private val estilosNumerados = HashSet<String>()
        private var estiloListaActual: String? = null

        override fun startElement(uri: String?, localName: String?, qName: String?, a: Attributes) {
            profundidad++
            if (profundidad > limites.maxProfundidad) {
                throw ErrorLectura(CodigoError.LIMITE_EXCEDIDO, "El documento tiene un anidamiento excesivo")
            }
            if (ignorar > 0) {
                ignorar++
                return
            }
            val n = XmlSeguro.local(localName, qName)
            when (n) {
                "list-style" -> estiloListaActual = XmlSeguro.atributo(a, "name")
                "list-level-style-number" -> estiloListaActual?.let { estilosNumerados.add(it) }
                "page" -> {
                    paginas++
                    enPagina = true
                    if (presupuesto.gastar(1)) bloques.add(Encabezado(2, listOf(Tramo(tituloPagina(a)))))
                }
                "notes" -> {
                    hayNotas = true
                    ignorar = 1
                }
                "annotation", "note" -> ignorar = 1
            }
            if (ignorar > 0 || !enPagina) return
            when (n) {
                "image" -> {
                    hayImagenes = true
                    if (parrafo != null) imagenesPendientes++ else emitir(Imagen("imagen"))
                    ignorar = 1
                }
                "table" -> {
                    if (!tabla.activa) tablaReservada = presupuesto.gastar(1)
                    tabla.inicioTabla()
                }
                "table-row" -> tabla.inicioFila(a)
                "table-cell", "covered-table-cell" -> tabla.inicioCelda(a)
                "list" -> if (!tabla.activa) {
                    val estilo = XmlSeguro.atributo(a, "style-name") ?: pila.lastOrNull()?.estilo
                    pila.add(ListaEnCurso(estilo != null && estilo in estilosNumerados, estilo))
                }
                "list-item", "list-header" -> if (!tabla.activa && pila.isNotEmpty()) {
                    presupuesto.gastar(1)
                    pila.last().elementos.add(ArrayList())
                }
                "p", "h" -> if (parrafo == null && (tabla.enCelda || !tabla.activa)) {
                    parrafo = StringBuilder()
                    profundidadParrafo = profundidad
                }
                "s" -> parrafo?.let { oficinaAnexarRepetido(it, ' ', (XmlSeguro.atributo(a, "c")?.toIntOrNull() ?: 1).coerceIn(0, 10_000), presupuesto) }
                "tab" -> parrafo?.let { oficinaAnexar(it, "\t", presupuesto) }
                "line-break" -> parrafo?.let { oficinaAnexar(it, "\n", presupuesto) }
            }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            if (ignorar > 0) return
            val p = parrafo ?: return
            val s = String(ch, start, length).replace('\n', ' ').replace('\r', ' ').replace('\t', ' ')
            oficinaAnexar(p, s, presupuesto)
        }

        override fun endElement(uri: String?, localName: String?, qName: String?) {
            if (ignorar > 0) {
                ignorar--
                profundidad--
                return
            }
            when (XmlSeguro.local(localName, qName)) {
                "list-style" -> estiloListaActual = null
                "page" -> enPagina = false
                "p", "h" -> {
                    val p = parrafo
                    if (p != null && profundidad == profundidadParrafo) {
                        parrafo = null
                        finParrafo(p.toString())
                    }
                }
                "table-cell", "covered-table-cell" -> if (enPagina) tabla.finCelda()
                "table-row" -> if (enPagina) tabla.finFila()
                "table" -> if (enPagina && tabla.activa) {
                    val t = tabla.finTabla()
                    if (t != null && !tabla.activa && tablaReservada) emitir(t, cobrado = true)
                }
                "list" -> if (enPagina && !tabla.activa && pila.isNotEmpty()) {
                    val l = pila.removeAt(pila.lastIndex)
                    if (l.elementos.any { it.isNotEmpty() }) {
                        emitir(Lista(l.ordenada, l.elementos.map { ElementoLista(it) }))
                    }
                }
            }
            profundidad--
        }

        private fun finParrafo(texto: String) {
            if (tabla.activa) {
                tabla.parrafo(texto)
            } else if (texto.isNotBlank()) {
                emitir(Parrafo(listOf(Tramo(texto))))
            }
            while (imagenesPendientes > 0) {
                imagenesPendientes--
                emitir(Imagen("imagen"))
            }
        }

        /** Agrega [bloque] al elemento de lista abierto o, si no hay lista, a la diapositiva. */
        private fun emitir(bloque: Bloque, cobrado: Boolean = false) {
            if (!cobrado && !presupuesto.gastar(1)) return
            val abierta = pila.lastOrNull()
            if (abierta != null && abierta.elementos.isNotEmpty()) {
                abierta.elementos.last().add(bloque)
            } else {
                bloques.add(bloque)
            }
        }

        private fun tituloPagina(a: Attributes): String {
            val base = "Diapositiva $paginas"
            val nombre = XmlSeguro.atributo(a, "name")?.trim().orEmpty()
            return if (nombre.isEmpty() || GENERICO.matches(nombre)) base else "$base: $nombre"
        }
    }

    private companion object {
        const val MIME = "application/vnd.oasis.opendocument.presentation"
        val GENERICO = Regex("(?i)(page|slide|pagina|página|diapositiva)[ _-]*\\d+")
    }
}
