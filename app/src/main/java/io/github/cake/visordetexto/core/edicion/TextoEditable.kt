package io.github.cake.visordetexto.core.edicion

import io.github.cake.visordetexto.core.Codificacion
import io.github.cake.visordetexto.core.TipoArchivo
import io.github.cake.visordetexto.core.detectar
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.Charset

// K-24 (RF-19): lógica pura de edición mínima. Sin android.*, sin E/S de archivos, sin Uri.

/** Tamaño máximo (1 MiB) del archivo de origen para poder editarlo. */
const val MAX_BYTES_EDICION: Long = 1024L * 1024L

/** Tope de caracteres del texto editado al guardar (por si el usuario pega mucho). */
const val MAX_CARACTERES_EDITADOS: Int = 2 * 1024 * 1024

/** Convención de fin de línea de un texto. */
enum class FinDeLinea { LF, CRLF, CR }

/**
 * Cómo estaba escrito el archivo original: codificación, presencia de BOM y fin de línea.
 * [conBom] es `true` si el original traía marca BOM (UTF-8 con BOM o UTF-16 con BOM).
 * [mixto] es `true` si el texto crudo tenía más de un tipo de salto de línea.
 */
data class FormaOriginal(
    val codificacion: Codificacion,
    val conBom: Boolean,
    val finDeLinea: FinDeLinea,
    val mixto: Boolean = false,
)

/** Motivo por el que un archivo no se puede editar. */
enum class MotivoNoEditable { DEMASIADO_GRANDE, NO_ES_TEXTO }

/** Resultado de [prepararEdicion]. */
sealed interface ResultadoEdicion {
    /** Texto listo para el editor (saltos siempre "\n") y la forma original del archivo. */
    data class Editable(
        val texto: String,
        val forma: FormaOriginal,
        val avisos: List<String> = emptyList(),
    ) : ResultadoEdicion

    /** El archivo no se puede editar; [mensaje] está pensado para mostrarse al usuario. */
    data class NoEditable(val motivo: MotivoNoEditable, val mensaje: String) : ResultadoEdicion
}

/** Resultado de [serializarCopia]. */
sealed interface ResultadoCopia {
    /** Bytes de la copia; [aviso] (si no es `null`) debe mostrarse al usuario. */
    class Bytes(val datos: ByteArray, val aviso: String?) : ResultadoCopia

    /** El texto no se puede guardar; [mensaje] está pensado para mostrarse al usuario. */
    data class Rechazada(val mensaje: String) : ResultadoCopia
}

private const val MENSAJE_GRANDE = "Solo se pueden editar archivos de hasta 1 MB."
private const val MENSAJE_NO_TEXTO = "Este archivo no parece texto; no se puede editar."
private const val MENSAJE_TEXTO_LARGO =
    "El texto supera el tamaño máximo para guardar (2 millones de caracteres)."

private const val MENSAJE_NULOS = "El texto contiene caracteres nulos y no se puede guardar."
private const val AVISO_MIXTO_ABRIR = "El archivo mezcla tipos de salto de línea; la copia usará uno solo."
private const val AVISO_MIXTO_GUARDAR = "Los saltos de línea se unificaron."
private const val AVISO_ILEGIBLES =
    "Algunos caracteres no se pudieron leer y se muestran como �; así quedarán en la copia."

/** Bytes que Windows-1252 deja sin definir. El JDK los decodifica como U+FFFD (ver prueba K24). */
private val BYTES_INDEFINIDOS_1252 = setOf(0x81, 0x8D, 0x8F, 0x90, 0x9D)

private val FORMA_VACIA = FormaOriginal(Codificacion.UTF8, conBom = false, finDeLinea = FinDeLinea.LF)

/**
 * Detecta el fin de línea más frecuente de [texto]. "\r\n" cuenta como CRLF (no como CR ni LF).
 * Con empate o sin saltos devuelve [FinDeLinea.LF]. Coste O(n).
 */
fun detectarFinDeLinea(texto: String): FinDeLinea {
    var lf = 0
    var crlf = 0
    var cr = 0
    var i = 0
    val n = texto.length
    while (i < n) {
        val c = texto[i]
        if (c == '\r') {
            if (i + 1 < n && texto[i + 1] == '\n') {
                crlf++
                i += 2
                continue
            }
            cr++
        } else if (c == '\n') {
            lf++
        }
        i++
    }
    return when {
        crlf > lf && crlf > cr -> FinDeLinea.CRLF
        cr > lf && cr > crlf -> FinDeLinea.CR
        else -> FinDeLinea.LF
    }
}

