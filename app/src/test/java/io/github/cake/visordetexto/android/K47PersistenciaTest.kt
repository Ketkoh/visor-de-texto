package io.github.cake.visordetexto.android

import android.content.SharedPreferences
import io.github.cake.visordetexto.core.AjustesLectura
import io.github.cake.visordetexto.core.FuenteLectura
import io.github.cake.visordetexto.ui.theme.Tema
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Test

/** K-47: persistencia de la fuente y del tema (con migración). Almacén falso en memoria, sin Robolectric. */
class K47PersistenciaTest {

    /** SharedPreferences en memoria: lanza ClassCastException si el tipo no coincide, como el real. */
    private fun almacen(datos: MutableMap<String, Any>): SharedPreferences {
        val editor = Proxy.newProxyInstance(
            SharedPreferences.Editor::class.java.classLoader,
            arrayOf(SharedPreferences.Editor::class.java),
        ) { proxy, metodo, args ->
            when (metodo.name) {
                "putString", "putInt", "putFloat", "putBoolean", "putLong" -> { datos[args[0] as String] = args[1]!!; proxy }
                "apply" -> null
                "commit" -> true
                else -> proxy
            }
        } as SharedPreferences.Editor
        return Proxy.newProxyInstance(
            SharedPreferences::class.java.classLoader,
            arrayOf(SharedPreferences::class.java),
        ) { _, metodo, args ->
            when (metodo.name) {
                "contains" -> datos.containsKey(args[0] as String)
                "edit" -> editor
                "getString" -> (datos[args[0] as String] as String?) ?: args[1]
                "getInt" -> (datos[args[0] as String] as Int?) ?: args[1]
                "getFloat" -> (datos[args[0] as String] as Float?) ?: args[1]
                "getBoolean" -> (datos[args[0] as String] as Boolean?) ?: args[1]
                else -> null
            }
        } as SharedPreferences
    }

    @Test
    fun `K47_fuente por defecto es SANS`() {
        assertEquals(FuenteLectura.SANS, AjustesLectura().fuente)
        assertEquals(FuenteLectura.SANS, AjustesRepositorio(almacen(HashMap())).cargar().fuente)
    }

    @Test
    fun `K47_fuente se guarda y se recupera para las cuatro`() {
        for (f in FuenteLectura.entries) {
            val datos = HashMap<String, Any>()
            AjustesRepositorio(almacen(datos)).guardar(AjustesLectura(fuente = f))
            assertEquals(f, AjustesRepositorio(almacen(datos)).cargar().fuente)
        }
    }

    @Test
    fun `K47_fuente desconocida o de otro tipo da SANS y conserva lo demas`() {
        val datos = HashMap<String, Any>()
        datos["fuente_lectura"] = "COMIC"
        datos["tamano_fuente"] = 20
        val a = AjustesRepositorio(almacen(datos)).cargar()
        assertEquals(FuenteLectura.SANS, a.fuente)
        assertEquals(20, a.tamanoFuente)
        datos["fuente_lectura"] = 7
        assertEquals(FuenteLectura.SANS, AjustesRepositorio(almacen(datos)).cargar().fuente)
    }

    @Test
    fun `K47_nombres visibles de fuente`() {
        assertEquals(
            listOf("Sans (sistema)", "Serif (sistema)", "Monoespaciada", "Atkinson Hyperlegible"),
            FuenteLectura.entries.map { it.nombreVisible },
        )
    }

    @Test
    fun `K47_tema se guarda en la clave tema y se recupera`() {
        for (t in Tema.entries) {
            val datos = HashMap<String, Any>()
            PreferenciaTema(almacen(datos)).guardar(t)
            assertEquals(t.name, datos["tema"])
            assertEquals(t, PreferenciaTema(almacen(datos)).cargar())
        }
    }

    @Test
    fun `K47_migra desde modo_tema si no existe tema`() {
        fun cargarCon(antiguo: String): Tema = PreferenciaTema(almacen(hashMapOf("modo_tema" to antiguo))).cargar()
        assertEquals(Tema.SISTEMA, cargarCon("SISTEMA"))
        assertEquals(Tema.CAFE, cargarCon("CLARO"))
        assertEquals(Tema.OSCURO, cargarCon("OSCURO"))
        assertEquals(Tema.SISTEMA, cargarCon("zzz"))
        assertEquals(Tema.SISTEMA, PreferenciaTema(almacen(HashMap())).cargar())
    }

    @Test
    fun `K47_la clave tema manda sobre modo_tema`() {
        val datos = hashMapOf<String, Any>("modo_tema" to "OSCURO", "tema" to "NEGRO")
        assertEquals(Tema.NEGRO, PreferenciaTema(almacen(datos)).cargar())
        datos["tema"] = "basura"
        assertEquals(Tema.SISTEMA, PreferenciaTema(almacen(datos)).cargar())
        datos["tema"] = 5
        assertEquals(Tema.SISTEMA, PreferenciaTema(almacen(datos)).cargar())
    }
}