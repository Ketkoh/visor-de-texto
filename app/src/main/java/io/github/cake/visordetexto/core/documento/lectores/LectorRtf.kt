package io.github.cake.visordetexto.core.documento.lectores

import io.github.cake.visordetexto.core.documento.Aviso
import io.github.cake.visordetexto.core.documento.Bloque
import io.github.cake.visordetexto.core.documento.Celda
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
import io.github.cake.visordetexto.core.documento.Tabla
import io.github.cake.visordetexto.core.documento.Tramo
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.Charset

/**
 * Lector de RTF con un tokenizador propio. Es una lectura simplificada: conserva párrafos,
 * negrita, cursiva, encabezados (`\outlinelevelN`), listas planas, tablas, enlaces de campos
 * `HYPERLINK` y el texto Unicode. Lo que se simplifica u omite se informa con avisos; no se
 * promete fidelidad con el original.
 *
 * El análisis es iterativo (pila explícita de estados de grupo), sin recursión. Los límites son una
 * reducción de riesgo, no una garantía.
 */
class LectorRtf : LectorDocumento {
    override val formatos: Set<FormatoDocumento> = setOf(FormatoDocumento.RTF)

    override fun leer(entrada: InputStream, limites: Limites): ResultadoLectura =
        protegido { leerInterno(entrada, limites) }

    private fun leerInterno(entrada: InputStream, limites: Limites): ResultadoLectura {
        val datos = leerBytes(entrada, limites.maxBytesEntrada)
        val inicio = inicioDeFirma(datos)
            ?: return ResultadoLectura.Error(CodigoError.DANADO, "no es un archivo RTF (falta {\\rtf)")
        return Analizador(datos, inicio, limites).analizar()
    }

    private fun leerBytes(entrada: InputStream, maximo: Long): ByteArray {
        val salida = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0L
        while (true) {
            val n = entrada.read(buffer)
            if (n < 0) break
            total += n
            if (total > maximo) throw ErrorLectura(CodigoError.LIMITE_EXCEDIDO, "la entrada supera $maximo bytes")
            salida.write(buffer, 0, n)
        }
        return salida.toByteArray()
    }

    /** Posición del `{` inicial si la entrada empieza por `{\rtf` (tras BOM UTF-8 y espacios), o `null`. */
    private fun inicioDeFirma(d: ByteArray): Int? {
        var i = 0
        if (d.size >= 3 && d[0] == 0xEF.toByte() && d[1] == 0xBB.toByte() && d[2] == 0xBF.toByte()) i = 3
        while (i < d.size && (d[i] == ' '.code.toByte() || d[i] == '\t'.code.toByte() ||
                d[i] == '\r'.code.toByte() || d[i] == '\n'.code.toByte())
        ) i++
        val firma = "{\\rtf"
        if (i + firma.length > d.size) return null
        for (k in firma.indices) if (d[i + k] != firma[k].code.toByte()) return null
        return i
    }

    private enum class Modo { NORMAL, OMITIR, INFO, TITULO, FLDINST, FLDRSLT }

    private class Estado(
        var negrita: Boolean,
        var cursiva: Boolean,
        var modo: Modo,
        var uc: Int,
        var enlace: String?,
        var enListTable: Boolean,
        var enListOvr: Boolean,
    ) {
        fun copia() = Estado(negrita, cursiva, modo, uc, enlace, enListTable, enListOvr)
    }

    private class Analizador(val d: ByteArray, var pos: Int, val limites: Limites) {
        private val n = d.size
        private var e = Estado(false, false, Modo.NORMAL, 1, null, false, false)
        private val pila = ArrayList<Estado>()
        private var fin = false
        private var saltar = 0
        private var tope = false
        private var unidades = 0L

        private val salida = SalidaBloques(limites.maxBloques)
        private val avisos = ArrayList<Aviso>()
        private val clavesAviso = HashSet<String>()
        private var titulo: String? = null
        private var sinCerrar = false

        // Párrafo en curso
        private var ctp = ConstructorTramos()
        private val corrida = StringBuilder()
        private var cNeg = false
        private var cCur = false
        private var cEnl: String? = null
        private var pEnc: Int? = null
        private var pLista = false
        private var pOrd: Boolean? = null
        private var pLs: Int? = null
        private var pIntbl = false

        // Lista, tabla y celda en curso
        private val listaElems = ArrayList<ElementoLista>()
        private var listaOrdenada = false
        private val filasTabla = ArrayList<List<Celda>>()
        private var filaActual = ArrayList<Celda>()
        private val celdaParrafos = ArrayList<List<Tramo>>()

