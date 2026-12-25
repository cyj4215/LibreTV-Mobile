package com.cyj4215.libretvmobile.data.repository

import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.AppStatus
import com.cyj4215.libretvmobile.data.api.DiscoverCatalog
import com.cyj4215.libretvmobile.data.api.LibreTvApiClient
import com.cyj4215.libretvmobile.data.api.LiveSourceConfig
import com.cyj4215.libretvmobile.data.api.RecommendItem
import com.cyj4215.libretvmobile.data.api.RecommendPreference
import com.cyj4215.libretvmobile.data.api.RecommendSource
import com.cyj4215.libretvmobile.data.api.SearchFailure
import com.cyj4215.libretvmobile.data.api.SearchItem
import com.cyj4215.libretvmobile.data.api.SearchResult
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.data.api.UrlNormalizer
import com.cyj4215.libretvmobile.data.api.VideoDetail
import com.cyj4215.libretvmobile.data.direct.DirectCms
import com.cyj4215.libretvmobile.data.direct.DirectCmsClient
import com.cyj4215.libretvmobile.data.direct.DirectImportSummary
import com.cyj4215.libretvmobile.data.direct.DirectSourceList
import com.cyj4215.libretvmobile.data.direct.DirectSourceListParser
import com.cyj4215.libretvmobile.data.direct.DirectSubscription
import com.cyj4215.libretvmobile.data.local.AppPreferences
import com.cyj4215.libretvmobile.data.local.PlaybackSettings
import com.cyj4215.libretvmobile.data.local.SecureSessionStore
import com.cyj4215.libretvmobile.data.local.ServerDiscoveryDefaults
import com.cyj4215.libretvmobile.data.local.ServerCapabilities
import com.cyj4215.libretvmobile.data.local.ServerProfile
import com.cyj4215.libretvmobile.data.local.SourceHealth
import com.cyj4215.libretvmobile.data.local.SourceHealthActions
import com.cyj4215.libretvmobile.data.local.ThemeMode
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import java.net.URI

sealed interface ConnectResult {
    data class Connected(val status: AppStatus) : ConnectResult
    data object NotConfigured : ConnectResult
    data class PasswordRequired(val baseUrl: String) : ConnectResult
    data class Failure(
        val message: String,
        val requiresLogin: Boolean = false,
        val baseUrl: String? = null,
    ) : ConnectResult
}

interface ConnectionRepository {
    suspend fun loadSavedSession(): ConnectResult
    suspend fun connect(baseUrl: String, password: String?): ConnectResult
}

interface SearchRepository {
    suspend fun hasEnabledSources(): Boolean
    suspend fun enabledSources(): List<SourceConfig>
    suspend fun search(
        keyword: String,
        sources: List<SourceConfig>? = null,
    ): ApiResult<SearchResult>
}

interface DetailRepository : SearchRepository {
    suspend fun detail(item: SearchItem): ApiResult<VideoDetail>
    fun resolveSource(item: SearchItem): SourceConfig?
}

interface SourcesRepository {
    suspend fun currentSources(): List<SourceConfig>
    suspend fun refreshSourcesFromServer(): ApiResult<List<SourceConfig>>
    suspend fun addManualSource(name: String, url: String, detail: String)
    suspend fun setSourceEnabled(id: String, enabled: Boolean)
    suspend fun health(): Map<String, SourceHealth>
    suspend fun testSource(id: String): ApiResult<SourceHealth>
    suspend fun updateManualSource(id: String, name: String, url: String, detail: String)
    suspend fun deleteManualSource(id: String)
    suspend fun importDirectSources(text: String): ApiResult<DirectImportSummary>
    suspend fun addDirectSubscription(url: String): ApiResult<DirectImportSummary>
    suspend fun refreshDirectSubscription(url: String): ApiResult<DirectImportSummary>
    suspend fun deleteDirectSubscription(url: String)
    suspend fun deleteDirectSource(id: String)
    suspend fun currentDirectSubscriptions(): List<DirectSubscription>
}

interface SettingsRepository {
    suspend fun currentServerUrl(): String
    suspend fun currentServerProfile(): ServerProfile?
    suspend fun currentSourceCount(): Int
    suspend fun currentLiveSourceCount(): Int
    suspend fun currentPlaybackSettings(): PlaybackSettings
    suspend fun updatePlaybackSettings(settings: PlaybackSettings)
    suspend fun currentThemeMode(): ThemeMode
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun currentShowLiveTab(): Boolean
    suspend fun setShowLiveTab(enabled: Boolean)
    suspend fun logout()
}

