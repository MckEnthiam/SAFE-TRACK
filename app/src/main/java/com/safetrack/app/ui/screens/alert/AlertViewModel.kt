package com.safetrack.app.ui.screens.alert

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.safetrack.app.domain.model.Alert
import com.safetrack.app.domain.model.AlertDetail
import com.safetrack.app.domain.repository.AlertRepository
import com.safetrack.app.service.AlertForegroundService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ActiveAlertUiState(
    val alert: Alert? = null,
    val alertDetail: AlertDetail? = null,
    val elapsedSeconds: Long = 0L,
    val isEnding: Boolean = false,
    val isEnded: Boolean = false,
    val errorMessage: String? = null
)

@HiltViewModel
class AlertViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val alertRepository: AlertRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ActiveAlertUiState())
    val uiState: StateFlow<ActiveAlertUiState> = _uiState.asStateFlow()

    fun initAlert(alertId: String) {
        // Start duration counter
        viewModelScope.launch {
            while (isActive && !_uiState.value.isEnded) {
                delay(1000L)
                _uiState.value = _uiState.value.copy(
                    elapsedSeconds = _uiState.value.elapsedSeconds + 1
                )
            }
        }

        // Periodic detail refresh
        viewModelScope.launch {
            while (isActive && !_uiState.value.isEnded) {
                val detailResult = alertRepository.getAlertDetail(alertId)
                if (detailResult.isSuccess) {
                    _uiState.value = _uiState.value.copy(alertDetail = detailResult.getOrNull())
                }
                delay(5000L)
            }
        }
    }

    fun endAlert(alertId: String, onEnded: () -> Unit) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isEnding = true)
            val result = alertRepository.endAlert(alertId)
            if (result.isSuccess) {
                AlertForegroundService.stop(context)
                _uiState.value = _uiState.value.copy(isEnding = false, isEnded = true)
                onEnded()
            } else {
                _uiState.value = _uiState.value.copy(
                    isEnding = false,
                    errorMessage = result.exceptionOrNull()?.message ?: "Erreur fin d'alerte"
                )
            }
        }
    }
}
