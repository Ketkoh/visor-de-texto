package io.github.cake.visordetexto.core.documento.lectores

import io.github.cake.visordetexto.core.documento.Aviso
import io.github.cake.visordetexto.core.documento.Celda
import io.github.cake.visordetexto.core.documento.CodigoAviso
import io.github.cake.visordetexto.core.documento.CodigoError
import io.github.cake.visordetexto.core.documento.Limites
import io.github.cake.visordetexto.core.documento.Tabla
import io.github.cake.visordetexto.core.documento.Tramo
import java.io.InputStream
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler

/** Columna máxima (exclusiva) que aceptan los lectores de hojas de cálculo (límite de ODS y XLSX). */
internal const val oficinaMaxColumnas = 1_048_576

/** Columnas que se conservan por tabla; las siguientes se descartan con aviso. */
internal const val oficinaColumnasVisibles = 1000

/** Caracteres máximos por párrafo o celda en ODS y ODP. */
internal const val oficinaMaxTexto = 100_000

/** Agrega [texto] a [destino] sin pasar de [oficinaMaxTexto]; lo que sobra se descarta y se anota. */
internal fun oficinaAnexar(destino: StringBuilder, texto: String, presupuesto: OficinaPresupuesto) {
    val libre = oficinaMaxTexto - destino.length
    if (texto.length <= libre) {
        destino.append(texto)
    } else {
        if (libre > 0) destino.append(texto, 0, libre)
        presupuesto.textoCortado = true
    }
}

/** Como [oficinaAnexar] pero repite [c] [veces] veces sin crear el texto completo. */
internal fun oficinaAnexarRepetido(destino: StringBuilder, c: Char, veces: Int, presupuesto: OficinaPresupuesto) {
    val libre = maxOf(0, oficinaMaxTexto - destino.length)
    val n = minOf(veces, libre)
    for (i in 0 until n) destino.append(c)
    if (veces > n) presupuesto.textoCortado = true
}

/** Avisos comunes de las hojas y tablas OpenDocument/XLSX: texto cortado y columnas descartadas. */
internal fun oficinaAvisosComunes(presupuesto: OficinaPresupuesto): List<Aviso> {
    val r = ArrayList<Aviso>()
    if (presupuesto.textoCortado) {
        r.add(Aviso(CodigoAviso.LIMITE_ALCANZADO, "Se cortó el texto de algunos párrafos o celdas al superar $oficinaMaxTexto caracteres"))
    }
    if (presupuesto.columnasTotales > oficinaColumnasVisibles) {
        r.add(Aviso(CodigoAviso.LIMITE_ALCANZADO, "Se muestran $oficinaColumnasVisibles de ${presupuesto.columnasTotales} columnas"))
    }
    return r
}

/**
 * Presupuesto de bloques de un documento. Cuenta bloques, filas, celdas y elementos contra
 * `maxBloques`. Una vez agotado, [gastar] devuelve `false` y deja [truncado] en `true`.
 */
internal class OficinaPresupuesto(private val maximo: Int) {
    private var usado = 0L

    /** Unidades que todavía se pueden gastar. */
    val restante: Long get() = maxOf(0L, maximo - usado)

    /** `true` si se descartó texto de algún párrafo o celda por superar [oficinaMaxTexto]. */
    var textoCortado = false

    /** Mayor ancho real (en columnas) visto en una tabla; sirve para avisar si se recortó a [oficinaColumnasVisibles]. */
    var columnasTotales = 0

    /** Cobra [n] unidades sin comprobar el tope (ya se verificó que caben). */
    fun cobrar(n: Long) {
        usado += n
    }

    /** `true` si se descartó contenido por falta de presupuesto. */
    var truncado = false
        private set

    /** Intenta gastar [n] unidades; `false` si no alcanzan. */
    fun gastar(n: Int = 1): Boolean {
        if (truncado || usado + n > maximo) {
            truncado = true
            return false
        }
        usado += n
        return true
    }

    /** Marca el documento como cortado por una causa distinta al agotamiento directo. */
    fun marcarTruncado() {
        truncado = true
    }
}

/** Fila de una hoja guardada de forma dispersa: solo las celdas con contenido y su columna. */
internal class OficinaFilaDispersa {
    val columnas = ArrayList<Int>()
    val celdas = ArrayList<Celda>()
    private var maxColumna = -1
    private var memo: List<Celda>? = null
    private var memoAncho = -1

    /** `true` si la fila no tiene celdas con contenido. */
    val vacia: Boolean get() = columnas.isEmpty()

    /** Ancho mínimo para mostrar la fila (última columna con contenido más uno). */
    val ancho: Int get() = maxColumna + 1

