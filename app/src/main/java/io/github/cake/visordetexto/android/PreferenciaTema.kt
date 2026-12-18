package io.github.cake.visordetexto.android

import android.content.Context
import android.content.SharedPreferences
import io.github.cake.visordetexto.ui.theme.Tema

/**
 * Persistencia del tema (K-35, ampliada en K-47) en SharedPreferences privadas, clave "tema".
 * Sin permisos.
 *
 * [cargar] siempre devuelve un valor válido. Si la clave "tema" no existe, migra desde la clave
 * antigua "modo_tema" de K-35 (SISTEMA -> SISTEMA, CLARO -> CAFE, OSCURO -> OSCURO). Un texto
 * desconocido o con tipo inesperado da SISTEMA. [guardar] aplica en memoria al instante y escribe a
 * disco en segundo plano; la clave antigua no se borra (no hace falta y evita perder datos).
 */
class PreferenciaTema(private val preferencias: SharedPreferences) {

    /** Abre el archivo privado [NOMBRE_ARCHIVO] con el contexto de aplicación (no retiene la Activity). */
    constructor(contexto: Context) : this(
        contexto.applicationContext.getSharedPreferences(NOMBRE_ARCHIVO, Context.MODE_PRIVATE),
    )

    fun cargar(): Tema =
        try {
            if (preferencias.contains(CLAVE_TEMA)) {
                Tema.desdeTexto(preferencias.getString(CLAVE_TEMA, null))
            } else {
                Tema.desdeModoTemaAntiguo(preferencias.getString(CLAVE_MODO_TEMA_ANTIGUA, null))
            }
        } catch (e: ClassCastException) {
            Tema.SISTEMA
        }

    fun guardar(tema: Tema) {
        preferencias.edit().putString(CLAVE_TEMA, tema.nombreGuardado).apply()
    }

    private companion object {
        const val NOMBRE_ARCHIVO = "preferencia_tema"
        const val CLAVE_TEMA = "tema"
        const val CLAVE_MODO_TEMA_ANTIGUA = "modo_tema"
    }
}