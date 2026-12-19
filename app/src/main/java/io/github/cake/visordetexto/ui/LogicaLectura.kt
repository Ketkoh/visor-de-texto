package io.github.cake.visordetexto.ui

import io.github.cake.visordetexto.core.analisis.Gravedad
import io.github.cake.visordetexto.core.analisis.Hallazgo
import io.github.cake.visordetexto.core.documento.Bloque
import io.github.cake.visordetexto.core.documento.BloqueCodigo
import io.github.cake.visordetexto.core.documento.Encabezado
import io.github.cake.visordetexto.core.documento.FilaPreparada
import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.Imagen
import io.github.cake.visordetexto.core.documento.Lista
import io.github.cake.visordetexto.core.documento.Parrafo
import io.github.cake.visordetexto.core.documento.Separador
import io.github.cake.visordetexto.core.documento.Tabla
import io.github.cake.visordetexto.core.documento.Tramo
import io.github.cake.visordetexto.core.documento.anchoNumeroLinea

/*
 * K-ola5: lógica pura de la interfaz de lectura (sin Compose ni Android), para probarla con JUnit
 * local: qué barras se muestran, qué lista la hoja de herramientas, cómo se agrupan los hallazgos,
 * qué campos muestra Información y la búsqueda en la vista de bloques.
 */

// ---- Barras ----

/**
 * true si las barras de lectura deben verse. Con un lector de pantalla activo (exploración táctil,
 * por ejemplo TalkBack) quedan siempre visibles: ocultarlas con un toque no es accesible.
 */
fun barrasVisibles(ocultasPorUsuario: Boolean, lectorPantallaActivo: Boolean): Boolean =
    lectorPantallaActivo || !ocultasPorUsuario

// ---- Hoja de herramientas ----

/** Herramientas de la hoja: todas las de [estados] menos "Leer en voz alta", que va en la barra inferior. */
fun herramientasDeHoja(estados: List<EstadoHerramienta>): List<EstadoHerramienta> =
    estados.filter { it.herramienta != Herramienta.LEER_EN_VOZ_ALTA }

/** Tema del botón "(i)" de cada herramienta; null si no tiene texto de ayuda. */
fun temaAyudaDe(h: Herramienta): TemaAyuda? = when (h) {
    Herramienta.CONVERTIR -> TemaAyuda.CONVERTIR
    Herramienta.GUARDAR_PDF -> TemaAyuda.GUARDAR_PDF
    Herramienta.REPARAR, Herramienta.DESHACER_REPARACION -> TemaAyuda.REPARAR
    Herramienta.METADATOS -> TemaAyuda.METADATOS
    Herramienta.EDITAR -> TemaAyuda.EDITAR_COPIA
    Herramienta.GUARDAR_COPIA_ZIP -> TemaAyuda.GUARDAR_COPIA_ZIP
    Herramienta.LEER_EN_VOZ_ALTA -> TemaAyuda.NARRADOR
    Herramienta.INFORMACION -> null
}

/** Texto accesible de una fila: la etiqueta, y ", no disponible" si no se puede usar. */
fun descripcionHerramienta(e: EstadoHerramienta): String =
    if (e.disponible) e.herramienta.etiqueta else "${e.herramienta.etiqueta}, no disponible"

/** Texto accesible del botón "(i)" de [etiqueta]. */
fun descripcionAyuda(etiqueta: String): String = "Información sobre $etiqueta"

// ---- Análisis ----

/** Hallazgos del panel de Análisis repartidos: los que siempre se ven y los informativos. */
data class GruposHallazgos(val principales: List<Hallazgo>, val informativos: List<Hallazgo>)

/** PELIGRO y PRECAUCIÓN van en [GruposHallazgos.principales]; INFORMATIVO, aparte (desplegable). */
fun agruparHallazgos(hallazgos: List<Hallazgo>): GruposHallazgos =
    GruposHallazgos(
        principales = hallazgos.filter { it.gravedad >= Gravedad.PRECAUCION },
        informativos = hallazgos.filter { it.gravedad == Gravedad.INFORMATIVO },
    )

/** Con información detallada los informativos se ven desplegados; si no, solo cuando se pide. */
fun informativosDesplegados(detallado: Boolean, desplegadosPorUsuario: Boolean): Boolean =
    detallado || desplegadosPorUsuario

