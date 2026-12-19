package io.github.cake.visordetexto.android

import android.content.SharedPreferences
import io.github.cake.visordetexto.core.AjustesLectura
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// Claves del archivo de preferencias: son parte del formato guardado, por eso se fijan aquí.
private const val CLAVE_TAMANO = "tamano_fuente"
private const val CLAVE_INTERLINEADO = "interlineado"
private const val CLAVE_ALTO_CONTRASTE = "alto_contraste"
private const val CLAVE_BIONICA = "lectura_bionica"
private const val CLAVE_FUENTE = "fuente_lectura" // K-47

/**
 * Prueba adicional de K-18 (no sustituye a AjustesLecturaTest, LecturaBionicaTest ni ContrasteTest).
 * Usa un SharedPreferences falso en memoria: sin Robolectric y sin dependencias nuevas.
 */
class AjustesRepositorioTest {

    @Test
    fun `K-18 sin preferencias se usan los valores por defecto`() {
        val p = PreferenciasFalsas()
        assertEquals(AjustesLectura(16, 1.0f, altoContraste = false, lecturaBionica = false), AjustesRepositorio(p).cargar())
    }

    @Test
    fun `K-18 cargar no escribe nada`() {
        val p = PreferenciasFalsas()
        AjustesRepositorio(p).cargar()
        assertEquals(0, p.ediciones)
        assertTrue(p.datos.isEmpty())
    }

    @Test
    fun `K-18 guardar y recuperar los cuatro valores tras reiniciar`() {
        val p = PreferenciasFalsas()
        val guardado = AjustesLectura(24, 1.5f, altoContraste = true, lecturaBionica = true)
        AjustesRepositorio(p).guardar(guardado)
        // Una instancia nueva sobre el mismo almacén equivale a reabrir la app.
        assertEquals(guardado, AjustesRepositorio(p).cargar())
    }

    @Test
    fun `K-18 todos los estados validos hacen ida y vuelta`() {
        for (t in 12..32 step 2) {
            for (k in 0..4) {
                for (b in 0..3) {
                    val a = AjustesLectura(t, 1.0f + k * 0.25f, altoContraste = (b and 1) != 0, lecturaBionica = (b and 2) != 0)
                    val p = PreferenciasFalsas()
                    AjustesRepositorio(p).guardar(a)
                    assertEquals(a, AjustesRepositorio(p).cargar())
                }
            }
        }
    }

    @Test
    fun `K-18 guardar escribe las cuatro claves en una sola edicion`() {
        val p = PreferenciasFalsas()
        AjustesRepositorio(p).guardar(AjustesLectura(18, 1.25f, altoContraste = false, lecturaBionica = true))
        assertEquals(1, p.ediciones)
        assertEquals(setOf(CLAVE_TAMANO, CLAVE_INTERLINEADO, CLAVE_ALTO_CONTRASTE, CLAVE_BIONICA, CLAVE_FUENTE), p.datos.keys)
    }

    @Test
    fun `K-18 guardar de nuevo sobrescribe y no deja claves extra`() {
        val p = PreferenciasFalsas()
        val r = AjustesRepositorio(p)
        r.guardar(AjustesLectura(30, 2.0f, altoContraste = true, lecturaBionica = true))
        val segundo = AjustesLectura(14, 1.0f, altoContraste = false, lecturaBionica = false)
        r.guardar(segundo)
        assertEquals(segundo, AjustesRepositorio(p).cargar())
        assertEquals(5, p.datos.size)
    }

    @Test
    fun `K-18 guardar escribe valores ya normalizados`() {
        val p = PreferenciasFalsas()
        AjustesRepositorio(p).guardar(AjustesLectura(13, 1.625f, altoContraste = false, lecturaBionica = true))
        assertEquals(14, p.datos[CLAVE_TAMANO])
        assertEquals(1.75f, p.datos[CLAVE_INTERLINEADO])
    }

    @Test
    fun `K-18 valores guardados fuera de rango se limitan al cargar`() {
        val p = PreferenciasFalsas()
        p.datos[CLAVE_TAMANO] = 99
        p.datos[CLAVE_INTERLINEADO] = 9f
        p.datos[CLAVE_ALTO_CONTRASTE] = true
        p.datos[CLAVE_BIONICA] = true
        assertEquals(AjustesLectura(32, 2.0f, altoContraste = true, lecturaBionica = true), AjustesRepositorio(p).cargar())

        p.datos[CLAVE_TAMANO] = Int.MIN_VALUE
        p.datos[CLAVE_INTERLINEADO] = -5f
        assertEquals(AjustesLectura(12, 1.0f, altoContraste = true, lecturaBionica = true), AjustesRepositorio(p).cargar())
    }

    @Test
    fun `K-18 valores guardados fuera de paso se ajustan y los empates suben`() {
        val p = PreferenciasFalsas()
        p.datos[CLAVE_TAMANO] = 13
        p.datos[CLAVE_INTERLINEADO] = 1.125f
        assertEquals(AjustesLectura(14, 1.25f), AjustesRepositorio(p).cargar())

        p.datos[CLAVE_TAMANO] = 15
        p.datos[CLAVE_INTERLINEADO] = 1.625f
        assertEquals(AjustesLectura(16, 1.75f), AjustesRepositorio(p).cargar())
    }

    @Test
    fun `K-18 interlineado guardado no finito usa el valor por defecto`() {
        val p = PreferenciasFalsas()
        p.datos[CLAVE_INTERLINEADO] = Float.NaN
        assertEquals(1.0f, AjustesRepositorio(p).cargar().interlineado, 0f)
        p.datos[CLAVE_INTERLINEADO] = Float.POSITIVE_INFINITY
        assertEquals(1.0f, AjustesRepositorio(p).cargar().interlineado, 0f)
    }

