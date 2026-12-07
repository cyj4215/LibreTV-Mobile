package com.cyj4215.libretvmobile.ui.screens.sources

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.repository.SourcesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface SourcesUiState {
    data object Loading : SourcesUiState
    data class Success(
        val sources: List<SourceConfig>,
        val warning: String? = null,
    ) : SourcesUiState
    data class Error(val message: String) : SourcesUiState
}

class SourcesViewModel(
    private val repository: SourcesRepository,
) : ViewModel() {
    private val _state = MutableStateFlow<SourcesUiState>(SourcesUiState.Loading)
    val state: StateFlow<SourcesUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch { loadCurrent() }
    }

    fun refresh() {
        viewModelScope.launch {
            _state.value = SourcesUiState.Loading
            when (val result = repository.refreshSourcesFromServer()) {
                is ApiResult.Success -> loadCurrent()
                else -> {
                    val existing = repository.currentSources()
                    _state.value = if (existing.isEmpty()) {
                        SourcesUiState.Error(result.message())
                    } else {
                        SourcesUiState.Success(existing, warning = result.message())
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

    fun addManual(name: String, url: String, detail: String) {
        if (url.isBlank()) {
            _state.value = SourcesUiState.Error("片源 API 地址不能为空")
            return
        }
        viewModelScope.launch {
            repository.addManualSource(name, url, detail)
            loadCurrent()
        }
    }

    private suspend fun loadCurrent() {
        _state.value = SourcesUiState.Success(repository.currentSources())
    }

    private fun ApiResult<*>.message(): String = when (this) {
        is ApiResult.HttpFailure -> message
        is ApiResult.NetworkFailure -> message
        is ApiResult.ParseFailure -> message
        is ApiResult.Success -> ""
    }
}
