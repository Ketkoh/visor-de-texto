package io.github.cake.visordetexto.core.zip

import io.github.cake.visordetexto.core.documento.Aviso
import io.github.cake.visordetexto.core.documento.CodigoAviso
import io.github.cake.visordetexto.core.documento.CodigoError
import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.formatearTamano
import java.io.InputStream
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.util.concurrent.CancellationException

/**
 * Una entrada del directorio central de un ZIP.
 *
 * @property posicion orden de la entrada en el directorio central (0, 1, ...).
 * @property nombre nombre tal como lo guarda el ZIP (sin normalizar).
 * @property ocurrencia número de la vez que aparece ese mismo nombre (0, 1, ...): distingue duplicados.
 * @property carpeta `true` si el nombre termina en "/".
 * @property sinComprimir tamaño descomprimido que DICE la cabecera (puede mentir).
 * @property comprimido tamaño comprimido que DICE la cabecera (puede mentir).
 * @property fecha fecha de modificación "aaaa-mm-dd hh:mm", o vacía si no es válida.
 * @property cifrado `true` si la entrada está marcada como cifrada.
 * @property metodo método de compresión (0 = sin comprimir, 8 = deflate).
 * @property observaciones señales de riesgo (ruta peligrosa, cifrado, posible bomba, nombre engañoso,
 * doble extensión ejecutable, duplicado). Son reducción de riesgo, no garantía.
 * @property offsetLocal posición de la cabecera local según el directorio central.
 * @property crc32 CRC32 del contenido según el directorio central.
 * @property utf8 `true` si el nombre está marcado como UTF-8; si no, se codificó en CP437.
 */
data class EntradaZip(
    val posicion: Int,
    val nombre: String,
    val ocurrencia: Int,
    val carpeta: Boolean,
    val sinComprimir: Long,
    val comprimido: Long,
    val fecha: String,
    val cifrado: Boolean,
    val metodo: Int,
    val observaciones: List<String>,
    val offsetLocal: Long,
    val crc32: Long,
    val utf8: Boolean,
)

/** Resultado de leer el índice (directorio central) de un ZIP. */
sealed interface ResultadoIndice {
    /**
     * @property entradas entradas leídas (como máximo `Limites.maxEntradasZip`).
     * @property total cantidad de entradas que declara el ZIP.
     * @property avisos avisos de riesgo y de límites, en el mismo orden que muestra el lector de ZIP.
     */
    data class Exito(val entradas: List<EntradaZip>, val total: Long, val avisos: List<Aviso>) : ResultadoIndice

    /** Fallo: [codigo] indica el motivo y [detalle] lo explica. */
    data class Error(val codigo: CodigoError, val detalle: String) : ResultadoIndice
}

/**
 * Lee solo el directorio central del ZIP en [entrada] (no descomprime nada) y devuelve su índice.
 * Conserva únicamente los últimos 16 MiB del flujo y rechaza archivos de más de 4 GiB. No cierra [entrada].
 */
fun leerIndiceZip(entrada: InputStream, limites: Limites = Limites()): ResultadoIndice =
    leerIndiceZipConVentana(entrada, limites, VENTANA_FINAL, TOPE_LECTURA)

/** Igual que [leerIndiceZip] con ventana y tope de lectura configurables (lo usa `LectorZip` y sus pruebas). */
internal fun leerIndiceZipConVentana(
    entrada: InputStream,
    limites: Limites,
    tamVentana: Int,
    topeLectura: Long,
): ResultadoIndice =
    try {
        IndiceZipInterno(tamVentana, topeLectura).leer(entrada, limites)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        ResultadoIndice.Error(CodigoError.DANADO, "Archivo dañado: ${e.javaClass.simpleName}")
    } catch (e: OutOfMemoryError) {
        ResultadoIndice.Error(CodigoError.LIMITE_EXCEDIDO, "El archivo necesita demasiada memoria")
    } catch (e: StackOverflowError) {
        ResultadoIndice.Error(CodigoError.LIMITE_EXCEDIDO, "El archivo tiene un anidamiento excesivo")
    }

