package io.github.cake.visordetexto.core.zip

/** Ruta reservada del grupo de rutas no seguras. Empieza con un carácter nulo, que nunca se confunde con una carpeta real. */
const val RUTA_NO_SEGURAS_ZIP: String = "\u0000no-seguras"

/** Nombre visible del grupo de rutas no seguras. */
const val NOMBRE_NO_SEGURAS_ZIP: String = "Rutas no seguras"

/**
 * Elemento que se muestra al listar una carpeta de un ZIP.
 *
 * [nombre] es el texto para mostrar (los caracteres ocultos aparecen como `<U+XXXX>`); [ruta] es la ruta lógica
 * normalizada (con "/", sin "/" al inicio ni al final; la raíz es "") que se usa para navegar.
 */
sealed interface ElementoCarpeta {
    val nombre: String
    val ruta: String

    /**
     * Subcarpeta, real o deducida de las rutas de los archivos.
     *
     * @property elementos cantidad de elementos que se verían al abrirla (subcarpetas distintas más archivos).
     * @property insegura `true` para el grupo "Rutas no seguras".
     */
    data class Subcarpeta(
        override val nombre: String,
        override val ruta: String,
        val elementos: Int,
        val insegura: Boolean = false,
    ) : ElementoCarpeta

    /**
     * Archivo (o, dentro del grupo de rutas no seguras, cualquier entrada) con su [entrada] original.
     * Para extraerlo se usa [entrada], nunca [ruta].
     */
    data class Archivo(
        override val nombre: String,
        override val ruta: String,
        val entrada: EntradaZip,
    ) : ElementoCarpeta
}

/** Un tramo de las migas de pan: [nombre] visible y [ruta] a la que lleva. */
data class MigaZip(val nombre: String, val ruta: String)

private val COMPARADOR_NOMBRES: Comparator<String> = String.CASE_INSENSITIVE_ORDER

/** Normaliza una ruta de carpeta: "\" pasa a "/" y se quitan "/" repetidas, de inicio y de final. */
fun normalizarRutaZip(ruta: String): String =
    if (ruta == RUTA_NO_SEGURAS_ZIP) ruta else ruta.replace('\\', '/').split('/').filter { it.isNotEmpty() }.joinToString("/")

/** Componentes de un nombre de entrada: "\" cuenta como "/" y se descartan los vacíos y ".". */
private fun componentes(nombre: String): List<String> =
    nombre.replace('\\', '/').split('/').filter { it.isNotEmpty() && it != "." }

/** Una entrada es insegura si su nombre original o el normalizado es una ruta peligrosa. */
private fun esInsegura(e: EntradaZip): Boolean =
    esRutaPeligrosaZip(e.nombre) || esRutaPeligrosaZip(e.nombre.replace('\\', '/')) ||
        e.nombre.startsWith('\u0000')

/**
 * Lista el contenido de la carpeta [ruta] ("" es la raíz): primero las subcarpetas y luego los archivos, cada
 * grupo ordenado por nombre sin distinguir mayúsculas.
 *
 * Deduce las carpetas implícitas ("a/b/c.txt" crea "a" y "a/b"). Las rutas peligrosas (con "..", absolutas o con
 * letra de unidad) no se recrean como carpetas: se muestran en la raíz dentro del grupo [NOMBRE_NO_SEGURAS_ZIP]
 * (ruta [RUTA_NO_SEGURAS_ZIP]), que aparece al principio de las subcarpetas, con su nombre visible completo.
 * Es reducción de riesgo: no garantiza que lo demás sea seguro.
 */
fun contenidoDeCarpeta(entradas: List<EntradaZip>, ruta: String): List<ElementoCarpeta> {
    val destino = normalizarRutaZip(ruta)
    if (destino == RUTA_NO_SEGURAS_ZIP) {
        return entradas.filter(::esInsegura)
            .sortedWith(compareBy(COMPARADOR_NOMBRES) { nombreVisibleZip(it.nombre) })
            .map { ElementoCarpeta.Archivo(nombreVisibleZip(it.nombre), RUTA_NO_SEGURAS_ZIP + "/" + it.posicion, it) }
    }
    val prefijo = if (destino.isEmpty()) emptyList() else destino.split('/')
    val n = prefijo.size

    class Acumulado {
        val subcarpetas = HashSet<String>()
        var archivos = 0
        val total: Int get() = subcarpetas.size + archivos
    }

    val carpetas = LinkedHashMap<String, Acumulado>()
    val archivos = ArrayList<EntradaZip>()
    var inseguras = 0
    for (e in entradas) {
        if (esInsegura(e)) {
            inseguras++
            continue
        }
        val c = componentes(e.nombre)
        if (c.size <= n || c.subList(0, n) != prefijo) continue
        val esArchivo = !e.carpeta
        if (c.size == n + 1 && esArchivo) {
            archivos.add(e)
            continue
        }
        val acumulado = carpetas.getOrPut(c[n]) { Acumulado() }
        if (c.size >= n + 2) {
            if (c.size == n + 2 && esArchivo) acumulado.archivos++ else acumulado.subcarpetas.add(c[n + 1])
        }
    }

    val resultado = ArrayList<ElementoCarpeta>()
    if (n == 0 && inseguras > 0) {
        resultado.add(ElementoCarpeta.Subcarpeta(NOMBRE_NO_SEGURAS_ZIP, RUTA_NO_SEGURAS_ZIP, inseguras, true))
    }
    carpetas.entries
        .sortedWith(compareBy(COMPARADOR_NOMBRES) { nombreVisibleZip(it.key) })
        .mapTo(resultado) { (nombre, acumulado) ->
            val rutaHija = if (destino.isEmpty()) nombre else "$destino/$nombre"
            ElementoCarpeta.Subcarpeta(nombreVisibleZip(nombre), rutaHija, acumulado.total)
        }
    archivos
        .sortedWith(compareBy(COMPARADOR_NOMBRES) { nombreVisibleZip(componentes(it.nombre).last()) })
        .mapTo(resultado) {
            val nombre = componentes(it.nombre).last()
            val rutaArchivo = if (destino.isEmpty()) nombre else "$destino/$nombre"
            ElementoCarpeta.Archivo(nombreVisibleZip(nombre), rutaArchivo, it)
        }
    return resultado
}

/** Ruta de la carpeta que contiene a [ruta]: "a/b" da "a", "a" da "" y la raíz (o el grupo de rutas no seguras) da "". */
fun rutaPadre(ruta: String): String {
    val r = normalizarRutaZip(ruta)
    if (r == RUTA_NO_SEGURAS_ZIP) return ""
    val i = r.lastIndexOf('/')
    return if (i < 0) "" else r.substring(0, i)
}

/** Migas de pan hasta [ruta], sin incluir la raíz: "a/b" da [a, a/b]. El grupo de rutas no seguras da una sola miga. */
fun migasDe(ruta: String): List<MigaZip> {
    val r = normalizarRutaZip(ruta)
    if (r.isEmpty()) return emptyList()
    if (r == RUTA_NO_SEGURAS_ZIP) return listOf(MigaZip(NOMBRE_NO_SEGURAS_ZIP, RUTA_NO_SEGURAS_ZIP))
    val partes = r.split('/')
    return partes.indices.map { i -> MigaZip(nombreVisibleZip(partes[i]), partes.subList(0, i + 1).joinToString("/")) }
}