        // Campos, título y tablas de listas
        private val sbInst = StringBuilder()
        private val sbTitulo = StringBuilder()
        private var campoUrl: String? = null
        private var nfcPrimero: Int? = null
        private var listIdOvr = 0
        private val ordenadaPorListId = HashMap<Int, Boolean>()
        private val listIdPorLs = HashMap<Int, Int>()

        // Páginas de códigos
        private var codepage = 1252
        private var tabla: CharArray? = null

        private val destinosOmitidos = setOf(
            "fonttbl", "colortbl", "stylesheet", "header", "footer", "headerl", "headerr", "headerf",
            "footerl", "footerr", "footerf", "rsidtbl", "generator", "xmlnstbl", "themedata",
            "listtext", "pntext",
        )

        /** Cuenta una unidad (bloque, fila, celda o elemento de lista) contra maxBloques. */
        private fun gastar(): Boolean {
            if (unidades >= limites.maxBloques) {
                tope = true
                return false
            }
            unidades++
            return true
        }

        private fun aviso(clave: String, codigo: CodigoAviso, detalle: String) {
            if (clavesAviso.add(clave)) avisos.add(Aviso(codigo, detalle))
        }

        private val activo: Boolean get() = e.modo == Modo.NORMAL || e.modo == Modo.FLDRSLT

        fun analizar(): ResultadoLectura {
            var asterisco = false
            var primero = false
            while (pos < n && !fin && !salida.truncado && !tope) {
                val c = d[pos].toInt() and 0xFF
                when (c) {
                    '{'.code -> {
                        abrir()
                        pos++
                        primero = true
                        asterisco = false
                        saltar = 0
                    }
                    '}'.code -> {
                        cerrarGrupo()
                        pos++
                        primero = false
                        asterisco = false
                        saltar = 0
                    }
                    '\r'.code, '\n'.code -> pos++
                    '\\'.code -> {
                        pos++
                        if (pos >= n) break
                        val ch = d[pos].toInt() and 0xFF
                        when {
                            esLetra(ch) -> {
                                val w = leerPalabra()
                                var tieneP = false
                                var p = 0
                                if (pos < n) {
                                    var q = pos
                                    var neg = false
                                    if (d[q].toInt() == '-'.code && q + 1 < n && esDigito(d[q + 1].toInt() and 0xFF)) {
                                        neg = true
                                        q++
                                    }
                                    if (q < n && esDigito(d[q].toInt() and 0xFF)) {
                                        var v = 0L
                                        while (q < n && esDigito(d[q].toInt() and 0xFF)) {
                                            if (v < 100_000_000_000L) v = v * 10 + ((d[q].toInt() and 0xFF) - '0'.code)
                                            q++
                                        }
                                        tieneP = true
                                        p = (if (neg) -v else v).coerceIn(-2_000_000_000L, 2_000_000_000L).toInt()
                                        pos = q
                                    }
                                }
                                if (pos < n && d[pos].toInt() == ' '.code) pos++
                                if (w != "u") saltar = 0
                                palabra(w, tieneP, p, primero, asterisco)
                                primero = false
                                asterisco = false
                            }
                            ch == '\''.code -> {
                                pos++
                                val h1 = if (pos < n) hex(d[pos].toInt() and 0xFF) else -1
                                val h2 = if (pos + 1 < n) hex(d[pos + 1].toInt() and 0xFF) else -1
                                if (h1 >= 0 && h2 >= 0) {
                                    pos += 2
                                    textoChar(decodificar(h1 * 16 + h2))
                                }
                                primero = false
                                asterisco = false
                            }
                            else -> {
                                pos++
                                val sinCambio = ch == '*'.code
                                if (sinCambio) {
                                    asterisco = true
                                } else {
                                    simbolo(ch)
                                    primero = false
                                    asterisco = false
                                }
                            }
                        }
                    }
                    else -> {
                        pos++
                        primero = false
                        asterisco = false
                        textoChar(if (c < 0x80) c.toChar() else decodificar(c))
                    }
                }
            }
            return finalizar()
        }

        private fun esLetra(c: Int) = (c in 'a'.code..'z'.code) || (c in 'A'.code..'Z'.code)
        private fun esDigito(c: Int) = c in '0'.code..'9'.code

