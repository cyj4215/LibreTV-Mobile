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
import org.json.JSONObject
import java.io.IOException

data class SourceHealth(
    val lastCheckedAt: Long? = null,
    val lastSuccessAt: Long? = null,
    val lastFailureKind: String? = null,
    val consecutiveFailures: Int = 0,
)

interface SourceHealthActions {
    val health: Flow<Map<String, SourceHealth>>
    suspend fun recordSuccess(sourceId: String, at: Long = System.currentTimeMillis())
    suspend fun recordFailure(sourceId: String, kind: String, at: Long = System.currentTimeMillis())
    suspend fun clear()
}

private val Context.sourceHealthDataStore by preferencesDataStore(name = "source_health")

class SourceHealthStore internal constructor(
    private val dataStore: DataStore<Preferences>,
) : SourceHealthActions {
    constructor(context: Context) : this(context.applicationContext.sourceHealthDataStore)

    override val health: Flow<Map<String, SourceHealth>> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { preferences ->
            decode(preferences[Keys.HEALTH].orEmpty())
        }

    override suspend fun recordSuccess(sourceId: String, at: Long) {
        mutate(sourceId) { current ->
            current.copy(
                lastCheckedAt = at,
                lastSuccessAt = at,
                lastFailureKind = null,
                consecutiveFailures = 0,
            )
        }
    }

    override suspend fun recordFailure(sourceId: String, kind: String, at: Long) {
        mutate(sourceId) { current ->
            current.copy(
                lastCheckedAt = at,
                lastFailureKind = kind,
                consecutiveFailures = current.consecutiveFailures + 1,
            )
        }
    }

    override suspend fun clear() {
        dataStore.edit { preferences -> preferences.remove(Keys.HEALTH) }
    }

    private suspend fun mutate(sourceId: String, transform: (SourceHealth) -> SourceHealth) {
        if (sourceId.isBlank()) return
        dataStore.edit { preferences ->
            val current = decode(preferences[Keys.HEALTH].orEmpty()).toMutableMap()
            current[sourceId] = transform(current[sourceId] ?: SourceHealth())
            preferences[Keys.HEALTH] = encode(current)
        }
    }

    private fun decode(raw: String): Map<String, SourceHealth> {
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            val root = JSONObject(raw)
            buildMap {
                root.keys().forEach { sourceId ->
                    val item = root.optJSONObject(sourceId) ?: return@forEach
                    put(
                        sourceId,
                        SourceHealth(
                            lastCheckedAt = item.optLongOrNull("lastCheckedAt"),
                            lastSuccessAt = item.optLongOrNull("lastSuccessAt"),
                            lastFailureKind = item.optString("lastFailureKind")
                                .trim()
                                .takeIf(String::isNotEmpty),
                            consecutiveFailures = item.optInt("consecutiveFailures", 0)
                                .coerceAtLeast(0),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun encode(values: Map<String, SourceHealth>): String {
        val root = JSONObject()
        values.forEach { (sourceId, health) ->
            root.put(
                sourceId,
                JSONObject().apply {
                    health.lastCheckedAt?.let { put("lastCheckedAt", it) }
                    health.lastSuccessAt?.let { put("lastSuccessAt", it) }
                    health.lastFailureKind?.let { put("lastFailureKind", it) }
                    put("consecutiveFailures", health.consecutiveFailures)
                },
            )
        }
        return root.toString()
    }

    private fun JSONObject.optLongOrNull(name: String): Long? =
        if (has(name) && !isNull(name)) optLong(name) else null

    private object Keys {
        val HEALTH = stringPreferencesKey("health")
    }
}
