package io.github.cake.visordetexto.android

import android.content.Context
import android.content.SharedPreferences

/**
 * Preferencias de la interfaz (K-48) en SharedPreferences privadas ("interfaz").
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
        get() = try {
            preferencias.getBoolean(CLAVE_INFORMACION_DETALLADA, false)
        } catch (e: ClassCastException) {
            false
        }
        set(valor) {
            preferencias.edit().putBoolean(CLAVE_INFORMACION_DETALLADA, valor).apply()
        }

    private companion object {
        const val NOMBRE_ARCHIVO = "interfaz"
        const val CLAVE_INFORMACION_DETALLADA = "informacion_detallada"
    }
}
