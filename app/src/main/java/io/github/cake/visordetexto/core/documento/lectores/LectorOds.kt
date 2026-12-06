package io.github.cake.visordetexto.core.documento.lectores

import io.github.cake.visordetexto.core.documento.Aviso
import io.github.cake.visordetexto.core.documento.Bloque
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
 * Lector de ODS (hoja de cálculo OpenDocument) a bloques. Usa solo el JDK.
 *
 * Cada hoja da un [Encabezado] de nivel 2 y una tabla con el texto mostrado en cada celda.
 * Las filas y columnas vacías repetidas no crean objetos. No cierra la entrada.
 */
class LectorOds : LectorDocumento {
    override val formatos: Set<FormatoDocumento> = setOf(FormatoDocumento.ODS)

    override fun leer(entrada: InputStream, limites: Limites): ResultadoLectura =
        protegido { leerInterno(entrada, limites) }

    private fun leerInterno(entrada: InputStream, limites: Limites): ResultadoLectura {
        val zip = oficinaLeerZip(entrada, limites) { it == "mimetype" || it == "META-INF/manifest.xml" || it == "content.xml" }
        val mime = zip.contenidos["mimetype"]?.toString(Charsets.UTF_8)?.trim()
        if (mime != null && mime != MIME) {
            return ResultadoLectura.Error(CodigoError.NO_SOPORTADO, "El archivo no es una hoja de cálculo ODS")
        }
        oficinaRechazarCifradoOdf(zip)
        val contenido = zip.contenidos["content.xml"]
            ?: return ResultadoLectura.Error(CodigoError.DANADO, "Falta content.xml")

        val presupuesto = OficinaPresupuesto(limites.maxBloques)
        val m = Manejador(presupuesto, limites)
        XmlSeguro.analizar(contenido, m)

        val avisos = ArrayList<Aviso>()
        avisos.addAll(oficinaAvisosComunes(presupuesto))
        if (presupuesto.truncado) {
            avisos.add(Aviso(CodigoAviso.LIMITE_ALCANZADO, "El documento se cortó al alcanzar el máximo de bloques"))
        }
        return ResultadoLectura.Exito(Documento(Metadatos(FormatoDocumento.ODS), m.bloques, avisos))
    }

    private class Manejador(private val presupuesto: OficinaPresupuesto, private val limites: Limites) : DefaultHandler() {
        val bloques = ArrayList<Bloque>()
        private val tabla = OficinaTablaOdf(presupuesto)
        private var profundidad = 0
        private var ignorar = 0
        private var reservada = false
        private var parrafo: StringBuilder? = null
        private var profundidadParrafo = 0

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
                "annotation", "note" -> ignorar = 1
                "table" -> {
                    if (!tabla.activa) {
                        reservada = presupuesto.gastar(2) // encabezado y tabla
                    }
                    if (!tabla.activa && reservada) {
                        val nombre = XmlSeguro.atributo(a, "name")?.ifBlank { null } ?: "Hoja"
                        bloques.add(Encabezado(2, listOf(Tramo(nombre))))
                    }
                    tabla.inicioTabla()
                }
                "table-row" -> tabla.inicioFila(a)
                "table-cell", "covered-table-cell" -> tabla.inicioCelda(a)
                "p", "h" -> if (tabla.enCelda && parrafo == null) {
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
                "p", "h" -> {
                    val p = parrafo
                    if (p != null && profundidad == profundidadParrafo) {
                        tabla.parrafo(p.toString().replace("\r\n", "\n"))
                        parrafo = null
                    }
                }
                "table-cell", "covered-table-cell" -> tabla.finCelda()
                "table-row" -> tabla.finFila()
                "table" -> {
                    val t = tabla.finTabla()
                    if (t != null && reservada && !tabla.activa) bloques.add(t)
                }
            }
            profundidad--
        }
    }

    private companion object {
        const val MIME = "application/vnd.oasis.opendocument.spreadsheet"
    }
}
