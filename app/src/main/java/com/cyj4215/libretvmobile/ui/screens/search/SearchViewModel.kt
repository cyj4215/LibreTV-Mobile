package com.cyj4215.libretvmobile.ui.screens.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.repository.SearchRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface SearchUiState {
    data object Idle : SearchUiState
    data object Loading : SearchUiState
    data object NoSources : SearchUiState
    data class Success(
        val groups: List<SearchGroup>,
        val failedSources: Int,
    ) : SearchUiState
    data class Error(val message: String) : SearchUiState
}

class SearchViewModel(
    private val repository: SearchRepository,
) : ViewModel() {
    private val _state = MutableStateFlow<SearchUiState>(SearchUiState.Idle)
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    private var lastQuery = ""
    private var searchJob: Job? = null
    private var generation = 0

    fun search(query: String) {
        val trimmed = query.trim()
        lastQuery = trimmed
        searchJob?.cancel()
        val requestGeneration = ++generation
        if (trimmed.isEmpty()) {
            _state.value = SearchUiState.Idle
            return
        }
        searchJob = viewModelScope.launch {
            if (!repository.hasEnabledSources()) {
                if (requestGeneration == generation) _state.value = SearchUiState.NoSources
                return@launch
            }
            if (requestGeneration != generation) return@launch
            _state.value = SearchUiState.Loading
            val result = repository.search(trimmed)
            if (requestGeneration != generation) return@launch
            _state.value = when (result) {
                is ApiResult.Success -> SearchUiState.Success(
                    groups = SearchGrouping.group(result.value.items),
                    failedSources = result.value.failedSources,
                )
                is ApiResult.HttpFailure -> SearchUiState.Error(result.message)
                is ApiResult.NetworkFailure -> SearchUiState.Error(result.message)
                is ApiResult.ParseFailure -> SearchUiState.Error(result.message)
            }
        }
    }

    fun retry() {
        if (lastQuery.isNotBlank()) search(lastQuery)
    }
}
