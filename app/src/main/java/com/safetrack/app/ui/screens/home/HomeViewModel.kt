package com.safetrack.app.ui.screens.home

import android.content.Context
import android.location.LocationManager
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.safetrack.app.data.datastore.SessionManager
import com.safetrack.app.data.sms.SmsSender
import com.safetrack.app.domain.model.Alert
import com.safetrack.app.domain.model.Contact
import com.safetrack.app.domain.repository.AlertRepository
import com.safetrack.app.domain.repository.ContactRepository
import com.safetrack.app.service.EmergencyTrigger
import com.safetrack.app.service.FallDetectionService
import com.safetrack.app.service.ProtectionManager
import com.safetrack.app.service.ShakeDetectorService
import com.safetrack.app.util.Constants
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
    val contacts: List<Contact> = emptyList(),
    val isShakeEnabled: Boolean = true,
    val isFallDetectionEnabled: Boolean = true,
    val isGuardEnabled: Boolean = false,
    /** Décompte en cours avant l'envoi de l'alerte. */
    val pending: EmergencyTrigger.Pending? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    /** Problèmes qui empêcheraient l'alerte de fonctionner pleinement (GPS coupé, pas de SIM…). */
    val systemWarnings: List<String> = emptyList()
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    alertRepository: AlertRepository,
    contactRepository: ContactRepository,
    private val sessionManager: SessionManager,
    private val emergencyTrigger: EmergencyTrigger,
    private val protectionManager: ProtectionManager,
    private val smsSender: SmsSender,
    private val shakeDetectorService: ShakeDetectorService,
    private val fallDetectionService: FallDetectionService
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        HomeUiState(
            isShakeEnabled = sessionManager.shakeDetectionEnabled,
            isFallDetectionEnabled = sessionManager.fallDetectionEnabled,
            isGuardEnabled = sessionManager.guardEnabled
        )
    )
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            alertRepository.observeActiveAlert().collectLatest { alert ->
                _uiState.value = _uiState.value.copy(activeAlert = alert)
            }
        }
        viewModelScope.launch {
            contactRepository.observeContacts().collectLatest { list ->
                _uiState.value = _uiState.value.copy(contacts = list.filter { it.statut != "revoque" })
            }
        }
        viewModelScope.launch {
            emergencyTrigger.pending.collectLatest { p -> _uiState.value = _uiState.value.copy(pending = p) }
        }
        viewModelScope.launch {
            emergencyTrigger.isStarting.collectLatest { s -> _uiState.value = _uiState.value.copy(isLoading = s) }
        }
        viewModelScope.launch {
            emergencyTrigger.errors.collect { e -> _uiState.value = _uiState.value.copy(errorMessage = e) }
        }

        // Sans protection en arrière-plan, la détection fonctionne tant que l'application est ouverte.
        viewModelScope.launch {
            shakeDetectorService.shakeEvent.collect { emergencyTrigger.request(Constants.TYPE_SECOUSSE) }
        }
        viewModelScope.launch {
            fallDetectionService.fallDetectedEvent.collect { emergencyTrigger.request(Constants.TYPE_CHUTE) }
        }
        applyForegroundDetection()
        refreshSystemStatus()
    }

    /** Capteurs gérés ici uniquement si le service de protection ne s'en charge pas. */
    private fun applyForegroundDetection() {
        val s = _uiState.value
        if (s.isShakeEnabled && !s.isGuardEnabled) shakeDetectorService.startListening() else shakeDetectorService.stopListening()
        if (s.isFallDetectionEnabled && !s.isGuardEnabled) fallDetectionService.startListening() else fallDetectionService.stopListening()
    }

    /** Réévalue l'état du téléphone (appelé à chaque retour sur l'écran). */
    fun refreshSystemStatus() {
        val warnings = mutableListOf<String>()
        try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            if (!LocationManagerCompat.isLocationEnabled(lm)) {
                warnings.add("La localisation du téléphone est désactivée : votre position ne pourra pas être envoyée.")
            }
        } catch (_: Exception) {}
        if (smsSender.hasPermission()) smsSender.unavailableReason()?.let { warnings.add(it) }
        val guardOn = sessionManager.guardEnabled
        _uiState.value = _uiState.value.copy(systemWarnings = warnings, isGuardEnabled = guardOn)
        applyForegroundDetection()
    }

    fun onSosPressed() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
        emergencyTrigger.request(Constants.TYPE_MANUEL)
    }

    fun toggleShake(enabled: Boolean) {
        sessionManager.shakeDetectionEnabled = enabled
        _uiState.value = _uiState.value.copy(isShakeEnabled = enabled)
        applyForegroundDetection()
        protectionManager.refreshGuard()
    }

    fun toggleFallDetection(enabled: Boolean) {
        sessionManager.fallDetectionEnabled = enabled
        _uiState.value = _uiState.value.copy(isFallDetectionEnabled = enabled)
        applyForegroundDetection()
        protectionManager.refreshGuard()
    }

    fun toggleGuard(enabled: Boolean) {
        val ok = protectionManager.setGuardEnabled(enabled)
        _uiState.value = _uiState.value.copy(
            isGuardEnabled = sessionManager.guardEnabled,
            errorMessage = if (!ok) "Autorisez la localisation ou le micro pour activer la protection en arrière-plan." else null
        )
        applyForegroundDetection()
    }

    override fun onCleared() {
        super.onCleared()
        shakeDetectorService.stopListening()
        fallDetectionService.stopListening()
    }
}
