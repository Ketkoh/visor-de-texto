package io.github.cake.visordetexto

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.cake.visordetexto.android.BaseBloqueo
import io.github.cake.visordetexto.android.RelojSistema
import io.github.cake.visordetexto.core.bloqueo.AlmacenBloqueo
import io.github.cake.visordetexto.core.bloqueo.ControladorBloqueo
import io.github.cake.visordetexto.core.bloqueo.MetodoAcceso
import io.github.cake.visordetexto.core.bloqueo.RegistroAcceso
import io.github.cake.visordetexto.core.bloqueo.ResultadoOperacion
import io.github.cake.visordetexto.core.bloqueo.ResultadoPin
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * K-56 (A3): la base SQLite real. Esquema v1 con las dos tablas, tope de 100 registros, el PIN en claro no aparece
 * en el archivo y el acceso desde el hilo principal se rechaza. Usa un archivo propio ("bloqueo_prueba_k56.db"):
 * no toca el "bloqueo.db" de la app.
 */
@RunWith(AndroidJUnit4::class)
class K56BaseBloqueoInstrumentadoTest {

    private val contexto: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val nombre = "bloqueo_prueba_k56.db"
    private lateinit var base: BaseBloqueo

    @Before
    fun preparar() {
        contexto.deleteDatabase(nombre)
        base = BaseBloqueo(contexto, nombre)
    }

    @After
    fun limpiar() {
        base.close()
        contexto.deleteDatabase(nombre)
    }

    private fun columnas(tabla: String): List<String> {
        val lista = ArrayList<String>()
        base.readableDatabase.rawQuery("PRAGMA table_info($tabla)", null).use { c ->
            while (c.moveToNext()) lista.add(c.getString(c.getColumnIndexOrThrow("name")))
        }
        return lista
    }

    @Test
    fun K56_android_esquemaV1ConLasDosTablas() {
        val db = base.writableDatabase
        assertEquals(1, db.version)
        val tablas = ArrayList<String>()
        db.rawQuery("SELECT name FROM sqlite_master WHERE type = ? AND name NOT LIKE ? AND name <> ?", arrayOf("table", "sqlite_%", "android_metadata")).use { c ->
            while (c.moveToNext()) tablas.add(c.getString(0))
        }
        assertEquals(listOf("configuracion_bloqueo", "registro_accesos"), tablas.sorted())
        assertEquals(
            listOf("id", "activado", "hash", "sal", "algoritmo", "iteraciones", "huella_activada", "fallos", "ultimo_fallo", "creado", "actualizado"),
            columnas("configuracion_bloqueo"),
        )
        assertEquals(listOf("id", "fecha", "metodo", "exito"), columnas("registro_accesos"))
        assertEquals("bloqueo.db", BaseBloqueo.NOMBRE_ARCHIVO)
    }

    @Test
    fun K56_android_laConfiguracionEsUnaSolaFila() {
        val c = ControladorBloqueo(base, RelojSistema, 50)
        assertEquals(ResultadoOperacion.Hecho, c.activar("2580", "2580"))
        assertEquals(ResultadoOperacion.Hecho, c.cambiarPin("2580", "1357", "1357"))
        base.readableDatabase.rawQuery("SELECT COUNT(*) FROM configuracion_bloqueo", null).use {
            it.moveToFirst()
            assertEquals(1, it.getInt(0))
        }
        // Una segunda fila con otro id no cabe (CHECK id = 1).
        val rechazada = runCatching { base.writableDatabase.execSQL("INSERT INTO configuracion_bloqueo (id, activado, creado, actualizado) VALUES (?, 1, 0, 0)", arrayOf<Any>(2)) }
        assertTrue(rechazada.isFailure)
    }

    @Test
    fun K56_android_guardaYLeeLaConfiguracionConAlgoritmoEIteraciones() {
        val c = ControladorBloqueo(base, RelojSistema, 77)
        c.activar("2580", "2580")
        val leida = base.leerConfiguracion()
        assertNotNull(leida)
        assertTrue(leida!!.activado)
        assertEquals("PBKDF2WithHmacSHA1", leida.hash!!.algoritmo)
        assertEquals(77, leida.hash!!.iteraciones)
        assertEquals(16, leida.hash!!.sal.size)
        assertEquals(32, leida.hash!!.hash.size)
        assertEquals(0, leida.fallos)
        assertFalse(leida.huellaActivada)
        assertEquals(ResultadoPin.Correcto, c.intentarPin("2580"))
    }

