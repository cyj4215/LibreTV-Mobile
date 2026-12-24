package com.cyj4215.libretvmobile.ui.screens.anime

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyj4215.libretvmobile.data.api.AnimeCalendarDay
import com.cyj4215.libretvmobile.data.api.AnimeSummary
import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.repository.AnimeRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

sealed interface AnimeCalendarSelection {
    data object Today : AnimeCalendarSelection
    data class Weekday(val weekday: Int) : AnimeCalendarSelection
    data object All : AnimeCalendarSelection
}

data class AnimeZoneUiState(
    val days: List<AnimeCalendarDay> = emptyList(),
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val error: String? = null,
    val stale: Boolean = false,
    val selection: AnimeCalendarSelection = AnimeCalendarSelection.Today,
    val todayWeekday: Int = 1,
    val seasonLabel: String = "",
    val visibleItems: List<AnimeSummary> = emptyList(),
    val sectionTitle: String = "",
)

class AnimeZoneViewModel(
    private val animeRepository: AnimeRepository,
    private val today: () -> LocalDate = { LocalDate.now() },
) : ViewModel() {
    private val _state = MutableStateFlow(AnimeZoneUiState())
    val state: StateFlow<AnimeZoneUiState> = _state.asStateFlow()

    private var loadJob: Job? = null
    private var generation = 0

    init {
        val date = today()
        val weekday = AnimeFormat.todayWeekday(date)
        val season = AnimeFormat.seasonLabel(date)
        _state.update { it.copy(todayWeekday = weekday, seasonLabel = season) }
        applySelection(AnimeCalendarSelection.Today)
        load(force = false)
    }

    fun refresh() = load(force = true)

    fun retry() = load(force = true)

    fun select(selection: AnimeCalendarSelection) {
        if (_state.value.selection == selection) return
        _state.update { it.copy(selection = selection) }
        applySelection(selection)
    }

    private fun load(force: Boolean) {
        loadJob?.cancel()
        val requestGeneration = ++generation
        val hasData = _state.value.days.isNotEmpty()
        _state.update {
            it.copy(
                loading = !hasData,
                refreshing = hasData,
                error = null,
                stale = false,
            )
        }
        loadJob = viewModelScope.launch {
            when (val result = animeRepository.calendar(force = force)) {
                is ApiResult.Success -> {
                    if (requestGeneration != generation) return@launch
                    _state.update { current ->
                        current.copy(
                            days = result.value,
                            loading = false,
                            refreshing = false,
                            error = null,
                            stale = false,
                        )
                    }
                    applySelection(_state.value.selection)
                }
                is ApiResult.HttpFailure -> fail(requestGeneration, result.message)
                is ApiResult.NetworkFailure -> fail(requestGeneration, result.message)
                is ApiResult.ParseFailure -> fail(requestGeneration, result.message)
            }
        }
    }

    private fun fail(requestGeneration: Int, message: String) {
        if (requestGeneration != generation) return
        _state.update { current ->
            current.copy(
                loading = false,
                refreshing = false,
                error = message,
                stale = current.days.isNotEmpty(),
            )
        }
    }

    private fun applySelection(selection: AnimeCalendarSelection) {
        _state.update { current ->
            current.copy(
                selection = selection,
                visibleItems = visibleItems(current.days, selection, current.todayWeekday),
                sectionTitle = sectionTitle(selection, current.todayWeekday),
            )
        }
    }

    private fun visibleItems(
        days: List<AnimeCalendarDay>,
        selection: AnimeCalendarSelection,
        todayWeekday: Int,
    ): List<AnimeSummary> = when (selection) {
        AnimeCalendarSelection.Today -> itemsForWeekday(days, todayWeekday)
        is AnimeCalendarSelection.Weekday -> itemsForWeekday(days, selection.weekday)
        AnimeCalendarSelection.All -> allSortedByScore(days)
    }

    private fun itemsForWeekday(days: List<AnimeCalendarDay>, weekday: Int): List<AnimeSummary> =
        days.firstOrNull { it.weekday == weekday }?.items.orEmpty().distinctBy { it.id }

    private fun allSortedByScore(days: List<AnimeCalendarDay>): List<AnimeSummary> =
        days.flatMap { it.items }
            .distinctBy { it.id }
            .sortedWith(
                compareByDescending<AnimeSummary> { it.score?.toDoubleOrNull() != null }
                    .thenByDescending { it.score?.toDoubleOrNull() ?: 0.0 },
            )

    private fun sectionTitle(selection: AnimeCalendarSelection, todayWeekday: Int): String = when (selection) {
        AnimeCalendarSelection.Today -> "今天更新 · ${AnimeFormat.weekdayLabel(todayWeekday)}"
        is AnimeCalendarSelection.Weekday -> "${AnimeFormat.weekdayLabel(selection.weekday)}放送"
        AnimeCalendarSelection.All -> "本季全部 · 按评分"
    }
}
