package com.cyj4215.libretvmobile.ui.screens.search

import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.SearchFailure
import com.cyj4215.libretvmobile.data.api.SearchItem
import com.cyj4215.libretvmobile.data.api.SearchResult
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.local.RecentSearchActions
import com.cyj4215.libretvmobile.data.repository.SearchRepository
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
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {
    @Test
    fun blankQuery_doesNotCallRepository() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeSearchRepository()
            val viewModel = SearchViewModel(repository, FakeRecentSearchStore())

            viewModel.search("   ")
            advanceUntilIdle()

            assertEquals(0, repository.calls.size)
            assertTrue(viewModel.state.value is SearchUiState.Idle)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun noEnabledSources_returnsNoSourcesWithoutCallingSearch() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeSearchRepository(enabled = false)
            val viewModel = SearchViewModel(repository, FakeRecentSearchStore())

            viewModel.search("繁花")
            advanceUntilIdle()

            assertEquals(SearchUiState.NoSources, viewModel.state.value)
            assertEquals(0, repository.calls.size)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun searchSuccess_exposesGroupsAndFailureCount() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeSearchRepository()
            repository.results += ApiResult.Success(
                SearchResult(
                    items = listOf(
                        item("流浪地球", "源 A", "a", "1"),
                        item("流浪 地球", "源 B", "b", "2"),
                    ),
                    failedSources = 2,
                ),
            )
            val viewModel = SearchViewModel(repository, FakeRecentSearchStore())

            viewModel.search("流浪地球")
            advanceUntilIdle()

            val state = viewModel.state.value as SearchUiState.Success
            assertEquals(1, state.groups.size)
            assertEquals(2, state.groups.single().sources.size)
            assertEquals(2, state.failedSources)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun searchError_exposesRetryableMessage() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeSearchRepository()
            repository.results += ApiResult.NetworkFailure("网络请求失败，请检查连接")
            val viewModel = SearchViewModel(repository, FakeRecentSearchStore())

            viewModel.search("测试")
            advanceUntilIdle()

            val state = viewModel.state.value as SearchUiState.Error
            assertEquals("网络请求失败，请检查连接", state.message)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun searchSuccess_exposesFailureDetails() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeSearchRepository()
            repository.results += ApiResult.Success(
                SearchResult(
                    items = emptyList(),
                    failedSources = 1,
                    failures = listOf(SearchFailure("broken", "坏源", "timeout")),
                ),
            )
            val viewModel = SearchViewModel(repository, FakeRecentSearchStore())

            viewModel.search("测试")
            advanceUntilIdle()

            val state = viewModel.state.value as SearchUiState.Success
            assertEquals("坏源", state.failures.single().sourceName)
            assertEquals("timeout", state.failures.single().message)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun retryFailedSources_onlyRequestsFailedSources() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val sourceA = source("源 A", "a")
            val sourceB = source("源 B", "b")
            val sourceC = source("源 C", "c")
            val repository = FakeSearchRepository(
                sources = listOf(sourceA, sourceB, sourceC),
            )
            repository.results += ApiResult.Success(
                SearchResult(
                    items = listOf(item("影片", "源 A", "a", "1")),
                    failedSources = 2,
                    failures = listOf(
                        SearchFailure("a", "源 A", "timeout"),
                        SearchFailure("b", "源 B", "timeout"),
                    ),
                ),
            )
            repository.results += ApiResult.Success(SearchResult(emptyList(), 0))
            val viewModel = SearchViewModel(repository, FakeRecentSearchStore())
            viewModel.search("影片")
            advanceUntilIdle()

            viewModel.retryFailedSources()
            advanceUntilIdle()

            val retried = repository.searchCalls.last().second.orEmpty()
            assertEquals(listOf("a", "b"), retried.map { it.key })
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun retryFailedSources_mergesNewItemsWithExistingGroups() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val sourceA = source("源 A", "a")
            val sourceB = source("源 B", "b")
            val repository = FakeSearchRepository(sources = listOf(sourceA, sourceB))
            repository.results += ApiResult.Success(
                SearchResult(
                    items = listOf(item("流浪地球", "源 A", "a", "1")),
                    failedSources = 1,
                    failures = listOf(SearchFailure("b", "源 B", "timeout")),
                ),
            )
            repository.results += ApiResult.Success(
                SearchResult(
                    items = listOf(item("流浪地球", "源 B", "b", "2")),
                    failedSources = 0,
                ),
            )
            val viewModel = SearchViewModel(repository, FakeRecentSearchStore())
            viewModel.search("流浪地球")
            advanceUntilIdle()

            viewModel.retryFailedSources()
            advanceUntilIdle()

            val state = viewModel.state.value as SearchUiState.Success
            assertEquals(1, state.groups.size)
            assertEquals(2, state.groups.single().sources.size)
            assertEquals(0, state.failedSources)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun retryFailedSources_failureKeepsExistingResults() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeSearchRepository(sources = listOf(source("源 A", "a")))
            repository.results += ApiResult.Success(
                SearchResult(
                    items = listOf(item("影片", "源 A", "a", "1")),
                    failedSources = 1,
                    failures = listOf(SearchFailure("a", "源 A", "timeout")),
                ),
            )
            repository.results += ApiResult.NetworkFailure("网络不可用")
            val viewModel = SearchViewModel(repository, FakeRecentSearchStore())
            viewModel.search("影片")
            advanceUntilIdle()

            viewModel.retryFailedSources()
            advanceUntilIdle()

            val state = viewModel.state.value as SearchUiState.Success
            assertEquals(1, state.groups.size)
            assertEquals("网络不可用", state.retryError)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun recordQuery_savesTrimmedQuery() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val recent = FakeRecentSearchStore()
            val repository = FakeSearchRepository()
            repository.results += ApiResult.Success(SearchResult(emptyList(), 0))
            val viewModel = SearchViewModel(repository, recent)

            viewModel.search("  繁花  ")
            advanceUntilIdle()

            assertEquals(listOf("繁花"), recent.state.value)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun blankQuery_doesNotSaveRecentSearch() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val recent = FakeRecentSearchStore()
            val viewModel = SearchViewModel(FakeSearchRepository(), recent)

            viewModel.search("   ")
            advanceUntilIdle()

            assertTrue(recent.state.value.isEmpty())
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun retryFailedSources_dedupesBySourceNameWhenKeyBlank() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val sourceA = source("源 A", key = "").copy(id = "source-a")
            val sourceB = source("源 B", key = "").copy(id = "source-b")
            val repository = FakeSearchRepository(sources = listOf(sourceA, sourceB))
            repository.results += ApiResult.Success(
                SearchResult(
                    items = listOf(item("影片", "源 A", "", "1")),
                    failedSources = 1,
                    failures = listOf(SearchFailure("", "源 B", "timeout")),
                ),
            )
            repository.results += ApiResult.Success(
                SearchResult(
                    items = listOf(item("影片", "源 B", "", "1")),
                    failedSources = 0,
                ),
            )
            val viewModel = SearchViewModel(repository, FakeRecentSearchStore())
            viewModel.search("影片")
            advanceUntilIdle()

            viewModel.retryFailedSources()
            advanceUntilIdle()

            val state = viewModel.state.value as SearchUiState.Success
            assertEquals(2, state.groups.single().sources.size)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun resultSummary_countsMoviesAndDistinctSources() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeSearchRepository()
            repository.results += ApiResult.Success(
                SearchResult(
                    items = listOf(
                        item("影片一", "源 A", "a", "1"),
                        item("影片一", "源 B", "b", "2"),
                        item("影片二", "源 A", "a", "3"),
                        item("影片三", "源 C", "", "4"),
                        item("影片三", "源 D", "", "5"),
                    ),
                    failedSources = 0,
                ),
            )
            val viewModel = SearchViewModel(repository, FakeRecentSearchStore())

            viewModel.search("影片")
            advanceUntilIdle()

            val state = viewModel.state.value as SearchUiState.Success
            assertEquals(3, state.movieCount)
            assertEquals(4, state.sourceCount)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun clearQuery_cancelsInFlightSearchAndReturnsToIdle() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val gate = CompletableDeferred<Unit>()
            val repository = FakeSearchRepository()
            repository.gate = gate
            repository.results += ApiResult.Success(SearchResult(emptyList(), 0))
            val recent = FakeRecentSearchStore()
            val viewModel = SearchViewModel(repository, recent)

            viewModel.search("关键词")
            advanceUntilIdle()
            assertTrue(viewModel.state.value is SearchUiState.Loading)
            assertEquals(listOf("关键词"), recent.state.value)

            viewModel.clearQuery()
            advanceUntilIdle()
            val idle = viewModel.state.value as SearchUiState.Idle
            assertEquals(listOf("关键词"), idle.recentQueries)
            assertEquals(listOf("关键词"), recent.state.value)

            gate.complete(Unit)
            advanceUntilIdle()
            assertTrue(viewModel.state.value is SearchUiState.Idle)
            assertEquals(listOf("关键词"), recent.state.value)
            assertEquals(1, repository.calls.size)

            viewModel.retry()
            advanceUntilIdle()
            assertEquals(1, repository.calls.size)
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun source(name: String, key: String): SourceConfig = SourceConfig(
        id = "source-$key",
        key = key,
        name = name,
        url = "https://$key.example.com/api.php/provide/vod",
    )

    private fun item(
        title: String,
        sourceName: String,
        sourceKey: String,
        vodId: String,
    ): SearchItem = SearchItem(
        sourceKey = sourceKey,
        sourceName = sourceName,
        sourceUrl = "",
        vodId = vodId,
        name = title,
        pic = "",
        typeName = "",
        year = "",
        area = "",
        remarks = "",
    )

    private class FakeSearchRepository(
        private val enabled: Boolean = true,
        private val sources: List<SourceConfig> = emptyList(),
    ) : SearchRepository {
        val results = ArrayDeque<ApiResult<SearchResult>>()
        val calls = mutableListOf<String>()
        val searchCalls = mutableListOf<Pair<String, List<SourceConfig>?>>()
        var gate: CompletableDeferred<Unit>? = null

        override suspend fun hasEnabledSources(): Boolean = enabled

        override suspend fun enabledSources(): List<SourceConfig> = sources

        override suspend fun search(
            keyword: String,
            sources: List<SourceConfig>?,
        ): ApiResult<SearchResult> {
            calls += keyword
            searchCalls += keyword to sources
            gate?.await()
            return results.removeFirst()
        }
    }

    private class FakeRecentSearchStore(initial: List<String> = emptyList()) : RecentSearchActions {
        val state = MutableStateFlow(initial)
        override val queries: Flow<List<String>> = state

        override suspend fun record(query: String) {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return
            state.value = listOf(trimmed) + state.value.filterNot { it == trimmed }
        }

        override suspend fun remove(query: String) {
            state.value = state.value.filterNot { it == query }
        }

        override suspend fun clear() {
            state.value = emptyList()
        }
    }
}
