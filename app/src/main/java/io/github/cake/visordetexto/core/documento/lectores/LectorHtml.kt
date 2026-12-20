package io.github.cake.visordetexto.core.documento.lectores

import io.github.cake.visordetexto.core.documento.Aviso
import io.github.cake.visordetexto.core.documento.Bloque
import io.github.cake.visordetexto.core.documento.BloqueCodigo
import io.github.cake.visordetexto.core.documento.Celda
import io.github.cake.visordetexto.core.documento.CodigoAviso
import io.github.cake.visordetexto.core.documento.DatosImagen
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
import io.github.cake.visordetexto.core.documento.Tabla
import io.github.cake.visordetexto.core.documento.Tramo
import java.io.InputStream

/**
 * Lector de HTML a bloques (K-42), con tokenizador propio y sin dependencias.
 *
 * Es tolerante con HTML mal formado: las etiquetas sin cerrar se cierran al cerrar el padre o al
 * terminar, y un cierre sin apertura se ignora. No ejecuta ni interpreta scripts ni estilos (se
 * omiten) y descarta como enlace los destinos `javascript:`, `data:` y `vbscript:`; es una
 * reducción de riesgo, no una garantía. El anidamiento se recorre con una pila explícita, sin
 * recursión, y lo que supera [Limites.maxProfundidad] se aplana a texto con un aviso.
 * La codificación del archivo se detecta con [leerTexto]; la etiqueta `meta charset` se ignora.
 */
class LectorHtml : LectorDocumento {
    override val formatos: Set<FormatoDocumento> = setOf(FormatoDocumento.HTML)

    override fun leer(entrada: InputStream, limites: Limites): ResultadoLectura =
        protegido { leerInterno(entrada, limites, null) }

    /**
     * K-55: como [leer], pero cada `img` que se emite como bloque consulta a [resolutorImagen] con el valor
     * de su `src` y, si devuelve datos, los incrusta en la [Imagen]. Quien llama decide qué `src` resuelve
     * (el lector de EPUB solo entrega entradas del propio paquete). Con `null`, que es lo que usa [leer],
     * los HTML sueltos nunca cargan imágenes.
     */
    internal fun leerConImagenes(
        entrada: InputStream,
        limites: Limites,
        resolutorImagen: ((String) -> DatosImagen?)?,
    ): ResultadoLectura = protegido { leerInterno(entrada, limites, resolutorImagen) }

    private fun leerInterno(
        entrada: InputStream,
        limites: Limites,
        resolutorImagen: ((String) -> DatosImagen?)?,
    ): ResultadoLectura {
        val texto = when (val r = leerTexto(entrada, limites)) {
            is ResultadoTexto.Fallo -> return r.error
            is ResultadoTexto.Texto -> r.texto
        }
        val documento = ConstructorHtml(TokenizadorHtml(texto), limites, resolutorImagen).construir()
        return ResultadoLectura.Exito(documento)
    }
}

/** Detalle del aviso que [LectorHtml] emite al cortar por [Limites.maxBloques]; [LectorEpub] lo reconoce por igualdad (K-55). */
internal const val DETALLE_MAX_BLOQUES_HTML = "El documento se cortó al alcanzar el máximo de bloques"

/** Conjuntos de nombres de etiqueta que usa [ConstructorHtml]. */
private object EtiquetasHtml {
    /** Etiquetas que cortan párrafo y no producen nada propio. */
    val BLOQUE = hashSetOf(
        "div", "section", "article", "main", "header", "footer", "nav", "aside",
        "figure", "figcaption", "address", "dl", "dt", "dd", "blockquote",
    )

    /** Etiquetas cuyo contenido se omite por completo. */
    val OMITIBLES = hashSetOf(
        "script", "style", "noscript", "template", "svg", "math", "iframe", "object",
        "select", "textarea", "button",
    )

    /** Las omitibles que además generan Aviso(CONTENIDO_OMITIDO). */
    val CON_AVISO = hashSetOf("iframe", "object", "select", "textarea", "button")

