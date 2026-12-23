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
import com.cyj4215.libretvmobile.data.local.watchlistCanonicalId
import com.cyj4215.libretvmobile.data.repository.DetailRepository
import com.cyj4215.libretvmobile.player.PlaybackRequest
import com.cyj4215.libretvmobile.ui.screens.search.SearchGrouping
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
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
        val watchlistStatus: WatchlistStatus? = null,
        val watchlistMessage: String? = null,
    ) : DetailUiState
    data class Error(
        val message: String,
        val alternatives: List<SearchItem> = emptyList(),
        val alternativesLoading: Boolean = false,
        val alternativesError: String? = null,
        val alternativesLoaded: Boolean = false,
    ) : DetailUiState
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
    private var watchlistEntries: List<WatchlistEntry> = emptyList()

    init {
        watchlistStore.entries
            .onEach { entries ->
                watchlistEntries = entries
                _state.update { current ->
                    if (current is DetailUiState.Success) {
                        current.copy(watchlistStatus = currentWatchlistStatus(current))
                    } else {
                        current
                    }
                }
            }
            .launchIn(viewModelScope)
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
                        watchlistStatus = watchlistStatusFor(
                            title = result.value.info.title.ifBlank { item.name },
                        ),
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
        when (val current = _state.value) {
            is DetailUiState.Success -> {
                _state.value = current.copy(alternativesLoading = true, alternativesError = null)
                startAlternativesLoad(current.currentItem)
            }
            is DetailUiState.Error -> {
                if (current.alternativesLoading) return
                _state.value = current.copy(alternativesLoading = true, alternativesError = null)
                startAlternativesLoad(activeItem)
            }
            else -> Unit
        }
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
        val item = current.currentItem
        val previousStatus = current.watchlistStatus
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val source = repository.resolveSource(item)
            val title = current.detail.info.title.ifBlank { item.name }
            val entry = WatchlistEntry(
                id = watchlistCanonicalId(title),
                title = title,
                cover = current.detail.info.cover.ifBlank { item.pic },
                year = current.detail.info.year.ifBlank { item.year },
                sourceId = source?.id,
                vodId = item.vodId.takeIf { source != null },
                status = status,
                addedAt = now,
                updatedAt = now,
            )
            watchlistStore.upsert(entry)
            val latest = _state.value as? DetailUiState.Success ?: return@launch
            if (latest.currentItem != item) return@launch
            val label = status.label()
            _state.value = latest.copy(
                watchlistStatus = status,
                watchlistMessage = if (previousStatus == null) {
                    "已加入片单：$label"
                } else {
                    "已更新片单：$label"
                },
            )
        }
    }

    fun removeFromWatchlist() {
        val current = _state.value as? DetailUiState.Success ?: return
        if (current.watchlistStatus == null) return
        val item = current.currentItem
        val id = currentWatchlistId(current)
        viewModelScope.launch {
            watchlistStore.remove(id)
            val latest = _state.value as? DetailUiState.Success ?: return@launch
            if (latest.currentItem != item) return@launch
            _state.value = latest.copy(
                watchlistStatus = null,
                watchlistMessage = "已移出片单",
            )
        }
    }

    private fun currentWatchlistId(state: DetailUiState.Success): String = watchlistIdFor(
        title = state.detail.info.title.ifBlank { state.currentItem.name },
    )

    private fun currentWatchlistStatus(state: DetailUiState.Success): WatchlistStatus? =
        watchlistStatusFor(state.detail.info.title.ifBlank { state.currentItem.name })

    private fun watchlistStatusFor(title: String): WatchlistStatus? {
        val canonicalId = watchlistCanonicalId(title)
        return watchlistEntries.firstOrNull { entry ->
            entry.id == canonicalId || watchlistCanonicalId(entry.title) == canonicalId
        }?.status
    }

    private fun watchlistIdFor(title: String): String = watchlistCanonicalId(title)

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
                        failDetail(item, "该资源没有可播放剧集", findAlternatives = true)
                        return@launch
                    }
                    _state.value = DetailUiState.Success(
                        detail = result.value,
                        currentItem = item,
                        alternatives = emptyList(),
                        alternativesLoading = refreshAlternatives,
                        watchlistStatus = watchlistStatusFor(
                            title = result.value.info.title.ifBlank { item.name },
                        ),
                    )
                    if (refreshAlternatives) startAlternativesLoad(item)
                }
                is ApiResult.HttpFailure -> failDetail(
                    item = item,
                    message = result.message,
                    findAlternatives = result.code != 401,
                )
                is ApiResult.NetworkFailure -> failDetail(
                    item = item,
                    message = result.message,
                    findAlternatives = false,
                )
                is ApiResult.ParseFailure -> failDetail(
                    item = item,
                    message = result.message,
                    findAlternatives = true,
                )
            }
        }
    }

    private fun failDetail(item: SearchItem, message: String, findAlternatives: Boolean) {
        _state.value = DetailUiState.Error(
            message = message,
            alternativesLoading = findAlternatives,
        )
        if (findAlternatives) startAlternativesLoad(item)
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
            if (activeItem != item) return@launch
            when (val current = _state.value) {
                is DetailUiState.Success -> {
                    if (current.currentItem != item) return@launch
                    _state.value = when (result) {
                        is ApiResult.Success -> current.copy(
                            alternatives = mergeAlternatives(
                                previousItem = null,
                                existing = current.alternatives,
                                currentItem = item,
                                loaded = result.value,
                            ),
                            alternativesLoading = false,
                            alternativesError = null,
                        )
                        is ApiResult.HttpFailure -> current.copy(
                            alternativesLoading = false,
                            alternativesError = result.message,
                        )
                        is ApiResult.NetworkFailure -> current.copy(
                            alternativesLoading = false,
                            alternativesError = result.message,
                        )
                        is ApiResult.ParseFailure -> current.copy(
                            alternativesLoading = false,
                            alternativesError = result.message,
                        )
                    }
                }
                is DetailUiState.Error -> {
                    _state.value = when (result) {
                        is ApiResult.Success -> current.copy(
                            alternatives = result.value
                                .filterNot { sameSource(it, item) }
                                .distinctBy { it.sourceKey to it.vodId },
                            alternativesLoading = false,
                            alternativesError = null,
                            alternativesLoaded = true,
                        )
                        is ApiResult.HttpFailure -> current.copy(
                            alternativesLoading = false,
                            alternativesError = result.message,
                        )
                        is ApiResult.NetworkFailure -> current.copy(
                            alternativesLoading = false,
                            alternativesError = result.message,
                        )
                        is ApiResult.ParseFailure -> current.copy(
                            alternativesLoading = false,
                            alternativesError = result.message,
                        )
                    }
                }
                else -> Unit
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
