package com.safetrack.app.ui.screens.tracker

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.safetrack.app.data.ble.BleScanner
import com.safetrack.app.data.datastore.SessionManager
import com.safetrack.app.domain.model.Tracker
import kotlinx.coroutines.Job
import com.safetrack.app.domain.repository.TrackerRepository
import com.safetrack.app.service.LocationService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TrackerUiState(
    val trackers: List<Tracker> = emptyList(),
    val isLoading: Boolean = true,
    val isBusy: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null
)

@HiltViewModel
class TrackerViewModel @Inject constructor(
    private val trackerRepository: TrackerRepository,
    private val locationService: LocationService,
    private val bleScanner: BleScanner,
    private val sessionManager: SessionManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(TrackerUiState())
    val uiState: StateFlow<TrackerUiState> = _uiState.asStateFlow()

    // --- Association d'une balise Bluetooth ---
    private val _bleDevices = MutableStateFlow<List<BleScanner.Device>>(emptyList())
    val bleDevices: StateFlow<List<BleScanner.Device>> = _bleDevices.asStateFlow()
    private val _bleStatus = MutableStateFlow<String?>(null)
    /** Raison pour laquelle la recherche est impossible, ou null si elle est en cours. */
    val bleStatus: StateFlow<String?> = _bleStatus.asStateFlow()
    private var scanJob: Job? = null

    val blePermissions: List<String> get() = bleScanner.requiredPermissions()
    val isGuardEnabled: Boolean get() = sessionManager.guardEnabled

    fun startBleScan() {
        scanJob?.cancel()
        _bleDevices.value = emptyList()
        _bleStatus.value = bleScanner.unavailableReason()
        if (_bleStatus.value != null) return
        scanJob = viewModelScope.launch {
            val found = LinkedHashMap<String, BleScanner.Device>()
            bleScanner.scan().collect { device ->
                found[device.address] = device
                _bleDevices.value = found.values.sortedByDescending { it.rssi }.take(30)
            }
            // Le flux se termine si le Bluetooth est coupé pendant la recherche
            _bleStatus.value = bleScanner.unavailableReason() ?: "Recherche interrompue. Réessayez."
        }
    }

    fun stopBleScan() {
        scanJob?.cancel()
        scanJob = null
    }

    fun linkBluetooth(tracker: Tracker, address: String?) {
        stopBleScan()
        viewModelScope.launch {
            trackerRepository.linkBluetooth(tracker.id, address)
                .onSuccess {
                    setBusy(false, info = if (address != null) "Balise associée à « ${tracker.nom} »" else "Balise dissociée")
                }
                .onFailure { setBusy(false, it.message) }
        }
    }

    init {
        viewModelScope.launch {
            trackerRepository.observeTrackers().collectLatest { list ->
                _uiState.value = _uiState.value.copy(trackers = list, isLoading = false)
            }
        }
    }

    private fun setBusy(busy: Boolean, error: String? = null, info: String? = null) {
        _uiState.value = _uiState.value.copy(isBusy = busy, errorMessage = error, infoMessage = info)
    }

    fun clearMessages() = setBusy(false)

    fun addTracker(nom: String, type: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            trackerRepository.addTracker(nom, type)
                .onSuccess { onSuccess() }
                .onFailure { setBusy(false, it.message) }
        }
    }

    fun updateTracker(id: String, nom: String, type: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            trackerRepository.updateTracker(id, nom, type)
                .onSuccess { onSuccess() }
                .onFailure { setBusy(false, it.message) }
        }
    }

    fun deleteTracker(id: String) {
        viewModelScope.launch { trackerRepository.deleteTracker(id) }
    }

    /**
     * Arme la surveillance : la zone est centrée sur la dernière position connue de l'objet
     * ou, à défaut (ou si demandé), sur la position actuelle du téléphone.
     */
    fun armTracker(tracker: Tracker, rayon: Double, useMyPosition: Boolean) {
        viewModelScope.launch {
            setBusy(true)
            if (tracker.adresseBle != null) {
                // Tracker Bluetooth : alerte quand la balise n'est plus captée par le téléphone
                trackerRepository.armTracker(tracker.id, 0.0, 0.0, 0.0)
                    .onSuccess {
                        setBusy(
                            false,
                            info = if (sessionManager.guardEnabled) "« ${tracker.nom} » est surveillé : alerte si la balise n'est plus captée pendant 3 minutes"
                            else "Surveillance armée. Activez « Protection en arrière-plan » sur l'accueil pour qu'elle fonctionne."
                        )
                    }
                    .onFailure { setBusy(false, it.message) }
                return@launch
            }
            val anchor: Pair<Double, Double>? = if (!useMyPosition && tracker.dernierePosition != null) {
                tracker.dernierePosition.latitude to tracker.dernierePosition.longitude
            } else {
                locationService.getCurrentLocation()?.let { it.latitude to it.longitude }
            }
            if (anchor == null) {
                setBusy(false, "Position introuvable. Activez la localisation et réessayez.")
                return@launch
            }
            trackerRepository.armTracker(tracker.id, anchor.first, anchor.second, rayon)
                .onSuccess { setBusy(false, info = "« ${tracker.nom} » est surveillé dans un rayon de ${rayon.toInt()} m") }
                .onFailure { setBusy(false, it.message) }
        }
    }

    fun disarmTracker(id: String) {
        viewModelScope.launch { trackerRepository.disarmTracker(id) }
    }

    fun reportPosition(tracker: Tracker, lat: Double, lon: Double) {
        viewModelScope.launch {
            setBusy(true)
            trackerRepository.reportPosition(tracker.id, lat, lon)
                .onSuccess { alert ->
                    setBusy(
                        false,
                        info = if (alert) "Déplacement suspect détecté : alerte enregistrée et notification envoyée"
                        else "Position de « ${tracker.nom} » mise à jour"
                    )
                }
                .onFailure { setBusy(false, it.message) }
        }
    }

    fun reportMyPosition(tracker: Tracker) {
        viewModelScope.launch {
            setBusy(true)
            val loc = locationService.getCurrentLocation()
            if (loc == null) {
                setBusy(false, "Position introuvable. Activez la localisation et réessayez.")
                return@launch
            }
            reportPosition(tracker, loc.latitude, loc.longitude)
        }
    }

    /** Démonstration : simule un déplacement de l'objet hors de sa zone (1,5 × le rayon vers le nord-est). */
    fun simulateSuspiciousMove(tracker: Tracker) {
        if (tracker.adresseBle != null) {
            viewModelScope.launch {
                val alert = trackerRepository.reportBluetoothLost(tracker.id)
                setBusy(false, info = if (alert) "Perte du signal simulée : alerte enregistrée et notification envoyée" else "Objet déjà signalé hors de portée")
            }
            return
        }
        val lat = tracker.ancreLatitude ?: return
        val lon = tracker.ancreLongitude ?: return
        val r = tracker.rayon ?: return
        val d = r * 1.5
        val dLat = d / 111_320.0 / Math.sqrt(2.0)
        val dLon = d / (111_320.0 * Math.cos(Math.toRadians(lat))) / Math.sqrt(2.0)
        reportPosition(tracker, lat + dLat, lon + dLon)
    }
}
