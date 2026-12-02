package io.github.cake.visordetexto.core.pdf

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sqrt

/** Motivos por los que un PDF no se puede abrir o mostrar (K-13). */
enum class ErrorPdf {
    /** El PDF está protegido con contraseña. */
    CIFRADO,

    /** El archivo está dañado o no es un PDF legible. */
    DANADO,

    /** El origen no admite acceso aleatorio (no es "buscable"). */
    NO_BUSCABLE,
}

/**
 * Calcula el tamaño en píxeles del bitmap donde se dibuja una página.
 *
 * Escala la página al [anchoDestinoPx] manteniendo la proporción. Si el resultado supera [maxLadoPx]
 * en algún lado, o [maxBytes] (4 bytes por píxel), reduce ambos lados con la misma proporción.
 * Nunca devuelve menos de 1x1. Medidas de página no positivas se tratan como 1 punto.
 *
 * @return par (ancho, alto) en píxeles.
 */
fun tamanoBitmap(
    anchoPaginaPt: Int,
    altoPaginaPt: Int,
    anchoDestinoPx: Int,
    maxLadoPx: Int = 4096,
    maxBytes: Long = 32L * 1024 * 1024,
): Pair<Int, Int> {
    val pw = max(anchoPaginaPt, 1).toDouble()
    val ph = max(altoPaginaPt, 1).toDouble()
    val limiteLado = max(maxLadoPx, 1).toDouble()
    val limiteBytes = max(maxBytes, 4L).toDouble()

    var w = max(anchoDestinoPx, 1).toDouble()
    var h = w * ph / pw

    val lado = max(w, h)
    if (lado > limiteLado) {
        val f = limiteLado / lado
        w *= f
        h *= f
    }
    if (w * h * 4.0 > limiteBytes) {
        val f = sqrt(limiteBytes / (w * h * 4.0))
        w *= f
        h *= f
    }

    var wi = max(floor(w).toInt(), 1)
    var hi = max(floor(h).toInt(), 1)
    // Salvaguarda ante redondeos de coma flotante: nunca superar los topes (salvo el mínimo 1x1).
    while ((wi > 1 || hi > 1) &&
        (max(wi, hi) > limiteLado.toInt() || wi.toLong() * hi * 4L > limiteBytes.toLong())
    ) {
        if (wi > 1) wi--
        if (hi > 1) hi--
    }
    return wi to hi
}

/**
 * Caché LRU mínima (no segura para hilos por sí sola; se sincroniza internamente).
 *
 * Al superar la [capacidad] desaloja el elemento menos usado. [alDesalojar] se invoca exactamente
 * una vez por cada valor que sale de la caché (por desalojo, reemplazo de la clave o [limpiar]),
 * por ejemplo para reciclar un bitmap.
 */
class CacheLru<K, V>(capacidad: Int) {
    val capacidad: Int = max(capacidad, 1)

    /** Callback invocado con cada valor que deja la caché. */
    var alDesalojar: (V) -> Unit = {}

    private val mapa = LinkedHashMap<K, V>(16, 0.75f, true)

    /** Devuelve el valor y lo marca como el más reciente, o null si no está. */
    fun obtener(clave: K): V? = synchronized(mapa) { mapa[clave] }

    /** Inserta o reemplaza. Si el valor anterior es otra instancia, se desaloja. */
    fun poner(clave: K, valor: V) {
        val salientes = ArrayList<V>(2)
        synchronized(mapa) {
            val previo = mapa.put(clave, valor)
            if (previo != null && previo !== valor) salientes.add(previo)
            while (mapa.size > capacidad) {
                val it = mapa.entries.iterator()
                val menosUsado = it.next()
                salientes.add(menosUsado.value)
                it.remove()
            }
        }
        salientes.forEach(alDesalojar)
    }

    /** Cantidad de elementos actuales. */
    val tamano: Int get() = synchronized(mapa) { mapa.size }

    /** Vacía la caché notificando cada valor una vez. */
    fun limpiar() {
        val salientes = synchronized(mapa) {
            val l = ArrayList(mapa.values)
            mapa.clear()
            l
        }
        salientes.forEach(alDesalojar)
    }
}
