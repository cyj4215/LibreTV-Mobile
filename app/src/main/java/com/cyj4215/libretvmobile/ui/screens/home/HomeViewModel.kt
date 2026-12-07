package com.cyj4215.libretvmobile.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.DiscoverCatalog
import com.cyj4215.libretvmobile.data.api.ImageMode
import com.cyj4215.libretvmobile.data.api.RecommendItem
import com.cyj4215.libretvmobile.data.api.RecommendPreference
import com.cyj4215.libretvmobile.data.api.RecommendSource
import com.cyj4215.libretvmobile.data.local.AppPreferences
import com.cyj4215.libretvmobile.data.local.HistoryActions
import com.cyj4215.libretvmobile.data.local.HistoryEntry
import com.cyj4215.libretvmobile.data.local.WatchlistActions
import com.cyj4215.libretvmobile.data.local.WatchlistEntry
import com.cyj4215.libretvmobile.data.local.progressFraction
import com.cyj4215.libretvmobile.data.repository.DiscoverRepository
import kotlinx.coroutines.Job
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
    val continueWatching: List<HistoryEntry> = emptyList(),
    val watchlist: List<WatchlistEntry> = emptyList(),
    val items: List<RecommendItem> = emptyList(),
    val loading: Boolean = true,
    val loadingMore: Boolean = false,
    val error: String? = null,
    val loadMoreError: String? = null,
    val empty: Boolean = false,
    val hasMore: Boolean = false,
    val endReached: Boolean = false,
    val serverBaseUrl: String = "",
    val imageMode: ImageMode = ImageMode.DIRECT,
)

