package com.cyj4215.libretvmobile.ui.screens.search

import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.SearchItem
import com.cyj4215.libretvmobile.data.api.SearchResult
import com.cyj4215.libretvmobile.data.repository.SearchRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
            val viewModel = SearchViewModel(repository)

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
            val viewModel = SearchViewModel(repository)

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
            val viewModel = SearchViewModel(repository)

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
            val viewModel = SearchViewModel(repository)

            viewModel.search("测试")
            advanceUntilIdle()

            val state = viewModel.state.value as SearchUiState.Error
            assertEquals("网络请求失败，请检查连接", state.message)
        } finally {
            Dispatchers.resetMain()
        }
    }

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
    ) : SearchRepository {
        val results = ArrayDeque<ApiResult<SearchResult>>()
        val calls = mutableListOf<String>()

        override suspend fun hasEnabledSources(): Boolean = enabled

        override suspend fun search(keyword: String): ApiResult<SearchResult> {
            calls += keyword
            return results.removeFirst()
        }
    }
}