    @Test
    fun `K-18 tamano con tipo incorrecto vuelve al defecto y conserva los demas`() {
        val p = PreferenciasFalsas()
        p.datos[CLAVE_TAMANO] = "grande"
        p.datos[CLAVE_INTERLINEADO] = 1.75f
        p.datos[CLAVE_ALTO_CONTRASTE] = true
        p.datos[CLAVE_BIONICA] = true
        assertEquals(AjustesLectura(16, 1.75f, altoContraste = true, lecturaBionica = true), AjustesRepositorio(p).cargar())
    }

    @Test
    fun `K-18 interlineado con tipo incorrecto vuelve al defecto y conserva los demas`() {
        val p = PreferenciasFalsas()
        p.datos[CLAVE_TAMANO] = 20
        p.datos[CLAVE_INTERLINEADO] = 2 // Int en lugar de Float
        p.datos[CLAVE_ALTO_CONTRASTE] = true
        p.datos[CLAVE_BIONICA] = false
        assertEquals(AjustesLectura(20, 1.0f, altoContraste = true, lecturaBionica = false), AjustesRepositorio(p).cargar())
    }

    @Test
    fun `K-18 con un solo valor guardado los otros tres usan el valor por defecto`() {
        // Cada escenario guarda UNA clave con un valor distinto del defecto y deja las otras tres ausentes.
        val solo = PreferenciasFalsas().apply { datos[CLAVE_TAMANO] = 24 }
        assertEquals(AjustesLectura(24, 1.0f, altoContraste = false, lecturaBionica = false), AjustesRepositorio(solo).cargar())

        val soloInterlineado = PreferenciasFalsas().apply { datos[CLAVE_INTERLINEADO] = 1.5f }
        assertEquals(AjustesLectura(16, 1.5f, altoContraste = false, lecturaBionica = false), AjustesRepositorio(soloInterlineado).cargar())

        val soloContraste = PreferenciasFalsas().apply { datos[CLAVE_ALTO_CONTRASTE] = true }
        assertEquals(AjustesLectura(16, 1.0f, altoContraste = true, lecturaBionica = false), AjustesRepositorio(soloContraste).cargar())

        val soloBionica = PreferenciasFalsas().apply { datos[CLAVE_BIONICA] = true }
        assertEquals(AjustesLectura(16, 1.0f, altoContraste = false, lecturaBionica = true), AjustesRepositorio(soloBionica).cargar())

        // Cargar solo lee: no escribe los valores por defecto que faltaban.
        assertEquals(0, solo.ediciones)
        assertEquals(1, solo.datos.size)
    }

    @Test
    fun `K-18 booleanos con tipo incorrecto vuelven al defecto`() {
        val p = PreferenciasFalsas()
        p.datos[CLAVE_TAMANO] = 22
        p.datos[CLAVE_ALTO_CONTRASTE] = "si"
        p.datos[CLAVE_BIONICA] = 1
        assertEquals(AjustesLectura(22, 1.0f, altoContraste = false, lecturaBionica = false), AjustesRepositorio(p).cargar())
        assertEquals(0, p.ediciones)
    }
}

/**
 * SharedPreferences en memoria. Como el real, lanza ClassCastException si la clave existe con otro
 * tipo; y cuenta las ediciones aplicadas ([ediciones]) para comprobar que guardar usa una sola.
 */
private class PreferenciasFalsas : SharedPreferences {
    val datos = HashMap<String, Any>()

    var ediciones = 0
        private set

    private fun valor(key: String?): Any? = if (key == null) null else datos[key]

    override fun getAll(): MutableMap<String, *> = HashMap(datos)

    override fun getString(key: String?, defValue: String?): String? = (valor(key) as String?) ?: defValue

    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
        (valor(key) as MutableSet<String>?) ?: defValues

    override fun getInt(key: String?, defValue: Int): Int = (valor(key) as Int?) ?: defValue

    override fun getLong(key: String?, defValue: Long): Long = (valor(key) as Long?) ?: defValue

    override fun getFloat(key: String?, defValue: Float): Float = (valor(key) as Float?) ?: defValue

    override fun getBoolean(key: String?, defValue: Boolean): Boolean = (valor(key) as Boolean?) ?: defValue

    override fun contains(key: String?): Boolean = key != null && datos.containsKey(key)

    override fun edit(): SharedPreferences.Editor = EditorFalso()

    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

    private inner class EditorFalso : SharedPreferences.Editor {
        private val pendientes = HashMap<String, Any?>()
        private var limpiar = false

        private fun poner(key: String?, value: Any?): SharedPreferences.Editor {
            pendientes[key!!] = value
            return this
        }

        override fun putString(key: String?, value: String?): SharedPreferences.Editor = poner(key, value)

        override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor = poner(key, values)

        override fun putInt(key: String?, value: Int): SharedPreferences.Editor = poner(key, value)

        override fun putLong(key: String?, value: Long): SharedPreferences.Editor = poner(key, value)

        override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = poner(key, value)

        override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = poner(key, value)

        override fun remove(key: String?): SharedPreferences.Editor = poner(key, null)

        override fun clear(): SharedPreferences.Editor {
            limpiar = true
            return this
        }

        override fun commit(): Boolean {
            aplicar()
            return true
        }

        override fun apply() = aplicar()

        private fun aplicar() {
            if (limpiar) datos.clear()
            for ((clave, valor) in pendientes) {
                if (valor == null) datos.remove(clave) else datos[clave] = valor
            }
            ediciones++
        }
    }
}