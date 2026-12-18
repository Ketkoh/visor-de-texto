package io.github.cake.visordetexto.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Paleta de un tema (K-35, ampliada en K-47). Los valores van como enteros ARGB para que
 * PaletaContrasteTest los compare con relacionContraste (core/Contraste.kt) sin depender de Compose.
 */
internal data class Paleta(
    val FONDO: Int,
    val SUPERFICIE: Int,
    val SUPERFICIE2: Int,
    val TEXTO: Int,
    val TEXTO_SEC: Int,
    val ACENTO: Int,
    val SOBRE_ACENTO: Int,
    val CONTORNO: Int,
    val ERROR: Int,
)

/** Tema OSCURO: paleta oscura café de K-35, sin cambios. */
internal val PaletaOscura = Paleta(
    FONDO = 0xFF1B1411.toInt(),
    SUPERFICIE = 0xFF251C17.toInt(),
    SUPERFICIE2 = 0xFF2E241E.toInt(),
    TEXTO = 0xFFEDE0D0.toInt(),
    TEXTO_SEC = 0xFFB9A590.toInt(),
    ACENTO = 0xFFC8925B.toInt(),
    SOBRE_ACENTO = 0xFF1B1411.toInt(),
    CONTORNO = 0xFF4A3A30.toInt(),
    ERROR = 0xFFE59A8A.toInt(),
)

/** Tema CAFE: paleta clara "papel y tinta" de K-35, sin cambios. */
internal val PaletaCafe = Paleta(
    FONDO = 0xFFF6EFE6.toInt(),
    SUPERFICIE = 0xFFEFE5D8.toInt(),
    SUPERFICIE2 = 0xFFE7DACA.toInt(),
    TEXTO = 0xFF2B1D14.toInt(),
    TEXTO_SEC = 0xFF6B5646.toInt(),
    ACENTO = 0xFF8A5A2B.toInt(),
    SOBRE_ACENTO = 0xFFF6EFE6.toInt(),
    CONTORNO = 0xFFD8C9B8.toInt(),
    ERROR = 0xFFA3392B.toInt(),
)

/** Tema CLARO (K-47): grises muy claros y neutros, sin tono café; acento azul. */
internal val PaletaClaro = Paleta(
    FONDO = 0xFFF7F7F7.toInt(),
    SUPERFICIE = 0xFFEEEEEE.toInt(),
    SUPERFICIE2 = 0xFFE3E3E3.toInt(),
    TEXTO = 0xFF1B1B1B.toInt(),
    TEXTO_SEC = 0xFF595959.toInt(),
    ACENTO = 0xFF1F5FA8.toInt(),
    SOBRE_ACENTO = 0xFFFFFFFF.toInt(),
    CONTORNO = 0xFFC8C8C8.toInt(),
    ERROR = 0xFFB3261E.toInt(),
)

/** Tema NEGRO (K-47): fondo #000000 puro para OLED y texto gris claro (no blanco puro). */
internal val PaletaNegro = Paleta(
    FONDO = 0xFF000000.toInt(),
    SUPERFICIE = 0xFF0E0E0E.toInt(),
    SUPERFICIE2 = 0xFF1A1A1A.toInt(),
    TEXTO = 0xFFD0D0D0.toInt(),
    TEXTO_SEC = 0xFF9E9E9E.toInt(),
    ACENTO = 0xFF6FAEE8.toInt(),
    SOBRE_ACENTO = 0xFF000000.toInt(),
    CONTORNO = 0xFF3A3A3A.toInt(),
    ERROR = 0xFFFF8A80.toInt(),
)

/** Paleta de [tema]; [sistemaOscuro] solo importa con [Tema.SISTEMA]. */
internal fun paletaDe(tema: Tema, sistemaOscuro: Boolean): Paleta = when (tema) {
    Tema.SISTEMA -> if (sistemaOscuro) PaletaOscura else PaletaCafe
    Tema.CAFE -> PaletaCafe
    Tema.CLARO -> PaletaClaro
    Tema.OSCURO -> PaletaOscura
    Tema.NEGRO -> PaletaNegro
}

internal fun Int.color(): Color = Color(this)