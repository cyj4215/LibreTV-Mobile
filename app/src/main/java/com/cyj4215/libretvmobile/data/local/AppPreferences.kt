package com.cyj4215.libretvmobile.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.data.api.LiveChannel
import com.cyj4215.libretvmobile.data.api.LiveSourceConfig
import com.cyj4215.libretvmobile.data.api.RecommendPreference
import com.cyj4215.libretvmobile.data.direct.DirectSubscription
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

data class PlaybackSettings(
    val autoplayNext: Boolean = true,
    val resumeEnabled: Boolean = true,
    val resumeThresholdMs: Long = 5_000,
)

data class ServerCapabilities(
    val hasDiscoveryDefaults: Boolean,
    val hasLiveSources: Boolean,
    val hasSubscriptions: Boolean,
)

data class ServerProfile(
    val version: String,
    val capabilities: ServerCapabilities,
    val lastCheckedAt: Long,
)

private val Context.appPreferencesDataStore by preferencesDataStore(name = "app_preferences")

class AppPreferences internal constructor(
    private val dataStore: DataStore<Preferences>,
) {
    constructor(context: Context) : this(context.applicationContext.appPreferencesDataStore)

    val serverUrl: Flow<String> = dataStore.safeData().map { it[Keys.SERVER_URL].orEmpty() }

    val themeMode: Flow<ThemeMode> = dataStore.safeData().map { preferences ->
        preferences[Keys.THEME_MODE]
            ?.let { value -> runCatching { ThemeMode.valueOf(value) }.getOrNull() }
            ?: ThemeMode.PAPER
    }

    val sources: Flow<List<SourceConfig>> = dataStore.safeData().map { preferences ->
        SourceCodec.decode(preferences[Keys.SOURCES].orEmpty())
    }

    val recommendPreference: Flow<RecommendPreference?> = dataStore.safeData().map { preferences ->
        preferences[Keys.RECOMMEND_PREFERENCE]?.let(RecommendPreferenceCodec::decode)
    }

    val serverDiscoveryDefaults: Flow<ServerDiscoveryDefaults?> = dataStore.safeData().map { preferences ->
        preferences[Keys.SERVER_DISCOVERY_DEFAULTS]
            ?.let(RecommendPreferenceCodec::decodeServerDefaults)
    }

    val liveSources: Flow<List<LiveSourceConfig>> = dataStore.safeData().map { preferences ->
        LiveSourceCodec.decodeSources(preferences[Keys.LIVE_SOURCES].orEmpty())
    }

    val liveFavorites: Flow<Set<String>> = dataStore.safeData().map { preferences ->
        LiveSourceCodec.decodeFavorites(preferences[Keys.LIVE_FAVORITES].orEmpty())
    }

    val lastLiveChannel: Flow<LiveChannel?> = dataStore.safeData().map { preferences ->
        LiveSourceCodec.decodeChannel(preferences[Keys.LAST_LIVE_CHANNEL].orEmpty())
    }

    val settings: Flow<PlaybackSettings> = dataStore.safeData().map { preferences ->
        PlaybackSettings(
            autoplayNext = preferences[Keys.AUTOPLAY_NEXT] ?: true,
            resumeEnabled = preferences[Keys.RESUME_ENABLED] ?: true,
            resumeThresholdMs = preferences[Keys.RESUME_THRESHOLD_MS] ?: 5_000,
        )
    }

    val serverProfile: Flow<ServerProfile?> = dataStore.safeData().map { preferences ->
        preferences[Keys.SERVER_PROFILE]?.let(::decodeServerProfile)
    }

    val showLiveTab: Flow<Boolean> = dataStore.safeData().map { preferences ->
        preferences[Keys.SHOW_LIVE_TAB] ?: false
    }

    val directSubscriptions: Flow<List<DirectSubscription>> = dataStore.safeData().map { preferences ->
        DirectSubscriptionCodec.decode(preferences[Keys.DIRECT_SUBSCRIPTIONS].orEmpty())
    }

    suspend fun setServerUrl(value: String) {
        dataStore.edit { it[Keys.SERVER_URL] = value.trim().trimEnd('/') }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setShowLiveTab(enabled: Boolean) {
        dataStore.edit { it[Keys.SHOW_LIVE_TAB] = enabled }
    }

    suspend fun setSources(value: List<SourceConfig>) {
        dataStore.edit { it[Keys.SOURCES] = SourceCodec.encode(value) }
    }

    suspend fun setRecommendPreference(value: RecommendPreference?) {
        dataStore.edit { preferences ->
            if (value == null) {
                preferences.remove(Keys.RECOMMEND_PREFERENCE)
            } else {
                preferences[Keys.RECOMMEND_PREFERENCE] = RecommendPreferenceCodec.encode(value)
            }
        }
    }

    suspend fun setServerDiscoveryDefaults(value: ServerDiscoveryDefaults?) {
        dataStore.edit { preferences ->
            if (value == null) {
                preferences.remove(Keys.SERVER_DISCOVERY_DEFAULTS)
            } else {
                preferences[Keys.SERVER_DISCOVERY_DEFAULTS] =
                    RecommendPreferenceCodec.encodeServerDefaults(value)
            }
        }
    }

    suspend fun setLiveSources(value: List<LiveSourceConfig>) {
        dataStore.edit { it[Keys.LIVE_SOURCES] = LiveSourceCodec.encodeSources(value) }
    }

    suspend fun setDirectSubscriptions(value: List<DirectSubscription>) {
        dataStore.edit { it[Keys.DIRECT_SUBSCRIPTIONS] = DirectSubscriptionCodec.encode(value) }
    }

    suspend fun setLiveFavorites(value: Set<String>) {
        dataStore.edit { it[Keys.LIVE_FAVORITES] = LiveSourceCodec.encodeFavorites(value) }
    }

    suspend fun setLastLiveChannel(value: LiveChannel?) {
        dataStore.edit { preferences ->
            if (value == null) {
                preferences.remove(Keys.LAST_LIVE_CHANNEL)
            } else {
                preferences[Keys.LAST_LIVE_CHANNEL] = LiveSourceCodec.encodeChannel(value)
            }
        }
    }

    suspend fun updateSettings(value: PlaybackSettings) {
        dataStore.edit { preferences ->
            preferences[Keys.AUTOPLAY_NEXT] = value.autoplayNext
            preferences[Keys.RESUME_ENABLED] = value.resumeEnabled
            preferences[Keys.RESUME_THRESHOLD_MS] = value.resumeThresholdMs.coerceAtLeast(0)
        }
    }

    suspend fun setServerProfile(value: ServerProfile?) {
        dataStore.edit { preferences ->
            if (value == null) {
                preferences.remove(Keys.SERVER_PROFILE)
            } else {
                preferences[Keys.SERVER_PROFILE] = encodeServerProfile(value)
            }
        }
    }

    suspend fun clearServerConfig() {
        dataStore.edit { preferences ->
            preferences.remove(Keys.SERVER_URL)
            preferences.remove(Keys.SOURCES)
            preferences.remove(Keys.SERVER_DISCOVERY_DEFAULTS)
            preferences.remove(Keys.LIVE_SOURCES)
            preferences.remove(Keys.LAST_LIVE_CHANNEL)
            preferences.remove(Keys.SERVER_PROFILE)
        }
    }

    private fun DataStore<Preferences>.safeData(): Flow<Preferences> =
        data.catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }

    private fun encodeServerProfile(profile: ServerProfile): String = JSONObject().apply {
        put("version", profile.version)
        put(
            "capabilities",
            JSONObject().apply {
                put("hasDiscoveryDefaults", profile.capabilities.hasDiscoveryDefaults)
                put("hasLiveSources", profile.capabilities.hasLiveSources)
                put("hasSubscriptions", profile.capabilities.hasSubscriptions)
            },
        )
        put("lastCheckedAt", profile.lastCheckedAt)
    }.toString()

    private fun decodeServerProfile(raw: String): ServerProfile? = runCatching {
        val root = JSONObject(raw)
        val capabilities = root.optJSONObject("capabilities") ?: JSONObject()
        ServerProfile(
            version = root.optString("version"),
            capabilities = ServerCapabilities(
                hasDiscoveryDefaults = capabilities.optBoolean("hasDiscoveryDefaults", false),
                hasLiveSources = capabilities.optBoolean("hasLiveSources", false),
                hasSubscriptions = capabilities.optBoolean("hasSubscriptions", false),
            ),
            lastCheckedAt = root.optLong("lastCheckedAt", 0),
        )
    }.getOrNull()

    private object Keys {
        val SERVER_URL = stringPreferencesKey("server_url")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SOURCES = stringPreferencesKey("sources")
        val DIRECT_SUBSCRIPTIONS = stringPreferencesKey("direct_subscriptions")
        val RECOMMEND_PREFERENCE = stringPreferencesKey("recommend_preference")
        val SERVER_DISCOVERY_DEFAULTS = stringPreferencesKey("server_discovery_defaults")
        val LIVE_SOURCES = stringPreferencesKey("live_sources")
        val LIVE_FAVORITES = stringPreferencesKey("live_favorites")
        val LAST_LIVE_CHANNEL = stringPreferencesKey("last_live_channel")
        val AUTOPLAY_NEXT = booleanPreferencesKey("autoplay_next")
        val RESUME_ENABLED = booleanPreferencesKey("resume_enabled")
        val RESUME_THRESHOLD_MS = longPreferencesKey("resume_threshold_ms")
        val SERVER_PROFILE = stringPreferencesKey("server_profile")
        val SHOW_LIVE_TAB = booleanPreferencesKey("show_live_tab")
    }
}

