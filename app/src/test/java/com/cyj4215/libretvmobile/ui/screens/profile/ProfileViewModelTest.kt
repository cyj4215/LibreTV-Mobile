package com.cyj4215.libretvmobile.ui.screens.profile

import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.local.HistoryActions
import com.cyj4215.libretvmobile.data.local.HistoryEntry
import com.cyj4215.libretvmobile.data.local.WatchlistActions
import com.cyj4215.libretvmobile.data.local.WatchlistEntry
import com.cyj4215.libretvmobile.data.local.WatchlistStatus
import com.cyj4215.libretvmobile.data.local.watchlistCanonicalId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {
    @Test
    fun historyWithProgress_appearsInContinueWatching() = profileTest {
        val watched = entry(positionMs = 10_000, durationMs = 100_000, updatedAt = 2)
        val viewModel = ProfileViewModel(
            historyStore = FakeHistoryActions(listOf(watched)),
            watchlistStore = FakeWatchlistActions(),
        )
        advanceUntilIdle()

        assertEquals(listOf(watched), viewModel.state.value.continueWatching)
    }

    @Test
    fun history_startsLoadingThenEmitsFromStore() = profileTest {
        val watched = entry(positionMs = 10_000, durationMs = 100_000, updatedAt = 2)
        val viewModel = ProfileViewModel(
            historyStore = FakeHistoryActions(listOf(watched)),
            watchlistStore = FakeWatchlistActions(),
        )
        assertTrue(viewModel.state.value.loading)

        advanceUntilIdle()

        assertFalse(viewModel.state.value.loading)
        assertEquals(listOf(watched), viewModel.state.value.history)
    }

    @Test
    fun finishedHistory_isExcludedFromContinueWatching() = profileTest {
        val finished = entry(positionMs = 99_000, durationMs = 100_000, updatedAt = 1)
        val viewModel = ProfileViewModel(
            historyStore = FakeHistoryActions(listOf(finished)),
            watchlistStore = FakeWatchlistActions(),
        )
        advanceUntilIdle()

        assertTrue(viewModel.state.value.continueWatching.isEmpty())
        assertEquals(listOf(finished), viewModel.state.value.history)
    }

    @Test
    fun removeHistory_removesEntry() = profileTest {
        val kept = entry(title = "保留", vodId = "vod-1")
        val removed = entry(title = "删除", vodId = "vod-2")
        val history = FakeHistoryActions(listOf(kept, removed))
        val viewModel = ProfileViewModel(
            historyStore = history,
            watchlistStore = FakeWatchlistActions(),
        )
        advanceUntilIdle()

        viewModel.removeHistory(removed)
        advanceUntilIdle()

        assertEquals(listOf(kept), viewModel.state.value.history)
    }

    @Test
    fun clearHistory_emptiesHistory() = profileTest {
        val viewModel = ProfileViewModel(
            historyStore = FakeHistoryActions(listOf(entry())),
            watchlistStore = FakeWatchlistActions(),
        )
        advanceUntilIdle()

        viewModel.clearHistory()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.history.isEmpty())
    }

    @Test
    fun watchlist_isExposedFromStore() = profileTest {
        val entry = watchlistEntry()
        val viewModel = ProfileViewModel(
            historyStore = FakeHistoryActions(emptyList()),
            watchlistStore = FakeWatchlistActions(listOf(entry)),
        )
        advanceUntilIdle()

        assertEquals(listOf(entry), viewModel.state.value.watchlist)
    }

    @Test
    fun setWatchlistStatus_updatesStoredEntry() = profileTest {
        val entry = watchlistEntry(status = WatchlistStatus.WANT_TO_WATCH)
        val watchlist = FakeWatchlistActions(listOf(entry))
        val viewModel = ProfileViewModel(
            historyStore = FakeHistoryActions(emptyList()),
            watchlistStore = watchlist,
        )
        advanceUntilIdle()

        viewModel.setWatchlistStatus(entry.id, WatchlistStatus.WATCHING)
        advanceUntilIdle()

        assertEquals(WatchlistStatus.WATCHING, viewModel.state.value.watchlist.single().status)
    }

    @Test
    fun removeWatchlist_removesEntry() = profileTest {
        val kept = watchlistEntry(title = "保留")
        val removed = watchlistEntry(title = "移除", vodId = "vod-2")
        val watchlist = FakeWatchlistActions(listOf(kept, removed))
        val viewModel = ProfileViewModel(
            historyStore = FakeHistoryActions(emptyList()),
            watchlistStore = watchlist,
        )
        advanceUntilIdle()

        viewModel.removeWatchlist(removed.id)
        advanceUntilIdle()

        assertEquals(listOf(kept), viewModel.state.value.watchlist)
    }

    private fun profileTest(block: suspend TestScope.() -> Unit) = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            block()
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun entry(
        title: String = "测试历史",
        vodId: String = "vod-1",
        positionMs: Long = 10_000,
        durationMs: Long = 100_000,
        updatedAt: Long = 1,
    ): HistoryEntry = HistoryEntry(
        title = title,
        cover = "",
        source = SourceConfig(
            id = "source",
            name = "测试源",
            url = "https://source.example.com/api.php/provide/vod",
        ),
        vodId = vodId,
        episodes = listOf("https://cdn.example.com/1.m3u8"),
        episodeIndex = 0,
        positionMs = positionMs,
        durationMs = durationMs,
        updatedAt = updatedAt,
    )

    private fun watchlistEntry(
        title: String = "片单剧集",
        vodId: String = "vod-1",
        status: WatchlistStatus = WatchlistStatus.WANT_TO_WATCH,
    ): WatchlistEntry = WatchlistEntry(
        id = watchlistCanonicalId(title),
        title = title,
        cover = "",
        year = "2026",
        sourceId = "source",
        vodId = vodId,
        status = status,
        addedAt = 1,
        updatedAt = 1,
    )

    private class FakeHistoryActions(initial: List<HistoryEntry>) : HistoryActions {
        private val state = MutableStateFlow(initial)
        override val history: Flow<List<HistoryEntry>> = state

        override suspend fun clearHistory() {
            state.value = emptyList()
        }

        override suspend fun remove(entry: HistoryEntry) {
            state.value = state.value.filterNot {
                it.source.id == entry.source.id && it.vodId == entry.vodId
            }
        }

        override suspend fun replace(entries: List<HistoryEntry>) {
            state.value = entries
        }

        override suspend fun progress(): Map<String, Long> = emptyMap()

        override suspend fun replaceProgress(values: Map<String, Long>) = Unit
    }

    private class FakeWatchlistActions(
        initial: List<WatchlistEntry> = emptyList(),
    ) : WatchlistActions {
        private val state = MutableStateFlow(initial)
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
