package com.safetrack.app.data.repository

import com.safetrack.app.data.remote.SafeTrackApiService
import com.safetrack.app.data.remote.dto.ArmTrackerRequest
import com.safetrack.app.data.remote.dto.PositionRequest
import com.safetrack.app.data.remote.dto.TrackerRequest
import com.safetrack.app.domain.model.Position
import com.safetrack.app.domain.model.Tracker
import com.safetrack.app.domain.repository.TrackerRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TrackerRepositoryImpl @Inject constructor(
    private val apiService: SafeTrackApiService
) : TrackerRepository {

    private val _trackers = MutableStateFlow<List<Tracker>>(emptyList())

    override suspend fun getTrackers(): Result<List<Tracker>> {
        return try {
            val response = apiService.getTrackers()
            if (response.isSuccessful && response.body() != null) {
                val list = response.body()!!.map { dto ->
                    Tracker(
                        id = dto.id,
                        nom = dto.nom,
                        type = dto.type,
                        statut = dto.statut,
                        arme = dto.arme,
                        ancreLatitude = dto.ancreLatitude,
                        ancreLongitude = dto.ancreLongitude,
                        rayon = dto.rayon,
                        dernierePosition = dto.dernierePosition?.let {
                            Position(it.id, it.alerteId, it.latitude, it.longitude, it.precision, it.timestamp)
                        }
                    )
                }
                _trackers.value = list
                Result.success(list)
            } else {
                Result.failure(Exception(response.errorBody()?.string() ?: "Erreur liste trackers"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun addTracker(nom: String, type: String): Result<Tracker> {
        return try {
            val response = apiService.addTracker(TrackerRequest(nom, type))
            if (response.isSuccessful && response.body() != null) {
                val dto = response.body()!!
                val tracker = Tracker(
                    id = dto.id,
                    nom = dto.nom,
                    type = dto.type,
                    statut = dto.statut,
                    arme = dto.arme,
                    ancreLatitude = dto.ancreLatitude,
                    ancreLongitude = dto.ancreLongitude,
                    rayon = dto.rayon,
                    dernierePosition = null
                )
                _trackers.value = _trackers.value + tracker
                Result.success(tracker)
            } else {
                Result.failure(Exception(response.errorBody()?.string() ?: "Erreur ajout tracker"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun updateTracker(id: String, nom: String, type: String): Result<Tracker> {
        return try {
            val response = apiService.updateTracker(id, TrackerRequest(nom, type))
            if (response.isSuccessful && response.body() != null) {
                val dto = response.body()!!
                val updated = Tracker(
                    id = dto.id,
                    nom = dto.nom,
                    type = dto.type,
                    statut = dto.statut,
                    arme = dto.arme,
                    ancreLatitude = dto.ancreLatitude,
                    ancreLongitude = dto.ancreLongitude,
                    rayon = dto.rayon,
                    dernierePosition = null
                )
                _trackers.value = _trackers.value.map { if (it.id == id) updated else it }
                Result.success(updated)
            } else {
                Result.failure(Exception(response.errorBody()?.string() ?: "Erreur modification tracker"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun deleteTracker(id: String): Result<Unit> {
        return try {
            val response = apiService.deleteTracker(id)
            if (response.isSuccessful) {
                _trackers.value = _trackers.value.filter { it.id != id }
                Result.success(Unit)
            } else {
                Result.failure(Exception(response.errorBody()?.string() ?: "Erreur suppression tracker"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun armTracker(
        id: String,
        ancLat: Double,
        ancLon: Double,
        rayon: Double
    ): Result<Tracker> {
        return try {
            val response = apiService.armTracker(id, ArmTrackerRequest(ancLat, ancLon, rayon))
            if (response.isSuccessful && response.body() != null) {
                val dto = response.body()!!
                val armed = Tracker(
                    id = dto.id,
                    nom = dto.nom,
                    type = dto.type,
                    statut = dto.statut,
                    arme = dto.arme,
                    ancreLatitude = dto.ancreLatitude,
                    ancreLongitude = dto.ancreLongitude,
                    rayon = dto.rayon,
                    dernierePosition = null
                )
                _trackers.value = _trackers.value.map { if (it.id == id) armed else it }
                Result.success(armed)
            } else {
                Result.failure(Exception(response.errorBody()?.string() ?: "Erreur armement tracker"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun disarmTracker(id: String): Result<Tracker> {
        return try {
            val response = apiService.disarmTracker(id)
            if (response.isSuccessful && response.body() != null) {
                val dto = response.body()!!
                val disarmed = Tracker(
                    id = dto.id,
                    nom = dto.nom,
                    type = dto.type,
                    statut = dto.statut,
                    arme = dto.arme,
                    ancreLatitude = dto.ancreLatitude,
                    ancreLongitude = dto.ancreLongitude,
                    rayon = dto.rayon,
                    dernierePosition = null
                )
                _trackers.value = _trackers.value.map { if (it.id == id) disarmed else it }
                Result.success(disarmed)
            } else {
                Result.failure(Exception(response.errorBody()?.string() ?: "Erreur désarmement tracker"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun simulatePosition(
        trackerId: String,
        lat: Double,
        lon: Double
    ): Result<Unit> {
        return try {
            val response = apiService.simulatePosition(trackerId, PositionRequest(lat, lon, 5.0))
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                Result.failure(Exception(response.errorBody()?.string() ?: "Erreur simulation"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override fun observeTrackers(): Flow<List<Tracker>> = _trackers.asStateFlow()
}
