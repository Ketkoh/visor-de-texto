package io.github.cake.visordetexto.core.analisis

import io.github.cake.visordetexto.core.documento.BloqueCodigo
import io.github.cake.visordetexto.core.documento.Bloque
import io.github.cake.visordetexto.core.documento.Documento
import io.github.cake.visordetexto.core.documento.Encabezado
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.documento.Lista
import io.github.cake.visordetexto.core.documento.Parrafo
import io.github.cake.visordetexto.core.documento.Tabla
import io.github.cake.visordetexto.core.documento.Tramo
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.concurrent.CancellationException

private const val K20_ANILLO = 20
private const val K20_DESPUES = 20
private const val K20_MAX_PALABRA = 64
private const val K20_TROZO = 8192

private const val K20_BIDI_INVERSION = "K20_BIDI_INVERSION"
private const val K20_BIDI_CONTROL = "K20_BIDI_CONTROL"
private const val K20_INVISIBLE = "K20_INVISIBLE"
private const val K20_ETIQUETAS_UNICODE = "K20_ETIQUETAS_UNICODE"
private const val K20_ALFABETOS_MEZCLADOS = "K20_ALFABETOS_MEZCLADOS"

/** Acumulador de un código: un solo hallazgo por código y por detector. */
private class K20Caso(
    val codigo: String,
    val gravedad: Gravedad,
    val titulo: String,
    val detalle: String,
) {
    var ocurrencias = 0
    var ubicacion = ""
    var ultimaUnidad = Int.MIN_VALUE
    var lugares = 0
    val muestra = StringBuilder()
    var restantes = 0
}

private fun k20CrearCasos(): LinkedHashMap<String, K20Caso> {
    val m = LinkedHashMap<String, K20Caso>()
    fun add(c: K20Caso) {
        m[c.codigo] = c
    }
    add(
        K20Caso(
            K20_BIDI_INVERSION, Gravedad.PELIGRO, "Caracteres que invierten el sentido del texto",
            "Estos caracteres invierten el sentido del texto y pueden disfrazar lo que realmente dice " +
                "(por ejemplo, el final de un nombre de archivo). Revisa el fragmento antes de copiarlo o abrirlo.",
        ),
    )
    add(
        K20Caso(
            K20_BIDI_CONTROL, Gravedad.PRECAUCION, "Caracteres de control de dirección del texto",
            "Controlan la dirección del texto (izquierda a derecha o al revés) y pueden alterar el orden en " +
                "que se ve. Revisa el fragmento si no esperabas texto en varios idiomas.",
        ),
    )
    add(
        K20Caso(
            K20_INVISIBLE, Gravedad.PRECAUCION, "Caracteres invisibles dentro del texto",
            "Son caracteres que no se ven pero están en el texto. Puede usarse para que el texto se lea " +
                "distinto de como se procesa. Revisa el fragmento antes de copiarlo.",
        ),
    )
    add(
        K20Caso(
            K20_ETIQUETAS_UNICODE, Gravedad.PELIGRO, "Etiquetas Unicode ocultas",
            "Las etiquetas Unicode no se ven y pueden esconder mensajes o instrucciones dentro del texto. " +
                "No copies este texto a otras aplicaciones sin revisarlo.",
        ),
    )
    add(
        K20Caso(
            K20_ALFABETOS_MEZCLADOS, Gravedad.PRECAUCION, "Palabra con alfabetos mezclados",
            "Una palabra mezcla letras latinas con cirílicas o griegas que se ven casi iguales " +
                "(por ejemplo una «а» cirílica dentro de «paypal»). Puede ser una suplantación. Revisa la palabra.",
        ),
    )
    return m
}

/** Letras griegas que se confunden a la vista con una latina. Las demás (μ, Ω, Δ, λ, π...) son de uso científico. */
private val K20_GRIEGAS_CONFUNDIBLES: Set<Int> = setOf(
    0x0391, 0x0392, 0x0395, 0x0396, 0x0397, 0x0399, 0x039A, 0x039C, 0x039D, 0x039F, 0x03A1, 0x03A4, 0x03A5, 0x03A7,
    0x03BF, 0x03B9, 0x03BD, 0x03C1, 0x03BA, 0x03C5,
)

private fun k20EsAsciiAlnum(c: Int): Boolean =
    c in 'a'.code..'z'.code || c in 'A'.code..'Z'.code || c in '0'.code..'9'.code

/**
 * Explorador de caracteres compartido por los dos detectores. Procesa puntos de código uno a uno con un
 * estado mínimo (sin guardar el texto), por lo que sirve tanto para cadenas como para flujos por trozos.
 */
