package com.safetrack.app

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Résultat réel de l'envoi d'un SMS (accepté ou refusé par le réseau). */
class SmsSentReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(EXTRA_ID) ?: return
        // Garantit que le moteur Flutter existe (processus relancé pour ce message)
        (context.applicationContext as? MainApplication)?.engine()
        NativeChannel.dispatchSmsStatus(id, resultCode == Activity.RESULT_OK)
    }

    companion object {
        const val ACTION = "com.safetrack.app.SMS_SENT"
        const val EXTRA_ID = "id"
    }
}

/** Boutons des notifications : « SOS » (protection) et « Annuler » (décompte). */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        (context.applicationContext as? MainApplication)?.engine()
        when (intent.action) {
            ACTION_SOS -> NativeChannel.dispatchAction("sos")
            ACTION_CANCEL -> {
                Notifications.clearCountdown(context)
                NativeChannel.dispatchAction("cancel_countdown")
            }
        }
    }

    companion object {
        const val ACTION_SOS = "com.safetrack.app.ACTION_SOS"
        const val ACTION_CANCEL = "com.safetrack.app.ACTION_CANCEL_COUNTDOWN"
    }
}

/**
 * Après un redémarrage, Android interdit de relancer le micro sans action de l'utilisateur :
 * si la protection était active, une notification invite à rouvrir SafeTrack.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val flutterPrefs = context.getSharedPreferences("safetrack_flags", Context.MODE_PRIVATE)
        val guard = flutterPrefs.getBoolean("guard_enabled", false)
        val alert = flutterPrefs.getBoolean("alert_active", false)
        if (guard || alert) Notifications.showResume(context, alert)
    }
}
