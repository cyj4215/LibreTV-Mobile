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
import org.json.JSONObject
import java.io.IOException

enum class WatchlistStatus {
    WANT_TO_WATCH,
    WATCHING,
    COMPLETED,
}

data class WatchlistEntry(
    val id: String,
    val title: String,
    val cover: String,
    val year: String,
    val sourceId: String? = null,
    val vodId: String? = null,
    val status: WatchlistStatus,
    val addedAt: Long,
    val updatedAt: Long,
)

interface WatchlistActions {
    val entries: Flow<List<WatchlistEntry>>
    suspend fun upsert(entry: WatchlistEntry)
    suspend fun remove(id: String)
    suspend fun setStatus(id: String, status: WatchlistStatus)
    suspend fun replace(entries: List<WatchlistEntry>)
}

private val Context.watchlistDataStore by preferencesDataStore(name = "watchlist")

class WatchlistStore internal constructor(
    private val dataStore: DataStore<Preferences>,
) : WatchlistActions {
    constructor(context: Context) : this(context.applicationContext.watchlistDataStore)

    override val entries: Flow<List<WatchlistEntry>> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { preferences ->
            WatchlistCodec.decode(preferences[Keys.ENTRIES].orEmpty())
                .sortedByDescending(WatchlistEntry::updatedAt)
        }

    override suspend fun upsert(entry: WatchlistEntry) {
        dataStore.edit { preferences ->
            val current = WatchlistCodec.decode(preferences[Keys.ENTRIES].orEmpty())
            val previous = current.firstOrNull { it.id == entry.id }
            val merged = listOf(
                entry.copy(addedAt = previous?.addedAt ?: entry.addedAt),
            ) + current.filterNot { it.id == entry.id }
            preferences[Keys.ENTRIES] = WatchlistCodec.encode(merged)
        }
    }

    override suspend fun remove(id: String) {
        dataStore.edit { preferences ->
            val updated = WatchlistCodec.decode(preferences[Keys.ENTRIES].orEmpty())
                .filterNot { it.id == id }
            if (updated.isEmpty()) {
                preferences.remove(Keys.ENTRIES)
            } else {
                preferences[Keys.ENTRIES] = WatchlistCodec.encode(updated)
            }
        }
    }

    override suspend fun setStatus(id: String, status: WatchlistStatus) {
        dataStore.edit { preferences ->
            val updated = WatchlistCodec.decode(preferences[Keys.ENTRIES].orEmpty()).map {
                if (it.id == id) {
                    it.copy(status = status, updatedAt = System.currentTimeMillis())
                } else {
                    it
                }
            }
            preferences[Keys.ENTRIES] = WatchlistCodec.encode(updated)
        }
    }

    override suspend fun replace(entries: List<WatchlistEntry>) {
        dataStore.edit { preferences ->
            if (entries.isEmpty()) {
                preferences.remove(Keys.ENTRIES)
            } else {
                preferences[Keys.ENTRIES] = WatchlistCodec.encode(entries)
            }
        }
    }

    private object Keys {
        val ENTRIES = stringPreferencesKey("entries")
    }
}

internal object WatchlistCodec {
    fun encode(entries: List<WatchlistEntry>): String {
        val array = JSONArray()
        entries.forEach { entry -> array.put(entry.toJson()) }
        return array.toString()
    }

    fun decode(raw: String): List<WatchlistEntry> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    item.toWatchlistEntry()?.let(::add)
                }
            }
        }.getOrDefault(emptyList())
    }

    fun WatchlistEntry.toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("cover", cover)
        put("year", year)
        sourceId?.let { put("sourceId", it) }
        vodId?.let { put("vodId", it) }
        put("status", status.name)
        put("addedAt", addedAt)
        put("updatedAt", updatedAt)
    }

    fun JSONObject.toWatchlistEntry(): WatchlistEntry? {
        val id = optString("id").trim()
        if (id.isEmpty()) return null
        val status = runCatching { WatchlistStatus.valueOf(optString("status")) }
            .getOrDefault(WatchlistStatus.WANT_TO_WATCH)
        return WatchlistEntry(
            id = id,
            title = optString("title").trim().ifEmpty { id },
            cover = optString("cover"),
            year = optString("year"),
            sourceId = optString("sourceId").trim().takeIf(String::isNotEmpty),
            vodId = optString("vodId").trim().takeIf(String::isNotEmpty),
            status = status,
            addedAt = optLong("addedAt", 0),
            updatedAt = optLong("updatedAt", 0),
        )
    }
}
