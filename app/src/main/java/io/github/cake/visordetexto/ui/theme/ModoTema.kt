package io.github.cake.visordetexto.ui.theme

/**
 * Modo de tema elegido por la persona (K-35). Sin android.*: se prueba con JUnit local.
 * [nombreGuardado] es el texto que se escribe en las preferencias; [desdeTexto] lo recupera.
 */
enum class ModoTema {
    SISTEMA,
    CLARO,
    OSCURO;

    /** Texto estable para guardar (el nombre del valor; no depende de la traducción de la UI). */
    val nombreGuardado: String
        get() = name

    companion object {
        /** null o texto desconocido -> [SISTEMA]. */
        fun desdeTexto(texto: String?): ModoTema =
            entries.firstOrNull { it.name == texto } ?: SISTEMA
    }
}