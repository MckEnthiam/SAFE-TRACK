package com.safetrack.app.ui.screens.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.safetrack.app.domain.model.Alert
import com.safetrack.app.domain.repository.AlertRepository
import com.safetrack.app.service.AlertForegroundService
import com.safetrack.app.service.FallDetectionService
import com.safetrack.app.service.ShakeDetectorService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val activeAlert: Alert? = null,
    val isShakeEnabled: Boolean = true,
    val isFallDetectionEnabled: Boolean = true,
    val showCountdown: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val alertRepository: AlertRepository,
    private val shakeDetectorService: ShakeDetectorService,
    private val fallDetectionService: FallDetectionService
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        // Observe active alert
        viewModelScope.launch {
            alertRepository.observeActiveAlert().collectLatest { alert ->
                _uiState.value = _uiState.value.copy(activeAlert = alert)
            }
        }

        // Initialize shake detection
        if (_uiState.value.isShakeEnabled) {
            shakeDetectorService.startListening()
        }
        viewModelScope.launch {
            shakeDetectorService.shakeEvent.collectLatest {
                if (_uiState.value.activeAlert == null) {
                    _uiState.value = _uiState.value.copy(showCountdown = true)
                }
            }
        }

        // Initialize fall detection
        if (_uiState.value.isFallDetectionEnabled) {
            fallDetectionService.startListening()
        }
        viewModelScope.launch {
            fallDetectionService.fallDetectedEvent.collectLatest {
                if (_uiState.value.activeAlert == null) {
                    _uiState.value = _uiState.value.copy(showCountdown = true)
                }
            }
        }
    }

    fun onSosPressed() {
        _uiState.value = _uiState.value.copy(showCountdown = true)
    }

    fun onCancelCountdown() {
        _uiState.value = _uiState.value.copy(showCountdown = false)
    }

    fun triggerSos(type: String = "manuel", onTriggered: (String) -> Unit = {}) {
        _uiState.value = _uiState.value.copy(showCountdown = false, isLoading = true)
        viewModelScope.launch {
            val result = alertRepository.startAlert(type)
            if (result.isSuccess) {
                val alert = result.getOrNull()!!
                _uiState.value = _uiState.value.copy(activeAlert = alert, isLoading = false)
                AlertForegroundService.start(context, alert.id)
                onTriggered(alert.id)
            } else {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = result.exceptionOrNull()?.message ?: "Erreur de déclenchement"
                )
            }
        }
    }

    fun toggleShake(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(isShakeEnabled = enabled)
        if (enabled) {
            shakeDetectorService.startListening()
        } else {
            shakeDetectorService.stopListening()
        }
    }

    fun toggleFallDetection(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(isFallDetectionEnabled = enabled)
        if (enabled) {
            fallDetectionService.startListening()
        } else {
            fallDetectionService.stopListening()
        }
    }

    override fun onCleared() {
        super.onCleared()
        shakeDetectorService.stopListening()
        fallDetectionService.stopListening()
    }
}
