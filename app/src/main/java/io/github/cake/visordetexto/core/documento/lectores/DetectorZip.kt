package io.github.cake.visordetexto.core.documento.lectores

import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.Limites
import java.io.InputStream
import java.util.concurrent.CancellationException

/**
 * Distingue un DOCX de un ODT mirando las entradas del ZIP. No cierra [entrada].
 *
 * @return [FormatoDocumento.DOCX] si existe `word/document.xml`; [FormatoDocumento.ODT] si la entrada
 * `mimetype` es la de texto OpenDocument; `null` en cualquier otro caso (incluido un ZIP dañado o
 * que supere [limites]).
 */
fun detectarFormatoZip(entrada: InputStream, limites: Limites): FormatoDocumento? =
    try {
        val zip = ZipSeguro(entrada, limites)
        var resultado: FormatoDocumento? = null
        while (resultado == null) {
            when (zip.siguiente() ?: break) {
                "word/document.xml" -> resultado = FormatoDocumento.DOCX
                "mimetype" -> {
                    val mime = zip.leerPrefijo(MIME_ODT.length + 16).toString(Charsets.UTF_8).trim()
                    if (mime == MIME_ODT) resultado = FormatoDocumento.ODT
                }
            }
        }
        resultado
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }
