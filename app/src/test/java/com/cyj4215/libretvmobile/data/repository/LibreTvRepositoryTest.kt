package com.cyj4215.libretvmobile.data.repository

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.AppStatus
import com.cyj4215.libretvmobile.data.api.ImageMode
import com.cyj4215.libretvmobile.data.api.LibreTvApiClient
import com.cyj4215.libretvmobile.data.api.LiveEpg
import com.cyj4215.libretvmobile.data.api.LivePlaylist
import com.cyj4215.libretvmobile.data.api.LiveSourceConfig
import com.cyj4215.libretvmobile.data.api.RecommendItem
import com.cyj4215.libretvmobile.data.api.RecommendPreference
import com.cyj4215.libretvmobile.data.api.RecommendSource
import com.cyj4215.libretvmobile.data.api.SearchFailure
import com.cyj4215.libretvmobile.data.api.SearchItem
import com.cyj4215.libretvmobile.data.api.SearchResult
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceListPayload
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.data.api.SubscriptionConfig
import com.cyj4215.libretvmobile.data.api.UrlNormalizer
import com.cyj4215.libretvmobile.data.api.VideoDetail
import com.cyj4215.libretvmobile.data.api.VideoInfo
import com.cyj4215.libretvmobile.data.local.AppPreferences
import com.cyj4215.libretvmobile.data.local.SecureSessionStore
import com.cyj4215.libretvmobile.data.local.SourceHealth
import com.cyj4215.libretvmobile.data.local.SourceHealthActions
import com.cyj4215.libretvmobile.data.local.SessionCipher
import com.cyj4215.libretvmobile.data.local.ServerDiscoveryDefaults
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class LibreTvRepositoryTest {
    @Test
    fun loadSavedSession_withoutServer_returnsNotConfigured() = runTest {
        val support = createSupport()
        val repository = support.repository { base, provider, writer ->
            FakeApi(base, provider, writer)
        }

        val result = repository.loadSavedSession()

        assertTrue(result is ConnectResult.NotConfigured)
    }

    @Test
    fun connect_serverWithoutPassword_returnsConfigurationFailure() = runTest {
        val support = createSupport()
        val api = FakeApi("", { null }, {})
        api.statusResults += ApiResult.Success(
            status(verified = false, passwordRequired = false),
        )
        val repository = support.repository { _, _, _ -> api }

        val result = repository.connect("source.example.com", password = null)

        assertTrue(result is ConnectResult.Failure)
        assertTrue((result as ConnectResult.Failure).message.contains("PASSWORD"))
        assertEquals("", support.preferences.serverUrl.first())
    }

    @Test
    fun login_successButStatusUnverified_returnsFailure() = runTest {
        val support = createSupport()
        val api = FakeApi("", { null }, {})
        api.statusResults += ApiResult.Success(
            status(verified = false, passwordRequired = true),
        )
        api.statusResults += ApiResult.Success(
            status(verified = false, passwordRequired = true),
        )
        api.loginResult = ApiResult.Success(status(verified = true, passwordRequired = true))
        val repository = support.repository { _, _, _ -> api }

        val result = repository.connect("https://tv.example.com", password = "secret")

        assertTrue(result is ConnectResult.Failure)
        assertEquals("", support.preferences.serverUrl.first())
        assertNull(support.sessionStore.readCookie())
    }

    @Test
    fun connect_statusWithPasswordRequired_returnsPasswordRequired() = runTest {
        val support = createSupport()
        val api = FakeApi("", { null }, {})
        api.statusResults += ApiResult.Success(status(verified = false, passwordRequired = true))
        val repository = support.repository { _, _, _ -> api }

        val result = repository.connect("https://tv.example.com", password = null)

        assertTrue(result is ConnectResult.PasswordRequired)
        assertEquals("", support.preferences.serverUrl.first())
    }

    @Test
    fun connect_loginFailure_keepsPreviousSession() = runTest {
        val support = createSupport()
        support.preferences.setServerUrl("https://old.example.com")
        support.sessionStore.saveCookie("ltv_session=old")
        val api = FakeApi("", { null }, {})
        api.statusResults += ApiResult.Success(status(verified = false, passwordRequired = true))
        api.loginResult = ApiResult.HttpFailure(401, "密码错误")
        val repository = support.repository { _, _, _ -> api }

        val result = repository.connect("https://new.example.com", password = "wrong")

        assertTrue(result is ConnectResult.Failure)
        assertEquals("https://old.example.com", support.preferences.serverUrl.first())
        assertEquals("ltv_session=old", support.sessionStore.readCookie())
    }

    @Test
    fun loadSavedSession_http401_clearsSessionButKeepsServerUrl() = runTest {
        val support = createSupport()
        support.preferences.setServerUrl("https://tv.example.com")
        support.sessionStore.saveCookie("ltv_session=stale")
        val api = FakeApi("", { null }, {})
        api.statusResults += ApiResult.HttpFailure(401, "需要登录")
        val repository = support.repository { _, _, _ -> api }

        val result = repository.loadSavedSession()

        assertTrue(result is ConnectResult.Failure)
        assertTrue((result as ConnectResult.Failure).requiresLogin)
        assertNull(support.sessionStore.readCookie())
        assertEquals("https://tv.example.com", support.preferences.serverUrl.first())
    }

    @Test
    fun refreshSources_loadsDefaultAndSubscriptionSourcesOnce() = runTest {
        val support = createSupport()
        support.preferences.setServerUrl("https://tv.example.com")
        support.sessionStore.saveCookie("ltv_session=abc")
        val defaultSource = source("默认源", "https://default.example.com/api.php/provide/vod")
        val subSource = source(
            name = "订阅源",
            url = "https://sub.example.com/api.php/provide/vod",
            origins = setOf(SourceOrigin.SERVER_SUBSCRIPTION),
        )
        val subscriptionUrl = "https://subs.example.com/list.json"
        val status = status(
            verified = true,
            defaultSources = listOf(defaultSource),
            defaultSubscriptions = listOf(
                SubscriptionConfig(subscriptionUrl),
                SubscriptionConfig(subscriptionUrl),
            ),
        )
        val api = FakeApi("", { null }, {})
        api.subscriptionResults[subscriptionUrl] = ApiResult.Success(listOf(subSource))
        val repository = support.repository { _, _, _ -> api }

        val result = repository.refreshSources(status)

        assertTrue(result is ApiResult.Success)
        assertEquals(listOf(defaultSource.id, subSource.id), support.preferences.sources.first().map { it.id })
        assertEquals(listOf(subscriptionUrl), api.subscriptionRequests)
    }


    @Test
    fun refreshSources_persistsDiscoveryDefaultsAndLiveSources() = runTest {
        val support = createSupport()
        support.preferences.setServerUrl("https://tv.example.com")
        support.sessionStore.saveCookie("ltv_session=abc")
        val live = LiveSourceConfig(
            id = "live-id",
            name = "央视直播",
            url = "https://live.example/list.m3u",
            epg = "https://live.example/epg.xml",
        )
        val status = status(
            verified = true,
            defaultLiveSources = listOf(live),
            defaultRecommendSource = RecommendSource.HOT_LIST,
            defaultImageMode = ImageMode.PROXY,
        )
        val repository = support.repository { _, _, _ -> FakeApi("", { null }, {}) }

        val result = repository.refreshSources(status)

        assertTrue(result is ApiResult.Success)
        assertEquals(
            ServerDiscoveryDefaults(RecommendSource.HOT_LIST, ImageMode.PROXY),
            support.preferences.serverDiscoveryDefaults.first(),
        )
        assertEquals("央视直播", support.preferences.liveSources.first().single().name)
    }

    @Test
    fun search_http401_clearsSessionAndEmitsExpired() = runTest {
        val support = createSupport()
        support.preferences.setServerUrl("https://tv.example.com")
        support.preferences.setSources(
            listOf(source("源", "https://source.example.com/api.php/provide/vod")),
        )
        support.sessionStore.saveCookie("ltv_session=stale")
        val api = FakeApi("", { null }, {})
        api.searchResult = ApiResult.HttpFailure(401, "需要登录")
        var expiredEmitted = false
        val repository = LibreTvRepository(
            apiFactory = { _, _, _ -> api },
            preferences = support.preferences,
            sessionStore = support.sessionStore,
            onSessionExpired = { expiredEmitted = true },
        )

        val result = repository.search("测试")

        assertTrue(result is ApiResult.HttpFailure)
        assertTrue(expiredEmitted)
        assertNull(support.sessionStore.readCookie())
        assertEquals("https://tv.example.com", support.preferences.serverUrl.first())
    }

    @Test
    fun detail_withoutSourceUrl_resolvesSourceByKeyOrName() = runTest {
        val support = createSupport()
        val source = source("片源 A", "https://a.example.com/api.php/provide/vod").copy(key = "custom_a")
        support.preferences.setServerUrl("https://tv.example.com")
        support.preferences.setSources(listOf(source))
        support.sessionStore.saveCookie("ltv_session=abc")
        val api = FakeApi("", { null }, {})
        api.detailResult = ApiResult.Success(
            VideoDetail(
                episodes = listOf("https://cdn.example.com/1.m3u8"),
                info = VideoInfo("测试", "", "", "", "", "", ""),
            ),
        )
        val repository = support.repository { _, _, _ -> api }
        val item = SearchItem(
            sourceKey = "custom_a",
            sourceName = "片源 A",
            sourceUrl = "",
            vodId = "123",
            name = "测试",
            pic = "",
            typeName = "",
            year = "",
            area = "",
            remarks = "",
        )

        val result = repository.detail(item)

        assertTrue(result is ApiResult.Success)
        assertEquals(source.url, api.detailSource?.url)
    }

    @Test
    fun detail_withUnknownSource_returnsActionableFailure() = runTest {
        val support = createSupport()
        support.preferences.setServerUrl("https://tv.example.com")
        support.preferences.setSources(emptyList())
        support.sessionStore.saveCookie("ltv_session=abc")
        val api = FakeApi("", { null }, {})
        val repository = support.repository { _, _, _ -> api }
        val item = SearchItem("unknown", "未知源", "", "1", "影片", "", "", "", "", "")

        val result = repository.detail(item)

        assertTrue(result is ApiResult.ParseFailure)
        assertTrue((result as ApiResult.ParseFailure).message.contains("片源"))
        assertNull(api.detailSource)
    }

    @Test
    fun discover_usesServerDefaultWhenNoUserPreference() = runTest {
        val support = createSupport()
        support.preferences.setServerDiscoveryDefaults(
            ServerDiscoveryDefaults(recommendSource = RecommendSource.HOT_LIST),
        )
        val repository = support.repository { _, _, _ -> FakeApi("", { null }, {}) }

        assertEquals(
            RecommendPreference(source = RecommendSource.HOT_LIST),
            repository.currentPreference(),
        )
    }

    @Test
    fun discover_usesUserOverride() = runTest {
        val support = createSupport()
        support.preferences.setServerDiscoveryDefaults(
            ServerDiscoveryDefaults(recommendSource = RecommendSource.HOT_LIST),
        )
        val override = RecommendPreference(
            source = RecommendSource.DOUBAN,
            doubanType = "tv",
            doubanTag = "国产剧",
        )
        support.preferences.setRecommendPreference(override)
        val repository = support.repository { _, _, _ -> FakeApi("", { null }, {}) }

        assertEquals(override, repository.currentPreference())
    }

    @Test
    fun discover_loadDoubanEncodesTypeTagAndPageStart() = runTest {
        val support = createSupport()
        support.preferences.setServerUrl("https://tv.example.com")
        support.sessionStore.saveCookie("ltv_session=abc")
        val api = FakeApi("", { null }, {})
        api.doubanResult = ApiResult.Success(emptyList())
        val repository = support.repository { _, _, _ -> api }
        val preference = RecommendPreference(
            source = RecommendSource.DOUBAN,
            doubanType = "movie",
            doubanTag = "热门",
        )

        val result = repository.load(preference, pageStart = 50)

        assertTrue(result is ApiResult.Success)
        assertEquals("movie", api.lastDoubanType)
        assertEquals("热门", api.lastDoubanTag)
        assertEquals(50, api.lastDoubanPageStart)
        assertEquals(50, api.lastDoubanPageSize)
    }

    @Test
    fun currentPreference_normalizesLegacyBaiduHotList() = runTest {
        val support = createSupport()
        support.preferences.setServerUrl("https://tv.example.com")
        support.preferences.setRecommendPreference(
            RecommendPreference(
                source = RecommendSource.HOT_LIST,
                hotListId = "baidu_teleplay",
            ),
        )
        val repository = support.repository { _, _, _ -> FakeApi("", { null }, {}) }

        assertEquals("douban_movie_weekly", repository.currentPreference().hotListId)
    }

    @Test
    fun discover_hotListNormalizesLegacyBaiduIdBeforeRequest() = runTest {
        val support = createSupport()
        support.preferences.setServerUrl("https://tv.example.com")
        val api = FakeApi("", { null }, {})
        api.hotListResult = ApiResult.Success(emptyList())
        val repository = support.repository { _, _, _ -> api }

        repository.load(
            RecommendPreference(
                source = RecommendSource.HOT_LIST,
                hotListId = "baidu_teleplay",
            ),
        )

        assertEquals("douban_movie_weekly", api.lastHotListId)
    }

    @Test
    fun discover_unauthorizedClearsSessionAndEmitsExpired() = runTest {
        val support = createSupport()
        support.preferences.setServerUrl("https://tv.example.com")
        support.sessionStore.saveCookie("ltv_session=abc")
        val api = FakeApi("", { null }, {})
        api.doubanResult = ApiResult.HttpFailure(401, "需要登录")
        var expiredEmitted = false
        val repository = LibreTvRepository(
            apiFactory = { _, _, _ -> api },
            preferences = support.preferences,
            sessionStore = support.sessionStore,
            onSessionExpired = { expiredEmitted = true },
        )

        val result = repository.load(RecommendPreference(RecommendSource.DOUBAN))

        assertTrue(result is ApiResult.HttpFailure)
        assertTrue(expiredEmitted)
        assertNull(support.sessionStore.readCookie())
    }

    @Test
    fun testSource_successRecordsHealth() = runTest {
        val support = createSupport()
        val source = source("待测源", "https://a.example.com/api.php/provide/vod")
        support.preferences.setServerUrl("https://tv.example.com")
        support.preferences.setSources(listOf(source))
        support.sessionStore.saveCookie("ltv_session=abc")
        val api = FakeApi("", { null }, {})
        api.searchResult = ApiResult.Success(SearchResult(emptyList(), 0))
        val health = FakeSourceHealthActions()
        val repository = LibreTvRepository(
            apiFactory = { _, _, _ -> api },
            preferences = support.preferences,
            sessionStore = support.sessionStore,
            sourceHealthStore = health,
        )

        val result = repository.testSource(source.id)

        assertTrue(result is ApiResult.Success)
        assertEquals(listOf(source.id), api.lastSearchSources?.map { it.id })
        val stored = health.state.value.getValue(source.id)
        assertEquals(0, stored.consecutiveFailures)
        assertTrue(stored.lastSuccessAt != null)
        assertTrue(stored.lastCheckedAt != null)
    }

    @Test
    fun testSource_failureRecordsHealth() = runTest {
        val support = createSupport()
        val source = source("待测源", "https://a.example.com/api.php/provide/vod")
        support.preferences.setServerUrl("https://tv.example.com")
        support.preferences.setSources(listOf(source))
        support.sessionStore.saveCookie("ltv_session=abc")
        val api = FakeApi("", { null }, {})
        api.searchResult = ApiResult.HttpFailure(500, "服务器错误")
        val health = FakeSourceHealthActions()
        val repository = LibreTvRepository(
            apiFactory = { _, _, _ -> api },
            preferences = support.preferences,
            sessionStore = support.sessionStore,
            sourceHealthStore = health,
        )

        val result = repository.testSource(source.id)

        assertTrue(result is ApiResult.HttpFailure)
        val stored = health.state.value.getValue(source.id)
        assertEquals("http_500", stored.lastFailureKind)
        assertEquals(1, stored.consecutiveFailures)
        assertNull(stored.lastSuccessAt)
    }

    @Test
    fun testSource_http401_clearsSessionWithoutRecordingSourceFailure() = runTest {
        val support = createSupport()
        val source = source("待测源", "https://a.example.com/api.php/provide/vod")
        support.preferences.setServerUrl("https://tv.example.com")
        support.preferences.setSources(listOf(source))
        support.sessionStore.saveCookie("ltv_session=abc")
        val api = FakeApi("", { null }, {})
        api.searchResult = ApiResult.HttpFailure(401, "需要登录")
        val health = FakeSourceHealthActions()
        var expiredEmitted = false
        val repository = LibreTvRepository(
            apiFactory = { _, _, _ -> api },
            preferences = support.preferences,
            sessionStore = support.sessionStore,
            sourceHealthStore = health,
            onSessionExpired = { expiredEmitted = true },
        )

        val result = repository.testSource(source.id)

        assertTrue(result is ApiResult.HttpFailure)
        assertEquals(401, (result as ApiResult.HttpFailure).code)
        assertTrue(expiredEmitted)
        assertNull(support.sessionStore.readCookie())
        assertTrue(health.state.value.isEmpty())
        assertEquals("https://tv.example.com", support.preferences.serverUrl.first())
    }

    @Test
    fun updateManualSource_changesNameAndUrlWithoutDuplicating() = runTest {
        val support = createSupport()
        val manual = source(
            "手动源",
            "https://manual.example.com/api.php/provide/vod",
            setOf(SourceOrigin.MANUAL),
        ).copy(enabled = false)
        val server = source("服务端源", "https://server.example.com/api.php/provide/vod")
        support.preferences.setSources(listOf(manual, server))
        support.sessionStore.saveCookie("ltv_session=abc")
        val repository = support.repository { _, _, _ -> FakeApi("", { null }, {}) }
        val newUrl = "https://new.example.com/api.php/provide/vod"

        repository.updateManualSource(manual.id, "新名字", newUrl, "https://new.example.com")

        val sources = support.preferences.sources.first()
        assertEquals(2, sources.size)
        val updated = sources.first { it.name == "新名字" }
        assertEquals("新名字", updated.name)
        assertEquals(newUrl, updated.url)
        assertEquals(UrlNormalizer.sourceId(newUrl), updated.id)
        assertEquals("https://new.example.com", updated.detail)
        assertEquals(setOf(SourceOrigin.MANUAL), updated.origins)
        assertTrue(!updated.enabled)
    }

    @Test
    fun updateManualSource_rejectsDuplicateUrl() = runTest {
        val support = createSupport()
        val manual = source(
            "手动源",
            "https://manual.example.com/api.php/provide/vod",
            setOf(SourceOrigin.MANUAL),
        )
        val other = source("另一个源", "https://other.example.com/api.php/provide/vod")
        support.preferences.setSources(listOf(manual, other))
        val repository = support.repository { _, _, _ -> FakeApi("", { null }, {}) }

        var failed = false
        try {
            repository.updateManualSource(manual.id, "手动源", other.url, "")
        } catch (_: IllegalArgumentException) {
            failed = true
        }

        assertTrue(failed)
        assertEquals(2, support.preferences.sources.first().size)
    }

    @Test
    fun deleteManualSource_removesManualOnlySource() = runTest {
        val support = createSupport()
        val manual = source(
            "手动源",
            "https://manual.example.com/api.php/provide/vod",
            setOf(SourceOrigin.MANUAL),
        )
        support.preferences.setSources(listOf(manual))
        val repository = support.repository { _, _, _ -> FakeApi("", { null }, {}) }

        repository.deleteManualSource(manual.id)

        assertTrue(support.preferences.sources.first().isEmpty())
    }

    @Test
    fun deleteManualSource_keepsServerOwnedSourceAndRemovesManualOrigin() = runTest {
        val support = createSupport()
        val shared = source(
            "服务端源",
            "https://server.example.com/api.php/provide/vod",
            setOf(SourceOrigin.SERVER_DEFAULT, SourceOrigin.MANUAL),
        )
        support.preferences.setSources(listOf(shared))
        val repository = support.repository { _, _, _ -> FakeApi("", { null }, {}) }

        repository.deleteManualSource(shared.id)

        val remaining = support.preferences.sources.first().single()
        assertEquals(shared.id, remaining.id)
        assertEquals(setOf(SourceOrigin.SERVER_DEFAULT), remaining.origins)
    }

    @Test
    fun connect_savesActualServerVersion() = runTest {
        val support = createSupport()
        val api = FakeApi("", { null }, {})
        api.statusResults += ApiResult.Success(status(verified = false, passwordRequired = true))
        api.statusResults += ApiResult.Success(
            status(verified = true, passwordRequired = true).copy(version = "2.25.0"),
        )
        api.loginResult = ApiResult.Success(status(verified = true, passwordRequired = true))
        val repository = support.repository { _, _, _ -> api }

        val result = repository.connect("https://tv.example.com", password = "secret")

        assertTrue(result is ConnectResult.Connected)
        assertEquals("2.25.0", support.preferences.serverProfile.first()?.version)
    }

    @Test
    fun loadSavedSession_updatesServerProfile() = runTest {
        val support = createSupport()
        support.preferences.setServerUrl("https://tv.example.com")
        support.sessionStore.saveCookie("ltv_session=abc")
        val api = FakeApi("", { null }, {})
        api.statusResults += ApiResult.Success(
            status(verified = true, passwordRequired = true).copy(version = "2.26.0"),
        )
        val repository = support.repository { _, _, _ -> api }

        repository.loadSavedSession()

        val profile = support.preferences.serverProfile.first()
        assertEquals("2.26.0", profile?.version)
        assertTrue(profile?.lastCheckedAt != null)
    }

    @Test
    fun testSource_disabledSourceIsStillProbed() = runTest {
        val support = createSupport()
        val source = source("停用源", "https://a.example.com/api.php/provide/vod")
            .copy(enabled = false)
        support.preferences.setServerUrl("https://tv.example.com")
        support.preferences.setSources(listOf(source))
        support.sessionStore.saveCookie("ltv_session=abc")
        val api = FakeApi("", { null }, {})
        api.searchResult = ApiResult.Success(SearchResult(emptyList(), 0))
        val health = FakeSourceHealthActions()
        val repository = LibreTvRepository(
            apiFactory = { _, _, _ -> api },
            preferences = support.preferences,
            sessionStore = support.sessionStore,
            sourceHealthStore = health,
        )

        val result = repository.testSource(source.id)

        assertTrue(result is ApiResult.Success)
        assertEquals(listOf(true), api.lastSearchSources?.map { it.enabled })
    }

    @Test
    fun testSource_successWithSourceFailureRecordsHealth() = runTest {
        val support = createSupport()
        val source = source("待测源", "https://a.example.com/api.php/provide/vod")
            .copy(key = "custom_a")
        support.preferences.setServerUrl("https://tv.example.com")
        support.preferences.setSources(listOf(source))
        support.sessionStore.saveCookie("ltv_session=abc")
        val api = FakeApi("", { null }, {})
        api.searchResult = ApiResult.Success(
            SearchResult(
                items = emptyList(),
                failedSources = 1,
                failures = listOf(SearchFailure("custom_a", "待测源", "源返回错误")),
            ),
        )
        val health = FakeSourceHealthActions()
        val repository = LibreTvRepository(
            apiFactory = { _, _, _ -> api },
            preferences = support.preferences,
            sessionStore = support.sessionStore,
            sourceHealthStore = health,
        )

        val result = repository.testSource(source.id)

        assertTrue(result is ApiResult.ParseFailure)
        val stored = health.state.value.getValue(source.id)
        assertEquals("source_failure", stored.lastFailureKind)
        assertEquals(1, stored.consecutiveFailures)
        assertNull(stored.lastSuccessAt)
    }

    @Test
    fun updateManualSource_recomputesIdWhenUrlChanges() = runTest {
        val support = createSupport()
        val manual = source(
            "手动源",
            "https://manual.example.com/api.php/provide/vod",
            setOf(SourceOrigin.MANUAL),
        )
        support.preferences.setSources(listOf(manual))
        val repository = support.repository { _, _, _ -> FakeApi("", { null }, {}) }
        val newUrl = "https://renamed.example.com/api.php/provide/vod"

        repository.updateManualSource(manual.id, "手动源", newUrl, "")

        val updated = support.preferences.sources.first().single()
        assertEquals(UrlNormalizer.sourceId(newUrl), updated.id)
    }

    @Test
    fun updateManualSource_reAddingOldUrl_doesNotDuplicateIds() = runTest {
        val support = createSupport()
        val oldUrl = "https://manual.example.com/api.php/provide/vod"
        val manual = source("手动源", oldUrl, setOf(SourceOrigin.MANUAL))
        support.preferences.setSources(listOf(manual))
        val repository = support.repository { _, _, _ -> FakeApi("", { null }, {}) }
        repository.updateManualSource(
            manual.id,
            "手动源",
            "https://renamed.example.com/api.php/provide/vod",
            "",
        )

        repository.addManualSource("旧地址", oldUrl, "")

        val sources = support.preferences.sources.first()
        assertEquals(sources.size, sources.map { it.id }.distinct().size)
    }

    @Test
    fun currentPreference_withoutStoredOrDefaultSource_usesHotList() = runTest {
        val support = createSupport()
        support.preferences.setServerUrl("https://tv.example.com")
        val repository = support.repository { _, _, _ -> FakeApi("https://tv.example.com", { null }, {}) }

        val preference = repository.currentPreference()

        assertEquals(RecommendSource.HOT_LIST, preference.source)
    }

    private fun TestScope.createSupport(): Support {
        val dir = Files.createTempDirectory("libretv-repository").toFile()
        val preferencesStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(dir, "preferences.preferences_pb") },
        )
        val sessionDataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(dir, "session.preferences_pb") },
        )
        return Support(
            preferences = AppPreferences(preferencesStore),
            sessionStore = SecureSessionStore(sessionDataStore, FakeSessionCipher()),
        )
    }

    private fun Support.repository(
        factory: (String, () -> String?, (String?) -> Unit) -> LibreTvApiClient,
    ): LibreTvRepository = LibreTvRepository(
        apiFactory = factory,
        preferences = preferences,
        sessionStore = sessionStore,
    )

    private fun status(
        verified: Boolean,
        passwordRequired: Boolean = false,
        defaultSources: List<SourceConfig> = emptyList(),
        defaultSubscriptions: List<SubscriptionConfig> = emptyList(),
        defaultLiveSources: List<LiveSourceConfig> = emptyList(),
        defaultRecommendSource: RecommendSource? = null,
        defaultImageMode: ImageMode? = null,
    ): AppStatus = AppStatus(
        passwordRequired = passwordRequired,
        verified = verified,
        version = "2.24.3",
        defaultSources = defaultSources,
        defaultSubscriptions = defaultSubscriptions,
        defaultLiveSources = defaultLiveSources,
        defaultRecommendSource = defaultRecommendSource,
        defaultImageMode = defaultImageMode,
    )

    private fun source(
        name: String,
        url: String,
        origins: Set<SourceOrigin> = setOf(SourceOrigin.SERVER_DEFAULT),
    ): SourceConfig = SourceConfig(
        id = UrlNormalizer.sourceId(url),
        name = name,
        url = url,
        origins = origins,
    )

    private data class Support(
        val preferences: AppPreferences,
        val sessionStore: SecureSessionStore,
    )

    private class FakeSessionCipher : SessionCipher {
        override fun encrypt(plainText: String): String = "enc:$plainText"
        override fun decrypt(encoded: String): String = encoded.removePrefix("enc:")
    }

    private class FakeApi(
        override val baseUrl: String,
        private val cookieProvider: () -> String?,
        private val cookieWriter: (String?) -> Unit,
    ) : LibreTvApiClient {
        val statusResults = ArrayDeque<ApiResult<AppStatus>>()
        var loginResult: ApiResult<AppStatus> = ApiResult.NetworkFailure("unused")
        var searchResult: ApiResult<SearchResult> = ApiResult.Success(SearchResult(emptyList(), 0))
        var detailResult: ApiResult<VideoDetail> = ApiResult.NetworkFailure("unused")
        var doubanResult: ApiResult<List<RecommendItem>> = ApiResult.NetworkFailure("unused")
        var hotListResult: ApiResult<List<RecommendItem>> = ApiResult.NetworkFailure("unused")
        var lastDoubanType: String? = null
        var lastDoubanTag: String? = null
        var lastDoubanPageStart: Int? = null
        var lastDoubanPageSize: Int? = null
        var lastHotListId: String? = null
        val subscriptionResults = mutableMapOf<String, ApiResult<List<SourceConfig>>>()
        val subscriptionPayloadResults = mutableMapOf<String, ApiResult<SourceListPayload>>()
        val subscriptionRequests = mutableListOf<String>()
        var detailSource: SourceConfig? = null
        var lastSearchSources: List<SourceConfig>? = null

        override suspend fun status(): ApiResult<AppStatus> = statusResults.removeFirst()

        override suspend fun login(password: String): ApiResult<AppStatus> {
            if (loginResult is ApiResult.Success) cookieWriter("ltv_session=fake")
            return loginResult
        }

        override suspend fun search(keyword: String, sources: List<SourceConfig>): ApiResult<SearchResult> {
            lastSearchSources = sources
            return searchResult
        }

        override suspend fun detail(vodId: String, source: SourceConfig): ApiResult<VideoDetail> {
            detailSource = source
            return detailResult
        }

        override suspend fun subscriptionSourcePayload(url: String): ApiResult<SourceListPayload> {
            subscriptionRequests += url
            subscriptionPayloadResults[url]?.let { return it }
            return when (val result = subscriptionResults[url]) {
                is ApiResult.Success -> ApiResult.Success(SourceListPayload(result.value, emptyList()))
                is ApiResult.HttpFailure -> result
                is ApiResult.NetworkFailure -> result
                is ApiResult.ParseFailure -> result
                null -> ApiResult.NetworkFailure("unused")
            }
        }

        override suspend fun douban(
            type: String,
            tag: String,
            pageStart: Int,
            pageSize: Int,
        ): ApiResult<List<RecommendItem>> {
            lastDoubanType = type
            lastDoubanTag = tag
            lastDoubanPageStart = pageStart
            lastDoubanPageSize = pageSize
            return doubanResult
        }

        override suspend fun hotList(id: String): ApiResult<List<RecommendItem>> {
            lastHotListId = id
            return hotListResult
        }

        override suspend fun livePlaylist(url: String, force: Boolean): ApiResult<LivePlaylist> =
            ApiResult.NetworkFailure("unused")

        override suspend fun liveEpg(
            epgUrl: String,
            tvgId: String,
            force: Boolean,
        ): ApiResult<LiveEpg> = ApiResult.NetworkFailure("unused")

        override fun proxyUrl(original: String): String = "$baseUrl/api/proxy?url=$original"

        override fun clearSession() {
            cookieWriter(null)
        }

        fun currentCookie(): String? = cookieProvider()
    }

    private class FakeSourceHealthActions : SourceHealthActions {
        val state = MutableStateFlow<Map<String, SourceHealth>>(emptyMap())
        override val health: Flow<Map<String, SourceHealth>> = state

        override suspend fun recordSuccess(sourceId: String, at: Long) {
            val current = state.value[sourceId] ?: SourceHealth()
            state.value += sourceId to current.copy(
                lastCheckedAt = at,
                lastSuccessAt = at,
                lastFailureKind = null,
                consecutiveFailures = 0,
            )
        }

        override suspend fun recordFailure(sourceId: String, kind: String, at: Long) {
            val current = state.value[sourceId] ?: SourceHealth()
            state.value += sourceId to current.copy(
                lastCheckedAt = at,
                lastFailureKind = kind,
                consecutiveFailures = current.consecutiveFailures + 1,
            )
        }

        override suspend fun clear() {
            state.value = emptyMap()
        }
    }
}
