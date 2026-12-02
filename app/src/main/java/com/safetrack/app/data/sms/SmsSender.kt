package com.safetrack.app.data.sms

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import com.safetrack.app.receiver.SmsStatusReceiver
import com.safetrack.app.util.Constants
import com.safetrack.app.util.PermissionHelper
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Envoi direct de SMS depuis le téléphone (réseau GSM) : fonctionne sans Internet
 * et sans aucun serveur. C'est le canal principal de notification des contacts.
 */
@Singleton
class SmsSender @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun hasPermission(): Boolean = PermissionHelper.hasPermission(context, Manifest.permission.SEND_SMS)

    /** Explique pourquoi l'envoi est impossible, ou null si tout est prêt. */
    fun unavailableReason(): String? {
        if (!context.packageManager.hasSystemFeature("android.hardware.telephony")) {
            return "Cet appareil ne peut pas envoyer de SMS."
        }
        if (!hasPermission()) return "L'autorisation d'envoyer des SMS n'est pas accordée."
        val airplane = Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
        if (airplane) return "Le mode avion est activé : les SMS d'alerte ne partiront pas."
        val tm = context.getSystemService(TelephonyManager::class.java)
        if (tm != null && tm.simState == TelephonyManager.SIM_STATE_ABSENT) {
            return "Aucune carte SIM : les SMS d'alerte ne partiront pas."
        }
        return null
    }

    fun canSend(): Boolean = unavailableReason() == null

    @Suppress("DEPRECATION")
    private fun smsManager(): SmsManager {
        // Double SIM : on utilise explicitement la SIM définie par défaut pour les SMS
        val subId = try { SubscriptionManager.getDefaultSmsSubscriptionId() } catch (_: Exception) { -1 }
        if (subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(SmsManager::class.java) ?: SmsManager.getDefault())
                    .createForSubscriptionId(subId)
            } else {
                SmsManager.getSmsManagerForSubscriptionId(subId)
            }
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(SmsManager::class.java) ?: SmsManager.getDefault()
        } else {
            SmsManager.getDefault()
        }
    }

    /**
     * @param notificationId identifiant de la ligne `notification` à mettre à jour quand
     *        l'opérateur confirme (ou refuse) l'envoi ; null pour un envoi non suivi.
     * @return true si le SMS a été remis au système pour envoi.
     */
    fun send(phoneNumber: String, message: String, notificationId: String? = null): Boolean {
        if (!hasPermission()) return false
        val number = phoneNumber.filter { it.isDigit() || it == '+' }
        if (number.isBlank()) return false
        return try {
            val manager = smsManager()
            val parts = manager.divideMessage(message)
            val sentIntent = notificationId?.let { sentIntent(it) }
            if (parts.size > 1) {
                // Le résultat est suivi sur la dernière partie du message
                val intents = ArrayList<PendingIntent?>(parts.size)
                repeat(parts.size - 1) { intents.add(null) }
                intents.add(sentIntent)
                manager.sendMultipartTextMessage(number, null, parts, intents, null)
            } else {
                manager.sendTextMessage(number, null, message, sentIntent, null)
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    private fun sentIntent(notificationId: String): PendingIntent {
        val intent = Intent(context, SmsStatusReceiver::class.java).apply {
            action = Constants.ACTION_SMS_SENT
            putExtra(Constants.EXTRA_NOTIFICATION_ID, notificationId)
        }
        val flags = PendingIntent.FLAG_ONE_SHOT or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
        return PendingIntent.getBroadcast(context, notificationId.hashCode(), intent, flags)
    }
}
