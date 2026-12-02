package io.github.cake.visordetexto.android

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.text.style.UnderlineSpan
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
import io.github.cake.visordetexto.core.pdf.OpcionesPdf
import io.github.cake.visordetexto.core.pdf.paginarPdf
import java.io.OutputStream
import java.util.TreeSet
import java.util.concurrent.CancellationException

/** Resultado de [generarPdf]. */
sealed interface ResultadoGeneracionPdf {
    /** PDF escrito. [avisos] incluye los del documento y los de la generación (por ejemplo corte por límite). */
    data class Exito(val paginas: Int, val avisos: List<String>) : ResultadoGeneracionPdf

    /** No se pudo generar el PDF; [motivo] es un texto breve para el usuario. */
    data class Fallo(val motivo: String) : ResultadoGeneracionPdf
}

/**
 * Convierte un [Documento] en un PDF y lo escribe en [salida].
 *
 * La fidelidad visual NO está garantizada: ver `AVISO_FIDELIDAD_PDF`. El texto es siempre negro
 * sobre fondo blanco, sin importar el tema de la app. Los enlaces se subrayan pero no son activos.
 *
 * No cierra [salida] y nunca lanza excepciones salvo [CancellationException]. Un error de memoria
 * se devuelve como [ResultadoGeneracionPdf.Fallo]. Procesa un bloque a la vez para no retener todos
 * los diseños de texto en memoria.
 */
fun generarPdf(
    documento: Documento,
    salida: OutputStream,
    opciones: OpcionesPdf = OpcionesPdf(),
): ResultadoGeneracionPdf {
    if (opciones.maxPaginas < 1) return ResultadoGeneracionPdf.Fallo("El límite de páginas debe ser al menos 1.")
    if (opciones.anchoPt - 2 * opciones.margenPt < 50 || opciones.altoPt - 2 * opciones.margenPt < 50 ||
        opciones.margenPt < 0
    ) {
        return ResultadoGeneracionPdf.Fallo("Las medidas de página no son válidas.")
    }
    val pdf = PdfDocument()
    return try {
        val r = PdfRenderizador(pdf, opciones)
        r.renderizar(documento.bloques)
        r.terminar()
        pdf.writeTo(salida)
        salida.flush()
        val avisos = documento.avisos.map { it.detalle } + r.avisos
        ResultadoGeneracionPdf.Exito(r.paginas, avisos)
    } catch (e: CancellationException) {
        throw e
    } catch (e: OutOfMemoryError) {
        ResultadoGeneracionPdf.Fallo("No hay memoria suficiente para generar el PDF.")
    } catch (e: StackOverflowError) {
        ResultadoGeneracionPdf.Fallo("El documento es demasiado complejo para generar el PDF.")
    } catch (e: java.io.IOException) {
        ResultadoGeneracionPdf.Fallo("No se pudo escribir el PDF.")
    } catch (e: Exception) {
        ResultadoGeneracionPdf.Fallo("No se pudo generar el PDF.")
    } finally {
        try {
            pdf.close()
        } catch (_: Exception) {
        }
    }
}

/** Señal interna de que se llegó al límite de páginas. */
private class PdfLimiteAlcanzado : RuntimeException() {
    override fun fillInStackTrace(): Throwable = this
}

private const val TAM_PARRAFO = 11f
private const val TAM_CODIGO = 9.5f
private const val TAM_PIE = 9f
private const val SANGRIA_NIVEL = 18f
private const val NIVEL_MAX_SANGRIA = 8
private const val ESPACIO_BLOQUES = 6f
private const val RELLENO_CELDA = 3f
private const val ANCHO_MIN = 40f
private const val MAX_CARACTERES_BLOQUE = 200_000

private class PdfRenderizador(private val pdf: PdfDocument, private val op: OpcionesPdf) {
    val avisos = ArrayList<String>()
    var paginas = 0
        private set

    private val anchoUtil = (op.anchoPt - 2 * op.margenPt).toFloat()
    private val altoUtil = (op.altoPt - 2 * op.margenPt).toFloat()
    private val margen = op.margenPt.toFloat()

    private var pagina: PdfDocument.Page? = null
    private var canvas: Canvas? = null
    private var y = 0f
    private var recienNueva = true
    private var marcador: String? = null
    private var avisoTruncado = false

