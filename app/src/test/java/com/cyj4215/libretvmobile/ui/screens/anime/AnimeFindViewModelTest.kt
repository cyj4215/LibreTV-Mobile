package com.cyj4215.libretvmobile.ui.screens.anime

import com.cyj4215.libretvmobile.data.api.AnimeSearchVariants
import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.SearchFailure
import com.cyj4215.libretvmobile.data.api.SearchResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimeFindViewModelTest {
    private val sourceA = animeSource("源A", "source_a")
    private val sourceB = animeSource("源B", "source_b")
    private val summary = animeSummary(
        id = "418229",
        nameCn = "魔法少女育成计划 restart",
        name = "魔法少女育成計画 restart",
    )
    private val detail = animeDetail(
        id = "418229",
        nameCn = "魔法少女育成计划 restart",
        name = "魔法少女育成計画 restart",
        aliases = listOf("Magical Girl Raising Project Restart", "魔法少女育成计划 第二季"),
    )
    private val chineseQuery = "魔法少女育成计划 restart"
    private val originalQuery = "魔法少女育成計画 restart"
    private val aliasQuery = "魔法少女育成计划 第二季"

    @Test
    fun chineseNameHit_showsGroupTaggedWithChineseName() = animeTest {
        val repo = FakeAnimeRepository(subjectResult = ApiResult.Success(detail))
        val search = FakeAnimeSearchRepository(sources = listOf(sourceA, sourceB))
        search.results[chineseQuery] = ApiResult.Success(
            SearchResult(
                items = listOf(
                    animeItem(chineseQuery, sourceA, "1"),
                    animeItem(chineseQuery, sourceB, "2"),
                ),
                failedSources = 0,
            ),
        )
        val viewModel = AnimeFindViewModel(summary, repo, search)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(AnimeFindStatus.Success, state.status)
        assertEquals(listOf("中文名"), state.tried.map { it.role })
        assertEquals(3, state.variants.size)
        val group = state.groups.single()
        assertEquals(chineseQuery, group.group.title)
        assertEquals(2, group.group.sources.size)
        assertEquals("中文名", group.matched.role)
        assertEquals(2, state.repositoryCount)
        assertEquals(listOf(chineseQuery), search.queries())
        assertEquals(listOf("418229" to false), repo.subjectRequests)
    }

    @Test
    fun chineseNameZero_fallsBackToOriginalName() = animeTest {
        val repo = FakeAnimeRepository(subjectResult = ApiResult.Success(detail))
        val search = FakeAnimeSearchRepository(sources = listOf(sourceA, sourceB))
        search.results[chineseQuery] = ApiResult.Success(SearchResult(emptyList(), 0))
        search.results[originalQuery] = ApiResult.Success(
            SearchResult(listOf(animeItem("原名命中的结果", sourceA, "1")), 0),
        )
        val viewModel = AnimeFindViewModel(summary, repo, search)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(AnimeFindStatus.Success, state.status)
        assertEquals(listOf("中文名", "原名"), state.tried.map { it.role })
        assertEquals("原名", state.groups.single().matched.role)
        assertEquals("原名命中的结果", state.groups.single().group.title)
        assertEquals(listOf(chineseQuery, originalQuery), search.queries())
    }

    @Test
    fun allVariantsZero_endsEmptyWithAllTried() = animeTest {
        val repo = FakeAnimeRepository(subjectResult = ApiResult.Success(detail))
        val search = FakeAnimeSearchRepository()
        val viewModel = AnimeFindViewModel(summary, repo, search)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(AnimeFindStatus.Empty, state.status)
        assertEquals(listOf("中文名", "原名", "别名"), state.tried.map { it.role })
        assertEquals(listOf(chineseQuery, originalQuery, aliasQuery), search.queries())
        assertTrue(state.groups.isEmpty())
        assertTrue(state.failures.isEmpty())
        assertTrue(state.pending.isEmpty())
        assertNull(state.error)
    }

    @Test
    fun sourceFailureOnFirstQuery_stopsFallbackAndCanRetryFailedSource() = animeTest {
        val failure = SearchFailure(sourceKey = sourceA.key, sourceName = sourceA.name, message = "超时")
        val repo = FakeAnimeRepository(subjectResult = ApiResult.Success(detail))
        val search = FakeAnimeSearchRepository(sources = listOf(sourceA, sourceB))
        search.results[chineseQuery] = ApiResult.Success(
            SearchResult(items = emptyList(), failedSources = 1, failures = listOf(failure)),
        )
        val viewModel = AnimeFindViewModel(summary, repo, search)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(AnimeFindStatus.Empty, state.status)
        assertEquals(listOf("中文名"), state.tried.map { it.role })
        assertEquals(listOf(failure), state.failures)
        assertEquals(listOf(chineseQuery), search.queries())

        search.handler = { _, sources ->
            if (sources != null) {
                ApiResult.Success(SearchResult(listOf(animeItem(chineseQuery, sourceA, "1")), 0))
            } else {
                ApiResult.NetworkFailure("unexpected")
            }
        }
        viewModel.retryFailedSources()
        advanceUntilIdle()

        val after = viewModel.state.value
        assertEquals(AnimeFindStatus.Success, after.status)
        assertTrue(after.failures.isEmpty())
        assertEquals("中文名", after.groups.single().matched.role)
        assertEquals(2, search.calls.size)
        assertEquals(chineseQuery, search.calls[1].first)
        assertEquals(listOf(sourceA), search.calls[1].second)
    }

    @Test
    fun requestError_showsErrorAndRetryRecovers() = animeTest {
        val repo = FakeAnimeRepository(subjectResult = ApiResult.Success(detail))
        val search = FakeAnimeSearchRepository()
        search.defaultResult = ApiResult.NetworkFailure("网络请求失败")
        val viewModel = AnimeFindViewModel(summary, repo, search)
        advanceUntilIdle()

        var state = viewModel.state.value
        assertEquals(AnimeFindStatus.Error, state.status)
        assertEquals("网络请求失败", state.error)
        assertEquals(listOf("中文名"), state.tried.map { it.role })
        assertEquals(listOf(chineseQuery), search.queries())

        search.defaultResult = ApiResult.Success(SearchResult(listOf(animeItem("恢复后的结果", sourceA, "1")), 0))
        viewModel.retry()
        advanceUntilIdle()

        state = viewModel.state.value
        assertEquals(AnimeFindStatus.Success, state.status)
        assertNull(state.error)
        assertEquals("恢复后的结果", state.groups.single().group.title)
        assertEquals(listOf(chineseQuery, chineseQuery), search.queries())
        assertEquals(listOf("中文名"), state.tried.map { it.role })
    }

    @Test
    fun detailFailure_fallsBackToSummaryVariants() = animeTest {
        val repo = FakeAnimeRepository(subjectResult = ApiResult.NetworkFailure("资料获取失败"))
        val search = FakeAnimeSearchRepository()
        search.results[chineseQuery] = ApiResult.Success(SearchResult(listOf(animeItem("结果", sourceA, "1")), 0))
        val viewModel = AnimeFindViewModel(summary, repo, search)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(AnimeFindStatus.Success, state.status)
        assertEquals(listOf("中文名", "原名"), state.variants.map { it.role })
        assertEquals(listOf(chineseQuery), search.queries())
    }

    @Test
    fun noSources_showsNoSourcesWithoutRequestsAndRetryLoadsAfterConfiguring() = animeTest {
        val repo = FakeAnimeRepository(subjectResult = ApiResult.Success(detail))
        val search = FakeAnimeSearchRepository(hasSources = false)
        val viewModel = AnimeFindViewModel(summary, repo, search)
        advanceUntilIdle()

        assertEquals(AnimeFindStatus.NoSources, viewModel.state.value.status)
        assertTrue(search.calls.isEmpty())
        assertTrue(repo.subjectRequests.isEmpty())

        search.hasSources = true
        search.sources = listOf(sourceA)
        search.results[chineseQuery] = ApiResult.Success(SearchResult(listOf(animeItem("结果", sourceA, "1")), 0))
        viewModel.retry()
        advanceUntilIdle()

        assertEquals(AnimeFindStatus.Success, viewModel.state.value.status)
        assertEquals(listOf("418229" to false), repo.subjectRequests)
        assertEquals(listOf(chineseQuery), search.queries())
    }

    @Test
    fun searchWithAlias_replacesResultsAndContinuesFromThatVariant() = animeTest {
        val repo = FakeAnimeRepository(subjectResult = ApiResult.Success(detail))
        val search = FakeAnimeSearchRepository()
        search.results[chineseQuery] = ApiResult.Success(SearchResult(listOf(animeItem("中文名结果", sourceA, "1")), 0))
        search.results[originalQuery] = ApiResult.Success(SearchResult(emptyList(), 0))
        search.results[aliasQuery] = ApiResult.Success(SearchResult(listOf(animeItem("别名结果", sourceB, "7")), 0))
        val viewModel = AnimeFindViewModel(summary, repo, search)
        advanceUntilIdle()

        val original = viewModel.state.value.variants.first { it.role == "原名" }
        viewModel.searchWith(original)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(AnimeFindStatus.Success, state.status)
        assertEquals("别名结果", state.groups.single().group.title)
        assertEquals(AnimeSearchVariants.ROLE_ALIAS, state.groups.single().matched.role)
        assertEquals(listOf("原名", "别名"), state.tried.map { it.role })
        assertEquals(listOf(chineseQuery, originalQuery, aliasQuery), search.queries())
    }

    @Test
    fun retryFailedSources_mergesNewItemsAndDedupes() = animeTest {
        val failureB = SearchFailure(sourceKey = sourceB.key, sourceName = sourceB.name, message = "超时")
        val itemA = animeItem(chineseQuery, sourceA, "1")
        val itemB = animeItem(chineseQuery, sourceB, "2")
        val repo = FakeAnimeRepository(subjectResult = ApiResult.Success(detail))
        val search = FakeAnimeSearchRepository(sources = listOf(sourceA, sourceB))
        search.results[chineseQuery] = ApiResult.Success(
            SearchResult(items = listOf(itemA), failedSources = 1, failures = listOf(failureB)),
        )
        val viewModel = AnimeFindViewModel(summary, repo, search)
        advanceUntilIdle()

        assertEquals(AnimeFindStatus.Success, viewModel.state.value.status)
        assertEquals(listOf(failureB), viewModel.state.value.failures)

        search.handler = { _, sources ->
            if (sources != null) {
                ApiResult.Success(SearchResult(listOf(itemA, itemB), 0))
            } else {
                ApiResult.NetworkFailure("unexpected")
            }
        }
        viewModel.retryFailedSources()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(AnimeFindStatus.Success, state.status)
        assertEquals(1, state.groups.size)
        assertEquals(2, state.groups.single().group.sources.size)
        assertEquals("中文名", state.groups.single().matched.role)
        assertTrue(state.failures.isEmpty())
        assertEquals(listOf(sourceB), search.calls[1].second)
    }

    @Test
    fun retryFailedSources_networkError_setsRetryErrorAndKeepsData() = animeTest {
        val failureB = SearchFailure(sourceKey = sourceB.key, sourceName = sourceB.name, message = "超时")
        val itemA = animeItem(chineseQuery, sourceA, "1")
        val repo = FakeAnimeRepository(subjectResult = ApiResult.Success(detail))
        val search = FakeAnimeSearchRepository(sources = listOf(sourceA, sourceB))
        search.results[chineseQuery] = ApiResult.Success(
            SearchResult(items = listOf(itemA), failedSources = 1, failures = listOf(failureB)),
        )
        val viewModel = AnimeFindViewModel(summary, repo, search)
        advanceUntilIdle()

        search.handler = { _, sources ->
            if (sources != null) ApiResult.NetworkFailure("重试失败") else ApiResult.NetworkFailure("unexpected")
        }
        viewModel.retryFailedSources()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.retrying)
        assertEquals("重试失败", state.retryError)
        assertEquals(1, state.groups.single().group.sources.size)
        assertEquals(listOf(failureB), state.failures)
        assertEquals(AnimeFindStatus.Success, state.status)
    }

    @Test
    fun retryFailedSources_withoutMatchingEnabledSource_setsRetryError() = animeTest {
        val failure = SearchFailure(sourceKey = "gone", sourceName = "已删除源", message = "超时")
        val repo = FakeAnimeRepository(subjectResult = ApiResult.Success(detail))
        val search = FakeAnimeSearchRepository(sources = listOf(sourceA, sourceB))
        search.results[chineseQuery] = ApiResult.Success(
            SearchResult(items = emptyList(), failedSources = 1, failures = listOf(failure)),
        )
        val viewModel = AnimeFindViewModel(summary, repo, search)
        advanceUntilIdle()

        viewModel.retryFailedSources()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals("没有可重试的片源，请刷新片源列表", state.retryError)
        assertFalse(state.retrying)
        assertEquals(1, search.calls.size)
        assertEquals(listOf(failure), state.failures)
    }

    @Test
    fun staleAutoSearchResult_isIgnoredAfterManualSearch() = animeTest {
        val firstRequest = CompletableDeferred<ApiResult<SearchResult>>()
        val repo = FakeAnimeRepository(subjectResult = ApiResult.Success(detail))
        val search = FakeAnimeSearchRepository()
        search.handler = { query, _ ->
            if (query == chineseQuery) {
                firstRequest.await()
            } else {
                ApiResult.Success(SearchResult(listOf(animeItem("别名结果", sourceB, "7")), 0))
            }
        }
        val viewModel = AnimeFindViewModel(summary, repo, search)
        advanceUntilIdle()

        val alias = viewModel.state.value.variants.first { it.role == "别名" }
        viewModel.searchWith(alias)
        advanceUntilIdle()
        assertEquals("别名结果", viewModel.state.value.groups.single().group.title)

        firstRequest.complete(ApiResult.Success(SearchResult(listOf(animeItem("旧结果", sourceA, "1")), 0)))
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals("别名结果", state.groups.single().group.title)
        assertEquals("别名", state.groups.single().matched.role)
        assertEquals(listOf("别名"), state.tried.map { it.role })
    }
}
