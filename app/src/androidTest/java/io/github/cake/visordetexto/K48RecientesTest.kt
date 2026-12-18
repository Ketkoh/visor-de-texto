package io.github.cake.visordetexto

import android.content.Context
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.cake.visordetexto.android.PreferenciasInterfaz
import io.github.cake.visordetexto.android.RepositorioRecientes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class K48RecientesTest {

    private val contexto: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun limpiar() {
        contexto.getSharedPreferences("recientes", Context.MODE_PRIVATE).edit().clear().commit()
        contexto.getSharedPreferences("interfaz", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun K48_android_uriSinPermisoPersistibleNoSeAgregaYNoLanzaError() {
        val repo = RepositorioRecientes(contexto)
        val inventado = Uri.parse("content://autoridad.inexistente.k48/documento/1")
        val archivoLocal = Uri.fromFile(File(contexto.cacheDir, "k48.txt"))
        assertFalse(repo.registrarApertura(inventado, "a.txt", "TXT", contexto.contentResolver))
        assertFalse(repo.registrarApertura(archivoLocal, "b.txt", "TXT", contexto.contentResolver))
        assertTrue(repo.cargar().isEmpty())
        repo.guardarPosicion(inventado, 5)
        repo.olvidar(inventado, contexto.contentResolver)
        assertTrue(repo.cargar().isEmpty())
    }

    @Test
    fun K48_android_cargarDescartaEntradasSinPermisoVigente() {
        val prefs = contexto.getSharedPreferences("recientes", Context.MODE_PRIVATE)
        prefs.edit().putString("lista", "content://sin.permiso/1\tnombre\tTXT\t1\t0").commit()
        assertTrue(RepositorioRecientes(contexto).cargar().isEmpty())
    }

    @Test
    fun K48_android_cargarNoBorraYLimpiarConPermisosVaciosTampoco() {
        val resolver = contexto.contentResolver
        org.junit.Assume.assumeTrue(resolver.persistedUriPermissions.isEmpty())
        val prefs = contexto.getSharedPreferences("recientes", Context.MODE_PRIVATE)
        val guardado = "content://sin.permiso/1\tnombre\tTXT\t1\t0"
        prefs.edit().putString("lista", guardado).commit()
        val repo = RepositorioRecientes(contexto)
        assertTrue(repo.cargar().isEmpty())
        assertEquals(guardado, prefs.getString("lista", null))
        repo.limpiarSinPermiso(resolver)
        assertEquals(guardado, prefs.getString("lista", null))
    }

    @Test
    fun K48_android_preferenciasInterfazPersisten() {
        assertFalse(PreferenciasInterfaz(contexto).informacionDetallada)
        PreferenciasInterfaz(contexto).informacionDetallada = true
        assertTrue(PreferenciasInterfaz(contexto).informacionDetallada)
        PreferenciasInterfaz(contexto).informacionDetallada = false
        assertEquals(false, PreferenciasInterfaz(contexto).informacionDetallada)
    }
}