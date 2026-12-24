package com.cyj4215.libretvmobile.ui.screens.anime

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyj4215.libretvmobile.data.api.AnimeDetail
import com.cyj4215.libretvmobile.data.api.AnimeSummary
import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.repository.AnimeRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AnimeDetailUiState(
    val summary: AnimeSummary,
    val detail: AnimeDetail? = null,
    val loading: Boolean = true,
    val error: String? = null,
)

class AnimeDetailViewModel(
    initial: AnimeSummary,
    private val animeRepository: AnimeRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(AnimeDetailUiState(summary = initial))
    val state: StateFlow<AnimeDetailUiState> = _state.asStateFlow()

    private var loadJob: Job? = null
    private var generation = 0

    init {
        load(force = false)
    }

    fun retry() = load(force = true)

    private fun load(force: Boolean) {
        loadJob?.cancel()
        val requestGeneration = ++generation
        _state.update { it.copy(loading = true, error = null) }
        loadJob = viewModelScope.launch {
            when (val result = animeRepository.subject(_state.value.summary.id, force = force)) {
                is ApiResult.Success -> {
                    if (requestGeneration != generation) return@launch
                    _state.update { it.copy(detail = result.value, loading = false, error = null) }
                }
                is ApiResult.HttpFailure -> fail(
                    requestGeneration = requestGeneration,
                    message = if (result.code == 404) "番剧资料不存在或已下架" else result.message,
                )
                is ApiResult.NetworkFailure -> fail(requestGeneration, result.message)
                is ApiResult.ParseFailure -> fail(requestGeneration, result.message)
            }
        }
    }

    private fun fail(requestGeneration: Int, message: String) {
        if (requestGeneration != generation) return
        _state.update { it.copy(loading = false, error = message) }
    }
}
