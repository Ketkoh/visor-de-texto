package io.github.cake.visordetexto.core.narrador

import io.github.cake.visordetexto.core.documento.Bloque
import io.github.cake.visordetexto.core.documento.BloqueCodigo
import io.github.cake.visordetexto.core.documento.Documento
import io.github.cake.visordetexto.core.documento.ElementoLista
import io.github.cake.visordetexto.core.documento.Encabezado
import io.github.cake.visordetexto.core.documento.Imagen
import io.github.cake.visordetexto.core.documento.Lista
import io.github.cake.visordetexto.core.documento.Parrafo
import io.github.cake.visordetexto.core.documento.Separador
import io.github.cake.visordetexto.core.documento.Tabla
import io.github.cake.visordetexto.core.documento.Tramo

/**
 * Frase o trozo de texto listo para entregar a la voz del sistema (K-23).
 *
 * @property indice posición del fragmento dentro de la lista narrada, desde 0.
 * @property texto texto limpio de caracteres invisibles, de largo acotado.
 * @property indiceBloque posición del bloque de origen en `documento.bloques`; en texto plano,
 * el número de la primera línea del párrafo.
 */
data class FragmentoNarracion(val indice: Int, val texto: String, val indiceBloque: Int)

/**
 * Convierte un [Documento] o líneas de texto en fragmentos para leer en voz alta (K-23).
 *
 * Kotlin puro: no usa `android.*`. Los recorridos son iterativos (la profundidad de las listas no
 * consume pila) y ningún fragmento supera el máximo pedido. Los caracteres invisibles, de
 * bidireccionalidad y de control se quitan antes de entregar el texto a la voz.
 */
object FragmentadorNarracion {

    private const val MAX_FILAS_TABLA = 200
    private const val MIN_CARACTERES = 16

    /**
     * Fragmenta [doc] en el orden de lectura.
     *
     * @param maxCaracteres largo máximo de cada fragmento (el límite de TextToSpeech es 4000).
     */
    fun desdeDocumento(doc: Documento, maxCaracteres: Int = 3500): List<FragmentoNarracion> {
        val salida = SalidaFragmentos(maxCaracteres.coerceAtLeast(MIN_CARACTERES), Int.MAX_VALUE)
        for ((i, bloque) in doc.bloques.withIndex()) {
            agregarBloque(bloque, i, salida)
        }
        return salida.lista
    }

    /**
     * Fragmenta líneas de texto plano con su número de línea.
     *
     * Las líneas vacías separan párrafos; las líneas seguidas de un mismo párrafo se unen con un
     * espacio. [FragmentoNarracion.indiceBloque] es el número de la primera línea del párrafo.
     * Se detiene al llegar a [maxFragmentos].
     */
    fun desdeLineas(
        lineas: Sequence<Pair<Long, String>>,
        maxCaracteres: Int = 3500,
        maxFragmentos: Int = 2000,
    ): List<FragmentoNarracion> {
        val max = maxCaracteres.coerceAtLeast(MIN_CARACTERES)
        val salida = SalidaFragmentos(max, maxFragmentos.coerceAtLeast(0))
        val acumulado = StringBuilder()
        var lineaInicio = 0L

        fun vaciar() {
            if (acumulado.isNotEmpty()) {
                salida.agregar(acumulado.toString(), lineaInicio.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt())
                acumulado.setLength(0)
            }
        }

        for ((numero, linea) in lineas) {
            if (salida.lleno) break
            val limpia = limpiar(linea)
            if (limpia.isEmpty()) {
                vaciar()
                continue
            }
            if (acumulado.isEmpty()) lineaInicio = numero else acumulado.append(' ')
            acumulado.append(limpia)
            // Un párrafo gigante sin líneas vacías no debe crecer sin límite en memoria.
            if (acumulado.length >= max) vaciar()
        }
        vaciar()
        return salida.lista
    }

