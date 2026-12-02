package com.safetrack.app.ui.screens.map

import android.location.Location
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.safetrack.app.domain.model.Alert
import com.safetrack.app.domain.model.Position
import com.safetrack.app.domain.model.Tracker
import com.safetrack.app.domain.repository.AlertRepository
import com.safetrack.app.domain.repository.TrackerRepository
import com.safetrack.app.service.LocationService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MapUiState(
    val myLocation: Location? = null,
    val hasLocationPermission: Boolean = true,
    val trackers: List<Tracker> = emptyList(),
    val activeAlert: Alert? = null,
    val alertTrail: List<Position> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MapViewModel @Inject constructor(
    private val locationService: LocationService,
    alertRepository: AlertRepository,
    trackerRepository: TrackerRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(MapUiState(hasLocationPermission = locationService.hasPermission()))
    val uiState: StateFlow<MapUiState> = _uiState.asStateFlow()
    private var locationStarted = false

    init {
        startLocation()

        viewModelScope.launch {
            trackerRepository.observeTrackers().collectLatest { list ->
                _uiState.value = _uiState.value.copy(trackers = list)
            }
        }

        viewModelScope.launch {
            alertRepository.observeActiveAlert()
                .flatMapLatest<Alert?, Pair<Alert?, List<Position>>> { alert ->
                    if (alert == null) flowOf(null to emptyList())
                    else alertRepository.observeAlertDetail(alert.id).map { alert to (it?.positions ?: emptyList()) }
                }
                .collectLatest { (alert, trail) ->
                    _uiState.value = _uiState.value.copy(activeAlert = alert, alertTrail = trail)
                }
        }
    }

    /** (Re)démarre le suivi de position, par exemple après l'octroi de la permission. */
    fun startLocation() {
        val has = locationService.hasPermission()
        _uiState.value = _uiState.value.copy(hasLocationPermission = has)
        if (!has || locationStarted) return
        locationStarted = true
        viewModelScope.launch {
            locationService.getLocationFlow().collectLatest { location ->
                _uiState.value = _uiState.value.copy(myLocation = location)
            }
        }
    }
}