private class K20Explorador(private val porLineas: Boolean) {
    private val casos = k20CrearCasos()

    /** Ubicación de la unidad actual (solo para documentos). */
    private var lugar = ""
    private var unidad = if (porLineas) 1 else 0

    private var total = 0L
    private var prev = -1
    private var altaPendiente = -1

    private val anillo = IntArray(K20_ANILLO)
    private var anilloN = 0

    private var zwPendiente = 0
    private var zwPrevOk = false
    private var zwRacha = 0
    private var zwUnidad = 0
    private var zwLugar = ""

    private var enSecuencia = false
    private var etiquetasPendientes = 0
    private var etiquetaUnidad = 0
    private var etiquetaLugar = ""
    private var etiquetaMuestra = ""

    private val palabra = StringBuilder()
    private var palabraLargo = 0
    private var hayLatina = false
    private var hayCirilica = false
    private var hayGriegaConfundible = false

    /** Cierra el texto anterior y empieza una unidad nueva (bloque, celda, elemento) con su [ubicacion]. */
    fun nuevaUnidad(ubicacion: String) {
        cerrarUnidad()
        lugar = ubicacion
        unidad++
    }

    /** Termina el texto: resuelve lo que quedó pendiente. */
    fun finalizar() {
        cerrarUnidad()
    }

    private fun cerrarUnidad() {
        if (altaPendiente >= 0) {
            val a = altaPendiente
            altaPendiente = -1
            procesar(a)
        }
        vaciarPalabra()
        zwPendiente = 0 // Sin vecino siguiente: es legítimo.
        vaciarEtiquetas()
        enSecuencia = false
        prev = -1
    }

    fun alimentar(s: CharSequence, ini: Int, fin: Int) {
        var i = ini
        while (i < fin) {
            val ch = s[i]
            if (altaPendiente >= 0) {
                val a = altaPendiente
                altaPendiente = -1
                if (Character.isLowSurrogate(ch)) {
                    procesar(Character.toCodePoint(a.toChar(), ch))
                    i++
                    continue
                }
                procesar(a)
            }
            if (Character.isHighSurrogate(ch)) {
                if (i + 1 < fin) {
                    val sig = s[i + 1]
                    if (Character.isLowSurrogate(sig)) {
                        procesar(Character.toCodePoint(ch, sig))
                        i += 2
                        continue
                    }
                    procesar(ch.code)
                } else {
                    altaPendiente = ch.code
                }
                i++
                continue
            }
            procesar(ch.code)
            i++
        }
    }

    private fun procesar(c: Int) {
        for (k in casos.values) {
            if (k.restantes > 0) {
                k.muestra.appendCodePoint(c)
                k.restantes--
            }
        }
        anillo[anilloN % K20_ANILLO] = c
        anilloN++

        val esZw = c == 0x200C || c == 0x200D
        if (zwPendiente != 0) {
            if (esZw) {
                zwRacha++
            } else {
                if (zwPrevOk && k20EsAsciiAlnum(c)) registrar(K20_INVISIBLE, zwRacha, zwUnidad, zwLugar, null)
                zwPendiente = 0
            }
        }
        clasificarEtiquetas(c)
        when {
            c == 0x202D || c == 0x202E -> registrarAqui(K20_BIDI_INVERSION)
            c in 0x202A..0x202C || c in 0x2066..0x2069 -> registrarAqui(K20_BIDI_CONTROL)
            c == 0x200B || c in 0x2060..0x2064 || c == 0x180E -> registrarAqui(K20_INVISIBLE)
            c == 0xFEFF -> if (total > 0) registrarAqui(K20_INVISIBLE)
            esZw -> if (zwPendiente == 0) {
                // Inicio de una racha: se decide cuando llega el carácter que la cierra.
                zwPendiente = c
                zwRacha = 1
                zwPrevOk = k20EsAsciiAlnum(prev)
                zwUnidad = unidad
                zwLugar = lugar
            }
        }
        if (Character.isLetter(c)) {
            if (palabraLargo <= K20_MAX_PALABRA) palabra.appendCodePoint(c)
            palabraLargo++
            when (Character.UnicodeScript.of(c)) {
                Character.UnicodeScript.LATIN -> hayLatina = true
                Character.UnicodeScript.CYRILLIC -> hayCirilica = true
                Character.UnicodeScript.GREEK -> if (c in K20_GRIEGAS_CONFUNDIBLES) hayGriegaConfundible = true
                else -> Unit
            }
        } else {
            vaciarPalabra()
        }
        total++
        // Línea siguiente: CRLF cuenta como un solo salto.
        if (porLineas && (c == '\r'.code || (c == '\n'.code && prev != '\r'.code))) unidad++
        prev = c
    }

