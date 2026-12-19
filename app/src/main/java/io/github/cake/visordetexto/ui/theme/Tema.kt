package io.github.cake.visordetexto.ui.theme

/**
 * Tema de color elegido por la persona (K-47, reemplaza a ModoTema de K-35). Sin android.* ni Compose:
 * se prueba con JUnit local.
 *
 * - [SISTEMA]: Café con el sistema en modo claro, Oscuro con el sistema en modo oscuro.
 * - [CAFE]: paleta clara "papel y tinta" (la clara de K-35).
 * - [CLARO]: paleta neutra, gris muy claro, sin tono café.
 * - [OSCURO]: paleta oscura café (la oscura de K-35).
 * - [NEGRO]: fondo negro puro (pantallas OLED) y texto gris claro.
 *
 * [nombreGuardado] es el texto que se escribe en las preferencias; [desdeTexto] lo recupera.
 */
enum class Tema(val nombreVisible: String) {
    SISTEMA("Sistema"),
    CAFE("Café"),
    CLARO("Claro"),
    OSCURO("Oscuro"),
    NEGRO("Negro");

    /** Texto estable para guardar (el nombre del valor; no depende de la traducción de la UI). */
    val nombreGuardado: String
        get() = name

    companion object {
        /** null o texto desconocido -> [SISTEMA]. */
        fun desdeTexto(texto: String?): Tema =
            entries.firstOrNull { it.name == texto } ?: SISTEMA

        /**
         * Migración desde la clave antigua "modo_tema" (K-35): SISTEMA -> SISTEMA, CLARO -> CAFE
         * (el "claro" antiguo era la paleta café), OSCURO -> OSCURO. Otro texto o null -> SISTEMA.
         */
        fun desdeModoTemaAntiguo(texto: String?): Tema = when (texto) {
            "CLARO" -> CAFE
            "OSCURO" -> OSCURO
            else -> SISTEMA
        }
    }
}

/** true si, con [tema], la app debe verse oscura: OSCURO, NEGRO y SISTEMA con el sistema oscuro. */
fun esOscuro(tema: Tema, sistemaOscuro: Boolean): Boolean = when (tema) {
    Tema.SISTEMA -> sistemaOscuro
    Tema.CAFE, Tema.CLARO -> false
    Tema.OSCURO, Tema.NEGRO -> true
}