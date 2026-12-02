package com.gymapp.core.datastore

import android.content.Context
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import com.gymapp.BuildConfig
import com.gymapp.core.designsystem.AppThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.GeneralSecurityException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.secureAuthDataStore: DataStore<Preferences> by preferencesDataStore(name = "apex_secure_auth")
private val Context.appPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "apex_app_prefs")

data class AuthTokens(
    val accessToken: String,
    val refreshToken: String,
)

/**
 * Encrypts JWT access and refresh tokens with Google Tink AEAD (AES-256-GCM)
 * backed by Android Keystore before persisting into Jetpack DataStore.
 */
@Singleton
class SecureTokenStorage @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private companion object {
        const val KEYSET_NAME = "apex_auth_keyset"
        const val PREF_FILE = "apex_tink_keyset_prefs"
        const val MASTER_KEY_URI = "android-keystore://apex_muscle_master_key"
        val ASSOCIATED_DATA = "apexmuscle.auth.tokens.v1".toByteArray(Charsets.UTF_8)

        val KEY_ACCESS = stringPreferencesKey("enc_access_token")
        val KEY_REFRESH = stringPreferencesKey("enc_refresh_token")
    }

    private val aead: Aead by lazy {
        AeadConfig.register()
        AndroidKeysetManager.Builder()
            .withSharedPref(context, KEYSET_NAME, PREF_FILE)
            .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
            .withMasterKeyUri(MASTER_KEY_URI)
            .build()
            .keysetHandle
            .getPrimitive(RegistryConfiguration.get(), Aead::class.java)
    }

    val isLoggedInFlow: Flow<Boolean> = context.secureAuthDataStore.data.map { prefs ->
        prefs[KEY_ACCESS] != null && prefs[KEY_REFRESH] != null
    }

    suspend fun saveTokens(accessToken: String, refreshToken: String) {
        val encAccess = encrypt(accessToken)
        val encRefresh = encrypt(refreshToken)
        context.secureAuthDataStore.edit { prefs ->
            prefs[KEY_ACCESS] = encAccess
            prefs[KEY_REFRESH] = encRefresh
        }
    }

    suspend fun getTokens(): AuthTokens? {
        val prefs = context.secureAuthDataStore.data.first()
        val encAccess = prefs[KEY_ACCESS] ?: return null
        val encRefresh = prefs[KEY_REFRESH] ?: return null
        return try {
            AuthTokens(
                accessToken = decrypt(encAccess),
                refreshToken = decrypt(encRefresh),
            )
        } catch (_: GeneralSecurityException) {
            clearTokens()
            null
        } catch (_: IllegalArgumentException) {
            clearTokens()
            null
        }
    }

    suspend fun clearTokens() {
        context.secureAuthDataStore.edit { it.clear() }
    }

    private fun encrypt(plainText: String): String {
        val cipherBytes = aead.encrypt(plainText.toByteArray(Charsets.UTF_8), ASSOCIATED_DATA)
        return Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
    }

    private fun decrypt(cipherText: String): String {
        val cipherBytes = Base64.decode(cipherText, Base64.NO_WRAP)
        val plainBytes = aead.decrypt(cipherBytes, ASSOCIATED_DATA)
        return String(plainBytes, Charsets.UTF_8)
    }
}

@Singleton
class AppPreferencesStorage @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val keyDarkTheme = booleanPreferencesKey("dark_theme_enabled")
    private val keyThemeMode = stringPreferencesKey("app_theme_mode")
    private val keyDebugServerUrl = stringPreferencesKey("debug_server_url")

    val themeModeFlow: Flow<AppThemeMode> = context.appPrefsDataStore.data.map { prefs ->
        AppThemeMode.fromStorage(prefs[keyThemeMode], prefs[keyDarkTheme])
    }

    val debugServerUrlFlow: Flow<String> = context.appPrefsDataStore.data.map { prefs ->
        prefs[keyDebugServerUrl] ?: BuildConfig.API_BASE_URL
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.appPrefsDataStore.edit { prefs ->
            prefs[keyThemeMode] = mode.storageKey
            prefs[keyDarkTheme] = (mode != AppThemeMode.LIGHT)
        }
    }

    suspend fun setDebugServerUrl(url: String) {
        val trimmed = url.trim()
        val normalized = if (trimmed.endsWith("/")) trimmed else "$trimmed/"
        context.appPrefsDataStore.edit { prefs ->
            prefs[keyDebugServerUrl] = normalized
        }
    }
}
