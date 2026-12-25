package com.cyj4215.libretvmobile.data.transfer

import com.cyj4215.libretvmobile.data.api.LiveSourceConfig
import com.cyj4215.libretvmobile.data.api.RecommendPreference
import com.cyj4215.libretvmobile.data.api.RecommendSource
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.data.local.HistoryEntry
import com.cyj4215.libretvmobile.data.local.PlaybackSettings
import com.cyj4215.libretvmobile.data.local.ThemeMode
import com.cyj4215.libretvmobile.data.local.WatchlistEntry
import com.cyj4215.libretvmobile.data.local.WatchlistStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalDataTransferCodecTest {
    @Test
    fun encodeDecode_roundTripsSourcesHistoryWatchlistAndSettings() {
        val snapshot = snapshot()

        val decoded = LocalDataTransferCodec.decode(LocalDataTransferCodec.encode(snapshot))

        assertTrue(decoded.isSuccess)
        assertEquals(snapshot, decoded.getOrThrow())
    }

    @Test
    fun encodeDecode_roundTripsEpisodeProgress() {
        val snapshot = snapshot().copy(
            progress = mapOf("progress:abc" to 42_000L, "progress:def" to 7_000L),
        )

        val decoded = LocalDataTransferCodec.decode(LocalDataTransferCodec.encode(snapshot))

        assertEquals(snapshot.progress, decoded.getOrThrow().progress)
    }

    @Test
    fun encodeDecode_roundTripsRecommendPreference() {
        val snapshot = snapshot().copy(
            recommendPreference = RecommendPreference(
                source = RecommendSource.DOUBAN,
                doubanType = "tv",
                doubanTag = "国产剧",
                hotListId = "douban_tv_weekly",
            ),
        )

        val decoded = LocalDataTransferCodec.decode(LocalDataTransferCodec.encode(snapshot))

        assertEquals(snapshot.recommendPreference, decoded.getOrThrow().recommendPreference)
    }

    @Test
    fun decode_legacyFileWithoutRecommendPreference_succeedsWithNull() {
        val legacy = """{"version":1,"sources":[],"liveSources":[],"history":[],"watchlist":[],"settings":{},"themeMode":"PAPER"}"""

        val decoded = LocalDataTransferCodec.decode(legacy)

        assertTrue(decoded.isSuccess)
        assertEquals(null, decoded.getOrThrow().recommendPreference)
    }

    @Test
    fun decode_legacyBangumiRecommendPreference_dropsToNull() {
        val encoded = LocalDataTransferCodec.encode(
            snapshot().copy(recommendPreference = RecommendPreference(source = RecommendSource.DOUBAN)),
        )
        val legacy = encoded.replace("\"source\":\"DOUBAN\"", "\"source\":\"BANGUMI\"")

        assertTrue(legacy.contains("BANGUMI"))
        val decoded = LocalDataTransferCodec.decode(legacy)

        assertTrue(decoded.isSuccess)
        assertEquals(null, decoded.getOrThrow().recommendPreference)
    }

    @Test
    fun decode_rejectsMissingSections() {
        assertTrue(LocalDataTransferCodec.decode("{\"version\":1}").isFailure)
    }

    @Test
    fun decode_deduplicatesEntryIds() {
        val duplicateSources = snapshot().copy(
            sources = listOf(sourceConfig(), sourceConfig(url = "https://second.example.com/api.php/provide/vod").copy(name = "重复来源")),
        )

        val decoded = LocalDataTransferCodec.decode(LocalDataTransferCodec.encode(duplicateSources))

        assertTrue(decoded.isSuccess)
        assertEquals(1, decoded.getOrThrow().sources.size)
    }

    @Test
    fun codec_roundTripsDirectSubscriptionsAndAcceptsLegacySnapshot() {
        val snapshot = LocalDataSnapshot(
            directSubscriptions = listOf(
                com.cyj4215.libretvmobile.data.direct.DirectSubscription(
                    "https://subs.example.com/list.json",
                    "订阅 A",
                    123L,
                ),
            ),
        )
        val decoded = LocalDataTransferCodec.decode(LocalDataTransferCodec.encode(snapshot)).getOrThrow()
        assertEquals(snapshot.directSubscriptions, decoded.directSubscriptions)

        val legacy = org.json.JSONObject(LocalDataTransferCodec.encode(LocalDataSnapshot()))
            .apply { remove("directSubscriptions") }
            .toString()
        assertEquals(emptyList<Any>(), LocalDataTransferCodec.decode(legacy).getOrThrow().directSubscriptions)
    }

    @Test
    fun codec_roundTripsDirectLiveSourceWithSubscriptionUrl() {
        val directLive = LiveSourceConfig(
            id = "direct-live-id",
            key = "direct-live-id",
            name = "直连直播",
            url = "https://live.example/direct.m3u",
            epg = "https://live.example/epg.xml",
            enabled = false,
            origins = setOf(SourceOrigin.DIRECT),
            sortOrder = 1,
            subscriptionUrl = "https://subs.example.com/list.json",
        )
        val sharedLive = liveSource().copy(
            origins = setOf(SourceOrigin.SERVER_DEFAULT, SourceOrigin.DIRECT),
            subscriptionUrl = "https://subs.example.com/list.json",
        )
        val snapshot = snapshot().copy(liveSources = listOf(directLive, sharedLive))

        val decoded = LocalDataTransferCodec.decode(LocalDataTransferCodec.encode(snapshot)).getOrThrow()

        assertEquals(snapshot.liveSources, decoded.liveSources)
        assertEquals(setOf(SourceOrigin.DIRECT), decoded.liveSources.first().origins)
        assertEquals("https://subs.example.com/list.json", decoded.liveSources.first().subscriptionUrl)
    }

    @Test
    fun codec_legacyLiveSourcesWithoutSubscriptionUrl_defaultsToEmpty() {
        val encoded = org.json.JSONObject(LocalDataTransferCodec.encode(snapshot()))
        val liveArray = encoded.getJSONArray("liveSources")
        val legacyLive = liveArray.getJSONObject(0)
            .apply { remove("subscriptionUrl"); put("origins", org.json.JSONArray().put("DIRECT")) }
        liveArray.put(0, legacyLive)
        // Guard: the field is actually absent in the legacy payload.
        assertFalse(legacyLive.has("subscriptionUrl"))
        val legacy = encoded.toString()

        val decoded = LocalDataTransferCodec.decode(legacy).getOrThrow()

        val live = decoded.liveSources.single()
        assertEquals("", live.subscriptionUrl)
        assertEquals(setOf(SourceOrigin.DIRECT), live.origins)
    }

    @Test
    fun decode_rejectsBlankInput() {
        assertTrue(LocalDataTransferCodec.decode("   ").isFailure)
    }

    @Test
    fun decode_rejectsUnsupportedVersion() {
        val raw = LocalDataTransferCodec.encode(snapshot())
            .replace("\"version\":1", "\"version\":99")

        assertTrue(LocalDataTransferCodec.decode(raw).isFailure)
    }

    @Test
    fun decode_rejectsMalformedJson() {
        assertTrue(LocalDataTransferCodec.decode("{not-json").isFailure)
    }

    @Test
    fun exportNeverContainsSessionCookieOrPassword() {
        val raw = LocalDataTransferCodec.encode(snapshot())

        assertFalse(raw.contains("ltv_session", ignoreCase = true))
        assertFalse(raw.contains("cookie", ignoreCase = true))
        assertFalse(raw.contains("password", ignoreCase = true))
    }

    @Test
    fun exportKeepsSourceUrlsButWarnsThroughCaller() {
        val sourceUrl = "https://source.example.com/api.php/provide/vod?token=third-party"
        val snapshot = snapshot().copy(
            sources = listOf(sourceConfig(url = sourceUrl)),
        )

        val raw = LocalDataTransferCodec.encode(
            LocalDataTransferCodec.sanitizedForExport(snapshot),
        )

        assertTrue(raw.contains(sourceUrl))
    }

    private fun snapshot(): LocalDataSnapshot = LocalDataSnapshot(
        sources = listOf(sourceConfig()),
        liveSources = listOf(liveSource()),
        history = listOf(historyEntry()),
        watchlist = listOf(watchlistEntry()),
        settings = PlaybackSettings(
            autoplayNext = false,
            resumeEnabled = true,
            resumeThresholdMs = 8_000,
        ),
        themeMode = ThemeMode.INK,
        showLiveTab = true,
        recommendPreference = RecommendPreference(
            source = RecommendSource.HOT_LIST,
            hotListId = "douban_movie_weekly",
        ),
    )

    private fun sourceConfig(
        url: String = "https://source.example.com/api.php/provide/vod",
    ): SourceConfig = SourceConfig(
        id = "source-id",
        key = "custom_0",
        name = "测试源",
        url = url,
        detail = "https://source.example.com",
        isAdult = false,
        enabled = true,
        origins = setOf(SourceOrigin.SERVER_DEFAULT, SourceOrigin.MANUAL),
        sortOrder = 3,
    )

    private fun liveSource(): LiveSourceConfig = LiveSourceConfig(
        id = "live-id",
        key = "live_0",
        name = "央视直播",
        url = "https://live.example/list.m3u",
        epg = "https://live.example/epg.xml",
        enabled = false,
        origins = setOf(SourceOrigin.SERVER_DEFAULT),
        sortOrder = 2,
    )

    private fun historyEntry(): HistoryEntry = HistoryEntry(
        title = "测试历史",
        cover = "https://img.example.com/post.jpg",
        source = sourceConfig(),
        vodId = "vod-1",
        episodes = listOf("https://cdn.example.com/1.m3u8"),
        episodeIndex = 0,
        positionMs = 30_000,
        durationMs = 100_000,
        updatedAt = 1_000L,
    )

    private fun watchlistEntry(): WatchlistEntry = WatchlistEntry(
        id = "source-id|vod-1",
        title = "片单剧集",
        cover = "https://img.example.com/post.jpg",
        year = "2026",
        sourceId = "source-id",
        vodId = "vod-1",
        status = WatchlistStatus.WATCHING,
        addedAt = 1_000L,
        updatedAt = 2_000L,
    )
}
