package io.github.cake.visordetexto.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

/**
 * Esquema de Material 3 a partir de una [Paleta]. El reparto de roles es el de K-35 para las dos
 * paletas originales (scrim, surfaceBright y surfaceDim dependen de si el tema es oscuro).
 */
private fun esquemaDe(p: Paleta, oscuro: Boolean): ColorScheme {
    val base = if (oscuro) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = p.ACENTO.color(),
        onPrimary = p.SOBRE_ACENTO.color(),
        primaryContainer = p.SUPERFICIE2.color(),
        onPrimaryContainer = p.TEXTO.color(),
        secondary = p.ACENTO.color(),
        onSecondary = p.SOBRE_ACENTO.color(),
        secondaryContainer = p.SUPERFICIE2.color(),
        onSecondaryContainer = p.TEXTO.color(),
        tertiary = p.ACENTO.color(),
        onTertiary = p.SOBRE_ACENTO.color(),
        tertiaryContainer = p.SUPERFICIE2.color(),
        onTertiaryContainer = p.TEXTO.color(),
        background = p.FONDO.color(),
        onBackground = p.TEXTO.color(),
        surface = p.SUPERFICIE.color(),
        onSurface = p.TEXTO.color(),
        surfaceVariant = p.SUPERFICIE2.color(),
        onSurfaceVariant = p.TEXTO_SEC.color(),
        surfaceTint = p.SUPERFICIE.color(),
        inverseSurface = p.TEXTO.color(),
        inverseOnSurface = p.FONDO.color(),
        inversePrimary = p.ACENTO.color(),
        error = p.ERROR.color(),
        onError = p.FONDO.color(),
        errorContainer = p.SUPERFICIE2.color(),
        onErrorContainer = p.ERROR.color(),
        outline = p.CONTORNO.color(),
        outlineVariant = p.CONTORNO.color(),
        scrim = (if (oscuro) p.FONDO else p.TEXTO).color(),
        surfaceBright = (if (oscuro) p.SUPERFICIE2 else p.FONDO).color(),
        surfaceDim = (if (oscuro) p.FONDO else p.SUPERFICIE2).color(),
        surfaceContainerLowest = p.FONDO.color(),
        surfaceContainerLow = p.SUPERFICIE.color(),
        surfaceContainer = p.SUPERFICIE.color(),
        surfaceContainerHigh = p.SUPERFICIE2.color(),
        surfaceContainerHighest = p.SUPERFICIE2.color(),
    )
}
/** Esquinas: ninguna supera 8 dp (los diálogos usan extraLarge, que por defecto sería de 28 dp). */
private val Formas = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(6.dp),
    large = RoundedCornerShape(8.dp),
    extraLarge = RoundedCornerShape(8.dp),
)

/** A4: el color dinámico de Android 12+ está DESACTIVADO siempre. */
@Suppress("unused")
private const val DYNAMIC_COLOR = false

/** true si, con [tema], la app debe verse oscura (SISTEMA sigue al sistema). */
@Composable
fun esTemaOscuro(tema: Tema): Boolean = esOscuro(tema, isSystemInDarkTheme())

/** K-53: aspecto visual efectivo (SISTEMA ya resuelto a CAFE u OSCURO), para elegir recursos por tema. */
enum class Apariencia { CAFE, CLARO, OSCURO, NEGRO }

/** K-53: misma regla que [paletaDe]: SISTEMA usa Oscuro si el sistema está oscuro y Café si no. */
fun aparienciaDe(tema: Tema, sistemaOscuro: Boolean): Apariencia = when (tema) {
    Tema.SISTEMA -> if (sistemaOscuro) Apariencia.OSCURO else Apariencia.CAFE
    Tema.CAFE -> Apariencia.CAFE
    Tema.CLARO -> Apariencia.CLARO
    Tema.OSCURO -> Apariencia.OSCURO
    Tema.NEGRO -> Apariencia.NEGRO
}

/** K-53: apariencia vigente dentro de [VisorDeTextoTheme]. */
val LocalApariencia = staticCompositionLocalOf { Apariencia.CAFE }

/**
 * Tema de la app (K-35, ampliado en K-47). El color dinámico de Android 12+ queda DESACTIVADO siempre: si no, los
 * colores del sistema anularían las paletas. Por eso no hay parámetro dynamicColor ni se
 * importa dynamicDarkColorScheme / dynamicLightColorScheme.
 */
@Composable
fun VisorDeTextoTheme(
    tema: Tema = Tema.SISTEMA,
    content: @Composable () -> Unit,
) {
    val sistemaOscuro = isSystemInDarkTheme()
    val oscuro = esOscuro(tema, sistemaOscuro)
    CompositionLocalProvider(LocalApariencia provides aparienciaDe(tema, sistemaOscuro)) {
        MaterialTheme(
            colorScheme = esquemaDe(paletaDe(tema, sistemaOscuro), oscuro),
            typography = Typography,
            shapes = Formas,
            content = content,
        )
    }
}