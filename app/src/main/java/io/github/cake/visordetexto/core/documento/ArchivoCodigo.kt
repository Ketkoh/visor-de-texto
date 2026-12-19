package io.github.cake.visordetexto.core.documento

/*
 * K-48: detección de archivos de código, para mostrar números de línea y fuente monoespaciada.
 */

private val EXTENSIONES_CODIGO: Set<String> = setOf(
    "py", "js", "mjs", "ts", "tsx", "jsx", "kt", "kts", "java", "c", "h", "cpp", "hpp", "cc", "cs",
    "go", "rs", "rb", "php", "swift", "sh", "bash", "bat", "cmd", "ps1", "sql", "css", "scss",
    "yaml", "yml", "toml", "ini", "gradle", "properties", "lua", "r", "m", "dart", "vue",
)

/**
 * `true` si el archivo es de código: JSON y XML por [formato], o un [nombre] con extensión de código
 * (sin importar mayúsculas). TXT, MD, HTML, CSV y los nombres sin extensión dan `false`.
 */
fun esArchivoDeCodigo(nombre: String?, formato: FormatoDocumento?): Boolean {
    if (formato == FormatoDocumento.JSON || formato == FormatoDocumento.XML) return true
    if (nombre == null) return false
    val archivo = nombre.substringAfterLast('/').substringAfterLast('\\')
    val punto = archivo.lastIndexOf('.')
    if (punto < 0) return false
    return archivo.substring(punto + 1).trim().lowercase() in EXTENSIONES_CODIGO
}

/** Cantidad de dígitos que ocupa el número de línea más grande, con un mínimo de 2. */
fun anchoNumeroLinea(totalLineas: Long): Int {
    var digitos = 1
    var n = if (totalLineas < 0) 0L else totalLineas
    while (n >= 10) {
        n /= 10
        digitos++
    }
    return maxOf(digitos, 2)
}
