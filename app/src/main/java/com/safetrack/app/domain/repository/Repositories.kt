package com.safetrack.app.domain.repository

import com.safetrack.app.domain.model.*
import kotlinx.coroutines.flow.Flow
import java.io.File

interface AuthRepository {
    suspend fun login(email: String, password: String): Result<LoginResult>
    /** Crée le compte local et retourne le code de récupération (affiché une seule fois). */
    suspend fun register(nom: String, email: String, telephone: String, password: String): Result<String>
    suspend fun verifyTwoFactor(email: String, code: String): Result<String>
    suspend fun verifyPassword(password: String): Boolean
    suspend fun resetPassword(email: String, recoveryCode: String, newPassword: String): Result<String>
    suspend fun logout()
    fun isLoggedIn(): Flow<Boolean>
}

interface UserRepository {
    suspend fun getProfile(): Result<User>
    suspend fun updateProfile(nom: String, telephone: String?): Result<User>
    suspend fun updateConsent(localisation: Boolean, micro: Boolean): Result<Unit>
    suspend fun exportData(): Result<File>
    suspend fun deleteAccount(password: String): Result<Unit>
    suspend fun prepare2FA(): Result<TwoFactorSetup>
    suspend fun confirm2FA(secret: String, code: String): Result<Unit>
    suspend fun disable2FA(code: String): Result<Unit>
    fun observeUser(): Flow<User?>
}

interface ContactRepository {
    suspend fun getContacts(): Result<List<Contact>>
    suspend fun addContact(nom: String, telephone: String, droits: ContactDroits): Result<Contact>
    suspend fun updateContact(id: String, nom: String, telephone: String, droits: ContactDroits): Result<Contact>
    suspend fun deleteContact(id: String): Result<Unit>
    suspend fun setContactStatus(id: String, statut: String): Result<Unit>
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
    fun observeAlertDetail(alertId: String): Flow<AlertDetail?>
    fun observeActiveAlert(): Flow<Alert?>
    fun observeAlerts(): Flow<List<Alert>>
}

interface TrackerRepository {
    suspend fun getTrackers(): Result<List<Tracker>>
    suspend fun addTracker(nom: String, type: String): Result<Tracker>
    suspend fun updateTracker(id: String, nom: String, type: String): Result<Tracker>
    suspend fun deleteTracker(id: String): Result<Unit>
    suspend fun armTracker(id: String, ancLat: Double, ancLon: Double, rayon: Double): Result<Tracker>
    suspend fun disarmTracker(id: String): Result<Tracker>
    /** Enregistre une nouvelle position du tracker et déclenche une alerte si elle sort de sa zone. */
    suspend fun reportPosition(trackerId: String, lat: Double, lon: Double): Result<Boolean>
    /** Associe (ou dissocie avec null) un détecteur Bluetooth au tracker. */
    suspend fun linkBluetooth(trackerId: String, address: String?): Result<Tracker>
    /** Le détecteur Bluetooth vient d'être capté : l'objet est près du téléphone, à cette position. */
    suspend fun reportBluetoothSeen(trackerId: String, lat: Double?, lon: Double?)
    /** Le détecteur Bluetooth n'est plus capté. Retourne true si une alerte a été déclenchée. */
    suspend fun reportBluetoothLost(trackerId: String): Boolean
    fun observeTrackers(): Flow<List<Tracker>>
}
