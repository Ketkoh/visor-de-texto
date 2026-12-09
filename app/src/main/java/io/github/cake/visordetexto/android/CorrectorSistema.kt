package io.github.cake.visordetexto.android

import android.content.Context
import android.os.Build
import android.view.textservice.SentenceSuggestionsInfo
import android.view.textservice.SpellCheckerSession
import android.view.textservice.SuggestionsInfo
import android.view.textservice.TextInfo
import android.view.textservice.TextServicesManager
import io.github.cake.visordetexto.core.ortografia.ErrorOrtografico
import io.github.cake.visordetexto.core.ortografia.Trozo
import io.github.cake.visordetexto.core.ortografia.alcanzoTope
import io.github.cake.visordetexto.core.ortografia.combinarErrores
import io.github.cake.visordetexto.core.ortografia.trocear
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference

/** Causa por la que no se pudo revisar (K-25). */
enum class MotivoSinCorrector { SIN_CORRECTOR, IDIOMA_NO_DISPONIBLE, ERROR }

/** Resultado de revisar un texto con el corrector del sistema (K-25). */
sealed interface ResultadoRevision {
    /**
     * [completa] es false si se agotÃ³ el tiempo de espera o la revisiÃ³n se cortÃ³ a medias (tambiÃ©n
     * si se alcanzÃ³ el tope de errores). [palabrasRevisadas] es la cantidad de palabras sobre las que
     * el corrector respondiÃ³; sirve para distinguir "no marcÃ³ ninguna" de "no revisÃ³ nada".
     */
    data class Hecha(
        val errores: List<ErrorOrtografico>,
        val completa: Boolean,
        val palabrasRevisadas: Int = 0,
    ) : ResultadoRevision

    data class NoDisponible(val motivo: MotivoSinCorrector, val mensaje: String) : ResultadoRevision
}

private const val MENSAJE_SIN_CORRECTOR =
    "No hay un corrector ortogrÃ¡fico activo en el sistema. ActÃ­valo en los ajustes de Android " +
        "(Idioma y entrada > Corrector ortogrÃ¡fico; la ruta exacta varÃ­a segÃºn el fabricante)."
private const val MAX_SUGERENCIAS_PEDIDAS = 5

/**
 * Envoltorio de [TextServicesManager] (K-25, RF-18). Usa solo el corrector ortogrÃ¡fico instalado en
 * el sistema; no incluye diccionarios propios ni pide permisos. No lanza excepciones al llamador
 * (salvo la cancelaciÃ³n de la corrutina, que se respeta).
 *
 * No llamar con runBlocking desde el hilo principal: en API 24-30 la sesiÃ³n se crea en el hilo
 * principal (su Handler necesita un Looper) y habrÃ­a un bloqueo.
 */
class CorrectorSistema(context: Context) {

    private val contexto = context.applicationContext

    /** Respuesta pendiente: nÃºmero de secuencia del trozo pedido y su espera. */
    private class Espera(val secuencia: Int, val respuesta: CompletableDeferred<Array<SentenceSuggestionsInfo>?>)

    /**
     * Revisa [texto] en trozos, uno por uno, esperando [tiempoPorTrozoMs] por cada respuesta.
     * Con [idioma] null usa el idioma configurado en los ajustes del corrector; con un idioma
     * explÃ­cito exige ese idioma. Si se agota la espera, devuelve lo reunido con `completa = false`.
     * [alProgreso] se llama despuÃ©s de cada trozo con (hechos, total).
     */
    suspend fun revisar(
        texto: String,
        idioma: Locale? = null,
        tiempoPorTrozoMs: Long = 5000,
        alProgreso: (hechos: Int, total: Int) -> Unit = { _, _ -> },
    ): ResultadoRevision {
        val tsm = try {
            contexto.getSystemService(Context.TEXT_SERVICES_MANAGER_SERVICE) as? TextServicesManager
        } catch (e: Exception) {
            null
        } ?: return ResultadoRevision.NoDisponible(MotivoSinCorrector.SIN_CORRECTOR, MENSAJE_SIN_CORRECTOR)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !tsm.isSpellCheckerEnabled) {
            return ResultadoRevision.NoDisponible(MotivoSinCorrector.SIN_CORRECTOR, MENSAJE_SIN_CORRECTOR)
        }

        val pendiente = AtomicReference<Espera?>(null)
        val oyente = object : SpellCheckerSession.SpellCheckerSessionListener {
            override fun onGetSuggestions(results: Array<out SuggestionsInfo>?) {
                // No se usa: solo se piden sugerencias por oraciÃ³n.
            }

            override fun onGetSentenceSuggestions(results: Array<out SentenceSuggestionsInfo>?) {
                val espera = pendiente.get() ?: return
                val arreglo = results?.let { arrayOf(*it) }
                if (arreglo != null && !corresponde(arreglo, espera.secuencia)) return
                espera.respuesta.complete(arreglo)
            }
        }

