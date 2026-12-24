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
import com.cyj4215.libretvmobile.data.transfer.LocalDataSnapshot
import com.cyj4215.libretvmobile.data.transfer.LocalDataTransfer
import com.cyj4215.libretvmobile.data.transfer.LocalDataTransferCodec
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
import org.junit.Assert.assertNull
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
            val viewModel = SettingsViewModel(repository, history, FakeUpdateChecker(ApiResult.NetworkFailure("unused")), FakeLocalDataTransfer())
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
    fun themeChange_updatesUiState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeSettingsRepository()
            val viewModel = SettingsViewModel(repository, FakeHistoryActions(emptyList()), FakeUpdateChecker(ApiResult.NetworkFailure("unused")), FakeLocalDataTransfer())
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
            val first = SettingsViewModel(repository, history, FakeUpdateChecker(ApiResult.NetworkFailure("unused")), FakeLocalDataTransfer())
            advanceUntilIdle()

            first.setAutoplayNext(false)
            advanceUntilIdle()
            val second = SettingsViewModel(repository, history, FakeUpdateChecker(ApiResult.NetworkFailure("unused")), FakeLocalDataTransfer())
            advanceUntilIdle()

            val state = second.state.value as SettingsUiState.Success
            assertFalse(state.settings.autoplayNext)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun showLiveTab_persistsAcrossReloadAndUpdatesState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeSettingsRepository()
            val history = FakeHistoryActions(emptyList())
            val first = SettingsViewModel(repository, history, FakeUpdateChecker(ApiResult.NetworkFailure("unused")), FakeLocalDataTransfer())
            advanceUntilIdle()

            assertEquals(false, (first.state.value as SettingsUiState.Success).showLiveTab)

            first.setShowLiveTab(true)
            advanceUntilIdle()

            assertTrue(repository.currentShowLiveTab())
            assertTrue((first.state.value as SettingsUiState.Success).showLiveTab)

            val second = SettingsViewModel(repository, history, FakeUpdateChecker(ApiResult.NetworkFailure("unused")), FakeLocalDataTransfer())
            advanceUntilIdle()
            assertTrue((second.state.value as SettingsUiState.Success).showLiveTab)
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
            val viewModel = SettingsViewModel(repository, FakeHistoryActions(emptyList()), FakeUpdateChecker(ApiResult.NetworkFailure("unused")), FakeLocalDataTransfer())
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
            val viewModel = SettingsViewModel(repository, FakeHistoryActions(emptyList()), FakeUpdateChecker(ApiResult.NetworkFailure("unused")), FakeLocalDataTransfer())
            advanceUntilIdle()

            val text = viewModel.diagnosticsText()

            assertTrue(text != null)
            assertFalse(text!!.contains("pass@"))
            assertFalse(text.contains("token=secret"))
            assertTrue(text.contains("2.25.0"))
            assertTrue(text.contains("点播源数量：3"))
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
            val viewModel = SettingsViewModel(repository, FakeHistoryActions(emptyList()), checker, FakeLocalDataTransfer())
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
            val viewModel = SettingsViewModel(repository, FakeHistoryActions(emptyList()), checker, FakeLocalDataTransfer())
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

    @Test
    fun exportSnapshot_containsLocalDataWithoutSession() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val snapshot = LocalDataSnapshot(
                sources = listOf(source()),
                settings = PlaybackSettings(autoplayNext = false),
                themeMode = ThemeMode.INK,
            )
            val transfer = FakeLocalDataTransfer(snapshot = snapshot)
            val viewModel = SettingsViewModel(
                FakeSettingsRepository(serverUrl = "https://tv.example.com"),
                FakeHistoryActions(emptyList()),
                FakeUpdateChecker(ApiResult.NetworkFailure("unused")),
                transfer,
            )
            advanceUntilIdle()

            val exported = viewModel.exportSnapshot()

            assertEquals(snapshot, exported)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun importSnapshot_invalidDataReturnsFailure() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val transfer = FakeLocalDataTransfer()
            val viewModel = SettingsViewModel(
                FakeSettingsRepository(),
                FakeHistoryActions(emptyList()),
                FakeUpdateChecker(ApiResult.NetworkFailure("unused")),
                transfer,
            )
            advanceUntilIdle()

            val result = viewModel.importSnapshot("{not-json")

            assertTrue(result.isFailure)
            assertNull(transfer.imported)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun importSnapshot_successReloadsSettings() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeSettingsRepository()
            val transfer = FakeLocalDataTransfer(
                onImport = { snapshot -> repository.applySnapshot(snapshot) },
            )
            val viewModel = SettingsViewModel(
                repository,
                FakeHistoryActions(emptyList()),
                FakeUpdateChecker(ApiResult.NetworkFailure("unused")),
                transfer,
            )
            advanceUntilIdle()
            val snapshot = LocalDataSnapshot(
                settings = PlaybackSettings(
                    autoplayNext = false,
                    resumeEnabled = false,
                    resumeThresholdMs = 9_000,
                ),
                themeMode = ThemeMode.INK,
            )

            val result = viewModel.importSnapshot(LocalDataTransferCodec.encode(snapshot))

            assertTrue(result.isSuccess)
            assertEquals(snapshot, transfer.imported)
            val state = viewModel.state.value as SettingsUiState.Success
            assertFalse(state.settings.autoplayNext)
            assertEquals(ThemeMode.INK, state.themeMode)
            assertEquals("导入完成", state.localDataMessage)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun checkForUpdate_throwingChecker_setsErrorState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val viewModel = SettingsViewModel(
                FakeSettingsRepository(serverUrl = "https://tv.example.com"),
                FakeHistoryActions(emptyList()),
                ThrowingUpdateChecker(),
                FakeLocalDataTransfer(),
            )
            advanceUntilIdle()

            viewModel.checkForUpdate()
            advanceUntilIdle()

            val success = viewModel.state.value as SettingsUiState.Success
            assertTrue(success.updateState is UpdateCheckState.Error)
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun source(): SourceConfig = SourceConfig(
        id = "source",
        name = "测试源",
        url = "https://source.example.com/api.php/provide/vod",
    )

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
        private var showLiveTab: Boolean = false,
    ) : SettingsRepository {
        var cookieCleared = false
        var sourcesCleared = false
        var profile: ServerProfile? = null
        var sourceCount = 0
        var liveSourceCount = 0

        fun applySnapshot(snapshot: LocalDataSnapshot) {
            settings = snapshot.settings
            themeMode = snapshot.themeMode
            showLiveTab = snapshot.showLiveTab
        }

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

        override suspend fun currentShowLiveTab(): Boolean = showLiveTab

        override suspend fun setShowLiveTab(enabled: Boolean) {
            showLiveTab = enabled
        }

        override suspend fun logout() {
            cookieCleared = true
            sourcesCleared = true
            serverUrl = ""
        }
    }

    private class FakeLocalDataTransfer(
        private val snapshot: LocalDataSnapshot = LocalDataSnapshot(),
        private val onImport: (suspend (LocalDataSnapshot) -> Unit)? = null,
    ) : LocalDataTransfer {
        var imported: LocalDataSnapshot? = null

        override suspend fun export(): LocalDataSnapshot = snapshot

        override suspend fun import(snapshot: LocalDataSnapshot) {
            imported = snapshot
            onImport?.invoke(snapshot)
        }
    }

    private class ThrowingUpdateChecker : UpdateChecker {
        override suspend fun latest(): ApiResult<UpdateInfo> =
            throw java.io.IOException("disconnected")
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

        override suspend fun replace(entries: List<HistoryEntry>) {
            state.value = entries
        }

        override suspend fun progress(): Map<String, Long> = emptyMap()

        override suspend fun replaceProgress(values: Map<String, Long>) = Unit
    }
}
