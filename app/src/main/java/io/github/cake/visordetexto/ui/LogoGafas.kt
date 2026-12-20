package io.github.cake.visordetexto.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import io.github.cake.visordetexto.R
import io.github.cake.visordetexto.ui.theme.Apariencia
import io.github.cake.visordetexto.ui.theme.LocalApariencia

/*
 * K-53: logo de la app (inicio y "Acerca de"). Antes se dibujaba con trazos (K-52); ahora es la ilustración
 * elegida por el equipo, en una versión por apariencia para que el marco contraste con el fondo:
 * Café = marco café y cristales ahumados; Claro = azul; Oscuro = dorado; Negro = azul claro (cristales claros
 * en los dos oscuros). Los PNG salen de arte/fuentes con arte/generar_iconos.ps1.
 */

/** Imagen del logo para cada apariencia. */
@DrawableRes
fun logoDe(apariencia: Apariencia): Int = when (apariencia) {
    Apariencia.CAFE -> R.drawable.logo_gafas_cafe
    Apariencia.CLARO -> R.drawable.logo_gafas_claro
    Apariencia.OSCURO -> R.drawable.logo_gafas_oscuro
    Apariencia.NEGRO -> R.drawable.logo_gafas_negro
}

/** Etiqueta de prueba del logo: incluye la apariencia para comprobar que se eligió la imagen correcta. */
fun etiquetaLogo(apariencia: Apariencia): String = "logo_gafas_${apariencia.name.lowercase()}"

/**
 * Logo decorativo (sin descripción de accesibilidad: el nombre de la app ya se lee al lado o en el título).
 * Se escala para caber en [modifier] sin deformarse y se centra.
 */
@Composable
fun LogoGafas(modifier: Modifier = Modifier) {
    val apariencia = LocalApariencia.current
    Image(
        painter = painterResource(logoDe(apariencia)),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = modifier.testTag(etiquetaLogo(apariencia)),
    )
}
