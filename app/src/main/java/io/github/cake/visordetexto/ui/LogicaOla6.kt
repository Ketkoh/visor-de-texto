package io.github.cake.visordetexto.ui

import io.github.cake.visordetexto.core.formatearTamano
import io.github.cake.visordetexto.core.html.AvisosHtmlPagina
import io.github.cake.visordetexto.core.zip.ElementoCarpeta
import io.github.cake.visordetexto.core.zip.EntradaZip
import io.github.cake.visordetexto.core.zip.esRutaPeligrosaZip

/*
 * K-ola6: lógica pura del explorador de ZIP y de la vista de página HTML (sin Compose ni Android),
 * para probarla con JUnit local.
 */

// ---- Explorador de ZIP ----

/** "1 elemento" o "N elementos". */
fun textoElementos(n: Int): String = if (n == 1) "1 elemento" else "$n elementos"

/** Observaciones de una entrada unidas por coma, o null si no tiene. */
fun textoObservaciones(e: EntradaZip): String? =
    e.observaciones.takeIf { it.isNotEmpty() }?.joinToString(", ")

/**
 * Descripción accesible completa de una fila del explorador. Ejemplos: "Carpeta fotos, 12 elementos";
 * "Archivo informe.pdf, 2,0 MiB"; "Archivo datos.bin, 3 B, observaciones: cifrado".
 */
fun descripcionElementoZip(e: ElementoCarpeta): String = when (e) {
    is ElementoCarpeta.Subcarpeta -> {
        val base = "Carpeta ${e.nombre}, ${textoElementos(e.elementos)}"
        if (e.insegura) "$base, advertencia" else base
    }
    is ElementoCarpeta.Archivo -> {
        val tamano = if (e.entrada.carpeta) null else formatearTamano(e.entrada.sinComprimir.coerceAtLeast(0L))
        val obs = textoObservaciones(e.entrada)
        buildString {
            append(if (e.entrada.carpeta) "Carpeta " else "Archivo ")
            append(e.nombre)
            if (tamano != null) append(", ").append(tamano)
            if (obs != null) append(", observaciones: ").append(obs)
        }
    }
}

/** Texto visible de la miga raíz del explorador (el nombre del ZIP ya está en la barra superior). */
const val TEXTO_MIGA_RAIZ: String = "Raíz"

/** Encabezado de la franja de avisos del índice en el explorador: "Observaciones del ZIP (N)". */
fun tituloObservacionesZip(n: Int): String = "Observaciones del ZIP ($n)"

/**
 * Resumen de todo el ZIP (no solo de la carpeta actual): "Todo el ZIP: N archivos, M carpetas. Tamaño sin
 * comprimir: X. Tamaño comprimido: Y." Las carpetas cuentan tanto las entradas de carpeta como las deducidas
 * de las rutas ("a/b/c.txt" aporta "a" y "a/b"), igual que en el explorador. Las rutas peligrosas no aportan
 * carpetas (en el explorador van al grupo "Rutas no seguras").
 */
fun resumenZip(entradas: List<EntradaZip>): String {
    var archivos = 0
    val carpetas = HashSet<String>()
    var sin = 0L
    var comp = 0L
    for (e in entradas) {
        if (!e.carpeta) archivos++
        sin = sumarSaturado(sin, e.sinComprimir.coerceAtLeast(0L))
        comp = sumarSaturado(comp, e.comprimido.coerceAtLeast(0L))
        if (esRutaPeligrosaZip(e.nombre) || esRutaPeligrosaZip(e.nombre.replace('\\', '/')) || e.nombre.startsWith('\u0000')) {
            continue
        }
        val partes = e.nombre.replace('\\', '/').split('/').filter { it.isNotEmpty() && it != "." }
        val hasta = if (e.carpeta) partes.size else partes.size - 1
        for (i in 1..hasta) carpetas.add(partes.subList(0, i).joinToString("/"))
    }
    val textoArchivos = if (archivos == 1) "1 archivo" else "$archivos archivos"
    val textoCarpetas = if (carpetas.size == 1) "1 carpeta" else "${carpetas.size} carpetas"
    return "Todo el ZIP: $textoArchivos, $textoCarpetas. " +
        "Tamaño sin comprimir: ${formatearTamano(sin)}. Tamaño comprimido: ${formatearTamano(comp)}."
}

private fun sumarSaturado(a: Long, b: Long): Long = if (a > Long.MAX_VALUE - b) Long.MAX_VALUE else a + b

/**
 * Filtro de Buscar en el explorador: los elementos de la carpeta actual cuyo nombre contiene [filtro], sin
 * distinguir mayúsculas. Un filtro vacío (o solo espacios) no filtra.
 */
fun filtrarElementosZip(elementos: List<ElementoCarpeta>, filtro: String): List<ElementoCarpeta> {
    val f = filtro.trim()
    if (f.isEmpty()) return elementos
    return elementos.filter { it.nombre.contains(f, ignoreCase = true) }
}

/** Criterio de orden del explorador (S2). */
enum class OrdenZip(val etiqueta: String) {
    NOMBRE("Nombre"),
    TAMANO("Tamaño"),
    FECHA("Fecha"),
}

