package com.cyj4215.libretvmobile.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyj4215.libretvmobile.BuildConfig
import com.cyj4215.libretvmobile.data.diagnostics.DiagnosticReportFactory
import com.cyj4215.libretvmobile.data.local.HistoryActions
import com.cyj4215.libretvmobile.data.local.PlaybackSettings
import com.cyj4215.libretvmobile.data.local.ServerProfile
import com.cyj4215.libretvmobile.data.local.ThemeMode
import com.cyj4215.libretvmobile.data.repository.SettingsRepository
import com.cyj4215.libretvmobile.data.transfer.LocalDataSnapshot
import com.cyj4215.libretvmobile.data.transfer.LocalDataTransfer
import com.cyj4215.libretvmobile.data.transfer.LocalDataTransferCodec
import com.cyj4215.libretvmobile.data.update.UpdateCheckState
import com.cyj4215.libretvmobile.data.update.UpdateChecker
import com.cyj4215.libretvmobile.data.update.VersionComparator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

sealed interface SettingsUiState {
    data object Loading : SettingsUiState
    data class Success(
        val serverUrl: String,
        val settings: PlaybackSettings,
        val historyCount: Int,
        val themeMode: ThemeMode,
        val serverProfile: ServerProfile? = null,
        val sourceCount: Int = 0,
        val liveSourceCount: Int = 0,
        val localDataMessage: String? = null,
        val localDataError: Boolean = false,
        val updateState: UpdateCheckState = UpdateCheckState.Idle,
        val showLiveTab: Boolean = false,
    ) : SettingsUiState
    data class Error(val message: String) : SettingsUiState
}

class SettingsViewModel(
    private val repository: SettingsRepository,
    private val historyStore: HistoryActions,
    private val updateChecker: UpdateChecker,
    private val transfer: LocalDataTransfer,
) : ViewModel() {
    private val _state = MutableStateFlow<SettingsUiState>(SettingsUiState.Loading)
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch { reload() }
    }

    fun retry() {
        viewModelScope.launch { reload() }
    }

    fun setAutoplayNext(enabled: Boolean) {
        viewModelScope.launch {
            val settings = repository.currentPlaybackSettings()
            repository.updatePlaybackSettings(settings.copy(autoplayNext = enabled))
            reload()
        }
    }

    fun setResumeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            val settings = repository.currentPlaybackSettings()
            repository.updatePlaybackSettings(settings.copy(resumeEnabled = enabled))
            reload()
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            repository.setThemeMode(mode)
            reload()
        }
    }

    fun setShowLiveTab(enabled: Boolean) {
        viewModelScope.launch {
            repository.setShowLiveTab(enabled)
            reload()
        }
    }

    fun logout() {
        viewModelScope.launch {
            repository.logout()
            reload()
        }
    }

    fun checkForUpdate() {
        val current = _state.value as? SettingsUiState.Success ?: return
        if (current.updateState is UpdateCheckState.Checking) return
        _state.value = current.copy(updateState = UpdateCheckState.Checking)
        viewModelScope.launch {
            val result = runCatching { updateChecker.latest() }.getOrElse { error ->
                com.cyj4215.libretvmobile.data.api.ApiResult.NetworkFailure(
                    error.message ?: "检查更新失败",
                )
            }
            val state = when (result) {
                is com.cyj4215.libretvmobile.data.api.ApiResult.Success -> {
                    val info = result.value
                    if (VersionComparator.isNewer(info.latestVersion, BuildConfig.VERSION_NAME)) {
                        UpdateCheckState.Available(info)
                    } else {
                        UpdateCheckState.UpToDate
                    }
                }
                is com.cyj4215.libretvmobile.data.api.ApiResult.HttpFailure ->
                    UpdateCheckState.Error(result.message)
                is com.cyj4215.libretvmobile.data.api.ApiResult.NetworkFailure ->
                    UpdateCheckState.Error(result.message)
                is com.cyj4215.libretvmobile.data.api.ApiResult.ParseFailure ->
                    UpdateCheckState.Error(result.message)
            }
            val latest = _state.value as? SettingsUiState.Success ?: return@launch
            _state.value = latest.copy(updateState = state)
        }
    }

    suspend fun exportSnapshot(): LocalDataSnapshot = transfer.export()

    suspend fun importSnapshot(raw: String): Result<Unit> {
        val result = LocalDataTransferCodec.decode(raw).mapCatching { snapshot ->
            transfer.import(snapshot)
            reload()
        }
        val success = _state.value as? SettingsUiState.Success
        if (success != null) {
            val message = if (result.isSuccess) {
                "导入完成"
            } else {
                "导入失败：${result.exceptionOrNull()?.message ?: "未知错误"}"
            }
            _state.value = success.copy(
                localDataMessage = message,
                localDataError = result.isFailure,
            )
        }
        return result
    }

    fun diagnosticsText(): String? {
        val success = _state.value as? SettingsUiState.Success ?: return null
        return runCatching {
            DiagnosticReportFactory.toShareText(
                DiagnosticReportFactory.create(
                    appVersion = BuildConfig.VERSION_NAME,
                    serverOrigin = success.serverUrl,
                    serverProfile = success.serverProfile,
                    sourceCount = success.sourceCount,
                    liveSourceCount = success.liveSourceCount,
                ),
            )
        }.getOrNull()
    }

    private suspend fun reload() {
        _state.value = runCatching {
            SettingsUiState.Success(
                serverUrl = repository.currentServerUrl(),
                settings = repository.currentPlaybackSettings(),
                historyCount = historyStore.history.first().size,
                themeMode = repository.currentThemeMode(),
                serverProfile = repository.currentServerProfile(),
                sourceCount = repository.currentSourceCount(),
                liveSourceCount = repository.currentLiveSourceCount(),
                showLiveTab = repository.currentShowLiveTab(),
            )
        }.getOrElse { SettingsUiState.Error(it.message ?: "读取设置失败") }
    }
}