    /**
     * Quita caracteres invisibles, de formato (incluida la bidireccionalidad), de control, de uso
     * privado, sin asignar y sustitutos sueltos. Los saltos y las separaciones pasan a un espacio y
     * los espacios repetidos se colapsan. Conserva tildes, la ñ y los emojis.
     */
    internal fun limpiar(texto: String): String {
        val sb = StringBuilder(texto.length)
        var ultimoEspacio = true
        var i = 0
        while (i < texto.length) {
            val cp = texto.codePointAt(i)
            i += Character.charCount(cp)
            val esEspacio = when (cp) {
                '\n'.code, '\r'.code, '\t'.code -> true
                else -> when (Character.getType(cp).toByte()) {
                    Character.SPACE_SEPARATOR, Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR -> true
                    else -> false
                }
            }
            if (esEspacio) {
                if (!ultimoEspacio) sb.append(' ')
                ultimoEspacio = true
                continue
            }
            when (Character.getType(cp).toByte()) {
                Character.FORMAT, Character.CONTROL, Character.PRIVATE_USE,
                Character.SURROGATE, Character.UNASSIGNED -> continue
            }
            sb.appendCodePoint(cp)
            ultimoEspacio = false
        }
        if (sb.isNotEmpty() && sb[sb.length - 1] == ' ') sb.setLength(sb.length - 1)
        return sb.toString()
    }

    /** Acumula fragmentos numerados, cortando cada texto largo en trozos de a lo más [max]. */
    private class SalidaFragmentos(val max: Int, val tope: Int) {
        val lista = ArrayList<FragmentoNarracion>()
        val lleno: Boolean get() = lista.size >= tope

        /** Agrega [textoLimpio] (ya limpio) partido según el límite; ignora textos vacíos. */
        fun agregar(textoLimpio: String, indiceBloque: Int) {
            if (textoLimpio.isEmpty()) return
            for (trozo in partir(textoLimpio, max)) {
                if (lleno) return
                lista.add(FragmentoNarracion(lista.size, trozo, indiceBloque))
            }
        }
    }

    private fun texto(tramos: List<Tramo>): String {
        val sb = StringBuilder()
        for (t in tramos) sb.append(t.texto)
        return limpiar(sb.toString())
    }

    /** Texto limpio de un bloque que no es lista, para usarlo dentro de un elemento de lista. */
    private fun textoSimple(b: Bloque): String = when (b) {
        is Parrafo -> texto(b.tramos)
        is Encabezado -> texto(b.tramos)
        is BloqueCodigo -> limpiar(b.texto)
        is Imagen -> limpiar(b.textoAlternativo.orEmpty())
        is Tabla -> b.filas.joinToString("; ") { fila -> fila.joinToString(", ") { texto(it.tramos) } }
            .let { limpiar(it) }
        is Lista, Separador -> ""
    }

    private fun agregarBloque(b: Bloque, indiceBloque: Int, salida: SalidaFragmentos) {
        when (b) {
            is Encabezado -> salida.agregar(texto(b.tramos), indiceBloque)
            is Parrafo -> salida.agregar(texto(b.tramos), indiceBloque)
            is Lista -> agregarLista(b, indiceBloque, salida)
            is Tabla -> agregarTabla(b, indiceBloque, salida)
            is BloqueCodigo -> {
                val cuerpo = limpiar(b.texto)
                salida.agregar(if (cuerpo.isEmpty()) "Bloque de código." else "Bloque de código. $cuerpo", indiceBloque)
            }
            is Imagen -> {
                val alt = limpiar(b.textoAlternativo.orEmpty())
                salida.agregar(if (alt.isEmpty()) "Imagen sin descripción" else "Imagen: $alt", indiceBloque)
            }
            Separador -> Unit
        }
    }

    /** Marco de recorrido de una lista: sus elementos y cuántos se han visitado. */
    private class MarcoLista(val elementos: Iterator<ElementoLista>) {
        var numero = 0
    }

