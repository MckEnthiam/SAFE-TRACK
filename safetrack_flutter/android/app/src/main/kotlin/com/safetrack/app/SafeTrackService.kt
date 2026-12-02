package com.safetrack.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * Service de premier plan de SafeTrack. Il garde le processus (et donc le moteur Flutter) actif :
 *  - mode « guard » : protection en arrière-plan (secousse, chute, balises Bluetooth) ;
 *  - mode « alert » : alerte en cours (GPS, SMS, enregistrement audio).
 *
 * Android n'autorise le micro et le GPS en arrière-plan que si le service a été démarré
 * pendant que l'application était visible : la logique (en Dart) le démarre donc au bon moment.
 */
class SafeTrackService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null
    private var inForeground = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            shutdown()
            return START_NOT_STICKY
        }
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        // Redémarrage par le système (intent nul) : on reprend le dernier état connu
        val mode = intent?.getStringExtra(EXTRA_MODE) ?: prefs.getString(EXTRA_MODE, null)
        if (mode == null) {
            shutdown()
            return START_NOT_STICKY
        }
        val title = intent?.getStringExtra(EXTRA_TITLE) ?: prefs.getString(EXTRA_TITLE, "SafeTrack") ?: "SafeTrack"
        val text = intent?.getStringExtra(EXTRA_TEXT) ?: prefs.getString(EXTRA_TEXT, "") ?: ""
        prefs.edit().putString(EXTRA_MODE, mode).putString(EXTRA_TITLE, title).putString(EXTRA_TEXT, text).apply()

        val notification = Notifications.service(this, mode, title, text)
        if (!inForeground) {
            inForeground = try {
                val types = foregroundTypes()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    if (types == 0) throw IllegalStateException("Aucune permission GPS ni micro")
                    startForeground(Notifications.ID_SERVICE, notification, types)
                } else {
                    startForeground(Notifications.ID_SERVICE, notification)
                }
                true
            } catch (e: Exception) {
                // Android 12+ : démarrage refusé en arrière-plan (ex. relance par le système)
                Log.w("SafeTrackService", "startForeground refusé", e)
                Notifications.showResume(this, mode == "alert")
                false
            }
            if (!inForeground) {
                shutdown()
                return START_NOT_STICKY
            }
        } else {
            try {
                NotificationManagerCompat.from(this).notify(Notifications.ID_SERVICE, notification)
            } catch (_: SecurityException) {}
        }
        isRunning = true
        acquireWakeLock()
        return START_STICKY
    }

    private fun granted(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

    private fun foregroundTypes(): Int {
        var types = 0
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (granted(Manifest.permission.ACCESS_FINE_LOCATION) || granted(Manifest.permission.ACCESS_COARSE_LOCATION)) {
                types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && granted(Manifest.permission.RECORD_AUDIO)) {
                types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
        }
        return types
    }

    @SuppressLint("WakelockTimeout")
    private fun acquireWakeLock() {
        try {
            if (wakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SafeTrack:service").apply {
                    setReferenceCounted(false)
                }
            }
            if (wakeLock?.isHeld != true) wakeLock?.acquire()
        } catch (_: Exception) {}
    }

    private fun shutdown() {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().clear().apply()
        try { if (wakeLock?.isHeld == true) wakeLock?.release() } catch (_: Exception) {}
        isRunning = false
        if (inForeground) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            inForeground = false
        }
        stopSelf()
    }

    override fun onDestroy() {
        isRunning = false
        try { if (wakeLock?.isHeld == true) wakeLock?.release() } catch (_: Exception) {}
        super.onDestroy()
    }

    companion object {
        private const val PREFS = "safetrack_service"
        private const val ACTION_STOP = "com.safetrack.app.STOP_SERVICE"
        private const val EXTRA_MODE = "mode"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_TEXT = "text"

        @Volatile
        var isRunning = false
            private set

        fun start(context: Context, mode: String, title: String, text: String): Boolean = try {
            val intent = Intent(context, SafeTrackService::class.java)
                .putExtra(EXTRA_MODE, mode).putExtra(EXTRA_TITLE, title).putExtra(EXTRA_TEXT, text)
            if (isRunning) context.startService(intent) else ContextCompat.startForegroundService(context, intent)
            true
        } catch (e: Exception) {
            Log.w("SafeTrackService", "Démarrage impossible", e)
            false
        }

        fun stop(context: Context) {
            if (!isRunning) return
            try {
                context.startService(Intent(context, SafeTrackService::class.java).setAction(ACTION_STOP))
            } catch (_: Exception) {
                context.stopService(Intent(context, SafeTrackService::class.java))
            }
        }
    }
}
