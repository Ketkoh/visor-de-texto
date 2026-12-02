package io.github.cake.visordetexto.core.documento

import java.io.OutputStream

/**
 * Escritor de texto plano: UTF-8 sin BOM y saltos `\n`.
 *
 * Cada bloque se escribe seguido de una línea en blanco. No cierra la salida.
 */
class EscritorTxt : EscritorDocumento {
    override val formato: FormatoDocumento = FormatoDocumento.TXT

    override fun escribir(documento: Documento, salida: OutputStream) {
        val sb = StringBuilder()
        for (bloque in documento.bloques) {
            for (linea in lineas(bloque)) sb.append(linea).append('\n')
            sb.append('\n')
        }
        salida.write(sb.toString().toByteArray(Charsets.UTF_8))
        salida.flush()
    }

    private fun normalizar(s: String): String = s.replace("\r\n", "\n").replace('\r', '\n')

    private fun texto(tramos: List<Tramo>): String = normalizar(tramos.joinToString("") { it.texto })

    private fun lineas(bloque: Bloque): List<String> = when (bloque) {
        is Encabezado -> texto(bloque.tramos).split('\n')
        is Parrafo -> texto(bloque.tramos).split('\n')
        is Lista -> lineasLista(bloque)
        is Tabla -> bloque.filas.map { fila -> fila.joinToString("\t") { celda(it) } }
        is BloqueCodigo -> normalizar(bloque.texto).removeSuffix("\n").split('\n')
        is Imagen -> {
            val alt = bloque.textoAlternativo?.let { normalizar(it).replace('\n', ' ') }
            listOf(if (alt.isNullOrBlank()) "[Imagen]" else "[Imagen: $alt]")
        }
        Separador -> listOf("----")
    }

    private fun celda(c: Celda): String = texto(c.tramos).replace('\n', ' ').replace('\t', ' ')

    private fun lineasLista(lista: Lista): List<String> =
        lista.elementos.flatMapIndexed { i, elemento ->
            val marcador = if (lista.ordenada) "${i + 1}. " else "- "
            val interior = elemento.bloques.flatMap { lineas(it) }
            if (interior.isEmpty()) {
                listOf(marcador.trimEnd())
            } else {
                interior.mapIndexed { j, s ->
                    when {
                        j == 0 -> marcador + s
                        s.isEmpty() -> s
                        else -> "  $s"
                    }
                }
            }
        }
}
