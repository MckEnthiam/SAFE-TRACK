package com.safetrack.app.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.safetrack.app.MainActivity
import com.safetrack.app.R

/** Canaux et notifications locales de l'application (aucun service push requis). */
object AppNotifications {

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                Constants.CHANNEL_ID_ALERT,
                context.getString(R.string.notif_channel_alerte),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notif_alerte_desc)
                enableVibration(true)
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(
                Constants.CHANNEL_ID_SERVICE,
                context.getString(R.string.notif_channel_service),
                NotificationManager.IMPORTANCE_LOW
            ).apply { description = context.getString(R.string.notif_service_desc) }
        )
        manager.createNotificationChannel(
            NotificationChannel(
                Constants.CHANNEL_ID_TRACKER,
                "Alertes trackers",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Déplacement suspect d'un objet surveillé"
                enableVibration(true)
            }
        )
    }

    fun openAppIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
        },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    /** Invite à rouvrir l'application pour réactiver la protection (après redémarrage du téléphone). */
    fun postResumeNotification(context: Context, alertActive: Boolean = false) {
        createChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !PermissionHelper.hasPermission(context, Manifest.permission.POST_NOTIFICATIONS)
        ) return
        val notification = NotificationCompat.Builder(context, Constants.CHANNEL_ID_ALERT)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (alertActive) "Alerte interrompue" else "Protection SafeTrack en pause")
            .setContentText("Touchez pour rouvrir SafeTrack et la réactiver.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(context))
            .build()
        try {
            NotificationManagerCompat.from(context).notify(Constants.NOTIFICATION_ID_RESUME, notification)
        } catch (_: SecurityException) {}
    }

    fun cancelResumeNotification(context: Context) {
        try {
            NotificationManagerCompat.from(context).cancel(Constants.NOTIFICATION_ID_RESUME)
        } catch (_: Exception) {}
    }

    fun postTrackerAlert(context: Context, trackerName: String, message: String, lat: Double?, lon: Double?) {
        createChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !PermissionHelper.hasPermission(context, Manifest.permission.POST_NOTIFICATIONS)
        ) return
        val notification = NotificationCompat.Builder(context, Constants.CHANNEL_ID_TRACKER)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Déplacement suspect : $trackerName")
            .setContentText(message)
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    message + if (lat != null && lon != null) "\nDernière position connue : ${mapsLink(lat, lon)}" else ""
                )
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(context))
            .build()
        try {
            NotificationManagerCompat.from(context)
                .notify(Constants.NOTIFICATION_ID_TRACKER_BASE + (trackerName.hashCode() and 0xfff), notification)
        } catch (_: SecurityException) {}
    }
}
