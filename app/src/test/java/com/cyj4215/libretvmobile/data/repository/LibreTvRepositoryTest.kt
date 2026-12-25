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
import com.cyj4215.libretvmobile.data.direct.DirectCms
import com.cyj4215.libretvmobile.data.direct.DirectSourceList
import com.cyj4215.libretvmobile.data.direct.DirectSubscription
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
import org.junit.Assert.assertFalse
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

    @Test
    fun search_hybrid_sendsOnlyServerSourcesToServerAndMergesDirect() = runTest {
        val support = createSupport()
        support.preferences.setServerUrl("https://tv.example.com")
        val serverSource = source("服务端源", "https://server.example.com/api.php/provide/vod")
        val directSource = source(
            "直连源",
            "https://direct.example.com/api.php/provide/vod",
            setOf(SourceOrigin.DIRECT),
        )
        support.preferences.setSources(listOf(serverSource, directSource))
        val api = FakeApi("", { null }, {})
        api.searchResult = ApiResult.Success(
            SearchResult(
                items = listOf(
                    SearchItem("k", "服务端源", serverSource.url, "1", "同名影片", "", "", "", "", ""),
                ),
                failedSources = 0,
            ),
        )
        val directCms = FakeDirectCms()
        directCms.searchResult = ApiResult.Success(
            SearchResult(
                items = listOf(
                    SearchItem(directSource.id, "直连源", directSource.url, "2", "同名影片", "", "", "", "", ""),
                ),
                failedSources = 1,
                failures = listOf(SearchFailure(directSource.id, "直连源", "HTTP 500")),
            ),
        )
        val repository = support.repository(directCms) { _, _, _ -> api }

        val result = repository.search("同名影片")

        assertTrue(result is ApiResult.Success)
        val merged = (result as ApiResult.Success).value
        assertEquals(2, merged.items.size)
        assertEquals(1, merged.failedSources)
        assertEquals("直连源", merged.failures.single().sourceName)
        assertEquals(listOf(serverSource.url), api.lastSearchSources?.map { it.url })
        assertEquals(listOf(directSource.url), directCms.lastSearchSources?.map { it.url })
    }

    @Test
    fun search_onlyDirectSources_returnsDirectResult() = runTest {
        val support = createSupport()
        support.preferences.setServerUrl("https://tv.example.com")
        val directSource = source(
            "直连源",
            "https://direct.example.com/api.php/provide/vod",
            setOf(SourceOrigin.DIRECT),
        )
        support.preferences.setSources(listOf(directSource))
        val api = FakeApi("", { null }, {})
        val directCms = FakeDirectCms()
        directCms.searchResult = ApiResult.Success(
            SearchResult(
                items = listOf(SearchItem(directSource.id, "直连源", directSource.url, "9", "直连影片", "", "", "", "", "")),
                failedSources = 0,
            ),
        )
        val repository = support.repository(directCms) { _, _, _ -> api }

        val result = repository.search("直连影片")

        assertTrue(result is ApiResult.Success)
        assertEquals("直连影片", (result as ApiResult.Success).value.items.single().name)
        assertNull(api.lastSearchSources)
    }

    @Test
    fun search_onlyDirectSourcesWithoutServerUrl_returnsDirectResult() = runTest {
        val support = createSupport()
        val directSource = source(
            "直连源",
            "https://direct.example.com/api.php/provide/vod",
            setOf(SourceOrigin.DIRECT),
        )
        support.preferences.setSources(listOf(directSource))
        val api = FakeApi("", { null }, {})
        val directCms = FakeDirectCms()
        directCms.searchResult = ApiResult.Success(
            SearchResult(
                items = listOf(
                    SearchItem(directSource.id, "直连源", directSource.url, "5", "直连影片", "", "", "", "", ""),
                ),
                failedSources = 0,
            ),
        )
        val repository = support.repository(directCms) { _, _, _ -> api }
        assertEquals("", support.preferences.serverUrl.first())
        assertNull(support.sessionStore.readCookie())

        val result = repository.search("x")

        assertTrue(result is ApiResult.Success)
        assertEquals("直连影片", (result as ApiResult.Success).value.items.single().name)
        assertEquals(listOf(directSource.url), directCms.lastSearchSources?.map { it.url })
        assertNull(api.lastSearchSources)
    }

    @Test
    fun search_serverSourcesWithoutServerUrl_returnsNetworkFailure() = runTest {
        val support = createSupport()
        val serverSource = source("服务端源", "https://server.example.com/api.php/provide/vod")
        support.preferences.setSources(listOf(serverSource))
        val api = FakeApi("", { null }, {})
        val repository = support.repository { _, _, _ -> api }

        val result = repository.search("x")

        assertTrue(result is ApiResult.NetworkFailure)
        assertEquals("尚未配置服务器", (result as ApiResult.NetworkFailure).message)
        assertNull(api.lastSearchSources)
    }

    @Test
    fun search_serverAndDirectWithoutServerUrl_mergesDirectWithServerFailure() = runTest {
        val support = createSupport()
        val serverSource = source("服务端源", "https://server.example.com/api.php/provide/vod")
        val directSource = source(
            "直连源",
            "https://direct.example.com/api.php/provide/vod",
            setOf(SourceOrigin.DIRECT),
        )
        support.preferences.setSources(listOf(serverSource, directSource))
        val api = FakeApi("", { null }, {})
        val directCms = FakeDirectCms()
        directCms.searchResult = ApiResult.Success(
            SearchResult(
                items = listOf(
                    SearchItem(directSource.id, "直连源", directSource.url, "7", "直连影片", "", "", "", "", ""),
                ),
                failedSources = 0,
            ),
        )
        val repository = support.repository(directCms) { _, _, _ -> api }

        val result = repository.search("直连影片")

        assertTrue(result is ApiResult.Success)
        val merged = (result as ApiResult.Success).value
        assertEquals(listOf("直连影片"), merged.items.map { it.name })
        val failure = merged.failures.single()
        assertEquals("服务端", failure.sourceName)
        assertEquals("尚未配置服务器", failure.message)
        assertEquals(merged.failures.size, merged.failedSources)
        assertNull(api.lastSearchSources)
    }

    @Test
    fun search_serverFailureWithDirectSuccess_returnsMergedSuccessWithServerFailure() = runTest {
        val support = createSupport()
        support.preferences.setServerUrl("https://tv.example.com")
        val serverSource = source("服务端源", "https://server.example.com/api.php/provide/vod")
        val directSource = source(
            "直连源",
            "https://direct.example.com/api.php/provide/vod",
            setOf(SourceOrigin.DIRECT),
        )
        support.preferences.setSources(listOf(serverSource, directSource))
        val api = FakeApi("", { null }, {})
        api.searchResult = ApiResult.NetworkFailure("服务端挂了")
        val directCms = FakeDirectCms()
        directCms.searchResult = ApiResult.Success(
            SearchResult(
                items = listOf(SearchItem(directSource.id, "直连源", directSource.url, "7", "直连影片", "", "", "", "", "")),
                failedSources = 0,
            ),
        )
        val repository = support.repository(directCms) { _, _, _ -> api }

        val result = repository.search("直连影片")

        assertTrue(result is ApiResult.Success)
        val merged = (result as ApiResult.Success).value
        assertEquals(listOf("直连影片"), merged.items.map { it.name })
        val failure = merged.failures.single()
        assertEquals("服务端", failure.sourceName)
        assertEquals("服务端挂了", failure.message)
        assertEquals(merged.failures.size, merged.failedSources)
    }

    @Test
    fun search_server401WithDirectSuccess_returns401AndClearsSession() = runTest {
        val support = createSupport()
        support.preferences.setServerUrl("https://tv.example.com")
        support.sessionStore.saveCookie("ltv_session=stale")
        val serverSource = source("服务端源", "https://server.example.com/api.php/provide/vod")
        val directSource = source(
            "直连源",
            "https://direct.example.com/api.php/provide/vod",
            setOf(SourceOrigin.DIRECT),
        )
        support.preferences.setSources(listOf(serverSource, directSource))
        val api = FakeApi("", { null }, {})
        api.searchResult = ApiResult.HttpFailure(401, "需要登录")
        val directCms = FakeDirectCms()
        directCms.searchResult = ApiResult.Success(
            SearchResult(
                items = listOf(SearchItem(directSource.id, "直连源", directSource.url, "7", "直连影片", "", "", "", "", "")),
                failedSources = 0,
            ),
        )
        var expiredEmitted = false
        val repository = support.repository(
            directCms = directCms,
            onSessionExpired = { expiredEmitted = true },
        ) { _, _, _ -> api }

        val result = repository.search("直连影片")

        assertTrue(result is ApiResult.HttpFailure)
        assertEquals(401, (result as ApiResult.HttpFailure).code)
        assertTrue(expiredEmitted)
        assertNull(support.sessionStore.readCookie())
        assertEquals("https://tv.example.com", support.preferences.serverUrl.first())
    }

    @Test
    fun search_bothServerAndDirectFailure_returnsServerFailure() = runTest {
        val support = createSupport()
        support.preferences.setServerUrl("https://tv.example.com")
        val serverSource = source("服务端源", "https://server.example.com/api.php/provide/vod")
        val directSource = source(
            "直连源",
            "https://direct.example.com/api.php/provide/vod",
            setOf(SourceOrigin.DIRECT),
        )
        support.preferences.setSources(listOf(serverSource, directSource))
        val api = FakeApi("", { null }, {})
        api.searchResult = ApiResult.NetworkFailure("server down")
        val directCms = FakeDirectCms()
        directCms.searchResult = ApiResult.NetworkFailure("direct down")
        val repository = support.repository(directCms) { _, _, _ -> api }

        val result = repository.search("影片")

        assertTrue(result is ApiResult.NetworkFailure)
        assertEquals("server down", (result as ApiResult.NetworkFailure).message)
    }

    @Test
    fun search_serverSuccessWithDirectFailure_attributesDirectFailure() = runTest {
        val support = createSupport()
        support.preferences.setServerUrl("https://tv.example.com")
        val serverSource = source("服务端源", "https://server.example.com/api.php/provide/vod")
        val directSource = source(
            "直连源",
            "https://direct.example.com/api.php/provide/vod",
            setOf(SourceOrigin.DIRECT),
        )
        support.preferences.setSources(listOf(serverSource, directSource))
        val api = FakeApi("", { null }, {})
        api.searchResult = ApiResult.Success(
            SearchResult(
                items = listOf(SearchItem("k", "服务端源", serverSource.url, "1", "服务端影片", "", "", "", "", "")),
                failedSources = 0,
            ),
        )
        val directCms = FakeDirectCms()
        directCms.searchResult = ApiResult.ParseFailure("direct parse bad")
        val repository = support.repository(directCms) { _, _, _ -> api }

        val result = repository.search("服务端影片")

        assertTrue(result is ApiResult.Success)
        val merged = (result as ApiResult.Success).value
        assertEquals(listOf("服务端影片"), merged.items.map { it.name })
        val failure = merged.failures.single()
        assertEquals("直连片源", failure.sourceName)
        assertEquals("direct parse bad", failure.message)
        assertEquals(1, merged.failedSources)
    }

    @Test
    fun detail_directSource_usesDirectCms() = runTest {
        val support = createSupport()
        val directSource = source(
            "直连源",
            "https://direct.example.com/api.php/provide/vod",
            setOf(SourceOrigin.DIRECT),
        )
        support.preferences.setSources(listOf(directSource))
        val api = FakeApi("", { null }, {})
        val directCms = FakeDirectCms()
        directCms.detailResult = ApiResult.Success(
            VideoDetail(
                episodes = listOf("https://cdn.example.com/1.m3u8"),
                info = VideoInfo("直连片", "", "", "", "", "", ""),
            ),
        )
        val repository = support.repository(directCms) { _, _, _ -> api }
        val item = SearchItem(directSource.id, directSource.name, directSource.url, "42", "直连片", "", "", "", "", "")

        val result = repository.detail(item)

        assertTrue(result is ApiResult.Success)
        assertEquals("42", directCms.lastDetailId)
        assertNull(api.detailSource)
    }

    @Test
    fun testSource_directSource_successRecordsHealth() = runTest {
        val support = createSupport()
        val direct = source(
            "直连源",
            "https://direct.example.com/api.php/provide/vod",
            setOf(SourceOrigin.DIRECT),
        )
        support.preferences.setSources(listOf(direct))
        val api = FakeApi("", { null }, {})
        val directCms = FakeDirectCms()
        directCms.testResult = ApiResult.Success(Unit)
        val health = FakeSourceHealthActions()
        val repository = support.repository(directCms, health) { _, _, _ -> api }

        val result = repository.testSource(direct.id)

        assertTrue(result is ApiResult.Success)
        assertEquals(direct.id, directCms.lastTestSource?.id)
        assertNull(api.lastSearchSources)
        val stored = health.state.value.getValue(direct.id)
        assertEquals(0, stored.consecutiveFailures)
        assertNull(stored.lastFailureKind)
        assertTrue(stored.lastSuccessAt != null)
        assertTrue(stored.lastCheckedAt != null)
    }

    @Test
    fun testSource_directSource_failureRecordsHealth() = runTest {
        val support = createSupport()
        val direct = source(
            "直连源",
            "https://direct.example.com/api.php/provide/vod",
            setOf(SourceOrigin.DIRECT),
        )
        support.preferences.setSources(listOf(direct))
        val api = FakeApi("", { null }, {})
        val directCms = FakeDirectCms()
        directCms.testResult = ApiResult.NetworkFailure("直连超时")
        val health = FakeSourceHealthActions()
        val repository = support.repository(directCms, health) { _, _, _ -> api }

        val result = repository.testSource(direct.id)

        assertTrue(result is ApiResult.NetworkFailure)
        assertEquals("直连超时", (result as ApiResult.NetworkFailure).message)
        assertNull(api.lastSearchSources)
        val stored = health.state.value.getValue(direct.id)
        assertEquals("network", stored.lastFailureKind)
        assertEquals(1, stored.consecutiveFailures)
        assertNull(stored.lastSuccessAt)
    }

    @Test
    fun importDirectSources_addsAndMergePreservesServerSources() = runTest {
        val support = createSupport()
        val serverSource = source("服务端源", "https://server.example.com/api.php/provide/vod")
        support.preferences.setSources(listOf(serverSource))
        val repository = support.repository { _, _, _ -> FakeApi("", { null }, {}) }

        val result = repository.importDirectSources(
            """{"sources":[{"name":"直连 A","url":"https://direct.example.com/api.php/provide/vod"}]}""",
        )

        assertTrue(result is ApiResult.Success)
        assertEquals(1, (result as ApiResult.Success).value.imported)
        val sources = support.preferences.sources.first()
        assertEquals(2, sources.size)
        assertTrue(sources.any { it.name == "直连 A" && SourceOrigin.DIRECT in it.origins })
        assertTrue(sources.any { it.name == "服务端源" })
    }

    @Test
    fun importDirectSources_invalidPayload_returnsParseFailureAndKeepsSources() = runTest {
        val support = createSupport()
        val serverSource = source("服务端源", "https://server.example.com/api.php/provide/vod")
        support.preferences.setSources(listOf(serverSource))
        val repository = support.repository { _, _, _ -> FakeApi("", { null }, {}) }

        val badJson = repository.importDirectSources("{not valid json")
        val liveOnly = repository.importDirectSources(
            """{"liveSources":[{"name":"央视","url":"https://live.example.com/1.m3u"}]}""",
        )

        assertTrue(badJson is ApiResult.ParseFailure)
        assertEquals("配置不是有效的 JSON（格式错误）", (badJson as ApiResult.ParseFailure).message)
        // 仅含 liveSources 的配置现在合法：解析成功，摘要含直播源计数，点播源不变
        assertTrue(liveOnly is ApiResult.Success)
        val summary = (liveOnly as ApiResult.Success).value
        assertEquals(0, summary.imported)
        assertEquals(1, summary.importedLive)
        assertEquals(listOf(serverSource), support.preferences.sources.first())
    }

    @Test
    fun importDirectSources_missingSourcesArray_returnsFormatFailureWithNewMessage() = runTest {
        val support = createSupport()
        val repository = support.repository { _, _, _ -> FakeApi("", { null }, {}) }

        val result = repository.importDirectSources("""{"foo":"bar"}""")

        assertTrue(result is ApiResult.ParseFailure)
        assertEquals(
            "订阅内容格式不正确（缺少 sources / liveSources 数组）",
            (result as ApiResult.ParseFailure).message,
        )
    }

    @Test
    fun importDirectSources_badJsonWithSecret_doesNotEchoRawInput() = runTest {
        val support = createSupport()
        val repository = support.repository { _, _, _ -> FakeApi("", { null }, {}) }

        val result = repository.importDirectSources("{\"oops\": \"secret-token\"")

        assertTrue(result is ApiResult.ParseFailure)
        val message = (result as ApiResult.ParseFailure).message
        assertFalse(message.contains("secret-token"))
        assertEquals("配置不是有效的 JSON（格式错误）", message)
    }

    @Test
    fun importDirectSources_appendsNewDirectSourceAfterExistingDirectSources() = runTest {
        val support = createSupport()
        val urlA = "https://a.example.com/api.php/provide/vod"
        val urlB = "https://b.example.com/api.php/provide/vod"
        support.preferences.setSources(
            listOf(source("直连 A", urlA, setOf(SourceOrigin.DIRECT))),
        )
        val repository = support.repository { _, _, _ -> FakeApi("", { null }, {}) }

        val result = repository.importDirectSources(
            """{"sources":[{"name":"直连 B","url":"$urlB"}]}""",
        )

        assertTrue(result is ApiResult.Success)
        val directSources = support.preferences.sources.first()
            .filter { SourceOrigin.DIRECT in it.origins }
        assertEquals(listOf(urlA, urlB), directSources.map { it.url })
        assertEquals(listOf("直连 A", "直连 B"), directSources.map { it.name })
    }

    @Test
    fun importDirectSources_sameUrlReimportUpdatesNameInPlace() = runTest {
        val support = createSupport()
        val urlA = "https://a.example.com/api.php/provide/vod"
        val urlB = "https://b.example.com/api.php/provide/vod"
        support.preferences.setSources(
            listOf(
                source("直连 A", urlA, setOf(SourceOrigin.DIRECT)),
                source("直连 B", urlB, setOf(SourceOrigin.DIRECT)),
            ),
        )
        val repository = support.repository { _, _, _ -> FakeApi("", { null }, {}) }

        val result = repository.importDirectSources(
            """{"sources":[{"name":"直连 B 新名","url":"$urlB"}]}""",
        )

        assertTrue(result is ApiResult.Success)
        val directSources = support.preferences.sources.first()
            .filter { SourceOrigin.DIRECT in it.origins }
        assertEquals(listOf(urlA, urlB), directSources.map { it.url })
        assertEquals(listOf("直连 A", "直连 B 新名"), directSources.map { it.name })
    }

    @Test
    fun addAndRefreshDirectSubscription_replacesSubscriptionSourcesKeepsEnabled() = runTest {
        val support = createSupport()
        val directCms = FakeDirectCms()
        directCms.fetchResult = ApiResult.Success(
            DirectSourceList(
                name = "订阅 A",
                sources = listOf(
                    source("订阅源 1", "https://sub1.example.com/api.php/provide/vod", setOf(SourceOrigin.DIRECT)),
                ),
            ),
        )
        val repository = support.repository(directCms) { _, _, _ -> FakeApi("", { null }, {}) }

        val added = repository.addDirectSubscription("https://subs.example.com/list.json/")
        assertTrue(added is ApiResult.Success)
        assertEquals("订阅 A", (added as ApiResult.Success).value.subscriptionName)
        val first = support.preferences.sources.first().single()
        assertEquals("https://subs.example.com/list.json", first.subscriptionUrl)

        repository.setSourceEnabled(first.id, false)
        directCms.fetchResult = ApiResult.Success(
            DirectSourceList(
                name = "订阅 A",
                sources = listOf(
                    source("订阅源 1 新", "https://sub1.example.com/api.php/provide/vod", setOf(SourceOrigin.DIRECT)),
                    source("订阅源 2", "https://sub2.example.com/api.php/provide/vod", setOf(SourceOrigin.DIRECT)),
                ),
            ),
        )

        val refreshed = repository.refreshDirectSubscription("https://subs.example.com/list.json")
        assertTrue(refreshed is ApiResult.Success)
        val sources = support.preferences.sources.first()
        assertEquals(2, sources.size)
        assertFalse(sources.first { it.name == "订阅源 1 新" }.enabled)
        assertEquals(1, support.preferences.directSubscriptions.first().size)
        assertEquals("https://subs.example.com/list.json", directCms.lastFetchUrl)
    }

    @Test
    fun refreshDirectSubscription_failure_keepsExistingSources() = runTest {
        val support = createSupport()
        val directCms = FakeDirectCms()
        directCms.fetchResult = ApiResult.Success(
            DirectSourceList(
                name = "订阅 A",
                sources = listOf(
                    source("订阅源 1", "https://sub1.example.com/api.php/provide/vod", setOf(SourceOrigin.DIRECT)),
                ),
            ),
        )
        val repository = support.repository(directCms) { _, _, _ -> FakeApi("", { null }, {}) }
        val url = "https://subs.example.com/list.json"
        assertTrue(repository.addDirectSubscription(url) is ApiResult.Success)
        val before = support.preferences.sources.first()

        directCms.fetchResult = ApiResult.NetworkFailure("订阅超时")
        val result = repository.refreshDirectSubscription(url)

        assertTrue(result is ApiResult.NetworkFailure)
        assertEquals(before, support.preferences.sources.first())
        assertEquals(listOf(url), support.preferences.directSubscriptions.first().map { it.url })
    }

    @Test
    fun refreshDirectSubscription_invalidUrl_returnsParseFailureWithoutFetching() = runTest {
        val support = createSupport()
        val directCms = FakeDirectCms()
        val repository = support.repository(directCms) { _, _, _ -> FakeApi("", { null }, {}) }

        val result = repository.refreshDirectSubscription("ftp://bad")

        assertTrue(result is ApiResult.ParseFailure)
        assertEquals("无效的订阅地址", (result as ApiResult.ParseFailure).message)
        assertNull(directCms.lastFetchUrl)
    }

    @Test
    fun refreshDirectSubscription_droppedSharedSources_clearsStaleLinkAndDeleteKeepsThem() = runTest {
        val support = createSupport()
        val xUrl = "https://x.example.com/api.php/provide/vod"
        val mUrl = "https://m.example.com/api.php/provide/vod"
        val yUrl = "https://y.example.com/api.php/provide/vod"
        val zUrl = "https://z.example.com/api.php/provide/vod"
        val serverSource = source("X 服务端源", xUrl, setOf(SourceOrigin.SERVER_DEFAULT))
        val manualSource = source("M 手动源", mUrl, setOf(SourceOrigin.MANUAL))
        support.preferences.setSources(listOf(serverSource, manualSource))
        val subscriptionUrl = "https://subs.example.com/list.json"
        val directCms = FakeDirectCms()
        directCms.fetchResult = ApiResult.Success(
            DirectSourceList(
                name = "订阅 A",
                sources = listOf(
                    source("X 直连", xUrl, setOf(SourceOrigin.DIRECT)),
                    source("M 直连", mUrl, setOf(SourceOrigin.DIRECT)),
                    source("Y 直连", yUrl, setOf(SourceOrigin.DIRECT)),
                ),
            ),
        )
        val repository = support.repository(directCms) { _, _, _ -> FakeApi("", { null }, {}) }

        assertTrue(repository.addDirectSubscription(subscriptionUrl) is ApiResult.Success)
        val afterAdd = support.preferences.sources.first()
        assertEquals(3, afterAdd.size)
        val sharedServer = afterAdd.first { it.url == xUrl }
        assertEquals(setOf(SourceOrigin.SERVER_DEFAULT, SourceOrigin.DIRECT), sharedServer.origins)
        assertEquals(subscriptionUrl, sharedServer.subscriptionUrl)
        val sharedManual = afterAdd.first { it.url == mUrl }
        assertEquals(setOf(SourceOrigin.MANUAL, SourceOrigin.DIRECT), sharedManual.origins)
        assertEquals(subscriptionUrl, sharedManual.subscriptionUrl)

        directCms.fetchResult = ApiResult.Success(
            DirectSourceList(
                name = "订阅 A",
                sources = listOf(
                    source("Y 直连", yUrl, setOf(SourceOrigin.DIRECT)),
                    source("Z 直连", zUrl, setOf(SourceOrigin.DIRECT)),
                ),
            ),
        )
        assertTrue(repository.refreshDirectSubscription(subscriptionUrl) is ApiResult.Success)

        val afterRefresh = support.preferences.sources.first()
        val xAfterRefresh = afterRefresh.first { it.url == xUrl }
        assertEquals(setOf(SourceOrigin.SERVER_DEFAULT), xAfterRefresh.origins)
        assertEquals("", xAfterRefresh.subscriptionUrl)
        val mAfterRefresh = afterRefresh.first { it.url == mUrl }
        assertEquals(setOf(SourceOrigin.MANUAL), mAfterRefresh.origins)
        assertEquals("", mAfterRefresh.subscriptionUrl)

        repository.deleteDirectSubscription(subscriptionUrl)

        val afterDelete = support.preferences.sources.first()
        assertEquals(listOf(xUrl, mUrl), afterDelete.map { it.url })
        assertEquals(setOf(SourceOrigin.SERVER_DEFAULT), afterDelete.first { it.url == xUrl }.origins)
        assertEquals("", afterDelete.first { it.url == xUrl }.subscriptionUrl)
        assertEquals(setOf(SourceOrigin.MANUAL), afterDelete.first { it.url == mUrl }.origins)
        assertEquals("", afterDelete.first { it.url == mUrl }.subscriptionUrl)
        assertTrue(support.preferences.directSubscriptions.first().isEmpty())
    }

    @Test
    fun deleteDirectSource_removesDirectOnlyAndStripsDirectOriginFromShared() = runTest {
        val support = createSupport()
        val server = source("服务端源", "https://server.example.com/api.php/provide/vod")
        val directOnly = source(
            "直连源",
            "https://direct.example.com/api.php/provide/vod",
            setOf(SourceOrigin.DIRECT),
        )
        val shared = source(
            "手动直连",
            "https://both.example.com/api.php/provide/vod",
            setOf(SourceOrigin.MANUAL, SourceOrigin.DIRECT),
        ).copy(subscriptionUrl = "https://subs.example.com/list.json")
        support.preferences.setSources(listOf(server, directOnly, shared))
        val repository = support.repository { _, _, _ -> FakeApi("", { null }, {}) }

        repository.deleteDirectSource(shared.id)
        var sources = support.preferences.sources.first()
        assertEquals(listOf("服务端源", "直连源", "手动直连"), sources.map { it.name })
        val kept = sources.first { it.name == "手动直连" }
        assertEquals(setOf(SourceOrigin.MANUAL), kept.origins)
        assertEquals("", kept.subscriptionUrl)

        repository.deleteDirectSource(directOnly.id)
        sources = support.preferences.sources.first()
        assertEquals(listOf("服务端源", "手动直连"), sources.map { it.name })
    }

    @Test
    fun deleteDirectSubscription_removesSubscriptionSourcesAndStripsSharedOrigin() = runTest {
        val support = createSupport()
        val sharedUrl = "https://shared.example.com/api.php/provide/vod"
        val server = source("共享源", sharedUrl, setOf(SourceOrigin.SERVER_DEFAULT))
        support.preferences.setSources(listOf(server))
        val directCms = FakeDirectCms()
        directCms.fetchResult = ApiResult.Success(
            DirectSourceList(
                name = "订阅 A",
                sources = listOf(
                    source("订阅独有", "https://sub-only.example.com/api.php/provide/vod", setOf(SourceOrigin.DIRECT)),
                    source("订阅共享", sharedUrl, setOf(SourceOrigin.DIRECT)),
                ),
            ),
        )
        val repository = support.repository(directCms) { _, _, _ -> FakeApi("", { null }, {}) }
        val url = "https://subs.example.com/list.json"
        assertTrue(repository.addDirectSubscription(url) is ApiResult.Success)
        val afterAdd = support.preferences.sources.first()
        assertEquals(2, afterAdd.size)
        val shared = afterAdd.first { it.name == "共享源" }
        assertEquals(setOf(SourceOrigin.SERVER_DEFAULT, SourceOrigin.DIRECT), shared.origins)
        assertEquals(url, shared.subscriptionUrl)
        assertEquals(1, support.preferences.directSubscriptions.first().size)

        repository.deleteDirectSubscription("$url/")

        val afterDelete = support.preferences.sources.first()
        assertEquals(listOf("共享源"), afterDelete.map { it.name })
        assertEquals(setOf(SourceOrigin.SERVER_DEFAULT), afterDelete.single().origins)
        assertEquals("", afterDelete.single().subscriptionUrl)
        assertTrue(support.preferences.directSubscriptions.first().isEmpty())
    }

    @Test
    fun logout_keepsDirectSourcesButClearsServerSources() = runTest {
        val support = createSupport()
        val serverSource = source("服务端源", "https://server.example.com/api.php/provide/vod")
        val directSource = source(
            "直连源",
            "https://direct.example.com/api.php/provide/vod",
            setOf(SourceOrigin.DIRECT),
        )
        support.preferences.setSources(listOf(serverSource, directSource))
        support.preferences.setDirectSubscriptions(
            listOf(DirectSubscription("https://subs.example.com/list.json", "订阅 A", 1L)),
        )
        val repository = support.repository { _, _, _ -> FakeApi("", { null }, {}) }

        repository.logout()

        val remaining = support.preferences.sources.first()
        assertEquals(listOf("直连源"), remaining.map { it.name })
        assertEquals(setOf(SourceOrigin.DIRECT), remaining.single().origins)
        assertEquals(1, support.preferences.directSubscriptions.first().size)
    }

    @Test
    fun connect_switchingServer_resetsServerSourcesButKeepsDirectSources() = runTest {
        val support = createSupport()
        support.preferences.setServerUrl("https://old.example.com")
        val oldServer = source("旧服务端源", "https://old-server.example.com/api.php/provide/vod")
        val direct = source(
            "直连源",
            "https://direct.example.com/api.php/provide/vod",
            setOf(SourceOrigin.DIRECT),
        )
        support.preferences.setSources(listOf(oldServer, direct))
        val api = FakeApi("", { null }, {})
        api.statusResults += ApiResult.Success(status(verified = false, passwordRequired = true))
        api.statusResults += ApiResult.Success(status(verified = true, passwordRequired = true))
        api.loginResult = ApiResult.Success(status(verified = true, passwordRequired = true))
        val repository = support.repository { _, _, _ -> api }

        val result = repository.connect("https://new.example.com", password = "secret")

        assertTrue(result is ConnectResult.Connected)
        val sources = support.preferences.sources.first()
        assertEquals(listOf("直连源"), sources.map { it.name })
        assertEquals(setOf(SourceOrigin.DIRECT), sources.single().origins)
    }

    // ------------------------------------------------------------ 直播源（任务 3）

    @Test
    fun importDirectSources_withLiveSources_keepsServerAndManualLiveSources() = runTest {
        val support = createSupport()
        val serverLive = liveSource("服务器直播", "https://live.example/server.m3u")
            .copy(origins = setOf(SourceOrigin.SERVER_DEFAULT))
        val manualLive = liveSource("手动直播", "https://live.example/manual.m3u")
            .copy(origins = setOf(SourceOrigin.MANUAL))
        support.preferences.setLiveSources(listOf(serverLive, manualLive))
        val repository = support.repository { _, _, _ -> FakeApi("", { null }, {}) }

        val result = repository.importDirectSources(
            """{"liveSources":[{"name":"央视直播","url":"https://live.example/cctv.m3u","epg":"https://live.example/epg.xml"}]}""",
        )

        assertTrue(result is ApiResult.Success)
        assertEquals(1, (result as ApiResult.Success).value.importedLive)
        val live = support.preferences.liveSources.first()
        assertEquals(
            listOf("https://live.example/server.m3u", "https://live.example/manual.m3u", "https://live.example/cctv.m3u"),
            live.map { it.url },
        )
        assertEquals("央视直播", live.last().name)
        assertEquals("https://live.example/epg.xml", live.last().epg)
        assertEquals(setOf(SourceOrigin.DIRECT), live.last().origins)
        assertEquals("", live.last().subscriptionUrl)
        assertTrue(live.last().enabled)
        assertEquals(serverLive, live.first())
        // 点播源不受直播源导入影响
        assertEquals(emptyList<SourceConfig>(), support.preferences.sources.first())
    }

    @Test
    fun importDirectSources_liveSourcesSameUrlAsManualAndServer_mergesAndKeepsEnabledAndOrder() = runTest {
        val support = createSupport()
        val manualUrl = "https://live.example/manual.m3u"
        val serverUrl = "https://live.example/server.m3u"
        val sharedUrl = "https://live.example/shared.m3u"
        support.preferences.setLiveSources(
            listOf(
                liveSource("服务器直播", serverUrl, setOf(SourceOrigin.SERVER_DEFAULT)),
                liveSource("手动直播", manualUrl, setOf(SourceOrigin.MANUAL)).copy(enabled = false, sortOrder = 1),
                liveSource("直连旧", sharedUrl, setOf(SourceOrigin.DIRECT))
                    .copy(subscriptionUrl = "https://subs.example.com/old.json", sortOrder = 2),
            ),
        )
        val repository = support.repository { _, _, _ -> FakeApi("", { null }, {}) }

        val result = repository.importDirectSources(
            """{"liveSources":[
                {"name":"直连同名","url":"$sharedUrl"},
                {"name":"手动同名","url":"$manualUrl"},
                {"name":"服务端同名","url":"$serverUrl"},
                {"name":"新增直播","url":"https://live.example/new.m3u"}
            ]}""",
        )

        assertTrue(result is ApiResult.Success)
        assertEquals(4, (result as ApiResult.Success).value.importedLive)
        val live = support.preferences.liveSources.first()
        assertEquals(
            listOf(serverUrl, manualUrl, sharedUrl, "https://live.example/new.m3u"),
            live.map { it.url },
        )
        val mergedServer = live[0]
        assertEquals(setOf(SourceOrigin.SERVER_DEFAULT, SourceOrigin.DIRECT), mergedServer.origins)
        assertEquals(true, mergedServer.enabled)
        assertEquals(0, mergedServer.sortOrder)
        val mergedManual = live[1]
        assertFalse(mergedManual.enabled)
        assertEquals(1, mergedManual.sortOrder)
        assertEquals(setOf(SourceOrigin.MANUAL, SourceOrigin.DIRECT), mergedManual.origins)
        val mergedDirect = live[2]
        assertEquals(2, mergedDirect.sortOrder)
        assertEquals(setOf(SourceOrigin.DIRECT), mergedDirect.origins)
        assertEquals("直连同名", mergedDirect.name)
        // 合并时既有条目（旧订阅归属）保留 subscriptionUrl
        assertEquals("https://subs.example.com/old.json", mergedDirect.subscriptionUrl)
        assertEquals("新增直播", live[3].name)
        // 新增条目来自解析器（非服务器/手动），自带 sortOrder=0；合并时不强加来源
        assertEquals(setOf(SourceOrigin.DIRECT), live[3].origins)
        assertEquals("", live[3].subscriptionUrl)
    }

    @Test
    fun addAndRefreshDirectSubscription_replacesSubscriptionLiveSourcesAndStripsDroppedShared() = runTest {
        val support = createSupport()
        val subscriptionUrl = "https://subs.example.com/list.json"
        val serverUrl = "https://live.example/server.m3u"
        val manualUrl = "https://live.example/manual.m3u"
        val yUrl = "https://live.example/y.m3u"
        val zUrl = "https://live.example/z.m3u"
        support.preferences.setLiveSources(
            listOf(
                liveSource("服务器直播", serverUrl, setOf(SourceOrigin.SERVER_DEFAULT)),
                liveSource("手动直播", manualUrl, setOf(SourceOrigin.MANUAL)),
                liveSource("其他直连", "https://live.example/other.m3u", setOf(SourceOrigin.DIRECT))
                    .copy(subscriptionUrl = "https://subs.example.com/other.json"),
            ),
        )
        val directCms = FakeDirectCms()
        directCms.fetchResult = ApiResult.Success(
            DirectSourceList(
                name = "订阅 A",
                liveSources = listOf(
                    liveSource("X 直连", serverUrl, setOf(SourceOrigin.DIRECT)),
                    liveSource("M 直连", manualUrl, setOf(SourceOrigin.DIRECT)),
                    liveSource("Y 直连", yUrl, setOf(SourceOrigin.DIRECT)),
                ),
            ),
        )
        val repository = support.repository(directCms) { _, _, _ -> FakeApi("", { null }, {}) }

        val added = repository.addDirectSubscription("$subscriptionUrl/")
        assertTrue(added is ApiResult.Success)
        assertEquals(3, (added as ApiResult.Success).value.importedLive)
        var live = support.preferences.liveSources.first()
        assertEquals(
            listOf(serverUrl, manualUrl, "https://live.example/other.m3u", yUrl),
            live.map { it.url },
        )
        val x = live.first { it.url == serverUrl }
        assertEquals(setOf(SourceOrigin.SERVER_DEFAULT, SourceOrigin.DIRECT), x.origins)
        assertEquals(subscriptionUrl, x.subscriptionUrl)
        val m = live.first { it.url == manualUrl }
        assertEquals(setOf(SourceOrigin.MANUAL, SourceOrigin.DIRECT), m.origins)
        assertEquals(subscriptionUrl, m.subscriptionUrl)
        val others = live.first { it.url == "https://live.example/other.m3u" }
        assertEquals(setOf(SourceOrigin.DIRECT), others.origins)
        assertEquals("https://subs.example.com/other.json", others.subscriptionUrl)
        val addedY = live.first { it.url == yUrl }
        assertEquals(setOf(SourceOrigin.DIRECT), addedY.origins)
        assertEquals(subscriptionUrl, addedY.subscriptionUrl)

        val yDisabled = addedY.copy(enabled = false)
        support.preferences.setLiveSources(live.map { if (it.url == yUrl) yDisabled else it })

        directCms.fetchResult = ApiResult.Success(
            DirectSourceList(
                name = "订阅 A",
                liveSources = listOf(
                    liveSource("Y 直连 新名", yUrl, setOf(SourceOrigin.DIRECT)),
                    liveSource("Z 直连", zUrl, setOf(SourceOrigin.DIRECT)),
                ),
            ),
        )
        val refreshed = repository.refreshDirectSubscription(subscriptionUrl)
        assertTrue(refreshed is ApiResult.Success)
        assertEquals(2, (refreshed as ApiResult.Success).value.importedLive)

        live = support.preferences.liveSources.first()
        // 服务器、手动、其他订阅直连与新增 Y/Z 顺序；Y 原位替换（保留启停/顺序）
        assertEquals(
            listOf(serverUrl, manualUrl, "https://live.example/other.m3u", yUrl, zUrl),
            live.map { it.url },
        )
        val xAfter = live.first { it.url == serverUrl }
        assertEquals(setOf(SourceOrigin.SERVER_DEFAULT), xAfter.origins)
        assertEquals("", xAfter.subscriptionUrl)
        val mAfter = live.first { it.url == manualUrl }
        assertEquals(setOf(SourceOrigin.MANUAL), mAfter.origins)
        assertEquals("", mAfter.subscriptionUrl)
        val othersAfter = live.first { it.url == "https://live.example/other.m3u" }
        assertEquals(setOf(SourceOrigin.DIRECT), othersAfter.origins)
        assertEquals("https://subs.example.com/other.json", othersAfter.subscriptionUrl)
        val yAfter = live.first { it.url == yUrl }
        assertEquals("Y 直连 新名", yAfter.name)
        assertFalse(yAfter.enabled)
        assertEquals(yDisabled.sortOrder, yAfter.sortOrder)
        assertEquals(subscriptionUrl, yAfter.subscriptionUrl)
        val z = live.first { it.url == zUrl }
        assertEquals(subscriptionUrl, z.subscriptionUrl)
        assertEquals(setOf(SourceOrigin.DIRECT), z.origins)
    }

    @Test
    fun deleteDirectSubscription_removesSubscriptionLiveSourcesAndStripsSharedOrigins() = runTest {
        val support = createSupport()
        val subscriptionUrl = "https://subs.example.com/list.json"
        val serverUrl = "https://live.example/server.m3u"
        val manualUrl = "https://live.example/manual.m3u"
        val onlyUrl = "https://live.example/only.m3u"
        val otherUrl = "https://live.example/other.m3u"
        support.preferences.setLiveSources(
            listOf(
                liveSource("服务器直播", serverUrl, setOf(SourceOrigin.SERVER_DEFAULT))
                    .copy(subscriptionUrl = subscriptionUrl, origins = setOf(SourceOrigin.SERVER_DEFAULT, SourceOrigin.DIRECT)),
                liveSource("手动直播", manualUrl, setOf(SourceOrigin.MANUAL))
                    .copy(subscriptionUrl = subscriptionUrl, origins = setOf(SourceOrigin.MANUAL, SourceOrigin.DIRECT)),
                liveSource("仅订阅直播", onlyUrl, setOf(SourceOrigin.DIRECT)).copy(subscriptionUrl = subscriptionUrl),
                liveSource("其他订阅直连", otherUrl, setOf(SourceOrigin.DIRECT))
                    .copy(subscriptionUrl = "https://subs.example.com/other.json"),
            ),
        )
        support.preferences.setDirectSubscriptions(listOf(DirectSubscription(subscriptionUrl, "订阅 A", 1L)))
        val repository = support.repository { _, _, _ -> FakeApi("", { null }, {}) }

        repository.deleteDirectSubscription("$subscriptionUrl/")

        val live = support.preferences.liveSources.first()
        assertEquals(listOf(serverUrl, manualUrl, otherUrl), live.map { it.url })
        val server = live.first { it.url == serverUrl }
        assertEquals(setOf(SourceOrigin.SERVER_DEFAULT), server.origins)
        assertEquals("", server.subscriptionUrl)
        val manual = live.first { it.url == manualUrl }
        assertEquals(setOf(SourceOrigin.MANUAL), manual.origins)
        assertEquals("", manual.subscriptionUrl)
        val other = live.first { it.url == otherUrl }
        assertEquals("https://subs.example.com/other.json", other.subscriptionUrl)
        assertEquals(setOf(SourceOrigin.DIRECT), other.origins)
    }

    @Test
    fun logout_keepsDirectLiveSourcesAndDropsServerLiveSources() = runTest {
        val support = createSupport()
        val serverLive = liveSource("服务器直播", "https://live.example/server.m3u")
            .copy(origins = setOf(SourceOrigin.SERVER_DEFAULT))
        val manualLive = liveSource("手动直播", "https://live.example/manual.m3u")
            .copy(origins = setOf(SourceOrigin.MANUAL))
        val directLive = liveSource("直连直播", "https://live.example/direct.m3u")
            .copy(origins = setOf(SourceOrigin.DIRECT), subscriptionUrl = "https://subs.example.com/list.json")
        val sharedLive = liveSource("共享直播", "https://live.example/shared.m3u")
            .copy(
                origins = setOf(SourceOrigin.SERVER_DEFAULT, SourceOrigin.DIRECT),
                subscriptionUrl = "https://subs.example.com/list.json",
                sortOrder = 3,
            )
        support.preferences.setLiveSources(listOf(serverLive, manualLive, directLive, sharedLive))
        val repository = support.repository { _, _, _ -> FakeApi("", { null }, {}) }

        repository.logout()

        val remaining = support.preferences.liveSources.first()
        assertEquals(listOf("直连直播", "共享直播"), remaining.map { it.name })
        val direct = remaining.first { it.name == "直连直播" }
        assertEquals(setOf(SourceOrigin.DIRECT), direct.origins)
        assertEquals("https://subs.example.com/list.json", direct.subscriptionUrl)
        val shared = remaining.first { it.name == "共享直播" }
        assertEquals(setOf(SourceOrigin.DIRECT), shared.origins)
        assertEquals(3, shared.sortOrder)
    }

    @Test
    fun connect_switchingServer_resetsServerLiveSourcesButKeepsDirectLiveSources() = runTest {
        val support = createSupport()
        support.preferences.setServerUrl("https://old.example.com")
        val oldServerLive = liveSource("旧服务器直播", "https://live.example/old-server.m3u")
            .copy(origins = setOf(SourceOrigin.SERVER_DEFAULT))
        val manualLive = liveSource("手动直播", "https://live.example/manual.m3u")
            .copy(origins = setOf(SourceOrigin.MANUAL))
        val directLive = liveSource("直连直播", "https://live.example/direct.m3u")
            .copy(
                origins = setOf(SourceOrigin.SERVER_DEFAULT, SourceOrigin.DIRECT),
                subscriptionUrl = "https://subs.example.com/list.json",
            )
        support.preferences.setLiveSources(listOf(oldServerLive, manualLive, directLive))
        val api = FakeApi("", { null }, {})
        api.statusResults += ApiResult.Success(status(verified = false, passwordRequired = true))
        api.statusResults += ApiResult.Success(status(verified = true, passwordRequired = true))
        api.loginResult = ApiResult.Success(status(verified = true, passwordRequired = true))
        val repository = support.repository { _, _, _ -> api }

        val result = repository.connect("https://new.example.com", password = "secret")

        assertTrue(result is ConnectResult.Connected)
        // persistConnected(resetSources=true) 保留 DIRECT 直播源，随后的服务端刷新合并也不丢弃它们
        val live = support.preferences.liveSources.first()
        assertEquals(listOf("直连直播"), live.map { it.name })
        assertEquals(setOf(SourceOrigin.DIRECT), live.single().origins)
        assertEquals("https://subs.example.com/list.json", live.single().subscriptionUrl)
    }

    @Test
    fun importDirectSources_summaryCarriesLiveCountAndSkipCounts() = runTest {
        val support = createSupport()
        val repository = support.repository { _, _, _ -> FakeApi("", { null }, {}) }

        val result = repository.importDirectSources(
            """{"sources":[{"name":"点播 A","url":"https://direct.example.com/api.php/provide/vod"}],"liveSources":[
                {"name":"央视直播","url":"https://live.example/cctv.m3u"},
                {"name":"重复直播","url":"https://live.example/cctv.m3u"},
                {"name":"坏直播","url":"ftp://live.example/bad.m3u"}
            ]}""",
        )

        assertTrue(result is ApiResult.Success)
        val summary = (result as ApiResult.Success).value
        assertEquals(1, summary.imported)
        assertEquals(1, summary.importedLive)
        assertEquals(1, summary.duplicates)
        assertEquals(1, summary.invalid)
        assertEquals(0, summary.truncated)
        assertNull(summary.subscriptionName)
        assertNull(summary.subscriptionUrl)
        assertEquals(
            "已导入 1 个点播源、已导入 1 个直播源，跳过 1 个重复源，跳过 1 个无效地址。",
            summary.summaryText(),
        )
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
        directCms: DirectCms = FakeDirectCms(),
        sourceHealthStore: SourceHealthActions? = null,
        onSessionExpired: () -> Unit = {},
        factory: (String, () -> String?, (String?) -> Unit) -> LibreTvApiClient,
    ): LibreTvRepository = LibreTvRepository(
        apiFactory = factory,
        preferences = preferences,
        sessionStore = sessionStore,
        sourceHealthStore = sourceHealthStore,
        onSessionExpired = onSessionExpired,
        directCms = directCms,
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

    private fun liveSource(
        name: String,
        url: String,
        origins: Set<SourceOrigin> = setOf(SourceOrigin.MANUAL),
    ): LiveSourceConfig = LiveSourceConfig(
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

    private class FakeDirectCms : DirectCms {
        var searchResult: ApiResult<SearchResult> = ApiResult.Success(SearchResult(emptyList(), 0))
        var detailResult: ApiResult<VideoDetail> = ApiResult.NetworkFailure("unused")
        var testResult: ApiResult<Unit> = ApiResult.Success(Unit)
        var fetchResult: ApiResult<DirectSourceList> = ApiResult.NetworkFailure("unused")
        var lastSearchSources: List<SourceConfig>? = null
        var lastDetailId: String? = null
        var lastTestSource: SourceConfig? = null
        var lastFetchUrl: String? = null

        override suspend fun search(keyword: String, sources: List<SourceConfig>): ApiResult<SearchResult> {
            lastSearchSources = sources
            return searchResult
        }

        override suspend fun detail(vodId: String, source: SourceConfig): ApiResult<VideoDetail> {
            lastDetailId = vodId
            return detailResult
        }

        override suspend fun test(source: SourceConfig): ApiResult<Unit> {
            lastTestSource = source
            return testResult
        }

        override suspend fun fetchSourceList(url: String): ApiResult<DirectSourceList> {
            lastFetchUrl = url
            return fetchResult
        }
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