/** Rótulo del desplegable de informativos. */
fun textoVerInformativos(cantidad: Int): String =
    if (cantidad == 1) "Ver 1 aviso informativo" else "Ver $cantidad avisos informativos"

// ---- Metadatos ----

/** Nota del panel de metadatos cuando no se puede guardar una copia limpia, con el formato real. */
fun textoSoloVerMetadatos(formato: FormatoDocumento?): String {
    val donde = if (formato == null) "este formato" else formato.name
    return "En $donde no se puede guardar una copia sin metadatos; solo se pueden ver."
}

// ---- Información ----

/**
 * Datos del panel Información. [basicos] son nombre, tamaño y tipo; [tecnicos] solo se muestran con
 * información detallada (MIME, codificación, saltos de línea, líneas).
 */
data class DatosInformacion(val basicos: List<Pair<String, String>>, val tecnicos: List<Pair<String, String>>)

/** Campos que se muestran: los básicos siempre; los técnicos solo con [detallado]. */
fun camposInformacion(datos: DatosInformacion, detallado: Boolean): List<Pair<String, String>> =
    if (detallado) datos.basicos + datos.tecnicos else datos.basicos

/** Nombre legible del tipo de archivo para el modo básico de Información. */
fun nombreTipo(formato: FormatoDocumento?): String = when (formato) {
    null -> "Texto"
    FormatoDocumento.TXT -> "Texto (TXT)"
    FormatoDocumento.MD -> "Markdown (MD)"
    FormatoDocumento.DOCX -> "Documento de Word (DOCX)"
    FormatoDocumento.ODT -> "Documento de LibreOffice (ODT)"
    FormatoDocumento.XLSX -> "Hoja de cálculo de Excel (XLSX)"
    FormatoDocumento.ODS -> "Hoja de cálculo de LibreOffice (ODS)"
    FormatoDocumento.PPTX -> "Presentación de PowerPoint (PPTX)"
    FormatoDocumento.ODP -> "Presentación de LibreOffice (ODP)"
    else -> formato.name
}

// ---- Números de línea ----

/** En la vista de texto: los archivos de código siempre llevan números; el resto, solo si se activó la opción. */
fun mostrarNumerosDeLinea(esCodigo: Boolean, opcionNumerosTxt: Boolean): Boolean = esCodigo || opcionNumerosTxt

/** Dígitos reservados para los números de línea mientras no hay con qué estimar el total. */
const val DIGITOS_MINIMOS_NUMERO = 4

/**
 * K-ola5 (P6): dígitos de la columna de números, estables mientras se indexa.
 *
 * Con el total conocido se usa el total. Mientras se indexa, se estima el total con [progreso]
 * (líneas conocidas / progreso) y, sin progreso útil (< 1 %), se reservan [DIGITOS_MINIMOS_NUMERO].
 * Nunca devuelve menos que [anterior]: el ancho solo crece, no salta hacia atrás.
 */
fun digitosNumeroLinea(totalLineas: Long?, lineasConocidas: Long, progreso: Float, anterior: Int): Int {
    val estimado: Long? = when {
        totalLineas != null -> totalLineas
        progreso >= 0.01f -> (lineasConocidas / progreso.toDouble()).toLong()
        else -> null
    }
    val digitos = if (estimado == null) {
        DIGITOS_MINIMOS_NUMERO
    } else {
        anchoNumeroLinea(maxOf(estimado, lineasConocidas))
    }
    return maxOf(anterior, digitos)
}

// ---- Posición de lectura ----

/** Posición que se guarda en recientes: número de línea (desde 1) en TEXTO e índice de fila en BLOQUES. */
fun posicionParaGuardar(ruta: RutaVista, primeraVisible: Int): Long? = when (ruta) {
    RutaVista.TEXTO -> primeraVisible.coerceAtLeast(0) + 1L
    RutaVista.BLOQUES -> primeraVisible.coerceAtLeast(0).toLong()
    else -> null
}

/** Índice de la lista al que se desplaza al restaurar [posicion] (inversa de [posicionParaGuardar]). */
fun indiceParaRestaurar(ruta: RutaVista, posicion: Long): Int {
    val indice = if (ruta == RutaVista.TEXTO) posicion - 1L else posicion
    return indice.coerceIn(0L, (Int.MAX_VALUE - 1).toLong()).toInt()
}

// ---- Búsqueda en la vista de bloques ----

