package io.github.cake.visordetexto.ui

import io.github.cake.visordetexto.core.bloqueo.MetodoAcceso
import io.github.cake.visordetexto.core.bloqueo.RegistroAcceso
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/*
 * K-56: textos y reglas de presentación del bloqueo local, sin Compose ni Android (se prueban con JUnit local).
 * La seguridad se describe siempre como reducción de riesgo.
 */

const val TITULO_SECCION_BLOQUEO = "Bloqueo de la app"

const val TEXTO_SECCION_BLOQUEO =
    "Pide un PIN al abrir la aplicación y al volver después de un minuto o más. Está apagado por defecto."

/** Límites honestos del bloqueo (Ajustes). */
const val TEXTO_LIMITES_BLOQUEO =
    "El bloqueo es una reducción de riesgo para quien tome tu teléfono desbloqueado. No cifra tus archivos ni " +
        "protege si el teléfono tiene root o la depuración USB activada. El PIN se guarda como hash con sal dentro " +
        "del teléfono y nada sale del dispositivo."

/** Límite conocido: el archivo recibido con "Abrir con" mientras la app está bloqueada solo vive en memoria. */
const val TEXTO_NOTA_ABRIR_CON =
    "Si abres un archivo con \"Abrir con\" mientras la app está bloqueada, se abre al poner el PIN. Si Android cierra " +
        "la app antes de que lo pongas, el archivo se pierde y hay que abrirlo de nuevo."

/** Texto de "olvidé el PIN" de la pantalla de bloqueo (no hay recuperación). */
const val TEXTO_OLVIDE_PIN =
    "¿Olvidaste el PIN? No hay forma de recuperarlo sin Internet. Puedes borrar los datos de la app desde los " +
        "ajustes de Android: se pierden los ajustes y la lista de recientes, pero tus archivos no se tocan."

const val TEXTO_BLOQUEO_APP_BLOQUEADA = "Visor de Texto está bloqueado"
const val TEXTO_MENSAJE_GENERICO_PIN = "No se pudo comprobar el PIN. Inténtalo de nuevo."
const val TEXTO_REGISTRO_VACIO = "Todavía no hay accesos registrados."

/** Segundos que faltan, redondeados hacia arriba, como "m:ss" ("0:30", "15:00"). */
fun formatearEspera(faltanMs: Long): String {
    val segundos = ((faltanMs.coerceAtLeast(0L) + 999L) / 1000L)
    return "${segundos / 60}:${(segundos % 60).toString().padStart(2, '0')}"
}

fun textoEsperaPin(faltanMs: Long): String =
    "Demasiados intentos. Vuelve a intentarlo en ${formatearEspera(faltanMs)}."

fun textoPinIncorrecto(restantes: Int): String = when {
    restantes <= 0 -> "PIN incorrecto."
    restantes == 1 -> "PIN incorrecto. Te queda 1 intento antes de una espera."
    else -> "PIN incorrecto. Te quedan $restantes intentos antes de una espera."
}

/** Descripción para lectores de pantalla de cuántos dígitos hay escritos (nunca cuáles). */
fun descripcionDigitos(escritos: Int): String = when (escritos) {
    0 -> "Ningún dígito escrito"
    1 -> "1 dígito escrito"
    else -> "$escritos dígitos escritos"
}

fun textoMetodo(m: MetodoAcceso): String = when (m) {
    MetodoAcceso.PIN -> "PIN"
    MetodoAcceso.HUELLA -> "Huella"
}

/** "dd/MM/yyyy HH:mm:ss" en español; [zona] se puede fijar para las pruebas. */
fun textoFechaRegistro(fechaMs: Long, zona: TimeZone = TimeZone.getDefault()): String {
    val formato = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.forLanguageTag("es"))
    formato.timeZone = zona
    return formato.format(Date(fechaMs))
}

/** Una línea del registro: "20/12/2026 10:15:00 · PIN · Correcto". */
fun textoRegistro(r: RegistroAcceso, zona: TimeZone = TimeZone.getDefault()): String =
    "${textoFechaRegistro(r.fecha, zona)} · ${textoMetodo(r.metodo)} · ${if (r.exito) "Correcto" else "Fallido"}"

/** Teclas del teclado numérico propio, por filas (los dígitos se escriben; BORRAR y ENTRAR son acciones). */
val FILAS_TECLADO_PIN: List<List<String>> = listOf(
    listOf("1", "2", "3"),
    listOf("4", "5", "6"),
    listOf("7", "8", "9"),
    listOf("BORRAR", "0", "ENTRAR"),
)

/** Agrega [digito] a [actual] sin pasar de [maximo] caracteres. */
fun agregarDigito(actual: String, digito: Char, maximo: Int): String =
    if (digito in '0'..'9' && actual.length < maximo) actual + digito else actual

fun borrarUltimo(actual: String): String = actual.dropLast(1)
