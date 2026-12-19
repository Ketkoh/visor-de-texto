package io.github.cake.visordetexto.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.cake.visordetexto.R
import io.github.cake.visordetexto.core.FuenteLectura

/**
 * Tipografía K-35: títulos en Serif SemiBold (FontFamily.Serif del sistema); el cuerpo conserva la
 * fuente por defecto. El texto de lectura NO sale de aquí: lo gobiernan los Ajustes de lectura (K-18).
 */
val Typography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = 0.sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.5.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.5.sp,
    ),
)
/** Atkinson Hyperlegible (Braille Institute, licencia SIL OFL 1.1; ver docs/licencias). Recurso, no librería. */
private val FamiliaAtkinson = FontFamily(
    Font(R.font.atkinson_hyperlegible_regular, FontWeight.Normal),
    Font(R.font.atkinson_hyperlegible_bold, FontWeight.Bold),
)

/** Familia tipográfica del texto del archivo (K-47). La interfaz no la usa. */
fun familiaDe(fuente: FuenteLectura): FontFamily = when (fuente) {
    FuenteLectura.SANS -> FontFamily.SansSerif
    FuenteLectura.SERIF -> FontFamily.Serif
    FuenteLectura.MONO -> FontFamily.Monospace
    FuenteLectura.ATKINSON -> FamiliaAtkinson
}
