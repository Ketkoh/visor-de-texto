package io.github.cake.visordetexto.core.documento.lectores

import io.github.cake.visordetexto.core.documento.Aviso
import io.github.cake.visordetexto.core.documento.Bloque
import io.github.cake.visordetexto.core.documento.Celda
import io.github.cake.visordetexto.core.documento.CodigoAviso
import io.github.cake.visordetexto.core.documento.CodigoError
import io.github.cake.visordetexto.core.documento.Documento
import io.github.cake.visordetexto.core.documento.Encabezado
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.Imagen
import io.github.cake.visordetexto.core.documento.LectorDocumento
import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.documento.Metadatos
import io.github.cake.visordetexto.core.documento.Parrafo
import io.github.cake.visordetexto.core.documento.ResultadoLectura
import io.github.cake.visordetexto.core.documento.Tabla
import io.github.cake.visordetexto.core.documento.Tramo
import java.io.InputStream
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler

/**
 * Lector de PPTX (PowerPoint) a bloques. Usa solo el JDK (ZIP y SAX).
 *
 * Cada diapositiva da un [Encabezado] de nivel 2, sus párrafos, tablas e imágenes (como marcador).
 * Las notas del orador se omiten. No cierra la entrada y no lanza excepciones por contenido malo.
 */
class LectorPptx : LectorDocumento {
    override val formatos: Set<FormatoDocumento> = setOf(FormatoDocumento.PPTX)

    override fun leer(entrada: InputStream, limites: Limites): ResultadoLectura =
        protegido { leerInterno(entrada, limites) }

    private fun leerInterno(entrada: InputStream, limites: Limites): ResultadoLectura {
        val zip = oficinaLeerZip(entrada, limites) {
            it == PRESENTACION || it == RELS ||
                (it.startsWith(DIAPOSITIVAS) && it.endsWith(".xml") && it.indexOf('/', DIAPOSITIVAS.length) < 0)
        }
        oficinaRechazarCifradoOoxml(zip)
        val presentacion = zip.contenidos[PRESENTACION]
            ?: return ResultadoLectura.Error(CodigoError.DANADO, "Falta ppt/presentation.xml")

        val ids = ArrayList<String>()
        XmlSeguro.analizar(
            presentacion,
            object : DefaultHandler() {
                override fun startElement(uri: String?, localName: String?, qName: String?, a: Attributes) {
                    if (XmlSeguro.local(localName, qName) == "sldId") oficinaIdRelacion(a)?.let { ids.add(it) }
                }
            },
        )
        val relaciones = zip.contenidos[RELS]?.let { oficinaLeerRelaciones(it) } ?: emptyMap()
        val rutas: List<String> = if (ids.isNotEmpty()) {
            ids.map { id -> relaciones[id]?.let { oficinaResolverRuta("ppt/", it) } ?: "" }
        } else {
            zip.contenidos.keys.filter { it.startsWith(DIAPOSITIVAS) }.sortedWith(
                compareBy({ numeroDe(it) }, { it }),
            )
        }

        val presupuesto = OficinaPresupuesto(limites.maxBloques)
        val bloques = ArrayList<Bloque>()
        var hayImagenes = false
        var emitidas = 0
        for (ruta in rutas) {
            val bytes = zip.contenidos[ruta] ?: continue
            if (!presupuesto.gastar(1)) break
            val m = ManejadorDiapositiva(presupuesto, limites.maxProfundidad)
            XmlSeguro.analizar(bytes, m)
            emitidas++
            val texto = "Diapositiva $emitidas"
            val titulo = m.titulo
            bloques.add(Encabezado(2, listOf(Tramo(if (titulo.isNullOrBlank()) texto else "$texto: $titulo"))))
            bloques.addAll(m.bloques)
            if (m.hayImagenes) hayImagenes = true
            if (presupuesto.truncado) break
        }

        val avisos = ArrayList<Aviso>()
        if (hayImagenes) {
            avisos.add(Aviso(CodigoAviso.CONTENIDO_OMITIDO, "Se omitieron las imágenes"))
        }
        if (zip.nombres.any { it.startsWith("ppt/notesSlides/") }) {
            avisos.add(Aviso(CodigoAviso.CONTENIDO_OMITIDO, "Se omitieron las notas del orador"))
        }
        if (presupuesto.truncado) {
            avisos.add(Aviso(CodigoAviso.LIMITE_ALCANZADO, "El documento se cortó al alcanzar el máximo de bloques"))
        }
        return ResultadoLectura.Exito(Documento(Metadatos(FormatoDocumento.PPTX), bloques, avisos))
    }

    /** Número que va dentro del nombre de archivo (slide12.xml da 12). */
    private fun numeroDe(ruta: String): Int =
        ruta.substringAfterLast('/').filter { it.isDigit() }.toIntOrNull() ?: Int.MAX_VALUE