    /** Etiquetas Unicode: legítimas solo dentro de una secuencia de bandera (U+1F3F4 + etiquetas + U+E007F). */
    private fun clasificarEtiquetas(c: Int) {
        val esEtiqueta = c in 0xE0000..0xE007F
        if (!esEtiqueta) {
            vaciarEtiquetas()
            enSecuencia = c == 0x1F3F4
            return
        }
        if (enSecuencia && c in 0xE0020..0xE007E) {
            if (etiquetasPendientes == 0) {
                etiquetaUnidad = unidad
                etiquetaLugar = lugar
                etiquetaMuestra = muestraDelAnillo()
            }
            etiquetasPendientes++
            return
        }
        if (enSecuencia && c == 0xE007F && etiquetasPendientes > 0) {
            etiquetasPendientes = 0
            enSecuencia = false
            return
        }
        vaciarEtiquetas()
        enSecuencia = false
        registrarAqui(K20_ETIQUETAS_UNICODE)
    }

    private fun vaciarEtiquetas() {
        if (etiquetasPendientes > 0) {
            registrar(K20_ETIQUETAS_UNICODE, etiquetasPendientes, etiquetaUnidad, etiquetaLugar, etiquetaMuestra)
            etiquetasPendientes = 0
        }
    }

    private fun vaciarPalabra() {
        if (palabraLargo > 0 && hayLatina && (hayCirilica || hayGriegaConfundible) && palabraLargo <= K20_MAX_PALABRA) {
            registrar(K20_ALFABETOS_MEZCLADOS, 1, unidad, lugar, palabra.toString())
        }
        palabra.setLength(0)
        palabraLargo = 0
        hayLatina = false
        hayCirilica = false
        hayGriegaConfundible = false
    }

    private fun muestraDelAnillo(): String {
        val n = minOf(anilloN, K20_ANILLO)
        val sb = StringBuilder()
        for (j in anilloN - n until anilloN) sb.appendCodePoint(anillo[j % K20_ANILLO])
        return sb.toString()
    }

    private fun registrarAqui(codigo: String) = registrar(codigo, 1, unidad, lugar, null)

    /** [muestraFija] `null` significa: tomar los caracteres de alrededor del primer caso. */
    private fun registrar(codigo: String, n: Int, unidadCaso: Int, lugarCaso: String, muestraFija: String?) {
        val k = casos.getValue(codigo)
        if (k.ocurrencias == 0) {
            k.ubicacion = if (porLineas) "Línea $unidadCaso" else lugarCaso
            if (muestraFija != null) {
                k.muestra.append(muestraFija)
            } else {
                k.muestra.append(muestraDelAnillo())
                k.restantes = K20_DESPUES
            }
        }
        if (k.ultimaUnidad != unidadCaso) {
            k.ultimaUnidad = unidadCaso
            k.lugares++
        }
        k.ocurrencias += n
    }

    fun hallazgos(): List<Hallazgo> =
        casos.values.filter { it.ocurrencias > 0 }.map { k ->
            val lugares = if (k.lugares == 1) "1 lugar distinto" else "${k.lugares} lugares distintos"
            Hallazgo(
                categoria = CategoriaHallazgo.TEXTO_CAMUFLADO,
                gravedad = k.gravedad,
                codigo = k.codigo,
                titulo = k.titulo,
                detalle = "${k.detalle} Aparece en $lugares.",
                ubicacion = k.ubicacion,
                muestra = muestraSegura(k.muestra.toString(), 40),
                ocurrencias = k.ocurrencias,
            )
        }
}

/**
 * Revisa el texto de todos los tramos del [Documento] (párrafos, títulos, listas anidadas, celdas de
 * tabla y bloques de código) en busca de caracteres que engañan a la vista. Es una reducción de riesgo:
 * solo informa, nunca modifica nada. Recorre el documento de forma iterativa, sin recursión.
 */
class DetectorTextoCamuflado : DetectorDocumento {
    override val nombre: String = "Texto camuflado"

    override fun detectar(documento: Documento): List<Hallazgo> {
        val ex = K20Explorador(porLineas = false)
        try {
            for ((i, bloque) in documento.bloques.withIndex()) {
                revisarBloque(ex, i + 1, bloque)
            }
            ex.finalizar()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Se devuelve lo reunido.
        }
        return ex.hallazgos()
    }

