package com.safetrack.app.data.repository

import com.safetrack.app.data.datastore.SessionManager
import com.safetrack.app.data.local.dao.ContactDao
import com.safetrack.app.data.local.entity.ContactEntity
import com.safetrack.app.data.local.toDomain
import com.safetrack.app.domain.model.Contact
import com.safetrack.app.domain.repository.ContactDroits
import com.safetrack.app.domain.repository.ContactRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ContactRepositoryImpl @Inject constructor(
    private val contactDao: ContactDao,
    private val sessionManager: SessionManager
) : ContactRepository {

    private fun requireUserId(): String =
        sessionManager.getUserId() ?: throw IllegalStateException("Session expirée, reconnectez-vous")

    private fun validatePhone(telephone: String): String {
        val clean = telephone.trim().filter { it.isDigit() || it == '+' }
        require(clean.count { it.isDigit() } >= 6) { "Numéro de téléphone invalide" }
        return clean
    }

    override suspend fun getContacts(): Result<List<Contact>> = withContext(Dispatchers.IO) {
        runCatching { contactDao.getForUser(requireUserId()).map { it.toDomain() } }
    }

    override suspend fun addContact(nom: String, telephone: String, droits: ContactDroits): Result<Contact> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(nom.isNotBlank()) { "Le nom est obligatoire" }
                val entity = ContactEntity(
                    id = UUID.randomUUID().toString(),
                    utilisateurId = requireUserId(),
                    nom = nom.trim(),
                    telephone = validatePhone(telephone),
                    statut = "actif",
                    droitAlertes = droits.alertes,
                    droitPosition = droits.position,
                    droitPreuves = droits.preuves
                )
                contactDao.upsert(entity)
                entity.toDomain()
            }
        }

    override suspend fun updateContact(
        id: String,
        nom: String,
        telephone: String,
        droits: ContactDroits
    ): Result<Contact> = withContext(Dispatchers.IO) {
        runCatching {
            require(nom.isNotBlank()) { "Le nom est obligatoire" }
            val current = contactDao.getById(id) ?: throw IllegalArgumentException("Contact introuvable")
            val updated = current.copy(
                nom = nom.trim(),
                telephone = validatePhone(telephone),
                droitAlertes = droits.alertes,
                droitPosition = droits.position,
                droitPreuves = droits.preuves
            )
            contactDao.upsert(updated)
            updated.toDomain()
        }
    }

    override suspend fun deleteContact(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching { contactDao.delete(id) }
    }

    override suspend fun setContactStatus(id: String, statut: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val current = contactDao.getById(id) ?: throw IllegalArgumentException("Contact introuvable")
            contactDao.upsert(current.copy(statut = statut))
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeContacts(): Flow<List<Contact>> = sessionManager.userIdFlow.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else contactDao.observeForUser(id).map { list -> list.map { it.toDomain() } }
    }
}
