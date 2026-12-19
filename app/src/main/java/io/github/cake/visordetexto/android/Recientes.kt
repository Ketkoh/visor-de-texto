package io.github.cake.visordetexto.android

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import io.github.cake.visordetexto.core.recientes.Reciente
import io.github.cake.visordetexto.core.recientes.actualizarPosicion
import io.github.cake.visordetexto.core.recientes.agregar
import io.github.cake.visordetexto.core.recientes.deserializar
import io.github.cake.visordetexto.core.recientes.quitar
import io.github.cake.visordetexto.core.recientes.serializar

/**
 * Archivos recientes (K-48) en SharedPreferences privadas ("recientes"). Nunca pide permisos de
 * almacenamiento: solo conserva el permiso de lectura que concede el selector del sistema.
 *
 * Cualquier hilo puede llamar a los métodos públicos: están sincronizados entre sí (un solo candado por
 * instancia). Si la app usa varias instancias sobre el mismo archivo, conviene compartir una sola.
 *
 * Ningún método lanza error al que lo llama. Un archivo que llegó por VIEW o SEND desde otra app suele
 * no tener permiso persistible: no se agrega a la lista.
 *
 * @param preferencias almacén ya abierto; el constructor de [Context] abre el archivo privado propio.
 */
class RepositorioRecientes(
    private val preferencias: SharedPreferences,
    private val resolverPropio: ContentResolver? = null,
) {

    /** Abre el archivo privado [NOMBRE_ARCHIVO]. Usa el contexto de aplicación para no retener una Activity. */
    constructor(contexto: Context) : this(
        contexto.applicationContext.getSharedPreferences(NOMBRE_ARCHIVO, Context.MODE_PRIVATE),
        contexto.applicationContext.contentResolver,
    )

    /** Como [cargar] con el resolver del contexto con que se creó. Sin resolver, devuelve la lista sin filtrar. */
    @Synchronized
    fun cargar(): List<Reciente> = resolverPropio?.let { cargar(it) } ?: leer()

    /**
     * Lista guardada, sin las entradas cuyo uri ya no tiene permiso persistido. Solo filtra lo que
     * devuelve: no escribe ni borra nada (un permiso puede faltar de forma transitoria). Para borrar
     * de verdad use [limpiarSinPermiso].
     */
    @Synchronized
    fun cargar(resolver: ContentResolver): List<Reciente> {
        val guardada = leer()
        val vigentes = permisosDeLectura(resolver) ?: return guardada
        return guardada.filter { it.uri in vigentes }
    }

    /**
     * Borra de la lista las entradas sin permiso de lectura persistido y libera los permisos que la app
     * conserva y ya no están en la lista (huérfanos). Si el sistema no informa ningún permiso
     * persistido, no toca nada: una lista vacía puede ser un fallo transitorio y no debe borrar los
     * recientes. Pensado para llamarse al iniciar la app.
     */
    @Synchronized
    fun limpiarSinPermiso(resolver: ContentResolver) {
        val vigentes = permisosDeLectura(resolver) ?: return
        if (vigentes.isEmpty()) return
        val guardada = leer()
        val filtrada = guardada.filter { it.uri in vigentes }
        if (filtrada.size != guardada.size) escribir(filtrada)
        val enLista = filtrada.map { it.uri }.toSet()
        for (huerfano in vigentes - enLista) liberar(Uri.parse(huerfano), resolver)
    }

    /** Uris con permiso de lectura persistido, o `null` si el sistema falla al informarlos. */
    private fun permisosDeLectura(resolver: ContentResolver): Set<String>? =
        try {
            resolver.persistedUriPermissions.filter { it.isReadPermission }.map { it.uri.toString() }.toSet()
        } catch (e: RuntimeException) {
            null
        }

    /**
     * Registra la apertura de [uri]. Intenta conservar el permiso de lectura; si el sistema lo niega
     * (SecurityException) no agrega nada y devuelve `false`. Los expulsados por el tope pierden su permiso.
     */
    @Synchronized
    fun registrarApertura(uri: Uri, nombre: String?, formato: String?, resolver: ContentResolver): Boolean {
        try {
            resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: RuntimeException) {
            // SecurityException u otro error del proveedor: sin permiso persistible no se recuerda.
            return false
        }
        val resultado = agregar(leer(), Reciente(uri.toString(), nombre, formato, System.currentTimeMillis()))
        escribir(resultado.lista)
        for (e in resultado.expulsados) liberar(Uri.parse(e.uri), resolver)
        return true
    }

    /** Guarda la posición de lectura de [uri] si está en la lista. */
    @Synchronized
    fun guardarPosicion(uri: Uri, posicion: Long) {
        val actual = leer()
        val clave = uri.toString()
        if (actual.none { it.uri == clave }) return
        escribir(actualizarPosicion(actual, clave, posicion))
    }

    /** Quita [uri] de la lista y libera su permiso. No toca el archivo. */
    @Synchronized
    fun olvidar(uri: Uri, resolver: ContentResolver) {
        escribir(quitar(leer(), uri.toString()))
        liberar(uri, resolver)
    }

    private fun leer(): List<Reciente> =
        try {
            deserializar(preferencias.getString(CLAVE_LISTA, null))
        } catch (e: ClassCastException) {
            emptyList()
        }

    private fun escribir(lista: List<Reciente>) {
        preferencias.edit().putString(CLAVE_LISTA, serializar(lista)).apply()
    }

    private fun liberar(uri: Uri, resolver: ContentResolver) {
        try {
            resolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: RuntimeException) {
            // Permiso ya perdido o uri sin permiso: no hay nada que liberar.
        }
    }

    private companion object {
        const val NOMBRE_ARCHIVO = "recientes"
        const val CLAVE_LISTA = "lista"
    }
}
