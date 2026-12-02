package com.safetrack.app.data.repository

import android.content.Context
import com.safetrack.app.data.datastore.SessionManager
import com.safetrack.app.data.local.AppDatabase
import com.safetrack.app.data.local.entity.AlertEntity
import com.safetrack.app.data.local.entity.PositionEntity
import com.safetrack.app.data.local.entity.TrackerEntity
import com.safetrack.app.data.local.toDomain
import com.safetrack.app.data.sms.AlertNotifier
import com.safetrack.app.domain.model.Tracker
import com.safetrack.app.domain.repository.TrackerRepository
import com.safetrack.app.util.AppNotifications
import com.safetrack.app.util.Constants
import com.safetrack.app.util.HaversineUtil
import com.safetrack.app.util.nowIso
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Trackers d'objets avec zone de surveillance (géorepérage) calculée localement.
 * Lorsqu'un tracker armé sort de son rayon, une alerte « déplacement suspect » est
 * enregistrée dans l'historique et l'utilisateur est averti par une notification.
 */
@Singleton
class TrackerRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: AppDatabase,
    private val sessionManager: SessionManager,
    private val notifier: AlertNotifier
) : TrackerRepository {

    private val trackerDao = db.trackerDao()

    private fun requireUserId(): String =
        sessionManager.getUserId() ?: throw IllegalStateException("Session expirée, reconnectez-vous")

    override suspend fun getTrackers(): Result<List<Tracker>> = withContext(Dispatchers.IO) {
        runCatching { trackerDao.getForUser(requireUserId()).map { it.toDomain() } }
    }

    override suspend fun addTracker(nom: String, type: String): Result<Tracker> = withContext(Dispatchers.IO) {
        runCatching {
            require(nom.isNotBlank()) { "Le nom est obligatoire" }
            val t = TrackerEntity(
                id = UUID.randomUUID().toString(),
                utilisateurId = requireUserId(),
                nom = nom.trim(),
                typeSignal = type.ifBlank { "GPS" },
                statut = "actif"
            )
            trackerDao.upsert(t)
            t.toDomain()
        }
    }

    override suspend fun updateTracker(id: String, nom: String, type: String): Result<Tracker> = withContext(Dispatchers.IO) {
        runCatching {
            require(nom.isNotBlank()) { "Le nom est obligatoire" }
            val t = trackerDao.getById(id) ?: throw IllegalArgumentException("Tracker introuvable")
            val newType = type.ifBlank { t.typeSignal }
            // Changer de type de signal dissocie la balise Bluetooth
            val keepBle = newType.equals("Bluetooth", ignoreCase = true)
            val updated = t.copy(
                nom = nom.trim(),
                typeSignal = newType,
                adresseBle = if (keepBle) t.adresseBle else null,
                arme = if (!keepBle && t.adresseBle != null) false else t.arme
            )
            trackerDao.upsert(updated)
            updated.toDomain()
        }
    }

    override suspend fun deleteTracker(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching { trackerDao.delete(id) }
    }

    override suspend fun armTracker(id: String, ancLat: Double, ancLon: Double, rayon: Double): Result<Tracker> =
        withContext(Dispatchers.IO) {
            runCatching {
                val t = trackerDao.getById(id) ?: throw IllegalArgumentException("Tracker introuvable")
                if (t.adresseBle != null) {
                    // Tracker Bluetooth : pas de zone, l'alerte part quand la balise n'est plus captée
                    val armed = t.copy(arme = true, statut = "actif", ancreLatitude = null, ancreLongitude = null, rayon = null)
                    trackerDao.upsert(armed)
                    return@runCatching armed.toDomain()
                }
                require(rayon >= 10) { "Le rayon doit être d'au moins 10 m" }
                val armed = t.copy(
                    arme = true,
                    ancreLatitude = ancLat,
                    ancreLongitude = ancLon,
                    rayon = rayon,
                    statut = "actif",
                    latitude = t.latitude ?: ancLat,
                    longitude = t.longitude ?: ancLon,
                    dernierePositionLe = t.dernierePositionLe ?: nowIso()
                )
                trackerDao.upsert(armed)
                armed.toDomain()
            }
        }

    override suspend fun disarmTracker(id: String): Result<Tracker> = withContext(Dispatchers.IO) {
        runCatching {
            val t = trackerDao.getById(id) ?: throw IllegalArgumentException("Tracker introuvable")
            val disarmed = t.copy(arme = false, statut = "actif")
            trackerDao.upsert(disarmed)
            disarmed.toDomain()
        }
    }

    override suspend fun reportPosition(trackerId: String, lat: Double, lon: Double): Result<Boolean> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(lat in -90.0..90.0 && lon in -180.0..180.0) { "Coordonnées invalides" }
                val t = trackerDao.getById(trackerId) ?: throw IllegalArgumentException("Tracker introuvable")
                val now = nowIso()
                var updated = t.copy(latitude = lat, longitude = lon, dernierePositionLe = now)

                var alertTriggered = false
                val aLat = t.ancreLatitude
                val aLon = t.ancreLongitude
                val r = t.rayon
                if (t.arme && t.adresseBle == null && aLat != null && aLon != null && r != null) {
                    val distance = HaversineUtil.distanceMeters(aLat, aLon, lat, lon)
                    if (distance > r) {
                        if (t.statut != "hors_zone") {
                            // Transition dedans -> dehors : une seule alerte par sortie de zone
                            recordSuspiciousMove(t, lat, lon, now)
                            AppNotifications.postTrackerAlert(
                                context, t.nom,
                                "L'objet est à ${distance.toInt()} m de son point d'ancrage (zone autorisée : ${r.toInt()} m).",
                                lat, lon
                            )
                            alertTriggered = true
                        }
                        updated = updated.copy(statut = "hors_zone")
                    } else {
                        updated = updated.copy(statut = "actif")
                    }
                }
                trackerDao.upsert(updated)
                alertTriggered
            }
        }

    /** Enregistre l'événement « déplacement suspect » dans l'historique (alerte + position). */
    private suspend fun recordSuspiciousMove(t: TrackerEntity, lat: Double?, lon: Double?, now: String) {
        val alert = AlertEntity(
            id = UUID.randomUUID().toString(),
            utilisateurId = t.utilisateurId,
            type = Constants.TYPE_DEPLACEMENT,
            modeDeclenchement = "automatique",
            statut = "terminee",
            latitude = lat,
            longitude = lon,
            dateDebut = now,
            dateFin = now,
            trackerId = t.id
        )
        db.alertDao().upsert(alert)
        if (lat != null && lon != null) {
            db.positionDao().insert(PositionEntity(UUID.randomUUID().toString(), alert.id, lat, lon, null, now))
        }
        notifier.recordLocal(alert.id, "tracker", "Vous (notification « ${t.nom} »)")
    }

    override suspend fun linkBluetooth(trackerId: String, address: String?): Result<Tracker> =
        withContext(Dispatchers.IO) {
            runCatching {
                val t = trackerDao.getById(trackerId) ?: throw IllegalArgumentException("Tracker introuvable")
                val updated = t.copy(
                    adresseBle = address?.uppercase(),
                    typeSignal = if (address != null) "Bluetooth" else t.typeSignal,
                    arme = if (address == null) false else t.arme,
                    statut = "actif"
                )
                trackerDao.upsert(updated)
                updated.toDomain()
            }
        }

    override suspend fun reportBluetoothSeen(trackerId: String, lat: Double?, lon: Double?) {
        withContext(Dispatchers.IO) {
            val t = trackerDao.getById(trackerId) ?: return@withContext
            trackerDao.upsert(
                t.copy(
                    latitude = lat ?: t.latitude,
                    longitude = lon ?: t.longitude,
                    dernierePositionLe = nowIso(),
                    statut = "actif"
                )
            )
        }
    }

    override suspend fun reportBluetoothLost(trackerId: String): Boolean = withContext(Dispatchers.IO) {
        val t = trackerDao.getById(trackerId) ?: return@withContext false
        if (!t.arme || t.statut == "hors_zone") return@withContext false
        recordSuspiciousMove(t, t.latitude, t.longitude, nowIso())
        trackerDao.upsert(t.copy(statut = "hors_zone"))
        AppNotifications.postTrackerAlert(
            context, t.nom,
            "Le détecteur Bluetooth n'est plus capté : l'objet s'est éloigné du téléphone.",
            t.latitude, t.longitude
        )
        true
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeTrackers(): Flow<List<Tracker>> = sessionManager.userIdFlow.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else trackerDao.observeForUser(id).map { l -> l.map { it.toDomain() } }
    }
}
