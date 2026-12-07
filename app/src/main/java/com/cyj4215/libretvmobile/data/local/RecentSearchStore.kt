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
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import java.io.IOException

interface RecentSearchActions {
    val queries: Flow<List<String>>
    suspend fun record(query: String)
    suspend fun remove(query: String)
    suspend fun clear()
}

private val Context.recentSearchDataStore by preferencesDataStore(name = "recent_searches")

class RecentSearchStore internal constructor(
    private val dataStore: DataStore<Preferences>,
) : RecentSearchActions {
    constructor(context: Context) : this(context.applicationContext.recentSearchDataStore)

    override val queries: Flow<List<String>> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { preferences -> decode(preferences[Keys.QUERIES].orEmpty()) }

    override suspend fun record(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        dataStore.edit { preferences ->
            val current = decode(preferences[Keys.QUERIES].orEmpty())
            val updated = (listOf(trimmed) + current.filterNot { it == trimmed }).take(MAX_QUERIES)
            preferences[Keys.QUERIES] = encode(updated)
        }
    }

    override suspend fun remove(query: String) {
        dataStore.edit { preferences ->
            val updated = decode(preferences[Keys.QUERIES].orEmpty()).filterNot { it == query }
            prefs(preferences, updated)
        }
    }

    override suspend fun clear() {
        dataStore.edit { preferences -> preferences.remove(Keys.QUERIES) }
    }

    private fun prefs(preferences: androidx.datastore.preferences.core.MutablePreferences, values: List<String>) {
        if (values.isEmpty()) {
            preferences.remove(Keys.QUERIES)
        } else {
            preferences[Keys.QUERIES] = encode(values)
        }
    }

    private fun decode(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    array.optString(index).trim().takeIf(String::isNotEmpty)?.let(::add)
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encode(values: List<String>): String =
        JSONArray().apply { values.forEach(::put) }.toString()

    private object Keys {
        val QUERIES = stringPreferencesKey("queries")
    }

    private companion object {
        const val MAX_QUERIES = 10
    }
}
