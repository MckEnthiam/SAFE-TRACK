package com.safetrack.app.ui.screens.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.safetrack.app.domain.model.TwoFactorSetup
import com.safetrack.app.domain.model.User
import com.safetrack.app.domain.repository.AlertRepository
import com.safetrack.app.domain.repository.AuthRepository
import com.safetrack.app.domain.repository.UserRepository
import com.safetrack.app.service.ProtectionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

data class ProfileUiState(
    val user: User? = null,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val successMessage: String? = null,
    val twoFactorSetup: TwoFactorSetup? = null,
    val exportedFile: File? = null
)

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val userRepository: UserRepository,
    private val authRepository: AuthRepository,
    private val alertRepository: AlertRepository,
    private val protectionManager: ProtectionManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProfileUiState())
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            userRepository.observeUser().collectLatest { user ->
                _uiState.value = _uiState.value.copy(isLoading = false, user = user)
            }
        }
    }

    private fun error(msg: String?) {
        _uiState.value = _uiState.value.copy(errorMessage = msg, successMessage = null)
    }

    private fun success(msg: String) {
        _uiState.value = _uiState.value.copy(successMessage = msg, errorMessage = null)
    }

    fun clearMessages() {
        _uiState.value = _uiState.value.copy(errorMessage = null, successMessage = null)
    }

    fun updateProfile(nom: String, telephone: String?) {
        viewModelScope.launch {
            userRepository.updateProfile(nom, telephone)
                .onSuccess { success("Profil mis à jour") }
                .onFailure { error(it.message ?: "Erreur mise à jour") }
        }
    }

    fun start2FA() {
        viewModelScope.launch {
            userRepository.prepare2FA()
                .onSuccess { _uiState.value = _uiState.value.copy(twoFactorSetup = it, errorMessage = null) }
                .onFailure { error(it.message) }
        }
    }

    fun confirm2FA(code: String) {
        val setup = _uiState.value.twoFactorSetup ?: return
        viewModelScope.launch {
            userRepository.confirm2FA(setup.secret, code)
                .onSuccess {
                    _uiState.value = _uiState.value.copy(twoFactorSetup = null)
                    success("Authentification à deux facteurs activée")
                }
                .onFailure { error(it.message) }
        }
    }

    fun cancel2FA() {
        _uiState.value = _uiState.value.copy(twoFactorSetup = null, errorMessage = null)
    }

    fun disable2FA(code: String) {
        viewModelScope.launch {
            userRepository.disable2FA(code)
                .onSuccess { success("Authentification à deux facteurs désactivée") }
                .onFailure { error(it.message) }
        }
    }

    fun exportData() {
        viewModelScope.launch {
            userRepository.exportData()
                .onSuccess { _uiState.value = _uiState.value.copy(exportedFile = it) }
                .onFailure { error(it.message ?: "Erreur d'export") }
        }
    }

    fun consumeExport() {
        _uiState.value = _uiState.value.copy(exportedFile = null)
    }

    fun logout(onLoggedOut: () -> Unit) {
        viewModelScope.launch {
            val active = alertRepository.observeActiveAlert().firstOrNull()
            if (active != null) {
                error("Terminez d'abord l'alerte en cours avant de vous déconnecter.")
                return@launch
            }
            protectionManager.onLogout()
            authRepository.logout()
            onLoggedOut()
        }
    }

    fun deleteAccount(password: String, onDeleted: () -> Unit) {
        viewModelScope.launch {
            val active = alertRepository.observeActiveAlert().firstOrNull()
            if (active != null) {
                error("Terminez d'abord l'alerte en cours.")
                return@launch
            }
            userRepository.deleteAccount(password)
                .onSuccess {
                    protectionManager.setGuardEnabled(false)
                    onDeleted()
                }
                .onFailure { error(it.message ?: "Erreur suppression") }
        }
    }
}
