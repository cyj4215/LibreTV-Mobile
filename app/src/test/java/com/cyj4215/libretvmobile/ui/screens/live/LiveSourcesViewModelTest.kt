package com.cyj4215.libretvmobile.ui.screens.live

import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.LiveChannel
import com.cyj4215.libretvmobile.data.api.LiveEpg
import com.cyj4215.libretvmobile.data.api.LiveSourceConfig
import com.cyj4215.libretvmobile.data.repository.LiveCatalog
import com.cyj4215.libretvmobile.data.repository.LiveRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LiveSourcesViewModelTest {
    @Test
    fun manualLiveSource_requiresUrl() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repo = FakeLiveRepository()
            val viewModel = LiveSourcesViewModel(repo)
            advanceUntilIdle()

            viewModel.addManual("测试", "", null)
            advanceUntilIdle()

            assertTrue(viewModel.state.value is LiveSourcesUiState.Error)
            assertEquals(0, repo.addCalls)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun refreshFailure_keepsExistingSources() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val source = liveSource("existing")
            val repo = FakeLiveRepository(current = mutableListOf(source))
            val viewModel = LiveSourcesViewModel(repo)
            advanceUntilIdle()
            repo.refreshResult = ApiResult.NetworkFailure("refresh failed")

            viewModel.refresh()
            advanceUntilIdle()

            val state = viewModel.state.value as LiveSourcesUiState.Success
            assertEquals(listOf(source), state.sources)
            assertEquals("refresh failed", state.warning)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun toggleLiveSource_persistsState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val source = liveSource("source")
            val repo = FakeLiveRepository(current = mutableListOf(source))
            val viewModel = LiveSourcesViewModel(repo)
            advanceUntilIdle()

            viewModel.toggle(source.id, false)
            advanceUntilIdle()

            assertEquals(false, repo.current.single().enabled)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun blankEpg_isStoredAsNull() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repo = FakeLiveRepository()
            val viewModel = LiveSourcesViewModel(repo)
            advanceUntilIdle()

            viewModel.addManual("直播源", "https://live.example/list.m3u", "   ")
            advanceUntilIdle()

            assertNull(repo.lastEpg)
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun liveSource(id: String): LiveSourceConfig = LiveSourceConfig(
        id = id,
        name = id,
        url = "https://live.example/$id.m3u",
    )

    private class FakeLiveRepository(
        val current: MutableList<LiveSourceConfig> = mutableListOf(),
    ) : LiveRepository {
        var refreshResult: ApiResult<List<LiveSourceConfig>> = ApiResult.Success(current)
        var addCalls = 0
        var lastEpg: String? = null

        override suspend fun currentSources(): List<LiveSourceConfig> = current

        override suspend fun refreshSourcesFromServer(): ApiResult<List<LiveSourceConfig>> {
            if (refreshResult is ApiResult.Success) {
                current.clear()
                current.addAll((refreshResult as ApiResult.Success).value)
            }
            return refreshResult
        }

        override suspend fun addManualSource(name: String, url: String, epg: String?) {
            addCalls++
            lastEpg = epg
            current += LiveSourceConfig(
                id = url,
                name = name,
                url = url,
                epg = epg,
            )
        }

        override suspend fun setSourceEnabled(id: String, enabled: Boolean) {
            val index = current.indexOfFirst { it.id == id }
            if (index >= 0) current[index] = current[index].copy(enabled = enabled)
        }

        override suspend fun loadCatalog(force: Boolean): ApiResult<LiveCatalog> =
            ApiResult.Success(LiveCatalog(emptyList(), emptyList(), 0))

        override suspend fun loadEpg(source: LiveSourceConfig, channel: LiveChannel): ApiResult<LiveEpg> =
            ApiResult.NetworkFailure("unused")

        override suspend fun favorites(): Set<String> = emptySet()

        override suspend fun setFavorite(channelUrl: String, favorite: Boolean) = Unit

        override suspend fun lastChannel(): LiveChannel? = null

        override suspend fun rememberChannel(channel: LiveChannel) = Unit
    }
}