        // En API 31+ los callbacks llegan a un ejecutor propio; en 24-30 al hilo que creÃ³ la sesiÃ³n.
        val ejecutor: ExecutorService? =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Executors.newSingleThreadExecutor() else null

        var sesion: SpellCheckerSession? = null
        try {
            sesion = try {
                if (ejecutor != null) {
                    crearSesion(tsm, idioma, oyente, ejecutor)
                } else {
                    withContext(Dispatchers.Main) { crearSesion(tsm, idioma, oyente, null) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return ResultadoRevision.NoDisponible(
                    MotivoSinCorrector.ERROR,
                    "No se pudo iniciar el corrector del sistema.",
                )
            }
            if (sesion == null) {
                return if (idioma != null) {
                    ResultadoRevision.NoDisponible(
                        MotivoSinCorrector.IDIOMA_NO_DISPONIBLE,
                        "El corrector del sistema no tiene activado el idioma " +
                            "${idioma.getDisplayName(Locale.forLanguageTag("es"))}.",
                    )
                } else {
                    ResultadoRevision.NoDisponible(MotivoSinCorrector.SIN_CORRECTOR, MENSAJE_SIN_CORRECTOR)
                }
            }

            val trozos = trocear(texto)
            val porTrozo = mutableListOf<Pair<Trozo, List<ErrorOrtografico>>>()
            var completa = true
            var palabras = 0
            for ((i, trozo) in trozos.withIndex()) {
                val espera = Espera(i, CompletableDeferred())
                pendiente.set(espera)
                val resultado = try {
                    sesion.getSentenceSuggestions(
                        arrayOf(TextInfo(trozo.texto, 0, espera.secuencia)),
                        MAX_SUGERENCIAS_PEDIDAS,
                    )
                    withTimeoutOrNull(tiempoPorTrozoMs) { espera.respuesta.await() }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
                if (resultado == null) {
                    completa = false
                    break
                }
                palabras += resultado.sumOf { it.suggestionsCount }
                porTrozo.add(trozo to mapear(trozo.texto, resultado))
                alProgreso(i + 1, trozos.size)
                if (alcanzoTope(porTrozo)) {
                    completa = i + 1 == trozos.size
                    break
                }
            }
            return ResultadoRevision.Hecha(combinarErrores(porTrozo), completa, palabras)
        } finally {
            pendiente.set(null)
            try {
                sesion?.close()
            } catch (e: Exception) {
                // Nada que hacer si el sistema ya cerrÃ³ la sesiÃ³n.
            }
            ejecutor?.shutdown()
        }
    }

    /** True si la respuesta es del trozo con [secuencia] (o no trae informaciÃ³n para comprobarlo). */
    private fun corresponde(respuestas: Array<SentenceSuggestionsInfo>, secuencia: Int): Boolean {
        for (r in respuestas) {
            if (r.suggestionsCount > 0) {
                val info = r.getSuggestionsInfoAt(0) ?: continue
                return info.sequence == secuencia
            }
        }
        return true
    }

    @Suppress("DEPRECATION")
    private fun crearSesion(
        tsm: TextServicesManager,
        idioma: Locale?,
        oyente: SpellCheckerSession.SpellCheckerSessionListener,
        ejecutor: ExecutorService?,
    ): SpellCheckerSession? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && ejecutor != null) {
            val builder = SpellCheckerSession.SpellCheckerSessionParams.Builder()
                .setShouldReferToSpellCheckerLanguageSettings(idioma == null)
                .setSupportedAttributes(
                    SuggestionsInfo.RESULT_ATTR_IN_THE_DICTIONARY or SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_TYPO,
                )
            if (idioma != null) builder.setLocale(idioma)
            tsm.newSpellCheckerSession(builder.build(), ejecutor, oyente)
        } else {
            // El constructor clÃ¡sico entrega los callbacks en el hilo que lo llama (debe tener Looper).
            tsm.newSpellCheckerSession(null, idioma, oyente, idioma == null)
        }

    /** Convierte la respuesta del sistema en errores con desplazamientos relativos al trozo. */
    private fun mapear(texto: String, respuestas: Array<SentenceSuggestionsInfo>): List<ErrorOrtografico> {
        val errores = mutableListOf<ErrorOrtografico>()
        for (r in respuestas) {
            for (i in 0 until r.suggestionsCount) {
                val info = r.getSuggestionsInfoAt(i) ?: continue
                val attrs = info.suggestionsAttributes
                if (attrs and SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_TYPO == 0) continue
                if (attrs and SuggestionsInfo.RESULT_ATTR_IN_THE_DICTIONARY != 0) continue
                val inicio = r.getOffsetAt(i)
                val fin = inicio + r.getLengthAt(i)
                if (inicio < 0 || fin <= inicio || fin > texto.length) continue
                val sugerencias = (0 until info.suggestionsCount).map { info.getSuggestionAt(it) }
                errores.add(ErrorOrtografico(inicio, fin, texto.substring(inicio, fin), sugerencias))
            }
        }
        return errores
    }
}
