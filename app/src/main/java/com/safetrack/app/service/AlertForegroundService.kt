package com.safetrack.app.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.safetrack.app.R
import com.safetrack.app.data.ble.BleTrackerMonitor
import com.safetrack.app.data.datastore.SessionManager
import com.safetrack.app.data.local.AppDatabase
import com.safetrack.app.data.local.entity.AlertEntity
import com.safetrack.app.data.local.entity.EvidenceEntity
import com.safetrack.app.data.local.entity.PositionEntity
import com.safetrack.app.data.sms.AlertNotifier
import com.safetrack.app.receiver.TriggerActionReceiver
import com.safetrack.app.security.EvidenceCrypto
import com.safetrack.app.util.AppNotifications
import com.safetrack.app.util.Constants
import com.safetrack.app.util.HaversineUtil
import com.safetrack.app.util.PermissionHelper
import com.safetrack.app.util.nowIso
import com.safetrack.app.util.toIso
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.*
import java.io.File
import java.util.UUID
import javax.inject.Inject

/**
 * Service de premier plan de SafeTrack. Tout se passe sur le téléphone, sans serveur.
 *
 * Mode « protection » (facultatif, activé par l'utilisateur) :
 *  - détection de secousse et de chute même écran éteint ;
 *  - surveillance des trackers Bluetooth.
 *
 * Mode « alerte » :
 *  1. récupération GPS continue et enregistrement des positions (historique) ;
 *  2. SMS immédiat aux contacts de confiance avec le lien de localisation,
 *     puis SMS de mise à jour réguliers tant que l'alerte est active ;
 *  3. enregistrement audio automatique par segments de 30 s, chiffrés (AES-256-GCM)
 *     et horodatés avec leur empreinte SHA-256.
 *
 * Android n'autorise l'accès au micro et au GPS en arrière-plan que si le service a été
 * démarré pendant que l'application était visible : c'est pourquoi le mode protection
 * garde ce même service actif, prêt à passer en mode alerte sans nouveau démarrage.
 */
@AndroidEntryPoint
class AlertForegroundService : Service() {

    @Inject lateinit var locationService: LocationService
    @Inject lateinit var audioRecorderService: AudioRecorderService
    @Inject lateinit var db: AppDatabase
    @Inject lateinit var notifier: AlertNotifier
    @Inject lateinit var evidenceCrypto: EvidenceCrypto
    @Inject lateinit var sessionManager: SessionManager
    @Inject lateinit var emergencyTrigger: EmergencyTrigger
    @Inject lateinit var bleMonitor: BleTrackerMonitor

    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var alertId: String = ""
    private var audioJob: Job? = null
    private var locationJob: Job? = null
    private var startSmsJob: Job? = null
    private var bleJob: Job? = null
    private var motionMonitor: MotionMonitor? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var inForeground = false

    @Volatile private var startSmsSent = false
    @Volatile private var lastSmsTime = 0L
    @Volatile private var lastSmsLocation: Location? = null
    @Volatile private var contactsNotified = 0

    override fun onCreate() {
        super.onCreate()
        AppNotifications.createChannels(this)
        motionMonitor = MotionMonitor(
            this,
            onShake = { emergencyTrigger.request(Constants.TYPE_SECOUSSE) },
            onFall = { emergencyTrigger.request(Constants.TYPE_CHUTE) }
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            Constants.ALERT_ACTION_END -> {
                endAlertMode()
                return START_STICKY
            }
            ACTION_GUARD_STOP -> {
                leaveGuard()
                if (alertId.isEmpty()) shutdown()
                return START_NOT_STICKY
            }
        }

        val requestedId = intent?.getStringExtra(EXTRA_ALERT_ID)
        // Choix de la notification initiale : discrète pour la protection, urgente pour une alerte
        if (requestedId == null && alertId.isEmpty() && sessionManager.guardEnabled) isGuarding = true

        // startForeground doit être appelé immédiatement après startForegroundService
        if (!ensureForeground()) {
            notifyInterrupted()
            shutdown()
            return START_NOT_STICKY
        }
        isRunning = true

        serviceScope.launch {
            // Redémarrage par le système (intent nul) : on reprend l'alerte active enregistrée
            val alert = requestedId?.let { db.alertDao().getById(it) } ?: db.alertDao().getAnyActive()
            withContext(Dispatchers.Main) {
                when {
                    alert != null && alert.statut == "active" -> enterAlert(alert)
                    alertId.isNotEmpty() -> Unit // une alerte tourne déjà
                    sessionManager.guardEnabled && sessionManager.isLoggedIn() -> enterGuard()
                    else -> shutdown()
                }
            }
        }
        return START_STICKY
    }

