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
import io.github.cake.visordetexto.core.ortografia.combinarErrores
import io.github.cake.visordetexto.core.ortografia.trocear
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

/** Resultado de revisar un texto con el corrector del sistema (K-25). */
sealed interface ResultadoRevision {
    /** [completa] es false si se agotó el tiempo de espera o la revisión se cortó a medias. */
    data class Hecha(val errores: List<ErrorOrtografico>, val completa: Boolean) : ResultadoRevision

    data class NoDisponible(val motivo: String) : ResultadoRevision
}

private const val MOTIVO_SIN_CORRECTOR =
    "No hay un corrector ortográfico activo en el sistema. Actívalo en los ajustes de Android " +
        "(Idioma y entrada > Corrector ortográfico; la ruta exacta varía según el fabricante)."
private const val MAX_SUGERENCIAS_PEDIDAS = 5

/**
 * Envoltorio de [TextServicesManager] (K-25, RF-18). Usa solo el corrector ortográfico instalado en
 * el sistema; no incluye diccionarios propios ni pide permisos. No lanza excepciones al llamador
 * (salvo la cancelación de la corrutina, que se respeta).
 */
class CorrectorSistema(context: Context) {

    private val contexto = context.applicationContext

    /**
     * Revisa [texto] en trozos, uno por uno, esperando [tiempoPorTrozoMs] por cada respuesta.
     * Si se agota la espera, devuelve lo reunido hasta ahí con `completa = false`.
     */
    suspend fun revisar(
        texto: String,
        idioma: Locale = Locale.getDefault(),
        tiempoPorTrozoMs: Long = 5000,
    ): ResultadoRevision {
        val tsm = try {
            contexto.getSystemService(Context.TEXT_SERVICES_MANAGER_SERVICE) as? TextServicesManager
        } catch (e: Exception) {
            null
        } ?: return ResultadoRevision.NoDisponible(MOTIVO_SIN_CORRECTOR)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !tsm.isSpellCheckerEnabled) {
            return ResultadoRevision.NoDisponible(MOTIVO_SIN_CORRECTOR)
        }

        var pendiente: CompletableDeferred<Array<SentenceSuggestionsInfo>?>? = null
        val oyente = object : SpellCheckerSession.SpellCheckerSessionListener {
            override fun onGetSuggestions(results: Array<out SuggestionsInfo>?) {
                // No se usa: solo se piden sugerencias por oración.
            }

            override fun onGetSentenceSuggestions(results: Array<out SentenceSuggestionsInfo>?) {
                @Suppress("UNCHECKED_CAST")
                pendiente?.complete(results as? Array<SentenceSuggestionsInfo>)
            }
        }

        val sesion: SpellCheckerSession = try {
            crearSesion(tsm, idioma, oyente)
        } catch (e: Exception) {
            null
        } ?: return ResultadoRevision.NoDisponible(MOTIVO_SIN_CORRECTOR)

        try {
            val porTrozo = mutableListOf<Pair<Trozo, List<ErrorOrtografico>>>()
            var completa = true
            for (trozo in trocear(texto)) {
                val respuesta = CompletableDeferred<Array<SentenceSuggestionsInfo>?>()
                pendiente = respuesta
                val resultado = try {
                    sesion.getSentenceSuggestions(arrayOf(TextInfo(trozo.texto)), MAX_SUGERENCIAS_PEDIDAS)
                    withTimeoutOrNull(tiempoPorTrozoMs) { respuesta.await() }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
                if (resultado == null) {
                    completa = false
                    break
                }
                porTrozo.add(trozo to mapear(trozo.texto, resultado))
            }
            return ResultadoRevision.Hecha(combinarErrores(porTrozo), completa)
        } finally {
            try {
                sesion.close()
            } catch (e: Exception) {
                // Nada que hacer si el sistema ya cerró la sesión.
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun crearSesion(
        tsm: TextServicesManager,
        idioma: Locale,
        oyente: SpellCheckerSession.SpellCheckerSessionListener,
    ): SpellCheckerSession? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val params = SpellCheckerSession.SpellCheckerSessionParams.Builder()
                .setLocale(idioma)
                .setShouldReferToSpellCheckerLanguageSettings(true)
                .setSupportedAttributes(
                    SuggestionsInfo.RESULT_ATTR_IN_THE_DICTIONARY or SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_TYPO,
                )
                .build()
            tsm.newSpellCheckerSession(params, contexto.mainExecutor, oyente)
        } else {
            // El constructor clásico entrega los callbacks en el hilo principal.
            tsm.newSpellCheckerSession(null, idioma, oyente, true)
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
