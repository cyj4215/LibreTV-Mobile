package com.cyj4215.libretvmobile.ui.screens.anime

import com.cyj4215.libretvmobile.data.api.AnimeBrowsePage
import com.cyj4215.libretvmobile.data.api.ApiResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimeCatalogViewModelTest {
    private fun page(ids: List<String>, total: Int) = AnimeBrowsePage(
        items = ids.map { animeSummary(id = it, nameCn = "番剧$it", name = "作品$it") },
        total = total,
    )

    private fun ids(vararg range: Int) = range.map(Int::toString)

    @Test
    fun init_loadsAllGenresFirstPageSortedByHeat() = animeTest {
        val repo = FakeAnimeRepository(browseResult = ApiResult.Success(page(ids(1, 2), total = 30)))
        val viewModel = AnimeCatalogViewModel(repo)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(listOf("1", "2"), state.items.map { it.id })
        assertEquals(30, state.total)
        assertEquals("全部", state.selectedGenre)
        assertEquals("全部番剧 · 按热门", state.sectionTitle)
        assertEquals(AnimeGenresFilters, state.genres)
        assertFalse(state.loading)
        assertFalse(state.refreshing)
        assertNull(state.error)
        assertFalse(state.stale)
        assertFalse(state.endReached)
        assertEquals(listOf(FakeAnimeRepository.BrowseCall(null, 0, 20, false)), repo.browseCalls)
    }

    @Test
    fun selectGenre_resetsItemsAndRequestsTagPage() = animeTest {
        val repo = FakeAnimeRepository(browseResult = ApiResult.Success(page(ids(1, 2), total = 30)))
        val viewModel = AnimeCatalogViewModel(repo)
        advanceUntilIdle()

        repo.browseResult = ApiResult.Success(page(ids(7, 8), total = 25))
        viewModel.selectGenre("热血")
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals("热血", state.selectedGenre)
        assertEquals("热血 · 按热门", state.sectionTitle)
        assertEquals(listOf("7", "8"), state.items.map { it.id })
        assertEquals(25, state.total)
        assertEquals(
            listOf(
                FakeAnimeRepository.BrowseCall(null, 0, 20, false),
                FakeAnimeRepository.BrowseCall("热血", 0, 20, false),
            ),
            repo.browseCalls,
        )

        // 再次点同一类型不重复请求
        viewModel.selectGenre("热血")
        advanceUntilIdle()
        assertEquals(2, repo.browseCalls.size)
    }

    @Test
    fun selectGenre_whileLoadingClearsOldItemsAndShowsLoading() = animeTest {
        val repo = FakeAnimeRepository(browseResult = ApiResult.Success(page(ids(1, 2), total = 30)))
        val viewModel = AnimeCatalogViewModel(repo)
        advanceUntilIdle()

        val gate = CompletableDeferred<ApiResult<AnimeBrowsePage>>()
        repo.browseHandler = { call -> if (call.tag == "科幻") gate.await() else repo.browseResult }
        viewModel.selectGenre("科幻")
        advanceUntilIdle()

        val pending = viewModel.state.value
        assertEquals("科幻", pending.selectedGenre)
        assertTrue(pending.items.isEmpty())
        assertTrue(pending.loading)
        assertFalse(pending.refreshing)

        gate.complete(ApiResult.Success(page(ids(9), total = 1)))
        advanceUntilIdle()
        assertEquals(listOf("9"), viewModel.state.value.items.map { it.id })
        assertFalse(viewModel.state.value.loading)
    }

    @Test
    fun loadMore_appendsNextPageDedupesAndStopsAtTotal() = animeTest {
        val repo = FakeAnimeRepository(browseResult = ApiResult.Success(page(ids(1, 2), total = 4)))
        val viewModel = AnimeCatalogViewModel(repo)
        advanceUntilIdle()

        repo.browseResult = ApiResult.Success(page(ids(2, 3, 4), total = 4))
        viewModel.loadMore()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(listOf("1", "2", "3", "4"), state.items.map { it.id })
        assertEquals(4, state.total)
        assertTrue(state.endReached)
        assertFalse(state.loadingMore)
        assertNull(state.loadMoreError)
        assertEquals(
            listOf(
                FakeAnimeRepository.BrowseCall(null, 0, 20, false),
                FakeAnimeRepository.BrowseCall(null, 2, 20, false),
            ),
            repo.browseCalls,
        )

        viewModel.loadMore()
        advanceUntilIdle()
        assertEquals(2, repo.browseCalls.size)
    }

    @Test
    fun loadMore_endingWithNoNewItems_stopsPaging() = animeTest {
        val repo = FakeAnimeRepository(browseResult = ApiResult.Success(page(ids(1, 2), total = 10)))
        val viewModel = AnimeCatalogViewModel(repo)
        advanceUntilIdle()

        repo.browseResult = ApiResult.Success(page(ids(1, 2), total = 10))
        viewModel.loadMore()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(listOf("1", "2"), state.items.map { it.id })
        assertTrue(state.endReached)

        viewModel.loadMore()
        advanceUntilIdle()
        assertEquals(2, repo.browseCalls.size)
    }

    @Test
    fun loadMoreFailure_keepsItemsAndRetrySucceeds() = animeTest {
        val repo = FakeAnimeRepository(browseResult = ApiResult.Success(page(ids(1, 2), total = 4)))
        val viewModel = AnimeCatalogViewModel(repo)
        advanceUntilIdle()

        repo.browseResult = ApiResult.NetworkFailure("网络请求失败")
        viewModel.loadMore()
        advanceUntilIdle()

        var state = viewModel.state.value
        assertEquals(listOf("1", "2"), state.items.map { it.id })
        assertEquals("网络请求失败", state.loadMoreError)
        assertFalse(state.loadingMore)
        assertFalse(state.endReached)

        repo.browseResult = ApiResult.Success(page(ids(3, 4), total = 4))
        viewModel.loadMore()
        advanceUntilIdle()
        state = viewModel.state.value
        assertEquals(listOf("1", "2", "3", "4"), state.items.map { it.id })
        assertNull(state.loadMoreError)
        assertTrue(state.endReached)
        assertEquals(
            listOf(
                FakeAnimeRepository.BrowseCall(null, 0, 20, false),
                FakeAnimeRepository.BrowseCall(null, 2, 20, false),
                FakeAnimeRepository.BrowseCall(null, 2, 20, false),
            ),
            repo.browseCalls,
        )
    }

    @Test
    fun refresh_requestsForceAndKeepsItemsWhenItFails() = animeTest {
        val repo = FakeAnimeRepository(browseResult = ApiResult.Success(page(ids(1, 2), total = 30)))
        val viewModel = AnimeCatalogViewModel(repo)
        advanceUntilIdle()

        repo.browseResult = ApiResult.NetworkFailure("网络请求失败")
        viewModel.refresh()
        advanceUntilIdle()

        var state = viewModel.state.value
        assertEquals(listOf("1", "2"), state.items.map { it.id })
        assertEquals("网络请求失败", state.error)
        assertTrue(state.stale)
        assertFalse(state.refreshing)
        assertFalse(state.loading)

        repo.browseResult = ApiResult.Success(page(ids(5), total = 1))
        viewModel.retry()
        advanceUntilIdle()
        state = viewModel.state.value
        assertEquals(listOf("5"), state.items.map { it.id })
        assertNull(state.error)
        assertFalse(state.stale)
        assertEquals(
            listOf(
                FakeAnimeRepository.BrowseCall(null, 0, 20, false),
                FakeAnimeRepository.BrowseCall(null, 0, 20, true),
                FakeAnimeRepository.BrowseCall(null, 0, 20, true),
            ),
            repo.browseCalls,
        )
    }

    @Test
    fun initialFailure_showsErrorAndRetryLoads() = animeTest {
        val repo = FakeAnimeRepository(browseResult = ApiResult.NetworkFailure("网络请求失败"))
        val viewModel = AnimeCatalogViewModel(repo)
        advanceUntilIdle()

        var state = viewModel.state.value
        assertTrue(state.items.isEmpty())
        assertFalse(state.loading)
        assertEquals("网络请求失败", state.error)
        assertFalse(state.stale)

        repo.browseResult = ApiResult.Success(page(ids(1), total = 1))
        viewModel.retry()
        advanceUntilIdle()
        state = viewModel.state.value
        assertEquals(listOf("1"), state.items.map { it.id })
        assertNull(state.error)
        assertTrue(state.endReached)
        assertEquals(
            listOf(
                FakeAnimeRepository.BrowseCall(null, 0, 20, false),
                FakeAnimeRepository.BrowseCall(null, 0, 20, true),
            ),
            repo.browseCalls,
        )
    }

    @Test
    fun genreFailure_replacesOldGenreItemsWithError() = animeTest {
        val repo = FakeAnimeRepository(browseResult = ApiResult.Success(page(ids(1, 2), total = 30)))
        val viewModel = AnimeCatalogViewModel(repo)
        advanceUntilIdle()

        repo.browseResult = ApiResult.HttpFailure(503, "Bangumi 服务暂时不可用（503）")
        viewModel.selectGenre("治愈")
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals("治愈", state.selectedGenre)
        assertTrue(state.items.isEmpty())
        assertFalse(state.loading)
        assertFalse(state.stale)
        assertEquals("Bangumi 服务暂时不可用（503）", state.error)
    }

    @Test
    fun staleGenreResult_isIgnoredAfterSwitchingGenre() = animeTest {
        val allGate = CompletableDeferred<ApiResult<AnimeBrowsePage>>()
        val repo = FakeAnimeRepository()
        repo.browseHandler = { call -> if (call.tag == null) allGate.await() else ApiResult.Success(page(ids(7), total = 1)) }
        val viewModel = AnimeCatalogViewModel(repo)
        advanceUntilIdle()

        viewModel.selectGenre("热血")
        advanceUntilIdle()
        assertEquals(listOf("7"), viewModel.state.value.items.map { it.id })

        allGate.complete(ApiResult.Success(page(ids(1, 2), total = 2)))
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals("热血", state.selectedGenre)
        assertEquals(listOf("7"), state.items.map { it.id })
        assertEquals("热血 · 按热门", state.sectionTitle)
    }

    @Test
    fun endReached_whenFirstPageCoversTotal() = animeTest {
        val repo = FakeAnimeRepository(browseResult = ApiResult.Success(page(ids(1, 2), total = 2)))
        val viewModel = AnimeCatalogViewModel(repo)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.endReached)
        viewModel.loadMore()
        advanceUntilIdle()
        assertEquals(1, repo.browseCalls.size)
    }

    private companion object {
        val AnimeGenresFilters: List<String> = com.cyj4215.libretvmobile.data.api.AnimeGenres.filters
    }
}
