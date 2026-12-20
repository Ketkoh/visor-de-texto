package io.github.cake.visordetexto.core

/** Representa los datos relevantes de un Intent sin depender de android.*. */
data class DatosIntentEntrada(
    val accion: String?,
    val uriVista: String?,
    val uriEnvio: String?,
    val uriClip: String? = null,
)

/**
 * Extrae de forma pura la URI en formato texto desde un Intent de entrada (K-08 / RF-13).
 * Devuelve null si la acción no corresponde a apertura externa o no trae URI válida.
 */
fun extraerUriDesdeIntent(datos: DatosIntentEntrada): String? {
    val candidata = when (datos.accion) {
        "android.intent.action.VIEW" -> datos.uriVista
        "android.intent.action.SEND" -> datos.uriEnvio ?: datos.uriClip
        else -> null
    }
    return candidata?.trim()?.takeIf { it.isNotEmpty() }
}

/** Mensaje al rechazar un archivo recibido como file:// (K-ola6, ronda 2). */
const val MENSAJE_FILE_RECHAZADO: String =
    "Por reducción de riesgo no se abren archivos enviados como file://. Ábrelo con el botón Abrir archivo."

/** Mensaje al rechazar una URI externa que no es content:// de otra app. */
const val MENSAJE_URI_EXTERNA_RECHAZADA: String =
    "Por reducción de riesgo solo se abren archivos compartidos por otra app. Ábrelo con el botón Abrir archivo."

/** Resultado de evaluar un Intent de entrada. */
sealed interface EntradaExterna {
    /** El Intent no trae nada que abrir (otra acción o sin URI). */
    data object Ninguna : EntradaExterna

    /** Trae una URI que no se abre; [motivo] se muestra al usuario. */
    data class Rechazada(val motivo: String) : EntradaExterna

    /** URI content:// de otra app: se puede abrir. */
    data class Aceptada(val uri: String) : EntradaExterna
}

/**
 * K-ola6 (ronda 2): decide si la URI de un Intent VIEW o SEND se abre. Reducción de riesgo:
 * - `file://` se rechaza siempre: desde Android 7 ninguna app lo envía de forma legítima, y abrirlo permitiría
 *   que otra app hiciera mostrar archivos privados de esta (por ejemplo, los de su carpeta de datos).
 * - Solo se acepta `content://` cuya autoridad NO empiece por [paquete] (la app no tiene proveedores propios).
 * - Cualquier otro esquema (o una URI sin esquema) se rechaza.
 */
fun evaluarEntradaExterna(datos: DatosIntentEntrada, paquete: String): EntradaExterna {
    val uri = extraerUriDesdeIntent(datos) ?: return EntradaExterna.Ninguna
    val dosPuntos = uri.indexOf(':')
    val esquema = if (dosPuntos > 0) uri.substring(0, dosPuntos).lowercase() else ""
    return when (esquema) {
        "file" -> EntradaExterna.Rechazada(MENSAJE_FILE_RECHAZADO)
        "content" -> {
            val resto = uri.substring(dosPuntos + 1)
            if (!resto.startsWith("//")) return EntradaExterna.Rechazada(MENSAJE_URI_EXTERNA_RECHAZADA)
            val autoridad = resto.substring(2).takeWhile { it != '/' && it != '?' && it != '#' }
                .substringAfterLast('@').lowercase()
            if (autoridad.isEmpty() || autoridad.startsWith(paquete.lowercase())) {
                EntradaExterna.Rechazada(MENSAJE_URI_EXTERNA_RECHAZADA)
            } else {
                EntradaExterna.Aceptada(uri)
            }
        }
        else -> EntradaExterna.Rechazada(MENSAJE_URI_EXTERNA_RECHAZADA)
    }
}
