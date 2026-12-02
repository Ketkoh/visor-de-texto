package io.github.cake.visordetexto.core.documento

private val FIRMA_PDF = "%PDF-".toByteArray(Charsets.ISO_8859_1)
private val FIRMA_RTF = "{\\rtf".toByteArray(Charsets.ISO_8859_1)
private val FIRMA_ZIP = byteArrayOf(0x50, 0x4B, 0x03, 0x04)
private val BOM_UTF8 = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
private val BOM_UTF16_LE = byteArrayOf(0xFF.toByte(), 0xFE.toByte())
private val BOM_UTF16_BE = byteArrayOf(0xFE.toByte(), 0xFF.toByte())

private val MIME_A_FORMATO = mapOf(
    "text/plain" to FormatoDocumento.TXT,
    "text/markdown" to FormatoDocumento.MD,
    "text/x-markdown" to FormatoDocumento.MD,
    "text/html" to FormatoDocumento.HTML,
    "application/xhtml+xml" to FormatoDocumento.HTML,
    "text/csv" to FormatoDocumento.CSV,
    "application/json" to FormatoDocumento.JSON,
    "application/rtf" to FormatoDocumento.RTF,
    "text/rtf" to FormatoDocumento.RTF,
    "application/pdf" to FormatoDocumento.PDF,
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document" to FormatoDocumento.DOCX,
    "application/vnd.oasis.opendocument.text" to FormatoDocumento.ODT,
)

private val EXTENSION_A_FORMATO = mapOf(
    "txt" to FormatoDocumento.TXT,
    "md" to FormatoDocumento.MD,
    "markdown" to FormatoDocumento.MD,
    "html" to FormatoDocumento.HTML,
    "htm" to FormatoDocumento.HTML,
    "xhtml" to FormatoDocumento.HTML,
    "csv" to FormatoDocumento.CSV,
    "json" to FormatoDocumento.JSON,
    "rtf" to FormatoDocumento.RTF,
    "docx" to FormatoDocumento.DOCX,
    "odt" to FormatoDocumento.ODT,
    "pdf" to FormatoDocumento.PDF,
)

private fun ByteArray.empiezaCon(prefijo: ByteArray): Boolean {
    if (size < prefijo.size) return false
    for (i in prefijo.indices) if (this[i] != prefijo[i]) return false
    return true
}

private val MIME_GENERICOS = setOf("text/plain", "application/octet-stream")

private fun mimeLimpio(mime: String?): String? = mime?.substringBefore(';')?.trim()?.lowercase()

/** MIME específico: reconocido y distinto de los genéricos (`text/plain`, `application/octet-stream`). */
private fun formatoPorMimeEspecifico(mime: String?): FormatoDocumento? {
    val limpio = mimeLimpio(mime) ?: return null
    if (limpio in MIME_GENERICOS) return null
    return MIME_A_FORMATO[limpio]
}
private fun formatoPorExtension(nombre: String?): FormatoDocumento? {
    if (nombre == null) return null
    val archivo = nombre.substringAfterLast('/').substringAfterLast('\\')
    if (!archivo.contains('.')) return null
    return EXTENSION_A_FORMATO[archivo.substringAfterLast('.').trim().lowercase()]
}

/**
 * Detecta el formato de un archivo (regla R5).
 *
 * Orden: (1) firma de bytes (`%PDF-`, `{\rtf`, `PK\u0003\u0004` y BOM); (2) MIME específico;
 * (3) extensión de [nombre]; (4) MIME genérico: `text/plain` da TXT, y `application/octet-stream`
 * o `null` dan TXT solo si hay BOM. Una firma PDF o RTF gana siempre. Para un ZIP solo se aceptan
 * DOCX u ODT, que deciden el MIME específico o la extensión (distinguirlos dentro del ZIP es
 * trabajo de K-14). Con BOM el contenido es texto, así que ni el MIME ni la extensión pueden
 * indicar un formato binario.
 *
 * @param nombre nombre del archivo, o `null` si no se conoce.
 * @param mime tipo MIME, o `null` si no se conoce.
 * @param cabecera primeros bytes del archivo (puede estar vacía).
 * @return el formato detectado, o `null` si no se puede determinar.
 */
fun detectarFormato(nombre: String?, mime: String?, cabecera: ByteArray): FormatoDocumento? {
    if (cabecera.empiezaCon(FIRMA_PDF)) return FormatoDocumento.PDF
    if (cabecera.empiezaCon(FIRMA_RTF)) return FormatoDocumento.RTF

    val porMime = formatoPorMimeEspecifico(mime)
    val porExtension = formatoPorExtension(nombre)

    if (cabecera.empiezaCon(FIRMA_ZIP)) {
        val zip = setOf(FormatoDocumento.DOCX, FormatoDocumento.ODT)
        return when {
            porMime in zip -> porMime
            porExtension in zip -> porExtension
            else -> null
        }
    }

    val binarios = setOf(
        FormatoDocumento.PDF, FormatoDocumento.RTF, FormatoDocumento.DOCX, FormatoDocumento.ODT,
    )
    val hayBom = cabecera.empiezaCon(BOM_UTF8) ||
        cabecera.empiezaCon(BOM_UTF16_LE) ||
        cabecera.empiezaCon(BOM_UTF16_BE)
    val especifico = listOf(porMime, porExtension)
        .firstOrNull { it != null && !(hayBom && it in binarios) }
    if (especifico != null) return especifico
    if (hayBom || mimeLimpio(mime) == "text/plain") return FormatoDocumento.TXT
    return null
}