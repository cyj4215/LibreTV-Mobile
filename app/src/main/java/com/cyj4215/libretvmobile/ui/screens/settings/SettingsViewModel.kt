package com.cyj4215.libretvmobile.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyj4215.libretvmobile.data.local.HistoryActions
import com.cyj4215.libretvmobile.data.local.PlaybackSettings
import com.cyj4215.libretvmobile.data.local.ServerProfile
import com.cyj4215.libretvmobile.data.local.ThemeMode
import com.cyj4215.libretvmobile.data.repository.SettingsRepository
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
    ) : SettingsUiState
    data class Error(val message: String) : SettingsUiState
}

class SettingsViewModel(
    private val repository: SettingsRepository,
    private val historyStore: HistoryActions,
) : ViewModel() {
    private val _state = MutableStateFlow<SettingsUiState>(SettingsUiState.Loading)
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    init {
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

    fun clearHistory() {
        viewModelScope.launch {
            historyStore.clearHistory()
            reload()
        }
    }

    fun logout() {
        viewModelScope.launch {
            repository.logout()
            reload()
        }
    }

    private suspend fun reload() {
        _state.value = runCatching {
            SettingsUiState.Success(
                serverUrl = repository.currentServerUrl(),
                settings = repository.currentPlaybackSettings(),
                historyCount = historyStore.history.first().size,
                themeMode = repository.currentThemeMode(),
                serverProfile = repository.currentServerProfile(),
            )
        }.getOrElse { SettingsUiState.Error(it.message ?: "读取设置失败") }
    }
}