    /** Convierte una diapositiva en bloques. El título se guarda aparte para ir en el encabezado. */
    private class ManejadorDiapositiva(
        private val presupuesto: OficinaPresupuesto,
        private val maxProfundidad: Int,
    ) : DefaultHandler() {
        val bloques = ArrayList<Bloque>()
        var titulo: String? = null
            private set
        var hayImagenes = false
            private set

        private var profundidad = 0
        private var ignorar = 0

        // Forma actual.
        private var enForma = false
        private var formaEsTitulo = false
        private val parrafosTitulo = ArrayList<String>()

        // Párrafo actual.
        private var parrafo: StringBuilder? = null
        private var enT = false

        // Tabla.
        private var tablaProf = 0
        private var filas = ArrayList<List<Celda>>()
        private var fila = ArrayList<Celda>()
        private var celda: ArrayList<String>? = null
        private var primeraEsEncabezado = false
        private var hayTextoTabla = false
        private var tablaReservada = false

        override fun startElement(uri: String?, localName: String?, qName: String?, a: Attributes) {
            profundidad++
            if (profundidad > maxProfundidad) {
                throw ErrorLectura(CodigoError.LIMITE_EXCEDIDO, "El documento tiene un anidamiento excesivo")
            }
            if (ignorar > 0) {
                ignorar++
                return
            }
            when (XmlSeguro.local(localName, qName)) {
                "Fallback" -> ignorar = 1
                "sp" -> {
                    enForma = true
                    formaEsTitulo = false
                    parrafosTitulo.clear()
                }
                "ph" -> if (enForma && titulo == null) {
                    val t = XmlSeguro.atributo(a, "type")
                    if (t == "title" || t == "ctrTitle") formaEsTitulo = true
                }
                "pic" -> {
                    hayImagenes = true
                    if (presupuesto.gastar(1)) bloques.add(Imagen("imagen"))
                }
                "tbl" -> {
                    tablaProf++
                    if (tablaProf == 1) {
                        tablaReservada = presupuesto.gastar(1)
                        filas = ArrayList()
                        primeraEsEncabezado = false
                        hayTextoTabla = false
                    }
                }
                "tblPr" -> if (tablaProf == 1) {
                    val f = XmlSeguro.atributo(a, "firstRow")
                    primeraEsEncabezado = f == "1" || f == "true"
                }
                "tr" -> if (tablaProf == 1) fila = ArrayList()
                "tc" -> if (tablaProf == 1) celda = ArrayList()
                "p" -> if (parrafo == null) parrafo = StringBuilder()
                "t" -> if (parrafo != null) enT = true
                "br" -> parrafo?.append('\n')
            }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            if (enT && ignorar == 0) parrafo?.append(ch, start, length)
        }

        override fun endElement(uri: String?, localName: String?, qName: String?) {
            profundidad--
            if (ignorar > 0) {
                ignorar--
                return
            }
            when (XmlSeguro.local(localName, qName)) {
                "t" -> enT = false
                "p" -> finParrafo()
                "sp" -> {
                    if (enForma && formaEsTitulo && titulo == null) {
                        val t = parrafosTitulo.joinToString(" ").replace(Regex("\\s+"), " ").trim()
                        if (t.isNotEmpty()) titulo = t
                    }
                    enForma = false
                    formaEsTitulo = false
                }
                "tc" -> if (tablaProf == 1) {
                    val c = celda
                    celda = null
                    if (c != null) {
                        val texto = c.joinToString("\n")
                        if (texto.isNotBlank()) hayTextoTabla = true
                        if (presupuesto.gastar(1)) {
                            fila.add(Celda(if (texto.isEmpty()) emptyList() else listOf(Tramo(texto))))
                        }
                    }
                }
                "tr" -> if (tablaProf == 1) {
                    if (fila.isNotEmpty() && presupuesto.gastar(1)) filas.add(fila)
                    fila = ArrayList()
                }
                "tbl" -> {
                    if (tablaProf == 1 && filas.isNotEmpty() && hayTextoTabla && tablaReservada) {
                        bloques.add(Tabla(filas, primeraEsEncabezado))
                    }
                    if (tablaProf > 0) tablaProf--
                }
            }
        }

        private fun finParrafo() {
            val p = parrafo ?: return
            parrafo = null
            enT = false
            val texto = p.toString().replace("\r\n", "\n").replace('\r', '\n')
            if (tablaProf > 0) {
                celda?.let { if (texto.isNotBlank()) it.add(texto) }
            } else if (texto.isNotBlank()) {
                if (formaEsTitulo) {
                    parrafosTitulo.add(texto)
                } else if (presupuesto.gastar(1)) {
                    bloques.add(Parrafo(listOf(Tramo(texto))))
                }
            }
        }
    }

    private companion object {
        const val PRESENTACION = "ppt/presentation.xml"
        const val RELS = "ppt/_rels/presentation.xml.rels"
        const val DIAPOSITIVAS = "ppt/slides/"
    }
}
