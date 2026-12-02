package com.safetrack.app.ui.screens.alert

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.safetrack.app.data.datastore.SessionManager
import com.safetrack.app.domain.model.AlertDetail
import com.safetrack.app.domain.repository.AlertRepository
import com.safetrack.app.domain.repository.AuthRepository
import com.safetrack.app.service.AlertForegroundService
import com.safetrack.app.util.isoToMillis
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ActiveAlertUiState(
    val alertDetail: AlertDetail? = null,
    val elapsedSeconds: Long = 0L,
    val isEnding: Boolean = false,
    val isEnded: Boolean = false,
    val errorMessage: String? = null
)

@HiltViewModel
class AlertViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val alertRepository: AlertRepository,
    private val authRepository: AuthRepository,
    private val sounds: com.safetrack.app.util.SoundEffects,
    sessionManager: SessionManager
) : ViewModel() {

    /** Numéro des secours proposé à l'écran (réglable dans Paramètres). */
    val emergencyNumber: String = sessionManager.emergencyNumber

    private val _uiState = MutableStateFlow(ActiveAlertUiState())
    val uiState: StateFlow<ActiveAlertUiState> = _uiState.asStateFlow()
    private var started = false
    private var timerJob: Job? = null

    fun initAlert(alertId: String) {
        if (started) return
        started = true

        // Si l'application a été fermée pendant l'alerte, le service est relancé
        viewModelScope.launch {
            val detail = alertRepository.getAlertDetail(alertId).getOrNull()
            if (detail?.alert?.statut == "active") AlertForegroundService.start(context, alertId)
        }

        viewModelScope.launch {
            alertRepository.observeAlertDetail(alertId).collectLatest { detail ->
                _uiState.value = _uiState.value.copy(
                    alertDetail = detail,
                    isEnded = detail?.alert?.statut == "terminee"
                )
                if (timerJob == null && detail != null) startTimer(detail.alert.debuteLe)
            }
        }
    }

    private fun startTimer(startIso: String) {
        val start = startIso.isoToMillis() ?: System.currentTimeMillis()
        timerJob = viewModelScope.launch {
            while (isActive && !_uiState.value.isEnded) {
                _uiState.value = _uiState.value.copy(
                    elapsedSeconds = ((System.currentTimeMillis() - start) / 1000L).coerceAtLeast(0)
                )
                delay(1000L)
            }
        }
    }

    fun endAlert(alertId: String, password: String, onEnded: () -> Unit) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isEnding = true, errorMessage = null)
            if (!authRepository.verifyPassword(password)) {
                sounds.cancelled()
                _uiState.value = _uiState.value.copy(isEnding = false, errorMessage = "Mot de passe incorrect : l'alerte continue.")
                return@launch
            }
            alertRepository.endAlert(alertId)
                .onSuccess {
                    sounds.confirmed()
                    _uiState.value = _uiState.value.copy(isEnding = false, isEnded = true)
                    onEnded()
                }
                .onFailure {
                    _uiState.value = _uiState.value.copy(
                        isEnding = false,
                        errorMessage = it.message ?: "Erreur fin d'alerte"
                    )
                }
        }
    }
}
