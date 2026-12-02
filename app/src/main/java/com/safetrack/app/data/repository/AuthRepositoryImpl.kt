package com.safetrack.app.data.repository

import com.safetrack.app.data.datastore.SessionManager
import com.safetrack.app.data.local.dao.AuditDao
import com.safetrack.app.data.local.dao.UserDao
import com.safetrack.app.data.local.entity.AuditEntity
import com.safetrack.app.data.local.entity.UserEntity
import com.safetrack.app.domain.model.LoginResult
import com.safetrack.app.domain.repository.AuthRepository
import com.safetrack.app.security.PasswordHasher
import com.safetrack.app.security.Totp
import com.safetrack.app.util.Constants
import com.safetrack.app.util.nowIso
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Authentification 100 % locale : les comptes sont stockés dans la base chiffrée du téléphone,
 * les mots de passe hachés (PBKDF2), la 2FA en TOTP. Aucun serveur n'est nécessaire.
 */
@Singleton
class AuthRepositoryImpl @Inject constructor(
    private val userDao: UserDao,
    private val auditDao: AuditDao,
    private val sessionManager: SessionManager
) : AuthRepository {

    private val emailRegex = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    override suspend fun login(email: String, password: String): Result<LoginResult> = withContext(Dispatchers.IO) {
        runCatching {
            val user = userDao.getByEmail(email.trim())
                ?: throw IllegalArgumentException("Aucun compte avec cet e-mail sur ce téléphone. Créez un compte.")
            checkNotLocked(user.id)
            if (!PasswordHasher.verify(password, user.sel, user.motDePasseHash)) {
                sessionManager.registerFailure(user.id)
                audit(user.id, "connexion_echec", "Mot de passe incorrect")
                throw IllegalArgumentException("Mot de passe incorrect")
            }
            sessionManager.clearFailures(user.id)
            if (user.deuxFacteursActif && user.secretTotp != null) {
                LoginResult.Requires2FA(user.email)
            } else {
                sessionManager.openSession(user.id)
                audit(user.id, "connexion", "Connexion réussie")
                LoginResult.Success(user.id)
            }
        }
    }

    override suspend fun register(
        nom: String,
        email: String,
        telephone: String,
        password: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanEmail = email.trim().lowercase()
            require(nom.isNotBlank()) { "Le nom est obligatoire" }
            require(emailRegex.matches(cleanEmail)) { "Adresse e-mail invalide" }
            require(password.length >= Constants.MIN_PASSWORD_LENGTH) {
                "Le mot de passe doit comporter au moins ${Constants.MIN_PASSWORD_LENGTH} caractères"
            }
            if (userDao.getByEmail(cleanEmail) != null) {
                throw IllegalArgumentException("Un compte existe déjà avec cet e-mail sur ce téléphone")
            }
            val salt = PasswordHasher.newSalt()
            val recovery = PasswordHasher.newRecoveryCode()
            val user = UserEntity(
                id = UUID.randomUUID().toString(),
                nom = nom.trim(),
                email = cleanEmail,
                telephone = telephone.trim().ifBlank { null },
                motDePasseHash = PasswordHasher.hash(password, salt),
                sel = salt,
                codeRecuperationHash = PasswordHasher.hash(PasswordHasher.normalizeRecoveryCode(recovery), salt),
                creeLe = nowIso()
            )
            userDao.insert(user)
            sessionManager.openSession(user.id)
            audit(user.id, "inscription", "Création du compte")
            recovery
        }
    }

    override suspend fun verifyTwoFactor(email: String, code: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val user = userDao.getByEmail(email) ?: throw IllegalArgumentException("Compte introuvable")
            val secret = user.secretTotp ?: throw IllegalStateException("2FA non configurée")
            checkNotLocked(user.id)
            if (!Totp.verify(secret, code)) {
                sessionManager.registerFailure(user.id)
                audit(user.id, "2fa_echec", "Code 2FA invalide")
                throw IllegalArgumentException("Code invalide ou expiré")
            }
            sessionManager.clearFailures(user.id)
            sessionManager.openSession(user.id)
            audit(user.id, "connexion", "Connexion réussie (2FA)")
            user.id
        }
    }

    override suspend fun verifyPassword(password: String): Boolean = withContext(Dispatchers.IO) {
        val user = sessionManager.getUserId()?.let { userDao.getById(it) } ?: return@withContext false
        PasswordHasher.verify(password, user.sel, user.motDePasseHash)
    }

    /** Bloque temporairement après trop d'essais ratés (anti force brute). */
    private fun checkNotLocked(userId: String) {
        val remaining = sessionManager.lockRemainingSeconds(userId)
        if (remaining > 0) {
            val text = if (remaining >= 60) "${(remaining + 59) / 60} min" else "$remaining s"
            throw IllegalStateException("Trop de tentatives. Réessayez dans $text.")
        }
    }

    override suspend fun resetPassword(
        email: String,
        recoveryCode: String,
        newPassword: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val user = userDao.getByEmail(email.trim()) ?: throw IllegalArgumentException("Aucun compte avec cet e-mail")
            checkNotLocked(user.id)
            val ok = PasswordHasher.verify(
                PasswordHasher.normalizeRecoveryCode(recoveryCode),
                user.sel,
                user.codeRecuperationHash
            )
            if (!ok) {
                sessionManager.registerFailure(user.id)
                audit(user.id, "reinit_echec", "Code de récupération invalide")
                throw IllegalArgumentException("Code de récupération invalide")
            }
            require(newPassword.length >= Constants.MIN_PASSWORD_LENGTH) {
                "Le mot de passe doit comporter au moins ${Constants.MIN_PASSWORD_LENGTH} caractères"
            }
            // Nouveau sel + nouveau code de récupération (l'ancien code est consommé)
            val salt = PasswordHasher.newSalt()
            val newRecovery = PasswordHasher.newRecoveryCode()
            userDao.update(
                user.copy(
                    sel = salt,
                    motDePasseHash = PasswordHasher.hash(newPassword, salt),
                    codeRecuperationHash = PasswordHasher.hash(PasswordHasher.normalizeRecoveryCode(newRecovery), salt)
                )
            )
            sessionManager.clearFailures(user.id)
            audit(user.id, "reinit_mdp", "Mot de passe réinitialisé avec le code de récupération")
            newRecovery
        }
    }

    override suspend fun logout() {
        sessionManager.getUserId()?.let { audit(it, "deconnexion", "Déconnexion") }
        sessionManager.clearSession()
    }

    override fun isLoggedIn(): Flow<Boolean> = sessionManager.userIdFlow.map { it != null }

    private suspend fun audit(userId: String, action: String, details: String) {
        try {
            auditDao.insert(AuditEntity(UUID.randomUUID().toString(), userId, action, details, nowIso()))
        } catch (_: Exception) {}
    }
}
