package com.cyj4215.libretvmobile.data.repository

import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.LiveChannel
import com.cyj4215.libretvmobile.data.api.LiveEpg
import com.cyj4215.libretvmobile.data.api.LiveSourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.data.api.UrlNormalizer
import com.cyj4215.libretvmobile.data.local.AppPreferences
import com.cyj4215.libretvmobile.data.local.SecureSessionStore
import kotlinx.coroutines.flow.first
import java.net.URI

data class LiveCatalog(
    val channels: List<LiveChannel>,
    val groups: List<String>,
    val failedSources: Int,
)

interface LiveRepository {
    suspend fun currentSources(): List<LiveSourceConfig>
    suspend fun refreshSourcesFromServer(): ApiResult<List<LiveSourceConfig>>
    suspend fun addManualSource(name: String, url: String, epg: String?)
    suspend fun updateManualSource(id: String, name: String, url: String, epg: String?)
    suspend fun deleteManualSource(id: String)
    suspend fun deleteDirectSource(id: String)
    suspend fun setSourceEnabled(id: String, enabled: Boolean)
    suspend fun loadCatalog(force: Boolean = false): ApiResult<LiveCatalog>
    suspend fun loadEpg(source: LiveSourceConfig, channel: LiveChannel): ApiResult<LiveEpg>
    suspend fun favorites(): Set<String>
    suspend fun setFavorite(channelUrl: String, favorite: Boolean)
    suspend fun lastChannel(): LiveChannel?
    suspend fun rememberChannel(channel: LiveChannel)
}

