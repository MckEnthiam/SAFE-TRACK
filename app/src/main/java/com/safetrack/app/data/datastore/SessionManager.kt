package com.safetrack.app.data.datastore

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys
import com.safetrack.app.security.toHex
import com.safetrack.app.util.Constants
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Session locale et préférences, stockées dans des SharedPreferences chiffrées
 * (clé maître dans l'Android Keystore).
 */
@Singleton
class SessionManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val prefs: SharedPreferences = openPrefs()

    private fun openPrefs(): SharedPreferences {
        // Le Keystore peut échouer de façon transitoire juste après le démarrage : on réessaie.
        repeat(3) { attempt ->
            try {
                val masterKeyAlias = MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC)
                return EncryptedSharedPreferences.create(
                    Constants.PREFS_NAME,
                    masterKeyAlias,
                    context,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
            } catch (e: Exception) {
                android.util.Log.w("SafeTrack", "Préférences chiffrées indisponibles (essai ${attempt + 1})", e)
                try { Thread.sleep(150L * (attempt + 1)) } catch (_: InterruptedException) {}
            }
        }
        // Dernier recours : Keystore durablement indisponible sur cet appareil
        return context.getSharedPreferences(Constants.PREFS_NAME + "_fallback", Context.MODE_PRIVATE)
    }

    private val _userIdFlow = MutableStateFlow(getUserId())
    val userIdFlow: StateFlow<String?> = _userIdFlow.asStateFlow()

    fun getUserId(): String? = prefs.getString(Constants.KEY_USER_ID, null)

    fun isLoggedIn(): Boolean = getUserId() != null

    fun openSession(userId: String) {
        prefs.edit().putString(Constants.KEY_USER_ID, userId).apply()
        _userIdFlow.value = userId
    }

    fun clearSession() {
        prefs.edit().remove(Constants.KEY_USER_ID).apply()
        _userIdFlow.value = null
    }

    /** Phrase de passe (256 bits aléatoires) de la base SQLCipher, générée au premier lancement. */
    @Synchronized
    fun getOrCreateDatabaseKey(): ByteArray {
        val existing = prefs.getString(Constants.KEY_DB_PASSPHRASE, null)
        if (existing != null) return existing.toByteArray(Charsets.UTF_8)
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        val passphrase = bytes.toHex()
        prefs.edit().putString(Constants.KEY_DB_PASSPHRASE, passphrase).commit()
        return passphrase.toByteArray(Charsets.UTF_8)
    }

    var shakeDetectionEnabled: Boolean
        get() = prefs.getBoolean(Constants.KEY_SHAKE_ENABLED, true)
        set(value) { prefs.edit().putBoolean(Constants.KEY_SHAKE_ENABLED, value).apply() }

    var fallDetectionEnabled: Boolean
        get() = prefs.getBoolean(Constants.KEY_FALL_ENABLED, true)
        set(value) { prefs.edit().putBoolean(Constants.KEY_FALL_ENABLED, value).apply() }

    /** Intervalle minimal entre deux SMS de mise à jour de position pendant une alerte. */
    var smsUpdateIntervalMinutes: Int
        get() = prefs.getInt(Constants.KEY_SMS_INTERVAL, Constants.DEFAULT_SMS_UPDATE_MINUTES)
        set(value) { prefs.edit().putInt(Constants.KEY_SMS_INTERVAL, value.coerceIn(1, 60)).apply() }

    /** Protection en arrière-plan : détection secousse/chute et suivi Bluetooth même écran éteint. */
    var guardEnabled: Boolean
        get() = prefs.getBoolean(Constants.KEY_GUARD_ENABLED, false)
        set(value) { prefs.edit().putBoolean(Constants.KEY_GUARD_ENABLED, value).apply() }

    /** Effets sonores (décompte, déclenchement, fin d'alerte). */
    var soundEffectsEnabled: Boolean
        get() = prefs.getBoolean(Constants.KEY_SOUND_EFFECTS, true)
        set(value) { prefs.edit().putBoolean(Constants.KEY_SOUND_EFFECTS, value).apply() }

    /** Numéro des secours proposé pendant une alerte (117 = police au Togo). */
    var emergencyNumber: String
        get() = prefs.getString(Constants.KEY_EMERGENCY_NUMBER, Constants.DEFAULT_EMERGENCY_NUMBER)
            ?: Constants.DEFAULT_EMERGENCY_NUMBER
        set(value) {
            val clean = value.filter { it.isDigit() || it == '+' }.take(16)
            prefs.edit().putString(Constants.KEY_EMERGENCY_NUMBER, clean.ifBlank { Constants.DEFAULT_EMERGENCY_NUMBER }).apply()
        }

    // --- Protection contre les essais répétés (mot de passe, code 2FA, code de récupération) ---

    /** Secondes restantes avant de pouvoir réessayer, 0 si aucun blocage. */
    fun lockRemainingSeconds(key: String): Long {
        val until = prefs.getLong(Constants.KEY_LOCK_UNTIL + key, 0L)
        return ((until - System.currentTimeMillis() + 999) / 1000).coerceAtLeast(0)
    }

    /** Enregistre un échec ; au-delà de 5, bloque avec un délai qui double (30 s … 15 min). */
    fun registerFailure(key: String) {
        val failures = prefs.getInt(Constants.KEY_FAILURES + key, 0) + 1
        val editor = prefs.edit().putInt(Constants.KEY_FAILURES + key, failures)
        if (failures >= Constants.MAX_FAILED_ATTEMPTS) {
            val steps = (failures - Constants.MAX_FAILED_ATTEMPTS).coerceAtMost(5)
            val delayMs = (30_000L shl steps).coerceAtMost(15 * 60_000L)
            editor.putLong(Constants.KEY_LOCK_UNTIL + key, System.currentTimeMillis() + delayMs)
        }
        editor.apply()
    }

    fun clearFailures(key: String) {
        prefs.edit().remove(Constants.KEY_FAILURES + key).remove(Constants.KEY_LOCK_UNTIL + key).apply()
    }

    var consentDone: Boolean
        get() = prefs.getBoolean(Constants.KEY_CONSENT_DONE + (getUserId() ?: ""), false)
        set(value) { prefs.edit().putBoolean(Constants.KEY_CONSENT_DONE + (getUserId() ?: ""), value).apply() }
}
