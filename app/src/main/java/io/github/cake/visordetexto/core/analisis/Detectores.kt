package io.github.cake.visordetexto.core.analisis

import io.github.cake.visordetexto.core.documento.Documento
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.Limites
import java.io.InputStream

/**
 * Revisa el [Documento] ya leído (texto de los tramos, enlaces). Nunca lanza excepciones por
 * contenido malo: devuelve lo que encontró. Agrupa por `codigo` y `ubicacion` (máximo 50 hallazgos).
 */
interface DetectorDocumento {
    /** Nombre legible, para el hallazgo de análisis incompleto. */
    val nombre: String

    fun detectar(documento: Documento): List<Hallazgo>
}

/**
 * Revisa los bytes del archivo original (para lo que los lectores descartan: macros, scripts, texto
 * oculto). Debe ser lineal en el tamaño y respetar [Limites]. Con un archivo dañado devuelve una lista
 * vacía o lo que alcanzó a encontrar.
 */
interface DetectorArchivo {
    val nombre: String

    /** Solo se llama con estos formatos. */
    val formatos: Set<FormatoDocumento>

    /** Revisa [entrada]. No la cierra: la cierra el motor. */
    fun detectar(entrada: InputStream, limites: Limites): List<Hallazgo>
}