private const val VENTANA_FINAL = 16 * 1024 * 1024
private const val TOPE_LECTURA = 4L * 1024 * 1024 * 1024

private const val SIG_EOCD = 0x06054B50L
private const val SIG_LOC64 = 0x07064B50L
private const val SIG_EOCD64 = 0x06064B50L
private const val SIG_CEN = 0x02014B50L
private const val UN_MIB = 1L shl 20
private const val UN_GIB = 1L shl 30

private const val PELIGROSA = "ruta peligrosa"
private const val CIFRADO = "cifrado"
private const val BOMBA = "posible bomba"
private const val ENGANOSO = "nombre engañoso"
private const val DOBLE = "doble extensión ejecutable"
private const val DUPLICADO = "duplicado"
private val TIPOS = listOf(PELIGROSA, CIFRADO, BOMBA, ENGANOSO, DOBLE, DUPLICADO)

private val EXT_DOCUMENTO = setOf(
    "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "rtf", "odt",
    "jpg", "jpeg", "png", "gif", "mp3", "mp4", "zip",
)
private val EJECUTABLES = listOf(".exe", ".bat", ".cmd", ".scr", ".js", ".vbs", ".apk", ".jar")

private val CP437: Charset = try {
    Charset.forName("IBM437")
} catch (e: Exception) {
    StandardCharsets.ISO_8859_1
}

/** Codificación de los nombres sin la marca UTF-8 (CP437), compartida con el extractor. */
internal val CODIFICACION_ZIP_CLASICA: Charset get() = CP437

private fun esOculto(c: Char): Boolean =
    Character.isISOControl(c) || c in '\u202A'..'\u202E' || c in '\u2066'..'\u2069' ||
        c in '\u200B'..'\u200F' || c == '\u2060' || c == '\uFEFF' || c == '\u00AD' || c == '\u061C' ||
        c == '\u180E' || c in '\u2061'..'\u2064'

/** Muestra los caracteres de control, bidireccionales y de ancho cero como `<U+XXXX>`. */
internal fun nombreVisibleZip(n: String): String {
    if (!n.any(::esOculto)) return n
    val sb = StringBuilder()
    for (c in n) if (esOculto(c)) sb.append(String.format(java.util.Locale.ROOT, "<U+%04X>", c.code)) else sb.append(c)
    return sb.toString()
}

/** `true` si el nombre contiene caracteres ocultos (control, bidireccionales, ancho cero). */
internal fun nombreEngannosoZip(n: String): Boolean = n.any(::esOculto)

/** `true` si la ruta es absoluta, lleva letra de unidad o contiene un componente "..". */
internal fun esRutaPeligrosaZip(n: String): Boolean {
    if (n.startsWith("/") || n.startsWith("\\")) return true
    if (n.length >= 2 && n[1] == ':' && n[0].isLetter() && n[0].code < 128) return true
    return n.split('/', '\\').any { it == ".." }
}

private fun dobleExtension(n: String): Boolean {
    if (n.endsWith("/")) return false
    val archivo = n.substringAfterLast('/').substringAfterLast('\\').lowercase()
    val ext = EJECUTABLES.firstOrNull { archivo.endsWith(it) } ?: return false
    val base = archivo.removeSuffix(ext)
    val punto = base.lastIndexOf('.')
    return punto > 0 && base.substring(punto + 1) in EXT_DOCUMENTO
}

private fun posibleBomba(carpeta: Boolean, sin: Long, comp: Long, l: Limites): Boolean {
    if (sin <= UN_MIB || carpeta) return false
    if (comp == 0L) return true
    return sin / comp > l.maxRazonCompresion
}

private fun sumarSaturado(a: Long, b: Long): Long = if (a > Long.MAX_VALUE - b) Long.MAX_VALUE else a + b

private class IndiceZipInterno(private val tamVentana: Int, private val topeLectura: Long) {