/** `true` si [texto] contiene más de un tipo de salto de línea. Coste O(n). */
private fun tieneSaltosMixtos(texto: String): Boolean {
    var lf = false
    var crlf = false
    var cr = false
    var i = 0
    while (i < texto.length) {
        val c = texto[i]
        if (c == '\r') {
            if (i + 1 < texto.length && texto[i + 1] == '\n') {
                crlf = true
                i++
            } else {
                cr = true
            }
        } else if (c == '\n') {
            lf = true
        }
        i++
    }
    return (if (lf) 1 else 0) + (if (crlf) 1 else 0) + (if (cr) 1 else 0) > 1
}

/**
 * Decide si [bytes] se puede editar y, de ser así, los convierte en texto editable.
 *
 * @param tamanoDeclarado tamaño que declara el proveedor del archivo, si lo hay.
 */
fun prepararEdicion(bytes: ByteArray, tamanoDeclarado: Long? = null): ResultadoEdicion {
    if (bytes.size > MAX_BYTES_EDICION || (tamanoDeclarado != null && tamanoDeclarado > MAX_BYTES_EDICION)) {
        return ResultadoEdicion.NoEditable(MotivoNoEditable.DEMASIADO_GRANDE, MENSAJE_GRANDE)
    }
    val deteccion = detectar(bytes, muestraTruncada = false)
    if (deteccion.tipo == TipoArchivo.VACIO) {
        return ResultadoEdicion.Editable("", FORMA_VACIA)
    }
    val codificacion = deteccion.codificacion
    if (deteccion.tipo != TipoArchivo.TEXTO || codificacion == null) {
        return ResultadoEdicion.NoEditable(MotivoNoEditable.NO_ES_TEXTO, MENSAJE_NO_TEXTO)
    }

    val conBom: Boolean
    val crudo: String
    when (codificacion) {
        Codificacion.UTF8 -> {
            conBom = false
            crudo = String(bytes, Charsets.UTF_8)
        }
        Codificacion.UTF8_CON_BOM -> {
            conBom = true
            crudo = String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        Codificacion.UTF16LE -> {
            conBom = bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()
            val inicio = if (conBom) 2 else 0
            crudo = String(bytes, inicio, bytes.size - inicio, Charsets.UTF_16LE)
        }
        Codificacion.UTF16BE -> {
            conBom = bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()
            val inicio = if (conBom) 2 else 0
            crudo = String(bytes, inicio, bytes.size - inicio, Charsets.UTF_16BE)
        }
        Codificacion.WINDOWS_1252 -> {
            conBom = false
            crudo = String(bytes, Charset.forName("windows-1252"))
        }
    }

    if (crudo.indexOf(0.toChar()) >= 0) {
        return ResultadoEdicion.NoEditable(MotivoNoEditable.NO_ES_TEXTO, MENSAJE_NO_TEXTO)
    }
    val fin = detectarFinDeLinea(crudo)
    val mixto = tieneSaltosMixtos(crudo)
    val avisos = mutableListOf<String>()
    if (mixto) avisos += AVISO_MIXTO_ABRIR
    val ilegibles = when (codificacion) {
        Codificacion.WINDOWS_1252 -> bytes.any { (it.toInt() and 0xFF) in BYTES_INDEFINIDOS_1252 }
        Codificacion.UTF16LE, Codificacion.UTF16BE -> (bytes.size - (if (conBom) 2 else 0)) % 2 != 0
        else -> false
    }
    if (ilegibles) avisos += AVISO_ILEGIBLES
    return ResultadoEdicion.Editable(
        normalizarSaltos(crudo),
        FormaOriginal(codificacion, conBom, fin, mixto),
        avisos,
    )
}

/**
 * Lee como máximo [MAX_BYTES_EDICION] + 1 bytes de [entrada]. Devuelve `null` si el flujo
 * tiene más de [MAX_BYTES_EDICION] bytes. No cierra el flujo.
 */
fun lectorAcotado(entrada: InputStream): ByteArray? {
    val limite = MAX_BYTES_EDICION + 1
    val salida = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    var total = 0L
    while (total < limite) {
        val pedir = minOf(buffer.size.toLong(), limite - total).toInt()
        val leidos = entrada.read(buffer, 0, pedir)
        if (leidos < 0) break
        if (leidos == 0) {
            // Un flujo puede devolver 0; se fuerza progreso leyendo un solo byte.
            val uno = entrada.read()
            if (uno < 0) break
            salida.write(uno)
            total++
            continue
        }
        salida.write(buffer, 0, leidos)
        total += leidos
    }
    return if (total > MAX_BYTES_EDICION) null else salida.toByteArray()
}

/** Comparación exacta de [original] y [actual]. Coste O(n) en la longitud del texto. */
fun hayCambios(original: String, actual: String): Boolean = original != actual

/**
 * Produce los bytes de una COPIA del texto editado. Nunca se escribe sobre el original.
 *
 * - Rechaza textos de más de [MAX_CARACTERES_EDITADOS] caracteres.
 * - Normaliza "\r\n" y "\r" a "\n" y luego aplica [FormaOriginal.finDeLinea].
 * - Codifica siempre en UTF-8 (con BOM solo si el original era UTF-8 con BOM). Si el original
 *   era UTF-16 o Windows-1252 se devuelve un aviso, porque la copia cambia de codificación.
 * - Rechaza textos con U+0000.
 * - Si [FormaOriginal.mixto] añade el aviso de saltos unificados; los avisos se unen con un espacio.
 * - Las secuencias sustitutas sueltas (sin pareja) se reemplazan por U+FFFD.
 */
fun serializarCopia(texto: String, forma: FormaOriginal): ResultadoCopia {
    if (texto.length > MAX_CARACTERES_EDITADOS) {
        return ResultadoCopia.Rechazada(MENSAJE_TEXTO_LARGO)
    }
    if (texto.indexOf(0.toChar()) >= 0) {
        return ResultadoCopia.Rechazada(MENSAJE_NULOS)
    }
    val saltos = when (forma.finDeLinea) {
        FinDeLinea.LF -> "\n"
        FinDeLinea.CRLF -> "\r\n"
        FinDeLinea.CR -> "\r"
    }
    var contenido = reemplazarSustitutosSueltos(normalizarSaltos(texto))
    if (saltos != "\n") contenido = contenido.replace("\n", saltos)

    val cuerpo = contenido.toByteArray(Charsets.UTF_8)
    val datos = if (forma.codificacion == Codificacion.UTF8_CON_BOM) {
        byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + cuerpo
    } else {
        cuerpo
    }
    val nombre = when (forma.codificacion) {
        Codificacion.UTF16LE -> "UTF-16 LE"
        Codificacion.UTF16BE -> "UTF-16 BE"
        Codificacion.WINDOWS_1252 -> "Windows-1252"
        else -> null
    }
    val partes = mutableListOf<String>()
    if (nombre != null) partes += "La copia se guardó en UTF-8 (el original estaba en $nombre)."
    if (forma.mixto) partes += AVISO_MIXTO_GUARDAR
    val aviso = if (partes.isEmpty()) null else partes.joinToString(" ")
    return ResultadoCopia.Bytes(datos, aviso)
}

private fun normalizarSaltos(texto: String): String =
    if (texto.indexOf('\r') < 0) texto else texto.replace("\r\n", "\n").replace('\r', '\n')

private fun reemplazarSustitutosSueltos(texto: String): String {
    var sb: StringBuilder? = null
    var i = 0
    val n = texto.length
    while (i < n) {
        val c = texto[i]
        var suelto = false
        if (Character.isHighSurrogate(c)) {
            if (i + 1 < n && Character.isLowSurrogate(texto[i + 1])) {
                sb?.append(c)?.append(texto[i + 1])
                i += 2
                continue
            }
            suelto = true
        } else if (Character.isLowSurrogate(c)) {
            suelto = true
        }
        if (suelto) {
            if (sb == null) sb = StringBuilder(n).append(texto, 0, i)
            sb.append(Char(0xFFFD))
        } else {
            sb?.append(c)
        }
        i++
    }
    return sb?.toString() ?: texto
}
