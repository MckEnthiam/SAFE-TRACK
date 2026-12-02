package com.safetrack.app.service

import android.content.Context
import com.safetrack.app.data.datastore.SessionManager
import com.safetrack.app.data.local.dao.AlertDao
import com.safetrack.app.util.AppNotifications
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pilote le service de protection : activation/désactivation par l'utilisateur et
 * remise en route quand l'application revient au premier plan (après un redémarrage
 * du téléphone ou un arrêt du service par le système).
 */
@Singleton
class ProtectionManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sessionManager: SessionManager,
    private val alertDao: AlertDao
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** @return false si la protection n'a pas pu démarrer (permissions GPS/micro manquantes). */
    fun setGuardEnabled(enabled: Boolean): Boolean {
        if (enabled) {
            if (!AlertForegroundService.canRun(context)) return false
            sessionManager.guardEnabled = true
            return AlertForegroundService.startGuard(context).also { if (!it) sessionManager.guardEnabled = false }
        }
        sessionManager.guardEnabled = false
        AlertForegroundService.stopGuard(context)
        return true
    }

    /** Applique un changement de réglage (secousse / chute) à la protection en cours. */
    fun refreshGuard() {
        if (sessionManager.guardEnabled && AlertForegroundService.isRunning) AlertForegroundService.startGuard(context)
    }

    /** À appeler quand l'application devient visible. */
    fun onAppVisible() {
        AppNotifications.cancelResumeNotification(context)
        val userId = sessionManager.getUserId() ?: return
        scope.launch {
            // Nettoyage des fichiers temporaires (exports, écoutes déchiffrées)
            try {
                File(context.cacheDir, "playback").deleteRecursively()
                File(context.cacheDir, "exports").listFiles()
                    ?.filter { System.currentTimeMillis() - it.lastModified() > 60 * 60_000L }
                    ?.forEach { it.delete() }
            } catch (_: Exception) {}

            val active = try { alertDao.getAnyActive() } catch (_: Exception) { null }
            withContext(Dispatchers.Main) {
                when {
                    active != null && active.utilisateurId == userId ->
                        AlertForegroundService.start(context, active.id)
                    sessionManager.guardEnabled && !AlertForegroundService.isGuarding ->
                        AlertForegroundService.startGuard(context)
                }
            }
        }
    }

    fun onLogout() {
        AlertForegroundService.stopGuard(context)
    }
}
