package io.github.cake.visordetexto.core.reparacion

import io.github.cake.visordetexto.core.documento.Bloque
import io.github.cake.visordetexto.core.documento.BloqueCodigo
import io.github.cake.visordetexto.core.documento.Celda
import io.github.cake.visordetexto.core.documento.Documento
import io.github.cake.visordetexto.core.documento.ElementoLista
import io.github.cake.visordetexto.core.documento.Encabezado
import io.github.cake.visordetexto.core.documento.Imagen
import io.github.cake.visordetexto.core.documento.Lista
import io.github.cake.visordetexto.core.documento.Metadatos
import io.github.cake.visordetexto.core.documento.Parrafo
import io.github.cake.visordetexto.core.documento.Separador
import io.github.cake.visordetexto.core.documento.Tabla
import io.github.cake.visordetexto.core.documento.Tramo
import java.io.Reader
import java.io.Writer
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

/**
 * Resultado de reparar un texto.
 *
 * @property texto texto resultante (una copia; el original no se modifica).
 * @property reparaciones cantidad de rachas corregidas.
 */
data class ResultadoReparacion(val texto: String, val reparaciones: Int)

/** Tamaño habitual de trozo (en caracteres) al reparar un flujo. */
private const val K16_TROZO = 64 * 1024

/** Si en este tamaño (en caracteres) no aparece ningún ASCII, se corta igual. */
private const val K16_LIMITE_SIN_ASCII = 1 shl 20

private const val K16_MAX_PASADAS = 2

/** Los 27 caracteres especiales de 0x80-0x9F de Windows-1252, en orden de byte. */
private const val K16_ESPECIALES =
    "€‚ƒ„…†‡ˆ‰Š‹ŒŽ" +
        "‘’“”•–—˜™š›œžŸ"

private val K16_BYTES_ESPECIALES: IntArray = intArrayOf(
    0x80, 0x82, 0x83, 0x84, 0x85, 0x86, 0x87, 0x88, 0x89, 0x8A, 0x8B, 0x8C, 0x8E,
    0x91, 0x92, 0x93, 0x94, 0x95, 0x96, 0x97, 0x98, 0x99, 0x9A, 0x9B, 0x9C, 0x9E, 0x9F,
)

/** Carácter (por código) a byte de Windows-1252; -1 si el carácter no cabe en un byte. */
private val K16_TABLA: IntArray = IntArray(0x2123) { -1 }.also { t ->
    for (c in 0x80..0xFF) t[c] = c
    for (i in K16_ESPECIALES.indices) t[K16_ESPECIALES[i].code] = K16_BYTES_ESPECIALES[i]
}

private fun k16Byte(c: Char): Int {
    val v = c.code
    return if (v < K16_TABLA.size) K16_TABLA[v] else -1
}

/** Acumula el total de rachas sospechosas y el primer ejemplo. */
internal class K16Resumen {
    var total = 0
    var original: String? = null
    var reparado: String? = null
}

/** Decodifica la racha [ini, fin) como UTF-8 estricto; null si no es UTF-8 válido. */
private fun k16Decodificar(s: String, ini: Int, fin: Int): String? {
    if (fin - ini < 2) return null
    val primero = k16Byte(s[ini])
    if (primero < 0xC2 || primero > 0xF4) return null
    val bytes = ByteArray(fin - ini)
    for (i in bytes.indices) bytes[i] = k16Byte(s[ini + i]).toByte()
    val dec = try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    } catch (e: CharacterCodingException) {
        return null
    }
    return if (k16Plausible(dec)) dec else null
}

/** Bloques de Unicode donde cae el resultado de un mojibake real. */
private fun k16BloquePlausible(cp: Int): Boolean =
    cp in 0x80..0x24F || cp in 0x370..0x4FF || cp in 0x590..0x6FF ||
        cp in 0x2000..0x206F || cp in 0x20A0..0x20CF || cp in 0x2100..0x214F ||
        cp in 0x3000..0x9FFF || cp in 0xAC00..0xD7AF || cp in 0xFF00..0xFFEF || cp >= 0x1F000

