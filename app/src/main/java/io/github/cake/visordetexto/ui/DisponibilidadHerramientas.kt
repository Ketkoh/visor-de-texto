package io.github.cake.visordetexto.ui

import io.github.cake.visordetexto.core.documento.FormatoDocumento
import io.github.cake.visordetexto.core.documento.opcionesConversion
import io.github.cake.visordetexto.core.edicion.MAX_BYTES_EDICION

/*
 * K-48: disponibilidad de las herramientas con su motivo. Lógica pura (sin Compose ni Android): la
 * interfaz muestra opaca la herramienta que no aplica y, al tocarla, explica el motivo. Las reglas son
 * las mismas que usa la app en [entradasHerramientas] y en los menús de conversión y edición.
 */

/** Herramientas que la interfaz presenta siempre, estén o no disponibles para el archivo abierto. */
enum class Herramienta(val etiqueta: String) {
    CONVERTIR("Convertir"),
    GUARDAR_PDF("Guardar como PDF"),
    REPARAR("Reparar caracteres"),
    DESHACER_REPARACION("Deshacer reparación"),
    METADATOS("Metadatos"),
    EDITAR("Editar"),

    /** K-ola6: copia al destino elegido el archivo abierto desde un ZIP, tal cual está dentro del ZIP. */
    GUARDAR_COPIA_ZIP("Guardar copia del archivo"),
    INFORMACION("Información del archivo"),
    LEER_EN_VOZ_ALTA("Leer en voz alta"),
}

/**
 * Estado de una herramienta para el archivo abierto.
 *
 * @property motivo por qué no está disponible (español, corto y concreto); `null` si está disponible.
 */
data class EstadoHerramienta(val herramienta: Herramienta, val disponible: Boolean, val motivo: String?)

private const val MOTIVO_SIN_ARCHIVO = "Abre un archivo primero."

private fun ok(h: Herramienta) = EstadoHerramienta(h, true, null)
private fun no(h: Herramienta, motivo: String) = EstadoHerramienta(h, false, motivo)

/**
 * Estado de las herramientas para el archivo abierto, siempre en este orden: CONVERTIR, GUARDAR_PDF,
 * REPARAR (o DESHACER_REPARACION si [hayOriginalReparado] y la ruta es BLOQUES), METADATOS, EDITAR,
 * GUARDAR_COPIA_ZIP, INFORMACION y LEER_EN_VOZ_ALTA (al final, porque va en la barra inferior). Ninguna se oculta; solo se sustituye REPARAR por DESHACER_REPARACION.
 *
 * Sin archivo ([formato] nulo y ruta OTRA) todas quedan no disponibles con "Abre un archivo primero.".
 *
 * @param tamanoBytes tamaño del archivo; `null` si no se conoce (no limita la edición).
 * @param desdeZip K-ola6: `true` si el archivo abierto se extrajo de un ZIP; solo entonces GUARDAR_COPIA_ZIP
 *   está disponible (fuera de un ZIP da [MOTIVO_SOLO_ZIP]).
 */
fun estadoHerramientas(
    ruta: RutaVista,
    formato: FormatoDocumento?,
    hayOriginalReparado: Boolean,
    tamanoBytes: Long?,
    desdeZip: Boolean = false,
): List<EstadoHerramienta> {
    val sinArchivo = formato == null && ruta == RutaVista.OTRA
    val reemplazaReparar = hayOriginalReparado && ruta == RutaVista.BLOQUES
    val hReparar = if (reemplazaReparar) Herramienta.DESHACER_REPARACION else Herramienta.REPARAR
    if (sinArchivo) {
        return listOf(
            Herramienta.CONVERTIR, Herramienta.GUARDAR_PDF, hReparar, Herramienta.METADATOS,
            Herramienta.EDITAR, Herramienta.GUARDAR_COPIA_ZIP, Herramienta.INFORMACION, Herramienta.LEER_EN_VOZ_ALTA,
        ).map { no(it, MOTIVO_SIN_ARCHIVO) }
    }
    return listOf(
        convertir(ruta, formato),
        guardarPdf(ruta, formato),
        if (reemplazaReparar) ok(Herramienta.DESHACER_REPARACION) else reparar(ruta, formato),
        metadatos(formato),
        editar(ruta, formato, tamanoBytes),
        if (desdeZip) ok(Herramienta.GUARDAR_COPIA_ZIP) else no(Herramienta.GUARDAR_COPIA_ZIP, MOTIVO_SOLO_ZIP),
        ok(Herramienta.INFORMACION),
        leerEnVozAlta(ruta, formato),
    )
}