        private fun hex(c: Int): Int = when (c) {
            in '0'.code..'9'.code -> c - '0'.code
            in 'a'.code..'f'.code -> c - 'a'.code + 10
            in 'A'.code..'F'.code -> c - 'A'.code + 10
            else -> -1
        }

        private fun leerPalabra(): String {
            val ini = pos
            while (pos < n && esLetra(d[pos].toInt() and 0xFF)) pos++
            return String(d, ini, pos - ini, Charsets.ISO_8859_1)
        }

        private fun abrir() {
            if (pila.size + 1 > limites.maxProfundidad) {
                throw ErrorLectura(CodigoError.LIMITE_EXCEDIDO, "anidamiento de grupos mayor que ${limites.maxProfundidad}")
            }
            pila.add(e)
            e = e.copia()
        }

        private fun cerrarGrupo() {
            if (pila.isEmpty()) return
            val saliente = e
            e = pila.removeAt(pila.size - 1)
            if (saliente.modo != e.modo) {
                if (saliente.modo == Modo.FLDINST) {
                    campoUrl = urlDeCampo(sbInst.toString())
                } else if (saliente.modo == Modo.TITULO && titulo == null) {
                    titulo = sbTitulo.toString().trim().ifEmpty { null }
                }
            }
            if (pila.isEmpty()) fin = true
        }

        private fun urlDeCampo(instruccion: String): String? {
            val t = instruccion.trim()
            if (!t.startsWith("HYPERLINK", ignoreCase = true)) return null
            val a = t.indexOf('"')
            if (a < 0) return null
            val b = t.indexOf('"', a + 1)
            if (b < 0) return null
            return t.substring(a + 1, b).ifEmpty { null }
        }

        // ---- texto ----

        private fun textoChar(c: Char) {
            if (saltar > 0) {
                saltar--
                return
            }
            emitir(c)
        }

        private fun emitir(c: Char) {
            when (e.modo) {
                Modo.NORMAL, Modo.FLDRSLT -> {
                    if (corrida.isNotEmpty() && (cNeg != e.negrita || cCur != e.cursiva || cEnl != e.enlace)) {
                        vaciarCorrida()
                    }
                    if (corrida.isEmpty()) {
                        cNeg = e.negrita
                        cCur = e.cursiva
                        cEnl = e.enlace
                    }
                    corrida.append(c)
                }
                Modo.TITULO -> sbTitulo.append(c)
                Modo.FLDINST -> sbInst.append(c)
                else -> {}
            }
        }

        private fun emitir(s: String) {
            for (c in s) emitir(c)
        }

        private fun vaciarCorrida() {
            if (corrida.isNotEmpty()) {
                ctp.agregar(corrida.toString(), cNeg, cCur, cEnl)
                corrida.setLength(0)
            }
        }

        private fun simbolo(ch: Int) {
            when (ch) {
                '\\'.code, '{'.code, '}'.code -> textoChar(ch.toChar())
                '~'.code -> textoChar(' ')
                '_'.code -> textoChar('-')
                '-'.code -> {}
                '\r'.code, '\n'.code -> if (activo) cerrarParrafo(false)
                else -> {}
            }
        }

        private fun decodificar(b: Int): Char {
            var t = tabla
            if (t == null) {
                t = construirTabla()
                tabla = t
            }
            return t[b and 0xFF]
        }

        private fun construirTabla(): CharArray {
            val nombre = when (codepage) {
                1250, 1251, 1252, 1253, 1254 -> "windows-$codepage"
                437 -> "IBM437"
                850 -> "IBM850"
                else -> "windows-1252"
            }
            val cs: Charset? = try {
                if (Charset.isSupported(nombre)) Charset.forName(nombre) else null
            } catch (ex: Exception) {
                null
            }
            val t = CharArray(256) { it.toChar() }
            if (cs == null) {
                aviso("cp-$codepage", CodigoAviso.ESTILO_SIMPLIFICADO, "página de códigos $codepage no disponible; se leyó como 1252")
                if (nombre != "windows-1252" && Charset.isSupported("windows-1252")) return tablaDe(Charset.forName("windows-1252"))
                return t
            }
            return tablaDe(cs)
        }

        private fun tablaDe(cs: Charset): CharArray {
            val t = CharArray(256) { it.toChar() }
            for (b in 128..255) {
                val s = try {
                    cs.newDecoder().decode(ByteBuffer.wrap(byteArrayOf(b.toByte()))).toString()
                } catch (ex: Exception) {
                    ""
                }
                t[b] = if (s.isEmpty()) '�' else s[0]
            }
            return t
        }