/**
 * Evita falsos positivos con texto correcto ("groß“", "ÉTÉ !"): todos los caracteres deben caer
 * en bloques plausibles, y griego, cirílico, hebreo o árabe exigen al menos 2 caracteres.
 */
private fun k16Plausible(dec: String): Boolean {
    var cuenta = 0
    var alfabetoNoLatino = false
    var i = 0
    while (i < dec.length) {
        val cp = dec.codePointAt(i)
        if (!k16BloquePlausible(cp)) return false
        if (cp in 0x250..0x6FF) alfabetoNoLatino = true
        cuenta++
        i += Character.charCount(cp)
    }
    return !(alfabetoNoLatino && cuenta < 2)
}

/**
 * Recorre [texto] por rachas. Si [sb] no es null, agrega el texto reparado. Si [resumen] no es null,
 * cuenta las rachas y guarda la primera. Devuelve las rachas corregidas en este nivel.
 */
private fun k16Transformar(texto: String, nivel: Int, sb: StringBuilder?, resumen: K16Resumen?): Int {
    val n = texto.length
    var i = 0
    var cuenta = 0
    while (i < n) {
        val c = texto[i]
        if (k16Byte(c) < 0) {
            sb?.append(c)
            i++
            continue
        }
        var j = i + 1
        while (j < n && k16Byte(texto[j]) >= 0) j++
        val dec = k16Decodificar(texto, i, j)
        if (dec == null) {
            sb?.append(texto, i, j)
        } else {
            cuenta++
            val necesitaTexto = sb != null || (resumen != null && resumen.original == null)
            val rep = if (necesitaTexto) k16SegundaPasada(dec, nivel) else dec
            sb?.append(rep)
            if (resumen != null) {
                resumen.total++
                if (resumen.original == null) {
                    resumen.original = texto.substring(i, j)
                    resumen.reparado = rep
                }
            }
        }
        i = j
    }
    return cuenta
}

private fun k16SegundaPasada(dec: String, nivel: Int): String {
    if (nivel + 1 >= K16_MAX_PASADAS) return dec
    val sb = StringBuilder(dec.length)
    k16Transformar(dec, nivel + 1, sb, null)
    return sb.toString()
}

/**
 * Lee [entrada] por trozos y entrega cada uno a [accion]. Solo corta después de un carácter ASCII,
 * para no partir una racha; si no aparece ninguno en [K16_LIMITE_SIN_ASCII] caracteres, corta igual.
 * Es lineal. Si [cancelado] devuelve true, se detiene sin entregar lo pendiente.
 */
internal fun k16Trozos(entrada: Reader, trozo: Int, cancelado: () -> Boolean, accion: (String) -> Unit) {
    val tam = trozo.coerceAtLeast(1)
    val buf = CharArray(tam + K16_LIMITE_SIN_ASCII)
    var len = 0
    while (true) {
        if (cancelado()) return
        val n = entrada.read(buf, len, tam)
        if (n < 0) break
        if (n == 0) continue
        val desde = len
        len += n
        var k = len - 1
        while (k >= desde && buf[k].code >= 0x80) k--
        val corte = when {
            k >= desde -> k + 1
            len >= K16_LIMITE_SIN_ASCII -> len
            else -> continue
        }
        accion(String(buf, 0, corte))
        System.arraycopy(buf, corte, buf, 0, len - corte)
        len -= corte
    }
    if (len > 0) accion(String(buf, 0, len))
}

/** Hace el recorrido de conteo sobre [texto] acumulando en [resumen]. */
internal fun k16Contar(texto: String, resumen: K16Resumen) {
    k16Transformar(texto, 0, null, resumen)
}

/**
 * Repara caracteres rotos por doble codificación ("mojibake": "Ã©" en lugar de "é"), es decir, UTF-8
 * leído como Windows-1252 o Latin-1. Es conservador: solo cambia una racha de caracteres si sus bytes
 * forman UTF-8 válido. Siempre produce una copia; nunca modifica el original.
 */
