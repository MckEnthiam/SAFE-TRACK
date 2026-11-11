package com.safetrack.app.data.repository

import com.safetrack.app.data.remote.SafeTrackApiService
import com.safetrack.app.data.remote.dto.ContactRequest
import com.safetrack.app.domain.model.Contact
import com.safetrack.app.domain.model.User
import com.safetrack.app.domain.repository.ContactDroits
import com.safetrack.app.domain.repository.ContactRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ContactRepositoryImpl @Inject constructor(
    private val apiService: SafeTrackApiService
) : ContactRepository {

    private val _contacts = MutableStateFlow<List<Contact>>(emptyList())

    override suspend fun getContacts(): Result<List<Contact>> {
        return try {
            val response = apiService.getContacts()
            if (response.isSuccessful && response.body() != null) {
                val list = response.body()!!.map { dto ->
                    Contact(
                        id = dto.id,
                        nom = dto.nom,
                        telephone = dto.telephone,
                        statut = dto.statut,
                        droitAlertes = dto.droitAlertes,
                        droitPosition = dto.droitPosition,
                        droitPreuves = dto.droitPreuves
                    )
                }
                _contacts.value = list
                Result.success(list)
            } else {
                Result.failure(Exception(response.errorBody()?.string() ?: "Erreur contacts"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun addContact(
        nom: String,
        telephone: String,
        droits: ContactDroits
    ): Result<Contact> {
        return try {
            val request = ContactRequest(
                nom = nom,
                telephone = telephone,
                droitAlertes = droits.alertes,
                droitPosition = droits.position,
                droitPreuves = droits.preuves
            )
            val response = apiService.addContact(request)
            if (response.isSuccessful && response.body() != null) {
                val dto = response.body()!!
                val contact = Contact(
                    id = dto.id,
                    nom = dto.nom,
                    telephone = dto.telephone,
                    statut = dto.statut,
                    droitAlertes = dto.droitAlertes,
                    droitPosition = dto.droitPosition,
                    droitPreuves = dto.droitPreuves
                )
                _contacts.value = _contacts.value + contact
                Result.success(contact)
            } else {
                Result.failure(Exception(response.errorBody()?.string() ?: "Erreur ajout contact"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun updateContact(
        id: String,
        nom: String,
        droits: ContactDroits
    ): Result<Contact> {
        return try {
            val current = _contacts.value.find { it.id == id }
            val request = ContactRequest(
                nom = nom,
                telephone = current?.telephone ?: "",
                droitAlertes = droits.alertes,
                droitPosition = droits.position,
                droitPreuves = droits.preuves
            )
            val response = apiService.updateContact(id, request)
            if (response.isSuccessful && response.body() != null) {
                val dto = response.body()!!
                val contact = Contact(
                    id = dto.id,
                    nom = dto.nom,
                    telephone = dto.telephone,
                    statut = dto.statut,
                    droitAlertes = dto.droitAlertes,
                    droitPosition = dto.droitPosition,
                    droitPreuves = dto.droitPreuves
                )
                _contacts.value = _contacts.value.map { if (it.id == id) contact else it }
                Result.success(contact)
            } else {
                Result.failure(Exception(response.errorBody()?.string() ?: "Erreur modification contact"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun revokeContact(id: String): Result<Unit> {
        return try {
            val response = apiService.revokeContact(id)
            if (response.isSuccessful) {
                _contacts.value = _contacts.value.filter { it.id != id }
                Result.success(Unit)
            } else {
                Result.failure(Exception(response.errorBody()?.string() ?: "Erreur révocation"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getProtectedUsers(): Result<List<User>> {
        return try {
            val response = apiService.getProtectedUsers()
            if (response.isSuccessful && response.body() != null) {
                val users = response.body()!!.map { dto ->
                    User(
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
                }
                Result.success(users)
            } else {
                Result.failure(Exception(response.errorBody()?.string() ?: "Erreur liste protégés"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override fun observeContacts(): Flow<List<Contact>> = _contacts.asStateFlow()
}
