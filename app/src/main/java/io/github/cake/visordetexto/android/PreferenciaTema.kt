package io.github.cake.visordetexto.android

import android.content.Context
import android.content.SharedPreferences
import io.github.cake.visordetexto.ui.theme.ModoTema

/**
 * Persistencia del modo de tema (K-35) en SharedPreferences privadas, clave "modo_tema".
 * Archivo propio y nuevo: no toca AjustesLectura, AjustesRepositorio ni core/. Sin permisos.
 *
 * [cargar] siempre devuelve un valor válido (ausente, desconocido o con tipo inesperado -> SISTEMA).
 * [guardar] aplica en memoria al instante y escribe a disco en segundo plano.
 */
class PreferenciaTema(private val preferencias: SharedPreferences) {

    /** Abre el archivo privado [NOMBRE_ARCHIVO] con el contexto de aplicación (no retiene la Activity). */
    constructor(contexto: Context) : this(
        contexto.applicationContext.getSharedPreferences(NOMBRE_ARCHIVO, Context.MODE_PRIVATE),
    )

    fun cargar(): ModoTema =
        try {
            ModoTema.desdeTexto(preferencias.getString(CLAVE_MODO_TEMA, null))
        } catch (e: ClassCastException) {
            ModoTema.SISTEMA
        }

    fun guardar(modo: ModoTema) {
        preferencias.edit().putString(CLAVE_MODO_TEMA, modo.nombreGuardado).apply()
    }

    private companion object {
        const val NOMBRE_ARCHIVO = "preferencia_tema"
        const val CLAVE_MODO_TEMA = "modo_tema"
    }
}