object ReparadorMojibake {

    /** Repara [texto]. Aplica como máximo 2 pasadas por racha (cubre "ÃƒÂ©" -> "é"). */
    fun reparar(texto: String): ResultadoReparacion {
        val sb = StringBuilder(texto.length)
        val n = k16Transformar(texto, 0, sb, null)
        return if (n == 0) ResultadoReparacion(texto, 0) else ResultadoReparacion(sb.toString(), n)
    }

    /** Cantidad de rachas que [reparar] cambiaría, sin construir el resultado. */
    fun contarSospechosos(texto: String): Int = k16Transformar(texto, 0, null, K16Resumen())

    /**
     * Repara los tramos de todos los bloques (listas anidadas y celdas incluidas), el texto de
     * [BloqueCodigo], el texto alternativo de [Imagen] y el título y autor de [Metadatos]. No toca los
     * enlaces. Devuelve un documento nuevo y la cantidad de rachas corregidas. La profundidad de la
     * recursión la acota la estructura del documento (los lectores limitan el anidamiento).
     */
    fun repararDocumento(doc: Documento): Pair<Documento, Int> {
        val c = IntArray(1)
        val meta = Metadatos(
            doc.metadatos.formatoOrigen,
            k16Texto(doc.metadatos.titulo, c),
            k16Texto(doc.metadatos.autor, c),
        )
        val bloques = doc.bloques.map { k16Bloque(it, c) }
        return Pair(doc.copy(metadatos = meta, bloques = bloques), c[0])
    }

    /**
     * Repara [entrada] y escribe el resultado en [salida], por trozos de unos 64 KiB, sin cargar todo
     * en memoria. No cierra ninguno de los dos. Devuelve el total de reparaciones.
     */
    fun repararFlujo(entrada: Reader, salida: Writer, cancelado: () -> Boolean = { false }): Int =
        repararFlujoConTrozo(entrada, salida, cancelado, K16_TROZO)

    /** Igual que [repararFlujo] con un tamaño de trozo configurable (para pruebas). */
    internal fun repararFlujoConTrozo(
        entrada: Reader,
        salida: Writer,
        cancelado: () -> Boolean,
        trozo: Int,
    ): Int {
        var total = 0
        val sb = StringBuilder()
        k16Trozos(entrada, trozo, cancelado) { texto ->
            sb.setLength(0)
            total += k16Transformar(texto, 0, sb, null)
            salida.append(sb)
        }
        salida.flush()
        return total
    }
}

private fun k16Texto(t: String?, c: IntArray): String? {
    if (t == null) return null
    val r = ReparadorMojibake.reparar(t)
    c[0] += r.reparaciones
    return r.texto
}

private fun k16Tramos(l: List<Tramo>, c: IntArray): List<Tramo> = l.map { t ->
    val r = ReparadorMojibake.reparar(t.texto)
    if (r.reparaciones == 0) {
        t
    } else {
        c[0] += r.reparaciones
        t.copy(texto = r.texto)
    }
}

/** Profundidad máxima de listas que se repara; los niveles más profundos quedan intactos. */
private const val K16_MAX_PROFUNDIDAD = 64

private fun k16Bloque(b: Bloque, c: IntArray, prof: Int = 0): Bloque = when (b) {
    is Encabezado -> b.copy(tramos = k16Tramos(b.tramos, c))
    is Parrafo -> b.copy(tramos = k16Tramos(b.tramos, c))
    is Lista ->
        if (prof >= K16_MAX_PROFUNDIDAD) {
            b
        } else {
            b.copy(elementos = b.elementos.map { e -> ElementoLista(e.bloques.map { k16Bloque(it, c, prof + 1) }) })
        }
    is Tabla -> b.copy(filas = b.filas.map { fila -> fila.map { Celda(k16Tramos(it.tramos, c)) } })
    is BloqueCodigo -> b.copy(texto = k16Texto(b.texto, c) ?: b.texto)
    is Imagen -> b.copy(textoAlternativo = k16Texto(b.textoAlternativo, c))
    Separador -> b
}
