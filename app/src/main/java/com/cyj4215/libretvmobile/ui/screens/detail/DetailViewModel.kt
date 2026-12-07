package com.cyj4215.libretvmobile.ui.screens.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.SearchItem
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.data.api.UrlNormalizer
import com.cyj4215.libretvmobile.data.api.VideoDetail
import com.cyj4215.libretvmobile.data.local.WatchlistActions
import com.cyj4215.libretvmobile.data.local.WatchlistEntry
import com.cyj4215.libretvmobile.data.local.WatchlistStatus
import com.cyj4215.libretvmobile.data.repository.DetailRepository
import com.cyj4215.libretvmobile.player.PlaybackRequest
import com.cyj4215.libretvmobile.ui.screens.search.SearchGrouping
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface DetailUiState {
    data object Loading : DetailUiState
    data class Success(
        val detail: VideoDetail,
        val currentItem: SearchItem,
        val alternatives: List<SearchItem>,
        val switchingSource: Boolean = false,
        val sourceError: String? = null,
        val alternativesLoading: Boolean = false,
        val alternativesError: String? = null,
        val watchlistMessage: String? = null,
    ) : DetailUiState
    data class Error(val message: String) : DetailUiState
}

class DetailViewModel(
    private val initialItem: SearchItem,
    private val repository: DetailRepository,
    private val watchlistStore: WatchlistActions,
) : ViewModel() {
    private val _state = MutableStateFlow<DetailUiState>(DetailUiState.Loading)
    val state: StateFlow<DetailUiState> = _state.asStateFlow()

    private var activeItem: SearchItem = initialItem
    private var alternativesJob: Job? = null
    private var switchJob: Job? = null
    private var failedSourceItem: SearchItem? = null

    init {
        load(initialItem, refreshAlternatives = true)
    }

    fun switchSource(item: SearchItem) {
        val current = _state.value as? DetailUiState.Success
        if (current == null) {
            load(item, refreshAlternatives = true)
            return
        }
        if (current.switchingSource) return

        val previousItem = current.currentItem
        _state.value = current.copy(switchingSource = true, sourceError = null)
        switchJob = viewModelScope.launch {
            when (val result = repository.detail(item)) {
                is ApiResult.Success -> {
                    if (result.value.episodes.isEmpty()) {
                        restoreFailedSwitch(previousItem, item, "该来源没有可播放剧集")
                        return@launch
                    }
                    // load() cancels this job, so a superseded switch cannot normally get here;
                    // keep the guard as a safety net for future state writers.
                    val latest = _state.value as? DetailUiState.Success ?: return@launch
                    if (!latest.isCurrentSwitch(previousItem)) return@launch

                    activeItem = item
                    failedSourceItem = null
                    _state.value = DetailUiState.Success(
                        detail = result.value,
                        currentItem = item,
                        alternatives = mergeAlternatives(
                            previousItem = previousItem,
                            existing = current.alternatives,
                            currentItem = item,
                        ),
                        alternativesLoading = true,
                    )
                    startAlternativesLoad(item)
                }
                is ApiResult.HttpFailure -> restoreFailedSwitch(previousItem, item, result.message)
                is ApiResult.NetworkFailure -> restoreFailedSwitch(previousItem, item, result.message)
                is ApiResult.ParseFailure -> restoreFailedSwitch(previousItem, item, result.message)
            }
        }
    }

    fun findAlternatives() {
        val success = _state.value as? DetailUiState.Success ?: return
        _state.value = success.copy(alternativesLoading = true, alternativesError = null)
        startAlternativesLoad(success.currentItem)
    }

    fun retrySourceSwitch() {
        val failedItem = failedSourceItem ?: return
        switchSource(failedItem)
    }

    fun dismissSourceError() {
        val success = _state.value as? DetailUiState.Success ?: return
        failedSourceItem = null
        _state.value = success.copy(sourceError = null)
    }

    fun retry() {
        val current = (_state.value as? DetailUiState.Success)?.currentItem ?: activeItem
        failedSourceItem = null
        load(current, refreshAlternatives = true)
    }

    fun addToWatchlist(status: WatchlistStatus) {
        val current = _state.value as? DetailUiState.Success ?: return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val source = repository.resolveSource(current.currentItem)
            val entry = WatchlistEntry(
                id = watchlistId(
                    sourceId = source?.id,
                    vodId = current.currentItem.vodId,
                    title = current.detail.info.title.ifBlank { current.currentItem.name },
                ),
                title = current.detail.info.title.ifBlank { current.currentItem.name },
                cover = current.detail.info.cover.ifBlank { current.currentItem.pic },
                year = current.detail.info.year.ifBlank { current.currentItem.year },
                sourceId = source?.id,
                vodId = current.currentItem.vodId.takeIf { source != null },
                status = status,
                addedAt = now,
                updatedAt = now,
            )
            watchlistStore.upsert(entry)
            val latest = _state.value as? DetailUiState.Success ?: return@launch
            _state.value = latest.copy(watchlistMessage = "已加入片单：${status.label()}")
        }
    }

    private fun watchlistId(sourceId: String?, vodId: String, title: String): String =
        if (sourceId != null) "$sourceId|$vodId" else "title:${normalizeTitle(title)}"

    private fun normalizeTitle(value: String): String =
        java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFKC)
            .lowercase(java.util.Locale.ROOT)
            .filter { Character.isLetterOrDigit(it) }
            .ifEmpty { value.trim() }

    private fun WatchlistStatus.label(): String = when (this) {
        WatchlistStatus.WANT_TO_WATCH -> "想看"
        WatchlistStatus.WATCHING -> "在看"
        WatchlistStatus.COMPLETED -> "看完"
    }

    fun buildPlaybackRequest(episodeIndex: Int): PlaybackRequest.Vod {
        val state = _state.value as? DetailUiState.Success
            ?: error("详情尚未加载完成")
        require(episodeIndex in state.detail.episodes.indices) { "剧集索引无效" }
        val source = repository.resolveSource(state.currentItem) ?: SourceConfig(
            id = UrlNormalizer.sourceId(state.currentItem.sourceUrl),
            key = state.currentItem.sourceKey,
            name = state.currentItem.sourceName,
            url = state.currentItem.sourceUrl,
            origins = setOf(SourceOrigin.MANUAL),
        )
        return PlaybackRequest.Vod(
            title = state.detail.info.title.ifBlank { state.currentItem.name },
            cover = state.detail.info.cover.ifBlank { state.currentItem.pic },
            source = source,
            vodId = state.currentItem.vodId,
            episodes = state.detail.episodes,
            initialIndex = episodeIndex,
            alternatives = state.alternatives,
            currentItem = state.currentItem,
        )
    }

    private fun load(item: SearchItem, refreshAlternatives: Boolean) {
        activeItem = item
        switchJob?.cancel()
        switchJob = null
        alternativesJob?.cancel()
        viewModelScope.launch {
            _state.value = DetailUiState.Loading
            when (val result = repository.detail(item)) {
                is ApiResult.Success -> {
                    if (result.value.episodes.isEmpty()) {
                        _state.value = DetailUiState.Error("该资源没有可播放剧集")
                        return@launch
                    }
                    _state.value = DetailUiState.Success(
                        detail = result.value,
                        currentItem = item,
                        alternatives = emptyList(),
                        alternativesLoading = refreshAlternatives,
                    )
                    if (refreshAlternatives) startAlternativesLoad(item)
                }
                is ApiResult.HttpFailure -> _state.value = DetailUiState.Error(result.message)
                is ApiResult.NetworkFailure -> _state.value = DetailUiState.Error(result.message)
                is ApiResult.ParseFailure -> _state.value = DetailUiState.Error(result.message)
            }
        }
    }

    private fun restoreFailedSwitch(previousItem: SearchItem, failedItem: SearchItem, message: String) {
        failedSourceItem = failedItem
        val success = _state.value as? DetailUiState.Success ?: return
        if (!success.isCurrentSwitch(previousItem)) return
        _state.value = success.copy(switchingSource = false, sourceError = message)
    }

    private fun startAlternativesLoad(item: SearchItem) {
        alternativesJob?.cancel()
        alternativesJob = viewModelScope.launch {
            val result = loadAlternatives(item)
            val success = _state.value as? DetailUiState.Success ?: return@launch
            if (success.currentItem != item) return@launch
            _state.value = when (result) {
                is ApiResult.Success -> success.copy(
                    alternatives = mergeAlternatives(
                        previousItem = null,
                        existing = success.alternatives,
                        currentItem = item,
                        loaded = result.value,
                    ),
                    alternativesLoading = false,
                    alternativesError = null,
                )
                is ApiResult.HttpFailure -> success.copy(
                    alternativesLoading = false,
                    alternativesError = result.message,
                )
                is ApiResult.NetworkFailure -> success.copy(
                    alternativesLoading = false,
                    alternativesError = result.message,
                )
                is ApiResult.ParseFailure -> success.copy(
                    alternativesLoading = false,
                    alternativesError = result.message,
                )
            }
        }
    }

    private suspend fun loadAlternatives(item: SearchItem): ApiResult<List<SearchItem>> {
        return when (val search = repository.search(item.name)) {
            is ApiResult.Success -> ApiResult.Success(SearchGrouping.group(search.value.items)
                .firstOrNull { group ->
                    group.sources.any {
                        it.sourceKey == item.sourceKey && it.vodId == item.vodId
                    }
                }
                ?.sources
                ?.filterNot { it.sourceKey == item.sourceKey && it.vodId == item.vodId }
                .orEmpty())
            is ApiResult.HttpFailure -> ApiResult.HttpFailure(search.code, search.message)
            is ApiResult.NetworkFailure -> ApiResult.NetworkFailure(search.message)
            is ApiResult.ParseFailure -> ApiResult.ParseFailure(search.message)
        }
    }

    private fun sameSource(first: SearchItem, second: SearchItem): Boolean =
        first.sourceKey == second.sourceKey && first.vodId == second.vodId

    private fun mergeAlternatives(
        previousItem: SearchItem?,
        existing: List<SearchItem>,
        currentItem: SearchItem,
        loaded: List<SearchItem> = emptyList(),
    ): List<SearchItem> = (listOfNotNull(previousItem) + existing + loaded)
        .filterNot { sameSource(it, currentItem) }
        .distinctBy { it.sourceKey to it.vodId }
}

internal fun DetailUiState.Success.isCurrentSwitch(previousItem: SearchItem): Boolean =
    currentItem == previousItem && switchingSource
