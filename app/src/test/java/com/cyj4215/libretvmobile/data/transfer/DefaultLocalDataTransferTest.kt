package com.cyj4215.libretvmobile.data.transfer

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.cyj4215.libretvmobile.data.api.LiveSourceConfig
import com.cyj4215.libretvmobile.data.api.SourceConfig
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
        )

        transfer.import(snapshot)

        assertEquals(listOf(source()), preferences.sources.first())
        assertEquals(listOf(liveSource()), preferences.liveSources.first())
        assertEquals(1, history.state.value.size)
        assertEquals(1, watchlist.state.value.size)
        assertEquals(9_000, preferences.settings.first().resumeThresholdMs)
        assertEquals(ThemeMode.INK, preferences.themeMode.first())
        assertTrue(preferences.showLiveTab.first())
        assertEquals(mapOf("progress:abc" to 30_000L), history.progressState.value)
    }

    private fun TestScope.preferences(): AppPreferences {
        val dir = Files.createTempDirectory("transfer-preferences").toFile()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(dir, "preferences.preferences_pb") },
        )
        return AppPreferences(dataStore)
    }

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

    private class MemoryHistory(initial: List<HistoryEntry>) : HistoryActions {
        val state = MutableStateFlow(initial)
        val progressState = MutableStateFlow<Map<String, Long>>(emptyMap())
        override val history: Flow<List<HistoryEntry>> = state

        override suspend fun clearHistory() {
            state.value = emptyList()
        }

        override suspend fun remove(entry: HistoryEntry) {
            state.value = state.value.filterNot { it.vodId == entry.vodId }
        }

        override suspend fun replace(entries: List<HistoryEntry>) {
            state.value = entries
        }

        override suspend fun progress(): Map<String, Long> = progressState.value

        override suspend fun replaceProgress(values: Map<String, Long>) {
            progressState.value = values
        }
    }

    private class MemoryWatchlist(initial: List<WatchlistEntry>) : WatchlistActions {
        val state = MutableStateFlow(initial)
        override val entries: Flow<List<WatchlistEntry>> = state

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
            state.value = entries
        }
    }
}
