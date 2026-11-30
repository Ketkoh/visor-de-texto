package io.github.cake.visordetexto.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val EsquemaOscuro = darkColorScheme(
    primary = PaletaOscura.ACENTO.color(),
    onPrimary = PaletaOscura.SOBRE_ACENTO.color(),
    primaryContainer = PaletaOscura.SUPERFICIE2.color(),
    onPrimaryContainer = PaletaOscura.TEXTO.color(),
    secondary = PaletaOscura.ACENTO.color(),
    onSecondary = PaletaOscura.SOBRE_ACENTO.color(),
    secondaryContainer = PaletaOscura.SUPERFICIE2.color(),
    onSecondaryContainer = PaletaOscura.TEXTO.color(),
    tertiary = PaletaOscura.ACENTO.color(),
    onTertiary = PaletaOscura.SOBRE_ACENTO.color(),
    tertiaryContainer = PaletaOscura.SUPERFICIE2.color(),
    onTertiaryContainer = PaletaOscura.TEXTO.color(),
    background = PaletaOscura.FONDO.color(),
    onBackground = PaletaOscura.TEXTO.color(),
    surface = PaletaOscura.SUPERFICIE.color(),
    onSurface = PaletaOscura.TEXTO.color(),
    surfaceVariant = PaletaOscura.SUPERFICIE2.color(),
    onSurfaceVariant = PaletaOscura.TEXTO_SEC.color(),
    surfaceTint = PaletaOscura.SUPERFICIE.color(),
    inverseSurface = PaletaOscura.TEXTO.color(),
    inverseOnSurface = PaletaOscura.FONDO.color(),
    inversePrimary = PaletaOscura.ACENTO.color(),
    error = PaletaOscura.ERROR.color(),
    onError = PaletaOscura.FONDO.color(),
    errorContainer = PaletaOscura.SUPERFICIE2.color(),
    onErrorContainer = PaletaOscura.ERROR.color(),
    outline = PaletaOscura.CONTORNO.color(),
    outlineVariant = PaletaOscura.CONTORNO.color(),
    scrim = PaletaOscura.FONDO.color(),
    surfaceBright = PaletaOscura.SUPERFICIE2.color(),
    surfaceDim = PaletaOscura.FONDO.color(),
    surfaceContainerLowest = PaletaOscura.FONDO.color(),
    surfaceContainerLow = PaletaOscura.SUPERFICIE.color(),
    surfaceContainer = PaletaOscura.SUPERFICIE.color(),
    surfaceContainerHigh = PaletaOscura.SUPERFICIE2.color(),
    surfaceContainerHighest = PaletaOscura.SUPERFICIE2.color(),
)

private val EsquemaClaro = lightColorScheme(
    primary = PaletaClara.ACENTO.color(),
    onPrimary = PaletaClara.SOBRE_ACENTO.color(),
    primaryContainer = PaletaClara.SUPERFICIE2.color(),
    onPrimaryContainer = PaletaClara.TEXTO.color(),
    secondary = PaletaClara.ACENTO.color(),
    onSecondary = PaletaClara.SOBRE_ACENTO.color(),
    secondaryContainer = PaletaClara.SUPERFICIE2.color(),
    onSecondaryContainer = PaletaClara.TEXTO.color(),
    tertiary = PaletaClara.ACENTO.color(),
    onTertiary = PaletaClara.SOBRE_ACENTO.color(),
    tertiaryContainer = PaletaClara.SUPERFICIE2.color(),
    onTertiaryContainer = PaletaClara.TEXTO.color(),
    background = PaletaClara.FONDO.color(),
    onBackground = PaletaClara.TEXTO.color(),
    surface = PaletaClara.SUPERFICIE.color(),
    onSurface = PaletaClara.TEXTO.color(),
    surfaceVariant = PaletaClara.SUPERFICIE2.color(),
    onSurfaceVariant = PaletaClara.TEXTO_SEC.color(),
    surfaceTint = PaletaClara.SUPERFICIE.color(),
    inverseSurface = PaletaClara.TEXTO.color(),
    inverseOnSurface = PaletaClara.FONDO.color(),
    inversePrimary = PaletaClara.ACENTO.color(),
    error = PaletaClara.ERROR.color(),
    onError = PaletaClara.FONDO.color(),
    errorContainer = PaletaClara.SUPERFICIE2.color(),
    onErrorContainer = PaletaClara.ERROR.color(),
    outline = PaletaClara.CONTORNO.color(),
    outlineVariant = PaletaClara.CONTORNO.color(),
    scrim = PaletaClara.TEXTO.color(),
    surfaceBright = PaletaClara.FONDO.color(),
    surfaceDim = PaletaClara.SUPERFICIE2.color(),
    surfaceContainerLowest = PaletaClara.FONDO.color(),
    surfaceContainerLow = PaletaClara.SUPERFICIE.color(),
    surfaceContainer = PaletaClara.SUPERFICIE.color(),
    surfaceContainerHigh = PaletaClara.SUPERFICIE2.color(),
    surfaceContainerHighest = PaletaClara.SUPERFICIE2.color(),
)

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

/** true si, con [modo], la app debe verse oscura (SISTEMA sigue al sistema). */
@Composable
fun esTemaOscuro(modo: ModoTema): Boolean = when (modo) {
    ModoTema.SISTEMA -> isSystemInDarkTheme()
    ModoTema.CLARO -> false
    ModoTema.OSCURO -> true
}

/**
 * Tema de la app (K-35). El color dinámico de Android 12+ queda DESACTIVADO siempre: si no, los
 * colores del sistema anularían la paleta café. Por eso no hay parámetro dynamicColor ni se
 * importa dynamicDarkColorScheme / dynamicLightColorScheme.
 */
@Composable
fun VisorDeTextoTheme(
    modo: ModoTema = ModoTema.SISTEMA,
    content: @Composable () -> Unit,
) {
    val oscuro = esTemaOscuro(modo)
    MaterialTheme(
        colorScheme = if (oscuro) EsquemaOscuro else EsquemaClaro,
        typography = Typography,
        shapes = Formas,
        content = content,
    )
}