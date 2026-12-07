package com.cyj4215.libretvmobile.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.secureSessionDataStore by preferencesDataStore(name = "secure_session")

class SecureSessionStore internal constructor(
    private val dataStore: DataStore<Preferences>,
    private val cipher: SessionCipher,
) {
    constructor(context: Context) : this(
        dataStore = context.applicationContext.secureSessionDataStore,
        cipher = AndroidKeystoreSessionCipher(),
    )

    val cookie: Flow<String?> = dataStore.safeData().map { preferences ->
        val encrypted = preferences[Keys.SESSION_COOKIE] ?: return@map null
        runCatching { cipher.decrypt(encrypted) }.getOrNull()
    }

    suspend fun saveCookie(value: String) {
        if (value.isBlank()) {
            clear()
            return
        }
        val encrypted = cipher.encrypt(value)
        dataStore.edit { it[Keys.SESSION_COOKIE] = encrypted }
    }

    suspend fun readCookie(): String? {
        val encrypted = dataStore.safeData().first()[Keys.SESSION_COOKIE] ?: return null
        return runCatching { cipher.decrypt(encrypted) }.getOrElse {
            clear()
            null
        }
    }

    suspend fun clear() {
        dataStore.edit { it.remove(Keys.SESSION_COOKIE) }
        cipher.clearKey()
    }

    private fun DataStore<Preferences>.safeData(): Flow<Preferences> =
        data.catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }

    private object Keys {
        val SESSION_COOKIE = stringPreferencesKey("session_cookie")
    }
}
