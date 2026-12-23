package com.cyj4215.libretvmobile.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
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
import java.util.Locale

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

private const val WATCHLIST_TITLE_ID_PREFIX = "title:"

/** Normalized title used as the single watchlist identity across sources. */
fun normalizeWatchlistTitle(value: String): String =
    java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFKC)
        .lowercase(Locale.ROOT)
        .filter { Character.isLetterOrDigit(it) }
        .ifEmpty { value.trim() }

/** Canonical watchlist id: one entry per normalized title, regardless of source. */
fun watchlistCanonicalId(title: String): String =
    "$WATCHLIST_TITLE_ID_PREFIX${normalizeWatchlistTitle(title)}"

/**
 * Collapses legacy per-source duplicates into one canonical entry per title:
 * metadata/status/updatedAt follow the newest entry, addedAt keeps the earliest.
 */
internal fun mergeWatchlistEntries(entries: List<WatchlistEntry>): List<WatchlistEntry> {
    if (entries.isEmpty()) return emptyList()
    val groups = LinkedHashMap<String, MutableList<WatchlistEntry>>()
    entries.forEach { entry ->
        groups.getOrPut(watchlistCanonicalId(entry.title)) { mutableListOf() } += entry
    }
    return groups.map { (canonicalId, group) ->
        val latest = group.maxByOrNull(WatchlistEntry::updatedAt) ?: group.first()
        latest.copy(
            id = canonicalId,
            addedAt = group.minOf(WatchlistEntry::addedAt),
        )
    }.sortedByDescending(WatchlistEntry::updatedAt)
}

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
            mergeWatchlistEntries(WatchlistCodec.decode(preferences[Keys.ENTRIES].orEmpty()))
        }

    override suspend fun upsert(entry: WatchlistEntry) {
        dataStore.edit { preferences ->
            val current = WatchlistCodec.decode(preferences[Keys.ENTRIES].orEmpty())
            val canonicalId = watchlistCanonicalId(entry.title)
            val group = current.filter { watchlistCanonicalId(it.title) == canonicalId }
            val earliestAdded = (group.map { it.addedAt } + entry.addedAt).minOrNull()
                ?: entry.addedAt
            val incoming = entry.copy(id = canonicalId, addedAt = earliestAdded)
            val others = current.filterNot { watchlistCanonicalId(it.title) == canonicalId }
            writeEntries(preferences, listOf(incoming) + others)
        }
    }

    override suspend fun remove(id: String) {
        dataStore.edit { preferences ->
            val current = WatchlistCodec.decode(preferences[Keys.ENTRIES].orEmpty())
            val canonicalId = resolveCanonicalId(current, id)
            val remaining = if (canonicalId == null) {
                current
            } else {
                current.filterNot { watchlistCanonicalId(it.title) == canonicalId }
            }
            writeEntries(preferences, remaining)
        }
    }

    override suspend fun setStatus(id: String, status: WatchlistStatus) {
        dataStore.edit { preferences ->
            val current = WatchlistCodec.decode(preferences[Keys.ENTRIES].orEmpty())
            val canonicalId = resolveCanonicalId(current, id)
            val updated = if (canonicalId == null) {
                current
            } else {
                val group = current.filter { watchlistCanonicalId(it.title) == canonicalId }
                if (group.isEmpty()) {
                    current
                } else {
                    val latest = group.maxByOrNull(WatchlistEntry::updatedAt) ?: group.first()
                    val changed = latest.copy(
                        id = canonicalId,
                        status = status,
                        addedAt = group.minOf(WatchlistEntry::addedAt),
                        updatedAt = System.currentTimeMillis(),
                    )
                    current.filterNot { watchlistCanonicalId(it.title) == canonicalId } + changed
                }
            }
            writeEntries(preferences, updated)
        }
    }

    override suspend fun replace(entries: List<WatchlistEntry>) {
        dataStore.edit { preferences ->
            writeEntries(preferences, entries)
        }
    }

    private fun writeEntries(
        preferences: MutablePreferences,
        entries: List<WatchlistEntry>,
    ) {
        val merged = mergeWatchlistEntries(entries)
        if (merged.isEmpty()) {
            preferences.remove(Keys.ENTRIES)
        } else {
            preferences[Keys.ENTRIES] = WatchlistCodec.encode(merged)
        }
    }

    private fun resolveCanonicalId(entries: List<WatchlistEntry>, id: String): String? {
        val trimmed = id.trim()
        if (trimmed.isEmpty()) return null
        entries.firstOrNull { it.id == trimmed }?.let { entry ->
            return watchlistCanonicalId(entry.title)
        }
        if (trimmed.startsWith(WATCHLIST_TITLE_ID_PREFIX)) {
            return watchlistCanonicalId(trimmed.removePrefix(WATCHLIST_TITLE_ID_PREFIX))
        }
        return null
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