    /** Datos crudos de una entrada del directorio central. */
    private class Cruda(
        val nombre: String,
        val metodo: Int,
        val comprimido: Long,
        val sinComprimir: Long,
        val fecha: String,
        val cifrado: Boolean,
        val crc: Long,
        val offsetLocal: Long,
        val utf8: Boolean,
    ) {
        val carpeta: Boolean get() = nombre.endsWith("/")
    }

    fun leer(entrada: InputStream, limites: Limites): ResultadoIndice {
        val ventana = leerVentana(entrada)
            ?: return ResultadoIndice.Error(
                CodigoError.LIMITE_EXCEDIDO,
                "el archivo supera $topeLectura bytes",
            )
        val d = ventana.datos
        val base = ventana.base
        val totalBytes = base + d.size
        val eocd = buscarEocd(d) ?: return danado("no se encontró el final del directorio central")

        if (eocd + 22 > d.size) return danado("final del directorio central incompleto")
        val disco = u16(d, eocd + 4)
        val discoDir = u16(d, eocd + 6)
        var total = u16(d, eocd + 10).toLong()
        var tamDir = u32(d, eocd + 12)
        var offDir = u32(d, eocd + 16)
        val entradasDisco = u16(d, eocd + 8)

        if (total == 0xFFFFL || entradasDisco == 0xFFFF || tamDir == 0xFFFFFFFFL || offDir == 0xFFFFFFFFL) {
            val loc = eocd - 20
            if (loc < 0 || sig(d, loc) != SIG_LOC64) return ResultadoIndice.Error(CodigoError.NO_SOPORTADO, "ZIP64")
            val off64 = u64(d, loc + 8)
            val rel64 = off64 - base
            if (off64 < 0 || rel64 < 0 || rel64 > d.size - 56L || sig(d, rel64.toInt()) != SIG_EOCD64) {
                return ResultadoIndice.Error(CodigoError.NO_SOPORTADO, "ZIP64")
            }
            val p = rel64.toInt()
            if (u32(d, p + 16) != 0L || u32(d, p + 20) != 0L) {
                return ResultadoIndice.Error(CodigoError.NO_SOPORTADO, "ZIP64 en varios discos")
            }
            total = u64(d, p + 32)
            tamDir = u64(d, p + 40)
            offDir = u64(d, p + 48)
        } else if ((disco != 0 && disco != 0xFFFF) || (discoDir != 0 && discoDir != 0xFFFF)) {
            return ResultadoIndice.Error(CodigoError.NO_SOPORTADO, "ZIP en varios discos")
        }

        if (total < 0 || tamDir < 0 || offDir < 0 || offDir > totalBytes || tamDir > totalBytes - offDir) {
            return danado("el directorio central está fuera de rango")
        }
        if (offDir < base) {
            return ResultadoIndice.Error(CodigoError.LIMITE_EXCEDIDO, "directorio central demasiado grande")
        }
        val relDir = offDir - base
        val finDir = (relDir + tamDir).toInt()
        // Cada entrada ocupa al menos 46 bytes: un total mayor es imposible.
        if (total > tamDir / 46) return danado("la cantidad de entradas no coincide con el directorio central")

        val leer = minOf(total, limites.maxEntradasZip.toLong()).toInt()
        val crudas = ArrayList<Cruda>(minOf(leer, 4096))
        var p = relDir.toInt()
        for (i in 0 until leer) {
            if (p > finDir - 46 || sig(d, p) != SIG_CEN) return danado("entrada $i del directorio central inválida")
            val flags = u16(d, p + 8)
            val metodo = u16(d, p + 10)
            val hora = u16(d, p + 12)
            val dia = u16(d, p + 14)
            var comp = u32(d, p + 20)
            var sin = u32(d, p + 24)
            val lNom = u16(d, p + 28)
            val lExtra = u16(d, p + 30)
            val lCom = u16(d, p + 32)
            var offLocal = u32(d, p + 42)
            val finEntrada = p.toLong() + 46 + lNom + lExtra + lCom
            if (finEntrada > finDir) return danado("entrada $i fuera del directorio central")
            val iniNom = p + 46
            val iniExtra = iniNom + lNom
            if (sin == 0xFFFFFFFFL || comp == 0xFFFFFFFFL || offLocal == 0xFFFFFFFFL) {
                var q = iniExtra
                val finExtra = iniExtra + lExtra
                while (q + 4 <= finExtra) {
                    val id = u16(d, q)
                    val len = u16(d, q + 2)
                    if (q + 4 + len > finExtra) break
                    if (id == 1) {
                        var r = q + 4
                        val fin = q + 4 + len
                        if (sin == 0xFFFFFFFFL && r + 8 <= fin) { sin = u64(d, r); r += 8 }
                        if (comp == 0xFFFFFFFFL && r + 8 <= fin) { comp = u64(d, r); r += 8 }
                        if (offLocal == 0xFFFFFFFFL && r + 8 <= fin) { offLocal = u64(d, r) }
                        break
                    }
                    q += 4 + len
                }
            }
            if (comp < 0 || sin < 0) return danado("tamaño inválido en la entrada $i")
            if (offLocal < 0 || offLocal >= totalBytes) return danado("posición de la entrada $i fuera del archivo")
            val bytesNombre = d.copyOfRange(iniNom, iniNom + lNom)
            crudas.add(
                Cruda(
                    nombre = String(bytesNombre, if (flags and 0x800 != 0) StandardCharsets.UTF_8 else CP437),
                    metodo = metodo,
                    comprimido = comp,
                    sinComprimir = sin,
                    fecha = fechaDos(dia, hora),
                    cifrado = flags and 1 != 0,
                    crc = u32(d, p + 16),
                    offsetLocal = offLocal,
                    utf8 = flags and 0x800 != 0,
                ),
            )
            p = finEntrada.toInt()
        }
        return construir(crudas, total, limites)
    }

