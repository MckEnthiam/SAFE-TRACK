package com.safetrack.app.ui.screens.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.safetrack.app.data.datastore.SessionManager
import com.safetrack.app.domain.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AuthUiState(
    val isLoading: Boolean = false,
    val error: String? = null,
    val isSuccess: Boolean = false,
    val message: String? = null
)

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val sessionManager: SessionManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState = _uiState.asStateFlow()

    fun getServerUrl(): String = sessionManager.getServerUrl()

    fun setServerUrl(url: String) {
        val cleanUrl = url.trim().trimEnd('/')
        sessionManager.setServerUrl(cleanUrl)
    }

    fun login(email: String, mdp: String, onSuccess: () -> Unit) {
        if (email.isBlank() || mdp.isBlank()) {
            _uiState.value = AuthUiState(error = "Veuillez remplir tous les champs")
            return
        }

        viewModelScope.launch {
            _uiState.value = AuthUiState(isLoading = true)
            val result = authRepository.login(email.trim(), mdp)
            if (result.isSuccess) {
                _uiState.value = AuthUiState(isSuccess = true)
                onSuccess()
            } else {
                _uiState.value = AuthUiState(error = result.exceptionOrNull()?.message ?: "Erreur de connexion")
            }
        }
    }

    fun register(
        nom: String,
        email: String,
        telephone: String,
        mdp: String,
        confMdp: String,
        onSuccess: () -> Unit
    ) {
        if (nom.isBlank() || email.isBlank() || telephone.isBlank() || mdp.isBlank()) {
            _uiState.value = AuthUiState(error = "Veuillez remplir tous les champs")
            return
        }
        if (mdp != confMdp) {
            _uiState.value = AuthUiState(error = "Les mots de passe ne correspondent pas")
            return
        }
        if (mdp.length < 8) {
            _uiState.value = AuthUiState(error = "Le mot de passe doit comporter au moins 8 caractères")
            return
        }

        viewModelScope.launch {
            _uiState.value = AuthUiState(isLoading = true)
            val result = authRepository.register(nom.trim(), email.trim(), telephone.trim(), mdp)
            if (result.isSuccess) {
                _uiState.value = AuthUiState(isSuccess = true, message = result.getOrNull())
                onSuccess()
            } else {
                _uiState.value = AuthUiState(error = result.exceptionOrNull()?.message ?: "Erreur d'inscription")
            }
        }
    }

    fun verifyOtp(email: String, code: String, type: String, onSuccess: () -> Unit) {
        if (code.length < 6) {
            _uiState.value = AuthUiState(error = "Code invalide")
            return
        }

        viewModelScope.launch {
            _uiState.value = AuthUiState(isLoading = true)
            val result = authRepository.verifyOtp(email, code.trim(), type)
            if (result.isSuccess) {
                _uiState.value = AuthUiState(isSuccess = true)
                onSuccess()
            } else {
                _uiState.value = AuthUiState(error = result.exceptionOrNull()?.message ?: "Code invalide")
            }
        }
    }

    fun forgotPassword(email: String, onSuccess: () -> Unit) {
        if (email.isBlank()) {
            _uiState.value = AuthUiState(error = "Veuillez saisir votre adresse e-mail")
            return
        }

        viewModelScope.launch {
            _uiState.value = AuthUiState(isLoading = true)
            val result = authRepository.forgotPassword(email.trim())
            if (result.isSuccess) {
                _uiState.value = AuthUiState(isSuccess = true, message = "E-mail de réinitialisation envoyé")
                onSuccess()
            } else {
                _uiState.value = AuthUiState(error = result.exceptionOrNull()?.message ?: "Erreur réinitialisation")
            }
        }
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }
}
