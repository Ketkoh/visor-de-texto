package io.github.cake.visordetexto.ui

import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.extensionDe
import io.github.cake.visordetexto.core.documento.nombreSalida

/*
 * K-ola3: lógica pura del menú "Más herramientas". No usa Compose ni Android, así que se prueba con
 * JUnit local.
 */

/** Por dónde se está mostrando el archivo abierto. */
enum class RutaVista {
    /** Visor de texto por líneas. */
    TEXTO,

    /** Visor de PDF. */
    PDF,

    /** Vista de bloques (documento leído). */
    BLOQUES,

    /** Cualquier otra pantalla (cargando, error, "demasiado grande"). */
    OTRA,
}

/** Entradas posibles del menú "Más herramientas". */
enum class EntradaHerramienta(val etiqueta: String) {
    LEER_EN_VOZ_ALTA("Leer en voz alta"),
    REPARAR_CARACTERES("Reparar caracteres"),
    DESHACER_REPARACION("Deshacer reparación"),
    METADATOS("Metadatos"),
    EDITAR("Editar (guarda una copia)"),
}

/** Formatos cuyos metadatos se pueden leer (K-19). */
val FORMATOS_CON_METADATOS: Set<FormatoDocumento> = setOf(
    FormatoDocumento.DOCX, FormatoDocumento.XLSX, FormatoDocumento.PPTX,
    FormatoDocumento.ODT, FormatoDocumento.ODS, FormatoDocumento.ODP,
    FormatoDocumento.PDF, FormatoDocumento.RTF,
)

/**
 * Entradas del menú para el archivo abierto, en orden de aparición. Lista vacía = el botón no se muestra.
 *
 *  - "Leer en voz alta": vista de bloques, y TXT o texto sin formato reconocido en el visor de texto.
 *  - "Reparar caracteres": vista de bloques, y TXT en el visor de texto. En PDF, ninguna de las dos.
 *  - "Deshacer reparación" reemplaza a "Reparar caracteres" solo en bloques y mientras haya un original guardado.
 *  - "Metadatos": DOCX, XLSX, PPTX, ODT, ODS, ODP, PDF y RTF, en cualquier ruta.
 *  - "Editar (guarda una copia)" (K-24): TXT en el visor de texto, y MD en el visor de texto o en bloques.
 *    Siempre va al final de la lista, después de "Metadatos".
 */
fun entradasHerramientas(
    ruta: RutaVista,
    formato: FormatoDocumento?,
    hayOriginalReparado: Boolean,
): List<EntradaHerramienta> {
    val texto = ruta == RutaVista.BLOQUES || (ruta == RutaVista.TEXTO && formato == FormatoDocumento.TXT)
    // K-ola5 (e): misma regla que estadoHerramientas para LEER_EN_VOZ_ALTA.
    val leer = texto || (ruta == RutaVista.TEXTO && formato == null)
    return buildList {
        if (leer) add(EntradaHerramienta.LEER_EN_VOZ_ALTA)
        if (texto) {
            val deshacer = hayOriginalReparado && ruta == RutaVista.BLOQUES
            add(if (deshacer) EntradaHerramienta.DESHACER_REPARACION else EntradaHerramienta.REPARAR_CARACTERES)
        }
        if (formato != null && formato in FORMATOS_CON_METADATOS) add(EntradaHerramienta.METADATOS)
        val editable = (formato == FormatoDocumento.TXT && ruta == RutaVista.TEXTO) ||
            (formato == FormatoDocumento.MD && (ruta == RutaVista.TEXTO || ruta == RutaVista.BLOQUES))
        if (editable) add(EntradaHerramienta.EDITAR)
    }
}

/**
 * Nombre sugerido "<nombre sin extensión><sufijo>.<ext de [formato]>", con los mismos caracteres
 * inválidos reemplazados que usa [nombreSalida]. Ejemplo: ("informe.txt", TXT, "_reparado") -> "informe_reparado.txt".
 */
fun nombreConSufijo(nombreOriginal: String?, formato: FormatoDocumento, sufijo: String): String {
    val extension = "." + extensionDe(formato)
    val base = nombreSalida(nombreOriginal, formato).removeSuffix(extension)
    return base + sufijo + extension
}

/** Tipo MIME con el que se crea la copia de [formato] en el selector del sistema. */
fun mimeDe(formato: FormatoDocumento): String = when (formato) {
    FormatoDocumento.DOCX -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    FormatoDocumento.XLSX -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    FormatoDocumento.PPTX -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
    FormatoDocumento.ODT -> "application/vnd.oasis.opendocument.text"
    FormatoDocumento.ODS -> "application/vnd.oasis.opendocument.spreadsheet"
    FormatoDocumento.ODP -> "application/vnd.oasis.opendocument.presentation"
    FormatoDocumento.PDF -> "application/pdf"
    FormatoDocumento.RTF -> "application/rtf"
    FormatoDocumento.TXT -> "text/plain"
    FormatoDocumento.MD -> "text/markdown"
    FormatoDocumento.HTML -> "text/html"
    FormatoDocumento.CSV -> "text/csv"
    FormatoDocumento.JSON -> "application/json"
    FormatoDocumento.XML -> "application/xml"
    FormatoDocumento.ZIP -> "application/zip"
    FormatoDocumento.EPUB -> "application/epub+zip"
}
