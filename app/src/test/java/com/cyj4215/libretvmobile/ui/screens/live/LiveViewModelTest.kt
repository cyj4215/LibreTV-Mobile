package com.cyj4215.libretvmobile.ui.screens.live

import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.EpgProgram
import com.cyj4215.libretvmobile.data.api.LiveChannel
import com.cyj4215.libretvmobile.data.api.LiveEpg
import com.cyj4215.libretvmobile.data.api.LiveSourceConfig
import com.cyj4215.libretvmobile.data.repository.LiveCatalog
import com.cyj4215.libretvmobile.data.repository.LiveRepository
import com.cyj4215.libretvmobile.player.PlaybackRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LiveViewModelTest {
    @Test
    fun liveGroupFilter_matchesChannelGroup() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val viewModel = LiveViewModel(repository())
            advanceUntilIdle()

            viewModel.selectGroup("央视")

            assertEquals(listOf("cctv1"), viewModel.visibleChannels().map { it.id })
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun liveQuery_matchesNameAndProgram() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repo = repository()
            val viewModel = LiveViewModel(repo)
            advanceUntilIdle()
            val channel = viewModel.state.value.channel("cctv1")
            viewModel.loadEpg(channel)
            advanceUntilIdle()

            viewModel.setQuery("新闻")

            assertEquals(listOf("cctv1"), viewModel.visibleChannels().map { it.id })
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun liveQuery_programNameDoesNotMatchBeforeEpgLoaded() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val viewModel = LiveViewModel(repository())
            advanceUntilIdle()

            viewModel.setQuery("新闻")

            assertTrue(viewModel.visibleChannels().isEmpty())
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun toggleFavorite_updatesVisibleState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repo = repository()
            val viewModel = LiveViewModel(repo)
            advanceUntilIdle()
            val channel = viewModel.state.value.channel("cctv1")

            viewModel.toggleFavorite(channel)
            advanceUntilIdle()

            assertTrue(viewModel.state.value.favorites().contains(channel.url))
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun lastChannel_isExposedSeparatelyFromHistory() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repo = repository()
            val viewModel = LiveViewModel(repo)
            advanceUntilIdle()

            assertEquals("cctv1", viewModel.state.value.lastChannel()?.id)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun liveEpgFailure_doesNotBlockChannelOpen() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repo = repository(epgResult = ApiResult.NetworkFailure("epg down"))
            val viewModel = LiveViewModel(repo)
            advanceUntilIdle()
            val channel = viewModel.state.value.channel("cctv1")

            val request = viewModel.buildPlaybackRequest(channel)

            assertTrue(request is PlaybackRequest.Live)
            assertEquals(0, (request as PlaybackRequest.Live).initialIndex)
            assertNull(request.epg)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun staleLastChannel_isPlayedAsSingleChannelInsteadOfFirstChannel() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repo = repository()
            val stale = LiveChannel(
                id = "removed",
                name = "已移除频道",
                url = "https://stream.example/removed.m3u8",
            )
            repo.lastChannel = stale
            val viewModel = LiveViewModel(repo)
            advanceUntilIdle()

            val request = viewModel.buildPlaybackRequest(stale) as PlaybackRequest.Live

            assertEquals(listOf(stale.url), request.channels.map { it.url })
            assertEquals(0, request.initialIndex)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun loadEpg_whileInFlight_doesNotDuplicate() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repo = repository()
            repo.epgGate = CompletableDeferred()
            val viewModel = LiveViewModel(repo)
            advanceUntilIdle()
            val channel = viewModel.state.value.channel("cctv1")

            viewModel.loadEpg(channel)
            viewModel.loadEpg(channel)
            advanceUntilIdle()

            assertEquals(1, repo.epgCalls)
            repo.epgGate?.complete(Unit)
            advanceUntilIdle()
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun retryEpg_afterFailure_clearsErrorAndRequestsAgain() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repo = repository(epgResult = ApiResult.NetworkFailure("epg down"))
            val viewModel = LiveViewModel(repo)
            advanceUntilIdle()
            val channel = viewModel.state.value.channel("cctv1")
            viewModel.loadEpg(channel)
            advanceUntilIdle()
            assertTrue(viewModel.state.value.channel("cctv1").url in epgErrors(viewModel))

            repo.epgResult = ApiResult.Success(
                LiveEpg(
                    channelId = channel.id,
                    current = EpgProgram(
                        channelId = channel.id,
                        startMs = 1,
                        stopMs = 2,
                        title = "新闻联播",
                    ),
                ),
            )
            viewModel.retryEpg(channel)
            advanceUntilIdle()

            assertEquals(2, repo.epgCalls)
            assertFalse(channel.url in epgErrors(viewModel))
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun dataChanged_refreshesCatalogAndSources() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repo = repository()
            val dataChanged = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
            val viewModel = LiveViewModel(repo, dataChanged)
            advanceUntilIdle()
            assertEquals(1, repo.loadCatalogCalls)
            assertEquals(listOf("cctv1", "hunan"), viewModel.state.value.channelIds())

            val imported = channel("imported", "导入频道", "导入", "https://stream.example/imported.m3u8")
            repo.catalog = LiveCatalog(
                channels = listOf(imported),
                groups = listOf("导入"),
                failedSources = 0,
            )
            dataChanged.tryEmit(Unit)
            advanceUntilIdle()

            assertEquals(2, repo.loadCatalogCalls)
            val state = viewModel.state.value as LiveUiState.Content
            assertEquals(listOf("imported"), state.channels.map { it.id })
            assertEquals(listOf("导入"), state.groups)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun dataChanged_cancelsInFlightRefreshAndDropsStaleCatalog() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repo = repository()
            val gate = CompletableDeferred<Unit>()
            repo.firstLoadGate = gate
            val dataChanged = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
            val viewModel = LiveViewModel(repo, dataChanged)
            advanceUntilIdle()
            assertEquals(1, repo.loadCatalogCalls)

            val imported = channel("imported", "导入频道", "导入", "https://stream.example/imported.m3u8")
            repo.catalog = LiveCatalog(
                channels = listOf(imported),
                groups = listOf("导入"),
                failedSources = 0,
            )
            dataChanged.tryEmit(Unit)
            advanceUntilIdle()
            // Release the stale first response; the cancelled refresh must not overwrite.
            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals(2, repo.loadCatalogCalls)
            assertEquals(listOf("imported"), viewModel.state.value.channelIds())
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun epgErrors(viewModel: LiveViewModel): Set<String> =
        (viewModel.state.value as LiveUiState.Content).epgErrors

    private fun LiveUiState.channelIds(): List<String> =
        (this as LiveUiState.Content).channels.map { it.id }

    private fun repository(
        epgResult: ApiResult<LiveEpg> = ApiResult.Success(
            LiveEpg(
                channelId = "cctv1",
                current = EpgProgram(
                    channelId = "cctv1",
                    startMs = 1,
                    stopMs = 2,
                    title = "新闻联播",
                ),
            ),
        ),
    ): FakeLiveRepository {
        val cctv = channel("cctv1", "CCTV-1", "央视", "https://stream.example/cctv1.m3u8")
        val hunan = channel("hunan", "湖南卫视", "卫视", "https://stream.example/hunan.m3u8")
        return FakeLiveRepository(
            catalog = LiveCatalog(
                channels = listOf(cctv, hunan),
                groups = listOf("央视", "卫视"),
                failedSources = 0,
            ),
            lastChannel = cctv,
            epgResult = epgResult,
        )
    }

    private fun channel(
        id: String,
        name: String,
        group: String,
        url: String,
    ): LiveChannel = LiveChannel(
        id = id,
        name = name,
        url = url,
        group = group,
        tvgId = "cctv1",
    )

    private class FakeLiveRepository(
        var catalog: LiveCatalog,
        var lastChannel: LiveChannel?,
        var epgResult: ApiResult<LiveEpg>,
    ) : LiveRepository {
        var epgCalls = 0
        var epgGate: CompletableDeferred<Unit>? = null
        var loadCatalogCalls = 0
        var firstLoadGate: CompletableDeferred<Unit>? = null
        private var favoriteValues = emptySet<String>()

        override suspend fun currentSources(): List<LiveSourceConfig> = emptyList()

        override suspend fun refreshSourcesFromServer(): ApiResult<List<LiveSourceConfig>> =
            ApiResult.Success(emptyList())

        override suspend fun addManualSource(name: String, url: String, epg: String?) = Unit

        override suspend fun updateManualSource(id: String, name: String, url: String, epg: String?) = Unit

        override suspend fun deleteManualSource(id: String) = Unit

        override suspend fun deleteDirectSource(id: String) = Unit

        override suspend fun setSourceEnabled(id: String, enabled: Boolean) = Unit

        override suspend fun loadCatalog(force: Boolean): ApiResult<LiveCatalog> {
            loadCatalogCalls++
            // Capture before waiting so a stale first call would return the old catalog.
            val result = ApiResult.Success(catalog)
            if (loadCatalogCalls == 1) firstLoadGate?.await()
            return result
        }

        override suspend fun loadEpg(source: LiveSourceConfig, channel: LiveChannel): ApiResult<LiveEpg> {
            epgCalls++
            epgGate?.await()
            return epgResult
        }

        override suspend fun favorites(): Set<String> = favoriteValues

        override suspend fun setFavorite(channelUrl: String, favorite: Boolean) {
            favoriteValues = if (favorite) favoriteValues + channelUrl else favoriteValues - channelUrl
        }

        override suspend fun lastChannel(): LiveChannel? = lastChannel

        override suspend fun rememberChannel(channel: LiveChannel) {
            lastChannel = channel
        }
    }

    private fun LiveUiState.channel(id: String): LiveChannel =
        (this as LiveUiState.Content).channels.first { it.id == id }

    private fun LiveUiState.favorites(): Set<String> = (this as LiveUiState.Content).favorites

    private fun LiveUiState.lastChannel(): LiveChannel? = (this as LiveUiState.Content).lastChannel
}
