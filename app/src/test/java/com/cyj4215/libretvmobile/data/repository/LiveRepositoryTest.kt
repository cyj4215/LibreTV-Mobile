package com.cyj4215.libretvmobile.data.repository

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.AppStatus
import com.cyj4215.libretvmobile.data.api.LibreTvApiClient
import com.cyj4215.libretvmobile.data.api.LiveChannel
import com.cyj4215.libretvmobile.data.api.LiveEpg
import com.cyj4215.libretvmobile.data.api.LivePlaylist
import com.cyj4215.libretvmobile.data.api.LiveSourceConfig
import com.cyj4215.libretvmobile.data.api.RecommendItem
import com.cyj4215.libretvmobile.data.api.SearchItem
import com.cyj4215.libretvmobile.data.api.SearchResult
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.data.api.SourceListPayload
import com.cyj4215.libretvmobile.data.api.SubscriptionConfig
import com.cyj4215.libretvmobile.data.api.UrlNormalizer
import com.cyj4215.libretvmobile.data.api.VideoDetail
import com.cyj4215.libretvmobile.data.local.AppPreferences
import com.cyj4215.libretvmobile.data.local.SecureSessionStore
import com.cyj4215.libretvmobile.data.local.SessionCipher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class LiveRepositoryTest {
    @Test
    fun loadCatalog_mergesEnabledSourcesAndDeduplicatesByUrl() = runTest {
        val support = support()
        val sourceA = liveSource("a", "https://live.example/a.m3u", "https://e/a.xml")
        val sourceB = liveSource("b", "https://live.example/b.m3u", "https://e/b.xml")
        support.preferences.setLiveSources(listOf(sourceA, sourceB))
        val api = FakeApi()
        val shared = channel("cctv1", "CCTV-1", "https://stream.example/one.m3u8")
        api.livePlaylists[sourceA.url] = ApiResult.Success(LivePlaylist(channels = listOf(shared), groups = listOf("央视")))
        api.livePlaylists[sourceB.url] = ApiResult.Success(LivePlaylist(channels = listOf(shared), groups = emptyList()))
        val repository = support.repository(api)

        val result = repository.loadCatalog(force = true)

        assertTrue(result is ApiResult.Success)
        val catalog = (result as ApiResult.Success).value
        assertEquals(1, catalog.channels.size)
        assertEquals(listOf("央视"), catalog.groups)
        assertEquals(0, catalog.failedSources)
    }

    @Test
    fun loadCatalog_oneSourceFailure_returnsOtherChannelsAndCount() = runTest {
        val support = support()
        val good = liveSource("good", "https://live.example/good.m3u")
        val bad = liveSource("bad", "https://live.example/bad.m3u")
        support.preferences.setLiveSources(listOf(good, bad))
        val api = FakeApi()
        api.livePlaylists[good.url] = ApiResult.Success(
            LivePlaylist(channels = listOf(channel("c1", "CCTV-1", "https://stream.example/1.m3u8")), groups = listOf("央视")),
        )
        api.livePlaylists[bad.url] = ApiResult.NetworkFailure("bad source")
        val repository = support.repository(api)

        val result = repository.loadCatalog()

        assertTrue(result is ApiResult.Success)
        val catalog = (result as ApiResult.Success).value
        assertEquals(1, catalog.channels.size)
        assertEquals(1, catalog.failedSources)
    }

    @Test
    fun loadCatalog_allSourcesFail_returnsFailureInsteadOfEmptyChannelList() = runTest {
        val support = support()
        val source = liveSource("bad", "https://live.example/bad.m3u")
        support.preferences.setLiveSources(listOf(source))
        val api = FakeApi()
        api.livePlaylists[source.url] = ApiResult.NetworkFailure("bad source")
        val repository = support.repository(api)

        val result = repository.loadCatalog()

        assertTrue(result is ApiResult.NetworkFailure)
    }

    @Test
    fun loadEpg_usesSourceEpgAndTvgId() = runTest {
        val support = support()
        val api = FakeApi()
        val repository = support.repository(api)
        val source = liveSource("a", "https://live.example/a.m3u", "https://e/a.xml")
        val channel = channel("c1", "CCTV-1", "https://stream.example/1.m3u8", tvgId = "cctv1")
        api.liveEpgs["https://e/a.xml|cctv1"] = ApiResult.Success(LiveEpg(channelId = "cctv1"))

        val result = repository.loadEpg(source, channel)

        assertTrue(result is ApiResult.Success)
        assertEquals("https://e/a.xml", api.lastEpgUrl)
        assertEquals("cctv1", api.lastEpgChannel)
    }

    @Test
    fun rememberChannel_persistsOnlyOneChannel() = runTest {
        val support = support()
        val repository = support.repository(FakeApi())
        val first = channel("a", "A", "https://stream.example/a.m3u8")
        val second = channel("b", "B", "https://stream.example/b.m3u8")

        repository.rememberChannel(first)
        repository.rememberChannel(second)

        assertEquals(second, support.preferences.lastLiveChannel.first())
    }

    @Test
    fun setFavorite_persistsImmediately() = runTest {
        val support = support()
        val repository = support.repository(FakeApi())

        repository.setFavorite("https://stream.example/a.m3u8", true)
        assertEquals(setOf("https://stream.example/a.m3u8"), support.preferences.liveFavorites.first())

        repository.setFavorite("https://stream.example/a.m3u8", false)
        assertEquals(emptySet<String>(), support.preferences.liveFavorites.first())
    }

    @Test
    fun refreshLiveSources_keepsExistingOnFailure() = runTest {
        val support = support()
        val manual = liveSource("manual", "https://live.example/manual.m3u")
        support.preferences.setServerUrl("https://tv.example.com")
        support.preferences.setLiveSources(listOf(manual))
        val api = FakeApi()
        api.statusResult = ApiResult.Success(
            AppStatus(
                passwordRequired = true,
                verified = true,
                version = "2.24.3",
                defaultSources = emptyList(),
                defaultSubscriptions = listOf(SubscriptionConfig("https://subs.example.com/list.json")),
            ),
        )
        api.subscriptionPayloadResult = ApiResult.NetworkFailure("subscription down")
        val repository = support.repository(api)

        val result = repository.refreshSourcesFromServer()

        assertTrue(result is ApiResult.Success)
        assertEquals(listOf(manual.url), support.preferences.liveSources.first().map { it.url })
    }

    @Test
    fun updateManualSource_changesNameUrlEpgAndRecomputesId() = runTest {
        val support = support()
        val manual = liveSource("manual", "https://live.example/manual.m3u", "https://e/old.xml")
            .copy(name = "旧名字")
        val server = liveSource("server", "https://live.example/server.m3u")
            .copy(origins = setOf(SourceOrigin.SERVER_DEFAULT))
        support.preferences.setLiveSources(listOf(manual, server))
        val repository = support.repository(FakeApi())
        val newUrl = "https://live.example/renamed.m3u"

        repository.updateManualSource(manual.id, " 新名字 ", newUrl, "   ")

        val sources = support.preferences.liveSources.first()
        assertEquals(2, sources.size)
        val updated = sources.first { it.id == UrlNormalizer.sourceId(newUrl) }
        assertEquals("新名字", updated.name)
        assertEquals(newUrl, updated.url)
        assertNull(updated.epg)
        assertEquals(setOf(SourceOrigin.MANUAL), updated.origins)
        assertEquals(server, sources.first { it.id == server.id })
    }

    @Test
    fun updateManualSource_blankNameKeepsExistingName() = runTest {
        val support = support()
        val manual = liveSource("manual", "https://live.example/manual.m3u").copy(name = "原名称")
        support.preferences.setLiveSources(listOf(manual))
        val repository = support.repository(FakeApi())

        repository.updateManualSource(manual.id, "   ", manual.url, null)

        assertEquals("原名称", support.preferences.liveSources.first().single().name)
    }

    @Test
    fun updateManualSource_rejectsServerOwnedSource() = runTest {
        val support = support()
        val server = liveSource("server", "https://live.example/server.m3u")
            .copy(origins = setOf(SourceOrigin.SERVER_DEFAULT))
        support.preferences.setLiveSources(listOf(server))
        val repository = support.repository(FakeApi())

        var failed = false
        try {
            repository.updateManualSource(server.id, "改名", "https://live.example/other.m3u", null)
        } catch (_: IllegalArgumentException) {
            failed = true
        }

        assertTrue(failed)
        assertEquals(listOf(server), support.preferences.liveSources.first())
    }

    @Test
    fun updateManualSource_rejectsDuplicateUrl() = runTest {
        val support = support()
        val manual = liveSource("manual", "https://live.example/manual.m3u")
        val other = liveSource("other", "https://live.example/other.m3u")
        support.preferences.setLiveSources(listOf(manual, other))
        val repository = support.repository(FakeApi())

        var failed = false
        try {
            // Trailing slash canonicalizes to the same address as the existing source.
            repository.updateManualSource(manual.id, "改名", "https://live.example/other.m3u/", null)
        } catch (_: IllegalArgumentException) {
            failed = true
        }

        assertTrue(failed)
        assertEquals(listOf(manual, other), support.preferences.liveSources.first())
    }

    @Test
    fun updateManualSource_rejectsBlankUrl() = runTest {
        val support = support()
        val manual = liveSource("manual", "https://live.example/manual.m3u")
        support.preferences.setLiveSources(listOf(manual))
        val repository = support.repository(FakeApi())

        var failed = false
        try {
            repository.updateManualSource(manual.id, "改名", "   ", null)
        } catch (_: IllegalArgumentException) {
            failed = true
        }

        assertTrue(failed)
        assertEquals(listOf(manual), support.preferences.liveSources.first())
    }

    @Test
    fun deleteManualSource_removesManualOnlySource() = runTest {
        val support = support()
        val manual = liveSource("manual", "https://live.example/manual.m3u")
        val server = liveSource("server", "https://live.example/server.m3u")
            .copy(origins = setOf(SourceOrigin.SERVER_DEFAULT))
        support.preferences.setLiveSources(listOf(manual, server))
        val repository = support.repository(FakeApi())

        repository.deleteManualSource(manual.id)

        assertEquals(listOf(server), support.preferences.liveSources.first())
    }

    @Test
    fun deleteManualSource_onSharedEntryRemovesOnlyManualOrigin() = runTest {
        val support = support()
        val shared = liveSource("shared", "https://live.example/shared.m3u")
            .copy(origins = setOf(SourceOrigin.SERVER_DEFAULT, SourceOrigin.MANUAL))
        support.preferences.setLiveSources(listOf(shared))
        val repository = support.repository(FakeApi())

        repository.deleteManualSource(shared.id)

        val remaining = support.preferences.liveSources.first().single()
        assertEquals(shared.id, remaining.id)
        assertEquals(shared.url, remaining.url)
        assertEquals(setOf(SourceOrigin.SERVER_DEFAULT), remaining.origins)
    }

    @Test
    fun deleteManualSource_ignoresServerOwnedSource() = runTest {
        val support = support()
        val server = liveSource("server", "https://live.example/server.m3u")
            .copy(origins = setOf(SourceOrigin.SERVER_DEFAULT))
        support.preferences.setLiveSources(listOf(server))
        val repository = support.repository(FakeApi())

        repository.deleteManualSource(server.id)

        assertEquals(listOf(server), support.preferences.liveSources.first())
    }

    @Test
    fun refreshLiveSources_keepsDirectSourcesAlongsideServerAndManual() = runTest {
        val support = support()
        val manual = liveSource("manual", "https://live.example/manual.m3u")
        val direct = liveSource("direct", "https://live.example/direct.m3u").copy(
            origins = setOf(SourceOrigin.DIRECT),
            subscriptionUrl = "https://subs.example.com/list.json",
        )
        val directShared = liveSource("direct-shared", "https://live.example/shared.m3u").copy(
            origins = setOf(SourceOrigin.DIRECT),
            subscriptionUrl = "https://subs.example.com/list.json",
        )
        val server = liveSource("server", "https://live.example/server.m3u")
            .copy(origins = setOf(SourceOrigin.SERVER_DEFAULT))
        support.preferences.setServerUrl("https://tv.example.com")
        support.preferences.setLiveSources(listOf(manual, direct, directShared))
        val api = FakeApi()
        api.statusResult = ApiResult.Success(
            AppStatus(
                passwordRequired = true,
                verified = true,
                version = "2.24.3",
                defaultSources = emptyList(),
                defaultLiveSources = listOf(
                    server,
                    liveSource("server-shared", "https://live.example/shared.m3u")
                        .copy(origins = setOf(SourceOrigin.SERVER_DEFAULT)),
                ),
                defaultSubscriptions = emptyList(),
            ),
        )
        val repository = support.repository(api)

        val result = repository.refreshSourcesFromServer()

        assertTrue(result is ApiResult.Success)
        val merged = support.preferences.liveSources.first()
        assertEquals(
            listOf("https://live.example/server.m3u", "https://live.example/shared.m3u", manual.url, direct.url),
            merged.map { it.url },
        )
        assertEquals(setOf(SourceOrigin.SERVER_DEFAULT), merged[0].origins)
        // 服务端同 URL 条目保留 DIRECT 来源与订阅归属
        assertEquals(setOf(SourceOrigin.SERVER_DEFAULT, SourceOrigin.DIRECT), merged[1].origins)
        assertEquals("https://subs.example.com/list.json", merged[1].subscriptionUrl)
        assertEquals(setOf(SourceOrigin.MANUAL), merged[2].origins)
        assertEquals(setOf(SourceOrigin.DIRECT), merged[3].origins)
        assertEquals("https://subs.example.com/list.json", merged[3].subscriptionUrl)
    }

    @Test
    fun deleteDirectSource_removesDirectOnlySource() = runTest {
        val support = support()
        val direct = liveSource("direct", "https://live.example/direct.m3u").copy(
            origins = setOf(SourceOrigin.DIRECT),
            subscriptionUrl = "https://subs.example.com/list.json",
        )
        val manual = liveSource("manual", "https://live.example/manual.m3u")
        support.preferences.setLiveSources(listOf(direct, manual))
        val repository = support.repository(FakeApi())

        repository.deleteDirectSource(direct.id)

        assertEquals(listOf(manual), support.preferences.liveSources.first())
    }

    @Test
    fun deleteDirectSource_onSharedEntryStripsOnlyDirectOriginAndClearsSubscriptionUrl() = runTest {
        val support = support()
        val shared = liveSource("shared", "https://live.example/shared.m3u").copy(
            origins = setOf(SourceOrigin.SERVER_DEFAULT, SourceOrigin.DIRECT),
            subscriptionUrl = "https://subs.example.com/list.json",
        )
        val other = liveSource("other", "https://live.example/other.m3u")
            .copy(origins = setOf(SourceOrigin.SERVER_DEFAULT))
        support.preferences.setLiveSources(listOf(shared, other))
        val repository = support.repository(FakeApi())

        repository.deleteDirectSource(shared.id)

        val remaining = support.preferences.liveSources.first()
        assertEquals(2, remaining.size)
        val kept = remaining.first { it.id == shared.id }
        assertEquals(setOf(SourceOrigin.SERVER_DEFAULT), kept.origins)
        assertEquals("", kept.subscriptionUrl)
        assertEquals(other, remaining.first { it.id == other.id })
    }

    @Test
    fun deleteDirectSource_ignoresNonDirectSource() = runTest {
        val support = support()
        val manual = liveSource("manual", "https://live.example/manual.m3u")
        support.preferences.setLiveSources(listOf(manual))
        val repository = support.repository(FakeApi())

        repository.deleteDirectSource(manual.id)
        repository.deleteDirectSource("missing")

        assertEquals(listOf(manual), support.preferences.liveSources.first())
    }

    private suspend fun TestScope.support(): Support {
        val dir = createTempDir()
        val preferencesStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(dir, "preferences.preferences_pb") },
        )
        val sessionStore = SecureSessionStore(
            PreferenceDataStoreFactory.create(
                scope = backgroundScope,
                produceFile = { File(dir, "session.preferences_pb") },
            ),
            FakeSessionCipher(),
        )
        val preferences = AppPreferences(preferencesStore)
        preferences.setServerUrl("https://tv.example.com")
        return Support(preferences, sessionStore)
    }

    private fun Support.repository(api: LibreTvApiClient): LiveRepository =
        LiveRepositoryImpl(
            apiFactory = { _, _, _ -> api },
            preferences = preferences,
            sessionStore = sessionStore,
        )

    private fun TestScope.createTempDir(): File =
        Files.createTempDirectory("live-repository").toFile()

    private fun liveSource(
        id: String,
        url: String,
        epg: String? = null,
    ): LiveSourceConfig = LiveSourceConfig(
        id = id,
        name = id,
        url = url,
        epg = epg,
    )

    private fun channel(
        id: String,
        name: String,
        url: String,
        tvgId: String = "",
    ): LiveChannel = LiveChannel(
        id = id,
        name = name,
        url = url,
        tvgId = tvgId,
    )

    private class FakeSessionCipher : SessionCipher {
        override fun encrypt(plainText: String): String = "enc:$plainText"
        override fun decrypt(encoded: String): String = encoded.removePrefix("enc:")
    }

    private class FakeApi : LibreTvApiClient {
        override val baseUrl = "https://tv.example.com"
        var statusResult: ApiResult<AppStatus> = ApiResult.NetworkFailure("unused")
        var subscriptionPayloadResult: ApiResult<SourceListPayload> = ApiResult.NetworkFailure("unused")
        val livePlaylists = mutableMapOf<String, ApiResult<LivePlaylist>>()
        val liveEpgs = mutableMapOf<String, ApiResult<LiveEpg>>()
        var lastEpgUrl: String? = null
        var lastEpgChannel: String? = null

        override suspend fun status(): ApiResult<AppStatus> = statusResult

        override suspend fun login(password: String): ApiResult<AppStatus> = statusResult

        override suspend fun search(keyword: String, sources: List<SourceConfig>): ApiResult<SearchResult> =
            ApiResult.Success(SearchResult(emptyList(), 0))

        override suspend fun detail(vodId: String, source: SourceConfig): ApiResult<VideoDetail> =
            ApiResult.NetworkFailure("unused")

        override suspend fun subscriptionSourcePayload(url: String): ApiResult<SourceListPayload> =
            subscriptionPayloadResult

        override suspend fun douban(
            type: String,
            tag: String,
            pageStart: Int,
            pageSize: Int,
        ): ApiResult<List<RecommendItem>> = ApiResult.NetworkFailure("unused")

        override suspend fun hotList(id: String): ApiResult<List<RecommendItem>> =
            ApiResult.NetworkFailure("unused")

        override suspend fun livePlaylist(url: String, force: Boolean): ApiResult<LivePlaylist> =
            livePlaylists[url] ?: ApiResult.NetworkFailure("missing")

        override suspend fun liveEpg(epgUrl: String, tvgId: String, force: Boolean): ApiResult<LiveEpg> {
            lastEpgUrl = epgUrl
            lastEpgChannel = tvgId
            return liveEpgs["$epgUrl|$tvgId"] ?: ApiResult.NetworkFailure("missing")
        }

        override fun proxyUrl(original: String): String = original

        override fun clearSession() = Unit
    }

    private data class Support(
        val preferences: AppPreferences,
        val sessionStore: SecureSessionStore,
    )
}
