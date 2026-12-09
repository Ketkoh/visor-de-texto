package io.github.cake.visordetexto

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.cake.visordetexto.android.CorrectorSistema
import io.github.cake.visordetexto.android.MotivoSinCorrector
import io.github.cake.visordetexto.android.ResultadoRevision
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class K25CorrectorInstrumentadoTest {

    private val contexto get() = InstrumentationRegistry.getInstrumentation().targetContext

    // Se ejecuta fuera del hilo del test para no bloquear el hilo principal (el corrector usa Main en API 24-30).
    private fun revisar(texto: String, idioma: Locale?, limiteMs: Long): ResultadoRevision = runBlocking(Dispatchers.Default) {
        withTimeout(limiteMs) { withContext(Dispatchers.Default) { CorrectorSistema(contexto).revisar(texto, idioma) } }
    }

    private fun validarDesplazamientos(texto: String, r: ResultadoRevision.Hecha) {
        for (e in r.errores) {
            assertTrue(e.inicio >= 0 && e.fin <= texto.length && e.fin > e.inicio)
            assertTrue(texto.substring(e.inicio, e.fin) == e.palabra)
            assertTrue(e.palabra.any { it.isLetter() })
        }
    }

    @Test
    fun K25_android_textoVacio_noSeCuelga() {
        val r = revisar("", null, 10_000)
        Log.i("K25", "vacio -> $r")
        if (r is ResultadoRevision.NoDisponible) {
            Log.i("K25", "NoDisponible: ${r.motivo} ${r.mensaje}")
            assumeTrue("Sin corrector: ${r.motivo}", false)
        }
        assertTrue(r is ResultadoRevision.Hecha && r.errores.isEmpty())
    }

    @Test
    fun K25_android_idiomaNull_textoEnIngles() {
        val texto = "This is a txet with an eror."
        val r = revisar(texto, null, 30_000)
        if (r is ResultadoRevision.NoDisponible) {
            Log.i("K25", "idiomaNull NoDisponible: ${r.motivo} ${r.mensaje}")
            assumeTrue("Sin corrector: ${r.motivo}", false)
            return
        }
        r as ResultadoRevision.Hecha
        Log.i("K25", "idiomaNull Hecha errores=${r.errores} completa=${r.completa} palabras=${r.palabrasRevisadas}")
        assertTrue("palabras=${r.palabrasRevisadas}", r.palabrasRevisadas >= 5)
        assertTrue(r.completa)
        validarDesplazamientos(texto, r)
    }

    @Test
    fun K25_android_idiomaEs_hechaOIdiomaNoDisponible() {
        val texto = "Esto es un txto con un herror."
        val r = revisar(texto, Locale.forLanguageTag("es"), 30_000)
        Log.i("K25", "idiomaEs -> $r")
        when (r) {
            is ResultadoRevision.NoDisponible -> {
                Log.i("K25", "idiomaEs NoDisponible: ${r.motivo} ${r.mensaje}")
                assertTrue(
                    "motivo=${r.motivo}",
                    r.motivo == MotivoSinCorrector.IDIOMA_NO_DISPONIBLE,
                )
            }
            is ResultadoRevision.Hecha -> validarDesplazamientos(texto, r)
        }
    }
}