    private fun construir(crudas: List<Cruda>, total: Long, limites: Limites): ResultadoIndice.Exito {
        var sumaSin = 0L
        val vistos = HashMap<String, Int>()
        for (e in crudas) {
            vistos[e.nombre] = (vistos[e.nombre] ?: 0) + 1
            sumaSin = sumarSaturado(sumaSin, e.sinComprimir)
        }
        val contadores = LinkedHashMap<String, Int>()
        for (clave in TIPOS) contadores[clave] = 0

        val ocurrencias = HashMap<String, Int>()
        val entradas = ArrayList<EntradaZip>(crudas.size)
        crudas.forEachIndexed { i, e ->
            val obs = ArrayList<String>()
            if (esRutaPeligrosaZip(e.nombre)) obs.add(PELIGROSA)
            if (e.cifrado) obs.add(CIFRADO)
            if (posibleBomba(e.carpeta, e.sinComprimir, e.comprimido, limites)) obs.add(BOMBA)
            if (nombreEngannosoZip(e.nombre)) obs.add(ENGANOSO)
            if (dobleExtension(e.nombre)) obs.add(DOBLE)
            if ((vistos[e.nombre] ?: 0) > 1) obs.add(DUPLICADO)
            for (o in obs) contadores[o] = (contadores[o] ?: 0) + 1
            val ocurrencia = ocurrencias[e.nombre] ?: 0
            ocurrencias[e.nombre] = ocurrencia + 1
            entradas.add(
                EntradaZip(
                    posicion = i,
                    nombre = e.nombre,
                    ocurrencia = ocurrencia,
                    carpeta = e.carpeta,
                    sinComprimir = e.sinComprimir,
                    comprimido = e.comprimido,
                    fecha = e.fecha,
                    cifrado = e.cifrado,
                    metodo = e.metodo,
                    observaciones = obs,
                    offsetLocal = e.offsetLocal,
                    crc32 = e.crc,
                    utf8 = e.utf8,
                ),
            )
        }

        val avisos = ArrayList<Aviso>()
        if (total > entradas.size) {
            avisos.add(Aviso(CodigoAviso.LIMITE_ALCANZADO, "Se muestran ${entradas.size} de $total entradas"))
        }
        for ((clave, n) in contadores) {
            if (n > 0) avisos.add(Aviso(CodigoAviso.CONTENIDO_OMITIDO, "$clave: $n ${if (n == 1) "entrada" else "entradas"}"))
        }
        if (sumaSin > UN_GIB) {
            avisos.add(
                Aviso(
                    CodigoAviso.LIMITE_ALCANZADO,
                    "El contenido sin comprimir suma ${formatearTamano(sumaSin)}, más de 1 GiB",
                ),
            )
        }
        return ResultadoIndice.Exito(entradas, total, avisos)
    }

