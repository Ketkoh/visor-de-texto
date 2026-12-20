package io.github.cake.visordetexto.core.documento.lectores

import io.github.cake.visordetexto.core.documento.Bloque
import io.github.cake.visordetexto.core.documento.Tramo

/** Acumula tramos fusionando los contiguos con el mismo formato. Normaliza saltos de línea a `\n`. */
internal class ConstructorTramos {
    private val tramos = ArrayList<Tramo>()

    fun agregar(texto: String, negrita: Boolean, cursiva: Boolean, enlace: String?) {
        val limpio = texto.replace("\r\n", "\n").replace('\r', '\n')
        if (limpio.isEmpty()) return
        val ultimo = tramos.lastOrNull()
        if (ultimo != null && ultimo.negrita == negrita && ultimo.cursiva == cursiva &&
            ultimo.enlace == enlace && !ultimo.monoespaciado
        ) {
            tramos[tramos.lastIndex] = ultimo.copy(texto = ultimo.texto + limpio)
        } else {
            tramos.add(Tramo(limpio, negrita, cursiva, false, enlace))
        }
    }

    fun construir(): List<Tramo> = tramos.toList()
}

/** Lista de bloques de primer nivel con tope [maximo]; al superarlo marca [truncado] y descarta. */
internal class SalidaBloques(private val maximo: Int) {
    val bloques = ArrayList<Bloque>()
    var truncado = false
        private set

    fun agregar(bloque: Bloque) {
        if (bloques.size >= maximo) truncado = true else bloques.add(bloque)
    }
}

/** Une los párrafos de una celda con "\n" entre ellos. */
internal fun unirParrafos(parrafos: List<List<Tramo>>): List<Tramo> {
    val r = ArrayList<Tramo>()
    parrafos.forEachIndexed { i, p ->
        if (i > 0) r.add(Tramo("\n"))
        r.addAll(p)
    }
    return r
}

/** Alt de una imagen que se completa cuando se lee su descripción. */
internal class AltImagen(var alt: String? = null)

/**
 * Resuelve [destino] (relativo a [carpeta], o absoluto desde la raíz si empieza por "/") a una ruta
 * normalizada dentro de un paquete ZIP. [carpeta] va sin barra final y puede ser vacía (raíz).
 * Devuelve `null` si la ruta sale de la raíz del paquete o es sospechosa (barra invertida, ":" o
 * caracteres de control), lo que también descarta destinos con esquema (http:, file:, data:).
 * K-55: función compartida por los lectores DOCX (carpeta "word") y EPUB.
 */
internal fun resolverRutaPaquete(carpeta: String, destino: String): String? {
    if (destino.isBlank() || destino.any { it == '\\' || it == ':' || it.code < 0x20 }) return null
    val partes = ArrayList<String>()
    if (!destino.startsWith("/")) {
        for (c in carpeta.split('/')) if (c.isNotEmpty()) partes.add(c)
    }
    for (p in destino.split('/')) {
        when (p) {
            "", "." -> Unit
            ".." -> {
                if (partes.isEmpty()) return null
                partes.removeAt(partes.lastIndex)
            }
            else -> partes.add(p)
        }
    }
    if (partes.isEmpty() || partes.contains("..")) return null
    return partes.joinToString("/")
}