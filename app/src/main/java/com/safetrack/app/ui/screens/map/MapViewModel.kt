package com.safetrack.app.ui.screens.map

import android.location.Location
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.safetrack.app.domain.model.Position
import com.safetrack.app.domain.model.Tracker
import com.safetrack.app.domain.repository.AlertRepository
import com.safetrack.app.domain.repository.TrackerRepository
import com.safetrack.app.service.LocationService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MapUiState(
    val myLocation: Location? = null,
    val isSharingLocation: Boolean = true,
    val trackers: List<Tracker> = emptyList(),
    val alertTrail: List<Position> = emptyList(),
    val isLoading: Boolean = false
)

@HiltViewModel
class MapViewModel @Inject constructor(
    private val locationService: LocationService,
    private val alertRepository: AlertRepository,
    private val trackerRepository: TrackerRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(MapUiState())
    val uiState: StateFlow<MapUiState> = _uiState.asStateFlow()

    init {
        // Collect current location
        viewModelScope.launch {
            locationService.getLocationFlow().collectLatest { location ->
                _uiState.value = _uiState.value.copy(myLocation = location)
            }
        }

        // Collect trackers
        viewModelScope.launch {
            val result = trackerRepository.getTrackers()
            if (result.isSuccess) {
                _uiState.value = _uiState.value.copy(trackers = result.getOrNull() ?: emptyList())
            }
        }
    }

    fun toggleLocationSharing() {
        _uiState.value = _uiState.value.copy(isSharingLocation = !_uiState.value.isSharingLocation)
    }
}