    private fun danado(detalle: String) = ResultadoIndice.Error(CodigoError.DANADO, "Archivo dañado: $detalle")

    /** Últimos bytes del archivo ([datos]) y posición absoluta del primero ([base]). */
    private class Ventana(val datos: ByteArray, val base: Long)

    /** Lee en flujo conservando solo los últimos [tamVentana] bytes; `null` si se pasa de [topeLectura]. */
    private fun leerVentana(entrada: InputStream): Ventana? {
        val anillo = ByteArray(tamVentana)
        val buffer = ByteArray(8192)
        var total = 0L
        while (true) {
            val n = entrada.read(buffer)
            if (n < 0) break
            total += n
            if (total > topeLectura) return null
            val saltar = maxOf(0, n - tamVentana) // si el bloque es mayor que la ventana, solo importa su final
            val util = n - saltar
            val destino = ((total - util) % tamVentana).toInt()
            val primero = minOf(util, tamVentana - destino)
            System.arraycopy(buffer, saltar, anillo, destino, primero)
            if (util > primero) System.arraycopy(buffer, saltar + primero, anillo, 0, util - primero)
        }
        val largo = minOf(total, tamVentana.toLong()).toInt()
        val datos = ByteArray(largo)
        val inicio = if (total <= tamVentana) 0 else (total % tamVentana).toInt()
        val primero = minOf(largo, tamVentana - inicio)
        System.arraycopy(anillo, inicio, datos, 0, primero)
        if (largo > primero) System.arraycopy(anillo, 0, datos, primero, largo - primero)
        return Ventana(datos, total - largo)
    }

    /** Posición del registro de fin de directorio central, buscando hacia atrás en los últimos 65 557 bytes. */
    private fun buscarEocd(d: ByteArray): Int? {
        var primero: Int? = null
        var i = d.size - 22
        val minimo = maxOf(0, d.size - 65_557)
        while (i >= minimo) {
            if (sig(d, i) == SIG_EOCD) {
                if (i + 22 + u16(d, i + 20) == d.size) return i
                if (primero == null) primero = i
            }
            i--
        }
        return primero
    }

    private fun sig(d: ByteArray, p: Int): Long = if (p < 0 || p > d.size - 4) -1L else u32(d, p)
    private fun u16(d: ByteArray, p: Int): Int = (d[p].toInt() and 0xFF) or ((d[p + 1].toInt() and 0xFF) shl 8)
    private fun u32(d: ByteArray, p: Int): Long = u16(d, p).toLong() or (u16(d, p + 2).toLong() shl 16)
    private fun u64(d: ByteArray, p: Int): Long = u32(d, p) or (u32(d, p + 4) shl 32)

    private fun fechaDos(dia: Int, hora: Int): String {
        val anio = 1980 + (dia shr 9)
        val mes = (dia shr 5) and 0xF
        val d = dia and 0x1F
        val h = hora shr 11
        val m = (hora shr 5) and 0x3F
        if (dia == 0 || mes !in 1..12 || d !in 1..31 || h > 23 || m > 59) return ""
        return String.format(java.util.Locale.ROOT, "%04d-%02d-%02d %02d:%02d", anio, mes, d, h, m)
    }
}
