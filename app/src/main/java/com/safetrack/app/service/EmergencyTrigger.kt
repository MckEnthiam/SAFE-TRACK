package com.safetrack.app.service

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.safetrack.app.R
import com.safetrack.app.data.datastore.SessionManager
import com.safetrack.app.domain.repository.AlertRepository
import com.safetrack.app.receiver.TriggerActionReceiver
import com.safetrack.app.util.AppNotifications
import com.safetrack.app.util.Constants
import com.safetrack.app.util.PermissionHelper
import com.safetrack.app.util.SoundEffects
import com.safetrack.app.util.alertTypeLabel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Point d'entrée unique du déclenchement d'une alerte (bouton SOS, secousse, chute, notification).
 * Un décompte annulable précède toujours l'envoi afin d'éviter les fausses alertes ;
 * il fonctionne aussi écran éteint : vibration + notification avec bouton « Annuler ».
 */
@Singleton
class EmergencyTrigger @Inject constructor(
    @ApplicationContext private val context: Context,
    private val alertRepository: AlertRepository,
    private val sessionManager: SessionManager,
    private val sounds: SoundEffects
) {
    data class Pending(val type: String, val secondsRemaining: Int)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null

    private val _pending = MutableStateFlow<Pending?>(null)
    val pending: StateFlow<Pending?> = _pending.asStateFlow()

    private val _isStarting = MutableStateFlow(false)
    val isStarting: StateFlow<Boolean> = _isStarting.asStateFlow()

    /** Identifiant de l'alerte qui vient de démarrer. */
    private val _started = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val started: SharedFlow<String> = _started.asSharedFlow()

    private val _errors = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val errors: SharedFlow<String> = _errors.asSharedFlow()

    /** Lance le décompte. Ignoré si un décompte ou une alerte est déjà en cours. */
    fun request(type: String) {
        if (!sessionManager.isLoggedIn() || job?.isActive == true) return
        job = scope.launch {
            if (alertRepository.observeActiveAlert().firstOrNull() != null) return@launch
            val total = if (type == Constants.TYPE_MANUEL) Constants.SOS_COUNTDOWN_SECONDS else Constants.AUTO_COUNTDOWN_SECONDS
            try {
                for (remaining in total downTo 1) {
                    _pending.value = Pending(type, remaining)
                    vibrate(if (remaining <= 3) 250 else 120)
                    sounds.countdownTick(remaining)
                    showCountdownNotification(type, remaining)
                    delay(1000L)
                }
                _pending.value = null
                clearCountdownNotification()
                _isStarting.value = true
                alertRepository.startAlert(type)
                    .onSuccess {
                        sounds.alertStarted()
                        _started.tryEmit(it.id)
                    }
                    .onFailure {
                        sounds.cancelled()
                        _errors.tryEmit(it.message ?: "Erreur de déclenchement")
                    }
            } finally {
                _pending.value = null
                _isStarting.value = false
                clearCountdownNotification()
            }
        }
    }

    fun cancel() {
        if (_pending.value != null) sounds.cancelled()
        job?.cancel()
        job = null
        _pending.value = null
        clearCountdownNotification()
    }

    private fun vibrate(durationMs: Long) {
        try {
            val vibrator = context.getSystemService(Vibrator::class.java) ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        } catch (_: Exception) {}
    }

    private fun canNotify(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            PermissionHelper.hasPermission(context, Manifest.permission.POST_NOTIFICATIONS)

    private fun showCountdownNotification(type: String, remaining: Int) {
        if (!canNotify()) return
        val cancelIntent = PendingIntent.getBroadcast(
            context,
            1,
            Intent(context, TriggerActionReceiver::class.java).setAction(Constants.ACTION_CANCEL_COUNTDOWN),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(context, Constants.CHANNEL_ID_ALERT)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Alerte dans $remaining s (${alertTypeLabel(type)})")
            .setContentText("Touchez « Annuler » s'il s'agit d'une fausse alerte.")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(AppNotifications.openAppIntent(context))
            .addAction(0, "Annuler", cancelIntent)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(Constants.NOTIFICATION_ID_COUNTDOWN, notification)
        } catch (_: SecurityException) {}
    }

    private fun clearCountdownNotification() {
        try {
            NotificationManagerCompat.from(context).cancel(Constants.NOTIFICATION_ID_COUNTDOWN)
        } catch (_: Exception) {}
    }
}
