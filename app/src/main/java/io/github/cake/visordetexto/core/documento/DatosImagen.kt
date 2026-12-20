package io.github.cake.visordetexto.core.documento

/** Tipos de imagen que la app reconoce por su firma (K-54). */
enum class TipoImagen { PNG, JPEG, GIF, BMP, WEBP }

/** Tope de cada lado de una imagen incrustada, en píxeles (reducción de riesgo). */
const val MAX_LADO_IMAGEN_PX: Int = 10_000

/** Tope de píxeles totales (ancho por alto) de una imagen incrustada (reducción de riesgo). */
const val MAX_PIXELES_IMAGEN: Long = 40_000_000L

/**
 * Bytes de una imagen incrustada junto con su tipo y sus dimensiones leídas de la cabecera.
 *
 * La igualdad compara los bytes por contenido.
 *
 * @property bytes contenido original de la imagen.
 * @property tipo tipo detectado por la firma, no por la extensión.
 * @property ancho ancho en píxeles según la cabecera.
 * @property alto alto en píxeles según la cabecera.
 */
class DatosImagen(val bytes: ByteArray, val tipo: TipoImagen, val ancho: Int, val alto: Int) {
    /** Id incremental de esta instancia; sirve de clave de caché sin referenciar los bytes. No entra en equals. */
    val id: Long = SIGUIENTE_ID.incrementAndGet()

    private companion object {
        val SIGUIENTE_ID = java.util.concurrent.atomic.AtomicLong()
    }

    /** `true` si ambos lados y el total de píxeles están dentro de los topes de la app. */
    fun dentroDeTopes(): Boolean =
        ancho in 1..MAX_LADO_IMAGEN_PX && alto in 1..MAX_LADO_IMAGEN_PX &&
            ancho.toLong() * alto.toLong() <= MAX_PIXELES_IMAGEN

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DatosImagen) return false
        return tipo == other.tipo && ancho == other.ancho && alto == other.alto && bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int {
        var h = bytes.contentHashCode()
        h = 31 * h + tipo.hashCode()
        h = 31 * h + ancho
        h = 31 * h + alto
        return h
    }

    override fun toString(): String = "DatosImagen($tipo ${ancho}x$alto, ${bytes.size} bytes)"
}

/**
 * Calcula el inSampleSize (potencia de 2) para que el lado mayor quede en [ladoMaximo] píxeles o menos.
 * Devuelve `null` (rechazo) si las dimensiones medidas no son positivas o superan los topes
 * [MAX_LADO_IMAGEN_PX] y [MAX_PIXELES_IMAGEN].
 */
fun muestreoParaImagen(ancho: Int, alto: Int, ladoMaximo: Int): Int? {
    if (ancho <= 0 || alto <= 0) return null
    if (ancho > MAX_LADO_IMAGEN_PX || alto > MAX_LADO_IMAGEN_PX) return null
    if (ancho.toLong() * alto.toLong() > MAX_PIXELES_IMAGEN) return null
    var muestreo = 1
    while (maxOf(ancho, alto) / muestreo > ladoMaximo) muestreo *= 2
    return muestreo
}

/**
 * Reconoce el tipo de una imagen por su firma y lee sus dimensiones de la cabecera, sin decodificarla.
 * Soporta PNG, JPEG, GIF, BMP y WEBP. Es Kotlin puro (sin android.*).
 */
object DetectorImagen {
    /**
     * Devuelve los datos de la imagen, o `null` si el formato no se reconoce (EMF, WMF, SVG, TIFF...)
     * o si la cabecera está rota o truncada. Nunca lanza excepciones por contenido malo.
     */
    fun detectar(bytes: ByteArray): DatosImagen? =
        try {
            detectarInterno(bytes)
        } catch (e: IndexOutOfBoundsException) {
            null
        }

    private fun detectarInterno(b: ByteArray): DatosImagen? {
        val dim: Triple<TipoImagen, Int, Int>? = when {
            esPng(b) -> png(b)
            esGif(b) -> gif(b)
            esJpeg(b) -> jpeg(b)
            esBmp(b) -> bmp(b)
            esWebp(b) -> webp(b)
            else -> null
        }
        if (dim == null || dim.second <= 0 || dim.third <= 0) return null
        return DatosImagen(b, dim.first, dim.second, dim.third)
    }

    private fun u8(b: ByteArray, i: Int): Int = b[i].toInt() and 0xFF
    private fun be16(b: ByteArray, i: Int): Int = (u8(b, i) shl 8) or u8(b, i + 1)
    private fun le16(b: ByteArray, i: Int): Int = u8(b, i) or (u8(b, i + 1) shl 8)
    private fun le24(b: ByteArray, i: Int): Int = u8(b, i) or (u8(b, i + 1) shl 8) or (u8(b, i + 2) shl 16)