internal object SourceCodec {
    fun encode(sources: List<SourceConfig>): String {
        val array = JSONArray()
        sources.forEach { source -> array.put(source.toJson()) }
        return array.toString()
    }

    fun decode(raw: String): List<SourceConfig> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    item.toSourceConfig()?.let(::add)
                }
            }
        }.getOrDefault(emptyList())
    }

    fun SourceConfig.toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("key", key)
        put("name", name)
        put("url", url)
        put("detail", detail)
        put("isAdult", isAdult)
        put("enabled", enabled)
        put(
            "origins",
            JSONArray().apply { origins.forEach { put(it.name) } },
        )
        put("sortOrder", sortOrder)
        put("subscriptionUrl", subscriptionUrl)
    }

    fun JSONObject.toSourceConfig(): SourceConfig? {
        val url = optString("url").trim()
        if (url.isEmpty()) return null
        val origins = optJSONArray("origins")?.let { array ->
            buildSet {
                for (index in 0 until array.length()) {
                    runCatching { SourceOrigin.valueOf(array.optString(index)) }.getOrNull()?.let(::add)
                }
            }
        }.orEmpty().ifEmpty { setOf(SourceOrigin.MANUAL) }
        return SourceConfig(
            id = optString("id").ifEmpty { com.cyj4215.libretvmobile.data.api.UrlNormalizer.sourceId(url) },
            key = optString("key"),
            name = optString("name").ifEmpty { url },
            url = url,
            detail = optString("detail"),
            isAdult = optBoolean("isAdult", false),
            enabled = optBoolean("enabled", true),
            origins = origins,
            sortOrder = optInt("sortOrder", 0),
            subscriptionUrl = optString("subscriptionUrl"),
        )
    }
}
