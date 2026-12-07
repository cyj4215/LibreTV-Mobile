package com.cyj4215.libretvmobile.ui.screens.settings

import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.UrlNormalizer
import com.cyj4215.libretvmobile.data.local.HistoryActions
import com.cyj4215.libretvmobile.data.local.HistoryEntry
import com.cyj4215.libretvmobile.data.local.PlaybackSettings
import com.cyj4215.libretvmobile.data.local.ServerCapabilities
import com.cyj4215.libretvmobile.data.local.ServerProfile
import com.cyj4215.libretvmobile.data.local.ThemeMode
import com.cyj4215.libretvmobile.data.repository.SettingsRepository
import com.cyj4215.libretvmobile.data.update.UpdateChecker
import com.cyj4215.libretvmobile.data.update.UpdateCheckState
import com.cyj4215.libretvmobile.data.update.UpdateInfo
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
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    @Test
    fun logout_clearsCookieAndServerSourcesButKeepsHistory() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeSettingsRepository(serverUrl = "https://tv.example.com")
            val history = FakeHistoryActions(listOf(history()))
            val viewModel = SettingsViewModel(repository, history, FakeUpdateChecker(ApiResult.NetworkFailure("unused")))
            advanceUntilIdle()

            viewModel.logout()
            advanceUntilIdle()

            assertTrue(repository.cookieCleared)
            assertTrue(repository.sourcesCleared)
            assertEquals("", repository.serverUrl)
            assertEquals(1, history.state.value.size)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun clearHistory_removesAllLocalHistory() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val history = FakeHistoryActions(listOf(history()))
            val viewModel = SettingsViewModel(FakeSettingsRepository(), history, FakeUpdateChecker(ApiResult.NetworkFailure("unused")))
            advanceUntilIdle()

            viewModel.clearHistory()
            advanceUntilIdle()

            assertTrue(history.state.value.isEmpty())
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun themeChange_updatesUiState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeSettingsRepository()
            val viewModel = SettingsViewModel(repository, FakeHistoryActions(emptyList()), FakeUpdateChecker(ApiResult.NetworkFailure("unused")))
            advanceUntilIdle()

            viewModel.setThemeMode(ThemeMode.INK)
            advanceUntilIdle()

            val state = viewModel.state.value as SettingsUiState.Success
            assertEquals(ThemeMode.INK, state.themeMode)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun settings_updatesPersistAcrossReload() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeSettingsRepository()
            val history = FakeHistoryActions(emptyList())
            val first = SettingsViewModel(repository, history, FakeUpdateChecker(ApiResult.NetworkFailure("unused")))
            advanceUntilIdle()

            first.setAutoplayNext(false)
            advanceUntilIdle()
            val second = SettingsViewModel(repository, history, FakeUpdateChecker(ApiResult.NetworkFailure("unused")))
            advanceUntilIdle()

            val state = second.state.value as SettingsUiState.Success
            assertFalse(state.settings.autoplayNext)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun reload_exposesServerProfile() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val profile = ServerProfile(
                version = "2.25.0",
                capabilities = ServerCapabilities(
                    hasDiscoveryDefaults = true,
                    hasLiveSources = false,
                    hasSubscriptions = true,
                ),
                lastCheckedAt = 1_000L,
            )
            val repository = FakeSettingsRepository(serverUrl = "https://tv.example.com")
            repository.profile = profile
            val viewModel = SettingsViewModel(repository, FakeHistoryActions(emptyList()), FakeUpdateChecker(ApiResult.NetworkFailure("unused")))
            advanceUntilIdle()

            val state = viewModel.state.value as SettingsUiState.Success
            assertEquals(profile, state.serverProfile)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun diagnosticsText_excludesSensitiveValues() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeSettingsRepository(
                serverUrl = "https://user:pass@tv.example.com/api?token=secret",
            )
            repository.profile = ServerProfile(
                version = "2.25.0",
                capabilities = ServerCapabilities(true, true, false),
                lastCheckedAt = 1_000L,
            )
            repository.sourceCount = 3
            val viewModel = SettingsViewModel(repository, FakeHistoryActions(emptyList()), FakeUpdateChecker(ApiResult.NetworkFailure("unused")))
            advanceUntilIdle()

            val text = viewModel.diagnosticsText()

            assertTrue(text != null)
            assertFalse(text!!.contains("pass@"))
            assertFalse(text.contains("token=secret"))
            assertTrue(text.contains("2.25.0"))
            assertTrue(text.contains("3"))
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun checkForUpdate_setsAvailableState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeSettingsRepository(serverUrl = "https://tv.example.com")
            val checker = FakeUpdateChecker(
                result = ApiResult.Success(
                    UpdateInfo(
                        latestVersion = "v99.0.0",
                        releaseUrl = "https://github.com/cyj4215/LibreTV-Mobile/releases/tag/v99.0.0",
                    ),
                ),
            )
            val viewModel = SettingsViewModel(repository, FakeHistoryActions(emptyList()), checker)
            advanceUntilIdle()

            viewModel.checkForUpdate()
            advanceUntilIdle()

            val state = (viewModel.state.value as SettingsUiState.Success).updateState
            assertTrue(state is UpdateCheckState.Available)
            assertEquals("v99.0.0", (state as UpdateCheckState.Available).info.latestVersion)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun checkForUpdate_failureKeepsSettingsVisible() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeSettingsRepository(serverUrl = "https://tv.example.com")
            val checker = FakeUpdateChecker(result = ApiResult.NetworkFailure("网络不可用"))
            val viewModel = SettingsViewModel(repository, FakeHistoryActions(emptyList()), checker)
            advanceUntilIdle()

            viewModel.checkForUpdate()
            advanceUntilIdle()

            val success = viewModel.state.value as SettingsUiState.Success
            assertEquals("https://tv.example.com", success.serverUrl)
            val state = success.updateState
            assertTrue(state is UpdateCheckState.Error)
            assertEquals("网络不可用", (state as UpdateCheckState.Error).message)
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun history(): HistoryEntry = HistoryEntry(
        title = "测试历史",
        cover = "",
        source = SourceConfig(
            id = UrlNormalizer.sourceId("https://source.example.com/api.php/provide/vod"),
            name = "测试源",
            url = "https://source.example.com/api.php/provide/vod",
        ),
        vodId = "vod-1",
        episodes = listOf("https://cdn.example.com/1.m3u8"),
        episodeIndex = 0,
        positionMs = 30_000,
        durationMs = 100_000,
        updatedAt = 123,
    )

    private class FakeSettingsRepository(
        var serverUrl: String = "",
        private var settings: PlaybackSettings = PlaybackSettings(),
        private var themeMode: ThemeMode = ThemeMode.PAPER,
    ) : SettingsRepository {
        var cookieCleared = false
        var sourcesCleared = false
        var profile: ServerProfile? = null
        var sourceCount = 0
        var liveSourceCount = 0

        override suspend fun currentServerUrl(): String = serverUrl

        override suspend fun currentServerProfile(): ServerProfile? = profile

        override suspend fun currentSourceCount(): Int = sourceCount

        override suspend fun currentLiveSourceCount(): Int = liveSourceCount

        override suspend fun currentPlaybackSettings(): PlaybackSettings = settings

        override suspend fun updatePlaybackSettings(settings: PlaybackSettings) {
            this.settings = settings
        }

        override suspend fun currentThemeMode(): ThemeMode = themeMode

        override suspend fun setThemeMode(mode: ThemeMode) {
            themeMode = mode
        }

        override suspend fun logout() {
            cookieCleared = true
            sourcesCleared = true
            serverUrl = ""
        }
    }

    private class FakeUpdateChecker(
        private val result: ApiResult<UpdateInfo>,
    ) : UpdateChecker {
        override suspend fun latest(): ApiResult<UpdateInfo> = result
    }

    private class FakeHistoryActions(initial: List<HistoryEntry>) : HistoryActions {
        val state = MutableStateFlow(initial)
        override val history: Flow<List<HistoryEntry>> = state

        override suspend fun clearHistory() {
            state.value = emptyList()
        }

        override suspend fun remove(entry: HistoryEntry) {
            state.value = state.value.filterNot {
                it.source.id == entry.source.id && it.vodId == entry.vodId
            }
        }
    }
}
