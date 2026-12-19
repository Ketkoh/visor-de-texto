package io.github.cake.visordetexto.core.recientes

/*
 * K-48: lista de archivos recientes. Lógica pura (sin Android ni org.json): la persistencia y los
 * permisos del uri viven en android/Recientes.kt.
 */

/** Máximo de archivos recientes que se conservan. */
const val MAX_RECIENTES: Int = 10

/**
 * Archivo abierto recientemente.
 *
 * @property uri uri del documento, como texto.
 * @property nombre nombre para mostrar, o `null` si no se conoce.
 * @property formato nombre del formato detectado (por ejemplo "DOCX"), o `null`.
 * @property abiertoEnMs momento de la última apertura, en milisegundos.
 * @property posicion línea en el visor de texto, o índice de fila en la vista de bloques; la interfaz decide.
 */
data class Reciente(
    val uri: String,
    val nombre: String?,
    val formato: String?,
    val abiertoEnMs: Long,
    val posicion: Long = 0L,
)

/** Resultado de [agregar]: la lista nueva y los que quedaron fuera por el tope (para liberar sus permisos). */
data class ResultadoAgregar(val lista: List<Reciente>, val expulsados: List<Reciente>)

/**
 * Pone [nuevo] primero y quita el duplicado con el mismo uri. Si `nuevo.posicion == 0` conserva la
 * posición del duplicado. Corta en [MAX_RECIENTES]; los que sobran se devuelven en `expulsados`.
 */
fun agregar(lista: List<Reciente>, nuevo: Reciente): ResultadoAgregar {
    val anterior = lista.firstOrNull { it.uri == nuevo.uri }
    val posicion = if (nuevo.posicion == 0L && anterior != null) anterior.posicion else nuevo.posicion
    val primero = nuevo.copy(posicion = posicion.coerceAtLeast(0L))
    val completa = listOf(primero) + lista.filter { it.uri != nuevo.uri }
    return ResultadoAgregar(completa.take(MAX_RECIENTES), completa.drop(MAX_RECIENTES))
}

/** Quita la entrada con ese [uri]; si no existe, devuelve la misma lista. */
fun quitar(lista: List<Reciente>, uri: String): List<Reciente> = lista.filter { it.uri != uri }

/** Cambia la posición de la entrada con ese [uri]. No cambia el orden; si no existe, no hace nada. */
fun actualizarPosicion(lista: List<Reciente>, uri: String, posicion: Long): List<Reciente> =
    lista.map { if (it.uri == uri) it.copy(posicion = posicion.coerceAtLeast(0L)) else it }

private const val NULO = "\\0"

private fun escapar(texto: String): String {
    val sb = StringBuilder(texto.length + 8)
    for (c in texto) {
        when (c) {
            '\\' -> sb.append("\\\\")
            '\t' -> sb.append("\\t")
            '\n' -> sb.append("\\n")
            '\r' -> sb.append("\\r")
            else -> sb.append(c)
        }
    }
    return sb.toString()
}

private fun campo(texto: String?): String = if (texto == null) NULO else escapar(texto)

/** Deshace [escapar]. Devuelve `null` si hay una secuencia de escape inválida. */
private fun desescapar(texto: String): String? {
    val sb = StringBuilder(texto.length)
    var i = 0
    while (i < texto.length) {
        val c = texto[i]
        if (c != '\\') {
            sb.append(c)
            i++
            continue
        }
        if (i + 1 >= texto.length) return null
        when (texto[i + 1]) {
            '\\' -> sb.append('\\')
            't' -> sb.append('\t')
            'n' -> sb.append('\n')
            'r' -> sb.append('\r')
            else -> return null
        }
        i += 2
    }
    return sb.toString()
}

private fun campoOpcional(texto: String): Pair<Boolean, String?> =
    if (texto == NULO) true to null else desescapar(texto)?.let { true to it } ?: (false to null)

/**
 * Serializa la lista: una línea por entrada, campos separados por tabulación (uri, nombre, formato,
 * abiertoEnMs, posicion). Escapa `\`, tabulación y saltos de línea; un valor nulo se escribe `\0`.
 * Solo escribe las primeras [MAX_RECIENTES] entradas.
 */
fun serializar(lista: List<Reciente>): String =
    lista.take(MAX_RECIENTES).joinToString("\n") { r ->
        listOf(campo(r.uri), campo(r.nombre), campo(r.formato), r.abiertoEnMs.toString(), r.posicion.toString())
            .joinToString("\t")
    }

/**
 * Lee lo escrito por [serializar]. Una línea corrupta se descarta sin lanzar error; un texto nulo o
 * vacío da una lista vacía. Descarta uris repetidos (queda el primero) y respeta [MAX_RECIENTES].
 */
fun deserializar(texto: String?): List<Reciente> {
    if (texto.isNullOrEmpty()) return emptyList()
    val resultado = ArrayList<Reciente>()
    val vistos = HashSet<String>()
    for (linea in texto.split('\n')) {
        if (resultado.size >= MAX_RECIENTES) break
        if (linea.isEmpty()) continue
        val reciente = leerLinea(linea) ?: continue
        if (vistos.add(reciente.uri)) resultado.add(reciente)
    }
    return resultado
}

private fun leerLinea(linea: String): Reciente? {
    val partes = linea.split('\t')
    if (partes.size != 5) return null
    val uri = desescapar(partes[0]) ?: return null
    if (uri.isEmpty()) return null
    val (okNombre, nombre) = campoOpcional(partes[1])
    val (okFormato, formato) = campoOpcional(partes[2])
    if (!okNombre || !okFormato) return null
    val abierto = partes[3].toLongOrNull() ?: return null
    val posicion = partes[4].toLongOrNull() ?: return null
    return Reciente(uri, nombre, formato, abierto, posicion.coerceAtLeast(0L))
}
