package io.github.cake.visordetexto.core.ortografia

/** Tope de errores que se conservan tras combinar los resultados de todos los trozos (K-25, RF-18). */
const val MAX_ERRORES: Int = 500

private const val MAX_SUGERENCIAS = 5

/** Fragmento de texto con su desplazamiento (en unidades UTF-16) dentro del texto completo. */
data class Trozo(val inicio: Int, val texto: String)

/**
 * Error ortográfico. [fin] es exclusivo. Los desplazamientos son relativos al trozo o al texto
 * completo según la función que lo entregue o lo reciba.
 */
data class ErrorOrtografico(
    val inicio: Int,
    val fin: Int,
    val palabra: String,
    val sugerencias: List<String>,
)

/** Resultado de aplicar una sugerencia: el texto nuevo y los errores restantes ya desplazados. */
data class Reemplazo(val texto: String, val errores: List<ErrorOrtografico>)

/**
 * Divide [texto] en trozos de a lo sumo [maxCaracteres] unidades UTF-16 para enviarlos al corrector.
 * Corta de preferencia en límites de oración (". ", "? ", "! ", salto de línea); si no hay, en un
 * espacio. Solo hace un corte duro si una palabra sola supera el máximo, y nunca parte un par
 * sustituto. Los trozos compuestos solo por espacios se omiten; los demás conservan su desplazamiento.
 */
fun trocear(texto: String, maxCaracteres: Int = 1000): List<Trozo> {
    val max = maxCaracteres.coerceAtLeast(2)
    val n = texto.length
    val resultado = mutableListOf<Trozo>()
    var pos = 0
    while (pos < n) {
        val fin = if (n - pos <= max) n else buscarCorte(texto, pos, pos + max)
        val parte = texto.substring(pos, fin)
        if (parte.isNotBlank()) resultado.add(Trozo(pos, parte))
        pos = fin
    }
    return resultado
}

/** Devuelve el fin exclusivo del trozo que empieza en [pos], con [limite] < texto.length. */
private fun buscarCorte(texto: String, pos: Int, limite: Int): Int {
    var espacio = -1
    var c = limite
    while (c > pos) {
        val previo = texto[c - 1]
        val esOracion = previo == '\n' ||
            (previo == ' ' && c - 2 >= pos && texto[c - 2].let { it == '.' || it == '?' || it == '!' })
        if (esOracion) return c
        if (espacio < 0 && Character.isWhitespace(previo)) espacio = c
        c--
    }
    // El corte exacto en el límite es válido si el siguiente carácter ya es un espacio.
    if (Character.isWhitespace(texto[limite])) return limite
    if (espacio > pos) return espacio
    // Corte duro: no partir un par sustituto.
    return if (Character.isLowSurrogate(texto[limite]) && Character.isHighSurrogate(texto[limite - 1]) && limite - 1 > pos) {
        limite - 1
    } else {
        limite
    }
}

/**
 * Indica si una palabra no debe revisarse: contiene dígitos, "@", "/", "_", "://" o "www.", mide un
 * carácter, es una sigla (2 a 6 letras, todas mayúsculas) o no tiene ninguna letra.
 */
fun debeIgnorarse(palabra: String): Boolean {
    if (palabra.length <= 1) return true
    if (palabra.any { it.isDigit() || it == '@' || it == '/' || it == '_' }) return true
    if (palabra.contains("://") || palabra.contains("www.", ignoreCase = true)) return true
    val letras = palabra.filter { it.isLetter() }
    if (letras.isEmpty()) return true
    if (letras.length in 2..6 && letras.all { it.isUpperCase() } && palabra.all { it.isLetter() }) return true
    return false
}

private fun normalizarSugerencias(palabra: String, sugerencias: List<String>): List<String> =
    sugerencias.filter { it.isNotBlank() && it != palabra }.distinct().take(MAX_SUGERENCIAS)

/**
 * Une los errores de cada trozo (con desplazamientos relativos al trozo) en una lista con
 * desplazamientos absolutos. Descarta los inválidos y los ignorables, ordena por inicio, quita los
 * solapados (gana el primero) y corta en [MAX_ERRORES]. Limpia las sugerencias (máx. 5, sin duplicados
 * ni la propia palabra).
 */
fun combinarErrores(porTrozo: List<Pair<Trozo, List<ErrorOrtografico>>>): List<ErrorOrtografico> {
    val absolutos = mutableListOf<ErrorOrtografico>()
    for ((trozo, errores) in porTrozo) {
        for (e in errores) {
            if (e.inicio < 0 || e.fin <= e.inicio || e.fin > trozo.texto.length) continue
            if (debeIgnorarse(e.palabra)) continue
            absolutos.add(
                ErrorOrtografico(
                    inicio = trozo.inicio + e.inicio,
                    fin = trozo.inicio + e.fin,
                    palabra = e.palabra,
                    sugerencias = normalizarSugerencias(e.palabra, e.sugerencias),
                ),
            )
        }
    }
    absolutos.sortWith(compareBy({ it.inicio }, { it.fin }))
    val salida = mutableListOf<ErrorOrtografico>()
    var ultimoFin = Int.MIN_VALUE
    for (e in absolutos) {
        if (e.inicio < ultimoFin) continue
        salida.add(e)
        ultimoFin = e.fin
        if (salida.size >= MAX_ERRORES) break
    }
    return salida
}

/**
 * Reemplaza el error [indice] por [sugerencia], lo quita de la lista y desplaza los errores
 * siguientes según la diferencia de largo. Devuelve null si el índice no existe o si el texto en
 * [inicio, fin) ya no coincide con la palabra (el usuario editó entre medias).
 */
fun aplicarSugerencia(
    texto: String,
    errores: List<ErrorOrtografico>,
    indice: Int,
    sugerencia: String,
): Reemplazo? {
    val e = errores.getOrNull(indice) ?: return null
    if (e.inicio < 0 || e.fin > texto.length || e.fin < e.inicio) return null
    if (texto.substring(e.inicio, e.fin) != e.palabra) return null
    val nuevo = texto.substring(0, e.inicio) + sugerencia + texto.substring(e.fin)
    val delta = sugerencia.length - (e.fin - e.inicio)
    val restantes = errores.filterIndexed { i, _ -> i != indice }.map {
        if (it.inicio >= e.fin) it.copy(inicio = it.inicio + delta, fin = it.fin + delta) else it
    }
    return Reemplazo(nuevo, restantes)
}

/** Quita de la lista el error en [indice]; devuelve null si el índice no es válido. */
fun ignorarError(errores: List<ErrorOrtografico>, indice: Int): List<ErrorOrtografico>? {
    if (indice !in errores.indices) return null
    return errores.filterIndexed { i, _ -> i != indice }
}

/** True si, con lo revisado hasta ahora, ya se alcanzó [MAX_ERRORES] y no vale la pena seguir. */
fun alcanzoTope(porTrozo: List<Pair<Trozo, List<ErrorOrtografico>>>): Boolean =
    combinarErrores(porTrozo).size >= MAX_ERRORES