        private fun fijarCodepage(p: Int) {
            codepage = p
            tabla = null
            if (p !in setOf(1250, 1251, 1252, 1253, 1254, 437, 850)) {
                aviso("cp-$p", CodigoAviso.ESTILO_SIMPLIFICADO, "página de códigos $p no soportada; se leyó como 1252")
                codepage = 1252
            }
        }

        // ---- palabras de control ----

        private fun omitir(tablaListas: Boolean = false, overrides: Boolean = false) {
            e.modo = Modo.OMITIR
            if (tablaListas) e.enListTable = true
            if (overrides) e.enListOvr = true
        }

        private fun palabra(w: String, tieneP: Boolean, p: Int, primero: Boolean, asterisco: Boolean) {
            if (asterisco) {
                when (w) {
                    "fldinst" -> if (activo) {
                        e.modo = Modo.FLDINST
                        sbInst.setLength(0)
                    }
                    "listtable" -> omitir(tablaListas = true)
                    "listoverridetable" -> omitir(overrides = true)
                    else -> omitir()
                }
                return
            }
            if (primero) {
                when (w) {
                    in destinosOmitidos -> { omitir(); return }
                    "listtable" -> { omitir(tablaListas = true); return }
                    "listoverridetable" -> { omitir(overrides = true); return }
                    "info" -> { if (activo) e.modo = Modo.INFO; return }
                    "title" -> if (e.modo == Modo.INFO) {
                        e.modo = Modo.TITULO
                        sbTitulo.setLength(0)
                        return
                    }
                    "footnote" -> if (activo) {
                        omitir()
                        aviso("nota", CodigoAviso.CONTENIDO_OMITIDO, "se omitieron notas al pie")
                        return
                    }
                    "field" -> { if (activo) campoUrl = null; return }
                    "fldinst" -> if (activo) {
                        e.modo = Modo.FLDINST
                        sbInst.setLength(0)
                        return
                    }
                    "fldrslt" -> if (activo) {
                        e.modo = Modo.FLDRSLT
                        e.enlace = campoUrl
                        return
                    }
                }
            }
            when (w) {
                // Se procesan en cualquier modo.
                "bin" -> if (tieneP && p > 0) pos = minOf(n.toLong(), pos.toLong() + p).toInt()
                "ansicpg" -> if (tieneP) fijarCodepage(p)
                "pc" -> fijarCodepage(437)
                "pca" -> fijarCodepage(850)
                "levelnfc" -> if (e.enListTable && nfcPrimero == null) nfcPrimero = p
                "list" -> if (e.enListTable) nfcPrimero = null
                "listid" -> {
                    if (e.enListOvr) listIdOvr = p
                    else if (e.enListTable) ordenadaPorListId[p] = (nfcPrimero == 0)
                }
                "ls" -> {
                    if (e.enListOvr) listIdPorLs[p] = listIdOvr
                    else if (activo) {
                        pLista = true
                        pLs = p
                    }
                }
                "pnlvl" -> pLista = true
                "pnlvlbody" -> {
                    pLista = true
                    pOrd = true
                }
                "pnlvlblt" -> {
                    pLista = true
                    pOrd = false
                }
                "u" -> if (tieneP) {
                    var v = p
                    if (v < 0) v += 65536
                    if (v in 0..0xFFFF) emitir(v.toChar())
                    saltar = e.uc
                }
                "uc" -> if (tieneP) e.uc = p.coerceIn(0, 16)
                "b" -> e.negrita = !tieneP || p != 0
                "i" -> e.cursiva = !tieneP || p != 0
                "plain" -> {
                    e.negrita = false
                    e.cursiva = false
                }
                "tab" -> emitir('\t')
                "line" -> emitir('\n')
                "emdash" -> emitir('—')
                "endash" -> emitir('–')
                "bullet" -> emitir('•')
                "lquote" -> emitir('‘')
                "rquote" -> emitir('’')
                "ldblquote" -> emitir('“')
                "rdblquote" -> emitir('”')
                "par" -> if (activo) cerrarParrafo(false)
                "pard" -> if (activo) {
                    pEnc = null
                    pLista = false
                    pOrd = null
                    pLs = null
                    pIntbl = false
                }
                "intbl" -> if (activo) pIntbl = true
                "outlinelevel" -> if (activo && tieneP && p in 0..5) pEnc = p + 1
                "trowd" -> if (activo) iniciarFila()
                "cell" -> if (activo) terminarCelda()
                "row" -> if (activo) terminarFila()
                "pict", "object" -> if (activo) imagen()
                else -> {}
            }
        }

