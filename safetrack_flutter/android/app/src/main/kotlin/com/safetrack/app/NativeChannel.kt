package com.safetrack.app

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.content.ContextCompat
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

/**
 * Canal `safetrack/native` entre Dart et Android : SMS, service de premier plan,
 * notifications avec actions, vibration, sons, réglages.
 *
 * Les événements qui arrivent avant que Dart soit prêt (SMS envoyé, bouton de notification touché
 * pendant le démarrage) sont mis en attente puis transmis à l'appel `ready`.
 */
object NativeChannel {
    private const val TAG = "SafeTrackNative"
    private var channel: MethodChannel? = null
    private lateinit var appContext: Context
    private val main = Handler(Looper.getMainLooper())

    @Volatile private var dartReady = false
    private val pendingActions = mutableListOf<String>()
    private val pendingSms = mutableListOf<Map<String, Any>>()
    private var toneGenerator: ToneGenerator? = null

    fun attach(context: Context, engine: FlutterEngine) {
        appContext = context.applicationContext
        val ch = MethodChannel(engine.dartExecutor.binaryMessenger, "safetrack/native")
        ch.setMethodCallHandler { call, result ->
            try {
                when (call.method) {
                    "ready" -> {
                        synchronized(this) {
                            dartReady = true
                            result.success(mapOf("actions" to pendingActions.toList(), "sms" to pendingSms.toList()))
                            pendingActions.clear()
                            pendingSms.clear()
                        }
                    }
                    "sendSms" -> result.success(
                        sendSms(call.argument<String>("number") ?: "", call.argument<String>("message") ?: "", call.argument<String>("id"))
                    )
                    "smsUnavailableReason" -> result.success(smsUnavailableReason())
                    "startService", "updateService" -> result.success(
                        SafeTrackService.start(
                            appContext,
                            call.argument<String>("mode") ?: "guard",
                            call.argument<String>("title") ?: "SafeTrack",
                            call.argument<String>("text") ?: ""
                        )
                    )
                    "stopService" -> { SafeTrackService.stop(appContext); result.success(null) }
                    "isServiceRunning" -> result.success(SafeTrackService.isRunning)
                    "showCountdown" -> {
                        Notifications.showCountdown(appContext, call.argument<String>("title") ?: "", call.argument<String>("text") ?: "")
                        result.success(null)
                    }
                    "clearCountdown" -> { Notifications.clearCountdown(appContext); result.success(null) }
                    "showTrackerAlert" -> {
                        Notifications.showTrackerAlert(appContext, call.argument<String>("title") ?: "", call.argument<String>("text") ?: "")
                        result.success(null)
                    }
                    "vibrate" -> { vibrate((call.argument<Int>("ms") ?: 100).toLong()); result.success(null) }
                    "playTone" -> { playTone(call.argument<String>("tone") ?: ""); result.success(null) }
                    "openBatterySettings" -> { openBatterySettings(); result.success(null) }
                    "appVersion" -> result.success(appVersion())
                    "freeBytes" -> result.success(
                        try { android.os.StatFs(appContext.filesDir.absolutePath).availableBytes } catch (_: Exception) { null }
                    )
                    "setFlags" -> {
                        // Lu par BootReceiver après un redémarrage du téléphone
                        appContext.getSharedPreferences("safetrack_flags", Context.MODE_PRIVATE).edit()
                            .putBoolean("guard_enabled", call.argument<Boolean>("guard") ?: false)
                            .putBoolean("alert_active", call.argument<Boolean>("alert") ?: false)
                            .apply()
                        result.success(null)
                    }
                    "composeSms" -> result.success("unavailable")
                    else -> result.notImplemented()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Erreur ${call.method}", e)
                result.error("native_error", e.message, null)
            }
        }
        channel = ch
    }

    // ------------------------------------------------------------------ Événements vers Dart

    fun dispatchAction(action: String) {
        main.post {
            synchronized(this) {
                if (dartReady && channel != null) channel?.invokeMethod("notificationAction", action)
                else pendingActions.add(action)
            }
        }
    }

    fun dispatchSmsStatus(id: String, ok: Boolean) {
        main.post {
            synchronized(this) {
                val payload = mapOf("id" to id, "ok" to ok)
                if (dartReady && channel != null) channel?.invokeMethod("smsStatus", payload)
                else pendingSms.add(payload)
            }
        }
    }

    // ------------------------------------------------------------------ SMS

    private fun hasSmsPermission() =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED

    private fun smsUnavailableReason(): String? {
        if (!appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) {
            return "Cet appareil ne peut pas envoyer de SMS."
        }
        if (!hasSmsPermission()) return "L'autorisation d'envoyer des SMS n'est pas accordée."
        val airplane = Settings.Global.getInt(appContext.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
        if (airplane) return "Le mode avion est activé : les SMS d'alerte ne partiront pas."
        val tm = appContext.getSystemService(TelephonyManager::class.java)
        if (tm != null && tm.simState == TelephonyManager.SIM_STATE_ABSENT) {
            return "Aucune carte SIM : les SMS d'alerte ne partiront pas."
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun smsManager(): SmsManager {
        // Double SIM : on utilise explicitement la SIM définie par défaut pour les SMS
        val subId = try { SubscriptionManager.getDefaultSmsSubscriptionId() } catch (_: Exception) { -1 }
        val base = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            appContext.getSystemService(SmsManager::class.java) ?: SmsManager.getDefault()
        } else SmsManager.getDefault()
        if (subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) base.createForSubscriptionId(subId)
            else SmsManager.getSmsManagerForSubscriptionId(subId)
        }
        return base
    }

    private fun sendSms(phone: String, message: String, trackingId: String?): Boolean {
        if (!hasSmsPermission()) return false
        val number = phone.filter { it.isDigit() || it == '+' }
        if (number.isBlank() || message.isBlank()) return false
        return try {
            val manager = smsManager()
            val parts = manager.divideMessage(message)
            val sent = trackingId?.let { sentIntent(it) }
            if (parts.size > 1) {
                // Le résultat est suivi sur la dernière partie du message
                val intents = ArrayList<PendingIntent?>(parts.size)
                repeat(parts.size - 1) { intents.add(null) }
                intents.add(sent)
                manager.sendMultipartTextMessage(number, null, parts, intents, null)
            } else {
                manager.sendTextMessage(number, null, message, sent, null)
            }
            true
        } catch (e: Exception) {
            Log.w(TAG, "Envoi SMS impossible", e)
            false
        }
    }

    private fun sentIntent(id: String): PendingIntent {
        val intent = Intent(appContext, SmsSentReceiver::class.java).apply {
            action = SmsSentReceiver.ACTION
            putExtra(SmsSentReceiver.EXTRA_ID, id)
        }
        val flags = PendingIntent.FLAG_ONE_SHOT or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
        return PendingIntent.getBroadcast(appContext, id.hashCode(), intent, flags)
    }

    // ------------------------------------------------------------------ Divers

    @Suppress("DEPRECATION")
    private fun vibrate(ms: Long) {
        try {
            val vibrator = appContext.getSystemService(Vibrator::class.java) ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                vibrator.vibrate(ms)
            }
        } catch (_: Exception) {}
    }

    /** Sons courts sur le canal « notifications » : muets si le téléphone est en mode silencieux. */
    @Synchronized
    private fun playTone(tone: String) {
        val (type, duration) = when (tone) {
            "tick" -> ToneGenerator.TONE_PROP_BEEP to 90
            "tick_final" -> ToneGenerator.TONE_PROP_BEEP2 to 220
            "alert" -> ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK to 900
            "cancel" -> ToneGenerator.TONE_PROP_NACK to 200
            "confirm" -> ToneGenerator.TONE_SUP_CONFIRM to 350
            else -> return
        }
        try {
            val g = toneGenerator ?: ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85).also { toneGenerator = it }
            g.startTone(type, duration)
        } catch (_: Exception) {
            try { toneGenerator?.release() } catch (_: Exception) {}
            toneGenerator = null
        }
    }

    private fun openBatterySettings() {
        try {
            appContext.startActivity(
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: Exception) {
            try {
                appContext.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", appContext.packageName, null))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (_: Exception) {}
        }
    }

    @Suppress("DEPRECATION")
    private fun appVersion(): String = try {
        val info = appContext.packageManager.getPackageInfo(appContext.packageName, 0)
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()
        "${info.versionName} ($code)"
    } catch (_: Exception) { "" }
}
