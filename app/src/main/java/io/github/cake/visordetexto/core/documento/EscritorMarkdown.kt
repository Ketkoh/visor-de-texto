package io.github.cake.visordetexto.core.documento

import java.io.OutputStream

/**
 * Escritor de Markdown (CommonMark con tablas estilo GFM): UTF-8 sin BOM y saltos `\n`.
 *
 * Cada bloque se escribe seguido de una línea en blanco. No cierra la salida.
 *
 * Limitación conocida: la cursiva y la negrita de tramos vecinos pegadas a una palabra no siempre
 * se interpretan. Con `**a**` + `_b_` + `c` se escribe `**a**_b_c`, y con `x` + `_b_` + `**a**`
 * se escribe `x_b_**a**`; en ambos casos CommonMark deja los guiones bajos como texto literal
 * (no abre ni cierra cursiva dentro de una palabra). No se corrige en esta tarjeta.
 */
class EscritorMarkdown : EscritorDocumento {
    override val formato: FormatoDocumento = FormatoDocumento.MD

    override fun escribir(documento: Documento, salida: OutputStream) {
        val sb = StringBuilder()
        var anterior: Bloque? = null
        for (bloque in documento.bloques) {
            // Dos listas seguidas se fundirían en una: se separan con un comentario HTML.
            if (anterior is Lista && bloque is Lista) sb.append("<!-- -->\n\n")
            for (linea in lineas(bloque)) sb.append(linea).append('\n')
            sb.append('\n')
            anterior = bloque
        }
        salida.write(sb.toString().toByteArray(Charsets.UTF_8))
        salida.flush()
    }

    private fun normalizar(s: String): String = s.replace("\r\n", "\n").replace('\r', '\n')

    private fun lineas(bloque: Bloque): List<String> = when (bloque) {
        is Encabezado -> {
            val nivel = bloque.nivel.coerceIn(1, 6)
            // Un encabezado ocupa una sola línea: los saltos pasan a espacios.
            listOf("${"#".repeat(nivel)} ${en(bloque.tramos, false, false).replace('\n', ' ')}")
        }
        is Parrafo -> enLineas(en(bloque.tramos, false, true))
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
            if (c in "\\*_`#[]<>&~" || (enTabla && c == '|')) sb.append('\\')
            sb.append(c)
        }
        return sb.toString()
    }

    private fun mismoEstilo(a: Tramo, b: Tramo): Boolean =
        a.negrita == b.negrita && a.cursiva == b.cursiva &&
            a.monoespaciado == b.monoespaciado && a.enlace == b.enlace

    /** Normaliza saltos, quita estilo a los tramos solo con espacios y fusiona vecinos con igual estilo. */
    private fun prepararTramos(tramos: List<Tramo>, enTabla: Boolean): List<Tramo> {
        val res = mutableListOf<Tramo>()
        for (original in tramos) {
            var texto = normalizar(original.texto)
            if (enTabla) texto = texto.replace('\n', ' ')
            if (texto.isEmpty()) continue
            val t = if (texto.isBlank()) Tramo(texto) else original.copy(texto = texto)
            val ultimo = res.lastOrNull()
            if (ultimo != null && mismoEstilo(ultimo, t)) {
                res[res.size - 1] = ultimo.copy(texto = ultimo.texto + t.texto)
            } else {
                res.add(t)
            }
        }
        return res
    }

    /**
     * Convierte tramos a Markdown en línea. Con [inicioLinea] se eliminan los espacios iniciales de
     * cada línea y se escapan los marcadores de bloque (`-`, `+`, `=`, `1.`, `1)`) para que el
     * texto no se interprete como lista, regla, encabezado o código.
     */
    private fun en(tramos: List<Tramo>, enTabla: Boolean, inicioLinea: Boolean): String {
        val lista = prepararTramos(tramos, enTabla)
        val s = lista.indices.joinToString("") { tramo(lista, it, enTabla) }
        return if (inicioLinea) escaparInicios(s) else s
    }

    private val inicioNumerado = Regex("^(\\d{1,9})([.)])")

    private fun escaparInicios(s: String): String = s.split('\n').joinToString("\n") { linea ->
        val l = linea.trim(' ', '\t')
        when {
            l.isEmpty() -> l
            l[0] in "-+=" -> "\\$l"
            else -> inicioNumerado.replace(l) { "${it.groupValues[1]}\\${it.groupValues[2]}" }
        }
    }

    private fun tramo(lista: List<Tramo>, i: Int, enTabla: Boolean): String {
        val t = lista[i]
        if (!t.negrita && !t.cursiva && !t.monoespaciado && t.enlace.isNullOrBlank()) {
            return escapar(t.texto, enTabla)
        }
        // Los espacios de los bordes quedan fuera de los delimitadores.
        val inicio = t.texto.takeWhile { it.isWhitespace() }
        val fin = t.texto.takeLastWhile { it.isWhitespace() }
        val nucleo = t.texto.trim()
        // En código en línea los saltos pasan a espacio (CommonMark hace lo mismo al mostrarlos);
        // así ninguna línea interna empieza con un marcador y no hace falta escaparlo.
        var s = if (t.monoespaciado) {
            codigoEnLinea(nucleo.replace('\n', ' '), enTabla)
        } else {
            escapar(nucleo, enTabla)
        }
        // Cursiva pegada a una negrita vecina: se usa `_` para que `**a**` y `_b_` no se mezclen.
        val vecinaNegrita = lista.getOrNull(i - 1)?.negrita == true || lista.getOrNull(i + 1)?.negrita == true
        val delimCursiva = if (!t.negrita && vecinaNegrita) "_" else "*"
        s = when {
            t.negrita && t.cursiva -> "***$s***"
            t.negrita -> "**$s**"
            t.cursiva -> "$delimCursiva$s$delimCursiva"
            else -> s
        }
        val enlace = t.enlace
        if (!enlace.isNullOrBlank()) s = "[$s](${destino(enlace)})"
        return inicio + s + fin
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
                c == '<' -> sb.append("%3C")
                c == '>' -> sb.append("%3E")
                c == '\\' || c == '(' || c == ')' || c == '&' -> sb.append('\\').append(c)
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
                val previo = elemento.bloques.getOrNull(j - 1)
                if (j > 0 && b !is Lista) interior.add("")
                if (previo is Lista && b is Lista) {
                    interior.add("")
                    interior.add("<!-- -->")
                    interior.add("")
                }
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

        val textos = t.filas.map { f -> f.map { en(it.tramos, true, true) } }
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
