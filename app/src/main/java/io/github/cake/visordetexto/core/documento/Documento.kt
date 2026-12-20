package io.github.cake.visordetexto.core.documento

/** Formatos de documento que el modelo reconoce como origen o destino. */
enum class FormatoDocumento { TXT, MD, HTML, CSV, JSON, RTF, DOCX, ODT, PDF, XLSX, ODS, PPTX, ODP, XML, ZIP, EPUB }

/**
 * Fragmento de texto con un mismo estilo dentro de un bloque.
 *
 * El texto se guarda normalizado a `\n` (regla R6): no debe contener `\r`.
 *
 * @property texto contenido del tramo.
 * @property negrita `true` si el tramo va en negrita.
 * @property cursiva `true` si el tramo va en cursiva.
 * @property monoespaciado `true` si el tramo va en fuente de ancho fijo (código en línea).
 * @property enlace destino del enlace, si lo hay. Solo se guarda; la app nunca lo abre sola.
 */
data class Tramo(
    val texto: String,
    val negrita: Boolean = false,
    val cursiva: Boolean = false,
    val monoespaciado: Boolean = false,
    val enlace: String? = null,
)

/** Unidad estructural de un [Documento]. Es inmutable (regla R1). */
sealed interface Bloque

/**
 * Título de sección.
 *
 * @property nivel nivel del encabezado, de 1 a 6.
 * @property tramos contenido con estilo.
 */
data class Encabezado(val nivel: Int, val tramos: List<Tramo>) : Bloque

/** Párrafo de texto formado por [tramos]. */
data class Parrafo(val tramos: List<Tramo>) : Bloque

/**
 * Lista con viñetas o numerada.
 *
 * @property ordenada `true` si los elementos van numerados.
 * @property elementos elementos de la lista, en orden.
 */
data class Lista(val ordenada: Boolean, val elementos: List<ElementoLista>) : Bloque

/** Elemento de una [Lista]. Sus [bloques] pueden incluir otra [Lista] para anidar. */
data class ElementoLista(val bloques: List<Bloque>)

/**
 * Tabla de celdas con texto.
 *
 * @property filas filas de la tabla, cada una con sus celdas.
 * @property primeraFilaEsEncabezado `true` si la primera fila es la cabecera.
 */
data class Tabla(val filas: List<List<Celda>>, val primeraFilaEsEncabezado: Boolean) : Bloque

/** Celda de una [Tabla]. */
data class Celda(val tramos: List<Tramo>)

/**
 * Bloque de código o de texto preformateado (por ejemplo JSON formateado).
 *
 * @property texto contenido tal cual.
 * @property lenguaje nombre del lenguaje, si se conoce.
 */
data class BloqueCodigo(val texto: String, val lenguaje: String? = null) : Bloque

/**
 * Imagen del documento: un marcador y, si el lector la pudo incrustar, sus bytes en [datos] (K-54).
 * Sin [datos] solo queda el marcador con el texto alternativo.
 *
 * @property textoAlternativo descripción de la imagen, si existe.
 */
data class Imagen(val textoAlternativo: String?, val datos: DatosImagen? = null) : Bloque

/** Línea separadora (regla horizontal). */
data object Separador : Bloque

/**
 * Datos descriptivos del documento.
 *
 * @property formatoOrigen formato del que se leyó el documento.
 * @property titulo título, si el origen lo declara.
 * @property autor autor, si el origen lo declara.
 */
data class Metadatos(
    val formatoOrigen: FormatoDocumento,
    val titulo: String? = null,
    val autor: String? = null,
)

/** Tipo de aviso que un lector emite cuando no puede representar algo (regla R3). */
enum class CodigoAviso {
    /** Se omitió contenido que el modelo no representa (imágenes, notas, comentarios...). */
    CONTENIDO_OMITIDO,

    /** Se alcanzó un límite y el documento se cortó. */
    LIMITE_ALCANZADO,

    /** Un estilo se simplificó al más parecido que el modelo sí representa. */
    ESTILO_SIMPLIFICADO,
}

/**
 * Aviso para el usuario sobre algo que no se pudo representar.
 *
 * @property codigo tipo de aviso.
 * @property detalle explicación breve.
 */
data class Aviso(val codigo: CodigoAviso, val detalle: String)

/**
 * Modelo intermedio en memoria: lo producen los lectores y lo consumen la vista y los escritores.
 *
 * @property metadatos datos descriptivos.
 * @property bloques contenido, en orden de lectura.
 * @property avisos avisos de contenido omitido o simplificado (uno por tipo de contenido, regla R3).
 */
data class Documento(
    val metadatos: Metadatos,
    val bloques: List<Bloque>,
    val avisos: List<Aviso>,
)
