package com.safetrack.app.receiver

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.safetrack.app.data.local.dao.NotificationDao
import com.safetrack.app.util.Constants
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Reçoit le résultat réel de l'envoi d'un SMS (accepté ou refusé par le réseau)
 * et met à jour la notification correspondante dans l'historique.
 */
@AndroidEntryPoint
class SmsStatusReceiver : BroadcastReceiver() {

    @Inject lateinit var notificationDao: NotificationDao

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Constants.ACTION_SMS_SENT) return
        val id = intent.getStringExtra(Constants.EXTRA_NOTIFICATION_ID) ?: return
        val statut = if (resultCode == Activity.RESULT_OK) "envoyee" else "echouee"
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                notificationDao.updateStatus(id, statut)
            } catch (_: Exception) {
            } finally {
                pending.finish()
            }
        }
    }
}
