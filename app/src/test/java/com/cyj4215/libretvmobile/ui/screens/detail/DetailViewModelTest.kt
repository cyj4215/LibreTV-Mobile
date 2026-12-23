package com.cyj4215.libretvmobile.ui.screens.detail

import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.SearchItem
import com.cyj4215.libretvmobile.data.api.SearchResult
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.data.api.UrlNormalizer
import com.cyj4215.libretvmobile.data.api.VideoDetail
import com.cyj4215.libretvmobile.data.api.VideoInfo
import com.cyj4215.libretvmobile.data.local.WatchlistActions
import com.cyj4215.libretvmobile.data.local.WatchlistEntry
import com.cyj4215.libretvmobile.data.local.WatchlistStatus
import com.cyj4215.libretvmobile.data.local.watchlistCanonicalId
import com.cyj4215.libretvmobile.data.repository.DetailRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DetailViewModelTest {
    @Test
    fun initialItem_loadsDetailAndExposesSourceAlternatives() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val initial = item("源 A", "a", "1")
            val alternative = item("源 B", "b", "2")
            val repository = FakeDetailRepository().apply {
                searchResult = ApiResult.Success(SearchResult(listOf(initial, alternative), 0))
                detailResults["a|1"] = ApiResult.Success(detail("剧集 1"))
                detailResults["b|2"] = ApiResult.Success(detail("剧集 2"))
            }
            val viewModel = DetailViewModel(initial, repository, FakeWatchlistStore())

            advanceUntilIdle()

            val state = viewModel.state.value as DetailUiState.Success
            assertEquals(initial, state.currentItem)
            assertEquals(listOf(alternative), state.alternatives)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun switchSource_reloadsDetailAndReplacesCurrentItem() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val initial = item("源 A", "a", "1")
            val alternative = item("源 B", "b", "2")
            val repository = FakeDetailRepository().apply {
                searchResult = ApiResult.Success(SearchResult(listOf(initial, alternative), 0))
                detailResults["a|1"] = ApiResult.Success(detail("剧集 1"))
                detailResults["b|2"] = ApiResult.Success(detail("剧集 2"))
            }
            val viewModel = DetailViewModel(initial, repository, FakeWatchlistStore())
            advanceUntilIdle()

            viewModel.switchSource(alternative)
            advanceUntilIdle()

            val state = viewModel.state.value as DetailUiState.Success
            assertEquals(alternative, state.currentItem)
            assertEquals("b|2", repository.lastDetailKey)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun detailEpisodes_empty_showsNoPlayableEpisodesError() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val initial = item("源 A", "a", "1")
            val repository = FakeDetailRepository().apply {
                searchResult = ApiResult.Success(SearchResult(listOf(initial), 0))
                detailResults["a|1"] = ApiResult.Success(detail())
            }
            val viewModel = DetailViewModel(initial, repository, FakeWatchlistStore())

            advanceUntilIdle()

            assertTrue(viewModel.state.value is DetailUiState.Error)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun buildPlaybackRequest_keepsSelectedEpisodeIndex() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val initial = item("源 A", "a", "1")
            val repository = FakeDetailRepository().apply {
                searchResult = ApiResult.Success(SearchResult(listOf(initial), 0))
                detailResults["a|1"] = ApiResult.Success(detail("剧集 1", "剧集 2"))
            }
            val viewModel = DetailViewModel(initial, repository, FakeWatchlistStore())
            advanceUntilIdle()

            val request = viewModel.buildPlaybackRequest(1)

            assertEquals(1, request.initialIndex)
            assertEquals(listOf("https://cdn.example.com/1.m3u8", "https://cdn.example.com/2.m3u8"), request.episodes)
            assertEquals(initial.name, request.title)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun initialDetail_showsBeforeAlternativesFinish() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val initial = item("源 A", "a", "1")
            val alternative = item("源 B", "b", "2")
            val pendingAlternatives = CompletableDeferred<ApiResult<SearchResult>>()
            val repository = FakeDetailRepository().apply {
                detailResults["a|1"] = ApiResult.Success(detail("剧集 1"))
                searchDeferred = pendingAlternatives
            }
            val viewModel = DetailViewModel(initial, repository, FakeWatchlistStore())

            advanceUntilIdle()

            val state = viewModel.state.value as DetailUiState.Success
            assertEquals(initial, state.currentItem)
            assertEquals(1, state.detail.episodes.size)
            assertTrue(state.alternativesLoading)

            pendingAlternatives.complete(
                ApiResult.Success(SearchResult(listOf(initial, alternative), 0)),
            )
            advanceUntilIdle()

            val completed = viewModel.state.value as DetailUiState.Success
            assertFalse(completed.alternativesLoading)
            assertEquals(listOf(alternative), completed.alternatives)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun switchSourceFailure_keepsCurrentDetail() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val initial = item("源 A", "a", "1")
            val alternative = item("源 B", "b", "2")
            val repository = FakeDetailRepository().apply {
                searchResult = ApiResult.Success(SearchResult(listOf(initial, alternative), 0))
                detailResults["a|1"] = ApiResult.Success(detail("剧集 1"))
                detailResults["b|2"] = ApiResult.NetworkFailure("该来源暂不可用")
            }
            val viewModel = DetailViewModel(initial, repository, FakeWatchlistStore())
            advanceUntilIdle()

            viewModel.switchSource(alternative)
            advanceUntilIdle()

            val state = viewModel.state.value as DetailUiState.Success
            assertEquals(initial, state.currentItem)
            assertEquals(detail("剧集 1"), state.detail)
            assertNotNull(state.sourceError)
            assertFalse(state.switchingSource)
            assertEquals(listOf(alternative), state.alternatives)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun switchSourceSuccess_replacesCurrentItem() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val initial = item("源 A", "a", "1")
            val alternative = item("源 B", "b", "2")
            val remaining = item("源 C", "c", "3")
            val repository = FakeDetailRepository().apply {
                searchResult = ApiResult.Success(SearchResult(listOf(initial, alternative, remaining), 0))
                detailResults["a|1"] = ApiResult.Success(detail("剧集 1"))
                detailResults["b|2"] = ApiResult.Success(detail("剧集 2"))
                detailResults["c|3"] = ApiResult.Success(detail("剧集 3"))
            }
            val viewModel = DetailViewModel(initial, repository, FakeWatchlistStore())
            advanceUntilIdle()

            viewModel.switchSource(alternative)
            advanceUntilIdle()

            val state = viewModel.state.value as DetailUiState.Success
            assertEquals(alternative, state.currentItem)
            assertEquals(detail("剧集 2"), state.detail)
            assertNull(state.sourceError)
            assertFalse(state.switchingSource)
            assertEquals(listOf(initial, remaining), state.alternatives)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun switchSourceSuccess_dedupesRetainedAlternatives() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val initial = item("源 A", "a", "1")
            val alternative = item("源 B", "b", "2")
            val repository = FakeDetailRepository().apply {
                searchResult = ApiResult.Success(SearchResult(listOf(initial, alternative), 0))
                detailResults["a|1"] = ApiResult.Success(detail("剧集 1"))
                detailResults["b|2"] = ApiResult.Success(detail("剧集 2"))
            }
            val viewModel = DetailViewModel(initial, repository, FakeWatchlistStore())
            advanceUntilIdle()

            viewModel.switchSource(alternative)
            advanceUntilIdle()

            val state = viewModel.state.value as DetailUiState.Success
            assertEquals(listOf(initial), state.alternatives)
            assertEquals(state.alternatives.size, state.alternatives.distinctBy { it.sourceKey to it.vodId }.size)
            assertTrue(state.alternatives.none { it.sourceKey == alternative.sourceKey })
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun alternativesLoading_keepsExistingAlternatives() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val initial = item("源 A", "a", "1")
            val alternative = item("源 B", "b", "2")
            val repository = FakeDetailRepository().apply {
                searchResult = ApiResult.Success(SearchResult(listOf(initial, alternative), 0))
                detailResults["a|1"] = ApiResult.Success(detail("剧集 1"))
            }
            val viewModel = DetailViewModel(initial, repository, FakeWatchlistStore())
            advanceUntilIdle()

            val pendingAlternatives = CompletableDeferred<ApiResult<SearchResult>>()
            repository.searchDeferred = pendingAlternatives
            viewModel.findAlternatives()
            advanceUntilIdle()

            val state = viewModel.state.value as DetailUiState.Success
            assertTrue(state.alternativesLoading)
            assertEquals(listOf(alternative), state.alternatives)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun alternativesFailure_keepsExistingAlternatives() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val initial = item("源 A", "a", "1")
            val alternative = item("源 B", "b", "2")
            val repository = FakeDetailRepository().apply {
                searchResult = ApiResult.Success(SearchResult(listOf(initial, alternative), 0))
                detailResults["a|1"] = ApiResult.Success(detail("剧集 1"))
            }
            val viewModel = DetailViewModel(initial, repository, FakeWatchlistStore())
            advanceUntilIdle()

            repository.searchResult = ApiResult.NetworkFailure("搜索失败")
            repository.searchDeferred = null
            viewModel.findAlternatives()
            advanceUntilIdle()

            val state = viewModel.state.value as DetailUiState.Success
            assertFalse(state.alternativesLoading)
            assertNotNull(state.alternativesError)
            assertEquals(listOf(alternative), state.alternatives)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun alternativesFailure_doesNotClearDetail() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val initial = item("源 A", "a", "1")
            val repository = FakeDetailRepository().apply {
                searchResult = ApiResult.NetworkFailure("搜索失败")
                detailResults["a|1"] = ApiResult.Success(detail("剧集 1"))
            }
            val viewModel = DetailViewModel(initial, repository, FakeWatchlistStore())

            advanceUntilIdle()

            val state = viewModel.state.value as DetailUiState.Success
            assertEquals(initial, state.currentItem)
            assertEquals(detail("剧集 1"), state.detail)
            assertFalse(state.alternativesLoading)
            assertNotNull(state.alternativesError)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun buildPlaybackRequest_carriesCurrentItemMetadata() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val initial = item("源 A", "a", "1")
            val repository = FakeDetailRepository().apply {
                searchResult = ApiResult.Success(SearchResult(listOf(initial), 0))
                detailResults["a|1"] = ApiResult.Success(detail("剧集 1"))
            }
            val viewModel = DetailViewModel(initial, repository, FakeWatchlistStore())
            advanceUntilIdle()

            val request = viewModel.buildPlaybackRequest(0)

            assertEquals(initial, request.currentItem)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun retryDuringSwitch_cancelsPendingSwitch() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val initial = item("源 A", "a", "1")
            val alternative = item("源 B", "b", "2")
            val repository = FakeDetailRepository().apply {
                searchResult = ApiResult.Success(SearchResult(listOf(initial, alternative), 0))
                detailResults["a|1"] = ApiResult.Success(detail("剧集 1"))
                detailResults["b|2"] = ApiResult.Success(detail("剧集 2"))
            }
            val viewModel = DetailViewModel(initial, repository, FakeWatchlistStore())
            advanceUntilIdle()

            repository.detailGate = CompletableDeferred()
            viewModel.switchSource(alternative)
            advanceUntilIdle()
            assertTrue((viewModel.state.value as DetailUiState.Success).switchingSource)

            viewModel.retry()
            repository.detailGate?.complete(Unit)
            repository.detailGate = null
            advanceUntilIdle()

            val state = viewModel.state.value as DetailUiState.Success
            assertEquals(initial, state.currentItem)
            assertEquals(detail("剧集 1"), state.detail)
            assertFalse(state.switchingSource)
            assertNull(state.sourceError)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun isCurrentSwitch_requiresSameItemAndInFlightFlag() {
        val initial = item("源 A", "a", "1")
        val other = item("源 B", "b", "2")
        val success = DetailUiState.Success(
            detail = detail("剧集 1"),
            currentItem = initial,
            alternatives = emptyList(),
        )

        assertTrue(success.copy(switchingSource = true).isCurrentSwitch(initial))
        assertFalse(success.isCurrentSwitch(initial))
        assertFalse(success.copy(switchingSource = true).isCurrentSwitch(other))
    }

    @Test
    fun secondSwitchWhileSwitching_isIgnored() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val initial = item("源 A", "a", "1")
            val alternative = item("源 B", "b", "2")
            val other = item("源 C", "c", "3")
            val repository = FakeDetailRepository().apply {
                searchResult = ApiResult.Success(SearchResult(listOf(initial, alternative, other), 0))
                detailResults["a|1"] = ApiResult.Success(detail("剧集 1"))
                detailResults["b|2"] = ApiResult.Success(detail("剧集 2"))
                detailResults["c|3"] = ApiResult.Success(detail("剧集 3"))
            }
            val viewModel = DetailViewModel(initial, repository, FakeWatchlistStore())
            advanceUntilIdle()

            repository.detailGate = CompletableDeferred()
            viewModel.switchSource(alternative)
            advanceUntilIdle()
            viewModel.switchSource(other)
            advanceUntilIdle()

            assertTrue((viewModel.state.value as DetailUiState.Success).switchingSource)
            assertFalse("c|3" in repository.detailKeys)

            repository.detailGate?.complete(Unit)
            repository.detailGate = null
            advanceUntilIdle()

            val state = viewModel.state.value as DetailUiState.Success
            assertEquals(alternative, state.currentItem)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun addToWatchlist_usesCurrentDetailAndSource() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val initial = item("源 A", "a", "1")
            val repository = FakeDetailRepository().apply {
                searchResult = ApiResult.Success(SearchResult(listOf(initial), 0))
                detailResults["a|1"] = ApiResult.Success(detail("剧集 1"))
            }
            val watchlist = FakeWatchlistStore()
            val viewModel = DetailViewModel(initial, repository, watchlist)
            advanceUntilIdle()

            viewModel.addToWatchlist(WatchlistStatus.WATCHING)
            advanceUntilIdle()

            val entry = watchlist.state.value.single()
            assertEquals(watchlistCanonicalId("测试剧集"), entry.id)
            assertEquals(UrlNormalizer.sourceId(initial.sourceUrl), entry.sourceId)
            assertEquals("测试剧集", entry.title)
            assertEquals("https://img.example.com/post.jpg", entry.cover)
            assertEquals("2026", entry.year)
            assertEquals("1", entry.vodId)
            assertEquals(WatchlistStatus.WATCHING, entry.status)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun addToWatchlist_withoutSuccess_doesNotCrash() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val initial = item("源 A", "a", "1")
            val repository = FakeDetailRepository().apply {
                searchResult = ApiResult.Success(SearchResult(listOf(initial), 0))
                detailResults["a|1"] = ApiResult.Success(detail("剧集 1"))
            }
            val watchlist = FakeWatchlistStore()
            val viewModel = DetailViewModel(initial, repository, watchlist)

            viewModel.addToWatchlist(WatchlistStatus.WANT_TO_WATCH)
            advanceUntilIdle()

            assertTrue(watchlist.state.value.isEmpty())
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun watchlistStatus_loadsForCurrentItem() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val initial = item("源 A", "a", "1")
            val repository = FakeDetailRepository().apply {
                searchResult = ApiResult.Success(SearchResult(listOf(initial), 0))
                detailResults["a|1"] = ApiResult.Success(detail("剧集 1"))
            }
            val watchlist = FakeWatchlistStore(listOf(watchlistEntry(initial, WatchlistStatus.WATCHING)))
            val viewModel = DetailViewModel(initial, repository, watchlist)

            advanceUntilIdle()

            val state = viewModel.state.value as DetailUiState.Success
            assertEquals(WatchlistStatus.WATCHING, state.watchlistStatus)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun watchlistStatus_loadsFromLegacySourceIdEntry() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val initial = item("源 A", "a", "1")
            val repository = FakeDetailRepository().apply {
                searchResult = ApiResult.Success(SearchResult(listOf(initial), 0))
                detailResults["a|1"] = ApiResult.Success(detail("剧集 1"))
            }
            val legacy = watchlistEntry(initial, WatchlistStatus.WATCHING, legacyId = true)
            val watchlist = FakeWatchlistStore(listOf(legacy))
            val viewModel = DetailViewModel(initial, repository, watchlist)

            advanceUntilIdle()

            val state = viewModel.state.value as DetailUiState.Success
            assertEquals(WatchlistStatus.WATCHING, state.watchlistStatus)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun addAndUpdateWatchlist_setsStatusAndMessage() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val initial = item("源 A", "a", "1")
            val repository = FakeDetailRepository().apply {
                searchResult = ApiResult.Success(SearchResult(listOf(initial), 0))
                detailResults["a|1"] = ApiResult.Success(detail("剧集 1"))
            }
            val watchlist = FakeWatchlistStore()
            val viewModel = DetailViewModel(initial, repository, watchlist)
            advanceUntilIdle()

            viewModel.addToWatchlist(WatchlistStatus.WANT_TO_WATCH)
            advanceUntilIdle()
            val added = viewModel.state.value as DetailUiState.Success
            assertEquals(WatchlistStatus.WANT_TO_WATCH, added.watchlistStatus)
            assertEquals("已加入片单：想看", added.watchlistMessage)
            assertEquals(1, watchlist.state.value.size)

            viewModel.addToWatchlist(WatchlistStatus.WATCHING)
            advanceUntilIdle()
            val updated = viewModel.state.value as DetailUiState.Success
            assertEquals(WatchlistStatus.WATCHING, updated.watchlistStatus)
            assertEquals("已更新片单：在看", updated.watchlistMessage)
            assertEquals(1, watchlist.state.value.size)
            assertEquals(watchlistCanonicalId("测试剧集"), watchlist.state.value.single().id)
            assertEquals(WatchlistStatus.WATCHING, watchlist.state.value.single().status)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun removeFromWatchlist_removesEntryAndClearsStatus() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val initial = item("源 A", "a", "1")
            val repository = FakeDetailRepository().apply {
                searchResult = ApiResult.Success(SearchResult(listOf(initial), 0))
                detailResults["a|1"] = ApiResult.Success(detail("剧集 1"))
            }
            val watchlist = FakeWatchlistStore(listOf(watchlistEntry(initial, WatchlistStatus.WATCHING)))
            val viewModel = DetailViewModel(initial, repository, watchlist)
            advanceUntilIdle()

            viewModel.removeFromWatchlist()
            advanceUntilIdle()

            assertTrue(watchlist.state.value.isEmpty())
            val state = viewModel.state.value as DetailUiState.Success
            assertNull(state.watchlistStatus)
            assertEquals("已移出片单", state.watchlistMessage)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun removeFromWatchlist_removesLegacyEntryByCanonicalTitle() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val initial = item("源 A", "a", "1")
            val repository = FakeDetailRepository().apply {
                searchResult = ApiResult.Success(SearchResult(listOf(initial), 0))
                detailResults["a|1"] = ApiResult.Success(detail("剧集 1"))
            }
            val legacy = watchlistEntry(initial, WatchlistStatus.WATCHING, legacyId = true)
            val watchlist = FakeWatchlistStore(listOf(legacy))
            val viewModel = DetailViewModel(initial, repository, watchlist)
            advanceUntilIdle()
            assertEquals(
                WatchlistStatus.WATCHING,
                (viewModel.state.value as DetailUiState.Success).watchlistStatus,
            )

            viewModel.removeFromWatchlist()
            advanceUntilIdle()

            assertTrue(watchlist.state.value.isEmpty())
            val state = viewModel.state.value as DetailUiState.Success
            assertNull(state.watchlistStatus)
            assertEquals("已移出片单", state.watchlistMessage)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun switchSource_keepsCanonicalWatchlistStatusAcrossSources() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val initial = item("源 A", "a", "1")
            val alternative = item("源 B", "b", "2")
            val repository = FakeDetailRepository().apply {
                searchResult = ApiResult.Success(SearchResult(listOf(initial, alternative), 0))
                detailResults["a|1"] = ApiResult.Success(detail("剧集 1"))
                detailResults["b|2"] = ApiResult.Success(detail("剧集 2"))
            }
            val watchlist = FakeWatchlistStore(
                listOf(watchlistEntry(initial, WatchlistStatus.WATCHING, legacyId = true)),
            )
            val viewModel = DetailViewModel(initial, repository, watchlist)
            advanceUntilIdle()
            assertEquals(
                WatchlistStatus.WATCHING,
                (viewModel.state.value as DetailUiState.Success).watchlistStatus,
            )

            viewModel.switchSource(alternative)
            advanceUntilIdle()

            val state = viewModel.state.value as DetailUiState.Success
            assertEquals(alternative, state.currentItem)
            assertEquals(WatchlistStatus.WATCHING, state.watchlistStatus)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun addFromSecondSource_updatesSingleCanonicalEntry() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val initial = item("源 A", "a", "1")
            val alternative = item("源 B", "b", "2")
            val repository = FakeDetailRepository().apply {
                searchResult = ApiResult.Success(SearchResult(listOf(initial, alternative), 0))
                detailResults["a|1"] = ApiResult.Success(detail("剧集 1"))
                detailResults["b|2"] = ApiResult.Success(detail("剧集 2"))
            }
            val watchlist = FakeWatchlistStore()
            val viewModel = DetailViewModel(initial, repository, watchlist)
            advanceUntilIdle()

            viewModel.addToWatchlist(WatchlistStatus.WATCHING)
            advanceUntilIdle()
            viewModel.switchSource(alternative)
            advanceUntilIdle()
            assertEquals(
                WatchlistStatus.WATCHING,
                (viewModel.state.value as DetailUiState.Success).watchlistStatus,
            )

            viewModel.addToWatchlist(WatchlistStatus.COMPLETED)
            advanceUntilIdle()

            val entry = watchlist.state.value.single()
            assertEquals(watchlistCanonicalId("测试剧集"), entry.id)
            assertEquals(UrlNormalizer.sourceId(alternative.sourceUrl), entry.sourceId)
            assertEquals("2", entry.vodId)
            assertEquals(WatchlistStatus.COMPLETED, entry.status)
            val state = viewModel.state.value as DetailUiState.Success
            assertEquals("已更新片单：看完", state.watchlistMessage)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun externalWatchlistChange_updatesCurrentStatus() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val initial = item("源 A", "a", "1")
            val repository = FakeDetailRepository().apply {
                searchResult = ApiResult.Success(SearchResult(listOf(initial), 0))
                detailResults["a|1"] = ApiResult.Success(detail("剧集 1"))
            }
            val watchlist = FakeWatchlistStore()
            val viewModel = DetailViewModel(initial, repository, watchlist)
            advanceUntilIdle()
            assertNull((viewModel.state.value as DetailUiState.Success).watchlistStatus)

            val entry = watchlistEntry(initial, WatchlistStatus.WATCHING)
            watchlist.upsert(entry)
            advanceUntilIdle()
            assertEquals(
                WatchlistStatus.WATCHING,
                (viewModel.state.value as DetailUiState.Success).watchlistStatus,
            )

            watchlist.remove(entry.id)
            advanceUntilIdle()
            assertNull((viewModel.state.value as DetailUiState.Success).watchlistStatus)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun initialHttpFailure_non401_showsErrorAndLoadsAlternatives() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val initial = item("源 A", "a", "1")
            val alternative = item("源 B", "b", "2")
            val pending = CompletableDeferred<ApiResult<SearchResult>>()
            val repository = FakeDetailRepository().apply {
                detailResults["a|1"] = ApiResult.HttpFailure(404, "来源不可用")
                searchDeferred = pending
            }
            val viewModel = DetailViewModel(initial, repository, FakeWatchlistStore())

            advanceUntilIdle()

            val error = viewModel.state.value as DetailUiState.Error
            assertEquals("来源不可用", error.message)
            assertTrue(error.alternativesLoading)
            assertTrue(error.alternatives.isEmpty())

            pending.complete(ApiResult.Success(SearchResult(listOf(initial, alternative), 0)))
            advanceUntilIdle()

            val loaded = viewModel.state.value as DetailUiState.Error
            assertFalse(loaded.alternativesLoading)
            assertTrue(loaded.alternativesLoaded)
            assertNull(loaded.alternativesError)
            assertEquals(listOf(alternative), loaded.alternatives)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun initialNetworkFailure_doesNotSearchAlternatives() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val initial = item("源 A", "a", "1")
            val alternative = item("源 B", "b", "2")
            val repository = FakeDetailRepository().apply {
                detailResults["a|1"] = ApiResult.NetworkFailure("网络不可用")
                searchResult = ApiResult.Success(SearchResult(listOf(initial, alternative), 0))
            }
            val viewModel = DetailViewModel(initial, repository, FakeWatchlistStore())

            advanceUntilIdle()

            val error = viewModel.state.value as DetailUiState.Error
            assertEquals("网络不可用", error.message)
            assertFalse(error.alternativesLoading)
            assertFalse(error.alternativesLoaded)
            assertTrue(error.alternatives.isEmpty())
            assertTrue(repository.searchCalls.isEmpty())
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun initialUnauthorized_doesNotSearchAlternatives() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val initial = item("源 A", "a", "1")
            val alternative = item("源 B", "b", "2")
            val repository = FakeDetailRepository().apply {
                detailResults["a|1"] = ApiResult.HttpFailure(401, "登录已过期")
                searchResult = ApiResult.Success(SearchResult(listOf(initial, alternative), 0))
            }
            val viewModel = DetailViewModel(initial, repository, FakeWatchlistStore())

            advanceUntilIdle()

            val error = viewModel.state.value as DetailUiState.Error
            assertEquals("登录已过期", error.message)
            assertFalse(error.alternativesLoading)
            assertTrue(error.alternatives.isEmpty())
            assertTrue(repository.searchCalls.isEmpty())
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun initialParseFailure_loadsAlternatives() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val initial = item("源 A", "a", "1")
            val alternative = item("源 B", "b", "2")
            val repository = FakeDetailRepository().apply {
                detailResults["a|1"] = ApiResult.ParseFailure("解析失败")
                searchResult = ApiResult.Success(SearchResult(listOf(initial, alternative), 0))
            }
            val viewModel = DetailViewModel(initial, repository, FakeWatchlistStore())

            advanceUntilIdle()

            val error = viewModel.state.value as DetailUiState.Error
            assertEquals("解析失败", error.message)
            assertFalse(error.alternativesLoading)
            assertEquals(listOf(alternative), error.alternatives)
            assertEquals(listOf("测试剧集"), repository.searchCalls)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun emptyEpisodes_loadsAlternatives() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val initial = item("源 A", "a", "1")
            val alternative = item("源 B", "b", "2")
            val repository = FakeDetailRepository().apply {
                detailResults["a|1"] = ApiResult.Success(detail())
                searchResult = ApiResult.Success(SearchResult(listOf(initial, alternative), 0))
            }
            val viewModel = DetailViewModel(initial, repository, FakeWatchlistStore())

            advanceUntilIdle()

            val error = viewModel.state.value as DetailUiState.Error
            assertEquals("该资源没有可播放剧集", error.message)
            assertEquals(listOf(alternative), error.alternatives)
            assertEquals(listOf("测试剧集"), repository.searchCalls)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun findAlternativesInError_retriesAfterFailure() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val initial = item("源 A", "a", "1")
            val alternative = item("源 B", "b", "2")
            val repository = FakeDetailRepository().apply {
                detailResults["a|1"] = ApiResult.HttpFailure(500, "来源暂不可用")
                searchResult = ApiResult.NetworkFailure("搜索失败")
            }
            val viewModel = DetailViewModel(initial, repository, FakeWatchlistStore())
            advanceUntilIdle()

            val failed = viewModel.state.value as DetailUiState.Error
            assertFalse(failed.alternativesLoading)
            assertEquals("搜索失败", failed.alternativesError)
            assertTrue(failed.alternatives.isEmpty())

            repository.searchResult = ApiResult.Success(SearchResult(listOf(initial, alternative), 0))
            viewModel.findAlternatives()
            advanceUntilIdle()

            val retried = viewModel.state.value as DetailUiState.Error
            assertNull(retried.alternativesError)
            assertTrue(retried.alternativesLoaded)
            assertEquals(listOf(alternative), retried.alternatives)
            assertEquals(2, repository.searchCalls.size)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun switchSourceFromError_loadsChosenAlternative() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val initial = item("源 A", "a", "1")
            val alternative = item("源 B", "b", "2")
            val repository = FakeDetailRepository().apply {
                detailResults["a|1"] = ApiResult.HttpFailure(404, "来源不可用")
                detailResults["b|2"] = ApiResult.Success(detail("剧集 A", "剧集 B"))
                searchResult = ApiResult.Success(SearchResult(listOf(initial, alternative), 0))
            }
            val viewModel = DetailViewModel(initial, repository, FakeWatchlistStore())
            advanceUntilIdle()

            val error = viewModel.state.value as DetailUiState.Error
            assertEquals(listOf(alternative), error.alternatives)

            viewModel.switchSource(alternative)
            advanceUntilIdle()

            val success = viewModel.state.value as DetailUiState.Success
            assertEquals(alternative, success.currentItem)
            assertEquals("b|2", repository.lastDetailKey)
            assertEquals(2, success.detail.episodes.size)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun errorState_retryReloadsInitialSource() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val initial = item("源 A", "a", "1")
            val repository = FakeDetailRepository().apply {
                detailResults["a|1"] = ApiResult.HttpFailure(500, "来源暂不可用")
                searchResult = ApiResult.Success(SearchResult(emptyList(), 0))
            }
            val viewModel = DetailViewModel(initial, repository, FakeWatchlistStore())
            advanceUntilIdle()
            assertTrue(viewModel.state.value is DetailUiState.Error)

            repository.detailResults["a|1"] = ApiResult.Success(detail("剧集 1"))
            viewModel.retry()
            advanceUntilIdle()

            val success = viewModel.state.value as DetailUiState.Success
            assertEquals(initial, success.currentItem)
            assertEquals(1, success.detail.episodes.size)
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun watchlistEntry(
        item: SearchItem,
        status: WatchlistStatus,
        legacyId: Boolean = false,
    ): WatchlistEntry =
        WatchlistEntry(
            id = if (legacyId) {
                UrlNormalizer.sourceId(item.sourceUrl) + "|" + item.vodId
            } else {
                watchlistCanonicalId("测试剧集")
            },
            title = "测试剧集",
            cover = "https://img.example.com/post.jpg",
            year = "2026",
            sourceId = UrlNormalizer.sourceId(item.sourceUrl),
            vodId = item.vodId,
            status = status,
            addedAt = 1,
            updatedAt = 1,
        )

    private fun item(sourceName: String, sourceKey: String, vodId: String): SearchItem = SearchItem(
        sourceKey = sourceKey,
        sourceName = sourceName,
        sourceUrl = "https://$sourceKey.example.com/api.php/provide/vod",
        vodId = vodId,
        name = "测试剧集",
        pic = "https://img.example.com/post.jpg",
        typeName = "剧情",
        year = "2026",
        area = "中国大陆",
        remarks = "更新中",
    )

    private fun detail(vararg titles: String): VideoDetail = VideoDetail(
        episodes = titles.mapIndexed { index, _ ->
            "https://cdn.example.com/${index + 1}.m3u8"
        },
        info = VideoInfo(
            title = "测试剧集",
            cover = "https://img.example.com/post.jpg",
            description = "简介",
            remarks = "更新中",
            year = "2026",
            area = "中国大陆",
            actor = "演员",
        ),
    )

    private class FakeWatchlistStore(
        initial: List<WatchlistEntry> = emptyList(),
    ) : WatchlistActions {
        val state = MutableStateFlow(initial)
        override val entries: Flow<List<WatchlistEntry>> = state

        override suspend fun upsert(entry: WatchlistEntry) {
            val current = state.value
            val canonical = watchlistCanonicalId(entry.title)
            val group = current.filter { watchlistCanonicalId(it.title) == canonical }
            val earliestAdded = (group.map { it.addedAt } + entry.addedAt).minOrNull()
                ?: entry.addedAt
            val incoming = entry.copy(id = canonical, addedAt = earliestAdded)
            state.value = (listOf(incoming) + current.filterNot {
                watchlistCanonicalId(it.title) == canonical
            }).sortedByDescending { it.updatedAt }
        }

        override suspend fun remove(id: String) {
            val canonical = resolveCanonical(state.value, id) ?: return
            state.value = state.value.filterNot { watchlistCanonicalId(it.title) == canonical }
        }

        override suspend fun setStatus(id: String, status: WatchlistStatus) {
            val current = state.value
            val canonical = resolveCanonical(current, id) ?: return
            val group = current.filter { watchlistCanonicalId(it.title) == canonical }
            val latest = group.maxByOrNull(WatchlistEntry::updatedAt) ?: return
            val updated = latest.copy(
                id = canonical,
                status = status,
                addedAt = group.minOf(WatchlistEntry::addedAt),
            )
            state.value = (current.filterNot { watchlistCanonicalId(it.title) == canonical } + updated)
                .sortedByDescending { it.updatedAt }
        }

        override suspend fun replace(entries: List<WatchlistEntry>) {
            state.value = entries.map { it.copy(id = watchlistCanonicalId(it.title)) }
        }

        private fun resolveCanonical(entries: List<WatchlistEntry>, id: String): String? {
            entries.firstOrNull { it.id == id }?.let { return watchlistCanonicalId(it.title) }
            if (id.startsWith("title:")) return id
            return null
        }
    }

    private class FakeDetailRepository : DetailRepository {
        val detailResults = mutableMapOf<String, ApiResult<VideoDetail>>()
        val detailKeys = mutableListOf<String>()
        val searchCalls = mutableListOf<String>()
        var searchResult: ApiResult<SearchResult> = ApiResult.Success(SearchResult(emptyList(), 0))
        var searchDeferred: CompletableDeferred<ApiResult<SearchResult>>? = null
        var detailGate: CompletableDeferred<Unit>? = null
        var lastDetailKey: String? = null

        override suspend fun hasEnabledSources(): Boolean = true

        override suspend fun enabledSources(): List<SourceConfig> = emptyList()

        override suspend fun detail(item: SearchItem): ApiResult<VideoDetail> {
            val key = "${item.sourceKey}|${item.vodId}"
            lastDetailKey = key
            detailKeys += key
            detailGate?.await()
            return detailResults[lastDetailKey] ?: ApiResult.NetworkFailure("missing fixture")
        }

        override suspend fun search(
            keyword: String,
            sources: List<SourceConfig>?,
        ): ApiResult<SearchResult> {
            searchCalls += keyword
            return searchDeferred?.await() ?: searchResult
        }

        override fun resolveSource(item: SearchItem): SourceConfig = SourceConfig(
            id = UrlNormalizer.sourceId(item.sourceUrl),
            key = item.sourceKey,
            name = item.sourceName,
            url = item.sourceUrl,
            origins = setOf(SourceOrigin.SERVER_DEFAULT),
        )
    }
}
