package com.cyj4215.libretvmobile.ui.screens.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyj4215.libretvmobile.data.local.HistoryActions
import com.cyj4215.libretvmobile.data.local.HistoryEntry
import com.cyj4215.libretvmobile.data.local.WatchlistActions
import com.cyj4215.libretvmobile.data.local.WatchlistEntry
import com.cyj4215.libretvmobile.data.local.WatchlistStatus
import com.cyj4215.libretvmobile.data.local.progressFraction
import com.cyj4215.libretvmobile.data.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProfileUiState(
    val serverUrl: String = "",
    val serverVersion: String? = null,
    val continueWatching: List<HistoryEntry> = emptyList(),
    val history: List<HistoryEntry> = emptyList(),
    val watchlist: List<WatchlistEntry> = emptyList(),
    val showLiveTab: Boolean = false,
    val loading: Boolean = true,
    val error: String? = null,
)

class ProfileViewModel(
    private val historyStore: HistoryActions,
    private val watchlistStore: WatchlistActions,
    private val settings: SettingsRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(ProfileUiState())
    val state: StateFlow<ProfileUiState> = _state.asStateFlow()

    init {
        historyStore.history
            .onEach { history ->
                _state.update {
                    it.copy(
                        history = history,
                        continueWatching = continueWatching(history),
                        loading = false,
                    )
                }
            }
            .launchIn(viewModelScope)
        watchlistStore.entries
            .onEach { entries ->
                _state.update { it.copy(watchlist = entries) }
            }
            .launchIn(viewModelScope)
        viewModelScope.launch { loadServerInfo() }
        viewModelScope.launch { loadShowLiveTab() }
    }

    fun removeHistory(entry: HistoryEntry) {
        viewModelScope.launch { historyStore.remove(entry) }
    }

    fun clearHistory() {
        viewModelScope.launch { historyStore.clearHistory() }
    }

    fun setWatchlistStatus(id: String, status: WatchlistStatus) {
        viewModelScope.launch { watchlistStore.setStatus(id, status) }
    }

    fun removeWatchlist(id: String) {
        viewModelScope.launch { watchlistStore.remove(id) }
    }

    fun setShowLiveTab(enabled: Boolean) {
        _state.update { it.copy(showLiveTab = enabled) }
        viewModelScope.launch {
            runCatching { settings.setShowLiveTab(enabled) }
                .onFailure {
                    _state.update { current -> current.copy(showLiveTab = !enabled) }
                }
        }
    }

    fun refresh() {
        viewModelScope.launch { loadServerInfo() }
        viewModelScope.launch { loadShowLiveTab() }
    }

    private suspend fun loadServerInfo() {
        runCatching { settings.currentServerUrl() to settings.currentServerProfile() }
            .onSuccess { (url, profile) ->
                _state.update {
                    it.copy(
                        serverUrl = url,
                        serverVersion = profile?.version,
                        error = null,
                    )
                }
            }
            .onFailure { error ->
                _state.update { it.copy(error = error.message ?: "读取服务器信息失败") }
            }
    }

    private suspend fun loadShowLiveTab() {
        runCatching { settings.currentShowLiveTab() }
            .onSuccess { enabled ->
                _state.update { it.copy(showLiveTab = enabled) }
            }
    }

    private fun continueWatching(history: List<HistoryEntry>): List<HistoryEntry> =
        history
            .filter { entry ->
                entry.positionMs > RESUME_THRESHOLD_MS &&
                    entry.durationMs > 0 &&
                    entry.progressFraction() < 0.95f
            }
            .sortedByDescending(HistoryEntry::updatedAt)
            .take(MAX_CONTINUE_WATCHING)

    private companion object {
        const val MAX_CONTINUE_WATCHING = 10
        const val RESUME_THRESHOLD_MS = 5_000L
    }
}
