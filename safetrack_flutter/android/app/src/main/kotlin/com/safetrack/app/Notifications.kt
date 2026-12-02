package com.safetrack.app

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/** Notifications natives (aucun service push : tout est local). */
object Notifications {
    const val CHANNEL_ALERT = "safetrack_alert_channel"
    const val CHANNEL_SERVICE = "safetrack_service_channel"
    const val CHANNEL_TRACKER = "safetrack_tracker_channel"

    const val ID_SERVICE = 1001
    const val ID_COUNTDOWN = 1003
    const val ID_RESUME = 1004
    private var trackerId = 2000

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ALERT, "Alertes d'urgence", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Alerte en cours et décompte avant déclenchement"
                enableVibration(true)
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_SERVICE, "Protection en arrière-plan", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Indique que SafeTrack surveille secousses, chutes et objets"
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_TRACKER, "Alertes trackers", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Déplacement suspect d'un objet surveillé"
                enableVibration(true)
            }
        )
    }

    private fun canNotify(context: Context) =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun action(context: Context, requestCode: Int, action: String): PendingIntent = PendingIntent.getBroadcast(
        context, requestCode,
        Intent(context, ActionReceiver::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun service(context: Context, mode: String, title: String, text: String): Notification {
        if (mode == "alert") {
            return NotificationCompat.Builder(context, CHANNEL_ALERT)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setContentIntent(openApp(context))
                .build()
        }
        return NotificationCompat.Builder(context, CHANNEL_SERVICE)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openApp(context))
            .addAction(0, "SOS", action(context, 2, ActionReceiver.ACTION_SOS))
            .build()
    }

    fun showCountdown(context: Context, title: String, text: String) {
        if (!canNotify(context)) return
        val n = NotificationCompat.Builder(context, CHANNEL_ALERT)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openApp(context))
            .addAction(0, "Annuler", action(context, 1, ActionReceiver.ACTION_CANCEL))
            .build()
        try { NotificationManagerCompat.from(context).notify(ID_COUNTDOWN, n) } catch (_: SecurityException) {}
    }

    fun clearCountdown(context: Context) {
        try { NotificationManagerCompat.from(context).cancel(ID_COUNTDOWN) } catch (_: Exception) {}
    }

    fun showTrackerAlert(context: Context, title: String, text: String) {
        if (!canNotify(context)) return
        val n = NotificationCompat.Builder(context, CHANNEL_TRACKER)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openApp(context))
            .build()
        try { NotificationManagerCompat.from(context).notify(trackerId++, n) } catch (_: SecurityException) {}
    }

    /** Invite à rouvrir l'application pour réactiver la protection ou l'alerte. */
    fun showResume(context: Context, alertActive: Boolean) {
        createChannels(context)
        if (!canNotify(context)) return
        val n = NotificationCompat.Builder(context, CHANNEL_ALERT)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (alertActive) "Alerte interrompue" else "Protection SafeTrack en pause")
            .setContentText("Touchez pour rouvrir SafeTrack et la réactiver.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openApp(context))
            .build()
        try { NotificationManagerCompat.from(context).notify(ID_RESUME, n) } catch (_: SecurityException) {}
    }
}
