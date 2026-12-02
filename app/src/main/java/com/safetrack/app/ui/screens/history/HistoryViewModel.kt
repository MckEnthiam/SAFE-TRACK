package com.safetrack.app.ui.screens.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.safetrack.app.data.export.EvidenceExporter
import com.safetrack.app.domain.model.Alert
import com.safetrack.app.domain.model.AlertDetail
import com.safetrack.app.domain.model.Contact
import com.safetrack.app.domain.model.Evidence
import com.safetrack.app.domain.repository.AlertRepository
import com.safetrack.app.domain.repository.AuthRepository
import com.safetrack.app.domain.repository.ContactRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

data class HistoryUiState(
    val alerts: List<Alert> = emptyList(),
    val filteredAlerts: List<Alert> = emptyList(),
    val selectedDetail: AlertDetail? = null,
    val selectedTypeFilter: String = "tous",
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val isExporting: Boolean = false,
    val exportedFile: File? = null,
    val exportMessage: String? = null,
    /** Résultat de vérification d'intégrité par identifiant de preuve. */
    val integrity: Map<String, Boolean> = emptyMap(),
    val contactsWithEvidenceRight: List<Contact> = emptyList()
)

@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val alertRepository: AlertRepository,
    private val authRepository: AuthRepository,
    private val contactRepository: ContactRepository,
    private val exporter: EvidenceExporter
) : ViewModel() {

    private val _uiState = MutableStateFlow(HistoryUiState())
    val uiState: StateFlow<HistoryUiState> = _uiState.asStateFlow()
    private var detailJob: Job? = null

    init {
        viewModelScope.launch {
            alertRepository.observeAlerts().collectLatest { list ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    alerts = list,
                    filteredAlerts = filterList(list, _uiState.value.selectedTypeFilter)
                )
            }
        }
        viewModelScope.launch {
            contactRepository.observeContacts().collectLatest { list ->
                _uiState.value = _uiState.value.copy(
                    contactsWithEvidenceRight = list.filter { it.droitPreuves && it.statut != "revoque" }
                )
            }
        }
    }

    fun filterByType(type: String) {
        _uiState.value = _uiState.value.copy(
            selectedTypeFilter = type,
            filteredAlerts = filterList(_uiState.value.alerts, type)
        )
    }

    private fun filterList(list: List<Alert>, type: String): List<Alert> =
        if (type == "tous") list else list.filter { it.type == type }

    fun loadDetail(alertId: String) {
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            alertRepository.observeAlertDetail(alertId).collectLatest { detail ->
                _uiState.value = _uiState.value.copy(
                    selectedDetail = detail,
                    errorMessage = if (detail == null) "Alerte introuvable" else null
                )
            }
        }
    }

    /** Déchiffre un enregistrement pour l'écouter ; l'empreinte SHA-256 est vérifiée au passage. */
    suspend fun preparePlayback(evidence: Evidence): File? = try {
        val (file, ok) = exporter.decryptForPlayback(
            evidence.id, evidence.cheminFichier, evidence.vecteurInit, evidence.hashIntegrite, evidence.estChiffree
        )
        _uiState.value = _uiState.value.copy(integrity = _uiState.value.integrity + (evidence.id to ok))
        file
    } catch (e: Exception) {
        _uiState.value = _uiState.value.copy(
            integrity = _uiState.value.integrity + (evidence.id to false),
            errorMessage = "Lecture impossible : ${e.message}"
        )
        null
    }

    fun exportEvidence(alertId: String, password: String, reason: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isExporting = true, exportMessage = null, exportedFile = null)
            if (!authRepository.verifyPassword(password)) {
                _uiState.value = _uiState.value.copy(isExporting = false, exportMessage = "Mot de passe incorrect")
                return@launch
            }
            exporter.exportAlert(alertId, reason)
                .onSuccess { r ->
                    _uiState.value = _uiState.value.copy(
                        isExporting = false,
                        exportedFile = r.file,
                        exportMessage = if (r.integrityOk) {
                            "Dossier prêt (${r.audioCount} audio, intégrité vérifiée)"
                        } else {
                            "Dossier prêt, mais une anomalie d'intégrité a été détectée (voir rapport.txt)"
                        }
                    )
                }
                .onFailure {
                    _uiState.value = _uiState.value.copy(isExporting = false, exportMessage = it.message ?: "Erreur d'export")
                }
        }
    }

    fun consumeExport() {
        _uiState.value = _uiState.value.copy(exportedFile = null)
    }

    override fun onCleared() {
        super.onCleared()
        exporter.clearPlaybackCache()
    }
}
