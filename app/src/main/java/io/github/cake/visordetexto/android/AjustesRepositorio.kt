package io.github.cake.visordetexto.android

import android.content.Context
import android.content.SharedPreferences
import io.github.cake.visordetexto.core.AjustesLectura
import io.github.cake.visordetexto.core.FuenteLectura

/**
 * Persistencia de los ajustes de lectura (K-18 / RF-09) en SharedPreferences privadas.
 *
 * - Archivo privado de la app (MODE_PRIVATE): no necesita permisos ni dependencias.
 * - [cargar] devuelve siempre un [AjustesLectura] válido: lo que falte usa el valor por defecto y el
 *   resultado pasa por [AjustesLectura.normalizado].
 * - Cada valor se lee por separado: si uno está guardado con un tipo inesperado (archivo editado o
 *   corrupto) solo ese vuelve a su valor por defecto; los demás se conservan.
 * - Solo guarda los cuatro ajustes. No toca ningún archivo del usuario.
 *
 * Hilos: [cargar] es una lectura de un archivo diminuto (la primera vez el sistema lo carga y la
 * llamada espera esa carga); [guardar] aplica en memoria al instante y escribe a disco en segundo plano.
 *
 * @param preferencias almacén ya abierto; el constructor de [Context] abre el archivo privado propio.
 */
class AjustesRepositorio(private val preferencias: SharedPreferences) {

    /** Abre el archivo privado [NOMBRE_ARCHIVO]. Usa el contexto de aplicación para no retener una Activity. */
    constructor(contexto: Context) : this(
        contexto.applicationContext.getSharedPreferences(NOMBRE_ARCHIVO, Context.MODE_PRIVATE),
    )

    /** Lee los ajustes guardados (o los valores por defecto) y los normaliza. */
    fun cargar(): AjustesLectura {
        val porDefecto = AjustesLectura()
        return AjustesLectura(
            tamanoFuente = leerOPorDefecto(porDefecto.tamanoFuente) {
                preferencias.getInt(CLAVE_TAMANO_FUENTE, porDefecto.tamanoFuente)
            },
            interlineado = leerOPorDefecto(porDefecto.interlineado) {
                preferencias.getFloat(CLAVE_INTERLINEADO, porDefecto.interlineado)
            },
            altoContraste = leerOPorDefecto(porDefecto.altoContraste) {
                preferencias.getBoolean(CLAVE_ALTO_CONTRASTE, porDefecto.altoContraste)
            },
            lecturaBionica = leerOPorDefecto(porDefecto.lecturaBionica) {
                preferencias.getBoolean(CLAVE_LECTURA_BIONICA, porDefecto.lecturaBionica)
            },
            fuente = leerOPorDefecto(porDefecto.fuente) {
                FuenteLectura.desdeTexto(preferencias.getString(CLAVE_FUENTE, null))
            },
        ).normalizado()
    }

    /**
     * Guarda los ajustes en una sola edición (se escriben juntos o ninguno). Se guardan ya
     * normalizados, para que el archivo no contenga valores fuera de rango o de paso.
     */
    fun guardar(ajustes: AjustesLectura) {
        val a = ajustes.normalizado()
        preferencias.edit()
            .putInt(CLAVE_TAMANO_FUENTE, a.tamanoFuente)
            .putFloat(CLAVE_INTERLINEADO, a.interlineado)
            .putBoolean(CLAVE_ALTO_CONTRASTE, a.altoContraste)
            .putBoolean(CLAVE_LECTURA_BIONICA, a.lecturaBionica)
            .putString(CLAVE_FUENTE, a.fuente.nombreGuardado)
            .apply()
    }

    /** SharedPreferences lanza ClassCastException si la clave existe con otro tipo. */
    private inline fun <T> leerOPorDefecto(porDefecto: T, lectura: () -> T): T =
        try {
            lectura()
        } catch (e: ClassCastException) {
            porDefecto
        }

    private companion object {
        const val NOMBRE_ARCHIVO = "ajustes_lectura"
        const val CLAVE_TAMANO_FUENTE = "tamano_fuente"
        const val CLAVE_INTERLINEADO = "interlineado"
        const val CLAVE_ALTO_CONTRASTE = "alto_contraste"
        const val CLAVE_LECTURA_BIONICA = "lectura_bionica"
        const val CLAVE_FUENTE = "fuente_lectura"
    }
}