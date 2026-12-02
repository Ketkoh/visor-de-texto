package io.github.cake.visordetexto.core.documento.lectores

import io.github.cake.visordetexto.core.documento.CodigoError
import java.io.ByteArrayInputStream
import java.io.IOException
import org.xml.sax.Attributes
import org.xml.sax.ContentHandler
import org.xml.sax.EntityResolver
import org.xml.sax.ErrorHandler
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.SAXParseException
import javax.xml.XMLConstants
import javax.xml.parsers.SAXParserFactory

/**
 * Lectura de XML con SAX como reducción de riesgo (XXE, entidades expandidas).
 *
 * Rechaza cualquier `<!DOCTYPE` y no resuelve entidades externas. Los features que el parser no
 * soporta se ignoran sin fallar, porque Android usa otro parser distinto al de la JVM.
 */
internal object XmlSeguro {
    private const val F_DISALLOW_DOCTYPE = "http://apache.org/xml/features/disallow-doctype-decl"
    private const val MAX_PROLOGO = 64 * 1024

    /** Solo para pruebas: `false` desactiva el feature del parser para probar el escaneo por sí solo. */
    @Volatile
    internal var usarFeatureDoctype = true

    private fun crearFabrica(): SAXParserFactory {
        val f = SAXParserFactory.newInstance()
        f.isNamespaceAware = true
        intentar { f.isValidating = false }
        if (usarFeatureDoctype) intentar { f.setFeature(F_DISALLOW_DOCTYPE, true) }
        intentar { f.setFeature("http://xml.org/sax/features/external-general-entities", false) }
        intentar { f.setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        intentar { f.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
        intentar { f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
        intentar { f.isXIncludeAware = false }
        return f
    }

    private inline fun intentar(accion: () -> Unit) {
        try {
            accion()
        } catch (_: Exception) {
            // Feature no soportado por este parser: se ignora.
        }
    }

    private val resolutorQueFalla = EntityResolver { _, _ ->
        throw SAXException("Entidades externas no permitidas")
    }

    private val manejadorErrores = object : ErrorHandler {
        override fun warning(e: SAXParseException) = Unit
        override fun error(e: SAXParseException) = throw e
        override fun fatalError(e: SAXParseException) = throw e
    }

    /**
     * Analiza [bytes] con [manejador]. Cualquier DOCTYPE, XML mal formado o error de E/S lanza
     * [ErrorLectura] con [CodigoError.DANADO].
     */
    fun analizar(bytes: ByteArray, manejador: ContentHandler) {
        if (tieneDoctype(bytes)) {
            throw ErrorLectura(CodigoError.DANADO, "El XML contiene DOCTYPE, que no se admite")
        }
        try {
            val lector = crearFabrica().newSAXParser().xmlReader
            if (usarFeatureDoctype) intentar { lector.setFeature(F_DISALLOW_DOCTYPE, true) }
            lector.entityResolver = resolutorQueFalla
            lector.errorHandler = manejadorErrores
            lector.contentHandler = manejador
            lector.parse(InputSource(ByteArrayInputStream(bytes)))
        } catch (e: SAXException) {
            throw ErrorLectura(CodigoError.DANADO, "XML inválido: ${e.message}")
        } catch (e: IOException) {
            throw ErrorLectura(CodigoError.DANADO, "XML ilegible: ${e.message}")
        } catch (e: javax.xml.parsers.ParserConfigurationException) {
            throw ErrorLectura(CodigoError.DANADO, "No se pudo configurar el lector XML")
        }
    }

    /**
     * Devuelve `true` (rechazar) si el prólogo (antes del elemento raíz) contiene `<!DOCTYPE` o si no
     * se cierra dentro de [MAX_PROLOGO] (PI o comentario sin terminar, demasiado relleno). Falla cerrado.
     * Se hace siempre, además del feature del parser, porque algunos parsers no lo soportan.
     */
    internal fun tieneDoctype(bytes: ByteArray): Boolean {
        val n = minOf(bytes.size, MAX_PROLOGO)
        val texto: String = when {
            // BOM UTF-8 (EF BB BF): se salta; el resto es ASCII compatible.
            n >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte() ->
                String(bytes, 3, n - 3, Charsets.UTF_8)
            n >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() ->
                String(bytes, 0, n, Charsets.UTF_16BE)
            n >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() ->
                String(bytes, 0, n, Charsets.UTF_16LE)
            // Sin BOM pero con "<\u0000" o "\u0000<": UTF-16 sin marca.
            n >= 2 && bytes[0] == 0.toByte() && bytes[1] == '<'.code.toByte() ->
                String(bytes, 0, n, Charsets.UTF_16BE)
            n >= 2 && bytes[0] == '<'.code.toByte() && bytes[1] == 0.toByte() ->
                String(bytes, 0, n, Charsets.UTF_16LE)
            else -> String(bytes, 0, n, Charsets.ISO_8859_1)
        }
        var i = 0
        while (i < texto.length) {
            val c = texto[i]
            if (c == '﻿' || c.isWhitespace()) {
                i++
            } else if (texto.startsWith("<?", i)) {
                val f = texto.indexOf("?>", i + 2)
                if (f < 0) return true // Falla cerrado: PI sin cerrar.
                i = f + 2
            } else if (texto.startsWith("<!--", i)) {
                val f = texto.indexOf("-->", i + 4)
                if (f < 0) return true // Falla cerrado: comentario sin cerrar.
                i = f + 3
            } else if (texto.startsWith("<!DOCTYPE", i, ignoreCase = true)) {
                return true
            } else {
                return false // Primer elemento: ya no puede haber DOCTYPE.
            }
        }
        // Se agotó el texto examinado sin llegar al elemento raíz: si había más bytes, falla cerrado.
        return bytes.size > MAX_PROLOGO
    }

    /** Nombre local de un elemento, aun si el parser no lo rellena. */
    fun local(localName: String?, qName: String?): String {
        if (!localName.isNullOrEmpty()) return localName
        val q = qName ?: return ""
        return q.substringAfter(':')
    }

    /** Valor del atributo con nombre local [nombre], o `null`. Ignora el prefijo. */
    fun atributo(a: Attributes, nombre: String): String? {
        for (i in 0 until a.length) {
            if (local(a.getLocalName(i), a.getQName(i)) == nombre) return a.getValue(i)
        }
        return null
    }

    /** Como [atributo] pero exige además el espacio de nombres [uri]. */
    fun atributoNs(a: Attributes, uri: String, nombre: String): String? {
        for (i in 0 until a.length) {
            if (local(a.getLocalName(i), a.getQName(i)) == nombre && a.getURI(i) == uri) return a.getValue(i)
        }
        return null
    }
}