    /** Agrega [celda] en [columna], repetida [veces], gastando una unidad por celda. */
    fun agregar(columna: Long, celda: Celda, veces: Long, presupuesto: OficinaPresupuesto) {
        presupuesto.columnasTotales = maxOf(presupuesto.columnasTotales, minOf(columna + veces, oficinaMaxColumnas.toLong()).toInt())
        var i = 0L
        while (i < veces) {
            val c = columna + i
            if (c >= oficinaColumnasVisibles) break
            if (!presupuesto.gastar(1)) break
            columnas.add(c.toInt())
            celdas.add(celda)
            if (c.toInt() > maxColumna) maxColumna = c.toInt()
            i++
        }
    }

    /** Lista de celdas con huecos rellenos hasta [anchoTotal]. Se reutiliza si se repite el ancho. */
    fun alineada(anchoTotal: Int, vacio: Celda): List<Celda> {
        val guardada = memo
        if (guardada != null && memoAncho == anchoTotal) return guardada
        val r = ArrayList<Celda>(anchoTotal)
        for (i in 0 until anchoTotal) r.add(vacio)
        for (k in columnas.indices) r[columnas[k]] = celdas[k]
        memo = r
        memoAncho = anchoTotal
        return r
    }
}

/**
 * Acumula las filas de una hoja. Las filas vacías se cuentan sin crear objetos y solo se
 * materializan si después aparece una fila con contenido (así se recortan las vacías del final).
 */
internal class OficinaConstructorHoja(private val presupuesto: OficinaPresupuesto) {
    private val filas = ArrayList<OficinaFilaDispersa>()
    private val filaVacia = OficinaFilaDispersa()
    private var pendientes = 0L

    /** Anota [n] filas vacías consecutivas. */
    fun vacias(n: Long) {
        pendientes += n
    }

    /** Agrega [fila] repetida [veces]. Las celdas de la primera copia ya se gastaron al crearlas. */
    fun agregar(fila: OficinaFilaDispersa, veces: Long) {
        if (fila.vacia) {
            vacias(veces)
            return
        }
        if (filas.isEmpty()) pendientes = 0 // las filas vacías iniciales se recortan
        var k = 0L
        while (k < pendientes) {
            if (!presupuesto.gastar(1)) {
                pendientes = 0
                return
            }
            filas.add(filaVacia)
            k++
        }
        pendientes = 0
        var i = 0L
        while (i < veces) {
            if (!presupuesto.gastar(if (i == 0L) 1 else 1 + fila.celdas.size)) return
            filas.add(fila)
            i++
        }
    }

    /**
     * Construye la tabla sin filas ni columnas vacías al final, o `null` si no hay contenido.
     * Las celdas de relleno de los huecos se cobran al presupuesto; si no caben, se cortan las filas.
     */
    fun construir(): Tabla? {
        var n = filas.size
        while (n > 0 && filas[n - 1].vacia) n--
        if (n == 0) return null
        var ancho = 0
        for (i in 0 until n) if (filas[i].ancho > ancho) ancho = filas[i].ancho
        if (ancho == 0) return null
        val libre = presupuesto.restante
        var relleno = 0L
        var validas = 0
        while (validas < n) {
            val extra = (ancho - filas[validas].celdas.size).toLong()
            if (relleno + extra > libre) break
            relleno += extra
            validas++
        }
        if (validas < n) presupuesto.marcarTruncado()
        if (validas == 0) return null
        presupuesto.cobrar(relleno)
        val vacio = Celda(emptyList())
        val salida = ArrayList<List<Celda>>(validas)
        for (i in 0 until validas) salida.add(filas[i].alineada(ancho, vacio))
        return Tabla(salida, false)
    }
}

/**
 * Lógica común de las tablas OpenDocument (ODS y ODP): filas y columnas repetidas sin crear
 * objetos para las vacías. Solo la tabla de primer nivel produce filas; las anidadas se aplanan.
 */
internal class OficinaTablaOdf(private val presupuesto: OficinaPresupuesto) {
    private var largoCelda = 0
    private var hoja = OficinaConstructorHoja(presupuesto)
    private var profundidad = 0
    private var fila: OficinaFilaDispersa? = null
    private var filaRepetida = 1L
    private var columna = 0L
    private var celdaRepetida = 1L
    private var parrafos: ArrayList<String>? = null

    /** `true` si hay una tabla abierta. */
    val activa: Boolean get() = profundidad > 0

    /** `true` si se está dentro de una celda de la tabla de primer nivel. */
    val enCelda: Boolean get() = parrafos != null

    fun inicioTabla() {
        profundidad++
        if (profundidad == 1) hoja = OficinaConstructorHoja(presupuesto)
    }

    fun inicioFila(a: Attributes) {
        if (profundidad != 1) return
        fila = OficinaFilaDispersa()
        columna = 0
        filaRepetida = oficinaRepeticion(XmlSeguro.atributo(a, "number-rows-repeated"))
    }