class HomeViewModel(
    private val discoverRepository: DiscoverRepository,
    historyStore: HistoryActions,
    private val preferences: AppPreferences,
    watchlistStore: WatchlistActions,
) : ViewModel() {
    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    private val loadedKeys = linkedSetOf<String>()
    private var nextPageStart = 0
    private var loadJob: Job? = null

    init {
        historyStore.history
            .onEach { history ->
                _state.update {
                    it.copy(
                        recentHistory = history,
                        continueWatching = continueWatching(history),
                    )
                }
            }
            .launchIn(viewModelScope)
        watchlistStore.entries
            .onEach { entries ->
                _state.update { it.copy(watchlist = entries.take(MAX_WATCHLIST)) }
            }
            .launchIn(viewModelScope)
        viewModelScope.launch { loadInitial() }
    }

    private fun continueWatching(history: List<HistoryEntry>): List<HistoryEntry> =
        history
            .filter { entry ->
                entry.positionMs > 5_000 &&
                    entry.durationMs > 0 &&
                    entry.progressFraction() < 0.95f
            }
            .sortedByDescending(HistoryEntry::updatedAt)
            .take(MAX_CONTINUE_WATCHING)

    fun refresh() {
        reload(_state.value.preference, persist = false)
    }

    fun selectPreference(preference: RecommendPreference) {
        reload(DiscoverCatalog.normalize(preference), persist = true)
    }

    fun setDoubanType(type: String) {
        val preference = _state.value.preference.copy(
            source = RecommendSource.DOUBAN,
            doubanType = type,
        )
        selectPreference(preference)
    }

    fun setDoubanTag(tag: String) {
        val preference = _state.value.preference.copy(
            source = RecommendSource.DOUBAN,
            doubanTag = tag,
        )
        selectPreference(preference)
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
        selectPreference(
            _state.value.preference.copy(
                source = RecommendSource.HOT_LIST,
                hotListId = id,
            ),
        )
    }

    fun loadMore() {
        val snapshot = _state.value
        if (
            snapshot.preference.source != RecommendSource.DOUBAN ||
            snapshot.loading ||
            snapshot.loadingMore ||
            !snapshot.hasMore ||
            snapshot.loadMoreError != null
        ) {
            return
        }

        val preference = snapshot.preference
        val pageStart = nextPageStart
        loadJob?.cancel()
        _state.update { it.copy(loadingMore = true, loadMoreError = null) }
        loadJob = viewModelScope.launch {
            when (val result = discoverRepository.load(preference, pageStart)) {
                is ApiResult.Success -> appendPage(preference, result.value)
                is ApiResult.HttpFailure -> failLoadMore(preference, result.message)
                is ApiResult.NetworkFailure -> failLoadMore(preference, result.message)
                is ApiResult.ParseFailure -> failLoadMore(preference, result.message)
            }
        }
    }

    fun retryLoadMore() {
        if (_state.value.loadMoreError == null) return
        _state.update { it.copy(loadMoreError = null) }
        loadMore()
    }

    private suspend fun loadInitial() {
        val preference = DiscoverCatalog.normalize(discoverRepository.currentPreference())
        val baseUrl = preferences.serverUrl.first()
        val imageMode = preferences.serverDiscoveryDefaults.first()?.imageMode ?: ImageMode.DIRECT
        _state.update {
            it.copy(
                preference = preference,
                serverBaseUrl = baseUrl,
                imageMode = imageMode,
            )
        }
        reload(preference, persist = false)
    }

    private fun reload(preference: RecommendPreference, persist: Boolean) {
        val normalized = DiscoverCatalog.normalize(preference)
        loadJob?.cancel()
        loadedKeys.clear()
        nextPageStart = 0
        _state.update {
            it.copy(
                preference = normalized,
                items = emptyList(),
                loading = true,
                loadingMore = false,
                error = null,
                loadMoreError = null,
                empty = false,
                hasMore = false,
                endReached = false,
            )
        }
        loadJob = viewModelScope.launch {
            if (persist) discoverRepository.setPreference(normalized)
            when (val result = discoverRepository.load(normalized, pageStart = 0)) {
                is ApiResult.Success -> applyFirstPage(normalized, result.value)
                is ApiResult.HttpFailure -> failFirstPage(normalized, result.message)
                is ApiResult.NetworkFailure -> failFirstPage(normalized, result.message)
                is ApiResult.ParseFailure -> failFirstPage(normalized, result.message)
            }
        }
    }

    private fun applyFirstPage(preference: RecommendPreference, items: List<RecommendItem>) {
        if (_state.value.preference != preference) return
        val uniqueItems = items.distinctBy(::keyOf)
        loadedKeys.clear()
        uniqueItems.forEach { loadedKeys += keyOf(it) }
        val paged = preference.source == RecommendSource.DOUBAN
        val hasMore = paged && uniqueItems.isNotEmpty()
        nextPageStart = if (paged) DiscoverCatalog.DOUBAN_PAGE_SIZE else 0
        _state.update {
            it.copy(
                items = uniqueItems,
                loading = false,
                loadingMore = false,
                error = null,
                loadMoreError = null,
                empty = uniqueItems.isEmpty(),
                hasMore = hasMore,
                endReached = paged && uniqueItems.isEmpty(),
            )
        }
    }

    private fun failFirstPage(preference: RecommendPreference, message: String) {
        if (_state.value.preference != preference) return
        _state.update {
            it.copy(
                items = emptyList(),
                loading = false,
                loadingMore = false,
                error = message,
                loadMoreError = null,
                empty = true,
                hasMore = false,
                endReached = false,
            )
        }
    }

    private fun appendPage(preference: RecommendPreference, pageItems: List<RecommendItem>) {
        if (_state.value.preference != preference) return
        val newItems = pageItems.filter { loadedKeys.add(keyOf(it)) }
        val hasNewItems = newItems.isNotEmpty()
        if (pageItems.isNotEmpty() && hasNewItems) {
            nextPageStart += DiscoverCatalog.DOUBAN_PAGE_SIZE
            _state.update {
                it.copy(
                    items = it.items + newItems,
                    loadingMore = false,
                    loadMoreError = null,
                    hasMore = true,
                    endReached = false,
                )
            }
        } else {
            _state.update {
                it.copy(
                    items = it.items + newItems,
                    loadingMore = false,
                    loadMoreError = null,
                    hasMore = false,
                    endReached = true,
                )
            }
        }
    }

    private fun failLoadMore(preference: RecommendPreference, message: String) {
        if (_state.value.preference != preference) return
        _state.update {
            it.copy(
                loadingMore = false,
                loadMoreError = message,
            )
        }
    }

    private fun keyOf(item: RecommendItem): String =
        item.id.trim().ifBlank { item.title.trim() }

    private companion object {
        const val MAX_CONTINUE_WATCHING = 5
        const val MAX_WATCHLIST = 10
    }
}
