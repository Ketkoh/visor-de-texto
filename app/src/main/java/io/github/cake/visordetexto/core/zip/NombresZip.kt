package io.github.cake.visordetexto.core.zip

import io.github.cake.visordetexto.core.documento.esArchivoDeCodigo

private val EXTENSIONES_BASE_ZIP = setOf(
    "txt", "md", "csv", "json", "xml", "html", "htm", "rtf", "docx", "odt", "xlsx", "ods", "pptx", "odp",
    "pdf", "zip",
)

/**
 * Último componente de [nombreEntrada] (sin carpetas, con "\" como "/"), con los caracteres ocultos como
 * `<U+XXXX>` y de 255 caracteres como máximo. Si queda vacío devuelve "archivo".
 */
fun nombreVisibleDe(nombreEntrada: String): String {
    val ultimo = nombreEntrada.replace('\\', '/').trimEnd('/').substringAfterLast('/')
    val visible = nombreVisibleZip(ultimo.ifEmpty { "archivo" })
    return if (visible.length > 255) visible.substring(0, 255) else visible
}

/**
 * ".ext" si la extensión de [nombre] (en minúsculas, solo a-z y 0-9) está en la lista permitida (texto, Office,
 * PDF, ZIP y archivos de código que el visor reconoce); si no, ".bin". Solo mira lo que sigue al último punto
 * del último componente, así que "a.t/xt" y los nombres con ".." no producen nada fuera de la lista.
 */
fun extensionPermitidaZip(nombre: String): String {
    val ultimo = nombre.replace('\\', '/').substringAfterLast('/')
    val punto = ultimo.lastIndexOf('.')
    if (punto < 0 || punto == ultimo.length - 1) return ".bin"
    val ext = ultimo.substring(punto + 1).lowercase()
    if (!ext.all { it in 'a'..'z' || it in '0'..'9' }) return ".bin"
    val permitida = ext in EXTENSIONES_BASE_ZIP || esArchivoDeCodigo("x.$ext", null)
    return if (permitida) ".$ext" else ".bin"
}
