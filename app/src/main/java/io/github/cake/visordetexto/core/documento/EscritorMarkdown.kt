package io.github.cake.visordetexto.core.documento

import java.io.OutputStream

/**
 * Escritor de Markdown (CommonMark con tablas estilo GFM): UTF-8 sin BOM y saltos `\n`.
 *
 * Cada bloque se escribe seguido de una línea en blanco. No cierra la salida.
 */
class EscritorMarkdown : EscritorDocumento {
    override val formato: FormatoDocumento = FormatoDocumento.MD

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

    private fun lineas(bloque: Bloque): List<String> = when (bloque) {
        is Encabezado -> {
            val nivel = bloque.nivel.coerceIn(1, 6)
            enLineas(en(bloque.tramos, false)).mapIndexed { i, s ->
                if (i == 0) "${"#".repeat(nivel)} $s" else s
            }
        }
        is Parrafo -> enLineas(en(bloque.tramos, false))
        is Lista -> lineasLista(bloque)
        is Tabla -> lineasTabla(bloque)
        is BloqueCodigo -> lineasCodigo(bloque)
        is Imagen -> {
            val alt = bloque.textoAlternativo?.let { normalizar(it).replace('\n', ' ') }
            listOf(if (alt.isNullOrBlank()) "*[Imagen]*" else "*[Imagen: ${escapar(alt, false)}]*")
        }
        Separador -> listOf("---")
    }

    private fun enLineas(s: String): List<String> = s.split('\n')

    /** Escapa los caracteres con significado en Markdown (y `|` dentro de tablas). */
    private fun escapar(s: String, enTabla: Boolean): String {
        val sb = StringBuilder(s.length + 8)
        for (c in s) {
            if (c in "\\*_`#[]<>" || (enTabla && c == '|')) sb.append('\\')
            sb.append(c)
        }
        return sb.toString()
    }

    private fun en(tramos: List<Tramo>, enTabla: Boolean): String =
        tramos.joinToString("") { tramo(it, enTabla) }

    private fun tramo(t: Tramo, enTabla: Boolean): String {
        var texto = normalizar(t.texto)
        if (enTabla) texto = texto.replace('\n', ' ')
        if (texto.isEmpty()) return ""
        var s = if (t.monoespaciado) codigoEnLinea(texto, enTabla) else escapar(texto, enTabla)
        s = when {
            t.negrita && t.cursiva -> "***$s***"
            t.negrita -> "**$s**"
            t.cursiva -> "*$s*"
            else -> s
        }
        val enlace = t.enlace
        if (!enlace.isNullOrBlank()) s = "[$s](${destino(enlace)})"
        return s
    }

    private fun codigoEnLinea(texto: String, enTabla: Boolean): String {
        val valla = "`".repeat(rachaMaxima(texto, '`') + 1)
        val relleno = if (texto.startsWith('`') || texto.endsWith('`')) " " else ""
        val contenido = if (enTabla) texto.replace("|", "\\|") else texto
        return "$valla$relleno$contenido$relleno$valla"
    }

    private fun destino(url: String): String {
        val sb = StringBuilder()
        for (c in url) {
            when {
                c.isWhitespace() -> sb.append("%20")
                c == '\\' || c == '(' || c == ')' -> sb.append('\\').append(c)
                else -> sb.append(c)
            }
        }
        return sb.toString()
    }

    private fun rachaMaxima(s: String, car: Char): Int {
        var max = 0
        var actual = 0
        for (c in s) {
            if (c == car) {
                actual++
                if (actual > max) max = actual
            } else {
                actual = 0
            }
        }
        return max
    }

    private fun lineasCodigo(b: BloqueCodigo): List<String> {
        val texto = normalizar(b.texto).removeSuffix("\n")
        val valla = "`".repeat(maxOf(3, rachaMaxima(texto, '`') + 1))
        val info = b.lenguaje.orEmpty().filter { !it.isWhitespace() && it != '`' }
        return listOf(valla + info) + texto.split('\n') + listOf(valla)
    }

    private fun lineasLista(lista: Lista): List<String> =
        lista.elementos.flatMapIndexed { i, elemento ->
            val marcador = if (lista.ordenada) "${i + 1}. " else "- "
            val sangria = " ".repeat(marcador.length)
            val interior = mutableListOf<String>()
            elemento.bloques.forEachIndexed { j, b ->
                if (j > 0 && b !is Lista) interior.add("")
                interior.addAll(lineas(b))
            }
            if (interior.isEmpty()) {
                listOf(marcador.trimEnd())
            } else {
                interior.mapIndexed { j, s ->
                    when {
                        j == 0 -> marcador + s
                        s.isEmpty() -> s
                        else -> sangria + s
                    }
                }
            }
        }

    private fun lineasTabla(t: Tabla): List<String> {
        if (t.filas.isEmpty()) return emptyList()
        val columnas = t.filas.maxOf { it.size }
        if (columnas == 0) return emptyList()
        fun fila(celdas: List<String>): String =
            "| " + (0 until columnas).joinToString(" | ") { celdas.getOrElse(it) { "" } } + " |"

        val textos = t.filas.map { f -> f.map { en(it.tramos, true) } }
        val salida = mutableListOf<String>()
        if (t.primeraFilaEsEncabezado) {
            salida.add(fila(textos[0]))
        } else {
            // GFM exige cabecera: se escribe una fila vacía.
            salida.add(fila(emptyList()))
        }
        salida.add("| " + (0 until columnas).joinToString(" | ") { "---" } + " |")
        val cuerpo = if (t.primeraFilaEsEncabezado) textos.drop(1) else textos
        cuerpo.forEach { salida.add(fila(it)) }
        return salida
    }
}
