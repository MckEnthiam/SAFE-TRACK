package com.safetrack.app.data.repository

import android.content.Context
import com.safetrack.app.data.datastore.SessionManager
import com.safetrack.app.data.local.AppDatabase
import com.safetrack.app.data.local.entity.AuditEntity
import com.safetrack.app.data.local.toDomain
import com.safetrack.app.domain.model.TwoFactorSetup
import com.safetrack.app.domain.model.User
import com.safetrack.app.domain.repository.UserRepository
import com.safetrack.app.security.PasswordHasher
import com.safetrack.app.security.Totp
import com.safetrack.app.util.nowIso
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UserRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: AppDatabase,
    private val sessionManager: SessionManager
) : UserRepository {

    private val userDao = db.userDao()

    private fun requireUserId(): String =
        sessionManager.getUserId() ?: throw IllegalStateException("Session expirée, reconnectez-vous")

    override suspend fun getProfile(): Result<User> = withContext(Dispatchers.IO) {
        runCatching {
            userDao.getById(requireUserId())?.toDomain() ?: throw IllegalStateException("Profil introuvable")
        }
    }

    override suspend fun updateProfile(nom: String, telephone: String?): Result<User> = withContext(Dispatchers.IO) {
        runCatching {
            require(nom.isNotBlank()) { "Le nom est obligatoire" }
            val user = userDao.getById(requireUserId()) ?: throw IllegalStateException("Profil introuvable")
            val updated = user.copy(nom = nom.trim(), telephone = telephone?.trim()?.ifBlank { null })
            userDao.update(updated)
            updated.toDomain()
        }
    }

    override suspend fun updateConsent(localisation: Boolean, micro: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val user = userDao.getById(requireUserId()) ?: throw IllegalStateException("Profil introuvable")
            userDao.update(user.copy(consentementLocalisation = localisation, consentementMicro = micro))
            audit(user.id, "consentements", "Localisation=$localisation, Micro=$micro")
        }
    }

    override suspend fun exportData(): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val userId = requireUserId()
            val user = userDao.getById(userId) ?: throw IllegalStateException("Profil introuvable")
            val root = JSONObject()
            root.put("export_genere_le", nowIso())
            root.put("utilisateur", JSONObject().apply {
                put("id", user.id); put("nom", user.nom); put("email", user.email)
                put("telephone", user.telephone ?: JSONObject.NULL)
                put("deux_facteurs_actif", user.deuxFacteursActif)
                put("consentement_localisation", user.consentementLocalisation)
                put("consentement_micro", user.consentementMicro)
                put("cree_le", user.creeLe)
            })
            root.put("contacts", JSONArray().apply {
                db.contactDao().getForUser(userId).forEach { c ->
                    put(JSONObject().apply {
                        put("nom", c.nom); put("telephone", c.telephone); put("statut", c.statut)
                        put("droit_alertes", c.droitAlertes); put("droit_position", c.droitPosition)
                        put("droit_preuves", c.droitPreuves)
                    })
                }
            })
            root.put("trackers", JSONArray().apply {
                db.trackerDao().getForUser(userId).forEach { t ->
                    put(JSONObject().apply {
                        put("nom", t.nom); put("type_signal", t.typeSignal); put("statut", t.statut)
                        put("arme", t.arme); put("latitude", t.latitude ?: JSONObject.NULL)
                        put("longitude", t.longitude ?: JSONObject.NULL)
                    })
                }
            })
            root.put("alertes", JSONArray().apply {
                db.alertDao().getForUser(userId).forEach { a ->
                    put(JSONObject().apply {
                        put("id", a.id); put("type", a.type); put("mode", a.modeDeclenchement)
                        put("statut", a.statut); put("debut", a.dateDebut); put("fin", a.dateFin ?: JSONObject.NULL)
                        put("positions", JSONArray().apply {
                            db.positionDao().getForAlert(a.id).forEach { p ->
                                put(JSONObject().apply {
                                    put("lat", p.latitude); put("lon", p.longitude)
                                    put("precision", p.precision ?: JSONObject.NULL); put("horodatage", p.horodatage)
                                })
                            }
                        })
                        put("preuves", JSONArray().apply {
                            db.evidenceDao().getForAlert(a.id).forEach { e ->
                                put(JSONObject().apply {
                                    put("type", e.type); put("sha256", e.hashIntegrite)
                                    put("chiffree", e.estChiffree); put("algorithme", e.algorithme)
                                    put("cree_le", e.creeLe)
                                })
                            }
                        })
                        put("notifications", JSONArray().apply {
                            db.notificationDao().getForAlert(a.id).forEach { n ->
                                put(JSONObject().apply {
                                    put("contact", n.contactNom); put("type", n.type)
                                    put("canal", n.canal); put("statut", n.statut); put("date", n.envoyeeLe)
                                })
                            }
                        })
                    })
                }
            })
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, "safetrack_mes_donnees.json")
            file.writeText(root.toString(2))
            audit(userId, "export_donnees", "Export de mes données personnelles")
            file
        }
    }

    override suspend fun deleteAccount(password: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val userId = requireUserId()
            val user = userDao.getById(userId) ?: throw IllegalStateException("Profil introuvable")
            if (!PasswordHasher.verify(password, user.sel, user.motDePasseHash)) {
                throw IllegalArgumentException("Mot de passe incorrect")
            }
            // Suppression des fichiers de preuves
            db.alertDao().getForUser(userId).forEach { a ->
                File(context.filesDir, "audio_evidence/${a.id}").deleteRecursively()
            }
            db.auditDao().deleteForUser(userId)
            userDao.delete(userId) // cascade : contacts, trackers, alertes, positions, preuves, notifications
            sessionManager.clearSession()
        }
    }

    override suspend fun prepare2FA(): Result<TwoFactorSetup> = withContext(Dispatchers.IO) {
        runCatching {
            val user = userDao.getById(requireUserId()) ?: throw IllegalStateException("Profil introuvable")
            val secret = Totp.newSecret()
            TwoFactorSetup(secret, Totp.otpAuthUri(secret, user.email))
        }
    }

    override suspend fun confirm2FA(secret: String, code: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val user = userDao.getById(requireUserId()) ?: throw IllegalStateException("Profil introuvable")
            if (!Totp.verify(secret, code)) throw IllegalArgumentException("Code invalide. Vérifiez l'heure du téléphone et réessayez.")
            userDao.update(user.copy(deuxFacteursActif = true, secretTotp = secret))
            audit(user.id, "2fa_activee", "Authentification à deux facteurs activée")
        }
    }

    override suspend fun disable2FA(code: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val user = userDao.getById(requireUserId()) ?: throw IllegalStateException("Profil introuvable")
            val secret = user.secretTotp
            if (secret != null && !Totp.verify(secret, code)) throw IllegalArgumentException("Code invalide")
            userDao.update(user.copy(deuxFacteursActif = false, secretTotp = null))
            audit(user.id, "2fa_desactivee", "Authentification à deux facteurs désactivée")
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeUser(): Flow<User?> = sessionManager.userIdFlow.flatMapLatest { id ->
        if (id == null) flowOf(null) else userDao.observeById(id).map { it?.toDomain() }
    }

    private suspend fun audit(userId: String, action: String, details: String) {
        try {
            db.auditDao().insert(AuditEntity(UUID.randomUUID().toString(), userId, action, details, nowIso()))
        } catch (_: Exception) {}
    }
}
