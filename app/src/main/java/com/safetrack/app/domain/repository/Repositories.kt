package com.safetrack.app.domain.repository

import com.safetrack.app.domain.model.*
import kotlinx.coroutines.flow.Flow

interface AuthRepository {
    suspend fun login(email: String, password: String): Result<AuthTokens>
    suspend fun register(nom: String, email: String, telephone: String, password: String): Result<String>
    suspend fun verifyOtp(email: String, code: String, type: String): Result<AuthTokens>
    suspend fun refreshToken(): Result<AuthTokens>
    suspend fun logout()
    suspend fun forgotPassword(email: String): Result<Unit>
    suspend fun resetPassword(code: String, email: String, newPassword: String): Result<Unit>
    fun isLoggedIn(): Flow<Boolean>
    fun getAuthToken(): Flow<String?>
}

interface UserRepository {
    suspend fun getProfile(): Result<User>
    suspend fun updateProfile(nom: String, telephone: String?): Result<User>
    suspend fun updateConsent(localisation: Boolean, micro: Boolean): Result<Unit>
    suspend fun exportData(): Result<ByteArray>
    suspend fun deleteAccount(password: String): Result<Unit>
    suspend fun enable2FA(): Result<String>
    suspend fun disable2FA(code: String): Result<Unit>
    fun getCachedUser(): Flow<User?>
}

interface ContactRepository {
    suspend fun getContacts(): Result<List<Contact>>
    suspend fun addContact(nom: String, telephone: String, droits: ContactDroits): Result<Contact>
    suspend fun updateContact(id: String, nom: String, droits: ContactDroits): Result<Contact>
    suspend fun revokeContact(id: String): Result<Unit>
    suspend fun getProtectedUsers(): Result<List<User>>
    fun observeContacts(): Flow<List<Contact>>
}

data class ContactDroits(
    val alertes: Boolean = true,
    val position: Boolean = true,
    val preuves: Boolean = false
)

interface AlertRepository {
    suspend fun startAlert(type: String): Result<Alert>
    suspend fun endAlert(alertId: String): Result<Alert>
    suspend fun getAlerts(): Result<List<Alert>>
    suspend fun getAlertDetail(alertId: String): Result<AlertDetail>
    suspend fun sendPosition(alertId: String, lat: Double, lon: Double, accuracy: Double?): Result<Unit>
    fun observeActiveAlert(): Flow<Alert?>
}

interface TrackerRepository {
    suspend fun getTrackers(): Result<List<Tracker>>
    suspend fun addTracker(nom: String, type: String): Result<Tracker>
    suspend fun updateTracker(id: String, nom: String, type: String): Result<Tracker>
    suspend fun deleteTracker(id: String): Result<Unit>
    suspend fun armTracker(id: String, ancLat: Double, ancLon: Double, rayon: Double): Result<Tracker>
    suspend fun disarmTracker(id: String): Result<Tracker>
    suspend fun simulatePosition(trackerId: String, lat: Double, lon: Double): Result<Unit>
    fun observeTrackers(): Flow<List<Tracker>>
}
