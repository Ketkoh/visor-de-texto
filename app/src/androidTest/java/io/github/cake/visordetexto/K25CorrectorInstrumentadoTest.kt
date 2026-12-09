package io.github.cake.visordetexto

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.cake.visordetexto.android.CorrectorSistema
import io.github.cake.visordetexto.android.ResultadoRevision
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class K25CorrectorInstrumentadoTest {

    private val contexto get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun K25_android_textoVacio_noSeCuelga() {
        val r = runBlocking { withTimeout(10_000) { CorrectorSistema(contexto).revisar("") } }
        Log.i("K25", "vacio -> $r")
        assertTrue(
            r is ResultadoRevision.NoDisponible ||
                (r is ResultadoRevision.Hecha && r.errores.isEmpty()),
        )
    }

    @Test
    fun K25_android_textoConErrores_desplazamientosValidos() {
        val texto = "Esto es un txto con un herror."
        val r = runBlocking {
            withTimeout(30_000) { CorrectorSistema(contexto).revisar(texto, Locale("es")) }
        }
        when (r) {
            is ResultadoRevision.NoDisponible -> Log.i("K25", "NoDisponible: ${r.motivo}")
            is ResultadoRevision.Hecha -> {
                Log.i("K25", "Hecha con ${r.errores.size} errores, completa=${r.completa}: ${r.errores}")
                for (e in r.errores) {
                    assertTrue(e.inicio >= 0 && e.fin <= texto.length && e.fin > e.inicio)
                    assertTrue(texto.substring(e.inicio, e.fin) == e.palabra)
                    assertTrue(e.palabra.any { it.isLetter() })
                }
            }
        }
    }
}
