package com.cyj4215.libretvmobile.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.cyj4215.libretvmobile.data.api.SourceConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.security.MessageDigest

data class HistoryEntry(
    val title: String,
    val cover: String,
    val source: SourceConfig,
    val vodId: String,
    val episodes: List<String>,
    val episodeIndex: Int,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
)

interface HistoryActions {
    val history: Flow<List<HistoryEntry>>
    suspend fun clearHistory()
    suspend fun remove(entry: HistoryEntry)
    suspend fun replace(entries: List<HistoryEntry>)
    suspend fun progress(): Map<String, Long>
    suspend fun replaceProgress(values: Map<String, Long>)
}

private val Context.historyDataStore by preferencesDataStore(name = "history")

class HistoryStore internal constructor(
    private val dataStore: DataStore<Preferences>,
) : HistoryActions {
    constructor(context: Context) : this(context.applicationContext.historyDataStore)

    override val history: Flow<List<HistoryEntry>> = dataStore.safeData().map { preferences ->
        HistoryCodec.decode(preferences[Keys.HISTORY].orEmpty())
            .sortedByDescending(HistoryEntry::updatedAt)
            .take(MAX_HISTORY)
    }

    suspend fun upsert(entry: HistoryEntry) {
        val current = HistoryCodec.decode(dataStore.safeData().first()[Keys.HISTORY].orEmpty())
        val key = "${entry.source.id}|${entry.vodId}"
        val merged = buildList {
            add(entry)
            addAll(current.filterNot { "${it.source.id}|${it.vodId}" == key })
        }.sortedByDescending(HistoryEntry::updatedAt).take(MAX_HISTORY)
        dataStore.edit { it[Keys.HISTORY] = HistoryCodec.encode(merged) }
    }

    suspend fun progressFor(playUrl: String): Long {
        val key = progressKey(playUrl)
        return dataStore.safeData().first()[key] ?: 0
    }

    suspend fun saveProgress(playUrl: String, positionMs: Long) {
        val key = progressKey(playUrl)
        dataStore.edit { preferences ->
            if (positionMs <= 0) preferences.remove(key) else preferences[key] = positionMs
        }
    }

    suspend fun clearProgress(playUrl: String) {
        dataStore.edit { it.remove(progressKey(playUrl)) }
    }

    override suspend fun progress(): Map<String, Long> {
        val preferences = dataStore.safeData().first()
        return preferences.asMap().entries.mapNotNull { (key, value) ->
            if (key.name.startsWith(PROGRESS_PREFIX) && value is Long) {
                key.name to value
            } else {
                null
            }
        }.toMap()
    }

    override suspend fun replaceProgress(values: Map<String, Long>) {
        dataStore.edit { preferences ->
            preferences.asMap().keys
                .filter { it.name.startsWith(PROGRESS_PREFIX) }
                .forEach { key -> preferences.remove(key) }
            values.forEach { (key, value) ->
                if (key.startsWith(PROGRESS_PREFIX) && value > 0) {
                    preferences[longPreferencesKey(key)] = value
                }
            }
        }
    }

    override suspend fun clearHistory() {
        dataStore.edit { preferences ->
            preferences.remove(Keys.HISTORY)
            preferences.asMap().keys
                .filter { it.name.startsWith(PROGRESS_PREFIX) }
                .forEach { key -> preferences.remove(key) }
        }
    }

    override suspend fun remove(entry: HistoryEntry) {
        val targetKey = "${entry.source.id}|${entry.vodId}"
        dataStore.edit { preferences ->
            val updated = HistoryCodec.decode(preferences[Keys.HISTORY].orEmpty())
                .filterNot { "${it.source.id}|${it.vodId}" == targetKey }
            if (updated.isEmpty()) {
                preferences.remove(Keys.HISTORY)
            } else {
                preferences[Keys.HISTORY] = HistoryCodec.encode(updated)
            }
        }
        entry.episodes.forEach { playUrl -> clearProgress(playUrl) }
    }

    override suspend fun replace(entries: List<HistoryEntry>) {
        dataStore.edit { preferences ->
            if (entries.isEmpty()) {
                preferences.remove(Keys.HISTORY)
            } else {
                preferences[Keys.HISTORY] = HistoryCodec.encode(
                    entries.sortedByDescending(HistoryEntry::updatedAt).take(MAX_HISTORY),
                )
            }
        }
    }

    private fun progressKey(playUrl: String) = longPreferencesKey("$PROGRESS_PREFIX${sha256(playUrl)}")

    private fun DataStore<Preferences>.safeData(): Flow<Preferences> =
        data.catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }

    private object Keys {
        val HISTORY = stringPreferencesKey("history")
    }

    private companion object {
        const val MAX_HISTORY = 50
        const val PROGRESS_PREFIX = "progress:"
        fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }
}

internal object HistoryCodec {
    fun encode(entries: List<HistoryEntry>): String {
        val array = JSONArray()
        entries.forEach { entry -> array.put(entry.toJson()) }
        return array.toString()
    }

    fun decode(raw: String): List<HistoryEntry> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    item.toHistoryEntry()?.let(::add)
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun HistoryEntry.toJson(): JSONObject = JSONObject().apply {
        put("title", title)
        put("cover", cover)
        put("source", with(SourceCodec) { source.toJson() })
        put("vodId", vodId)
        put("episodes", JSONArray().apply { episodes.forEach(::put) })
        put("episodeIndex", episodeIndex)
        put("positionMs", positionMs)
        put("durationMs", durationMs)
        put("updatedAt", updatedAt)
    }

    private fun JSONObject.toHistoryEntry(): HistoryEntry? {
        val vodId = optString("vodId").trim()
        val sourceJson = optJSONObject("source") ?: return null
        val source = with(SourceCodec) { sourceJson.toSourceConfig() } ?: return null
        val episodeArray = optJSONArray("episodes") ?: return null
        val episodes = buildList {
            for (index in 0 until episodeArray.length()) {
                episodeArray.optString(index).trim().takeIf(String::isNotEmpty)?.let(::add)
            }
        }
        if (vodId.isEmpty() || episodes.isEmpty()) return null
        return HistoryEntry(
            title = optString("title"),
            cover = optString("cover"),
            source = source,
            vodId = vodId,
            episodes = episodes,
            episodeIndex = optInt("episodeIndex", 0).coerceIn(0, episodes.lastIndex),
            positionMs = optLong("positionMs", 0).coerceAtLeast(0),
            durationMs = optLong("durationMs", 0).coerceAtLeast(0),
            updatedAt = optLong("updatedAt", 0),
        )
    }
}
