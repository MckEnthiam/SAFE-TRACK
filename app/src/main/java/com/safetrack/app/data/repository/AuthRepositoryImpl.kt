package com.safetrack.app.data.repository

import com.safetrack.app.data.datastore.SessionManager
import com.safetrack.app.data.remote.SafeTrackApiService
import com.safetrack.app.data.remote.dto.*
import com.safetrack.app.domain.model.AuthTokens
import com.safetrack.app.domain.repository.AuthRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepositoryImpl @Inject constructor(
    private val apiService: SafeTrackApiService,
    private val sessionManager: SessionManager
) : AuthRepository {

    override suspend fun login(email: String, password: String): Result<AuthTokens> {
        return try {
            val response = apiService.login(LoginRequest(email, password))
            if (response.isSuccessful && response.body() != null) {
                val body = response.body()!!
                sessionManager.saveTokens(body.accessToken, body.refreshToken, body.utilisateur.id)
                Result.success(AuthTokens(body.accessToken, body.refreshToken, body.utilisateur.id))
            } else {
                val errorMsg = response.errorBody()?.string() ?: "Échec de la connexion"
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun register(
        nom: String,
        email: String,
        telephone: String,
        password: String
    ): Result<String> {
        return try {
            val response = apiService.register(RegisterRequest(nom, email, telephone, password))
            if (response.isSuccessful) {
                Result.success(response.body()?.message ?: "Compte créé avec succès")
            } else {
                val errorMsg = response.errorBody()?.string() ?: "Échec de l'inscription"
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun verifyOtp(email: String, code: String, type: String): Result<AuthTokens> {
        return try {
            val response = apiService.verifyOtp(OtpVerifyRequest(email, code, type))
            if (response.isSuccessful && response.body() != null) {
                val body = response.body()!!
                sessionManager.saveTokens(body.accessToken, body.refreshToken, body.utilisateur.id)
                Result.success(AuthTokens(body.accessToken, body.refreshToken, body.utilisateur.id))
            } else {
                val errorMsg = response.errorBody()?.string() ?: "Code invalide ou expiré"
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun refreshToken(): Result<AuthTokens> {
        return try {
            val refresh = sessionManager.getRefreshToken() ?: return Result.failure(Exception("Non authentifié"))
            val response = apiService.refreshToken("Bearer $refresh")
            if (response.isSuccessful && response.body() != null) {
                val body = response.body()!!
                sessionManager.saveTokens(body.accessToken, body.refreshToken, body.utilisateur.id)
                Result.success(AuthTokens(body.accessToken, body.refreshToken, body.utilisateur.id))
            } else {
                sessionManager.clearSession()
                Result.failure(Exception("Session expirée"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun logout() {
        try {
            apiService.logout()
        } catch (_: Exception) {}
        sessionManager.clearSession()
    }

    override suspend fun forgotPassword(email: String): Result<Unit> {
        return try {
            val response = apiService.forgotPassword(ForgotPasswordRequest(email))
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                Result.failure(Exception(response.errorBody()?.string() ?: "Erreur mot de passe oublié"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun resetPassword(code: String, email: String, newPassword: String): Result<Unit> {
        return try {
            val response = apiService.resetPassword(ResetPasswordRequest(email, code, newPassword))
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                Result.failure(Exception(response.errorBody()?.string() ?: "Erreur réinitialisation"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override fun isLoggedIn(): Flow<Boolean> = sessionManager.isLoggedInFlow

    override fun getAuthToken(): Flow<String?> = sessionManager.authTokenFlow
}
