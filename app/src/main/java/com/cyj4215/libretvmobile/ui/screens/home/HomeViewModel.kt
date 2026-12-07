package com.cyj4215.libretvmobile.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.ImageMode
import com.cyj4215.libretvmobile.data.api.RecommendItem
import com.cyj4215.libretvmobile.data.api.RecommendPreference
import com.cyj4215.libretvmobile.data.api.RecommendSource
import com.cyj4215.libretvmobile.data.local.AppPreferences
import com.cyj4215.libretvmobile.data.local.HistoryActions
import com.cyj4215.libretvmobile.data.local.HistoryEntry
import com.cyj4215.libretvmobile.data.repository.DiscoverRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val preference: RecommendPreference = RecommendPreference(RecommendSource.HOT_LIST),
    val recentHistory: List<HistoryEntry> = emptyList(),
    val items: List<RecommendItem> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
    val empty: Boolean = false,
    val serverBaseUrl: String = "",
    val imageMode: ImageMode = ImageMode.DIRECT,
)

class HomeViewModel(
    private val discoverRepository: DiscoverRepository,
    historyStore: HistoryActions,
    private val preferences: AppPreferences,
) : ViewModel() {
    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    init {
        historyStore.history
            .onEach { history -> _state.update { it.copy(recentHistory = history) } }
            .launchIn(viewModelScope)
        viewModelScope.launch { loadInitial() }
    }

    fun refresh() {
        val preference = _state.value.preference
        viewModelScope.launch { load(preference) }
    }

    fun selectPreference(preference: RecommendPreference) {
        viewModelScope.launch {
            discoverRepository.setPreference(preference)
            _state.update { it.copy(preference = preference) }
            load(preference)
        }
    }

    fun setDoubanType(type: String) {
        selectPreference(_state.value.preference.copy(source = RecommendSource.DOUBAN, doubanType = type))
    }

    fun setDoubanTag(tag: String) {
        selectPreference(_state.value.preference.copy(source = RecommendSource.DOUBAN, doubanTag = tag))
    }

    fun setBangumiWeekday(weekday: Int?) {
        selectPreference(
            _state.value.preference.copy(
                source = RecommendSource.BANGUMI,
                bangumiWeekday = weekday?.takeIf { it in 1..7 },
            ),
        )
    }

    fun setHotListId(id: String) {
        selectPreference(_state.value.preference.copy(source = RecommendSource.HOT_LIST, hotListId = id))
    }

    private suspend fun loadInitial() {
        val preference = discoverRepository.currentPreference()
        val baseUrl = preferences.serverUrl.first()
        val imageMode = preferences.serverDiscoveryDefaults.first()?.imageMode ?: ImageMode.DIRECT
        _state.update {
            it.copy(
                preference = preference,
                serverBaseUrl = baseUrl,
                imageMode = imageMode,
            )
        }
        load(preference)
    }

    private suspend fun load(preference: RecommendPreference) {
        _state.update { it.copy(loading = true, error = null) }
        when (val result = discoverRepository.load(preference)) {
            is ApiResult.Success -> {
                _state.update {
                    it.copy(
                        items = result.value,
                        loading = false,
                        empty = result.value.isEmpty(),
                        error = null,
                    )
                }
            }
            is ApiResult.HttpFailure -> fail(result.message)
            is ApiResult.NetworkFailure -> fail(result.message)
            is ApiResult.ParseFailure -> fail(result.message)
        }
    }

    private fun fail(message: String) {
        _state.update {
            it.copy(
                loading = false,
                error = message,
                empty = it.items.isEmpty(),
            )
        }
    }
}