    @Test
    fun K56_android_registroConservaSoloLos100MasRecientes() {
        for (i in 1..130) base.agregarRegistro(RegistroAcceso(i.toLong(), if (i % 2 == 0) MetodoAcceso.PIN else MetodoAcceso.HUELLA, i % 3 != 0))
        val lista = base.listarRegistros()
        assertEquals(AlmacenBloqueo.TOPE_REGISTROS, lista.size)
        assertEquals(130L, lista.first().fecha)
        assertEquals(31L, lista.last().fecha)
        base.readableDatabase.rawQuery("SELECT COUNT(*) FROM registro_accesos", null).use {
            it.moveToFirst()
            assertEquals(100, it.getInt(0))
        }
        base.borrarRegistros()
        assertTrue(base.listarRegistros().isEmpty())
    }

    @Test
    fun K56_android_elPinEnClaroNoApareceEnLaBaseNiEnSusArchivos() {
        val pinCorrecto = "73915264"
        val pinFallido = "55192837"
        val c = ControladorBloqueo(base, RelojSistema, 50)
        c.activar(pinCorrecto, pinCorrecto)
        c.intentarPin(pinFallido)
        c.intentarPin(pinCorrecto)
        c.cambiarPin(pinCorrecto, "86420975", "86420975")
        base.close() // fuerza que el diario se aplique al archivo principal
        val dir = contexto.getDatabasePath(nombre).parentFile!!
        val archivos = dir.listFiles { f -> f.name.startsWith(nombre) }!!.toList()
        assertTrue(archivos.any { it.name == nombre })
        for (a in archivos) {
            val texto = String(a.readBytes(), Charsets.ISO_8859_1)
            for (pin in listOf(pinCorrecto, pinFallido, "86420975")) {
                assertFalse("${a.name} contiene un PIN en claro", texto.contains(pin))
            }
            // Tampoco como UTF-16 (por si algún texto se guardara en ese formato).
            val utf16 = String(a.readBytes(), Charsets.UTF_16LE)
            assertFalse(utf16.contains(pinCorrecto))
        }
        // Y la fila guardada trae sal y hash, no el PIN.
        base = BaseBloqueo(contexto, nombre)
        assertNotNull(base.leerConfiguracion()!!.hash)
    }

    @Test
    fun K56_android_desactivarBorraHashYRegistro() {
        val c = ControladorBloqueo(base, RelojSistema, 50)
        c.activar("2580", "2580")
        c.intentarPin("2580")
        assertTrue(base.listarRegistros().isNotEmpty())
        assertEquals(ResultadoOperacion.Hecho, c.desactivar("2580"))
        assertNull(base.leerConfiguracion())
        assertTrue(base.listarRegistros().isEmpty())
        base.readableDatabase.rawQuery("SELECT COUNT(*) FROM configuracion_bloqueo", null).use {
            it.moveToFirst()
            assertEquals(0, it.getInt(0))
        }
    }

    @Test
    fun K56_android_consultasParametrizadasNoSePuedenInyectar() {
        // Un valor con comillas y SQL se trata como dato, nunca como instrucción.
        val intento = "x'); DROP TABLE registro_accesos; --"
        base.readableDatabase.rawQuery("SELECT COUNT(*) FROM registro_accesos WHERE metodo = ?", arrayOf(intento)).use {
            it.moveToFirst()
            assertEquals(0, it.getInt(0))
        }
        base.agregarRegistro(RegistroAcceso(1L, MetodoAcceso.PIN, true))
        assertEquals(1, base.listarRegistros().size)
    }

    @Test
    fun K56_android_noSePuedeUsarEnElHiloPrincipal() {
        var error: Throwable? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            error = runCatching { base.leerConfiguracion() }.exceptionOrNull()
        }
        assertTrue(error is IllegalStateException)
        // Y fuera del hilo principal funciona.
        assertNull(base.leerConfiguracion())
    }

    @Test
    fun K56_android_archivoEnElAlmacenamientoInternoDeLaApp() {
        base.writableDatabase
        val archivo: File = contexto.getDatabasePath(BaseBloqueo.NOMBRE_ARCHIVO)
        assertTrue(archivo.absolutePath, archivo.parentFile!!.name == "databases")
        assertTrue(archivo.absolutePath, archivo.absolutePath.contains(contexto.packageName))
        assertTrue(archivo.exists() || contexto.getDatabasePath(nombre).exists())
    }
}
