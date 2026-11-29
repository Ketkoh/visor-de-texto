package io.github.cake.visordetexto.core

import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask

/**
 * Caché de bloques de líneas con reemplazo del menos usado recientemente (LRU). K-04b.
 *
 * - Cada bloque agrupa [lineasPorBloque] líneas consecutivas: el bloque 0 tiene las líneas
 *   1..128, el bloque 1 las 129..256, etc. Se guardan como máximo [maxBloques] bloques; al
 *   superar el máximo sale el que lleva más tiempo sin consultarse.
 * - Los bloques se obtienen con [LectorDeLineas.leerLineas]. El último bloque del archivo puede
 *   tener menos de [lineasPorBloque] líneas.
 * - Seguro para varios hilos. El cerrojo protege solo las estructuras internas y NO se mantiene
 *   durante la lectura: si dos hilos piden a la vez un bloque ausente, uno lo lee y el otro
 *   espera ese mismo resultado (una sola lectura por bloque).
 * - Un resultado vacío no se guarda (no hay nada que reutilizar). Una lectura que falla tampoco
 *   se guarda: la siguiente consulta vuelve a intentarla.
 * - [lineaSiEstaEnCache] consulta sin leer nunca de la fuente (para componer filas con el texto ya
 *   disponible); [precargar] trae de antemano los bloques que rodean a una línea (para un salto).
 * - Supone que el contenido de la fuente no cambia mientras la caché está en uso.
 */
class CacheLineas(
    private val lector: LectorDeLineas,
    val lineasPorBloque: Int = 128,
    val maxBloques: Int = 16,
) {
    init {
        require(lineasPorBloque >= 1) { "lineasPorBloque debe ser >= 1" }
        require(maxBloques >= 1) { "maxBloques debe ser >= 1" }
    }

    private val cerrojo = Any()

    // accessOrder = true: cada get() mueve la entrada al final; la más antigua queda primero.
    private val bloques = object : LinkedHashMap<Long, List<Linea>>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, List<Linea>>?): Boolean =
            size > maxBloques
    }
    private val enCurso = HashMap<Long, FutureTask<List<Linea>>>()

    /** Bloques guardados ahora (nunca supera [maxBloques]). */
    val bloquesEnCache: Int
        get() = synchronized(cerrojo) { bloques.size }

    /** La línea [numero] (desde 1), o null si el archivo no llega a ella. */
    fun linea(numero: Long): Linea? {
        require(numero >= 1L) { "las líneas se numeran desde 1" }
        val posicionGlobal = numero - 1L
        val bloque = posicionGlobal / lineasPorBloque
        val dentro = (posicionGlobal % lineasPorBloque).toInt()
        return bloque(bloque).getOrNull(dentro)
    }

    /**
     * La línea [numero] (desde 1) solo si su bloque ya está en caché. Nunca lee de la fuente ni
     * espera a una lectura en curso: devuelve null si el bloque no está o la línea no existe.
     * Consultarla cuenta como uso del bloque (lo mantiene reciente).
     */
    fun lineaSiEstaEnCache(numero: Long): Linea? {
        require(numero >= 1L) { "las líneas se numeran desde 1" }
        val posicionGlobal = numero - 1L
        val bloque = posicionGlobal / lineasPorBloque
        val dentro = (posicionGlobal % lineasPorBloque).toInt()
        val lista = synchronized(cerrojo) { bloques[bloque] }
        return lista?.getOrNull(dentro)
    }

    /**
     * Trae a la caché el bloque de [numero] y hasta [bloquesAntes] bloques anteriores y
     * [bloquesDespues] posteriores (los que existan). Primero se lee el bloque de [numero], para que
     * quede disponible aunque la precarga se interrumpa. Lee como máximo
     * bloquesAntes + bloquesDespues + 1 bloques, nunca el archivo completo; los bloques que no
     * existen (más allá del final) no se guardan.
     */
    fun precargar(numero: Long, bloquesAntes: Int = 1, bloquesDespues: Int = 1) {
        require(numero >= 1L) { "las líneas se numeran desde 1" }
        require(bloquesAntes >= 0 && bloquesDespues >= 0) { "las cantidades de bloques deben ser >= 0" }
        require(bloquesAntes + bloquesDespues + 1 <= maxBloques) { "se pide más bloques que maxBloques" }
        val central = (numero - 1L) / lineasPorBloque
        bloque(central)
        for (d in 1..maxOf(bloquesAntes, bloquesDespues)) {
            if (d <= bloquesDespues) bloque(central + d)
            if (d <= bloquesAntes && central - d >= 0L) bloque(central - d)
        }
    }

    /**
     * El bloque [indiceBloque] (desde 0), en orden de línea. Lista vacía si el archivo no llega
     * a ese bloque. No modifique la lista devuelta.
     */
    fun bloque(indiceBloque: Long): List<Linea> {
        require(indiceBloque >= 0L && indiceBloque <= (Long.MAX_VALUE - 1L) / lineasPorBloque) {
            "indiceBloque fuera de rango"
        }
        val (tarea, propietaria) = synchronized(cerrojo) {
            bloques[indiceBloque]?.let { return it }
            val existente = enCurso[indiceBloque]
            if (existente != null) {
                existente to false
            } else {
                val desde = indiceBloque * lineasPorBloque + 1L
                val nueva = FutureTask<List<Linea>> { lector.leerLineas(desde, lineasPorBloque) }
                enCurso[indiceBloque] = nueva
                nueva to true
            }
        }
        if (propietaria) {
            tarea.run() // FutureTask retiene cualquier excepción de la lectura
            synchronized(cerrojo) {
                enCurso.remove(indiceBloque)
                try {
                    val resultado = tarea.get()
                    if (resultado.isNotEmpty()) bloques[indiceBloque] = resultado
                } catch (e: ExecutionException) {
                    // No se guarda; la excepción se propaga a quienes esperan, abajo.
                }
            }
        }
        try {
            return tarea.get()
        } catch (e: ExecutionException) {
            throw e.cause ?: e
        }
    }
}