/**
 * Ordena [elementos] según [orden]. Las carpetas (con "Rutas no seguras" primero) siempre van antes que los
 * archivos y entre ellas se mantiene el orden por nombre. Por tamaño y por fecha, los archivos van del mayor
 * al menor y del más reciente al más antiguo; los empates se resuelven por nombre.
 */
fun ordenarElementosZip(elementos: List<ElementoCarpeta>, orden: OrdenZip): List<ElementoCarpeta> {
    val carpetas = elementos.filterIsInstance<ElementoCarpeta.Subcarpeta>()
    val archivos = elementos.filterIsInstance<ElementoCarpeta.Archivo>()
    val porNombre = compareBy<ElementoCarpeta.Archivo, String>(String.CASE_INSENSITIVE_ORDER) { it.nombre }
    val ordenados = when (orden) {
        OrdenZip.NOMBRE -> archivos.sortedWith(porNombre)
        OrdenZip.TAMANO -> archivos.sortedWith(compareByDescending<ElementoCarpeta.Archivo> { it.entrada.sinComprimir }.then(porNombre))
        // "aaaa-mm-dd hh:mm" se ordena bien como texto; una fecha vacía queda al final.
        OrdenZip.FECHA -> archivos.sortedWith(compareByDescending<ElementoCarpeta.Archivo> { it.entrada.fecha }.then(porNombre))
    }
    return carpetas + ordenados
}

/** Título de la barra superior para un archivo abierto desde un ZIP: "informe.pdf · en datos.zip". */
fun tituloDesdeZip(nombre: String, nombreZip: String): String = "$nombre · en $nombreZip"

/** Motivo de la herramienta "Guardar copia del archivo" fuera de un ZIP. */
const val MOTIVO_SOLO_ZIP = "Solo para archivos abiertos desde un ZIP."

// ---- Vista de página HTML ----

/** Vista elegida para un HTML. */
enum class ModoHtml { TEXTO, PAGINA }

/** Mensaje cuando la vista de página se cae (proceso de render perdido). */
const val MENSAJE_PAGINA_FALLO = "La vista de página se cerró por un error; se muestra el texto."

private fun plural(n: Int, singular: String, plural: String) = if (n == 1) "1 $singular" else "$n $plural"

/**
 * Aviso compacto de la vista de página, o null si no hay nada que avisar. Ejemplo: "No se ejecutan 2 scripts
 * ni se cargan 4 recursos externos." Con formularios: "No se ejecuta 1 script, no se cargan 2 recursos
 * externos ni se envía 1 formulario."
 */
fun textoAvisosPagina(avisos: AvisosHtmlPagina): String? {
    val partes = ArrayList<String>()
    if (avisos.scripts > 0) partes += "se ejecuta" + (if (avisos.scripts == 1) "" else "n") + " " + plural(avisos.scripts, "script", "scripts")
    if (avisos.recursosExternos > 0) {
        partes += "se carga" + (if (avisos.recursosExternos == 1) "" else "n") + " " +
            plural(avisos.recursosExternos, "recurso externo", "recursos externos")
    }
    if (avisos.formularios > 0) {
        partes += "se envía" + (if (avisos.formularios == 1) "" else "n") + " " + plural(avisos.formularios, "formulario", "formularios")
    }
    if (partes.isEmpty()) return null
    return when (partes.size) {
        1 -> "No ${partes[0]}."
        2 -> "No ${partes[0]} ni ${partes[1]}."
        else -> "No ${partes[0]}, no ${partes[1]} ni ${partes[2]}."
    }
}

/** Qué hace "Abrir en el navegador" con un enlace tocado en la vista de página. */
enum class AccionEnlace {
    /** http o https: ACTION_VIEW con CATEGORY_BROWSABLE. */
    NAVEGADOR,

    /** mailto: ACTION_SENDTO. */
    CORREO,

    /** Cualquier otro esquema: no se abre. */
    NO_PERMITIDO,
}

/**
 * Acción para [url] según su esquema (sin distinguir mayúsculas). Solo http, https y mailto se abren; los
 * espacios iniciales o finales hacen que no se permita, para no interpretar la URL de dos maneras.
 */
fun accionEnlace(url: String): AccionEnlace {
    if (url != url.trim() || url.any { it.isISOControl() }) return AccionEnlace.NO_PERMITIDO
    val u = url.lowercase()
    return when {
        u.startsWith("http://") && u.length > 7 -> AccionEnlace.NAVEGADOR
        u.startsWith("https://") && u.length > 8 -> AccionEnlace.NAVEGADOR
        u.startsWith("mailto:") && u.length > 7 -> AccionEnlace.CORREO
        else -> AccionEnlace.NO_PERMITIDO
    }
}

/** Texto del diálogo de enlace. */
const val TEXTO_DIALOGO_ENLACE = "El enlace se abrirá fuera de la aplicación, con otra app que elijas. Revisa la dirección antes de abrirla."

/** Mensaje si ninguna app puede abrir el enlace. */
const val MENSAJE_SIN_APP_ENLACE = "No hay ninguna app que pueda abrir este enlace."
