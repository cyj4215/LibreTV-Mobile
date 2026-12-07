package com.cyj4215.libretvmobile.ui.screens.home

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.DiscoverCatalog
import com.cyj4215.libretvmobile.data.api.ImageMode
import com.cyj4215.libretvmobile.data.api.RecommendItem
import com.cyj4215.libretvmobile.data.api.RecommendPreference
import com.cyj4215.libretvmobile.data.api.RecommendSource
import com.cyj4215.libretvmobile.data.local.AppPreferences
import com.cyj4215.libretvmobile.data.local.HistoryActions
import com.cyj4215.libretvmobile.data.local.HistoryEntry
import com.cyj4215.libretvmobile.data.local.ServerDiscoveryDefaults
import com.cyj4215.libretvmobile.data.local.WatchlistActions
import com.cyj4215.libretvmobile.data.local.WatchlistEntry
import com.cyj4215.libretvmobile.data.local.WatchlistStatus
import com.cyj4215.libretvmobile.data.repository.DiscoverRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    @Test
    fun home_loadsRecommendationsAndRecentHistory() = homeTest {
        val preferences = preferences()
        preferences.setServerUrl("https://tv.example.com")
        preferences.setServerDiscoveryDefaults(ServerDiscoveryDefaults(imageMode = ImageMode.PROXY))
        val history = history(entry())
        val repo = FakeDiscoverRepository().apply {
            pageResults[0] = ApiResult.Success(listOf(item("繁花")))
        }

        val viewModel = HomeViewModel(repo, history, preferences, FakeWatchlistActions())
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals("繁花", state.items.single().title)
        assertEquals(1, state.recentHistory.size)
        assertEquals(ImageMode.PROXY, state.imageMode)
        assertEquals("https://tv.example.com", state.serverBaseUrl)
        assertTrue(state.hasMore)
        assertFalse(state.endReached)
    }

    @Test
    fun home_recommendationFailure_keepsHistoryAndSearchState() = homeTest {
        val preferences = preferences()
        preferences.setServerUrl("https://tv.example.com")
        val history = history(entry())
        val repo = FakeDiscoverRepository().apply {
            pageResults[0] = ApiResult.NetworkFailure("网络失败")
        }

        val viewModel = HomeViewModel(repo, history, preferences, FakeWatchlistActions())
        advanceUntilIdle()

        val state = viewModel.state.value
        assertNotNull(state.error)
        assertEquals(1, state.recentHistory.size)
        assertEquals("https://tv.example.com", state.serverBaseUrl)
        assertFalse(state.hasMore)
    }

    @Test
    fun selectPreference_reloadsFeed() = homeTest {
        val repo = FakeDiscoverRepository()
        val preferences = preferences()
        preferences.setServerUrl("https://tv.example.com")
        val viewModel = HomeViewModel(repo, history(), preferences, FakeWatchlistActions())
        advanceUntilIdle()

        viewModel.selectPreference(
            RecommendPreference(
                source = RecommendSource.DOUBAN,
                doubanType = "tv",
                doubanTag = "国产剧",
            ),
        )
        advanceUntilIdle()

        assertEquals(listOf(0, 0), repo.requestedPageStarts)
        assertEquals("tv", repo.lastPreference?.doubanType)
        assertEquals("国产剧", repo.lastPreference?.doubanTag)
    }

    @Test
    fun nestedSelectionsUpdatePreferenceAndReload() = homeTest {
        val repo = FakeDiscoverRepository()
        val preferences = preferences()
        preferences.setServerUrl("https://tv.example.com")
        val viewModel = HomeViewModel(repo, history(), preferences, FakeWatchlistActions())
        advanceUntilIdle()

        viewModel.setDoubanType("tv")
        advanceUntilIdle()
        viewModel.setDoubanTag("国产剧")
        advanceUntilIdle()
        viewModel.setBangumiWeekday(3)
        advanceUntilIdle()
        viewModel.setHotListId("baidu_teleplay")
        advanceUntilIdle()

        assertEquals("tv", repo.lastPreference?.doubanType)
        assertEquals("国产剧", repo.lastPreference?.doubanTag)
        assertEquals(3, repo.lastPreference?.bangumiWeekday)
        assertEquals("douban_movie_weekly", repo.lastPreference?.hotListId)
    }

    @Test
    fun firstPage_reportsHasMoreForNonEmptyDoubanPage() = homeTest {
        val repo = FakeDiscoverRepository().apply {
            pageResults[0] = ApiResult.Success(listOf(item("A")))
        }
        val viewModel = HomeViewModel(repo, history(), preferences().apply {
            setServerUrl("https://tv.example.com")
        }, FakeWatchlistActions())
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.hasMore)
        assertFalse(state.endReached)
        assertEquals(listOf(0), repo.requestedPageStarts)
    }

    @Test
    fun firstPage_deduplicatesRepeatedItems() = homeTest {
        val repo = FakeDiscoverRepository().apply {
            pageResults[0] = ApiResult.Success(listOf(item("A"), item("A")))
        }
        val viewModel = HomeViewModel(repo, history(), preferences().apply {
            setServerUrl("https://tv.example.com")
        }, FakeWatchlistActions())
        advanceUntilIdle()

        assertEquals(listOf("A"), viewModel.state.value.items.map { it.title })
    }

    @Test
    fun loadMore_appendsUniqueItemsAndRequestsNextFifty() = homeTest {
        val repo = FakeDiscoverRepository().apply {
            pageResults[0] = ApiResult.Success(listOf(item("A"), item("B")))
            pageResults[DiscoverCatalog.DOUBAN_PAGE_SIZE] = ApiResult.Success(listOf(item("B"), item("C")))
        }
        val viewModel = HomeViewModel(repo, history(), preferences().apply {
            setServerUrl("https://tv.example.com")
        }, FakeWatchlistActions())
        advanceUntilIdle()

        viewModel.loadMore()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(listOf(0, 50), repo.requestedPageStarts)
        assertEquals(listOf("A", "B", "C"), state.items.map { it.title })
        assertTrue(state.hasMore)
    }

    @Test
    fun shortPage_advancesByConfiguredPageSize() = homeTest {
        val repo = FakeDiscoverRepository().apply {
            pageResults[0] = ApiResult.Success(listOf(item("A")))
            pageResults[50] = ApiResult.Success(listOf(item("B")))
            pageResults[100] = ApiResult.Success(emptyList())
        }
        val viewModel = HomeViewModel(repo, history(), preferences().apply {
            setServerUrl("https://tv.example.com")
        }, FakeWatchlistActions())
        advanceUntilIdle()

        viewModel.loadMore()
        advanceUntilIdle()
        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(listOf(0, 50, 100), repo.requestedPageStarts)
        assertEquals(listOf("A", "B"), viewModel.state.value.items.map { it.title })
    }

    @Test
    fun emptyPage_finishesPagination() = homeTest {
        val repo = FakeDiscoverRepository().apply {
            pageResults[0] = ApiResult.Success(listOf(item("A")))
            pageResults[50] = ApiResult.Success(emptyList())
        }
        val viewModel = HomeViewModel(repo, history(), preferences().apply {
            setServerUrl("https://tv.example.com")
        }, FakeWatchlistActions())
        advanceUntilIdle()

        viewModel.loadMore()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(listOf("A"), state.items.map { it.title })
        assertFalse(state.hasMore)
        assertTrue(state.endReached)
    }

    @Test
    fun repeatedPage_finishesPagination() = homeTest {
        val repo = FakeDiscoverRepository().apply {
            pageResults[0] = ApiResult.Success(listOf(item("A")))
            pageResults[50] = ApiResult.Success(listOf(item("A")))
        }
        val viewModel = HomeViewModel(repo, history(), preferences().apply {
            setServerUrl("https://tv.example.com")
        }, FakeWatchlistActions())
        advanceUntilIdle()

        viewModel.loadMore()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(listOf("A"), state.items.map { it.title })
        assertFalse(state.hasMore)
        assertTrue(state.endReached)
    }

    @Test
    fun loadMoreFailure_keepsItemsAndRetriesSameOffset() = homeTest {
        val repo = FakeDiscoverRepository().apply {
            pageResults[0] = ApiResult.Success(listOf(item("A")))
            pageResults[50] = ApiResult.NetworkFailure("网络失败")
        }
        val viewModel = HomeViewModel(repo, history(), preferences().apply {
            setServerUrl("https://tv.example.com")
        }, FakeWatchlistActions())
        advanceUntilIdle()

        viewModel.loadMore()
        advanceUntilIdle()

        var state = viewModel.state.value
        assertEquals(listOf("A"), state.items.map { it.title })
        assertEquals("网络失败", state.loadMoreError)
        assertTrue(state.hasMore)

        repo.pageResults[50] = ApiResult.Success(listOf(item("B")))
        viewModel.retryLoadMore()
        advanceUntilIdle()

        state = viewModel.state.value
        assertEquals(listOf(0, 50, 50), repo.requestedPageStarts)
        assertEquals(listOf("A", "B"), state.items.map { it.title })
        assertEquals(null, state.loadMoreError)
    }

    @Test
    fun switchFilter_resetsPagination() = homeTest {
        val repo = FakeDiscoverRepository().apply {
            pageResults[0] = ApiResult.Success(listOf(item("A")))
        }
        val viewModel = HomeViewModel(repo, history(), preferences().apply {
            setServerUrl("https://tv.example.com")
        }, FakeWatchlistActions())
        advanceUntilIdle()

        viewModel.setDoubanType("tv")
        advanceUntilIdle()

        assertEquals(listOf(0, 0), repo.requestedPageStarts)
        assertEquals("tv", repo.lastPreference?.doubanType)
        assertEquals("热门", repo.lastPreference?.doubanTag)
    }

    @Test
    fun setDoubanType_resetsInvalidTagToHot() = homeTest {
        val repo = FakeDiscoverRepository(
            preference = RecommendPreference(
                source = RecommendSource.DOUBAN,
                doubanType = "movie",
                doubanTag = "欧美",
            ),
        )
        val viewModel = HomeViewModel(repo, history(), preferences().apply {
            setServerUrl("https://tv.example.com")
        }, FakeWatchlistActions())
        advanceUntilIdle()

        viewModel.setDoubanType("tv")
        advanceUntilIdle()

        assertEquals("热门", repo.lastPreference?.doubanTag)
    }

    @Test
    fun setHotListId_normalizesLegacyBaidu() = homeTest {
        val repo = FakeDiscoverRepository()
        val viewModel = HomeViewModel(repo, history(), preferences().apply {
            setServerUrl("https://tv.example.com")
        }, FakeWatchlistActions())
        advanceUntilIdle()

        viewModel.setHotListId("baidu_teleplay")
        advanceUntilIdle()

        assertEquals(RecommendSource.HOT_LIST, repo.lastPreference?.source)
        assertEquals("douban_movie_weekly", repo.lastPreference?.hotListId)
    }

    @Test
    fun staleLoadResult_isIgnoredAfterPreferenceSwitch() = homeTest {
        val oldRequest = CompletableDeferred<ApiResult<List<RecommendItem>>>()
        val repo = FakeDiscoverRepository().apply {
            loadHandler = { preference, pageStart ->
                if (preference.doubanType == "movie" && pageStart == 0) {
                    oldRequest.await()
                } else {
                    ApiResult.Success(listOf(item("新剧")))
                }
            }
        }
        val viewModel = HomeViewModel(repo, history(), preferences().apply {
            setServerUrl("https://tv.example.com")
        }, FakeWatchlistActions())
        runCurrent()

        viewModel.setDoubanType("tv")
        advanceUntilIdle()
        oldRequest.complete(ApiResult.Success(listOf(item("旧电影"))))
        advanceUntilIdle()

        assertEquals(listOf("新剧"), viewModel.state.value.items.map { it.title })
    }

    @Test
    fun historyWithProgress_appearsInContinueWatching() = homeTest {
        val preferences = preferences().apply { setServerUrl("https://tv.example.com") }
        val watched = entry().copy(positionMs = 30_000, durationMs = 100_000)
        val viewModel = HomeViewModel(
            FakeDiscoverRepository(),
            history(watched),
            preferences,
            FakeWatchlistActions(),
        )
        advanceUntilIdle()

        assertEquals(listOf(watched), viewModel.state.value.continueWatching)
    }

    @Test
    fun completedHistory_doesNotAppearInContinueWatching() = homeTest {
        val preferences = preferences().apply { setServerUrl("https://tv.example.com") }
        val finished = entry().copy(positionMs = 100_000, durationMs = 100_000)
        val viewModel = HomeViewModel(
            FakeDiscoverRepository(),
            history(finished),
            preferences,
            FakeWatchlistActions(),
        )
        advanceUntilIdle()

        assertTrue(viewModel.state.value.continueWatching.isEmpty())
    }

    @Test
    fun watchlistEntries_areExposedInHomeState() = homeTest {
        val preferences = preferences().apply { setServerUrl("https://tv.example.com") }
        val saved = watchlistEntry()
        val viewModel = HomeViewModel(
            FakeDiscoverRepository(),
            history(),
            preferences,
            FakeWatchlistActions(listOf(saved)),
        )
        advanceUntilIdle()

        assertEquals(listOf(saved), viewModel.state.value.watchlist)
    }

    private fun homeTest(block: suspend TestScope.() -> Unit) = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            block()
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun TestScope.preferences(): AppPreferences {
        val file = File.createTempFile("home-preferences", ".preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { file },
        )
        return AppPreferences(dataStore)
    }

    private fun history(vararg entries: HistoryEntry): HistoryActions =
        FakeHistoryActions(entries.toList())

    private fun entry(): HistoryEntry = HistoryEntry(
        title = "最近观看",
        cover = "",
        source = com.cyj4215.libretvmobile.data.api.SourceConfig(
            id = "source",
            name = "测试源",
            url = "https://source.example.com/api.php/provide/vod",
        ),
        vodId = "vod-1",
        episodes = listOf("https://cdn.example.com/1.m3u8"),
        episodeIndex = 0,
        positionMs = 10_000,
        durationMs = 100_000,
        updatedAt = 1,
    )

    private fun item(title: String): RecommendItem = RecommendItem(
        id = title,
        title = title,
        cover = "",
        rating = "8.7",
        isTv = false,
    )

    private fun watchlistEntry(): WatchlistEntry = WatchlistEntry(
        id = "source|vod-1",
        title = "片单剧集",
        cover = "",
        year = "2026",
        sourceId = "source",
        vodId = "vod-1",
        status = WatchlistStatus.WANT_TO_WATCH,
        addedAt = 1,
        updatedAt = 1,
    )

    private class FakeDiscoverRepository(
        var preference: RecommendPreference = RecommendPreference(RecommendSource.DOUBAN),
    ) : DiscoverRepository {
        val pageResults = mutableMapOf<Int, ApiResult<List<RecommendItem>>>()
        val requestedPageStarts = mutableListOf<Int>()
        var lastPreference: RecommendPreference? = null
        var loadHandler: (suspend (RecommendPreference, Int) -> ApiResult<List<RecommendItem>>)? = null

        override suspend fun currentPreference(): RecommendPreference = preference

        override suspend fun setPreference(preference: RecommendPreference) {
            this.preference = preference
        }

        override suspend fun load(
            preference: RecommendPreference,
            pageStart: Int,
        ): ApiResult<List<RecommendItem>> {
            requestedPageStarts += pageStart
            lastPreference = preference
            return loadHandler?.invoke(preference, pageStart)
                ?: pageResults[pageStart]
                ?: ApiResult.Success(emptyList())
        }
    }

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
