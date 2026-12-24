package com.cyj4215.libretvmobile.ui.screens.anime

import com.cyj4215.libretvmobile.data.api.AnimeDetail
import com.cyj4215.libretvmobile.data.api.ApiResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimeDetailViewModelTest {
    private val summary = animeSummary(id = "418229", nameCn = "中文名", name = "原名")

    @Test
    fun init_loadsDetailForSummaryId() = animeTest {
        val repo = FakeAnimeRepository(
            subjectResult = ApiResult.Success(
                animeDetail(id = "418229", nameCn = "中文名", name = "原名", aliases = listOf("别名")),
            ),
        )
        val viewModel = AnimeDetailViewModel(summary, repo)

        assertTrue(viewModel.state.value.loading)
        assertEquals(summary, viewModel.state.value.summary)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.loading)
        assertNull(state.error)
        assertEquals(listOf("别名"), state.detail?.aliases)
        assertEquals(listOf("418229" to false), repo.subjectRequests)
    }

    @Test
    fun notFound_mapsToFriendlyMessage() = animeTest {
        val repo = FakeAnimeRepository(subjectResult = ApiResult.HttpFailure(404, "请求失败 (404)"))
        val viewModel = AnimeDetailViewModel(summary, repo)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.loading)
        assertNull(state.detail)
        assertEquals("番剧资料不存在或已下架", state.error)
        assertEquals(summary, state.summary)
    }

    @Test
    fun failure_keepsSummaryAndRetryForcesReload() = animeTest {
        val repo = FakeAnimeRepository(subjectResult = ApiResult.NetworkFailure("网络请求失败"))
        val viewModel = AnimeDetailViewModel(summary, repo)
        advanceUntilIdle()
        assertEquals("网络请求失败", viewModel.state.value.error)
        assertEquals(summary, viewModel.state.value.summary)

        repo.subjectResult = ApiResult.Success(animeDetail(id = "418229", nameCn = "中文名", name = "原名"))
        viewModel.retry()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertNull(state.error)
        assertFalse(state.loading)
        assertEquals("中文名", state.detail?.displayTitle)
        assertEquals(listOf("418229" to false, "418229" to true), repo.subjectRequests)
    }

    @Test
    fun staleResult_isIgnoredAfterRetry() = animeTest {
        val first = CompletableDeferred<ApiResult<AnimeDetail>>()
        val repo = FakeAnimeRepository()
        repo.subjectHandler = { _, force ->
            if (!force) {
                first.await()
            } else {
                ApiResult.Success(animeDetail(id = "418229", nameCn = "新资料"))
            }
        }
        val viewModel = AnimeDetailViewModel(summary, repo)
        advanceUntilIdle()

        viewModel.retry()
        advanceUntilIdle()
        assertEquals("新资料", viewModel.state.value.detail?.displayTitle)

        first.complete(ApiResult.Success(animeDetail(id = "418229", nameCn = "旧资料")))
        advanceUntilIdle()
        assertEquals("新资料", viewModel.state.value.detail?.displayTitle)
    }
}