class LiveRepositoryImpl(
    private val apiFactory: ApiFactory,
    private val preferences: AppPreferences,
    private val sessionStore: SecureSessionStore,
    private val onSessionExpired: () -> Unit = {},
) : LiveRepository {
    override suspend fun currentSources(): List<LiveSourceConfig> = preferences.liveSources.first()

    override suspend fun refreshSourcesFromServer(): ApiResult<List<LiveSourceConfig>> {
        val api = apiForSavedServer() ?: return ApiResult.NetworkFailure("尚未配置服务器")
        val status = when (val loaded = api.status()) {
            is ApiResult.Success -> loaded.value
            is ApiResult.HttpFailure -> {
                handleUnauthorized(loaded)
                return loaded
            }
            is ApiResult.NetworkFailure -> return loaded
            is ApiResult.ParseFailure -> return loaded
        }
        if (!status.passwordRequired) {
            return ApiResult.HttpFailure(503, "服务器未配置 PASSWORD")
        }
        if (!status.verified) {
            clearExpiredSession()
            return ApiResult.HttpFailure(401, "登录已过期，请重新登录")
        }

        val current = preferences.liveSources.first()
        val manual = current.filter { SourceOrigin.MANUAL in it.origins }
        val direct = current.filter { SourceOrigin.DIRECT in it.origins }
        val subscriptionSources = mutableListOf<LiveSourceConfig>()
        var failures = 0
        status.defaultSubscriptions
            .distinctBy { it.url.trim() }
            .forEach { subscription ->
                when (val loaded = api.subscriptionSourcePayload(subscription.url.trim())) {
                    is ApiResult.Success -> subscriptionSources += loaded.value.liveSources
                    else -> {
                        failures++
                        handleUnauthorized(loaded)
                    }
                }
            }
        val merged = LiveSourceMerger.merge(
            current = current,
            serverDefaults = status.defaultLiveSources,
            subscriptionSources = subscriptionSources,
            manual = manual,
            direct = direct,
        )
        preferences.setLiveSources(merged)
        return if (merged.isEmpty() && failures > 0) {
            ApiResult.NetworkFailure("直播订阅加载失败，请稍后重试")
        } else {
            ApiResult.Success(merged)
        }
    }

    override suspend fun addManualSource(name: String, url: String, epg: String?) {
        val trimmedUrl = url.trim()
        require(trimmedUrl.isNotEmpty()) { "直播源地址不能为空" }
        val canonical = UrlNormalizer.canonicalSourceUrl(trimmedUrl).getOrDefault(trimmedUrl)
        val current = preferences.liveSources.first()
        val existing = current.firstOrNull {
            UrlNormalizer.canonicalSourceUrl(it.url).getOrDefault(it.url.trim()) == canonical
        }
        val updated = if (existing == null) {
            current + LiveSourceConfig(
                id = UrlNormalizer.sourceId(canonical),
                name = name.trim().ifBlank { hostOf(trimmedUrl) },
                url = trimmedUrl,
                epg = epg?.trim()?.takeIf(String::isNotEmpty),
                origins = setOf(SourceOrigin.MANUAL),
                sortOrder = current.size,
            )
        } else {
            current.map {
                if (it.id == existing.id) {
                    it.copy(
                        name = name.trim().ifBlank { it.name },
                        url = trimmedUrl,
                        epg = epg?.trim()?.takeIf(String::isNotEmpty),
                        origins = it.origins + SourceOrigin.MANUAL,
                    )
                } else {
                    it
                }
            }
        }
        preferences.setLiveSources(updated)
    }

    override suspend fun updateManualSource(id: String, name: String, url: String, epg: String?) {
        val current = preferences.liveSources.first()
        val existing = current.firstOrNull { it.id == id }
            ?: throw IllegalArgumentException("直播源不存在，请刷新后重试")
        if (SourceOrigin.MANUAL !in existing.origins) {
            throw IllegalArgumentException("只能编辑手动添加的直播源")
        }
        val trimmedUrl = url.trim()
        if (trimmedUrl.isEmpty()) throw IllegalArgumentException("直播源地址不能为空")
        val canonical = UrlNormalizer.canonicalSourceUrl(trimmedUrl).getOrNull()
            ?: throw IllegalArgumentException("直播源地址无效")
        val duplicated = current.any { candidate ->
            candidate.id != id &&
                UrlNormalizer.canonicalSourceUrl(candidate.url)
                    .getOrDefault(candidate.url.trim()) == canonical
        }
        if (duplicated) throw IllegalArgumentException("该直播源地址已存在")
        preferences.setLiveSources(
            current.map {
                if (it.id == id) {
                    it.copy(
                        id = UrlNormalizer.sourceId(canonical),
                        name = name.trim().ifBlank { it.name },
                        url = trimmedUrl,
                        epg = epg?.trim()?.takeIf(String::isNotEmpty),
                    )
                } else {
                    it
                }
            },
        )
    }

    override suspend fun deleteManualSource(id: String) {
        val current = preferences.liveSources.first()
        val existing = current.firstOrNull { it.id == id } ?: return
        if (SourceOrigin.MANUAL !in existing.origins) return
        preferences.setLiveSources(
            if (existing.origins.size > 1) {
                current.map {
                    if (it.id == id) it.copy(origins = it.origins - SourceOrigin.MANUAL) else it
                }
            } else {
                current.filterNot { it.id == id }
            },
        )
    }

    override suspend fun deleteDirectSource(id: String) {
        val current = preferences.liveSources.first()
        val existing = current.firstOrNull { it.id == id } ?: return
        if (SourceOrigin.DIRECT !in existing.origins) return
        preferences.setLiveSources(
            if (existing.origins.size > 1) {
                current.map {
                    if (it.id == id) {
                        it.copy(origins = it.origins - SourceOrigin.DIRECT, subscriptionUrl = "")
                    } else {
                        it
                    }
                }
            } else {
                current.filterNot { it.id == id }
            },
        )
    }

    override suspend fun setSourceEnabled(id: String, enabled: Boolean) {
        preferences.setLiveSources(
            preferences.liveSources.first().map {
                if (it.id == id) it.copy(enabled = enabled) else it
            },
        )
    }

    override suspend fun loadCatalog(force: Boolean): ApiResult<LiveCatalog> {
        val api = apiForSavedServer() ?: return ApiResult.NetworkFailure("尚未配置服务器")
        val sources = preferences.liveSources.first().filter(LiveSourceConfig::enabled)
        val channels = mutableListOf<LiveChannel>()
        val groups = mutableSetOf<String>()
        val seen = mutableSetOf<String>()
        var failures = 0
        var successfulSources = 0
        sources.forEach { source ->
            when (val loaded = api.livePlaylist(source.url, force)) {
                is ApiResult.Success -> {
                    successfulSources++
                    groups += loaded.value.groups
                    loaded.value.channels.forEach { channel ->
                        val key = canonicalChannelUrl(channel.url)
                        if (seen.add(key)) {
                            channels += channel.copy(
                                sourceUrl = source.url,
                                epg = channel.epg ?: source.epg,
                            )
                            channel.group.takeIf(String::isNotBlank)?.let(groups::add)
                        }
                    }
                }
                is ApiResult.HttpFailure -> {
                    failures++
                    handleUnauthorized(loaded)
                }
                is ApiResult.NetworkFailure -> failures++
                is ApiResult.ParseFailure -> failures++
            }
        }
        if (sources.isNotEmpty() && successfulSources == 0 && failures > 0) {
            return ApiResult.NetworkFailure("直播源加载失败，请检查网络或源地址后重试")
        }
        return ApiResult.Success(
            LiveCatalog(
                channels = channels,
                groups = groups.sorted(),
                failedSources = failures,
            ),
        )
    }

    override suspend fun loadEpg(
        source: LiveSourceConfig,
        channel: LiveChannel,
    ): ApiResult<LiveEpg> {
        val epgUrl = source.epg?.takeIf(String::isNotBlank)
            ?: channel.epg?.takeIf(String::isNotBlank)
            ?: return ApiResult.ParseFailure("该频道没有节目单")
        val tvgId = channel.tvgId.ifBlank { channel.id }
        val api = apiForSavedServer() ?: return ApiResult.NetworkFailure("尚未配置服务器")
        val result = api.liveEpg(epgUrl, tvgId)
        handleUnauthorized(result)
        return result
    }

    override suspend fun favorites(): Set<String> = preferences.liveFavorites.first()

    override suspend fun setFavorite(channelUrl: String, favorite: Boolean) {
        val current = preferences.liveFavorites.first().toMutableSet()
        if (favorite) current += channelUrl else current -= channelUrl
        preferences.setLiveFavorites(current)
    }

    override suspend fun lastChannel(): LiveChannel? = preferences.lastLiveChannel.first()

    override suspend fun rememberChannel(channel: LiveChannel) {
        preferences.setLastLiveChannel(channel)
    }

    private suspend fun apiForSavedServer() = preferences.serverUrl.first()
        .takeIf(String::isNotBlank)
        ?.let { baseUrl ->
            var cookie = sessionStore.readCookie()
            apiFactory(baseUrl, { cookie }, { cookie = it })
        }

    private suspend fun handleUnauthorized(result: ApiResult<*>) {
        if (result is ApiResult.HttpFailure && result.code == 401) {
            clearExpiredSession()
        }
    }

    private suspend fun clearExpiredSession() {
        sessionStore.clear()
        onSessionExpired()
    }

    private fun canonicalChannelUrl(url: String): String =
        UrlNormalizer.canonicalSourceUrl(url).getOrDefault(url.trim())

    private fun hostOf(url: String): String =
        runCatching { URI(url).host.orEmpty() }.getOrDefault(url)
}
