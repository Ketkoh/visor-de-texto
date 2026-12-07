package io.github.cake.visordetexto.core.metadatos

import io.github.cake.visordetexto.core.documento.CodigoError
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.Limites
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.CancellationException

/**
 * Un dato descriptivo del documento (autor, empresa, fechas...), listo para mostrarse.
 *
 * @property clave identificador estable, por ejemplo "autor" o "ultimoModificadoPor".
 * @property etiqueta nombre en español para la interfaz.
 * @property valor texto del dato, recortado a 500 caracteres.
 * @property origen parte del archivo de donde sale ("docProps/core.xml", "meta.xml", "PDF /Info", "RTF \info").
 */
data class CampoMetadato(
    val clave: String,
    val etiqueta: String,
    val valor: String,
    val origen: String,
)

/**
 * Resultado de leer los metadatos de un documento.
 *
 * @property campos datos encontrados (los vacíos no se listan).
 * @property observaciones avisos en español sobre lo que no se muestra o no se quita.
 * @property sePuedeLimpiar `true` si [LimpiadorMetadatos] sabe escribir una copia sin metadatos de este formato.
 */
data class InformeMetadatos(
    val campos: List<CampoMetadato>,
    val observaciones: List<String>,
    val sePuedeLimpiar: Boolean,
)

/**
 * Lee los metadatos de DOCX, XLSX, PPTX, ODT, ODS, ODP, PDF y RTF.
 *
 * La lectura es una reducción de riesgo, no una garantía: no se descomprime nada de un PDF, y
 * las imágenes incrustadas, los comentarios y los cambios registrados no se revisan.
 *
 * En un PDF gana la última aparición de /Info (actualizaciones incrementales). Un archivo manipulado
 * podría mostrar datos falsos o distintos de los que ve otro lector.
 */
object LectorMetadatos {
    /**
     * Lee los metadatos de [entrada]. No cierra la entrada y no lanza excepciones por contenido malo.
     *
     * @return el informe, o `null` si el formato no se soporta o el archivo está dañado sin nada legible.
     */
    fun leer(formato: FormatoDocumento, entrada: InputStream, limites: Limites = Limites()): InformeMetadatos? =
        try {
            when (formato) {
                FormatoDocumento.DOCX, FormatoDocumento.XLSX, FormatoDocumento.PPTX ->
                    MetaZip.leer(entrada, limites, odf = false)
                FormatoDocumento.ODT, FormatoDocumento.ODS, FormatoDocumento.ODP ->
                    MetaZip.leer(entrada, limites, odf = true)
                FormatoDocumento.PDF -> MetaPdf.leer(entrada, limites)
                FormatoDocumento.RTF -> MetaRtf.leer(entrada, limites)
                else -> null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } catch (e: OutOfMemoryError) {
            null
        } catch (e: StackOverflowError) {
            null
        }
}

/** Resultado de escribir una copia sin metadatos. */
sealed interface ResultadoLimpieza {
    /**
     * La copia se escribió completa.
     *
     * @property camposQuitados cantidad de campos que [LectorMetadatos] habría listado en las partes reemplazadas.
     * @property observaciones lo que NO se quitó (comentarios, cambios, imágenes, miniatura).
     */
    data class Exito(val camposQuitados: Int, val observaciones: List<String>) : ResultadoLimpieza

    /**
     * No se pudo escribir la copia. Lo que haya quedado en la salida está incompleto y debe descartarse.
     *
     * @property codigo motivo del fallo.
     * @property detalle explicación breve.
     */
    data class Error(val codigo: CodigoError, val detalle: String) : ResultadoLimpieza
}

/**
 * Escribe una COPIA sin metadatos de DOCX, XLSX, PPTX, ODT, ODS y ODP. El original nunca se modifica.
 *
 * Es una reducción de riesgo, no una garantía: comentarios, cambios registrados, miniaturas e imágenes
 * no se tocan (se informan en las observaciones). PDF y RTF solo se pueden ver.
 */
object LimpiadorMetadatos {
    /**
     * Copia [entrada] a [salida] con las partes de metadatos vaciadas. No cierra ni la entrada ni la salida.
     *
     * Si devuelve [ResultadoLimpieza.Error], el contenido ya escrito en [salida] es parcial: hay que descartarlo.
     */
    fun limpiar(
        formato: FormatoDocumento,
        entrada: InputStream,
        salida: OutputStream,
        limites: Limites = Limites(),
    ): ResultadoLimpieza {
        val odf = when (formato) {
            FormatoDocumento.DOCX, FormatoDocumento.XLSX, FormatoDocumento.PPTX -> false
            FormatoDocumento.ODT, FormatoDocumento.ODS, FormatoDocumento.ODP -> true
            FormatoDocumento.PDF, FormatoDocumento.RTF ->
                return ResultadoLimpieza.Error(CodigoError.NO_SOPORTADO, "Solo se pueden ver los metadatos de este formato")
            else -> return ResultadoLimpieza.Error(CodigoError.NO_SOPORTADO, "Formato no soportado")
        }
        return try {
            MetaZip.limpiar(entrada, salida, limites, odf)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            MetaZip.traducir(e)
        }
    }
}
