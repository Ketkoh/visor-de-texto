package io.github.cake.visordetexto.core.reparacion

import io.github.cake.visordetexto.core.analisis.CategoriaHallazgo
import io.github.cake.visordetexto.core.analisis.DetectorArchivo
import io.github.cake.visordetexto.core.analisis.DetectorDocumento
import io.github.cake.visordetexto.core.analisis.Gravedad
import io.github.cake.visordetexto.core.analisis.Hallazgo
import io.github.cake.visordetexto.core.analisis.muestraSegura
import io.github.cake.visordetexto.core.documento.Bloque
import io.github.cake.visordetexto.core.documento.BloqueCodigo
import io.github.cake.visordetexto.core.documento.Documento
import io.github.cake.visordetexto.core.documento.Encabezado
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.Imagen
import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.documento.Lista
import io.github.cake.visordetexto.core.documento.Parrafo
import io.github.cake.visordetexto.core.documento.Tabla
import io.github.cake.visordetexto.core.documento.Tramo
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.CodingErrorAction

private const val K16_CODIGO = "K16_MOJIBAKE"
private const val K16_MINIMO_RACHAS = 2
private const val K16_TROZO_TXT = 64 * 1024

private fun k16Hallazgo(resumen: K16Resumen): List<Hallazgo> {
    if (resumen.total < K16_MINIMO_RACHAS) return emptyList()
    val muestra = resumen.original?.let { muestraSegura("$it → ${resumen.reparado}") }
    return listOf(
        Hallazgo(
            categoria = CategoriaHallazgo.TEXTO_CAMUFLADO,
            gravedad = Gravedad.INFORMATIVO,
            codigo = K16_CODIGO,
            titulo = "Caracteres rotos que se pueden reparar",
            detalle = "El texto parece mal decodificado (por ejemplo, \"Ã©\" en lugar de \"é\"). " +
                "La opción \"Reparar caracteres\" crea una versión corregida sin tocar el archivo original.",
            muestra = muestra,
            ocurrencias = resumen.total,
        ),
    )
}

/** Avisa si el [Documento] ya leído tiene caracteres rotos por doble codificación que se pueden reparar. */
class DetectorMojibakeDocumento : DetectorDocumento {
    override val nombre: String = "Caracteres rotos"

    override fun detectar(documento: Documento): List<Hallazgo> {
        val resumen = K16Resumen()
        fun texto(t: String?) {
            if (t != null) k16Contar(t, resumen)
        }
        fun tramos(l: List<Tramo>) {
            for (t in l) k16Contar(t.texto, resumen)
        }
        texto(documento.metadatos.titulo)
        texto(documento.metadatos.autor)
        val pila = ArrayDeque<Bloque>()
        for (i in documento.bloques.indices.reversed()) pila.addLast(documento.bloques[i])
        while (pila.isNotEmpty()) {
            when (val b = pila.removeLast()) {
                is Encabezado -> tramos(b.tramos)
                is Parrafo -> tramos(b.tramos)
                is Tabla -> b.filas.forEach { fila -> fila.forEach { tramos(it.tramos) } }
                is BloqueCodigo -> texto(b.texto)
                is Imagen -> texto(b.textoAlternativo)
                is Lista -> {
                    for (e in b.elementos.reversed()) {
                        for (h in e.bloques.reversed()) pila.addLast(h)
                    }
                }
                else -> Unit
            }
        }
        return k16Hallazgo(resumen)
    }
}

/** Avisa si el archivo TXT original tiene caracteres rotos reparables. Lo lee como UTF-8 por trozos. */
class DetectorMojibakeTxt internal constructor(private val trozo: Int) : DetectorArchivo {
    constructor() : this(K16_TROZO_TXT)

    override val nombre: String = "Caracteres rotos"
    override val formatos: Set<FormatoDocumento> = setOf(FormatoDocumento.TXT)

    override fun detectar(entrada: InputStream, limites: Limites): List<Hallazgo> {
        val resumen = K16Resumen()
        try {
            val decodificador = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPLACE)
                .onUnmappableCharacter(CodingErrorAction.REPLACE)
            val lector = InputStreamReader(K16Limitada(entrada, limites.maxBytesEntrada), decodificador)
            k16Trozos(lector, trozo, { false }) { k16Contar(it, resumen) }
        } catch (e: IOException) {
            // Archivo dañado: se informa lo que se alcanzó a encontrar.
        }
        return k16Hallazgo(resumen)
    }
}

/** Entrada que entrega como máximo [max] bytes. */
private class K16Limitada(private val origen: InputStream, private var max: Long) : InputStream() {
    override fun read(): Int {
        if (max <= 0) return -1
        val b = origen.read()
        if (b >= 0) max--
        return b
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (len == 0) return 0
        if (max <= 0) return -1
        val n = origen.read(b, off, minOf(len.toLong(), max).toInt())
        if (n > 0) max -= n
        return n
    }
}