    private fun agregarLista(raiz: Lista, indiceBloque: Int, salida: SalidaFragmentos) {
        val pila = ArrayDeque<MarcoLista>()
        pila.addLast(MarcoLista(raiz.elementos.iterator()))
        while (pila.isNotEmpty()) {
            val marco = pila.last()
            if (!marco.elementos.hasNext()) {
                pila.removeLast()
                continue
            }
            val elemento = marco.elementos.next()
            marco.numero++
            val partes = ArrayList<String>()
            val anidadas = ArrayList<Lista>()
            for (hijo in elemento.bloques) {
                if (hijo is Lista) anidadas.add(hijo) else textoSimple(hijo).takeIf { it.isNotEmpty() }?.let(partes::add)
            }
            if (partes.isNotEmpty()) {
                salida.agregar("Elemento ${marco.numero}: ${partes.joinToString(" ")}", indiceBloque)
            }
            // Las anidadas se apilan al revés para que la primera se lea primero.
            for (k in anidadas.indices.reversed()) pila.addLast(MarcoLista(anidadas[k].elementos.iterator()))
            if (salida.lleno) return
        }
    }

    private fun agregarTabla(t: Tabla, indiceBloque: Int, salida: SalidaFragmentos) {
        if (t.filas.isEmpty()) return
        val visibles = minOf(t.filas.size, MAX_FILAS_TABLA)
        for (i in 0 until visibles) {
            val celdas = t.filas[i].map { texto(it.tramos) }.filter { it.isNotEmpty() }
            val cuerpo = "Fila ${i + 1}: ${celdas.joinToString("; ")}."
            salida.agregar(if (i == 0) "Tabla. $cuerpo" else cuerpo, indiceBloque)
        }
        val restantes = t.filas.size - visibles
        if (restantes > 0) salida.agregar("La tabla continúa con $restantes filas más.", indiceBloque)
    }

    /**
     * Parte [texto] (ya limpio) en trozos de a lo más [max] caracteres. Prefiere fin de oración,
     * luego coma o punto y coma, luego espacio y, al final, corta a la fuerza sin partir un par
     * sustituto. Es iterativa.
     */
    internal fun partir(texto: String, max: Int): List<String> {
        if (texto.length <= max) return if (texto.isEmpty()) emptyList() else listOf(texto)
        val trozos = ArrayList<String>()
        var pos = 0
        val n = texto.length
        while (pos < n) {
            while (pos < n && texto[pos] == ' ') pos++
            if (pos >= n) break
            if (n - pos <= max) {
                trozos.add(texto.substring(pos, n).trimEnd())
                break
            }
            val limite = pos + max
            val corte = buscarCorte(texto, pos, limite)
            val trozo = texto.substring(pos, corte).trimEnd()
            if (trozo.isNotEmpty()) trozos.add(trozo)
            pos = corte
        }
        return trozos
    }

    /** Devuelve el fin exclusivo del trozo que empieza en [pos], con corte en (pos, limite]. */
    private fun buscarCorte(t: String, pos: Int, limite: Int): Int {
        // Fin de oración: el corte queda después del signo; lo que sigue es un espacio.
        var c = limite
        while (c > pos) {
            val signo = t[c - 1]
            if ((signo == '.' || signo == '?' || signo == '!' || signo == '…') && (c >= t.length || t[c] == ' ')) return c
            c--
        }
        c = limite
        while (c > pos) {
            val signo = t[c - 1]
            if ((signo == ',' || signo == ';') && (c >= t.length || t[c] == ' ')) return c
            c--
        }
        c = limite
        while (c > pos) {
            if (t[c - 1] == ' ' || (c < t.length && t[c] == ' ')) return c
            c--
        }
        // A la fuerza, sin partir un par sustituto.
        var fin = limite
        if (fin < t.length && fin > pos + 1 && Character.isHighSurrogate(t[fin - 1]) && Character.isLowSurrogate(t[fin])) fin--
        return fin
    }
}