    // ---------------------------------------------------------------- Premier plan

    private fun hasLocation() =
        PermissionHelper.hasPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ||
            PermissionHelper.hasPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)

    private fun hasMic() = PermissionHelper.hasPermission(this, Manifest.permission.RECORD_AUDIO)

    private fun foregroundTypes(): Int {
        var types = 0
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (hasLocation()) types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && hasMic()) {
                types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
        }
        return types
    }

    private fun callStartForeground(): Boolean = try {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val types = foregroundTypes()
            if (types == 0) {
                false
            } else {
                startForeground(Constants.NOTIFICATION_ID_ALERT, notification, types)
                true
            }
        } else {
            startForeground(Constants.NOTIFICATION_ID_ALERT, notification)
            true
        }
    } catch (e: Exception) {
        // Android 12+ : démarrage en arrière-plan refusé (ex. redémarrage par le système)
        Log.w(TAG, "startForeground refusé", e)
        false
    }

    private fun isAppVisible(): Boolean = try {
        val info = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(info)
        info.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    } catch (_: Exception) {
        false
    }

    private fun ensureForeground(): Boolean {
        if (inForeground) return true
        inForeground = callStartForeground()
        return inForeground
    }

    @SuppressLint("WakelockTimeout")
    private fun acquireWakeLock() {
        try {
            if (wakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SafeTrack:protection").apply {
                    setReferenceCounted(false)
                }
            }
            if (wakeLock?.isHeld != true) wakeLock?.acquire()
        } catch (_: Exception) {}
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Exception) {}
    }

    // ---------------------------------------------------------------- Mode protection

    private fun enterGuard() {
        isGuarding = true
        acquireWakeLock()
        motionMonitor?.start(sessionManager.shakeDetectionEnabled, sessionManager.fallDetectionEnabled)
        if (bleJob?.isActive != true) {
            bleJob = serviceScope.launch { bleMonitor.run() }
        }
        updateNotification()
    }

    private fun leaveGuard() {
        isGuarding = false
        motionMonitor?.stop()
        bleJob?.cancel()
        bleJob = null
        if (alertId.isEmpty()) releaseWakeLock()
    }

    // ---------------------------------------------------------------- Mode alerte

    private fun enterAlert(alert: AlertEntity) {
        if (alert.id == alertId && (locationJob?.isActive == true || audioJob?.isActive == true)) return
        alertId = alert.id
        // Si l'application est visible, on (re)déclare tous les types accordés (micro + GPS).
        // En arrière-plan on ne rappelle surtout pas startForeground : Android réévaluerait
        // l'accès micro/GPS du service et pourrait le retirer.
        if (isAppVisible()) callStartForeground()
        acquireWakeLock()
        motionMonitor?.stop()
        contactsNotified = 0
        lastSmsTime = 0L
        lastSmsLocation = null
        serviceScope.launch {
            startSmsSent = db.notificationDao().getForAlert(alert.id).any { it.type == "debut" }
            withContext(Dispatchers.Main) {
                if (alertId != alert.id) return@withContext
                startTracking(alert)
                startAudioLoop(alert.id)
                updateNotification()
            }
        }
    }

    private fun startTracking(alert: AlertEntity) {
        locationJob?.cancel()
        startSmsJob?.cancel()

        if (!hasLocation()) {
            // Pas de GPS : alerte envoyée sans position
            sendStartSmsOnce(alert, null)
            return
        }

        // Si aucune position n'arrive rapidement (intérieur, GPS lent), on prévient quand même les contacts.
        startSmsJob = serviceScope.launch {
            delay(Constants.FIRST_FIX_TIMEOUT_MS)
            sendStartSmsOnce(alert, null)
        }

        locationJob = serviceScope.launch {
            locationService.getLocationFlow().collect { location ->
                if (alertId != alert.id) return@collect
                onNewLocation(alert, location)
            }
        }
    }

    private suspend fun onNewLocation(alert: AlertEntity, location: Location) {
        val accuracy = if (location.hasAccuracy()) location.accuracy.toDouble() else null
        val ts = if (location.time > 0) location.time.toIso() else nowIso()
        db.positionDao().insert(
            PositionEntity(UUID.randomUUID().toString(), alert.id, location.latitude, location.longitude, accuracy, ts)
        )

        val current = db.alertDao().getById(alert.id) ?: return
        if (current.statut != "active") return
        if (current.latitude == null) {
            db.alertDao().upsert(current.copy(latitude = location.latitude, longitude = location.longitude))
        }

        if (!startSmsSent) {
            startSmsJob?.cancel()
            sendStartSmsOnce(current, location)
            return
        }

        // Mises à jour régulières de la position par SMS
        val now = System.currentTimeMillis()
        val minInterval = sessionManager.smsUpdateIntervalMinutes * 60_000L
        if (now - lastSmsTime < minInterval) return
        val last = lastSmsLocation
        val moved = last == null || HaversineUtil.distanceMeters(
            last.latitude, last.longitude, location.latitude, location.longitude
        ) >= Constants.SMS_MIN_MOVE_METERS
        val forced = now - lastSmsTime >= Constants.SMS_FORCE_UPDATE_MINUTES * 60_000L
        if (moved || forced) {
            lastSmsTime = now
            lastSmsLocation = location
            notifier.notifyPosition(current, location.latitude, location.longitude, accuracy)
        }
    }

    @Synchronized
    private fun markStartSent(): Boolean {
        if (startSmsSent) return false
        startSmsSent = true
        return true
    }

    private fun sendStartSmsOnce(alert: AlertEntity, location: Location?) {
        if (!markStartSent()) return
        lastSmsTime = System.currentTimeMillis()
        lastSmsLocation = location
        serviceScope.launch {
            val accuracy = location?.takeIf { it.hasAccuracy() }?.accuracy?.toDouble()
            contactsNotified = notifier.notifyStart(alert, location?.latitude, location?.longitude, accuracy)
            updateNotification()
        }
    }

    private fun hasFreeSpace(): Boolean = try {
        filesDir.usableSpace > Constants.MIN_FREE_SPACE_BYTES
    } catch (_: Exception) {
        true
    }

    private fun startAudioLoop(currentAlertId: String) {
        audioJob?.cancel()
        if (!hasMic()) return
        audioJob = serviceScope.launch {
            while (isActive) {
                // Stockage presque plein : on suspend l'enregistrement plutôt que de planter
                val started = if (hasFreeSpace()) audioRecorderService.startSegment(currentAlertId) else null
                if (started == null) {
                    delay(5000)
                    continue
                }
                delay(Constants.AUDIO_SEGMENT_DURATION_MS)
                withContext(NonCancellable) {
                    audioRecorderService.stopSegment()?.let { secureSegment(currentAlertId, it) }
                }
            }
        }
    }

    /** Chiffre le segment audio et l'enregistre comme preuve. */
    private suspend fun secureSegment(forAlertId: String, file: File) {
        try {
            val result = evidenceCrypto.encryptAndReplace(file)
            db.evidenceDao().insert(
                EvidenceEntity(
                    id = UUID.randomUUID().toString(),
                    alerteId = forAlertId,
                    type = "audio",
                    cheminFichier = result.encryptedFile.absolutePath,
                    taille = result.originalSize,
                    hashIntegrite = result.sha256,
                    estChiffree = true,
                    algorithme = EvidenceCrypto.ALGORITHM,
                    longueurCle = EvidenceCrypto.KEY_LENGTH,
                    vecteurInit = result.ivBase64,
                    creeLe = nowIso()
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "Sécurisation du segment audio impossible", e)
        }
    }

    private fun endAlertMode() {
        locationJob?.cancel()
        startSmsJob?.cancel()
        audioJob?.cancel()
        val endingAlertId = alertId
        alertId = ""
        // Finalise le segment audio en cours avant de quitter le mode alerte
        CoroutineScope(Dispatchers.IO).launch {
            withContext(NonCancellable) {
                audioRecorderService.stopSegment()?.let { f ->
                    if (endingAlertId.isNotEmpty()) secureSegment(endingAlertId, f) else f.delete()
                }
            }
            withContext(Dispatchers.Main) {
                if (alertId.isNotEmpty()) return@withContext // une nouvelle alerte a démarré entre-temps
                if (sessionManager.guardEnabled && sessionManager.isLoggedIn() && inForeground) {
                    enterGuard()
                } else {
                    shutdown()
                }
            }
        }
    }

    private fun shutdown() {
        locationJob?.cancel()
        startSmsJob?.cancel()
        audioJob?.cancel()
        bleJob?.cancel()
        bleJob = null
        motionMonitor?.stop()
        releaseWakeLock()
        isRunning = false
        isGuarding = false
        if (inForeground) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            inForeground = false
        }
        stopSelf()
    }

    override fun onDestroy() {
        isRunning = false
        isGuarding = false
        motionMonitor?.stop()
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    // ---------------------------------------------------------------- Notifications

    private fun buildNotification(): Notification {
        if (alertId.isNotEmpty() || !isGuarding) {
            val text = if (contactsNotified > 0) {
                "$contactsNotified contact(s) prévenu(s) par SMS • position et audio enregistrés"
            } else {
                getString(R.string.notif_alerte_desc)
            }
            return NotificationCompat.Builder(this, Constants.CHANNEL_ID_ALERT)
                .setContentTitle(getString(R.string.notif_alerte_titre))
                .setContentText(text)
                .setSmallIcon(R.drawable.ic_notification)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setContentIntent(AppNotifications.openAppIntent(this))
                .build()
        }

        val watched = buildList {
            if (sessionManager.shakeDetectionEnabled) add("secousse")
            if (sessionManager.fallDetectionEnabled) add("chute")
            add("objets Bluetooth")
        }.joinToString(", ")
        val sosIntent = PendingIntent.getBroadcast(
            this,
            2,
            Intent(this, TriggerActionReceiver::class.java).setAction(Constants.ACTION_SOS_FROM_NOTIFICATION),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, Constants.CHANNEL_ID_SERVICE)
            .setContentTitle(getString(R.string.notif_service_titre))
            .setContentText("Surveillance : $watched")
            .setSmallIcon(R.drawable.ic_notification)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(AppNotifications.openAppIntent(this))
            .addAction(0, "SOS", sosIntent)
            .build()
    }

    private fun updateNotification() {
        if (!inForeground) return
        try {
            NotificationManagerCompat.from(this).notify(Constants.NOTIFICATION_ID_ALERT, buildNotification())
        } catch (_: SecurityException) {}
    }

    /** Le système a relancé le service en arrière-plan sans pouvoir lui rendre micro/GPS. */
    private fun notifyInterrupted() {
        AppNotifications.postResumeNotification(this)
    }

    companion object {
        private const val TAG = "SafeTrackService"
        private const val EXTRA_ALERT_ID = "EXTRA_ALERT_ID"
        private const val ACTION_GUARD_START = "com.safetrack.app.ACTION_GUARD_START"
        private const val ACTION_GUARD_STOP = "com.safetrack.app.ACTION_GUARD_STOP"

        @Volatile
        var isRunning: Boolean = false
            private set

        @Volatile
        var isGuarding: Boolean = false
            private set

        /** Le service a besoin d'au moins la localisation ou le micro pour tourner au premier plan. */
        fun canRun(context: Context): Boolean =
            PermissionHelper.hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ||
                PermissionHelper.hasPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ||
                PermissionHelper.hasPermission(context, Manifest.permission.RECORD_AUDIO)

        private fun dispatch(context: Context, intent: Intent): Boolean = try {
            if (isRunning) {
                // Service déjà au premier plan : simple commande, autorisée même en arrière-plan
                context.startService(intent)
            } else {
                ContextCompat.startForegroundService(context, intent)
            }
            true
        } catch (e: Exception) {
            Log.w(TAG, "Démarrage du service impossible", e)
            false
        }

        /** Passe en mode alerte. Retourne false si le service n'a pas pu être lancé. */
        fun start(context: Context, alertId: String): Boolean {
            if (!canRun(context)) return false
            return dispatch(
                context,
                Intent(context, AlertForegroundService::class.java).putExtra(EXTRA_ALERT_ID, alertId)
            )
        }

        /** Active la protection en arrière-plan. À appeler quand l'application est visible. */
        fun startGuard(context: Context): Boolean {
            if (!canRun(context)) return false
            return dispatch(
                context,
                Intent(context, AlertForegroundService::class.java).setAction(ACTION_GUARD_START)
            )
        }

        fun stopGuard(context: Context) {
            if (!isRunning) return
            try {
                context.startService(Intent(context, AlertForegroundService::class.java).setAction(ACTION_GUARD_STOP))
            } catch (_: Exception) {}
        }

        /** Met fin au mode alerte (le service reste actif si la protection est activée). */
        fun stop(context: Context) {
            if (!isRunning) return
            try {
                context.startService(
                    Intent(context, AlertForegroundService::class.java).setAction(Constants.ALERT_ACTION_END)
                )
            } catch (e: Exception) {
                context.stopService(Intent(context, AlertForegroundService::class.java))
            }
        }
    }
}
