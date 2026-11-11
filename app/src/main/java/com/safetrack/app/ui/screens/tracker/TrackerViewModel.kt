package com.safetrack.app.ui.screens.tracker

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.safetrack.app.domain.model.Tracker
import com.safetrack.app.domain.repository.TrackerRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TrackerUiState(
    val trackers: List<Tracker> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

@HiltViewModel
class TrackerViewModel @Inject constructor(
    private val trackerRepository: TrackerRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(TrackerUiState())
    val uiState: StateFlow<TrackerUiState> = _uiState.asStateFlow()

    init {
        loadTrackers()
    }

    fun loadTrackers() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            val result = trackerRepository.getTrackers()
            if (result.isSuccess) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    trackers = result.getOrNull() ?: emptyList()
                )
            } else {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = result.exceptionOrNull()?.message ?: "Erreur trackers"
                )
            }
        }
    }

    fun addTracker(nom: String, type: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            val result = trackerRepository.addTracker(nom, type)
            if (result.isSuccess) {
                loadTrackers()
                onSuccess()
            }
        }
    }

    fun armTracker(id: String, lat: Double, lon: Double, rayon: Double) {
        viewModelScope.launch {
            trackerRepository.armTracker(id, lat, lon, rayon)
            loadTrackers()
        }
    }

    fun disarmTracker(id: String) {
        viewModelScope.launch {
            trackerRepository.disarmTracker(id)
            loadTrackers()
        }
    }

    fun simulatePosition(id: String, lat: Double, lon: Double) {
        viewModelScope.launch {
            trackerRepository.simulatePosition(id, lat, lon)
            loadTrackers()
        }
    }
}
