package com.safetrack.app.data.repository

import android.Manifest
import android.content.Context
import com.safetrack.app.data.datastore.SessionManager
import com.safetrack.app.data.local.AppDatabase
import com.safetrack.app.data.local.entity.AlertEntity
import com.safetrack.app.data.local.toDomain
import com.safetrack.app.data.sms.AlertNotifier
import com.safetrack.app.domain.model.Alert
import com.safetrack.app.domain.model.AlertDetail
import com.safetrack.app.domain.repository.AlertRepository
import com.safetrack.app.data.local.entity.PositionEntity
import com.safetrack.app.service.AlertForegroundService
import com.safetrack.app.service.LocationService
import com.safetrack.app.util.Constants
import com.safetrack.app.util.PermissionHelper
import com.safetrack.app.util.nowIso
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Gestion des alertes entièrement sur le téléphone :
 * création, suivi (via AlertForegroundService), fin et historique.
 */
@Singleton
class AlertRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: AppDatabase,
    private val sessionManager: SessionManager,
    private val notifier: AlertNotifier,
    private val locationService: LocationService
) : AlertRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val alertDao = db.alertDao()

    private fun requireUserId(): String =
        sessionManager.getUserId() ?: throw IllegalStateException("Session expirée, reconnectez-vous")

    override suspend fun startAlert(type: String): Result<Alert> = withContext(Dispatchers.IO) {
        runCatching {
            val userId = requireUserId()
            alertDao.getAnyActive()?.let { existing ->
                if (existing.utilisateurId == userId) {
                    ensureServiceRunning(existing.id)
                    return@runCatching existing.toDomain()
                }
            }
            val alert = AlertEntity(
                id = UUID.randomUUID().toString(),
                utilisateurId = userId,
                type = type,
                modeDeclenchement = if (type == Constants.TYPE_MANUEL) "manuel" else "automatique",
                statut = "active",
                dateDebut = nowIso()
            )
            alertDao.upsert(alert)

            // Le service récupère la position, envoie les SMS et enregistre l'audio.
            val started = withContext(Dispatchers.Main) { AlertForegroundService.start(context, alert.id) }
            if (!started) {
                // Service indisponible (aucune permission GPS/micro, ou démarrage refusé en arrière-plan) :
                // on prévient quand même les contacts par SMS, avec la dernière position connue si possible.
                scope.launch {
                    val loc = try { locationService.getCurrentLocation(8_000L) } catch (_: Exception) { null }
                    if (loc != null) {
                        db.alertDao().upsert(alert.copy(latitude = loc.latitude, longitude = loc.longitude))
                        db.positionDao().insert(
                            PositionEntity(
                                UUID.randomUUID().toString(), alert.id, loc.latitude, loc.longitude,
                                if (loc.hasAccuracy()) loc.accuracy.toDouble() else null, nowIso()
                            )
                        )
                    }
                    notifier.notifyStart(
                        alert, loc?.latitude, loc?.longitude,
                        loc?.takeIf { it.hasAccuracy() }?.accuracy?.toDouble()
                    )
                }
            }
            alert.toDomain()
        }
    }

    private suspend fun ensureServiceRunning(alertId: String) {
        withContext(Dispatchers.Main) { AlertForegroundService.start(context, alertId) }
    }

    override suspend fun endAlert(alertId: String): Result<Alert> = withContext(Dispatchers.IO) {
        runCatching {
            val alert = alertDao.getById(alertId) ?: throw IllegalArgumentException("Alerte introuvable")
            val ended = alert.copy(statut = "terminee", dateFin = nowIso())
            alertDao.upsert(ended)
            withContext(Dispatchers.Main) { AlertForegroundService.stop(context) }

            scope.launch {
                // Laisse au service le temps de finaliser le dernier segment audio
                delay(1500)
                val last = db.positionDao().getForAlert(alertId).lastOrNull()
                val evidenceCount = db.evidenceDao().getForAlert(alertId).size
                notifier.notifyEnd(ended, evidenceCount, last?.latitude ?: ended.latitude, last?.longitude ?: ended.longitude)
            }
            ended.toDomain()
        }
    }

    override suspend fun getAlerts(): Result<List<Alert>> = withContext(Dispatchers.IO) {
        runCatching { alertDao.getForUser(requireUserId()).map { it.toDomain() } }
    }

    override suspend fun getAlertDetail(alertId: String): Result<AlertDetail> = withContext(Dispatchers.IO) {
        runCatching {
            val alert = alertDao.getById(alertId) ?: throw IllegalArgumentException("Alerte introuvable")
            AlertDetail(
                alert = alert.toDomain(),
                positions = db.positionDao().getForAlert(alertId).map { it.toDomain() },
                preuves = db.evidenceDao().getForAlert(alertId).map { it.toDomain() },
                notifications = db.notificationDao().getForAlert(alertId).map { it.toDomain() }
            )
        }
    }

    override fun observeAlertDetail(alertId: String): Flow<AlertDetail?> = combine(
        alertDao.observeById(alertId),
        db.positionDao().observeForAlert(alertId),
        db.evidenceDao().observeForAlert(alertId),
        db.notificationDao().observeForAlert(alertId)
    ) { alert, positions, evidence, notifications ->
        alert?.let {
            AlertDetail(
                alert = it.toDomain(),
                positions = positions.map { p -> p.toDomain() },
                preuves = evidence.map { e -> e.toDomain() },
                notifications = notifications.map { n -> n.toDomain() }
            )
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeActiveAlert(): Flow<Alert?> = sessionManager.userIdFlow.flatMapLatest { id ->
        if (id == null) flowOf(null) else alertDao.observeActive(id).map { it?.toDomain() }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeAlerts(): Flow<List<Alert>> = sessionManager.userIdFlow.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else alertDao.observeForUser(id).map { l -> l.map { it.toDomain() } }
    }

    companion object {
        fun hasLocation(context: Context) =
            PermissionHelper.hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ||
                PermissionHelper.hasPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
    }
}
