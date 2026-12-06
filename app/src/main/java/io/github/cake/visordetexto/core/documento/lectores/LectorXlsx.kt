package io.github.cake.visordetexto.core.documento.lectores

import io.github.cake.visordetexto.core.documento.Aviso
import io.github.cake.visordetexto.core.documento.Bloque
import io.github.cake.visordetexto.core.documento.Celda
import io.github.cake.visordetexto.core.documento.CodigoAviso
import io.github.cake.visordetexto.core.documento.CodigoError
import io.github.cake.visordetexto.core.documento.Documento
import io.github.cake.visordetexto.core.documento.Encabezado
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.LectorDocumento
import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.documento.Metadatos
import io.github.cake.visordetexto.core.documento.ResultadoLectura
import io.github.cake.visordetexto.core.documento.Tramo
import java.io.InputStream
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler

/**
 * Lector de XLSX (Excel) a bloques. Usa solo el JDK (ZIP y SAX).
 *
 * Cada hoja da un [Encabezado] de nivel 2 y una tabla. Las fechas y los formatos de número salen
 * sin formato (número serial). No cierra la entrada y no lanza excepciones por contenido malo.
 */
class LectorXlsx : LectorDocumento {
    override val formatos: Set<FormatoDocumento> = setOf(FormatoDocumento.XLSX)

    override fun leer(entrada: InputStream, limites: Limites): ResultadoLectura =
        protegido { leerInterno(entrada, limites) }

    private fun leerInterno(entrada: InputStream, limites: Limites): ResultadoLectura {
        val zip = oficinaLeerZip(entrada, limites) {
            it == LIBRO || it == RELS || it == COMPARTIDAS ||
                (it.startsWith(HOJAS) && it.endsWith(".xml") && it.indexOf('/', HOJAS.length) < 0)
        }
        oficinaRechazarCifradoOoxml(zip)
        val libro = zip.contenidos[LIBRO]
            ?: return ResultadoLectura.Error(CodigoError.DANADO, "Falta xl/workbook.xml")

        val hojas = ArrayList<Pair<String, String?>>()
        XmlSeguro.analizar(
            libro,
            object : DefaultHandler() {
                override fun startElement(uri: String?, localName: String?, qName: String?, a: Attributes) {
                    if (XmlSeguro.local(localName, qName) == "sheet") {
                        hojas.add(Pair(XmlSeguro.atributo(a, "name").orEmpty(), oficinaIdRelacion(a)))
                    }
                }
            },
        )
        val relaciones = zip.contenidos[RELS]?.let { oficinaLeerRelaciones(it) } ?: emptyMap()
        val compartidas = ArrayList<String>()
        zip.contenidos[COMPARTIDAS]?.let { XmlSeguro.analizar(it, ManejadorCompartidas(compartidas)) }

        val presupuesto = OficinaPresupuesto(limites.maxBloques)
        val bloques = ArrayList<Bloque>()
        for ((i, h) in hojas.withIndex()) {
            val destino = h.second?.let { relaciones[it] }
            val ruta = if (destino != null) oficinaResolverRuta("xl/", destino) else "${HOJAS}sheet${i + 1}.xml"
            val bytes = zip.contenidos[ruta] ?: continue
            if (!presupuesto.gastar(2)) break // encabezado y tabla (reservados)
            val nombre = h.first.ifBlank { "Hoja ${i + 1}" }
            bloques.add(Encabezado(2, listOf(Tramo(nombre))))
            val m = ManejadorHoja(presupuesto, compartidas, limites.maxProfundidad)
            XmlSeguro.analizar(bytes, m)
            val tabla = m.hoja.construir()
            if (tabla != null) bloques.add(tabla)
            if (presupuesto.truncado) break
        }

        val avisos = ArrayList<Aviso>()
        avisos.addAll(oficinaAvisosComunes(presupuesto))
        avisos.add(Aviso(CodigoAviso.ESTILO_SIMPLIFICADO, "Las fechas y formatos de número se muestran sin formato"))
        if (presupuesto.truncado) {
            avisos.add(Aviso(CodigoAviso.LIMITE_ALCANZADO, "El documento se cortó al alcanzar el máximo de bloques"))
        }
        return ResultadoLectura.Exito(Documento(Metadatos(FormatoDocumento.XLSX), bloques, avisos))
    }

    /** Cadenas compartidas: une los `t` de cada `si`, sin el texto fonético (`rPh`). */
    private class ManejadorCompartidas(private val salida: MutableList<String>) : DefaultHandler() {
        private var enSi = false
        private var enT = false
        private var fonetico = 0
        private val texto = StringBuilder()

        override fun startElement(uri: String?, localName: String?, qName: String?, a: Attributes) {
            when (XmlSeguro.local(localName, qName)) {
                "si" -> {
                    enSi = true
                    texto.setLength(0)
                }
                "rPh" -> fonetico++
                "t" -> if (enSi && fonetico == 0) enT = true
            }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            if (enT) texto.append(ch, start, length)
        }

