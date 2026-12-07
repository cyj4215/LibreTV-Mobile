package com.cyj4215.libretvmobile.ui.screens.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.SearchItem
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.data.api.UrlNormalizer
import com.cyj4215.libretvmobile.data.api.VideoDetail
import com.cyj4215.libretvmobile.data.repository.DetailRepository
import com.cyj4215.libretvmobile.player.PlaybackRequest
import com.cyj4215.libretvmobile.ui.screens.search.SearchGrouping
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
    ) : DetailUiState
    data class Error(val message: String) : DetailUiState
}

class DetailViewModel(
    private val initialItem: SearchItem,
    private val repository: DetailRepository,
) : ViewModel() {
    private val _state = MutableStateFlow<DetailUiState>(DetailUiState.Loading)
    val state: StateFlow<DetailUiState> = _state.asStateFlow()

    private var alternatives: List<SearchItem> = emptyList()
    private var activeItem: SearchItem = initialItem

    init {
        load(initialItem, refreshAlternatives = true)
    }

    fun switchSource(item: SearchItem) {
        load(item, refreshAlternatives = false)
    }

    fun findAlternatives() {
        val current = (_state.value as? DetailUiState.Success)?.currentItem ?: activeItem
        viewModelScope.launch {
            alternatives = loadAlternatives(current)
            val success = _state.value as? DetailUiState.Success ?: return@launch
            _state.value = success.copy(alternatives = alternatives)
        }
    }

    fun retry() {
        val current = (_state.value as? DetailUiState.Success)?.currentItem ?: activeItem
        load(current, refreshAlternatives = true)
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
        )
    }

    private fun load(item: SearchItem, refreshAlternatives: Boolean) {
        activeItem = item
        viewModelScope.launch {
            _state.value = DetailUiState.Loading
            when (val result = repository.detail(item)) {
                is ApiResult.Success -> {
                    if (result.value.episodes.isEmpty()) {
                        _state.value = DetailUiState.Error("该资源没有可播放剧集")
                        return@launch
                    }
                    if (refreshAlternatives) alternatives = loadAlternatives(item)
                    _state.value = DetailUiState.Success(
                        detail = result.value,
                        currentItem = item,
                        alternatives = alternatives.filter { it.sourceKey != item.sourceKey || it.vodId != item.vodId },
                    )
                }
                is ApiResult.HttpFailure -> _state.value = DetailUiState.Error(result.message)
                is ApiResult.NetworkFailure -> _state.value = DetailUiState.Error(result.message)
                is ApiResult.ParseFailure -> _state.value = DetailUiState.Error(result.message)
            }
        }
    }

    private suspend fun loadAlternatives(item: SearchItem): List<SearchItem> {
        return when (val search = repository.search(item.name)) {
            is ApiResult.Success -> SearchGrouping.group(search.value.items)
                .firstOrNull { group ->
                    group.sources.any {
                        it.sourceKey == item.sourceKey && it.vodId == item.vodId
                    }
                }
                ?.sources
                ?.filterNot { it.sourceKey == item.sourceKey && it.vodId == item.vodId }
                .orEmpty()
            else -> emptyList()
        }
    }
}