typealias ApiFactory = (
    baseUrl: String,
    cookieProvider: () -> String?,
    cookieWriter: (String?) -> Unit,
) -> LibreTvApiClient

class LibreTvRepository(
    private val apiFactory: ApiFactory,
    private val preferences: AppPreferences,
    private val sessionStore: SecureSessionStore,
    private val sourceHealthStore: SourceHealthActions? = null,
    private val onSessionExpired: () -> Unit = {},
    private val directCms: DirectCms = DirectCmsClient(),
) : ConnectionRepository, DetailRepository, SourcesRepository, SettingsRepository, DiscoverRepository {
    @Volatile
    private var cachedSources: List<SourceConfig> = emptyList()

    override suspend fun loadSavedSession(): ConnectResult {
        val baseUrl = preferences.serverUrl.first()
        if (baseUrl.isBlank()) return ConnectResult.NotConfigured

        var cookie = sessionStore.readCookie()
        val api = apiFactory(baseUrl, { cookie }, { cookie = it })
        return when (val status = api.status()) {
            is ApiResult.Success -> {
                when {
                    !status.value.passwordRequired -> ConnectResult.Failure(
                        "服务器未配置 PASSWORD，请先在 VPS 上配置访问密码",
                        baseUrl = baseUrl,
                    )
                    !status.value.verified -> {
                        sessionStore.clear()
                        ConnectResult.PasswordRequired(baseUrl)
                    }
                    else -> {
                        persistConnected(baseUrl, cookie, status.value, resetSources = false)
                        ConnectResult.Connected(status.value)
                    }
                }
            }
            is ApiResult.HttpFailure -> {
                if (status.code == 401) {
                    sessionStore.clear()
                    ConnectResult.Failure("登录已过期，请重新登录", requiresLogin = true, baseUrl = baseUrl)
                } else {
                    ConnectResult.Failure(status.message, baseUrl = baseUrl)
                }
            }
            is ApiResult.NetworkFailure -> ConnectResult.Failure(status.message, baseUrl = baseUrl)
            is ApiResult.ParseFailure -> ConnectResult.Failure(status.message, baseUrl = baseUrl)
        }
    }

    override suspend fun connect(baseUrl: String, password: String?): ConnectResult {
        val normalizedBase = UrlNormalizer.normalizeBaseUrl(baseUrl).getOrElse {
            return ConnectResult.Failure(it.message ?: "服务器地址无效")
        }
        val previousBase = preferences.serverUrl.first()
        var cookie = if (normalizedBase == previousBase) sessionStore.readCookie() else null
        val api = apiFactory(normalizedBase, { cookie }, { cookie = it })

        val status = api.status()
        if (status !is ApiResult.Success) {
            return status.toConnectFailure(normalizedBase)
        }
        if (!status.value.passwordRequired) {
            return ConnectResult.Failure(
                "服务器未配置 PASSWORD，请先在 VPS 上配置访问密码",
                baseUrl = normalizedBase,
            )
        }
        if (!status.value.verified) {
            if (password.isNullOrBlank()) return ConnectResult.PasswordRequired(normalizedBase)
            when (val login = api.login(password)) {
                is ApiResult.Success -> {
                    val verified = api.status()
                    if (verified !is ApiResult.Success) return verified.toConnectFailure(normalizedBase)
                    if (!verified.value.passwordRequired || !verified.value.verified) {
                        sessionStore.clear()
                        return ConnectResult.Failure(
                            "登录会话未生效，请检查反向代理是否允许 Cookie",
                            baseUrl = normalizedBase,
                        )
                    }
                    persistConnected(
                        baseUrl = normalizedBase,
                        cookie = cookie,
                        status = verified.value,
                        resetSources = normalizedBase != previousBase,
                    )
                    return ConnectResult.Connected(verified.value)
                }
                is ApiResult.HttpFailure -> return ConnectResult.Failure(login.message, baseUrl = normalizedBase)
                is ApiResult.NetworkFailure -> return ConnectResult.Failure(login.message, baseUrl = normalizedBase)
                is ApiResult.ParseFailure -> return ConnectResult.Failure(login.message, baseUrl = normalizedBase)
            }
        }

        persistConnected(
            baseUrl = normalizedBase,
            cookie = cookie,
            status = status.value,
            resetSources = normalizedBase != previousBase,
        )
        return ConnectResult.Connected(status.value)
    }

    suspend fun refreshSources(status: AppStatus): ApiResult<List<SourceConfig>> {
        val api = apiForSavedServer() ?: return ApiResult.NetworkFailure("尚未配置服务器")
        return refreshSourcesInternal(api, status)
    }

    override suspend fun currentSources(): List<SourceConfig> = preferences.sources.first()

    override suspend fun refreshSourcesFromServer(): ApiResult<List<SourceConfig>> {
        val api = apiForSavedServer() ?: return ApiResult.NetworkFailure("尚未配置服务器")
        return when (val status = api.status()) {
            is ApiResult.Success -> when {
                !status.value.passwordRequired -> ApiResult.HttpFailure(
                    503,
                    "服务器未配置 PASSWORD",
                )
                !status.value.verified -> {
                    clearExpiredSession()
                    ApiResult.HttpFailure(401, "登录已过期，请重新登录")
                }
                else -> refreshSourcesInternal(api, status.value)
            }
            is ApiResult.HttpFailure -> status.also { handleUnauthorized(it) }
            is ApiResult.NetworkFailure -> status
            is ApiResult.ParseFailure -> status
        }
    }

    override suspend fun currentServerUrl(): String = preferences.serverUrl.first()

    override suspend fun currentServerProfile(): ServerProfile? = preferences.serverProfile.first()

    override suspend fun currentSourceCount(): Int = preferences.sources.first().size

    override suspend fun currentLiveSourceCount(): Int = preferences.liveSources.first().size

    override suspend fun currentPlaybackSettings(): PlaybackSettings = preferences.settings.first()

    override suspend fun updatePlaybackSettings(settings: PlaybackSettings) {
        preferences.updateSettings(settings)
    }

    override suspend fun currentThemeMode(): ThemeMode = preferences.themeMode.first()

    override suspend fun setThemeMode(mode: ThemeMode) {
        preferences.setThemeMode(mode)
    }

    override suspend fun currentShowLiveTab(): Boolean = preferences.showLiveTab.first()

    override suspend fun setShowLiveTab(enabled: Boolean) {
        preferences.setShowLiveTab(enabled)
    }

    override suspend fun currentPreference(): RecommendPreference {
        val preference = preferences.recommendPreference.first()
            ?: RecommendPreference(
                source = preferences.serverDiscoveryDefaults.first()?.recommendSource
                    ?: RecommendSource.HOT_LIST,
            )
        return DiscoverCatalog.normalize(preference)
    }

    override suspend fun setPreference(preference: RecommendPreference) {
        preferences.setRecommendPreference(DiscoverCatalog.normalize(preference))
    }

    override suspend fun load(
        preference: RecommendPreference,
        pageStart: Int,
    ): ApiResult<List<RecommendItem>> {
        val normalized = DiscoverCatalog.normalize(preference)
        val api = apiForSavedServer() ?: return ApiResult.NetworkFailure("尚未配置服务器")
        val result = when (normalized.source) {
            RecommendSource.DOUBAN -> api.douban(
                type = normalized.doubanType,
                tag = normalized.doubanTag,
                pageStart = pageStart,
                pageSize = DiscoverCatalog.DOUBAN_PAGE_SIZE,
            )
            RecommendSource.HOT_LIST -> api.hotList(normalized.hotListId)
        }
        handleUnauthorized(result)
        return result
    }

    override suspend fun search(
        keyword: String,
        sources: List<SourceConfig>?,
    ): ApiResult<SearchResult> {
        val targets = (sources ?: preferences.sources.first()).filter(SourceConfig::enabled)
        if (targets.isEmpty()) return ApiResult.ParseFailure("尚未配置可用片源")
        val directTargets = targets.filter { SourceOrigin.DIRECT in it.origins }
        val serverTargets = targets.filterNot { SourceOrigin.DIRECT in it.origins }
        if (serverTargets.isEmpty()) {
            return directCms.search(keyword, directTargets)
        }
        return coroutineScope {
            val serverDeferred = async {
                val api = apiForSavedServer()
                    ?: return@async ApiResult.NetworkFailure("尚未配置服务器")
                api.search(keyword, serverTargets).also { handleUnauthorized(it) }
            }
            val directDeferred = directTargets.takeIf { it.isNotEmpty() }?.let {
                async { directCms.search(keyword, directTargets) }
            }
            val serverResult = serverDeferred.await()
            val directResult = directDeferred?.await()
            when {
                directResult == null -> serverResult
                serverResult is ApiResult.HttpFailure && serverResult.code == 401 -> serverResult
                else -> mergeSearchResults(serverResult, directResult, keyword)
            }
        }
    }

    private fun mergeSearchResults(
        serverResult: ApiResult<SearchResult>,
        directResult: ApiResult<SearchResult>,
        keyword: String,
    ): ApiResult<SearchResult> {
        val directValue = (directResult as? ApiResult.Success)?.value
        return when {
            serverResult is ApiResult.Success && directValue != null ->
                ApiResult.Success(SearchAggregator.merge(serverResult.value, directValue, keyword))
            serverResult is ApiResult.Success -> ApiResult.Success(
                SearchAggregator.merge(
                    serverResult.value,
                    SearchResult(
                        items = emptyList(),
                        failedSources = 1,
                        failures = listOf(
                            SearchFailure(
                                sourceKey = "",
                                sourceName = "直连片源",
                                message = directResult.failureMessage(),
                            ),
                        ),
                    ),
                    keyword,
                ),
            )
            directValue != null -> ApiResult.Success(
                SearchAggregator.merge(
                    server = SearchResult(emptyList(), 0, emptyList()),
                    direct = directValue,
                    keyword = keyword,
                    extraServerFailure = SearchFailure(
                        sourceKey = "",
                        sourceName = "服务端",
                        message = serverResult.failureMessage(),
                    ),
                ),
            )
            else -> serverResult
        }
    }

    private fun ApiResult<*>.failureMessage(): String = when (this) {
        is ApiResult.HttpFailure -> message
        is ApiResult.NetworkFailure -> message
        is ApiResult.ParseFailure -> message
        is ApiResult.Success -> ""
    }

    override suspend fun enabledSources(): List<SourceConfig> =
        preferences.sources.first().filter(SourceConfig::enabled)

    override suspend fun hasEnabledSources(): Boolean =
        preferences.sources.first().any(SourceConfig::enabled)

    override suspend fun detail(item: SearchItem): ApiResult<VideoDetail> {
        ensureSourcesCache()
        val source = resolveSource(item)
            ?: return ApiResult.ParseFailure("未找到对应片源，请刷新片源列表后重试")
        if (SourceOrigin.DIRECT in source.origins) {
            return directCms.detail(item.vodId, source)
        }
        val api = apiForSavedServer() ?: return ApiResult.NetworkFailure("尚未配置服务器")
        return api.detail(item.vodId, source).also { handleUnauthorized(it) }
    }

    override fun resolveSource(item: SearchItem): SourceConfig? {
        if (item.sourceUrl.isNotBlank()) {
            val canonical = UrlNormalizer.canonicalSourceUrl(item.sourceUrl).getOrNull()
            cachedSources.firstOrNull {
                canonical != null && UrlNormalizer.canonicalSourceUrl(it.url).getOrNull() == canonical
            }?.let { return it }
            return SourceConfig(
                id = UrlNormalizer.sourceId(item.sourceUrl),
                key = item.sourceKey,
                name = item.sourceName.ifBlank { hostOf(item.sourceUrl) },
                url = item.sourceUrl,
                origins = setOf(SourceOrigin.MANUAL),
            )
        }
        return cachedSources.firstOrNull {
            item.sourceKey.isNotBlank() && it.key == item.sourceKey
        } ?: cachedSources.firstOrNull {
            item.sourceName.isNotBlank() && it.name == item.sourceName
        }
    }

    override suspend fun addManualSource(name: String, url: String, detail: String) {
        val canonical = UrlNormalizer.canonicalSourceUrl(url).getOrNull() ?: return
        ensureSourcesCache()
        val current = cachedSources
        val existing = current.firstOrNull {
            UrlNormalizer.canonicalSourceUrl(it.url).getOrNull() == canonical
        }
        val updated = if (existing != null) {
            current.map {
                if (it.id == existing.id) {
                    it.copy(
                        name = name.ifBlank { it.name },
                        url = url.trim(),
                        detail = detail.trim(),
                        origins = it.origins + SourceOrigin.MANUAL,
                    )
                } else {
                    it
                }
            }
        } else {
            current + SourceConfig(
                id = UrlNormalizer.sourceId(canonical),
                name = name.ifBlank { hostOf(url) },
                url = url.trim(),
                detail = detail.trim(),
                origins = setOf(SourceOrigin.MANUAL),
                sortOrder = current.size,
            )
        }
        persistSources(updated)
    }

    override suspend fun setSourceEnabled(id: String, enabled: Boolean) {
        ensureSourcesCache()
        persistSources(cachedSources.map { if (it.id == id) it.copy(enabled = enabled) else it })
    }

    override suspend fun health(): Map<String, SourceHealth> =
        sourceHealthStore?.health?.first().orEmpty()

    override suspend fun testSource(id: String): ApiResult<SourceHealth> {
        ensureSourcesCache()
        val source = cachedSources.firstOrNull { it.id == id }
            ?: return ApiResult.ParseFailure("片源不存在，请刷新后重试")
        if (SourceOrigin.DIRECT in source.origins) {
            return when (val result = directCms.test(source)) {
                is ApiResult.Success -> ApiResult.Success(markSourceHealthy(id))
                is ApiResult.HttpFailure -> {
                    recordSourceFailure(id, "http_${result.code}")
                    result
                }
                is ApiResult.NetworkFailure -> {
                    recordSourceFailure(id, "network")
                    result
                }
                is ApiResult.ParseFailure -> {
                    recordSourceFailure(id, "parse")
                    result
                }
            }
        }
        val api = apiForSavedServer() ?: return ApiResult.NetworkFailure("尚未配置服务器")
        val probe = source.copy(enabled = true)
        return when (val result = api.search(SOURCE_TEST_KEYWORD, listOf(probe))) {
            is ApiResult.Success -> {
                val failure = result.value.failures.firstOrNull { it.matchesSource(source) }
                if (failure != null) {
                    recordSourceFailure(id, "source_failure")
                    ApiResult.ParseFailure(failure.message.ifBlank { "片源返回失败" })
                } else {
                    ApiResult.Success(markSourceHealthy(id))
                }
            }
            is ApiResult.HttpFailure -> {
                if (result.code == 401) {
                    // Session expiry is not a source failure: surface it through the shared
                    // session-expired path so the user can re-login.
                    clearExpiredSession()
                } else {
                    recordSourceFailure(id, "http_${result.code}")
                }
                result
            }
            is ApiResult.NetworkFailure -> {
                recordSourceFailure(id, "network")
                result
            }
            is ApiResult.ParseFailure -> {
                recordSourceFailure(id, "parse")
                result
            }
        }
    }

    override suspend fun updateManualSource(id: String, name: String, url: String, detail: String) {
        ensureSourcesCache()
        val existing = cachedSources.firstOrNull { it.id == id }
            ?: throw IllegalArgumentException("片源不存在，请刷新后重试")
        if (SourceOrigin.MANUAL !in existing.origins) {
            throw IllegalArgumentException("只能编辑手动添加的片源")
        }
        val trimmedUrl = url.trim()
        if (trimmedUrl.isEmpty()) throw IllegalArgumentException("片源 API 地址不能为空")
        val canonical = UrlNormalizer.canonicalSourceUrl(trimmedUrl).getOrNull()
            ?: throw IllegalArgumentException("片源 API 地址无效")
        val duplicated = cachedSources.any { candidate ->
            candidate.id != id &&
                UrlNormalizer.canonicalSourceUrl(candidate.url).getOrNull() == canonical
        }
        if (duplicated) throw IllegalArgumentException("该片源地址已存在")
        persistSources(
            cachedSources.map {
                if (it.id == id) {
                    it.copy(
                        id = UrlNormalizer.sourceId(canonical),
                        name = name.trim().ifBlank { it.name },
                        url = trimmedUrl,
                        detail = detail.trim(),
                    )
                } else {
                    it
                }
            },
        )
    }

    override suspend fun deleteManualSource(id: String) {
        ensureSourcesCache()
        val existing = cachedSources.firstOrNull { it.id == id } ?: return
        if (SourceOrigin.MANUAL !in existing.origins) return
        persistSources(
            if (existing.origins.size > 1) {
                cachedSources.map {
                    if (it.id == id) it.copy(origins = it.origins - SourceOrigin.MANUAL) else it
                }
            } else {
                cachedSources.filterNot { it.id == id }
            },
        )
    }

    override suspend fun importDirectSources(text: String): ApiResult<DirectImportSummary> {
        val parsed = try {
            DirectSourceListParser.parse(text)
        } catch (error: IllegalArgumentException) {
            val message = error.message.orEmpty()
            if (message.startsWith(INVALID_JSON_PREFIX)) {
                return ApiResult.ParseFailure("$INVALID_JSON_PREFIX（格式错误）")
            }
            return ApiResult.ParseFailure(error.message ?: "配置格式不正确")
        }
        return ApiResult.Success(persistDirectImport(parsed, subscription = null))
    }

    override suspend fun addDirectSubscription(url: String): ApiResult<DirectImportSummary> =
        loadAndPersistDirectSubscription(url)

    override suspend fun refreshDirectSubscription(url: String): ApiResult<DirectImportSummary> =
        loadAndPersistDirectSubscription(url)

    private suspend fun loadAndPersistDirectSubscription(url: String): ApiResult<DirectImportSummary> {
        val normalized = DirectSubscription.normalizeUrl(url)
        if (!normalized.startsWith("http://", true) && !normalized.startsWith("https://", true)) {
            return ApiResult.ParseFailure("无效的订阅地址")
        }
        return when (val fetched = directCms.fetchSourceList(normalized)) {
            is ApiResult.Success -> {
                val existing = preferences.directSubscriptions.first().firstOrNull { it.url == normalized }
                val name = fetched.value.name?.takeIf { it.isNotBlank() }
                    ?: existing?.name?.takeIf { it.isNotBlank() }
                    ?: hostOf(normalized)
                ApiResult.Success(
                    persistDirectImport(
                        fetched.value,
                        DirectSubscription(normalized, name, System.currentTimeMillis()),
                    ),
                )
            }
            is ApiResult.HttpFailure -> fetched
            is ApiResult.NetworkFailure -> fetched
            is ApiResult.ParseFailure -> fetched
        }
    }

    override suspend fun deleteDirectSubscription(url: String) {
        val normalized = DirectSubscription.normalizeUrl(url)
        ensureSourcesCache()
        val updated = cachedSources.mapNotNull { source ->
            if (source.subscriptionUrl != normalized) {
                source
            } else if (SourceOrigin.DIRECT !in source.origins) {
                source.copy(subscriptionUrl = "")
            } else if (source.origins.size > 1) {
                source.copy(origins = source.origins - SourceOrigin.DIRECT, subscriptionUrl = "")
            } else {
                null
            }
        }
        persistSources(updated)
        deleteDirectSubscriptionLiveSources(normalized)
        preferences.setDirectSubscriptions(
            preferences.directSubscriptions.first().filterNot { it.url == normalized },
        )
    }

    override suspend fun deleteDirectSource(id: String) {
        ensureSourcesCache()
        val existing = cachedSources.firstOrNull { it.id == id } ?: return
        if (SourceOrigin.DIRECT !in existing.origins) return
        val updated = if (existing.origins.size > 1) {
            cachedSources.map {
                if (it.id == id) it.copy(origins = it.origins - SourceOrigin.DIRECT, subscriptionUrl = "") else it
            }
        } else {
            cachedSources.filterNot { it.id == id }
        }
        persistSources(updated)
    }

    override suspend fun currentDirectSubscriptions(): List<DirectSubscription> =
        preferences.directSubscriptions.first()

    private suspend fun persistDirectImport(
        payload: DirectSourceList,
        subscription: DirectSubscription?,
    ): DirectImportSummary {
        ensureSourcesCache()
        val current = cachedSources
        val incoming = payload.sources.map { it.copy(subscriptionUrl = subscription?.url.orEmpty()) }
        val remainingDirect = current.filter { source ->
            SourceOrigin.DIRECT in source.origins &&
                (subscription == null || source.subscriptionUrl != subscription.url)
        }
        val incomingByKey = incoming.associateBy(::canonicalKey)
        val existingOrdered = remainingDirect.map { existing ->
            incomingByKey[canonicalKey(existing)] ?: existing
        }
        val remainingKeys = remainingDirect.map(::canonicalKey).toSet()
        val appended = incoming.filterNot { canonicalKey(it) in remainingKeys }
        val merged = SourceMerger.merge(
            current = current,
            serverDefaults = current.filter {
                SourceOrigin.SERVER_DEFAULT in it.origins || SourceOrigin.SERVER_SUBSCRIPTION in it.origins
            },
            subscriptionSources = emptyList(),
            manual = current.filter { SourceOrigin.MANUAL in it.origins },
            direct = existingOrdered + appended,
        )
        persistSources(merged)
        persistDirectLiveSources(payload.liveSources, subscription)
        if (subscription != null) {
            val subscriptions = preferences.directSubscriptions.first()
                .filterNot { it.url == subscription.url } + subscription
            preferences.setDirectSubscriptions(subscriptions.sortedBy { it.url })
        }
        return DirectImportSummary(
            subscriptionName = subscription?.name,
            imported = payload.sources.size,
            importedLive = payload.liveSources.size,
            duplicates = payload.duplicates,
            invalid = payload.invalid,
            skippedByReason = payload.skippedByReason,
            truncated = payload.truncated,
            subscriptionUrl = subscription?.url,
        )
    }

    /**
     * 落库直连直播源（规格 §6.4）：incoming 带订阅归属；同 URL 的既有条目原位替换（保留启停/顺序），
     * 新增条目追加在末尾；该订阅名下不再出现的旧条目按共享来源剥离或移除；再经 LiveSourceMerger 与
     * 服务端/手动来源合并。
     */
    private suspend fun persistDirectLiveSources(
        incomingPayload: List<LiveSourceConfig>,
        subscription: DirectSubscription?,
    ) {
        val subscriptionUrl = subscription?.url.orEmpty()
        val incoming = incomingPayload.map { it.copy(subscriptionUrl = subscriptionUrl) }
        val current = preferences.liveSources.first()
        val remainingDirect = current.filter { source ->
            SourceOrigin.DIRECT in source.origins &&
                (subscription == null || source.subscriptionUrl != subscription.url)
        }
        val incomingByKey = incoming.associateBy(::canonicalLiveKey)
        val existingOrdered = remainingDirect.map { existing ->
            incomingByKey[canonicalLiveKey(existing)] ?: existing
        }
        val remainingKeys = remainingDirect.map(::canonicalLiveKey).toSet()
        val appended = incoming.filterNot { canonicalLiveKey(it) in remainingKeys }
        val merged = LiveSourceMerger.merge(
            current = current,
            serverDefaults = current.filter {
                SourceOrigin.SERVER_DEFAULT in it.origins || SourceOrigin.SERVER_SUBSCRIPTION in it.origins
            },
            subscriptionSources = emptyList(),
            manual = current.filter { SourceOrigin.MANUAL in it.origins },
            direct = existingOrdered + appended,
        )
        preferences.setLiveSources(merged)
    }

    /** 删除订阅名下直播源：多来源只剥离 DIRECT 并清空归属，单来源整条移除。 */
    private suspend fun deleteDirectSubscriptionLiveSources(normalizedUrl: String) {
        val current = preferences.liveSources.first()
        val updated = current.mapNotNull { source ->
            if (source.subscriptionUrl != normalizedUrl) {
                source
            } else if (SourceOrigin.DIRECT !in source.origins) {
                source.copy(subscriptionUrl = "")
            } else if (source.origins.size > 1) {
                source.copy(origins = source.origins - SourceOrigin.DIRECT, subscriptionUrl = "")
            } else {
                null
            }
        }
        preferences.setLiveSources(updated)
    }

    private fun canonicalLiveKey(source: LiveSourceConfig): String =
        UrlNormalizer.canonicalSourceUrl(source.url).getOrElse { source.url.trim() }

    override suspend fun logout() {
        val direct = preferences.sources.first()
            .filter { SourceOrigin.DIRECT in it.origins }
            .map { it.copy(origins = setOf(SourceOrigin.DIRECT)) }
        val directLive = retainedDirectLiveSources(preferences.liveSources.first())
        sessionStore.clear()
        preferences.clearServerConfig()
        if (direct.isNotEmpty()) preferences.setSources(direct)
        if (directLive.isNotEmpty()) preferences.setLiveSources(directLive)
        sourceHealthStore?.clear()
        cachedSources = direct
    }

    private suspend fun markSourceHealthy(sourceId: String): SourceHealth {
        val now = System.currentTimeMillis()
        sourceHealthStore?.recordSuccess(sourceId, now)
        return sourceHealthStore?.health?.first()?.get(sourceId)
            ?: SourceHealth(lastCheckedAt = now, lastSuccessAt = now)
    }

    private suspend fun recordSourceFailure(sourceId: String, kind: String) {
        sourceHealthStore?.recordFailure(sourceId, kind)
    }

    private fun SearchFailure.matchesSource(source: SourceConfig): Boolean =
        (sourceKey.isNotBlank() && sourceKey == source.key) ||
            (sourceName.isNotBlank() && sourceName == source.name)

    private suspend fun persistConnected(
        baseUrl: String,
        cookie: String?,
        status: AppStatus,
        resetSources: Boolean,
    ) {
        preferences.setServerUrl(baseUrl)
        if (cookie.isNullOrBlank()) sessionStore.clear() else sessionStore.saveCookie(cookie)
        if (resetSources) {
            val direct = preferences.sources.first()
                .filter { SourceOrigin.DIRECT in it.origins }
                .map { it.copy(origins = setOf(SourceOrigin.DIRECT)) }
            val directLive = retainedDirectLiveSources(preferences.liveSources.first())
            preferences.setSources(emptyList())
            preferences.setLiveSources(emptyList())
            if (direct.isNotEmpty()) preferences.setSources(direct)
            if (directLive.isNotEmpty()) preferences.setLiveSources(directLive)
        }
        preferences.setServerDiscoveryDefaults(
            ServerDiscoveryDefaults(
                recommendSource = status.defaultRecommendSource,
                imageMode = status.defaultImageMode,
            ),
        )
        preferences.setServerProfile(status.toServerProfile())
        val api = apiFactory(baseUrl, { cookie }, { _ -> })
        refreshSourcesInternal(api, status)
    }

    /** 登出/切换服务器时保留的直连直播源：origins 归一为 {DIRECT}，已有条目字段与顺序不变。 */
    private fun retainedDirectLiveSources(current: List<LiveSourceConfig>): List<LiveSourceConfig> =
        current
            .filter { SourceOrigin.DIRECT in it.origins }
            .map { it.copy(origins = setOf(SourceOrigin.DIRECT)) }

    private suspend fun refreshSourcesInternal(
        api: LibreTvApiClient,
        status: AppStatus,
    ): ApiResult<List<SourceConfig>> {
        preferences.setServerDiscoveryDefaults(
            ServerDiscoveryDefaults(
                recommendSource = status.defaultRecommendSource,
                imageMode = status.defaultImageMode,
            ),
        )
        val current = preferences.sources.first()
        val manual = current.filter { SourceOrigin.MANUAL in it.origins }
        val currentLive = preferences.liveSources.first()
        val manualLive = currentLive.filter { SourceOrigin.MANUAL in it.origins }
        val directLive = currentLive.filter { SourceOrigin.DIRECT in it.origins }
        val subscriptionSources = mutableListOf<SourceConfig>()
        val subscriptionLiveSources = mutableListOf<com.cyj4215.libretvmobile.data.api.LiveSourceConfig>()
        var subscriptionFailures = 0
        status.defaultSubscriptions
            .distinctBy { it.url.trim() }
            .forEach { subscription ->
                when (val loaded = api.subscriptionSourcePayload(subscription.url.trim())) {
                    is ApiResult.Success -> {
                        subscriptionSources += loaded.value.sources
                        subscriptionLiveSources += loaded.value.liveSources
                    }
                    else -> {
                        subscriptionFailures++
                        handleUnauthorized(loaded)
                    }
                }
            }

        val merged = SourceMerger.merge(
            current = current,
            serverDefaults = status.defaultSources,
            subscriptionSources = subscriptionSources,
            manual = manual,
            direct = current.filter { SourceOrigin.DIRECT in it.origins },
        )
        val mergedLive = LiveSourceMerger.merge(
            current = currentLive,
            serverDefaults = status.defaultLiveSources,
            subscriptionSources = subscriptionLiveSources,
            manual = manualLive,
            direct = directLive,
        )
        persistSources(merged)
        preferences.setLiveSources(mergedLive)
        return if (merged.isEmpty() && subscriptionFailures > 0) {
            ApiResult.NetworkFailure("片源订阅加载失败，请稍后重试")
        } else {
            ApiResult.Success(merged)
        }
    }

    private suspend fun apiForSavedServer(): LibreTvApiClient? {
        val baseUrl = preferences.serverUrl.first().takeIf(String::isNotBlank) ?: return null
        var cookie = sessionStore.readCookie()
        return apiFactory(baseUrl, { cookie }, { cookie = it })
    }

    private suspend fun ensureSourcesCache() {
        cachedSources = preferences.sources.first()
    }

    private suspend fun persistSources(sources: List<SourceConfig>) {
        cachedSources = sources
        preferences.setSources(sources)
    }

    private fun ApiResult<*>.toConnectFailure(baseUrl: String): ConnectResult = when (this) {
        is ApiResult.HttpFailure -> ConnectResult.Failure(message, baseUrl = baseUrl)
        is ApiResult.NetworkFailure -> ConnectResult.Failure(message, baseUrl = baseUrl)
        is ApiResult.ParseFailure -> ConnectResult.Failure(message, baseUrl = baseUrl)
        is ApiResult.Success -> error("success cannot be converted to failure")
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

    private fun canonicalKey(source: SourceConfig): String =
        UrlNormalizer.canonicalSourceUrl(source.url).getOrElse { source.url.trim() }

    private fun hostOf(url: String): String =
        runCatching { URI(url).host.orEmpty() }.getOrDefault(url)

    private fun AppStatus.toServerProfile(): ServerProfile = ServerProfile(
        version = version.trim().ifBlank { "未知" },
        capabilities = ServerCapabilities(
            hasDiscoveryDefaults = defaultRecommendSource != null,
            hasLiveSources = defaultLiveSources.isNotEmpty(),
            hasSubscriptions = defaultSubscriptions.isNotEmpty(),
        ),
        lastCheckedAt = System.currentTimeMillis(),
    )

    private companion object {
        const val SOURCE_TEST_KEYWORD = "1"
        const val INVALID_JSON_PREFIX = "配置不是有效的 JSON"
    }

}