        override fun endElement(uri: String?, localName: String?, qName: String?) {
            when (XmlSeguro.local(localName, qName)) {
                "t" -> enT = false
                "rPh" -> if (fonetico > 0) fonetico--
                "si" -> {
                    enSi = false
                    if (salida.size >= MAX_COMPARTIDAS) {
                        throw ErrorLectura(CodigoError.LIMITE_EXCEDIDO, "Demasiadas cadenas compartidas")
                    }
                    salida.add(texto.toString())
                }
            }
        }
    }

    /** Convierte una hoja (`sheetN.xml`) en filas dispersas. */
    private class ManejadorHoja(
        private val presupuesto: OficinaPresupuesto,
        private val compartidas: List<String>,
        private val maxProfundidad: Int,
    ) : DefaultHandler() {
        val hoja = OficinaConstructorHoja(presupuesto)
        private var profundidad = 0
        private var ultimaFila = 0L
        private var fila: OficinaFilaDispersa? = null
        private var siguienteColumna = 0L

        // Celda actual.
        private var enCelda = false
        private var columna = 0L
        private var tipo: String? = null
        private val valor = StringBuilder()
        private val enLinea = StringBuilder()
        private var enV = false
        private var enIs = false
        private var enT = false
        private var fonetico = 0
        private var tuvoValor = false

        override fun startElement(uri: String?, localName: String?, qName: String?, a: Attributes) {
            profundidad++
            if (profundidad > maxProfundidad) {
                throw ErrorLectura(CodigoError.LIMITE_EXCEDIDO, "El documento tiene un anidamiento excesivo")
            }
            when (XmlSeguro.local(localName, qName)) {
                "row" -> {
                    val r = XmlSeguro.atributo(a, "r")?.trim()?.toLongOrNull() ?: (ultimaFila + 1)
                    if (r > ultimaFila + 1) hoja.vacias(r - ultimaFila - 1)
                    if (r > ultimaFila) ultimaFila = r
                    fila = OficinaFilaDispersa()
                    siguienteColumna = 0
                }
                "c" -> if (fila != null) {
                    enCelda = true
                    columna = XmlSeguro.atributo(a, "r")?.let { columnaDeReferencia(it) } ?: siguienteColumna
                    siguienteColumna = columna + 1
                    tipo = XmlSeguro.atributo(a, "t")
                    valor.setLength(0)
                    enLinea.setLength(0)
                    tuvoValor = false
                }
                "v" -> if (enCelda) {
                    enV = true
                    tuvoValor = true
                }
                "is" -> if (enCelda) enIs = true
                "rPh" -> fonetico++
                "t" -> if (enIs && fonetico == 0) enT = true
            }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            if (enV) valor.append(ch, start, length)
            if (enT) enLinea.append(ch, start, length)
        }

        override fun endElement(uri: String?, localName: String?, qName: String?) {
            profundidad--
            when (XmlSeguro.local(localName, qName)) {
                "v" -> enV = false
                "t" -> enT = false
                "is" -> enIs = false
                "rPh" -> if (fonetico > 0) fonetico--
                "c" -> if (enCelda) {
                    enCelda = false
                    val texto = textoDeCelda()
                    val f = fila
                    if (f != null && texto.isNotBlank() && columna < oficinaMaxColumnas) {
                        f.agregar(columna, Celda(listOf(Tramo(texto))), 1, presupuesto)
                    }
                }
                "row" -> {
                    val f = fila
                    fila = null
                    if (f != null) hoja.agregar(f, 1)
                }
            }
        }

        private fun textoDeCelda(): String = when (tipo) {
            "s" -> valor.toString().trim().toIntOrNull()?.let { compartidas.getOrNull(it) }.orEmpty()
            "inlineStr" -> enLinea.toString()
            "b" -> if (!tuvoValor) "" else if (valor.toString().trim() == "1") "VERDADERO" else "FALSO"
            else -> valor.toString()
        }

        /** Columna (desde 0) de una referencia como "C5"; `null` si no tiene letras válidas. */
        private fun columnaDeReferencia(ref: String): Long? {
            var n = 0L
            var letras = 0
            for (ch in ref) {
                val c = ch.uppercaseChar()
                if (c !in 'A'..'Z') break
                n = n * 26 + (c - 'A' + 1)
                letras++
                if (letras > 7) return null
            }
            return if (letras == 0) null else n - 1
        }
    }

    private companion object {
        const val LIBRO = "xl/workbook.xml"
        const val RELS = "xl/_rels/workbook.xml.rels"
        const val COMPARTIDAS = "xl/sharedStrings.xml"
        const val HOJAS = "xl/worksheets/"
        const val MAX_COMPARTIDAS = 1_000_000
    }
}
