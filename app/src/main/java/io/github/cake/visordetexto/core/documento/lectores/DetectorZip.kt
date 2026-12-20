package io.github.cake.visordetexto.core.documento.lectores

import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.Limites
import java.io.InputStream
import java.util.concurrent.CancellationException

private const val MIME_ODS = "application/vnd.oasis.opendocument.spreadsheet"
private const val MIME_ODP = "application/vnd.oasis.opendocument.presentation"
private const val MIME_EPUB = "application/epub+zip"

/**
 * Afina el formato de un ZIP mirando sus entradas. No cierra [entrada].
 *
 * - `word/document.xml` da [FormatoDocumento.DOCX]; `xl/workbook.xml` da [FormatoDocumento.XLSX];
 *   `ppt/presentation.xml` da [FormatoDocumento.PPTX].
 * - La entrada `mimetype` de texto, hoja de cálculo o presentación OpenDocument da
 *   [FormatoDocumento.ODT], [FormatoDocumento.ODS] o [FormatoDocumento.ODP]; si contiene exactamente
 *   `application/epub+zip` da [FormatoDocumento.EPUB] (K-55).
 * - Un ZIP válido con al menos una entrada, recorrido entero sin ninguna de esas marcas, da
 *   [FormatoDocumento.ZIP].
 *
 * @return el formato, o `null` si el ZIP está dañado, no es un ZIP (o no tiene entradas) o supera
 * [limites].
 */
fun detectarFormatoZip(entrada: InputStream, limites: Limites): FormatoDocumento? =
    try {
        val zip = ZipSeguro(entrada, limites)
        var resultado: FormatoDocumento? = null
        var marcaDebilEpub = false
        while (resultado == null) {
            when (zip.siguiente() ?: break) {
                "META-INF/container.xml" -> marcaDebilEpub = true
                "word/document.xml" -> resultado = FormatoDocumento.DOCX
                "xl/workbook.xml" -> resultado = FormatoDocumento.XLSX
                "ppt/presentation.xml" -> resultado = FormatoDocumento.PPTX
                "mimetype" -> {
                    val mime = zip.leerPrefijo(MIME_ODP.length + 16).toString(Charsets.UTF_8).trim()
                    resultado = when (mime) {
                        MIME_ODT -> FormatoDocumento.ODT
                        MIME_ODS -> FormatoDocumento.ODS
                        MIME_ODP -> FormatoDocumento.ODP
                        MIME_EPUB -> FormatoDocumento.EPUB
                        else -> null
                    }
                }
            }
        }
        // Recorrido completo sin marcas: ZIP genérico, pero solo si hubo entradas (sin ellas no se
        // distingue un ZIP vacío de bytes que no son un ZIP).
        // K-55: container.xml es una marca débil de EPUB (sirve si el mimetype falta o no es la primera entrada).
        resultado ?: if (marcaDebilEpub) FormatoDocumento.EPUB else if (zip.cantidadEntradas > 0) FormatoDocumento.ZIP else null
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }