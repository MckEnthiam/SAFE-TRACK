package com.safetrack.app.data.repository

import com.safetrack.app.data.local.dao.PendingPositionDao
import com.safetrack.app.data.local.entity.PendingPositionEntity
import com.safetrack.app.data.remote.SafeTrackApiService
import com.safetrack.app.data.remote.dto.AlertStartRequest
import com.safetrack.app.data.remote.dto.PositionRequest
import com.safetrack.app.domain.model.*
import com.safetrack.app.domain.repository.AlertRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.*
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AlertRepositoryImpl @Inject constructor(
    private val apiService: SafeTrackApiService,
    private val pendingPositionDao: PendingPositionDao
) : AlertRepository {

    private val _activeAlert = MutableStateFlow<Alert?>(null)

    override suspend fun startAlert(type: String): Result<Alert> {
        return try {
            val response = apiService.startAlert(AlertStartRequest(type))
            if (response.isSuccessful && response.body() != null) {
                val dto = response.body()!!
                val alert = Alert(
                    id = dto.id,
                    type = dto.type,
                    statut = dto.statut,
                    latitude = dto.latitude,
                    longitude = dto.longitude,
                    debuteLe = dto.debuteLe,
                    termineeLe = dto.termineeLe,
                    declenchePar = dto.declenchePar
                )
                _activeAlert.value = alert
                Result.success(alert)
            } else {
                Result.failure(Exception(response.errorBody()?.string() ?: "Erreur déclenchement alerte"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun endAlert(alertId: String): Result<Alert> {
        return try {
            val response = apiService.endAlert(alertId)
            if (response.isSuccessful && response.body() != null) {
                val dto = response.body()!!
                val alert = Alert(
                    id = dto.id,
                    type = dto.type,
                    statut = dto.statut,
                    latitude = dto.latitude,
                    longitude = dto.longitude,
                    debuteLe = dto.debuteLe,
                    termineeLe = dto.termineeLe,
                    declenchePar = dto.declenchePar
                )
                _activeAlert.value = null
                Result.success(alert)
            } else {
                Result.failure(Exception(response.errorBody()?.string() ?: "Erreur fin d'alerte"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getAlerts(): Result<List<Alert>> {
        return try {
            val response = apiService.getAlerts()
            if (response.isSuccessful && response.body() != null) {
                val list = response.body()!!.map { dto ->
                    Alert(
                        id = dto.id,
                        type = dto.type,
                        statut = dto.statut,
                        latitude = dto.latitude,
                        longitude = dto.longitude,
                        debuteLe = dto.debuteLe,
                        termineeLe = dto.termineeLe,
                        declenchePar = dto.declenchePar
                    )
                }
                Result.success(list)
            } else {
                Result.failure(Exception(response.errorBody()?.string() ?: "Erreur liste alertes"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getAlertDetail(alertId: String): Result<AlertDetail> {
        return try {
            val response = apiService.getAlertDetail(alertId)
            if (response.isSuccessful && response.body() != null) {
                val dto = response.body()!!
                val alert = Alert(
                    id = dto.alerte.id,
                    type = dto.alerte.type,
                    statut = dto.alerte.statut,
                    latitude = dto.alerte.latitude,
                    longitude = dto.alerte.longitude,
                    debuteLe = dto.alerte.debuteLe,
                    termineeLe = dto.alerte.termineeLe,
                    declenchePar = dto.alerte.declenchePar
                )
                val positions = dto.positions.map {
                    Position(it.id, it.alerteId, it.latitude, it.longitude, it.precision, it.timestamp)
                }
                val preuves = dto.preuves.map {
                    Evidence(it.id, it.alerteId, it.cheminFichier, it.taille, it.hashIntegrite, it.statut, it.creeLe)
                }
                val notifs = dto.notifications.map {
                    AlertNotification(it.id, it.contactId, it.contactNom, it.statut, it.envoye)
                }
                Result.success(AlertDetail(alert, positions, preuves, notifs))
            } else {
                Result.failure(Exception(response.errorBody()?.string() ?: "Erreur détail alerte"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun sendPosition(
        alertId: String,
        lat: Double,
        lon: Double,
        accuracy: Double?
    ): Result<Unit> {
        val nowIso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date())

        return try {
            val response = apiService.sendPosition(alertId, PositionRequest(lat, lon, accuracy))
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                // Queue locally
                pendingPositionDao.insert(
                    PendingPositionEntity(
                        alertId = alertId,
                        latitude = lat,
                        longitude = lon,
                        accuracy = accuracy,
                        timestamp = nowIso,
                        synced = false
                    )
                )
                Result.success(Unit)
            }
        } catch (e: Exception) {
            // Queue offline
            pendingPositionDao.insert(
                PendingPositionEntity(
                    alertId = alertId,
                    latitude = lat,
                    longitude = lon,
                    accuracy = accuracy,
                    timestamp = nowIso,
                    synced = false
                )
            )
            Result.success(Unit)
        }
    }

    override fun observeActiveAlert(): Flow<Alert?> = _activeAlert.asStateFlow()
}
