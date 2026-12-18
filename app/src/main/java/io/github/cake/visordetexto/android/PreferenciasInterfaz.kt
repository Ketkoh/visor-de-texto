package io.github.cake.visordetexto.android

import android.content.Context
import android.content.SharedPreferences

/**
 * Preferencias de la interfaz (K-48) en SharedPreferences privadas ("interfaz").
 *
 * K-ola5: agrega [numerosLineaTxt] y [ultimoDestino].
 *
 * @param preferencias almacén ya abierto; el constructor de [Context] abre el archivo privado propio.
 */
class PreferenciasInterfaz(private val preferencias: SharedPreferences) {

    /** Abre el archivo privado [NOMBRE_ARCHIVO]. Usa el contexto de aplicación para no retener una Activity. */
    constructor(contexto: Context) : this(
        contexto.applicationContext.getSharedPreferences(NOMBRE_ARCHIVO, Context.MODE_PRIVATE),
    )

    /** Nivel de información: `false` = básico (por defecto); `true` = información detallada. */
    var informacionDetallada: Boolean
        get() = leerBooleano(CLAVE_INFORMACION_DETALLADA)
        set(valor) {
            preferencias.edit().putBoolean(CLAVE_INFORMACION_DETALLADA, valor).apply()
        }

    /** K-ola5: números de línea también en los archivos de texto que no son código (apagado por defecto). */
    var numerosLineaTxt: Boolean
        get() = leerBooleano(CLAVE_NUMEROS_LINEA_TXT)
        set(valor) {
            preferencias.edit().putBoolean(CLAVE_NUMEROS_LINEA_TXT, valor).apply()
        }

    /**
     * K-ola5: uri (como texto) del último archivo que se guardó con el selector del sistema, o `null`.
     * Solo sirve para que el selector abra en esa carpeta; no da acceso a nada.
     */
    var ultimoDestino: String?
        get() = try {
            preferencias.getString(CLAVE_ULTIMO_DESTINO, null)
        } catch (e: ClassCastException) {
            null
        }
        set(valor) {
            preferencias.edit().putString(CLAVE_ULTIMO_DESTINO, valor).apply()
        }

    private fun leerBooleano(clave: String): Boolean =
        try {
            preferencias.getBoolean(clave, false)
        } catch (e: ClassCastException) {
            false
        }

    private companion object {
        const val NOMBRE_ARCHIVO = "interfaz"
        const val CLAVE_INFORMACION_DETALLADA = "informacion_detallada"
        const val CLAVE_NUMEROS_LINEA_TXT = "numeros_linea_txt"
        const val CLAVE_ULTIMO_DESTINO = "ultimo_destino"
    }
}