        // ---- estructura ----

        private fun imagen() {
            aviso("imagen", CodigoAviso.CONTENIDO_OMITIDO, "se omitieron imágenes u objetos incrustados")
            cerrarParrafo(false)
            if (!pIntbl) emitirBloque(Imagen("imagen"))
            e.modo = Modo.OMITIR
        }

        private fun emitirBloque(b: Bloque) {
            if (b !is Lista) flushLista()
            flushTabla()
            if (gastar()) salida.agregar(b)
        }

        /** Cuenta la tabla (la primera vez) y la fila contra el tope; luego agrega la fila. */
        private fun agregarFila() {
            if ((filasTabla.isNotEmpty() || gastar()) && gastar()) filasTabla.add(filaActual.toList())
        }

        private fun flushLista() {
            if (listaElems.isNotEmpty()) {
                salida.agregar(Lista(listaOrdenada, listaElems.toList()))
                listaElems.clear()
            }
        }

        private fun flushTabla() {
            if (filasTabla.isNotEmpty()) {
                salida.agregar(Tabla(filasTabla.toList(), false))
                filasTabla.clear()
            }
        }

        private fun cerrarParrafo(forzarCelda: Boolean) {
            vaciarCorrida()
            val tramos = ctp.construir()
            ctp = ConstructorTramos()
            val enc = pEnc
            val esLista = pLista
            val ord = pOrd ?: pLs?.let { ls -> listIdPorLs[ls]?.let { ordenadaPorListId[it] } } ?: false
            pEnc = null
            pLista = false
            pOrd = null
            pLs = null
            if (tramos.isEmpty()) return
            if (forzarCelda || pIntbl) {
                celdaParrafos.add(tramos)
                return
            }
            when {
                esLista -> {
                    aviso("listas", CodigoAviso.ESTILO_SIMPLIFICADO, "las listas RTF se simplificaron")
                    flushTabla()
                    if (listaElems.isNotEmpty() && listaOrdenada != ord) flushLista()
                    listaOrdenada = ord
                    if ((listaElems.isNotEmpty() || gastar()) && gastar()) listaElems.add(ElementoLista(listOf(Parrafo(tramos))))
                }
                enc != null -> emitirBloque(Encabezado(enc, tramos))
                else -> emitirBloque(Parrafo(tramos))
            }
        }

        private fun iniciarFila() {
            pIntbl = false
            cerrarParrafo(false)
            flushLista()
            if (filaActual.isNotEmpty()) {
                agregarFila()
                filaActual = ArrayList()
            }
        }

        private fun terminarCelda() {
            cerrarParrafo(true)
            flushLista()
            val tramos = ArrayList<Tramo>()
            celdaParrafos.forEachIndexed { i, par ->
                if (i > 0) tramos.add(Tramo(" "))
                tramos.addAll(par)
            }
            celdaParrafos.clear()
            if (gastar()) filaActual.add(Celda(tramos))
        }

        private fun terminarFila() {
            if (celdaParrafos.isNotEmpty() || ctp.construir().isNotEmpty() || corrida.isNotEmpty()) terminarCelda()
            if (filaActual.isNotEmpty()) {
                agregarFila()
                filaActual = ArrayList()
            }
            pIntbl = false
        }

        private fun finalizar(): ResultadoLectura {
            if (pila.isNotEmpty() || !fin) {
                if (pila.isNotEmpty()) {
                    sinCerrar = true
                }
            }
            if (celdaParrafos.isNotEmpty() || filaActual.isNotEmpty()) terminarFilaFinal()
            cerrarParrafo(false)
            flushLista()
            flushTabla()
            if (sinCerrar) {
                aviso("llaves", CodigoAviso.ESTILO_SIMPLIFICADO, "el archivo termina con llaves sin cerrar")
            }
            if (salida.truncado || tope) {
                aviso("limite", CodigoAviso.LIMITE_ALCANZADO, "se cortó el documento (máximo ${limites.maxBloques} bloques)")
            }
            return ResultadoLectura.Exito(
                Documento(Metadatos(FormatoDocumento.RTF, titulo), salida.bloques.toList(), avisos.toList()),
            )
        }

        private fun terminarFilaFinal() {
            if (celdaParrafos.isNotEmpty()) terminarCelda()
            if (filaActual.isNotEmpty()) {
                agregarFila()
                filaActual = ArrayList()
            }
        }
    }
}
