package com.asiradnan.asirtasks.auth.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map


// Modular Tip: This extension is private so it doesn't leak outside this file
private val Context.dataStore by preferencesDataStore(name = "auth_prefs")

interface TokenManager {
    val accessToken: Flow<String?>
    val refreshToken: Flow<String?>
    suspend fun saveTokens(accessToken: String, refreshToken: String?)
    suspend fun clearTokens()
}

class DataStoreTokenManager(
    private val context: Context,
    private val cipher: TokenCipher = AndroidKeystoreTokenCipher()
) : TokenManager {
    private val accessTokenKey = stringPreferencesKey("access_token")
    private val refreshTokenKey = stringPreferencesKey("refresh_token")

    override val accessToken: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[accessTokenKey]?.let { cipher.decrypt(it) }
    }
    override val refreshToken: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[refreshTokenKey]?.let { cipher.decrypt(it) }
    }

    override suspend fun saveTokens(accessToken: String, refreshToken: String?) {
        val encryptedAccess = cipher.encrypt(accessToken)
        val encryptedRefresh = refreshToken?.let { cipher.encrypt(it) }
        context.dataStore.edit { prefs ->
            prefs[accessTokenKey] = encryptedAccess
            if (encryptedRefresh != null) {
                prefs[refreshTokenKey] = encryptedRefresh
            }
        }
    }

    override suspend fun clearTokens() {
        context.dataStore.edit { prefs ->
            prefs.remove(accessTokenKey)
            prefs.remove(refreshTokenKey)
        }
    }
}