/** Resultado de buscar en las filas de la vista de bloques. */
sealed interface ResultadoBusquedaFilas {
    /** Encontrado en la fila [indice] (desde 0). */
    data class Encontrada(val indice: Int) : ResultadoBusquedaFilas

    /** Se buscó desde una coincidencia anterior y no hay más hasta el final. */
    data object AlFinal : ResultadoBusquedaFilas

    /** No hay ninguna coincidencia en todo el documento. */
    data object SinResultados : ResultadoBusquedaFilas

    /** Consulta vacía. */
    data object ConsultaVacia : ResultadoBusquedaFilas
}

/** Texto plano de una fila preparada, para buscar en ella. */
fun textoDeFilaPreparada(fila: FilaPreparada): String = when (fila) {
    is FilaPreparada.DeBloque -> textoDeBloque(fila.bloque)
    is FilaPreparada.DeTabla -> fila.celdas.joinToString(" ") { textoDeTramos(it.tramos) }
    is FilaPreparada.DeCodigo -> fila.texto
    is FilaPreparada.AvisoColumnas -> fila.texto
}

private fun textoDeTramos(tramos: List<Tramo>): String = tramos.joinToString("") { it.texto }

private fun textoDeBloque(b: Bloque): String = when (b) {
    is Encabezado -> textoDeTramos(b.tramos)
    is Parrafo -> textoDeTramos(b.tramos)
    is Lista -> b.elementos.joinToString("\n") { e -> e.bloques.joinToString("\n") { textoDeBloque(it) } }
    is Tabla -> b.filas.joinToString("\n") { f -> f.joinToString(" ") { textoDeTramos(it.tramos) } }
    is BloqueCodigo -> b.texto
    is Imagen -> b.textoAlternativo.orEmpty()
    Separador -> ""
}

/** Pasa a minúscula solo A-Z (igual que la búsqueda del visor de texto: "Ignorar mayúsculas (solo A-Z)"). */
private fun plegarAscii(texto: String): String {
    val sb = StringBuilder(texto.length)
    for (c in texto) sb.append(if (c in 'A'..'Z') c + ('a' - 'A') else c)
    return sb.toString()
}

/**
 * Busca [consulta] en [textos]. Sin [ultima] (búsqueda nueva) busca desde el principio; con [ultima]
 * (Siguiente) busca a partir de la fila siguiente y, si no hay más, devuelve AlFinal: el próximo
 * Siguiente, con [ultima] nula, vuelve a empezar desde el principio.
 */
fun buscarEnFilas(textos: List<String>, consulta: String, ignorarMayusculas: Boolean, ultima: Int?): ResultadoBusquedaFilas {
    if (consulta.isEmpty()) return ResultadoBusquedaFilas.ConsultaVacia
    val aguja = if (ignorarMayusculas) plegarAscii(consulta) else consulta
    val desde = if (ultima == null) 0 else ultima + 1
    for (i in desde until textos.size) {
        val heno = if (ignorarMayusculas) plegarAscii(textos[i]) else textos[i]
        if (heno.contains(aguja)) return ResultadoBusquedaFilas.Encontrada(i)
    }
    return if (ultima == null) ResultadoBusquedaFilas.SinResultados else ResultadoBusquedaFilas.AlFinal
}

/**
 * Ancho máximo, en píxeles, del contenido desplazable sin ajuste. Las restricciones de Compose admiten
 * más, pero con este tope el cálculo queda lejos de sus límites; lo que no entra se marca como cortado.
 */
const val ANCHO_MAXIMO_SIN_AJUSTE_PX = 60_000

/** K-ola5 (R7): aviso al final de una fila cuyo texto no cabe en [ANCHO_MAXIMO_SIN_AJUSTE_PX]. */
const val MARCA_LINEA_CORTADA = " … [línea cortada en pantalla]"

/**
 * K-ola5 (R7): ancho máximo que puede ocupar el texto de una fila sin ajuste: el tope menos la parte fija
 * [fijoPx] (número y márgenes), el margen derecho [margenPx] y lo que ocupa la marca [anchoMarcaPx].
 */
fun limiteTextoSinAjustePx(fijoPx: Int, margenPx: Int, anchoMarcaPx: Int): Int =
    (ANCHO_MAXIMO_SIN_AJUSTE_PX - fijoPx - margenPx - anchoMarcaPx).coerceAtLeast(0)

