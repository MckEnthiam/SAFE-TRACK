package com.safetrack.app.ui.screens.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.safetrack.app.domain.model.LoginResult
import com.safetrack.app.domain.repository.AuthRepository
import com.safetrack.app.util.Constants
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AuthUiState(
    val isLoading: Boolean = false,
    val error: String? = null,
    val isSuccess: Boolean = false,
    val message: String? = null,
    /** Code de récupération à afficher une seule fois (inscription / réinitialisation). */
    val recoveryCode: String? = null
)

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState = _uiState.asStateFlow()

    fun login(email: String, mdp: String, onSuccess: () -> Unit, onRequires2FA: (String) -> Unit) {
        if (email.isBlank() || mdp.isBlank()) {
            _uiState.value = AuthUiState(error = "Veuillez remplir tous les champs")
            return
        }
        viewModelScope.launch {
            _uiState.value = AuthUiState(isLoading = true)
            authRepository.login(email.trim(), mdp)
                .onSuccess { result ->
                    _uiState.value = AuthUiState(isSuccess = true)
                    when (result) {
                        is LoginResult.Success -> onSuccess()
                        is LoginResult.Requires2FA -> onRequires2FA(result.email)
                    }
                }
                .onFailure { _uiState.value = AuthUiState(error = it.message ?: "Erreur de connexion") }
        }
    }

    fun register(nom: String, email: String, telephone: String, mdp: String, confMdp: String) {
        if (nom.isBlank() || email.isBlank() || telephone.isBlank() || mdp.isBlank()) {
            _uiState.value = AuthUiState(error = "Veuillez remplir tous les champs")
            return
        }
        if (mdp != confMdp) {
            _uiState.value = AuthUiState(error = "Les mots de passe ne correspondent pas")
            return
        }
        if (mdp.length < Constants.MIN_PASSWORD_LENGTH) {
            _uiState.value = AuthUiState(error = "Le mot de passe doit comporter au moins ${Constants.MIN_PASSWORD_LENGTH} caractères")
            return
        }
        viewModelScope.launch {
            _uiState.value = AuthUiState(isLoading = true)
            authRepository.register(nom.trim(), email.trim(), telephone.trim(), mdp)
                .onSuccess { code -> _uiState.value = AuthUiState(isSuccess = true, recoveryCode = code) }
                .onFailure { _uiState.value = AuthUiState(error = it.message ?: "Erreur d'inscription") }
        }
    }

    fun verifyTwoFactor(email: String, code: String, onSuccess: () -> Unit) {
        if (code.length < 6) {
            _uiState.value = AuthUiState(error = "Code invalide")
            return
        }
        viewModelScope.launch {
            _uiState.value = AuthUiState(isLoading = true)
            authRepository.verifyTwoFactor(email, code.trim())
                .onSuccess {
                    _uiState.value = AuthUiState(isSuccess = true)
                    onSuccess()
                }
                .onFailure { _uiState.value = AuthUiState(error = it.message ?: "Code invalide") }
        }
    }

    fun resetPassword(email: String, recoveryCode: String, newPassword: String, confirm: String) {
        if (email.isBlank() || recoveryCode.isBlank() || newPassword.isBlank()) {
            _uiState.value = AuthUiState(error = "Veuillez remplir tous les champs")
            return
        }
        if (newPassword != confirm) {
            _uiState.value = AuthUiState(error = "Les mots de passe ne correspondent pas")
            return
        }
        viewModelScope.launch {
            _uiState.value = AuthUiState(isLoading = true)
            authRepository.resetPassword(email.trim(), recoveryCode, newPassword)
                .onSuccess { code ->
                    _uiState.value = AuthUiState(
                        isSuccess = true,
                        message = "Mot de passe modifié. Vous pouvez vous connecter.",
                        recoveryCode = code
                    )
                }
                .onFailure { _uiState.value = AuthUiState(error = it.message ?: "Erreur de réinitialisation") }
        }
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }
}