    /** Las omitibles que son campos de formulario (junto con input). */
    val CAMPOS = hashSetOf("select", "textarea", "button")

    /** Etiquetas que pueden aparecer dentro de `head` sin sacarnos de él. */
    val CABECERA = hashSetOf("meta", "link", "base", "title", "style", "script", "noscript", "template", "head")
}

private enum class TipoEntradaHtml {
    PARRAFO, ENCABEZADO, BLOQUE, LISTA, ITEM, TABLA, FILA, CELDA, PRE, NEGRITA, CURSIVA, CODIGO, ENLACE, PLANO,
}

/** Elemento abierto en la pila. [guardado] es la copia de los índices de ámbito al abrirlo. */
private class EntradaHtml(val clave: String, val tipo: TipoEntradaHtml, val guardado: IntArray) {
    var elementos: ArrayList<ElementoLista>? = null
    var ordenada = false
    var bloques: ArrayList<Bloque>? = null
    var sinkPrevio: ArrayList<Bloque>? = null
    var lista: EntradaHtml? = null
    var filas: ArrayList<List<Celda>>? = null
    var primeraTh = false
    var celdas: ArrayList<Celda>? = null
    var tieneTh = false
    var tabla: EntradaHtml? = null
    var fila: EntradaHtml? = null
    var esTh = false
    var enlacePrevio: String? = null

    /** Separador que se aplica al abrir y cerrar un elemento aplanado: 0 ninguno, 1 salto de línea, 2 espacio. */
    var sep = 0
}

/**
 * Acumula el texto en línea de un bloque: colapsa los espacios en blanco, recorta los bordes y
 * fusiona los tramos contiguos con el mismo estilo. Es lineal (usa StringBuilder por tramo).
 */
private class AcumuladorHtml {
    private class Pieza(
        val negrita: Boolean,
        val cursiva: Boolean,
        val mono: Boolean,
        val enlace: String?,
        val sb: StringBuilder = StringBuilder(),
    )

    private val piezas = ArrayList<Pieza>()
    private var ultimoEsEspacio = true

    private fun pieza(neg: Boolean, cur: Boolean, mono: Boolean, enlace: String?): Pieza {
        val u = piezas.lastOrNull()
        if (u != null && u.negrita == neg && u.cursiva == cur && u.mono == mono && u.enlace == enlace) return u
        val nueva = Pieza(neg, cur, mono, enlace)
        piezas.add(nueva)
        return nueva
    }

    fun agregarTexto(t: String, neg: Boolean, cur: Boolean, mono: Boolean, enlace: String?) {
        var p: Pieza? = null
        for (c in t) {
            if (c == ' ' || c == '\n' || c == '\t' || c == '\r' || c == '\u000C') {
                if (ultimoEsEspacio) continue
                ultimoEsEspacio = true
                if (p == null) p = pieza(neg, cur, mono, enlace)
                p.sb.append(' ')
            } else {
                ultimoEsEspacio = false
                if (p == null) p = pieza(neg, cur, mono, enlace)
                p.sb.append(c)
            }
        }
    }

    /** Agrega un espacio sin estilo (se colapsa si ya hay uno). */
    fun espacio() = agregarTexto(" ", false, false, false, null)

    /** Salto de línea (`br`). Se ignora al inicio del bloque y quita el espacio previo. */
    fun saltoLinea(neg: Boolean, cur: Boolean, mono: Boolean, enlace: String?) {
        val u = piezas.lastOrNull() ?: return
        if (u.sb.isNotEmpty() && u.sb[u.sb.length - 1] == ' ') u.sb.setLength(u.sb.length - 1)
        pieza(neg, cur, mono, enlace).sb.append('\n')
        ultimoEsEspacio = true
    }

    /** Salto de línea sin estilo, solo si hay texto y no termina ya en salto. */
    fun separarLinea() {
        val u = piezas.lastOrNull() ?: return
        if (u.sb.isNotEmpty() && u.sb[u.sb.length - 1] == '\n') return
        saltoLinea(false, false, false, null)
    }