private fun convertir(ruta: RutaVista, formato: FormatoDocumento?): EstadoHerramienta {
    val h = Herramienta.CONVERTIR
    if (formato == null) return no(h, "No se reconoce el tipo de archivo, así que no se puede convertir.")
    val opciones = opcionesConversion(formato)
    val aTexto = FormatoDocumento.TXT in opciones || FormatoDocumento.MD in opciones
    return when {
        formato == FormatoDocumento.PDF -> no(h, "Los PDF no se pueden convertir.")
        formato == FormatoDocumento.TXT -> no(h, "Los TXT ya son texto plano; no hay a qué convertirlos.")
        !aTexto -> no(h, "Este formato no se puede convertir.")
        ruta != RutaVista.BLOQUES -> no(h, "Solo se convierten los archivos que se muestran con formato.")
        else -> ok(h)
    }
}

private fun guardarPdf(ruta: RutaVista, formato: FormatoDocumento?): EstadoHerramienta {
    val h = Herramienta.GUARDAR_PDF
    return when {
        formato == null || FormatoDocumento.PDF !in opcionesConversion(formato) ->
            no(h, "Solo los documentos de Word y LibreOffice se pueden guardar como PDF.")
        ruta != RutaVista.BLOQUES -> no(h, "Este documento no se muestra con formato, así que no se puede guardar como PDF.")
        else -> ok(h)
    }
}

private fun reparar(ruta: RutaVista, formato: FormatoDocumento?): EstadoHerramienta {
    val h = Herramienta.REPARAR
    return when {
        ruta == RutaVista.BLOQUES -> ok(h)
        ruta == RutaVista.TEXTO && formato == FormatoDocumento.TXT -> ok(h)
        ruta == RutaVista.PDF -> no(h, "Los PDF no se pueden reparar.")
        else -> no(h, "Solo se pueden reparar archivos TXT y documentos que se muestran con formato.")
    }
}

private fun leerEnVozAlta(ruta: RutaVista, formato: FormatoDocumento?): EstadoHerramienta {
    val h = Herramienta.LEER_EN_VOZ_ALTA
    return when {
        // K-ola5 (e): en el visor de texto se narran las líneas tal cual (narrarLineas no depende del
        // formato), así que vale para TXT y para texto sin formato reconocido (un .py, por ejemplo).
        ruta == RutaVista.BLOQUES -> ok(h)
        ruta == RutaVista.TEXTO && (formato == FormatoDocumento.TXT || formato == null) -> ok(h)
        ruta == RutaVista.PDF -> no(h, "La lectura en voz alta no está disponible para PDF.")
        else -> no(h, "Abre un archivo de texto o un documento.")
    }
}

private fun metadatos(formato: FormatoDocumento?): EstadoHerramienta {
    val h = Herramienta.METADATOS
    return if (formato != null && formato in FORMATOS_CON_METADATOS) ok(h) else no(h, "Este formato no admite lectura de metadatos.")
}

private fun editar(ruta: RutaVista, formato: FormatoDocumento?, tamanoBytes: Long?): EstadoHerramienta {
    val h = Herramienta.EDITAR
    if (formato != FormatoDocumento.TXT && formato != FormatoDocumento.MD) {
        return no(h, "Solo se pueden editar TXT y MD.")
    }
    val rutaValida = (formato == FormatoDocumento.TXT && ruta == RutaVista.TEXTO) ||
        (formato == FormatoDocumento.MD && (ruta == RutaVista.TEXTO || ruta == RutaVista.BLOQUES))
    if (!rutaValida) return no(h, "Este archivo no se puede editar desde la pantalla actual.")
    if (tamanoBytes != null && tamanoBytes > MAX_BYTES_EDICION) {
        return no(h, "Solo se pueden editar archivos de hasta 1 MB.")
    }
    return ok(h)
}
