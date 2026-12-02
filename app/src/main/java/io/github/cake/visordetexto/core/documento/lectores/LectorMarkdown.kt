package io.github.cake.visordetexto.core.documento.lectores

import io.github.cake.visordetexto.core.documento.Aviso
import io.github.cake.visordetexto.core.documento.Bloque
import io.github.cake.visordetexto.core.documento.BloqueCodigo
import io.github.cake.visordetexto.core.documento.CodigoAviso
import io.github.cake.visordetexto.core.documento.CodigoError
import io.github.cake.visordetexto.core.documento.Documento
import io.github.cake.visordetexto.core.documento.ElementoLista
import io.github.cake.visordetexto.core.documento.Encabezado
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.Imagen
import io.github.cake.visordetexto.core.documento.LectorDocumento
import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.documento.Lista
import io.github.cake.visordetexto.core.documento.Metadatos
import io.github.cake.visordetexto.core.documento.Parrafo
import io.github.cake.visordetexto.core.documento.ResultadoLectura
import io.github.cake.visordetexto.core.documento.Separador
import io.github.cake.visordetexto.core.documento.Tramo
import java.io.InputStream
import org.commonmark.node.BlockQuote
import org.commonmark.node.BulletList
import org.commonmark.node.Code
import org.commonmark.node.Emphasis
import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.HardLineBreak
import org.commonmark.node.Heading
import org.commonmark.node.HtmlBlock
import org.commonmark.node.HtmlInline
import org.commonmark.node.Image
import org.commonmark.node.IndentedCodeBlock
import org.commonmark.node.Link
import org.commonmark.node.ListItem
import org.commonmark.node.Node
import org.commonmark.node.OrderedList
import org.commonmark.node.Paragraph
import org.commonmark.node.SoftLineBreak
import org.commonmark.node.StrongEmphasis
import org.commonmark.node.Text
import org.commonmark.node.ThematicBreak
import org.commonmark.parser.Parser

/**
 * Lector de Markdown (CommonMark sin extensiones) que produce bloques del [Documento].
 *
 * Las citas y el HTML se simplifican y emiten un aviso. Las tablas GFM salen como párrafo.
 */
class LectorMarkdown : LectorDocumento {
    override val formatos: Set<FormatoDocumento> = setOf(FormatoDocumento.MD)

    override fun leer(entrada: InputStream, limites: Limites): ResultadoLectura =
        protegido { leerInterno(entrada, limites) }

    private fun leerInterno(entrada: InputStream, limites: Limites): ResultadoLectura {
        val texto = when (val r = leerTexto(entrada, limites)) {
            is ResultadoTexto.Fallo -> return r.error
            is ResultadoTexto.Texto -> r.texto
        }
        return try {
            val raiz = Parser.builder().build().parse(texto)
            val conv = Conversor(limites.maxProfundidad)
            var bloques = conv.bloques(raiz, 0)
            val avisos = conv.avisos()
            if (bloques.size > limites.maxBloques) {
                bloques = bloques.take(limites.maxBloques)
                avisos.add(Aviso(CodigoAviso.LIMITE_ALCANZADO, "se cortó en ${limites.maxBloques} bloques"))
            }
            val titulo = bloques.filterIsInstance<Encabezado>().firstOrNull { it.nivel == 1 }
                ?.tramos?.joinToString("") { it.texto }
            ResultadoLectura.Exito(Documento(Metadatos(FormatoDocumento.MD, titulo), bloques, avisos))
        } catch (e: LimiteProfundidad) {
            ResultadoLectura.Error(CodigoError.LIMITE_EXCEDIDO, "anidamiento mayor que ${limites.maxProfundidad}")
        } catch (e: StackOverflowError) {
            ResultadoLectura.Error(CodigoError.LIMITE_EXCEDIDO, "anidamiento demasiado profundo")
        }
    }

    private class LimiteProfundidad : Exception()

    private class Conversor(val maxProfundidad: Int) {
        private var avisoCita = false
        private var avisoHtml = false

        fun avisos(): MutableList<Aviso> {
            val l = mutableListOf<Aviso>()
            if (avisoCita) l.add(Aviso(CodigoAviso.ESTILO_SIMPLIFICADO, "cita en bloque simplificada"))
            if (avisoHtml) l.add(Aviso(CodigoAviso.ESTILO_SIMPLIFICADO, "HTML mostrado como texto"))
            return l
        }

        fun bloques(padre: Node, profundidad: Int): List<Bloque> {
            val res = mutableListOf<Bloque>()
            var n = padre.firstChild
            while (n != null) {
                bloque(n, profundidad, res)
                n = n.next
            }
            return res
        }