    private fun revisarBloque(ex: K20Explorador, numero: Int, raiz: Bloque) {
        val pila = ArrayDeque<Bloque>()
        pila.addLast(raiz)
        val raizTipo = tipoDe(raiz)
        val ubicacion = "Bloque $numero ($raizTipo)"
        while (pila.isNotEmpty()) {
            when (val b = pila.removeLast()) {
                is Parrafo -> unidad(ex, ubicacion, b.tramos)
                is Encabezado -> unidad(ex, ubicacion, b.tramos)
                is BloqueCodigo -> {
                    ex.nuevaUnidad(ubicacion)
                    ex.alimentar(b.texto, 0, b.texto.length)
                }
                is Tabla -> {
                    for (fila in b.filas) for (celda in fila) unidad(ex, ubicacion, celda.tramos)
                }
                is Lista -> {
                    // Se apilan al revés para conservar el orden de lectura.
                    for (el in b.elementos.asReversed()) {
                        for (hijo in el.bloques.asReversed()) pila.addLast(hijo)
                    }
                }
                else -> Unit
            }
        }
    }

    private fun unidad(ex: K20Explorador, ubicacion: String, tramos: List<Tramo>) {
        ex.nuevaUnidad(ubicacion)
        for (t in tramos) ex.alimentar(t.texto, 0, t.texto.length)
    }

    private fun tipoDe(b: Bloque): String = when (b) {
        is Parrafo -> "párrafo"
        is Encabezado -> "título"
        is Lista -> "lista"
        is Tabla -> "tabla"
        is BloqueCodigo -> "código"
        else -> "otro"
    }
}

/**
 * Igual que [DetectorTextoCamuflado] pero para archivos TXT, que no llegan como [Documento]. Decodifica
 * por trozos sin cargar el archivo entero: UTF-16 LE/BE si hay BOM y, si no, UTF-8 con reemplazo de los
 * bytes inválidos. Es una reducción de riesgo: solo informa.
 */
class DetectorTextoCamufladoPlano : DetectorArchivo {
    override val nombre: String = "Texto camuflado en TXT"
    override val formatos: Set<FormatoDocumento> = setOf(FormatoDocumento.TXT)

    override fun detectar(entrada: InputStream, limites: Limites): List<Hallazgo> {
        val ex = K20Explorador(porLineas = true)
        try {
            decodificar(entrada, limites, ex)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Se devuelve lo reunido.
        }
        ex.finalizar()
        return ex.hallazgos()
    }

    private fun decodificar(entrada: InputStream, limites: Limites, ex: K20Explorador) {
        val inicio = ByteArray(3)
        var n = 0
        while (n < inicio.size) {
            val k = entrada.read(inicio, n, inicio.size - n)
            if (k < 0) break
            n += k
        }
        var charset: Charset = Charsets.UTF_8
        var salto = 0
        if (n >= 2 && inicio[0] == 0xFF.toByte() && inicio[1] == 0xFE.toByte()) {
            charset = Charsets.UTF_16LE
            salto = 2
        } else if (n >= 2 && inicio[0] == 0xFE.toByte() && inicio[1] == 0xFF.toByte()) {
            charset = Charsets.UTF_16BE
            salto = 2
        }
        val decoder = charset.newDecoder()
            .onMalformedInput(CodingErrorAction.REPLACE)
            .onUnmappableCharacter(CodingErrorAction.REPLACE)
        val bytes = ByteBuffer.allocate(K20_TROZO)
        val chars = CharBuffer.allocate(K20_TROZO)
        bytes.put(inicio, salto, n - salto)
        var leidos = n.toLong()
        var hayMas = n == inicio.size
        while (true) {
            bytes.flip()
            drenar(decoder, bytes, chars, ex, false)
            bytes.compact()
            if (!hayMas || leidos >= limites.maxBytesEntrada) break
            val k = entrada.read(bytes.array(), bytes.position(), bytes.remaining())
            if (k < 0) break
            bytes.position(bytes.position() + k)
            leidos += k
        }
        bytes.flip()
        drenar(decoder, bytes, chars, ex, true)
        while (decoder.flush(chars).isOverflow) vaciar(chars, ex)
        vaciar(chars, ex)
    }

    private fun drenar(
        decoder: java.nio.charset.CharsetDecoder,
        bytes: ByteBuffer,
        chars: CharBuffer,
        ex: K20Explorador,
        fin: Boolean,
    ) {
        while (true) {
            val r = decoder.decode(bytes, chars, fin)
            vaciar(chars, ex)
            if (!r.isOverflow) break
        }
    }

    private fun vaciar(chars: CharBuffer, ex: K20Explorador) {
        chars.flip()
        ex.alimentar(chars, 0, chars.length)
        chars.clear()
    }
}
