package com.safetrack.app.util

import android.media.AudioManager
import android.media.ToneGenerator
import com.safetrack.app.data.datastore.SessionManager
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Effets sonores courts de l'application (décompte, déclenchement, annulation, fin d'alerte).
 *
 * Les sons passent par le canal « notifications » : ils respectent donc le mode silencieux
 * du téléphone, ce qui permet de déclencher une alerte discrètement. Ils peuvent aussi être
 * coupés dans Paramètres. Aucun fichier audio n'est embarqué : les tonalités sont générées.
 */
@Singleton
class SoundEffects @Inject constructor(
    private val sessionManager: SessionManager
) {
    private var generator: ToneGenerator? = null

    @Synchronized
    private fun play(tone: Int, durationMs: Int) {
        if (!sessionManager.soundEffectsEnabled) return
        try {
            val g = generator ?: ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85).also { generator = it }
            g.startTone(tone, durationMs)
        } catch (_: Exception) {
            // Ressources audio indisponibles : on réessaiera avec un nouveau générateur
            try { generator?.release() } catch (_: Exception) {}
            generator = null
        }
    }

    /** Un bip par seconde de décompte, plus aigu et plus long sur les 3 dernières secondes. */
    fun countdownTick(secondsRemaining: Int) =
        if (secondsRemaining <= 3) play(ToneGenerator.TONE_PROP_BEEP2, 220) else play(ToneGenerator.TONE_PROP_BEEP, 90)

    /** Alerte envoyée. */
    fun alertStarted() = play(ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK, 900)

    /** Décompte annulé ou action refusée (mot de passe incorrect…). */
    fun cancelled() = play(ToneGenerator.TONE_PROP_NACK, 200)

    /** Alerte terminée, action confirmée. */
    fun confirmed() = play(ToneGenerator.TONE_SUP_CONFIRM, 350)
}
