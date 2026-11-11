package com.safetrack.app.service

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.safetrack.app.MainActivity
import com.safetrack.app.R
import com.safetrack.app.data.local.dao.PendingEvidenceDao
import com.safetrack.app.data.local.entity.PendingEvidenceEntity
import com.safetrack.app.domain.repository.AlertRepository
import com.safetrack.app.util.Constants
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest
import java.util.UUID
import javax.inject.Inject

@AndroidEntryPoint
class AlertForegroundService : Service() {

    @Inject
    lateinit var locationService: LocationService

    @Inject
    lateinit var audioRecorderService: AudioRecorderService

    @Inject
    lateinit var alertRepository: AlertRepository

    @Inject
    lateinit var pendingEvidenceDao: PendingEvidenceDao

    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var alertId: String = ""
    private var audioJob: Job? = null
    private var locationJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action

        if (action == Constants.ALERT_ACTION_END) {
            stopAlertService()
            return START_NOT_STICKY
        }

        alertId = intent?.getStringExtra("EXTRA_ALERT_ID") ?: ""

        val notification = createNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                Constants.NOTIFICATION_ID_ALERT,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(Constants.NOTIFICATION_ID_ALERT, notification)
        }

        startTracking()
        startAudioLoop()

        return START_STICKY
    }

    private fun startTracking() {
        locationJob?.cancel()
        locationJob = serviceScope.launch {
            locationService.getLocationFlow().collectLatest { location ->
                if (alertId.isNotEmpty()) {
                    alertRepository.sendPosition(
                        alertId = alertId,
                        lat = location.latitude,
                        lon = location.longitude,
                        accuracy = location.accuracy.toDouble()
                    )
                }
            }
        }
    }

    private fun startAudioLoop() {
        audioJob?.cancel()
        audioJob = serviceScope.launch {
            while (isActive) {
                if (alertId.isNotEmpty()) {
                    val file = audioRecorderService.startSegment(alertId)
                    delay(Constants.AUDIO_SEGMENT_DURATION_MS)
                    val finishedFile = audioRecorderService.stopSegment() ?: file
                    if (finishedFile != null && finishedFile.exists()) {
                        pendingEvidenceDao.insert(
                            PendingEvidenceEntity(
                                id = UUID.randomUUID().toString(),
                                alertId = alertId,
                                filePath = finishedFile.absolutePath,
                                synced = false
                            )
                        )
                    }
                } else {
                    delay(5000)
                }
            }
        }
    }

    private fun stopAlertService() {
        locationJob?.cancel()
        audioJob?.cancel()
        audioRecorderService.stopRecording()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
        audioRecorderService.stopRecording()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotification(): Notification {
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, Constants.CHANNEL_ID_ALERT)
            .setContentTitle(getString(R.string.notif_alerte_titre))
            .setContentText(getString(R.string.notif_alerte_desc))
            .setSmallIcon(R.drawable.ic_notification)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val alertChannel = NotificationChannel(
                Constants.CHANNEL_ID_ALERT,
                getString(R.string.notif_channel_alerte),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = getString(R.string.notif_alerte_desc)
                enableVibration(true)
            }

            val serviceChannel = NotificationChannel(
                Constants.CHANNEL_ID_SERVICE,
                getString(R.string.notif_channel_service),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notif_service_desc)
            }

            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(alertChannel)
            manager.createNotificationChannel(serviceChannel)
        }
    }

    companion object {
        fun start(context: Context, alertId: String) {
            val intent = Intent(context, AlertForegroundService::class.java).apply {
                putExtra("EXTRA_ALERT_ID", alertId)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, AlertForegroundService::class.java).apply {
                action = Constants.ALERT_ACTION_END
            }
            context.startService(intent)
        }
    }
}
