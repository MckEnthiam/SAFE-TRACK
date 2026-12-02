package com.safetrack.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.safetrack.app.data.datastore.SessionManager
import com.safetrack.app.data.local.dao.AlertDao
import com.safetrack.app.util.AppNotifications
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Après un redémarrage du téléphone (ou une mise à jour de l'application), Android interdit de
 * relancer en arrière-plan un service utilisant le micro. On invite donc l'utilisateur à rouvrir
 * SafeTrack : l'alerte en cours ou la protection reprend dès que l'application est visible.
 */
@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {

    @Inject lateinit var sessionManager: SessionManager
    @Inject lateinit var alertDao: AlertDao

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        if (!sessionManager.isLoggedIn()) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val active = alertDao.getAnyActive()
                if (active != null || sessionManager.guardEnabled) {
                    AppNotifications.postResumeNotification(context, alertActive = active != null)
                }
            } catch (_: Exception) {
            } finally {
                pending.finish()
            }
        }
    }
}
