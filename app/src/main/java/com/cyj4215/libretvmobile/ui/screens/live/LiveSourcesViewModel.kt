package com.cyj4215.libretvmobile.ui.screens.live

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.LiveSourceConfig
import com.cyj4215.libretvmobile.data.repository.LiveRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface LiveSourcesUiState {
    data object Loading : LiveSourcesUiState
    data class Success(
        val sources: List<LiveSourceConfig>,
        val warning: String? = null,
    ) : LiveSourcesUiState
    data class Error(val message: String) : LiveSourcesUiState
}

class LiveSourcesViewModel(
    private val repository: LiveRepository,
) : ViewModel() {
    private val _state = MutableStateFlow<LiveSourcesUiState>(LiveSourcesUiState.Loading)
    val state: StateFlow<LiveSourcesUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch { loadCurrent() }
    }

    fun refresh() {
        viewModelScope.launch {
            _state.value = LiveSourcesUiState.Loading
            when (val result = repository.refreshSourcesFromServer()) {
                is ApiResult.Success -> loadCurrent()
                else -> {
                    val existing = repository.currentSources()
                    _state.value = if (existing.isEmpty()) {
                        LiveSourcesUiState.Error(result.message())
                    } else {
                        LiveSourcesUiState.Success(existing, warning = result.message())
                    }
                }
            }
        }
    }

    fun toggle(id: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.setSourceEnabled(id, enabled)
            loadCurrent()
        }
    }

    fun addManual(name: String, url: String, epg: String?) {
        if (url.isBlank()) {
            _state.value = LiveSourcesUiState.Error("直播源地址不能为空")
            return
        }
        viewModelScope.launch {
            repository.addManualSource(
                name = name.trim(),
                url = url.trim(),
                epg = epg?.trim()?.takeIf(String::isNotEmpty),
            )
            loadCurrent()
        }
    }

    fun updateManual(id: String, name: String, url: String, epg: String?) {
        if (url.isBlank()) {
            showWarning("直播源地址不能为空")
            return
        }
        viewModelScope.launch {
            val warning = runCatching {
                repository.updateManualSource(
                    id = id,
                    name = name.trim(),
                    url = url.trim(),
                    epg = epg?.trim()?.takeIf(String::isNotEmpty),
                )
            }.exceptionOrNull()?.message
            loadCurrent(warning = warning)
        }
    }

    fun deleteManual(id: String) {
        viewModelScope.launch {
            val warning = runCatching { repository.deleteManualSource(id) }
                .exceptionOrNull()?.message
            loadCurrent(warning = warning)
        }
    }

    fun deleteDirect(id: String) {
        viewModelScope.launch {
            val warning = runCatching { repository.deleteDirectSource(id) }
                .exceptionOrNull()?.message
            loadCurrent(warning = warning)
        }
    }

    private fun showWarning(message: String) {
        val current = _state.value as? LiveSourcesUiState.Success ?: return
        _state.value = current.copy(warning = message)
    }

    private suspend fun loadCurrent(warning: String? = null) {
        _state.value = LiveSourcesUiState.Success(
            sources = repository.currentSources(),
            warning = warning,
        )
    }

    private fun ApiResult<*>.message(): String = when (this) {
        is ApiResult.HttpFailure -> message
        is ApiResult.NetworkFailure -> message
        is ApiResult.ParseFailure -> message
        is ApiResult.Success -> ""
    }
}
