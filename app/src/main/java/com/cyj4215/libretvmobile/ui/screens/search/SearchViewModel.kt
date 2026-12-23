package com.cyj4215.libretvmobile.ui.screens.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.SearchFailure
import com.cyj4215.libretvmobile.data.api.SearchItem
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.local.RecentSearchActions
import com.cyj4215.libretvmobile.data.repository.SearchRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

sealed interface SearchUiState {
    data class Idle(val recentQueries: List<String> = emptyList()) : SearchUiState
    data object Loading : SearchUiState
    data object NoSources : SearchUiState
    data class Success(
        val groups: List<SearchGroup>,
        val failedSources: Int,
        val failures: List<SearchFailure> = emptyList(),
        val retrying: Boolean = false,
        val retryError: String? = null,
    ) : SearchUiState {
        val movieCount: Int get() = groups.size

        val sourceCount: Int get() = groups
            .flatMap { it.sources }
            .map { it.sourceKey.ifBlank { it.sourceName } }
            .distinct()
            .size
    }
    data class Error(val message: String) : SearchUiState
}

class SearchViewModel(
    private val repository: SearchRepository,
    private val recentSearchStore: RecentSearchActions,
) : ViewModel() {
    private val _state = MutableStateFlow<SearchUiState>(SearchUiState.Idle())
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    private var lastQuery = ""
    private var searchJob: Job? = null
    private var generation = 0
    private var recentQueries: List<String> = emptyList()

    init {
        viewModelScope.launch {
            recentSearchStore.queries.collect { queries ->
                recentQueries = queries
                val current = _state.value
                if (current is SearchUiState.Idle) _state.value = SearchUiState.Idle(queries)
            }
        }
    }

    fun search(query: String) {
        val trimmed = query.trim()
        lastQuery = trimmed
        searchJob?.cancel()
        val requestGeneration = ++generation
        if (trimmed.isEmpty()) {
            _state.value = SearchUiState.Idle(recentQueries)
            return
        }
        recordQuery(trimmed)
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
                    failures = result.value.failures,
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

    fun clearQuery() {
        lastQuery = ""
        searchJob?.cancel()
        searchJob = null
        generation++
        _state.value = SearchUiState.Idle(recentQueries)
    }

    fun retryFailedSources() {
        val current = _state.value as? SearchUiState.Success ?: return
        if (current.retrying || current.failures.isEmpty() || lastQuery.isBlank()) return
        val requestGeneration = generation
        val query = lastQuery
        _state.value = current.copy(retrying = true, retryError = null)
        viewModelScope.launch {
            val targets = repository.enabledSources().filter { source ->
                current.failures.any { failure -> failure.matches(source) }
            }
            if (targets.isEmpty()) {
                if (requestGeneration == generation) {
                    _state.value = current.copy(
                        retrying = false,
                        retryError = "没有可重试的片源，请刷新片源列表",
                    )
                }
                return@launch
            }
            when (val result = repository.search(query, targets)) {
                is ApiResult.Success -> {
                    if (requestGeneration != generation) return@launch
                    val mergedItems = (current.groups.flatMap { it.sources } + result.value.items)
                        .distinctBy { it.mergeKey() }
                    val remainingFailures = (
                        current.failures.filterNot { failure ->
                            targets.any { source -> failure.matches(source) }
                        } + result.value.failures
                        )
                        .distinctBy { "${it.sourceKey}|${it.sourceName}" }
                    _state.value = SearchUiState.Success(
                        groups = SearchGrouping.group(mergedItems),
                        failedSources = remainingFailures.size,
                        failures = remainingFailures,
                    )
                }
                else -> {
                    if (requestGeneration != generation) return@launch
                    _state.value = current.copy(retrying = false, retryError = result.message())
                }
            }
        }
    }

    fun recordQuery(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch { recentSearchStore.record(trimmed) }
    }

    fun removeRecentQuery(query: String) {
        viewModelScope.launch { recentSearchStore.remove(query) }
    }

    fun clearRecentQueries() {
        viewModelScope.launch { recentSearchStore.clear() }
    }

    private fun SearchFailure.matches(source: SourceConfig): Boolean =
        (sourceKey.isNotBlank() && sourceKey == source.key) ||
            (sourceName.isNotBlank() && sourceName == source.name)

    private fun SearchItem.mergeKey(): String =
        "${sourceKey.ifBlank { sourceName }}|$vodId"

    private fun ApiResult<*>.message(): String = when (this) {
        is ApiResult.HttpFailure -> message
        is ApiResult.NetworkFailure -> message
        is ApiResult.ParseFailure -> message
        is ApiResult.Success -> ""
    }
}