    private val pincelLinea = Paint().apply {
        color = Color.BLACK
        style = Paint.Style.STROKE
        strokeWidth = 0.5f
    }
    private val pincelFondo = Paint().apply {
        color = Color.rgb(238, 238, 238)
        style = Paint.Style.FILL
    }
    private val pincelPie = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = TAM_PIE
        textAlign = Paint.Align.CENTER
    }
    private val pincelMarcador = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = TAM_PARRAFO
    }

    init {
        abrirPagina()
    }

    private fun abrirPagina() {
        if (paginas >= op.maxPaginas) {
            avisos.add("Se alcanzó el límite de ${op.maxPaginas} páginas; el resto del documento no se incluyó.")
            throw PdfLimiteAlcanzado()
        }
        paginas++
        val info = PdfDocument.PageInfo.Builder(op.anchoPt, op.altoPt, paginas).create()
        val p = pdf.startPage(info)
        pagina = p
        canvas = p.canvas
        y = 0f
        recienNueva = true
    }

    private fun cerrarPagina() {
        val p = pagina ?: return
        val c = canvas!!
        c.drawText("Página $paginas", op.anchoPt / 2f, op.altoPt - margen / 2f + TAM_PIE / 3f, pincelPie)
        pdf.finishPage(p)
        pagina = null
        canvas = null
    }

    private fun nuevaPagina() {
        cerrarPagina()
        abrirPagina()
    }

    fun terminar() {
        cerrarPagina()
    }

    fun renderizar(bloques: List<Bloque>) {
        try {
            bloques.forEach { bloque(it, 0f, anchoUtil, 0) }
        } catch (_: PdfLimiteAlcanzado) {
            // Ya se agregó el aviso; la página abierta (si hay) se cierra en terminar().
        }
        // Si el límite saltó al abrir una página, no hay página abierta.
    }

    private fun bloque(b: Bloque, x: Float, ancho: Float, nivel: Int) {
        when (b) {
            is Encabezado -> {
                val tam = when (b.nivel) {
                    1 -> 22f
                    2 -> 18f
                    3 -> 16f
                    4 -> 14f
                    5 -> 13f
                    else -> 12f
                }
                texto(construir(b.tramos, negritaTotal = true), tam, x, ancho, false, null)
            }
            is Parrafo -> texto(construir(b.tramos, limite = true), TAM_PARRAFO, x, ancho, false, null)
            is BloqueCodigo -> texto(
                SpannableStringBuilder(limitar(b.texto)), TAM_CODIGO, x, ancho, true, Typeface.MONOSPACE,
            )
            is Imagen -> {
                val s = SpannableStringBuilder("[Imagen: ${b.textoAlternativo.orEmpty()}]")
                s.setSpan(StyleSpan(Typeface.ITALIC), 0, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                s.setSpan(ForegroundColorSpan(Color.GRAY), 0, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                texto(s, TAM_PARRAFO, x, ancho, false, null)
            }
            Separador -> {
                aseguraEspacio(ESPACIO_BLOQUES)
                val yy = y + ESPACIO_BLOQUES / 2f
                canvas!!.drawLine(margen + x, margen + yy, margen + x + ancho, margen + yy, pincelLinea)
                y += ESPACIO_BLOQUES
                recienNueva = false
            }
            is Lista -> lista(b, x, ancho, nivel)
            is Tabla -> tabla(b, x, ancho)
        }
        if (b !is Lista) espaciar()
    }

    private fun espaciar() {
        y += ESPACIO_BLOQUES
    }

    private fun aseguraEspacio(h: Float) {
        if (y + h > altoUtil && y > 0f) nuevaPagina()
    }

    private fun lista(l: Lista, x: Float, ancho: Float, nivel: Int) {
        // Sangría según el marcador más ancho del nivel (por ejemplo "100."), mínimo 18 pt.
        val masAncho = if (l.ordenada) "${l.elementos.size}." else "•"
        val sangria = (pincelMarcador.measureText(masAncho) + 4f).coerceAtLeast(SANGRIA_NIVEL)
        val xContenido = x + sangria
        val anchoContenido = (ancho - sangria).coerceAtLeast(ANCHO_MIN)
        // La sangría de las listas anidadas se acota: pasado NIVEL_MAX_SANGRIA ya no crece.
        val xAnidada = if (nivel < NIVEL_MAX_SANGRIA) xContenido else x
        val anchoAnidada = if (nivel < NIVEL_MAX_SANGRIA) anchoContenido else ancho
        l.elementos.forEachIndexed { i, el ->
            marcador = if (l.ordenada) "${i + 1}." else "•"
            marcadorX = x
            for (b in el.bloques) {
                // Si el primer bloque no es texto, el marcador va en su propia línea.
                if (marcador != null && (b is Tabla || b is Separador || b is Lista)) marcadorPropio(xContenido, anchoContenido)
                if (b is Lista) bloque(b, xAnidada, anchoAnidada, nivel + 1) else bloque(b, xContenido, anchoContenido, nivel)
            }
            if (marcador != null) marcadorPropio(xContenido, anchoContenido)
        }
        espaciar()
    }

    private fun marcadorPropio(xContenido: Float, ancho: Float) {
        val m = marcador ?: return
        marcador = null
        texto(SpannableStringBuilder(m), TAM_PARRAFO, marcadorX, ancho + (xContenido - marcadorX), false, null)
    }
    private var marcadorX = 0f
    private fun avisarTruncado() {
        if (!avisoTruncado) {
            avisoTruncado = true
            avisos.add("Se encontró un bloque truncado: tenía más de $MAX_CARACTERES_BLOQUE caracteres y se cortó.")
        }
    }

    private fun limitar(s: String): String {
        if (s.length <= MAX_CARACTERES_BLOQUE) return s
        avisarTruncado()
        return s.substring(0, MAX_CARACTERES_BLOQUE)
    }

    private fun construir(tramos: List<Tramo>, negritaTotal: Boolean = false, limite: Boolean = false): SpannableStringBuilder {
        val sb = SpannableStringBuilder()
        for (t0 in tramos) {
            if (t0.texto.isEmpty()) continue
            var t = t0
            if (limite) {
                val resto = MAX_CARACTERES_BLOQUE - sb.length
                if (resto <= 0) {
                    avisarTruncado()
                    break
                }
                if (t0.texto.length > resto) {
                    avisarTruncado()
                    t = t0.copy(texto = t0.texto.substring(0, resto))
                }
            }
            val ini = sb.length
            sb.append(t.texto)
            val fin = sb.length
            val negrita = t.negrita || negritaTotal
            val estilo = when {
                negrita && t.cursiva -> Typeface.BOLD_ITALIC
                negrita -> Typeface.BOLD
                t.cursiva -> Typeface.ITALIC
                else -> Typeface.NORMAL
            }
            if (estilo != Typeface.NORMAL) sb.setSpan(StyleSpan(estilo), ini, fin, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (t.monoespaciado) sb.setSpan(TypefaceSpan("monospace"), ini, fin, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (t.enlace != null) {
                // Solo se marca visualmente; la URL no se convierte en enlace activo.
                sb.setSpan(UnderlineSpan(), ini, fin, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                sb.setSpan(ForegroundColorSpan(Color.rgb(0, 0, 187)), ini, fin, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        return sb
    }

    private fun crearLayout(s: CharSequence, tam: Float, ancho: Float, tipo: Typeface?): StaticLayout {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = tam
            if (tipo != null) typeface = tipo
        }
        return StaticLayout.Builder.obtain(s, 0, s.length, paint, ancho.toInt().coerceAtLeast(1))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1f)
            .setIncludePad(false)
            .build()
    }

    private fun alturas(l: StaticLayout): List<Float> =
        List(l.lineCount) { (l.getLineTop(it + 1) - l.getLineTop(it)).toFloat() }

    /**
     * Reparte [altos] en páginas con [paginarPdf] y llama a [dibujar] por cada rango no vacío con el
     * y (relativo al margen) donde empieza.
     */
    private fun colocar(altos: List<Float>, dibujar: (IntRange, Float) -> Unit) {
        val rangos = paginarPdf(altos, altoUtil, y)
        rangos.forEachIndexed { k, r ->
            if (r.isEmpty()) {
                nuevaPagina()
                return@forEachIndexed
            }
            if (k > 0 && !recienNueva) nuevaPagina()
            val yTop = y
            dibujar(r, yTop)
            var suma = 0f
            for (i in r) suma += altos[i]
            y += suma
            recienNueva = false
        }
    }

    private fun texto(s: CharSequence, tam: Float, x: Float, ancho: Float, fondo: Boolean, tipo: Typeface?) {
        val relleno = if (fondo) 4f else 0f
        val layout = crearLayout(s, tam, (ancho - 2 * relleno).coerceAtLeast(ANCHO_MIN), tipo)
        colocar(alturas(layout)) { r, yTop ->
            val c = canvas!!
            val arriba = layout.getLineTop(r.first)
            val abajo = layout.getLineTop(r.last + 1)
            val h = (abajo - arriba).toFloat()
            if (fondo) c.drawRect(margen + x, margen + yTop, margen + x + ancho, margen + yTop + h, pincelFondo)
            c.save()
            c.clipRect(margen + x, margen + yTop, margen + x + ancho, margen + yTop + h)
            c.translate(margen + x + relleno, margen + yTop - arriba)
            layout.draw(c)
            c.restore()
            marcador?.let {
                val base = margen + yTop + (layout.getLineBaseline(r.first) - arriba)
                c.drawText(it, margen + marcadorX, base, pincelMarcador)
                marcador = null
            }
        }
    }

    private fun tabla(t: Tabla, x: Float, ancho: Float) {
        val columnas = t.filas.maxOfOrNull { it.size } ?: 0
        if (columnas == 0) return
        val anchoCol = ancho / columnas
        val anchoTexto = (anchoCol - 2 * RELLENO_CELDA).coerceAtLeast(10f)
        t.filas.forEachIndexed { fi, fila ->
            // Filas irregulares: las celdas que faltan se rellenan con texto vacío.
            val layouts = List(columnas) { c ->
                val tramos = fila.getOrNull(c)?.tramos.orEmpty()
                crearLayout(construir(tramos, negritaTotal = t.primeraFilaEsEncabezado && fi == 0), TAM_PARRAFO, anchoTexto, null)
            }
            // Cortes verticales posibles: los bordes de línea de todas las celdas.
            val cortes = TreeSet<Int>()
            cortes.add(0)
            for (l in layouts) for (i in 0..l.lineCount) cortes.add(l.getLineTop(i))
            val lista = cortes.toList()
            if (lista.size < 2) return@forEachIndexed
            val altos = ArrayList<Float>(lista.size - 1)
            for (i in 0 until lista.size - 1) altos.add((lista[i + 1] - lista[i]).toFloat())
            altos[0] = altos[0] + RELLENO_CELDA
            altos[altos.size - 1] = altos[altos.size - 1] + RELLENO_CELDA
            val total = altos.sum()

            fun dibujarBanda(r: IntRange, yTop: Float) {
                val c = canvas!!
                val cIni = lista[r.first]
                val cFin = lista[r.last + 1]
                val arriba = if (r.first == 0) RELLENO_CELDA else 0f
                val abajo = if (r.last == altos.size - 1) RELLENO_CELDA else 0f
                val h = (cFin - cIni) + arriba + abajo
                for (col in 0 until columnas) {
                    val cx = margen + x + col * anchoCol
                    c.drawRect(cx, margen + yTop, cx + anchoCol, margen + yTop + h, pincelLinea)
                    c.save()
                    c.clipRect(cx + RELLENO_CELDA, margen + yTop + arriba, cx + anchoCol - RELLENO_CELDA, margen + yTop + arriba + (cFin - cIni))
                    c.translate(cx + RELLENO_CELDA, margen + yTop + arriba - cIni)
                    layouts[col].draw(c)
                    c.restore()
                }
            }

            if (y + total <= altoUtil || total <= altoUtil) {
                // La fila entera cabe (aquí o en una página nueva): no se parte.
                if (y + total > altoUtil && y > 0f) nuevaPagina()
                dibujarBanda(0..altos.size - 1, y)
                y += total
                recienNueva = false
            } else {
                // Una sola fila no cabe en una página: se parte por líneas.
                colocar(altos) { r, yTop -> dibujarBanda(r, yTop) }
            }
        }
    }
}