    fun limpiar() {
        piezas.clear()
        ultimoEsEspacio = true
    }

    /** Devuelve los tramos recortados por el final (los espacios iniciales ya se ignoran al agregar). */
    fun construir(): List<Tramo> {
        while (piezas.isNotEmpty()) {
            val sb = piezas[piezas.size - 1].sb
            var n = sb.length
            while (n > 0 && (sb[n - 1] == ' ' || sb[n - 1] == '\n')) n--
            sb.setLength(n)
            if (n == 0) piezas.removeAt(piezas.size - 1) else break
        }
        val r = ArrayList<Tramo>(piezas.size)
        for (p in piezas) {
            if (p.sb.isNotEmpty()) r.add(Tramo(p.sb.toString(), p.negrita, p.cursiva, p.mono, p.enlace))
        }
        return r
    }

    companion object {
        /** Colapsa los espacios en blanco de [s] a uno solo y recorta los bordes. */
        fun colapsar(s: String): String {
            val sb = StringBuilder(s.length)
            var espacio = true
            for (c in s) {
                if (c == ' ' || c == '\n' || c == '\t' || c == '\r' || c == '\u000C') {
                    if (!espacio) sb.append(' ')
                    espacio = true
                } else {
                    sb.append(c)
                    espacio = false
                }
            }
            if (sb.isNotEmpty() && sb[sb.length - 1] == ' ') sb.setLength(sb.length - 1)
            return sb.toString()
        }
    }
}

/**
 * Construye el [Documento] a partir de los tokens con una pila explícita de elementos abiertos.
 *
 * Los índices de ámbito (`slots`) apuntan al elemento abierto más interno de cada clase (párrafo o
 * encabezado, ítem, lista, tabla, fila y celda); sirven para los cierres implícitos en tiempo
 * constante. Al cerrar un elemento se restauran a su valor anterior.
 */