    fun inicioCelda(a: Attributes) {
        if (profundidad != 1 || fila == null) return
        celdaRepetida = oficinaRepeticion(XmlSeguro.atributo(a, "number-columns-repeated"))
        parrafos = ArrayList()
        largoCelda = 0
    }

    /** Agrega un párrafo de texto a la celda abierta. */
    fun parrafo(texto: String) {
        val lista = parrafos ?: return
        if (texto.isEmpty()) return
        val libre = oficinaMaxTexto - largoCelda - (if (lista.isEmpty()) 0 else 1)
        if (libre <= 0) {
            presupuesto.textoCortado = true
            return
        }
        val t = if (texto.length > libre) texto.substring(0, libre).also { presupuesto.textoCortado = true } else texto
        largoCelda += t.length + (if (lista.isEmpty()) 0 else 1)
        lista.add(t)
    }

    fun finCelda() {
        if (profundidad != 1) return
        val p = parrafos ?: return
        parrafos = null
        val f = fila ?: return
        val texto = p.joinToString("\n")
        if (texto.isNotBlank()) {
            f.agregar(columna, Celda(listOf(Tramo(texto))), celdaRepetida, presupuesto)
        }
        columna += celdaRepetida
    }

    fun finFila() {
        if (profundidad != 1) return
        val f = fila ?: return
        fila = null
        parrafos = null
        hoja.agregar(f, filaRepetida)
    }

    /** Cierra una tabla; devuelve la tabla construida si era la de primer nivel y tiene contenido. */
    fun finTabla(): Tabla? {
        profundidad--
        if (profundidad != 0) return null
        fila = null
        parrafos = null
        return hoja.construir()
    }
}

/** Valor de `number-*-repeated`: al menos 1; un valor ilegible cuenta como 1. */
internal fun oficinaRepeticion(valor: String?): Long =
    (valor?.trim()?.toLongOrNull() ?: 1L).coerceIn(1L, Int.MAX_VALUE.toLong())

/** Lee el ZIP seleccionando entradas. Un ZIP sin ninguna entrada es un archivo dañado. */
internal fun oficinaLeerZip(entrada: InputStream, limites: Limites, quiere: (String) -> Boolean): ZipLeido {
    val z = ZipSeguro(entrada, limites).leerSeleccion(quiere)
    if (z.nombres.isEmpty()) throw ErrorLectura(CodigoError.DANADO, "El archivo no es un ZIP válido")
    return z
}

/** Lanza CIFRADO si el paquete OOXML trae las entradas de cifrado. */
internal fun oficinaRechazarCifradoOoxml(z: ZipLeido) {
    if (z.nombres.any { it == "EncryptionInfo" || it == "EncryptedPackage" }) {
        throw ErrorLectura(CodigoError.CIFRADO, "El documento está cifrado o protegido con contraseña")
    }
}

/** Lanza CIFRADO si el manifiesto OpenDocument declara datos de cifrado (búsqueda de texto, tolera DOCTYPE). */
internal fun oficinaRechazarCifradoOdf(z: ZipLeido) {
    val manifiesto = z.contenidos["META-INF/manifest.xml"] ?: return
    if (String(manifiesto, Charsets.ISO_8859_1).contains("encryption-data")) {
        throw ErrorLectura(CodigoError.CIFRADO, "El documento está cifrado o protegido con contraseña")
    }
}

/** Resuelve [destino] (de un archivo de relaciones) respecto de [directorio] (por ejemplo "xl/"). */
internal fun oficinaResolverRuta(directorio: String, destino: String): String {
    val origen = if (destino.startsWith("/")) destino.trimStart('/') else directorio + destino
    val partes = ArrayList<String>()
    for (p in origen.split('/')) {
        when (p) {
            "", "." -> Unit
            ".." -> if (partes.isNotEmpty()) partes.removeAt(partes.lastIndex)
            else -> partes.add(p)
        }
    }
    return partes.joinToString("/")
}

/** Valor del atributo `r:id` (con prefijo), distinto del `id` numérico sin prefijo. */
internal fun oficinaIdRelacion(a: Attributes): String? {
    for (i in 0 until a.length) {
        if (XmlSeguro.local(a.getLocalName(i), a.getQName(i)) == "id" && a.getQName(i) != "id") return a.getValue(i)
    }
    return null
}

/** Lee un archivo `.rels` y devuelve Id a Target. */
internal fun oficinaLeerRelaciones(bytes: ByteArray): Map<String, String> {
    val r = HashMap<String, String>()
    XmlSeguro.analizar(
        bytes,
        object : DefaultHandler() {
            override fun startElement(uri: String?, localName: String?, qName: String?, a: Attributes) {
                if (XmlSeguro.local(localName, qName) == "Relationship") {
                    val id = XmlSeguro.atributo(a, "Id")
                    val destino = XmlSeguro.atributo(a, "Target")
                    if (id != null && destino != null) r[id] = destino
                }
            }
        },
    )
    return r
}