    /** Entero de 32 bits; devuelve valores negativos si el bit alto está puesto. */
    private fun be32(b: ByteArray, i: Int): Int =
        (u8(b, i) shl 24) or (u8(b, i + 1) shl 16) or (u8(b, i + 2) shl 8) or u8(b, i + 3)

    private fun le32(b: ByteArray, i: Int): Int =
        u8(b, i) or (u8(b, i + 1) shl 8) or (u8(b, i + 2) shl 16) or (u8(b, i + 3) shl 24)

    private fun empieza(b: ByteArray, vararg prefijo: Int): Boolean {
        if (b.size < prefijo.size) return false
        for (k in prefijo.indices) if (u8(b, k) != prefijo[k]) return false
        return true
    }

    private fun texto(b: ByteArray, desde: Int, valor: String): Boolean {
        if (b.size < desde + valor.length) return false
        for (k in valor.indices) if (u8(b, desde + k) != valor[k].code) return false
        return true
    }

    private fun esPng(b: ByteArray) = empieza(b, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
    private fun esGif(b: ByteArray) = texto(b, 0, "GIF87a") || texto(b, 0, "GIF89a")
    private fun esJpeg(b: ByteArray) = empieza(b, 0xFF, 0xD8, 0xFF)
    private fun esBmp(b: ByteArray) = texto(b, 0, "BM")
    private fun esWebp(b: ByteArray) = texto(b, 0, "RIFF") && texto(b, 8, "WEBP")

    private fun png(b: ByteArray): Triple<TipoImagen, Int, Int>? {
        if (b.size < 24 || !texto(b, 12, "IHDR")) return null
        val w = be32(b, 16)
        val h = be32(b, 20)
        return Triple(TipoImagen.PNG, w, h)
    }

    private fun gif(b: ByteArray): Triple<TipoImagen, Int, Int>? {
        if (b.size < 10) return null
        return Triple(TipoImagen.GIF, le16(b, 6), le16(b, 8))
    }

    private fun bmp(b: ByteArray): Triple<TipoImagen, Int, Int>? {
        if (b.size < 22) return null
        val tamanoCabecera = le32(b, 14)
        if (tamanoCabecera == 12) {
            return Triple(TipoImagen.BMP, le16(b, 18), le16(b, 20))
        }
        if (tamanoCabecera < 40 || b.size < 26) return null
        val w = le32(b, 18)
        val h = le32(b, 22)
        // Una altura negativa indica filas de arriba abajo; Int.MIN_VALUE no tiene valor absoluto.
        if (w <= 0 || h == Int.MIN_VALUE) return null
        return Triple(TipoImagen.BMP, w, if (h < 0) -h else h)
    }

    private fun jpeg(b: ByteArray): Triple<TipoImagen, Int, Int>? {
        var i = 2
        while (i < b.size) {
            if (u8(b, i) != 0xFF) return null
            while (i < b.size && u8(b, i) == 0xFF) i++
            if (i >= b.size) return null
            val marcador = u8(b, i)
            i++
            // Marcadores sin longitud: TEM, RSTn, SOI.
            if (marcador == 0x01 || marcador in 0xD0..0xD8) continue
            // EOI o inicio del escaneo antes de un SOF: no hay dimensiones.
            if (marcador == 0xD9 || marcador == 0xDA) return null
            if (i + 2 > b.size) return null
            val largo = be16(b, i)
            if (largo < 2) return null
            val esSof = marcador in 0xC0..0xCF && marcador != 0xC4 && marcador != 0xC8 && marcador != 0xCC
            if (esSof) {
                // El segmento SOF debe estar completo; si no, la cabecera está truncada.
                if (largo < 7 || i + largo > b.size) return null
                val alto = be16(b, i + 3)
                val ancho = be16(b, i + 5)
                return Triple(TipoImagen.JPEG, ancho, alto)
            }
            i += largo
        }
        return null
    }

    private fun webp(b: ByteArray): Triple<TipoImagen, Int, Int>? {
        if (b.size < 30) return null
        when {
            texto(b, 12, "VP8X") -> {
                return Triple(TipoImagen.WEBP, le24(b, 24) + 1, le24(b, 27) + 1)
            }
            texto(b, 12, "VP8L") -> {
                if (u8(b, 20) != 0x2F) return null
                val bits = le32(b, 21)
                return Triple(TipoImagen.WEBP, (bits and 0x3FFF) + 1, ((bits ushr 14) and 0x3FFF) + 1)
            }
            texto(b, 12, "VP8 ") -> {
                if (u8(b, 23) != 0x9D || u8(b, 24) != 0x01 || u8(b, 25) != 0x2A) return null
                return Triple(TipoImagen.WEBP, le16(b, 26) and 0x3FFF, le16(b, 28) and 0x3FFF)
            }
            else -> return null
        }
    }
}