private class ConstructorHtml(
    private val tok: TokenizadorHtml,
    private val limites: Limites,
    private val resolutorImagen: ((String) -> DatosImagen?)? = null,
) {
    private companion object {
        const val T = 0 // párrafo o encabezado abierto
        const val I = 1 // ítem de lista
        const val L = 2 // lista
        const val B = 3 // tabla
        const val F = 4 // fila
        const val C = 5 // celda
    }

    private val pila = ArrayList<EntradaHtml>()
    private val cuentas = HashMap<String, Int>()
    private val extras = HashMap<String, Int>()
    private var extrasTotal = 0
    private val slots = IntArray(6) { -1 }

    private val raiz = ArrayList<Bloque>()
    private var sink: ArrayList<Bloque> = raiz
    private var bloquesRaiz = 0
    private var truncado = false
    private val acc = AcumuladorHtml()
    private var nivelH = 0

    private var omitiendo: String? = null
    private var omitProf = 0
    private var enTitulo = false
    private var sbTitulo = StringBuilder()
    private var titulo: String? = null
    private var enPre = false
    private val sbPre = StringBuilder()
    private var profTablaPlana = 0

    private var neg = 0
    private var cur = 0
    private var mono = 0
    private var enlace: String? = null

    private var avisoOmitido = false
    private var avisoCampos = false
    private var avisoCita = false
    private var avisoTablaAnidada = false
    private var avisoProfundidad = false

    fun construir(): Documento {
        while (!truncado) {
            val t = tok.siguiente() ?: break
            when (t) {
                is TokenHtml.Texto -> texto(t.texto)
                is TokenHtml.Apertura -> abrir(t)
                is TokenHtml.Cierre -> cerrar(t.nombre)
            }
        }
        if (enTitulo) cerrarTitulo()
        while (pila.isNotEmpty()) sacarYCerrar()
        volcar()
        val avisos = ArrayList<Aviso>()
        if (avisoOmitido) {
            val detalle = if (avisoCampos) "campos de formulario omitidos" else "contenido incrustado omitido"
            avisos.add(Aviso(CodigoAviso.CONTENIDO_OMITIDO, detalle))
        }
        if (avisoCita) avisos.add(Aviso(CodigoAviso.ESTILO_SIMPLIFICADO, "Las citas en bloque se mostraron como texto normal"))
        if (avisoTablaAnidada) avisos.add(Aviso(CodigoAviso.ESTILO_SIMPLIFICADO, "Las tablas anidadas se aplanaron a texto"))
        if (avisoProfundidad) {
            avisos.add(
                Aviso(
                    CodigoAviso.LIMITE_ALCANZADO,
                    "El anidamiento mayor de ${limites.maxProfundidad} niveles se aplanó a texto",
                ),
            )
        }
        if (truncado) {
            avisos.add(Aviso(CodigoAviso.LIMITE_ALCANZADO, DETALLE_MAX_BLOQUES_HTML))
        }
        return Documento(Metadatos(FormatoDocumento.HTML, titulo), raiz, avisos)
    }

    // ---- texto ----

    private fun texto(s: String) {
        if (enTitulo) {
            sbTitulo.append(s)
            return
        }
        if (omitiendo != null) return
        if (enPre) {
            sbPre.append(s)
            return
        }
        if (slots[B] >= 0 && slots[C] < 0) return // entre filas de una tabla
        acc.agregarTexto(s, neg > 0, cur > 0, mono > 0, enlace)
    }

    // ---- aperturas ----

    private fun abrir(t: TokenHtml.Apertura) {
        val n = t.nombre
        if (omitiendo != null && !abrirEnOmision(n)) return
        if (enPre && n !in EtiquetasHtml.OMITIBLES) {
            if (n == "br") sbPre.append('\n')
            return
        }
        when (n) {
            "head" -> iniciarOmision("head")
            "title" -> abrirTitulo()
            "input" -> { avisoOmitido = true; avisoCampos = true }
            "embed" -> avisoOmitido = true
            in EtiquetasHtml.OMITIBLES -> {
                if (n in EtiquetasHtml.CON_AVISO) avisoOmitido = true
                if (n in EtiquetasHtml.CAMPOS) avisoCampos = true
                iniciarOmision(n)
            }
            "br" -> if (!(slots[B] >= 0 && slots[C] < 0)) acc.saltoLinea(neg > 0, cur > 0, mono > 0, enlace)
            "hr" -> hr()
            "img" -> imagen(t.alt, t.src)
            "h1", "h2", "h3", "h4", "h5", "h6" -> encabezado(n[1] - '0')
            "p" -> parrafo()
            "ul", "ol" -> lista(n == "ol")
            "li" -> item()
            "table" -> tabla()
            "tr" -> fila()
            "td", "th" -> celda(n == "th")
            "pre" -> pre()
            "b", "strong" -> inline("b", TipoEntradaHtml.NEGRITA)
            "i", "em" -> inline("i", TipoEntradaHtml.CURSIVA)
            "code" -> inline("code", TipoEntradaHtml.CODIGO)
            "a" -> enlaceAbrir(t.href)
            else -> if (n in EtiquetasHtml.BLOQUE) bloqueGenerico(n)
        }
    }

    private fun iniciarOmision(n: String) {
        omitiendo = n
        omitProf = 1
    }

    /** Procesa una apertura mientras se omite contenido. Devuelve `true` si hay que tratarla normalmente. */
    private fun abrirEnOmision(n: String): Boolean {
        val o = omitiendo
        if (o == "head") {
            if (n == "title") {
                abrirTitulo()
                return false
            }
            if (n in EtiquetasHtml.CABECERA) {
                if (n in EtiquetasHtml.OMITIBLES) iniciarOmision(n)
                return false
            }
            omitiendo = null // una etiqueta de cuerpo: el head terminó sin cerrarse
            return true
        }
        if (n == o) omitProf++
        return false
    }

    private fun abrirTitulo() {
        if (enTitulo) return
        enTitulo = true
        sbTitulo = StringBuilder()
    }

    private fun cerrarTitulo() {
        enTitulo = false
        if (titulo == null) {
            val s = AcumuladorHtml.colapsar(sbTitulo.toString())
            if (s.isNotEmpty()) titulo = s
        }
    }

    private fun puedeEntrar(): Boolean = extrasTotal == 0 && pila.size < limites.maxProfundidad

    /** Si no se puede abrir más por profundidad, registra el elemento como aplanado y devuelve `true`. */
    private fun sinProfundidad(clave: String, bloque: Boolean): Boolean {
        if (puedeEntrar()) return false
        extras[clave] = (extras[clave] ?: 0) + 1
        extrasTotal++
        avisoProfundidad = true
        if (bloque) acc.espacio()
        return true
    }

    private fun entrar(clave: String, tipo: TipoEntradaHtml): EntradaHtml {
        val e = EntradaHtml(clave, tipo, slots.copyOf())
        pila.add(e)
        cuentas[clave] = (cuentas[clave] ?: 0) + 1
        return e
    }

    private fun enCelda(): Boolean = slots[C] >= 0

    /** Abre un elemento aplanado dentro de una celda (o fuera de su ámbito), sin estructura propia. */
    private fun plano(clave: String, sep: Int) {
        if (sinProfundidad(clave, sep == 1)) return
        val e = entrar(clave, TipoEntradaHtml.PLANO)
        e.sep = sep
        if (clave == "table") {
            profTablaPlana++
            avisoTablaAnidada = true
        }
        aplicarSep(sep)
    }

    private fun aplicarSep(sep: Int) {
        if (sep == 1) acc.separarLinea() else if (sep == 2) acc.espacio()
    }

    /** Antes de un bloque nuevo: cierra el párrafo o encabezado abierto y vuelca el texto pendiente. */
    private fun prepararBloque() {
        val t = slots[T]
        if (t >= 0) cerrarHasta(t)
        volcar()
    }

    private fun parrafo() {
        if (sinProfundidad("p", true)) return
        if (enCelda()) return plano("p", 1)
        prepararBloque()
        entrar("p", TipoEntradaHtml.PARRAFO)
        slots[T] = pila.size - 1
    }

    private fun encabezado(nivel: Int) {
        if (sinProfundidad("h", true)) return
        if (enCelda()) return plano("h", 1)
        prepararBloque()
        entrar("h", TipoEntradaHtml.ENCABEZADO)
        slots[T] = pila.size - 1
        nivelH = nivel
    }

    private fun bloqueGenerico(n: String) {
        if (n == "blockquote") avisoCita = true
        if (sinProfundidad(n, true)) return
        if (enCelda()) return plano(n, 1)
        prepararBloque()
        entrar(n, TipoEntradaHtml.BLOQUE)
    }

    private fun hr() {
        if (!puedeEntrar()) return acc.espacio()
        if (enCelda()) return acc.separarLinea()
        prepararBloque()
        emitir(Separador)
    }

    private fun imagen(alt: String?, src: String?) {
        if (slots[B] >= 0 && slots[C] < 0) return
        val a = alt?.let { AcumuladorHtml.colapsar(it) }?.takeIf { it.isNotEmpty() }
        if (!puedeEntrar() || enCelda() || nivelH > 0) {
            if (a != null) acc.agregarTexto("[$a]", neg > 0, cur > 0, mono > 0, enlace)
            return
        }
        volcar()
        val datos = if (src != null) resolutorImagen?.invoke(src) else null
        emitir(Imagen(a, datos))
    }

    private fun lista(ordenada: Boolean) {
        if (sinProfundidad("ul", true)) return
        if (enCelda()) return plano("ul", 1)
        prepararBloque()
        abrirLista(ordenada)
    }

    private fun abrirLista(ordenada: Boolean) {
        val e = entrar("ul", TipoEntradaHtml.LISTA)
        e.elementos = ArrayList()
        e.ordenada = ordenada
        slots[L] = pila.size - 1
        slots[I] = -1
        slots[T] = -1
    }

    private fun item() {
        if (sinProfundidad("li", true)) return
        if (enCelda()) return plano("li", 1)
        if (slots[T] >= 0) cerrarHasta(slots[T])
        if (slots[I] >= 0) cerrarHasta(slots[I])
        volcar()
        if (slots[L] < 0) abrirLista(false) // `li` sin lista: lista implícita
        if (sinProfundidad("li", true)) return
        val e = entrar("li", TipoEntradaHtml.ITEM)
        e.lista = pila[slots[L]]
        val bloques = ArrayList<Bloque>()
        e.bloques = bloques
        e.sinkPrevio = sink
        sink = bloques
        slots[I] = pila.size - 1
        slots[T] = -1
    }

    private fun tabla() {
        if (sinProfundidad("table", true)) return
        if (enCelda()) return plano("table", 1)
        prepararBloque()
        val e = entrar("table", TipoEntradaHtml.TABLA)
        e.filas = ArrayList()
        slots[B] = pila.size - 1
        slots[F] = -1
        slots[C] = -1
        slots[T] = -1
        slots[I] = -1
        slots[L] = -1
    }

    private fun fila() {
        if (sinProfundidad("tr", true)) return
        if ((enCelda() && profTablaPlana > 0) || slots[B] < 0) return plano("tr", 1)
        if (slots[F] >= 0) cerrarHasta(slots[F])
        abrirFilaReal()
    }

    private fun abrirFilaReal() {
        val e = entrar("tr", TipoEntradaHtml.FILA)
        e.celdas = ArrayList()
        e.tabla = pila[slots[B]]
        slots[F] = pila.size - 1
        slots[C] = -1
        slots[T] = -1
    }

    private fun celda(th: Boolean) {
        if (sinProfundidad("td", false)) return
        if ((enCelda() && profTablaPlana > 0) || slots[B] < 0) return plano("td", 2)
        if (slots[C] >= 0) cerrarHasta(slots[C])
        if (slots[F] < 0) abrirFilaReal() // `td` sin `tr`: fila implícita
        if (sinProfundidad("td", false)) return
        val e = entrar("td", TipoEntradaHtml.CELDA)
        e.fila = pila[slots[F]]
        e.esTh = th
        slots[C] = pila.size - 1
        slots[T] = -1
        acc.limpiar()
        nivelH = 0
    }

    private fun pre() {
        if (sinProfundidad("pre", true)) return
        if (enCelda()) return plano("pre", 1)
        prepararBloque()
        entrar("pre", TipoEntradaHtml.PRE)
        enPre = true
        sbPre.setLength(0)
    }

    private fun inline(clave: String, tipo: TipoEntradaHtml) {
        if (sinProfundidad(clave, false)) return
        entrar(clave, tipo)
        when (tipo) {
            TipoEntradaHtml.NEGRITA -> neg++
            TipoEntradaHtml.CURSIVA -> cur++
            else -> mono++
        }
    }

    private fun enlaceAbrir(href: String?) {
        val destino = enlaceSeguro(href) ?: return
        if (sinProfundidad("a", false)) return
        val e = entrar("a", TipoEntradaHtml.ENLACE)
        e.enlacePrevio = enlace
        enlace = destino
    }

    /** Devuelve [href] recortado, o `null` si está vacío o usa un esquema peligroso (javascript:, data:, vbscript:). */
    private fun enlaceSeguro(href: String?): String? {
        if (href == null) return null
        val h = href.trim()
        if (h.isEmpty()) return null
        val sb = StringBuilder(16)
        for (c in h) {
            if (c.code > 0x20) sb.append(c)
            if (sb.length >= 16) break
        }
        val prefijo = sb.toString().lowercase()
        if (prefijo.startsWith("javascript:") || prefijo.startsWith("data:") || prefijo.startsWith("vbscript:")) return null
        return h
    }

    // ---- cierres ----

    private fun clave(n: String): String = when (n) {
        "h1", "h2", "h3", "h4", "h5", "h6" -> "h"
        "th" -> "td"
        "strong" -> "b"
        "em" -> "i"
        "ol" -> "ul"
        else -> n
    }

    private fun cerrar(nombre: String) {
        if (nombre == "title" && enTitulo) {
            cerrarTitulo()
            return
        }
        val o = omitiendo
        if (o != null) {
            if (o == "head") {
                if (nombre == "head") omitiendo = null
            } else if (nombre == o && --omitProf == 0) {
                omitiendo = null
            }
            return
        }
        if (nombre == "title") return
        val k = clave(nombre)
        val ex = extras[k] ?: 0
        if (ex > 0) {
            if (ex == 1) extras.remove(k) else extras[k] = ex - 1
            extrasTotal--
            return
        }
        if ((cuentas[k] ?: 0) <= 0) return // cierre sin apertura: se ignora
        if (extrasTotal > 0) {
            extras.clear()
            extrasTotal = 0
        }
        do {
            val e = sacarYCerrar()
        } while (e.clave != k)
    }

    private fun cerrarHasta(indice: Int) {
        while (pila.size > indice) sacarYCerrar()
    }

    private fun sacarYCerrar(): EntradaHtml {
        val e = pila.removeAt(pila.size - 1)
        val c = cuentas[e.clave] ?: 1
        if (c <= 1) cuentas.remove(e.clave) else cuentas[e.clave] = c - 1
        cerrarEntrada(e)
        System.arraycopy(e.guardado, 0, slots, 0, slots.size)
        return e
    }

    private fun cerrarEntrada(e: EntradaHtml) {
        when (e.tipo) {
            TipoEntradaHtml.PARRAFO, TipoEntradaHtml.BLOQUE -> volcar()
            TipoEntradaHtml.ENCABEZADO -> {
                volcar()
                nivelH = 0
            }
            TipoEntradaHtml.LISTA -> {
                volcar()
                val els = e.elementos!!
                if (els.isNotEmpty()) emitir(Lista(e.ordenada, els.toList()))
            }
            TipoEntradaHtml.ITEM -> {
                volcar()
                sink = e.sinkPrevio!!
                e.lista!!.elementos!!.add(ElementoLista(e.bloques!!.toList()))
            }
            TipoEntradaHtml.TABLA -> {
                val f = e.filas!!
                if (f.isNotEmpty()) emitir(Tabla(f.toList(), e.primeraTh))
            }
            TipoEntradaHtml.FILA -> {
                val c = e.celdas!!
                if (c.isNotEmpty()) {
                    val tb = e.tabla!!
                    if (tb.filas!!.isEmpty()) tb.primeraTh = e.tieneTh
                    tb.filas!!.add(c.toList())
                }
            }
            TipoEntradaHtml.CELDA -> {
                val tramos = acc.construir()
                acc.limpiar()
                val f = e.fila!!
                f.celdas!!.add(Celda(tramos))
                if (e.esTh) f.tieneTh = true
            }
            TipoEntradaHtml.PRE -> {
                enPre = false
                var s = sbPre.toString()
                if (s.startsWith("\n")) s = s.substring(1)
                s = s.trimEnd('\n')
                if (s.isNotEmpty()) emitir(BloqueCodigo(s))
            }
            TipoEntradaHtml.NEGRITA -> neg--
            TipoEntradaHtml.CURSIVA -> cur--
            TipoEntradaHtml.CODIGO -> mono--
            TipoEntradaHtml.ENLACE -> enlace = e.enlacePrevio
            TipoEntradaHtml.PLANO -> {
                aplicarSep(e.sep)
                if (e.clave == "table") profTablaPlana--
            }
        }
    }

    // ---- salida ----

    /** Vuelca el texto acumulado como párrafo o, si hay un encabezado abierto, como encabezado. */
    private fun volcar() {
        val tramos = acc.construir()
        acc.limpiar()
        if (tramos.isEmpty()) return
        emitir(if (nivelH > 0) Encabezado(nivelH, tramos) else Parrafo(tramos))
    }

    private fun emitir(b: Bloque) {
        if (sink === raiz) {
            if (bloquesRaiz >= limites.maxBloques) {
                truncado = true
                return
            }
            bloquesRaiz++
        }
        sink.add(b)
    }
}
