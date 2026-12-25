package com.cyj4215.libretvmobile.ui.screens.live

import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.LiveChannel
import com.cyj4215.libretvmobile.data.api.LiveEpg
import com.cyj4215.libretvmobile.data.api.LiveSourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.data.api.UrlNormalizer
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

    @Test
    fun updateManual_rejectsBlankUrlWithoutCallingRepository() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val source = liveSource("manual")
            val repo = FakeLiveRepository(current = mutableListOf(source))
            val viewModel = LiveSourcesViewModel(repo)
            advanceUntilIdle()

            viewModel.updateManual(source.id, "新名称", "   ", null)
            advanceUntilIdle()

            assertEquals(0, repo.updateCalls)
            val state = viewModel.state.value as LiveSourcesUiState.Success
            assertEquals("直播源地址不能为空", state.warning)
            assertEquals(listOf(source), state.sources)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun updateManual_passesTrimmedValuesAndReloadsSources() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val source = liveSource("manual")
            val repo = FakeLiveRepository(current = mutableListOf(source))
            val viewModel = LiveSourcesViewModel(repo)
            advanceUntilIdle()
            val newUrl = "https://live.example/renamed.m3u"

            viewModel.updateManual(source.id, " 新名称 ", " $newUrl ", " https://e/new.xml ")
            advanceUntilIdle()

            assertEquals(1, repo.updateCalls)
            assertEquals(
                UpdateCall(source.id, "新名称", newUrl, "https://e/new.xml"),
                repo.lastUpdate,
            )
            val state = viewModel.state.value as LiveSourcesUiState.Success
            assertNull(state.warning)
            val updated = state.sources.single()
            assertEquals("新名称", updated.name)
            assertEquals(newUrl, updated.url)
            assertEquals(UrlNormalizer.sourceId(newUrl), updated.id)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun updateManual_failureShowsWarningAndKeepsSources() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val source = liveSource("manual")
            val repo = FakeLiveRepository(current = mutableListOf(source))
            repo.updateError = "该直播源地址已存在"
            val viewModel = LiveSourcesViewModel(repo)
            advanceUntilIdle()

            viewModel.updateManual(source.id, "手动源", "https://live.example/existing.m3u", null)
            advanceUntilIdle()

            val state = viewModel.state.value as LiveSourcesUiState.Success
            assertEquals("该直播源地址已存在", state.warning)
            assertEquals(listOf(source), state.sources)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun deleteManual_removesSourceThroughRepository() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val source = liveSource("manual")
            val repo = FakeLiveRepository(current = mutableListOf(source))
            val viewModel = LiveSourcesViewModel(repo)
            advanceUntilIdle()

            viewModel.deleteManual(source.id)
            advanceUntilIdle()

            assertEquals(1, repo.deleteCalls)
            val state = viewModel.state.value as LiveSourcesUiState.Success
            assertTrue(state.sources.isEmpty())
            assertNull(state.warning)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun deleteDirect_removesDirectSourceThroughRepository() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val direct = liveSource("direct").copy(origins = setOf(SourceOrigin.DIRECT))
            val repo = FakeLiveRepository(current = mutableListOf(direct))
            var directCalls = 0
            repo.onDeleteDirect = { directCalls++ }
            val viewModel = LiveSourcesViewModel(repo)
            advanceUntilIdle()

            viewModel.deleteDirect(direct.id)
            advanceUntilIdle()

            assertEquals(1, directCalls)
            assertEquals(0, repo.deleteCalls)
            val state = viewModel.state.value as LiveSourcesUiState.Success
            assertTrue(state.sources.isEmpty())
            assertNull(state.warning)
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun liveSource(id: String): LiveSourceConfig = LiveSourceConfig(
        id = id,
        name = id,
        url = "https://live.example/$id.m3u",
    )

    private data class UpdateCall(
        val id: String,
        val name: String,
        val url: String,
        val epg: String?,
    )

    private class FakeLiveRepository(
        val current: MutableList<LiveSourceConfig> = mutableListOf(),
    ) : LiveRepository {
        var refreshResult: ApiResult<List<LiveSourceConfig>> = ApiResult.Success(current)
        var addCalls = 0
        var lastEpg: String? = null
        var updateCalls = 0
        var lastUpdate: UpdateCall? = null
        var updateError: String? = null
        var deleteCalls = 0
        var onDeleteDirect: (() -> Unit)? = null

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

        override suspend fun updateManualSource(id: String, name: String, url: String, epg: String?) {
            updateCalls++
            lastUpdate = UpdateCall(id, name, url, epg)
            updateError?.let { throw IllegalArgumentException(it) }
            val index = current.indexOfFirst { it.id == id }
            if (index >= 0) {
                val existing = current[index]
                current[index] = existing.copy(
                    id = UrlNormalizer.sourceId(url),
                    name = name.ifBlank { existing.name },
                    url = url,
                    epg = epg,
                )
            }
        }

        override suspend fun deleteManualSource(id: String) {
            deleteCalls++
            current.removeAll { it.id == id }
        }

        override suspend fun deleteDirectSource(id: String) {
            onDeleteDirect?.invoke()
            val index = current.indexOfFirst { it.id == id }
            if (index < 0) return
            val existing = current[index]
            if (SourceOrigin.DIRECT !in existing.origins) return
            if (existing.origins.size > 1) {
                current[index] = existing.copy(
                    origins = existing.origins - SourceOrigin.DIRECT,
                    subscriptionUrl = "",
                )
            } else {
                current.removeAt(index)
            }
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
