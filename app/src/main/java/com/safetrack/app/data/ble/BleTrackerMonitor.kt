package com.safetrack.app.data.ble

import com.safetrack.app.data.datastore.SessionManager
import com.safetrack.app.data.local.dao.TrackerDao
import com.safetrack.app.domain.repository.TrackerRepository
import com.safetrack.app.service.LocationService
import com.safetrack.app.util.Constants
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/**
 * Surveillance périodique des trackers Bluetooth (exécutée par le service de protection) :
 *  - balise captée  -> l'objet est près du téléphone : sa position est mise à jour ;
 *  - balise armée non captée pendant 3 minutes -> alerte « déplacement suspect ».
 */
@Singleton
class BleTrackerMonitor @Inject constructor(
    private val scanner: BleScanner,
    private val trackerDao: TrackerDao,
    private val trackerRepository: TrackerRepository,
    private val locationService: LocationService,
    private val sessionManager: SessionManager
) {
    private val lastSeen = ConcurrentHashMap<String, Long>()

    /** Boucle de surveillance ; s'arrête quand la coroutine appelante est annulée. */
    suspend fun run() {
        lastSeen.clear()
        while (coroutineContext.isActive) {
            try {
                cycle()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                e.printStackTrace()
            }
            delay(Constants.BLE_SCAN_PERIOD_MS)
        }
    }

    private suspend fun cycle() {
        val userId = sessionManager.getUserId() ?: return
        val trackers = trackerDao.getBleTrackers(userId)
        if (trackers.isEmpty() || scanner.unavailableReason() != null) return

        val wanted = trackers.mapNotNull { it.adresseBle?.uppercase() }.toSet()
        val seen = HashSet<String>()
        withTimeoutOrNull(Constants.BLE_SCAN_DURATION_MS) {
            scanner.scan(wanted).collect { seen.add(it.address) }
        }

        val now = System.currentTimeMillis()
        val location = if (seen.isNotEmpty()) locationService.getCurrentLocation(6_000L) else null

        for (t in trackers) {
            val address = t.adresseBle?.uppercase() ?: continue
            if (address in seen) {
                lastSeen[t.id] = now
                trackerRepository.reportBluetoothSeen(t.id, location?.latitude, location?.longitude)
            } else if (t.arme) {
                // Référence : dernière détection, ou début de la surveillance si jamais captée
                val reference = lastSeen.getOrPut(t.id) { now }
                if (now - reference >= Constants.BLE_LOST_AFTER_MS) {
                    trackerRepository.reportBluetoothLost(t.id)
                }
            }
        }
    }
}
