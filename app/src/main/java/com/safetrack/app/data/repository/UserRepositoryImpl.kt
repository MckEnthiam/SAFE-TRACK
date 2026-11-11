package com.safetrack.app.data.repository

import com.safetrack.app.data.remote.SafeTrackApiService
import com.safetrack.app.data.remote.dto.ConsentRequest
import com.safetrack.app.data.remote.dto.UpdateProfileRequest
import com.safetrack.app.domain.model.User
import com.safetrack.app.domain.repository.UserRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UserRepositoryImpl @Inject constructor(
    private val apiService: SafeTrackApiService
) : UserRepository {

    private val _cachedUser = MutableStateFlow<User?>(null)

    override suspend fun getProfile(): Result<User> {
        return try {
            val response = apiService.getProfile()
            if (response.isSuccessful && response.body() != null) {
                val dto = response.body()!!
                val user = User(
                    id = dto.id,
                    nom = dto.nom,
                    email = dto.email,
                    telephone = dto.telephone,
                    role = dto.role,
                    deuxFacteursActif = dto.deuxFacteursActif,
                    emailVerifie = dto.emailVerifie,
                    consentementLocalisation = dto.consentementLocalisation,
                    consentementMicro = dto.consentementMicro
                )
                _cachedUser.value = user
                Result.success(user)
            } else {
                Result.failure(Exception(response.errorBody()?.string() ?: "Erreur profil"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun updateProfile(nom: String, telephone: String?): Result<User> {
        return try {
            val response = apiService.updateProfile(UpdateProfileRequest(nom, telephone))
            if (response.isSuccessful && response.body() != null) {
                val dto = response.body()!!
                val user = User(
                    id = dto.id,
                    nom = dto.nom,
                    email = dto.email,
                    telephone = dto.telephone,
                    role = dto.role,
                    deuxFacteursActif = dto.deuxFacteursActif,
                    emailVerifie = dto.emailVerifie,
                    consentementLocalisation = dto.consentementLocalisation,
                    consentementMicro = dto.consentementMicro
                )
                _cachedUser.value = user
                Result.success(user)
            } else {
                Result.failure(Exception(response.errorBody()?.string() ?: "Erreur mise à jour"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun updateConsent(localisation: Boolean, micro: Boolean): Result<Unit> {
        return try {
            val response = apiService.updateConsent(ConsentRequest(localisation, micro))
            if (response.isSuccessful) {
                _cachedUser.value = _cachedUser.value?.copy(
                    consentementLocalisation = localisation,
                    consentementMicro = micro
                )
                Result.success(Unit)
            } else {
                Result.failure(Exception(response.errorBody()?.string() ?: "Erreur consentement"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun exportData(): Result<ByteArray> {
        return try {
            val response = apiService.exportData()
            if (response.isSuccessful && response.body() != null) {
                Result.success(response.body()!!.bytes())
            } else {
                Result.failure(Exception("Erreur export"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun deleteAccount(password: String): Result<Unit> {
        return try {
            val response = apiService.deleteAccount(mapOf("mot_de_passe" to password))
            if (response.isSuccessful) {
                _cachedUser.value = null
                Result.success(Unit)
            } else {
                Result.failure(Exception(response.errorBody()?.string() ?: "Erreur suppression"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun enable2FA(): Result<String> {
        return try {
            val response = apiService.enable2FA()
            if (response.isSuccessful) {
                Result.success(response.body()?.get("secret") ?: "")
            } else {
                Result.failure(Exception(response.errorBody()?.string() ?: "Erreur 2FA"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun disable2FA(code: String): Result<Unit> {
        return try {
            val response = apiService.disable2FA(mapOf("code" to code))
            if (response.isSuccessful) {
                _cachedUser.value = _cachedUser.value?.copy(deuxFacteursActif = false)
                Result.success(Unit)
            } else {
                Result.failure(Exception(response.errorBody()?.string() ?: "Erreur désactivation 2FA"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override fun getCachedUser(): Flow<User?> = _cachedUser.asStateFlow()
}
