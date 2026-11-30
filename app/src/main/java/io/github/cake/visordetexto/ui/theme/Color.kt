package io.github.cake.visordetexto.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Paletas "papel y tinta" (K-35). Los valores van como enteros ARGB para que PaletaContrasteTest
 * los compare con relacionContraste (core/Contraste.kt) sin depender de Compose.
 */
internal object PaletaOscura {
    val FONDO = 0xFF1B1411.toInt()
    val SUPERFICIE = 0xFF251C17.toInt()
    val SUPERFICIE2 = 0xFF2E241E.toInt()
    val TEXTO = 0xFFEDE0D0.toInt()
    val TEXTO_SEC = 0xFFB9A590.toInt()
    val ACENTO = 0xFFC8925B.toInt()
    val SOBRE_ACENTO = 0xFF1B1411.toInt()
    val CONTORNO = 0xFF4A3A30.toInt()
    val ERROR = 0xFFE59A8A.toInt()
}

internal object PaletaClara {
    val FONDO = 0xFFF6EFE6.toInt()
    val SUPERFICIE = 0xFFEFE5D8.toInt()
    val SUPERFICIE2 = 0xFFE7DACA.toInt()
    val TEXTO = 0xFF2B1D14.toInt()
    val TEXTO_SEC = 0xFF6B5646.toInt()
    val ACENTO = 0xFF8A5A2B.toInt()
    val SOBRE_ACENTO = 0xFFF6EFE6.toInt()
    val CONTORNO = 0xFFD8C9B8.toInt()
    val ERROR = 0xFFA3392B.toInt()
}

internal fun Int.color(): Color = Color(this)