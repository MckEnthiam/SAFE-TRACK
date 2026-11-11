package com.safetrack.app.data.datastore

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys
import com.safetrack.app.util.Constants
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SessionManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val sharedPreferences: SharedPreferences = try {
        val masterKeyAlias = MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC)
        EncryptedSharedPreferences.create(
            Constants.PREFS_NAME,
            masterKeyAlias,
            context,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } catch (_: Exception) {
        // Fallback for emulator, test devices or keystore issues
        context.getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val _authTokenFlow = MutableStateFlow(getAuthToken())
    val authTokenFlow: Flow<String?> = _authTokenFlow.asStateFlow()

    private val _isLoggedInFlow = MutableStateFlow(getAuthToken() != null)
    val isLoggedInFlow: Flow<Boolean> = _isLoggedInFlow.asStateFlow()

    private val _serverUrlFlow = MutableStateFlow(getServerUrl())
    val serverUrlFlow: Flow<String> = _serverUrlFlow.asStateFlow()

    fun saveTokens(accessToken: String, refreshToken: String, userId: String) {
        sharedPreferences.edit()
            .putString(Constants.KEY_AUTH_TOKEN, accessToken)
            .putString(Constants.KEY_REFRESH_TOKEN, refreshToken)
            .putString(Constants.KEY_USER_ID, userId)
            .apply()

        _authTokenFlow.value = accessToken
        _isLoggedInFlow.value = true
    }

    fun getAuthToken(): String? {
        return sharedPreferences.getString(Constants.KEY_AUTH_TOKEN, null)
    }

    fun getRefreshToken(): String? {
        return sharedPreferences.getString(Constants.KEY_REFRESH_TOKEN, null)
    }

    fun getUserId(): String? {
        return sharedPreferences.getString(Constants.KEY_USER_ID, null)
    }

    fun getServerUrl(): String {
        return sharedPreferences.getString(Constants.KEY_API_URL, Constants.BASE_URL_DEFAULT)
            ?: Constants.BASE_URL_DEFAULT
    }

    fun setServerUrl(url: String) {
        sharedPreferences.edit()
            .putString(Constants.KEY_API_URL, url)
            .apply()
        _serverUrlFlow.value = url
    }

    fun clearSession() {
        sharedPreferences.edit()
            .remove(Constants.KEY_AUTH_TOKEN)
            .remove(Constants.KEY_REFRESH_TOKEN)
            .remove(Constants.KEY_USER_ID)
            .apply()

        _authTokenFlow.value = null
        _isLoggedInFlow.value = false
    }
}
