package io.github.cake.visordetexto.core.documento

import java.io.InputStream
import java.io.OutputStream

/**
 * Límites de lectura. Son una medida de reducción de riesgo frente a archivos maliciosos
 * (por ejemplo, bombas de compresión ZIP), no una garantía.
 *
 * @property maxBytesEntrada tamaño máximo del archivo de entrada.
 * @property maxBytesDescomprimidos total máximo descomprimido (ZIP: DOCX y ODT).
 * @property maxEntradasZip cantidad máxima de entradas en un ZIP.
 * @property maxRazonCompresion razón máxima descomprimido/comprimido por entrada.
 * @property maxBloques cantidad máxima de bloques; al superarla el documento se corta.
 * @property maxProfundidad anidamiento máximo de listas, grupos RTF y etiquetas.
 */
data class Limites(
    val maxBytesEntrada: Long = 50L * 1024 * 1024,
    val maxBytesDescomprimidos: Long = 200L * 1024 * 1024,
    val maxEntradasZip: Int = 10_000,
    val maxRazonCompresion: Int = 100,
    val maxBloques: Int = 200_000,
    val maxProfundidad: Int = 64,
    // K-54: topes de las imágenes incrustadas (una que los supera se descarta sin abortar la lectura).
    val maxBytesImagen: Long = 8L * 1024 * 1024,
    val maxBytesImagenesTotal: Long = 24L * 1024 * 1024,
    val maxImagenes: Int = 200,
)

/** Motivo por el que un lector no pudo producir un documento. */
enum class CodigoError {
    /** El archivo está dañado o no cumple el formato. */
    DANADO,

    /** El archivo está cifrado o protegido con contraseña. */
    CIFRADO,

    /** Se superó un límite de [Limites] que impide seguir. */
    LIMITE_EXCEDIDO,

    /** El archivo usa algo que no se soporta. */
    NO_SOPORTADO,
}

/** Resultado de leer un documento. Los lectores no lanzan excepciones por contenido malo (R2). */
sealed interface ResultadoLectura {
    /** Lectura correcta (posiblemente parcial, con avisos). */
    data class Exito(val documento: Documento) : ResultadoLectura

    /**
     * Lectura fallida.
     *
     * @property codigo motivo del fallo.
     * @property detalle explicación breve.
     */
    data class Error(val codigo: CodigoError, val detalle: String) : ResultadoLectura
}

/** Lector que convierte un archivo en un [Documento]. */
interface LectorDocumento {
    /** Formatos que este lector sabe leer. */
    val formatos: Set<FormatoDocumento>

    /** Lee [entrada] respetando [limites]. No cierra la entrada. */
    fun leer(entrada: InputStream, limites: Limites = Limites()): ResultadoLectura
}

/** Escritor que serializa un [Documento] a un formato. */
interface EscritorDocumento {
    /** Formato que produce este escritor. */
    val formato: FormatoDocumento

    /** Escribe [documento] en [salida]. No cierra la salida. */
    fun escribir(documento: Documento, salida: OutputStream)
}
