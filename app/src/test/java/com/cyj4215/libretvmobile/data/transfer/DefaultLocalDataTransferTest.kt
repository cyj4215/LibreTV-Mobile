package com.cyj4215.libretvmobile.data.transfer

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.cyj4215.libretvmobile.data.api.LiveSourceConfig
import com.cyj4215.libretvmobile.data.api.RecommendPreference
import com.cyj4215.libretvmobile.data.api.RecommendSource
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.data.direct.DirectSubscription
import com.cyj4215.libretvmobile.data.local.AppPreferences
import com.cyj4215.libretvmobile.data.local.HistoryActions
import com.cyj4215.libretvmobile.data.local.HistoryEntry
import com.cyj4215.libretvmobile.data.local.PlaybackSettings
import com.cyj4215.libretvmobile.data.local.ThemeMode
import com.cyj4215.libretvmobile.data.local.WatchlistActions
import com.cyj4215.libretvmobile.data.local.WatchlistEntry
import com.cyj4215.libretvmobile.data.local.WatchlistStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class DefaultLocalDataTransferTest {
    @Test
    fun export_readsStoresAndPreferences() = runTest {
        val preferences = preferences()
        preferences.setSources(listOf(source()))
        preferences.setLiveSources(listOf(liveSource()))
        preferences.updateSettings(PlaybackSettings(autoplayNext = false))
        preferences.setThemeMode(ThemeMode.INK)
        preferences.setShowLiveTab(true)
        preferences.setRecommendPreference(
            RecommendPreference(source = RecommendSource.HOT_LIST, hotListId = "douban_movie_weekly"),
        )
        val transfer = DefaultLocalDataTransfer(
            preferences = preferences,
            history = MemoryHistory(listOf(historyEntry())).apply {
                progressState.value = mapOf("progress:abc" to 30_000L)
            },
            watchlist = MemoryWatchlist(listOf(watchlistEntry())),
        )

        val snapshot = transfer.export()

        assertEquals(listOf(source()), snapshot.sources)
        assertEquals(listOf(liveSource()), snapshot.liveSources)
        assertEquals(1, snapshot.history.size)
        assertEquals(1, snapshot.watchlist.size)
        assertEquals(false, snapshot.settings.autoplayNext)
        assertEquals(ThemeMode.INK, snapshot.themeMode)
        assertTrue(snapshot.showLiveTab)
        assertEquals(
            RecommendPreference(source = RecommendSource.HOT_LIST, hotListId = "douban_movie_weekly"),
            snapshot.recommendPreference,
        )
        assertEquals(mapOf("progress:abc" to 30_000L), snapshot.progress)
    }

    @Test
    fun import_writesAllLocalData() = runTest {
        val preferences = preferences()
        val history = MemoryHistory(emptyList())
        val watchlist = MemoryWatchlist(emptyList())
        val transfer = DefaultLocalDataTransfer(preferences, history, watchlist)
        val snapshot = LocalDataSnapshot(
            sources = listOf(source()),
            liveSources = listOf(liveSource()),
            history = listOf(historyEntry()),
            watchlist = listOf(watchlistEntry()),
            settings = PlaybackSettings(autoplayNext = false, resumeThresholdMs = 9_000),
            themeMode = ThemeMode.INK,
            showLiveTab = true,
            progress = mapOf("progress:abc" to 30_000L),
            recommendPreference = RecommendPreference(
                source = RecommendSource.DOUBAN,
                doubanType = "tv",
                doubanTag = "国产剧",
            ),
            directSubscriptions = listOf(
                DirectSubscription("https://subs.example.com/list.json", "订阅 A", 42L),
            ),
        )

        transfer.import(snapshot)

        assertEquals(listOf(source()), preferences.sources.first())
        assertEquals(listOf(liveSource()), preferences.liveSources.first())
        assertEquals(
            listOf(DirectSubscription("https://subs.example.com/list.json", "订阅 A", 42L)),
            preferences.directSubscriptions.first(),
        )
        assertEquals(1, history.state.value.size)
        assertEquals(1, watchlist.state.value.size)
        assertEquals(9_000, preferences.settings.first().resumeThresholdMs)
        assertEquals(ThemeMode.INK, preferences.themeMode.first())
        assertTrue(preferences.showLiveTab.first())
        assertEquals(
            RecommendPreference(source = RecommendSource.DOUBAN, doubanType = "tv", doubanTag = "国产剧"),
            preferences.recommendPreference.first(),
        )
        assertEquals(mapOf("progress:abc" to 30_000L), history.progressState.value)
    }

    @Test
    fun importAndExport_includeDirectSubscriptions() = runTest {
        val preferences = preferences()
        val subscriptions = listOf(
            com.cyj4215.libretvmobile.data.direct.DirectSubscription(
                "https://subs.example.com/list.json",
                "订阅 A",
                42L,
            ),
        )
        val transfer = DefaultLocalDataTransfer(
            preferences = preferences,
            history = MemoryHistory(emptyList()),
            watchlist = MemoryWatchlist(emptyList()),
        )

        transfer.import(LocalDataSnapshot(directSubscriptions = subscriptions))

        assertEquals(subscriptions, preferences.directSubscriptions.first())
        assertEquals(subscriptions, transfer.export().directSubscriptions)
    }

    @Test
    fun importAndExport_roundTripsDirectLiveSourcesWithSubscriptionUrl() = runTest {
        val preferences = preferences()
        val transfer = DefaultLocalDataTransfer(
            preferences = preferences,
            history = MemoryHistory(emptyList()),
            watchlist = MemoryWatchlist(emptyList()),
        )
        val directLive = LiveSourceConfig(
            id = "direct-live",
            key = "direct-live",
            name = "直连直播",
            url = "https://live.example/direct.m3u",
            epg = "https://live.example/epg.xml",
            enabled = false,
            origins = setOf(SourceOrigin.DIRECT),
            sortOrder = 1,
            subscriptionUrl = "https://subs.example.com/list.json",
        )
        val sharedLive = LiveSourceConfig(
            id = "shared-live",
            name = "共享直播",
            url = "https://live.example/shared.m3u",
            origins = setOf(SourceOrigin.SERVER_DEFAULT, SourceOrigin.DIRECT),
            subscriptionUrl = "https://subs.example.com/list.json",
        )
        val sourceSnapshot = LocalDataSnapshot(
            liveSources = listOf(directLive, sharedLive),
            directSubscriptions = listOf(
                DirectSubscription("https://subs.example.com/list.json", "订阅 A", 42L),
            ),
        )

        // Export -> encode -> decode -> import.
        preferences.setLiveSources(listOf(directLive, sharedLive))
        preferences.setDirectSubscriptions(sourceSnapshot.directSubscriptions)
        val exported = LocalDataTransferCodec.encode(transfer.export())
        val imported = LocalDataTransferCodec.decode(exported).getOrThrow()
        transfer.import(imported)

        assertEquals(listOf(directLive, sharedLive), preferences.liveSources.first())
        assertEquals(listOf(directLive, sharedLive), transfer.export().liveSources)

        // Rollback to the previous live sources snapshot restores them exactly.
        val previous = listOf(liveSource())
        val rollback = LocalDataTransferCodec.decode(
            LocalDataTransferCodec.encode(LocalDataSnapshot(liveSources = previous)),
        ).getOrThrow()
        transfer.import(rollback)
        assertEquals(previous, preferences.liveSources.first())
    }

    @Test
    fun import_legacyExportWithoutSubscriptionUrl_importsLiveSourcesWithEmptyUrl() = runTest {
        val preferences = preferences()
        val transfer = DefaultLocalDataTransfer(
            preferences = preferences,
            history = MemoryHistory(emptyList()),
            watchlist = MemoryWatchlist(emptyList()),
        )
        // Old export: liveSources entries lack subscriptionUrl.
        val legacy = """{"version":1,"sources":[],"liveSources":[{"id":"old","key":"old","name":"旧直播","url":"https://live.example/old.m3u","enabled":true,"origins":["DIRECT"],"sortOrder":0}],"history":[],"watchlist":[],"settings":{},"themeMode":"PAPER"}"""

        val decoded = LocalDataTransferCodec.decode(legacy)
        assertTrue(decoded.isSuccess)
        transfer.import(decoded.getOrThrow())

        val live = preferences.liveSources.first().single()
        assertEquals("旧直播", live.name)
        assertEquals("https://live.example/old.m3u", live.url)
        assertEquals(setOf(SourceOrigin.DIRECT), live.origins)
        assertEquals("", live.subscriptionUrl)
    }

    @Test
    fun import_legacyBangumiExportWithoutUsablePreference_keepsLocalPreference() = runTest {
        val preferences = preferences()
        preferences.setRecommendPreference(
            RecommendPreference(source = RecommendSource.DOUBAN, doubanType = "tv", doubanTag = "国产剧"),
        )
        val transfer = DefaultLocalDataTransfer(
            preferences = preferences,
            history = MemoryHistory(emptyList()),
            watchlist = MemoryWatchlist(emptyList()),
        )
        val snapshot = newSnapshot().copy(recommendPreference = null)

        transfer.import(snapshot)

        assertEquals(
            RecommendPreference(source = RecommendSource.DOUBAN, doubanType = "tv", doubanTag = "国产剧"),
            preferences.recommendPreference.first(),
        )
    }

    @Test
    fun importFailure_restoresWrittenStoresAndLeavesLaterStoresUntouched() = runTest {
        val preferences = preferences()
        val oldSource = source()
        val oldLiveSource = liveSource()
        val oldHistory = historyEntry()
        val oldWatchlist = watchlistEntry()
        val oldSettings = PlaybackSettings(
            autoplayNext = true,
            resumeEnabled = true,
            resumeThresholdMs = 5_000,
        )
        preferences.setSources(listOf(oldSource))
        preferences.setLiveSources(listOf(oldLiveSource))
        preferences.setDirectSubscriptions(
            listOf(DirectSubscription("https://old.example.com/list.json", "旧订阅", 7L)),
        )
        preferences.updateSettings(oldSettings)
        preferences.setThemeMode(ThemeMode.PAPER)
        preferences.setShowLiveTab(false)
        preferences.setRecommendPreference(
            RecommendPreference(source = RecommendSource.HOT_LIST, hotListId = "douban_tv_chinese"),
        )
        val history = MemoryHistory(listOf(oldHistory)).apply {
            progressState.value = mapOf("progress:old" to 30_000L)
        }
        val watchlist = MemoryWatchlist(listOf(oldWatchlist), failReplaceOnCall = 1)
        val transfer = DefaultLocalDataTransfer(preferences, history, watchlist)
        val snapshot = newSnapshot()

        val failure = runCatching { transfer.import(snapshot) }.exceptionOrNull()

        assertTrue(failure is IllegalStateException)
        assertEquals("simulated watchlist replace failure", failure?.message)
        assertEquals(listOf(oldSource), preferences.sources.first())
        assertEquals(listOf(oldLiveSource), preferences.liveSources.first())
        assertEquals(
            listOf(DirectSubscription("https://old.example.com/list.json", "旧订阅", 7L)),
            preferences.directSubscriptions.first(),
        )
        assertEquals(listOf(oldHistory), history.state.value)
        assertEquals(mapOf("progress:old" to 30_000L), history.progressState.value)
        assertEquals(listOf(oldWatchlist), watchlist.state.value)
        assertEquals(oldSettings, preferences.settings.first())
        assertEquals(ThemeMode.PAPER, preferences.themeMode.first())
        assertFalse(preferences.showLiveTab.first())
        assertEquals(
            RecommendPreference(source = RecommendSource.HOT_LIST, hotListId = "douban_tv_chinese"),
            preferences.recommendPreference.first(),
        )
    }

    @Test
    fun importFailure_onPreferenceWrite_restoresPreferencesAndMemoryStores() = runTest {
        val store = FailingDataStore(preferenceDataStore())
        val preferences = AppPreferences(store)
        val oldSource = source()
        val oldLiveSource = liveSource()
        val oldHistory = historyEntry()
        val oldWatchlist = watchlistEntry()
        val oldSettings = PlaybackSettings(
            autoplayNext = true,
            resumeEnabled = true,
            resumeThresholdMs = 5_000,
        )
        preferences.setSources(listOf(oldSource))
        preferences.setLiveSources(listOf(oldLiveSource))
        preferences.setDirectSubscriptions(
            listOf(DirectSubscription("https://old.example.com/list.json", "旧订阅", 7L)),
        )
        preferences.updateSettings(oldSettings)
        preferences.setThemeMode(ThemeMode.PAPER)
        preferences.setShowLiveTab(false)
        preferences.setRecommendPreference(
            RecommendPreference(source = RecommendSource.HOT_LIST, hotListId = "douban_tv_chinese"),
        )
        val history = MemoryHistory(listOf(oldHistory)).apply {
            progressState.value = mapOf("progress:old" to 30_000L)
        }
        val watchlist = MemoryWatchlist(listOf(oldWatchlist))
        val transfer = DefaultLocalDataTransfer(preferences, history, watchlist)
        // Let sources/liveSources/directSubscriptions/settings/theme/recommendPreference succeed,
        // then fail on showLiveTab.
        store.remainingUpdatesBeforeFailure = 6

        val failure = runCatching { transfer.import(newSnapshot()) }.exceptionOrNull()

        assertTrue(failure is IllegalStateException)
        assertEquals("simulated preference write failure", failure?.message)
        assertEquals(listOf(oldSource), preferences.sources.first())
        assertEquals(listOf(oldLiveSource), preferences.liveSources.first())
        assertEquals(
            listOf(DirectSubscription("https://old.example.com/list.json", "旧订阅", 7L)),
            preferences.directSubscriptions.first(),
        )
        assertEquals(listOf(oldHistory), history.state.value)
        assertEquals(mapOf("progress:old" to 30_000L), history.progressState.value)
        assertEquals(listOf(oldWatchlist), watchlist.state.value)
        assertEquals(oldSettings, preferences.settings.first())
        assertEquals(ThemeMode.PAPER, preferences.themeMode.first())
        assertFalse(preferences.showLiveTab.first())
        assertEquals(
            RecommendPreference(source = RecommendSource.HOT_LIST, hotListId = "douban_tv_chinese"),
            preferences.recommendPreference.first(),
        )
    }

    @Test
    fun importFailure_rollbackIsBestEffortAndKeepsPrimaryError() = runTest {
        val preferences = preferences()
        val oldSource = source()
        val oldLiveSource = liveSource()
        val oldHistory = historyEntry()
        val oldWatchlist = watchlistEntry()
        preferences.setSources(listOf(oldSource))
        preferences.setLiveSources(listOf(oldLiveSource))
        // Import's history replace succeeds (call 1); the rollback replace fails (call 2).
        val history = MemoryHistory(listOf(oldHistory), failReplaceOnCall = 2).apply {
            progressState.value = mapOf("progress:old" to 30_000L)
        }
        val watchlist = MemoryWatchlist(listOf(oldWatchlist), failReplaceOnCall = 1)
        val transfer = DefaultLocalDataTransfer(preferences, history, watchlist)
        val newHistory = historyEntry().copy(title = "新历史", vodId = "vod-2")
        val snapshot = newSnapshot().copy(history = listOf(newHistory))

        val failure = runCatching { transfer.import(snapshot) }.exceptionOrNull()

        assertTrue(failure is IllegalStateException)
        assertEquals("simulated watchlist replace failure", failure?.message)
        assertEquals(1, failure?.suppressed?.size)
        assertEquals("simulated history replace failure", failure?.suppressed?.firstOrNull()?.message)
        // Earlier stores still restore; the history entry whose rollback failed stays imported.
        assertEquals(listOf(oldSource), preferences.sources.first())
        assertEquals(listOf(oldLiveSource), preferences.liveSources.first())
        assertEquals(emptyList<DirectSubscription>(), preferences.directSubscriptions.first())
        assertEquals(listOf(newHistory), history.state.value)
        assertEquals(mapOf("progress:old" to 30_000L), history.progressState.value)
        assertEquals(listOf(oldWatchlist), watchlist.state.value)
        assertEquals(PlaybackSettings(), preferences.settings.first())
        assertEquals(ThemeMode.PAPER, preferences.themeMode.first())
        assertFalse(preferences.showLiveTab.first())
    }

    private fun TestScope.preferences(): AppPreferences {
        return AppPreferences(preferenceDataStore())
    }

    private fun TestScope.preferenceDataStore(): DataStore<Preferences> {
        val dir = Files.createTempDirectory("transfer-preferences").toFile()
        return PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(dir, "preferences.preferences_pb") },
        )
    }

    private fun newSnapshot(): LocalDataSnapshot = LocalDataSnapshot(
        sources = listOf(
            source().copy(
                id = "new-source",
                name = "新源",
                url = "https://new.example.com/api.php/provide/vod",
            ),
        ),
        liveSources = listOf(liveSource().copy(id = "new-live", url = "https://new.example.com/list.m3u")),
        history = listOf(historyEntry().copy(title = "新历史", vodId = "vod-2")),
        watchlist = listOf(watchlistEntry().copy(id = "source|vod-2", title = "新片单", vodId = "vod-2")),
        settings = PlaybackSettings(autoplayNext = false, resumeThresholdMs = 9_000),
        themeMode = ThemeMode.INK,
        showLiveTab = true,
        progress = mapOf("progress:new" to 99_000L),
        recommendPreference = RecommendPreference(
            source = RecommendSource.DOUBAN,
            doubanType = "movie",
            doubanTag = "热门",
        ),
        directSubscriptions = listOf(
            DirectSubscription("https://new.example.com/list.json", "新订阅", 99L),
        ),
    )

    private fun source(): SourceConfig = SourceConfig(
        id = "source",
        name = "测试源",
        url = "https://source.example.com/api.php/provide/vod",
    )

    private fun liveSource(): LiveSourceConfig = LiveSourceConfig(
        id = "live-source",
        name = "直播源",
        url = "https://live.example/list.m3u",
    )

    private fun historyEntry(): HistoryEntry = HistoryEntry(
        title = "测试历史",
        cover = "",
        source = source(),
        vodId = "vod-1",
        episodes = listOf("https://cdn.example.com/1.m3u8"),
        episodeIndex = 0,
        positionMs = 10_000,
        durationMs = 100_000,
        updatedAt = 1,
    )

    private fun watchlistEntry(): WatchlistEntry = WatchlistEntry(
        id = "source|vod-1",
        title = "测试片单",
        cover = "",
        year = "2026",
        sourceId = "source",
        vodId = "vod-1",
        status = WatchlistStatus.WANT_TO_WATCH,
        addedAt = 1,
        updatedAt = 1,
    )

    private class MemoryHistory(
        initial: List<HistoryEntry>,
        private val failReplaceOnCall: Int? = null,
    ) : HistoryActions {
        val state = MutableStateFlow(initial)
        val progressState = MutableStateFlow<Map<String, Long>>(emptyMap())
        override val history: Flow<List<HistoryEntry>> = state
        private var replaceCalls = 0

        override suspend fun clearHistory() {
            state.value = emptyList()
        }

        override suspend fun remove(entry: HistoryEntry) {
            state.value = state.value.filterNot { it.vodId == entry.vodId }
        }

        override suspend fun replace(entries: List<HistoryEntry>) {
            replaceCalls++
            if (replaceCalls == failReplaceOnCall) error("simulated history replace failure")
            state.value = entries
        }

        override suspend fun progress(): Map<String, Long> = progressState.value

        override suspend fun replaceProgress(values: Map<String, Long>) {
            progressState.value = values
        }
    }

    private class MemoryWatchlist(
        initial: List<WatchlistEntry>,
        private val failReplaceOnCall: Int? = null,
    ) : WatchlistActions {
        val state = MutableStateFlow(initial)
        override val entries: Flow<List<WatchlistEntry>> = state
        private var replaceCalls = 0

        override suspend fun upsert(entry: WatchlistEntry) {
            state.value = listOf(entry) + state.value.filterNot { it.id == entry.id }
        }

        override suspend fun remove(id: String) {
            state.value = state.value.filterNot { it.id == id }
        }

        override suspend fun setStatus(id: String, status: WatchlistStatus) {
            state.value = state.value.map { if (it.id == id) it.copy(status = status) else it }
        }

        override suspend fun replace(entries: List<WatchlistEntry>) {
            replaceCalls++
            if (replaceCalls == failReplaceOnCall) error("simulated watchlist replace failure")
            state.value = entries
        }
    }

    private class FailingDataStore(
        private val delegate: DataStore<Preferences>,
    ) : DataStore<Preferences> {
        var remainingUpdatesBeforeFailure: Int? = null
        override val data: Flow<Preferences> = delegate.data

        override suspend fun updateData(
            transform: suspend (t: Preferences) -> Preferences,
        ): Preferences {
            val remaining = remainingUpdatesBeforeFailure
            if (remaining != null) {
                if (remaining <= 0) {
                    remainingUpdatesBeforeFailure = null
                    error("simulated preference write failure")
                }
                remainingUpdatesBeforeFailure = remaining - 1
            }
            return delegate.updateData(transform)
        }
    }
}
