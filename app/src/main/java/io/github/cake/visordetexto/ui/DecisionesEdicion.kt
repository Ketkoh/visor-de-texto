package io.github.cake.visordetexto.ui

import io.github.cake.visordetexto.core.analisis.muestraSegura

/*
 * K-24 / K-25 (ola 4, ronda 2): decisiones puras del editor. Sin android.*, para probarlas con JUnit
 * local. El ViewModel solo ejecuta lo que decidan estas funciones.
 */

/** Qué hacer con el destino que devuelve el selector de guardado. */
enum class AccionDestino {
    /** Escribir la copia en el destino (con abrirSalidaSegura). */
    GUARDAR,

    /** No se escribe. El destino es un archivo nuevo vacío: se borra SOLO si es otro archivo que el origen. */
    RECHAZAR_Y_BORRAR_SI_ES_OTRO,

    /** No se escribe ni se borra nada (podría ser el original, o no hay origen con el que comparar). */
    NO_TOCAR,
}

/**
 * Decide qué hacer con un destino.
 *
 * @param hayEdicion hay un archivo en edición (hay origen con el que comparar).
 * @param destinoEsOrigenPorTexto la URI del destino es igual, en texto, a la del origen.
 * @param guardando ya hay un guardado en curso (guardado doble).
 * @param copiaRechazada serializarCopia rechazó el texto (rechazo tardío).
 */
fun decidirDestino(
    hayEdicion: Boolean,
    destinoEsOrigenPorTexto: Boolean,
    guardando: Boolean,
    copiaRechazada: Boolean,
): AccionDestino = when {
    !hayEdicion -> AccionDestino.NO_TOCAR
    destinoEsOrigenPorTexto -> AccionDestino.NO_TOCAR
    guardando || copiaRechazada -> AccionDestino.RECHAZAR_Y_BORRAR_SI_ES_OTRO
    else -> AccionDestino.GUARDAR
}

/** Solo se borra un destino cuando se comprobó que NO es el origen. `true` y `null` (no se sabe) no borran. */
fun debeBorrarseDestino(mismoArchivo: Boolean?): Boolean = mismoArchivo == false

/** Texto del panel de ortografía mientras se revisa. Sin total conocido es la preparación inicial. */
fun textoRevisando(hechos: Int, total: Int): String =
    if (total <= 0) "Preparando la revisión…" else "Revisando… $hechos de $total"

/** Descripción accesible del botón de sugerencia (el texto visible es solo la sugerencia). */
fun descripcionReemplazo(palabra: String, sugerencia: String): String =
    "Reemplazar ${muestraSegura(palabra, 60)} por ${muestraSegura(sugerencia, 60)}"

/** Descripción accesible del botón "Ignorar". */
fun descripcionIgnorar(palabra: String): String = "Ignorar ${muestraSegura(palabra, 60)}"