        private fun bloque(n: Node, profundidad: Int, res: MutableList<Bloque>) {
            when (n) {
                is Heading -> res.add(Encabezado(n.level, inline(n, false, res = null)))
                is Paragraph -> parrafo(n, res)
                is BulletList -> res.add(lista(n, false, profundidad))
                is OrderedList -> res.add(lista(n, true, profundidad))
                is FencedCodeBlock -> res.add(BloqueCodigo(quitarSalto(n.literal), n.info?.trim()?.ifEmpty { null }))
                is IndentedCodeBlock -> res.add(BloqueCodigo(quitarSalto(n.literal), null))
                is ThematicBreak -> res.add(Separador)
                is BlockQuote -> {
                    avisoCita = true
                    if (profundidad + 1 > maxProfundidad) throw LimiteProfundidad()
                    res.addAll(bloques(n, profundidad + 1))
                }
                is HtmlBlock -> {
                    avisoHtml = true
                    res.add(Parrafo(listOf(Tramo(quitarSalto(n.literal)))))
                }
                else -> res.addAll(bloques(n, profundidad))
            }
        }

        private fun lista(n: Node, ordenada: Boolean, profundidad: Int): Lista {
            if (profundidad + 1 > maxProfundidad) throw LimiteProfundidad()
            val elementos = mutableListOf<ElementoLista>()
            var h = n.firstChild
            while (h != null) {
                if (h is ListItem) elementos.add(ElementoLista(bloques(h, profundidad + 1)))
                h = h.next
            }
            return Lista(ordenada, elementos)
        }

        private fun quitarSalto(s: String?): String = (s ?: "").removeSuffix("\n")

        /** Un párrafo con imágenes se parte: el texto previo, la [Imagen] y el resto. */
        private fun parrafo(n: Paragraph, res: MutableList<Bloque>) {
            val actual = mutableListOf<Tramo>()
            fun vaciar() {
                val fusion = fusionar(actual)
                if (fusion.isNotEmpty()) res.add(Parrafo(fusion))
                actual.clear()
            }
            recolectar(n, Estilo(), actual, res, ::vaciar)
            vaciar()
        }

        private data class Estilo(
            val negrita: Boolean = false,
            val cursiva: Boolean = false,
            val enlace: String? = null,
        )

        private fun inline(n: Node, permitirImagen: Boolean, res: MutableList<Bloque>?): List<Tramo> {
            val t = mutableListOf<Tramo>()
            recolectar(n, Estilo(), t, if (permitirImagen) res else null) {}
            return fusionar(t)
        }

        private fun recolectar(
            padre: Node,
            e: Estilo,
            salida: MutableList<Tramo>,
            res: MutableList<Bloque>?,
            vaciar: () -> Unit,
        ) {
            var n = padre.firstChild
            while (n != null) {
                when (n) {
                    is Text -> salida.add(tramo(n.literal, e))
                    is Emphasis -> recolectar(n, e.copy(cursiva = true), salida, res, vaciar)
                    is StrongEmphasis -> recolectar(n, e.copy(negrita = true), salida, res, vaciar)
                    is Link -> recolectar(n, e.copy(enlace = n.destination), salida, res, vaciar)
                    is Code -> salida.add(tramo(n.literal, e, mono = true))
                    is SoftLineBreak -> salida.add(tramo(" ", e))
                    is HardLineBreak -> salida.add(tramo("\n", e))
                    is HtmlInline -> {
                        avisoHtml = true
                        salida.add(tramo(n.literal, e))
                    }
                    is Image -> {
                        val alt = textoPlano(n)
                        if (res != null) {
                            vaciar()
                            res.add(Imagen(alt.ifEmpty { null }))
                        } else {
                            salida.add(tramo(alt, e))
                        }
                    }
                    else -> recolectar(n, e, salida, res, vaciar)
                }
                n = n.next
            }
        }

        private fun tramo(texto: String?, e: Estilo, mono: Boolean = false) =
            Tramo(texto ?: "", e.negrita, e.cursiva, mono, e.enlace)

        private fun textoPlano(n: Node): String {
            val sb = StringBuilder()
            var h = n.firstChild
            while (h != null) {
                when (h) {
                    is Text -> sb.append(h.literal)
                    is Code -> sb.append(h.literal)
                    is SoftLineBreak, is HardLineBreak -> sb.append(' ')
                    else -> sb.append(textoPlano(h))
                }
                h = h.next
            }
            return sb.toString()
        }

        private fun fusionar(tramos: List<Tramo>): List<Tramo> {
            val res = mutableListOf<Tramo>()
            for (t in tramos) {
                if (t.texto.isEmpty()) continue
                val u = res.lastOrNull()
                if (u != null && u.negrita == t.negrita && u.cursiva == t.cursiva &&
                    u.monoespaciado == t.monoespaciado && u.enlace == t.enlace
                ) {
                    res[res.size - 1] = u.copy(texto = u.texto + t.texto)
                } else {
                    res.add(t)
                }
            }
            return res
        }
    }
}