/**
 * K-ola5 (a, R2): ancho del contenido cuando el código no se ajusta. [anchoTextoPx] es el ancho real
 * (medido al dibujar) de la fila más ancha vista hasta ahora; a él se suman la parte fija [fijoPx] y un
 * margen derecho [margenPx]. Si ese texto supera [limiteTextoSinAjustePx], se reserva el límite más la
 * marca. Nunca es menor que la vista ([anchoVistaPx]) ni mayor que [ANCHO_MAXIMO_SIN_AJUSTE_PX].
 */
fun anchoSinAjustePx(anchoTextoPx: Int, fijoPx: Int, margenPx: Int, anchoMarcaPx: Int, anchoVistaPx: Int): Int {
    val limite = limiteTextoSinAjustePx(fijoPx, margenPx, anchoMarcaPx)
    val texto = anchoTextoPx.coerceAtLeast(0)
    val ocupado = if (texto > limite) limite.toLong() + anchoMarcaPx else texto.toLong()
    val ancho = (fijoPx.toLong() + ocupado + margenPx).coerceAtMost(ANCHO_MAXIMO_SIN_AJUSTE_PX.toLong()).toInt()
    return maxOf(ancho, anchoVistaPx.coerceAtMost(ANCHO_MAXIMO_SIN_AJUSTE_PX))
}

/**
 * K-ola5 (R6): posición del desplazamiento horizontal para que se vea una coincidencia que va de
 * [inicioPx] a [finPx] (medidos desde el comienzo del texto de la fila). La parte visible del texto va de
 * [actualPx] a `actualPx + anchoVistaPx - fijoPx`, porque el número tapa [fijoPx] a la izquierda. Si la
 * coincidencia ya se ve completa, no se mueve; si no, la deja a [margenPx] del borde izquierdo del texto.
 */
fun desplazamientoParaCoincidencia(
    inicioPx: Float,
    finPx: Float,
    actualPx: Int,
    anchoVistaPx: Int,
    fijoPx: Int,
    margenPx: Int,
): Int {
    val visible = (anchoVistaPx - fijoPx).coerceAtLeast(0)
    if (inicioPx >= actualPx && finPx <= actualPx + visible) return actualPx
    return (inicioPx - margenPx).toInt().coerceAtLeast(0)
}

/**
 * K-ola5 (R6): posición (en caracteres) de la primera aparición de [consulta] en [linea], o `null`. Es una
 * aproximación: la búsqueda informa la línea, no la columna, así que se ubica la primera de esa línea.
 */
fun columnaDeCoincidencia(linea: String, consulta: String, ignorarMayusculas: Boolean): Int? {
    if (consulta.isEmpty()) return null
    val i = linea.indexOf(consulta, ignoreCase = ignorarMayusculas)
    return if (i >= 0) i else null
}

/** K-ola5 (R1): tiempo tras el fin de un desplazamiento en el que un toque no muestra ni oculta las barras. */
const val MARGEN_TOQUE_TRAS_DESPLAZAMIENTO_MS = 300L

/**
 * K-ola5 (R1): recuerda si hay un desplazamiento en curso y cuándo terminó el último, para decidir si un
 * toque debe mostrar u ocultar las barras. Los tiempos son milisegundos de un reloj monótono (en la app,
 * `SystemClock.uptimeMillis()`); la clase no depende de Android para poder probarse en local.
 */
class RegistroDesplazamiento(private val margenMs: Long = MARGEN_TOQUE_TRAS_DESPLAZAMIENTO_MS) {
    @Volatile
    private var enCurso = false

    @Volatile
    private var finMs: Long? = null

    /** Anota un cambio de estado: [activo] es si alguna vista se está desplazando en [ahoraMs]. */
    fun cambio(activo: Boolean, ahoraMs: Long) {
        if (activo) {
            enCurso = true
        } else if (enCurso) {
            enCurso = false
            finMs = ahoraMs
        }
    }

    /**
     * `true` si un toque que empieza en [ahoraMs] debe alternar las barras: no hay desplazamiento en curso
     * (ni anotado ni según [desplazandoAhora]) y el último terminó hace al menos el margen.
     */
    fun toqueAlterna(desplazandoAhora: Boolean, ahoraMs: Long): Boolean {
        if (desplazandoAhora || enCurso) return false
        val fin = finMs ?: return true
        return ahoraMs - fin >= margenMs
    }
}