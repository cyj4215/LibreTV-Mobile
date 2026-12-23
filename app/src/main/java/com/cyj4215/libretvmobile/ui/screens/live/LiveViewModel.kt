package com.cyj4215.libretvmobile.ui.screens.live

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.LiveChannel
import com.cyj4215.libretvmobile.data.api.LiveEpg
import com.cyj4215.libretvmobile.data.api.LiveSourceConfig
import com.cyj4215.libretvmobile.data.repository.LiveRepository
import com.cyj4215.libretvmobile.player.PlaybackRequest
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface LiveUiState {
    data object Loading : LiveUiState
    data object Empty : LiveUiState
    data class Error(val message: String) : LiveUiState
    data class Content(
        val channels: List<LiveChannel>,
        val groups: List<String>,
        val sources: List<LiveSourceConfig>,
        val failedSources: Int,
        val selectedGroup: String? = null,
        val query: String = "",
        val favorites: Set<String> = emptySet(),
        val lastChannel: LiveChannel? = null,
        val epgByChannel: Map<String, LiveEpg> = emptyMap(),
        val epgErrors: Set<String> = emptySet(),
    ) : LiveUiState
}

class LiveViewModel(
    private val repository: LiveRepository,
    dataChanged: Flow<Unit> = emptyFlow(),
) : ViewModel() {
    private val _state = MutableStateFlow<LiveUiState>(LiveUiState.Loading)
    val state: StateFlow<LiveUiState> = _state.asStateFlow()
    private val epgInFlight = mutableSetOf<String>()
    private var refreshJob: Job? = null

    init {
        refresh()
        viewModelScope.launch {
            dataChanged.collect { refresh() }
        }
    }

    fun refresh() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            _state.value = LiveUiState.Loading
            when (val result = repository.loadCatalog()) {
                is ApiResult.Success -> {
                    val catalog = result.value
                    if (catalog.channels.isEmpty()) {
                        _state.value = LiveUiState.Empty
                    } else {
                        _state.value = LiveUiState.Content(
                            channels = catalog.channels,
                            groups = catalog.groups,
                            sources = repository.currentSources(),
                            failedSources = catalog.failedSources,
                            favorites = repository.favorites(),
                            lastChannel = repository.lastChannel(),
                        )
                    }
                }
                is ApiResult.HttpFailure -> _state.value = LiveUiState.Error(result.message)
                is ApiResult.NetworkFailure -> _state.value = LiveUiState.Error(result.message)
                is ApiResult.ParseFailure -> _state.value = LiveUiState.Error(result.message)
            }
        }
    }

    fun selectGroup(group: String?) {
        _state.updateContent { it.copy(selectedGroup = group) }
    }

    fun setQuery(query: String) {
        _state.updateContent { it.copy(query = query) }
    }

    fun toggleFavorite(channel: LiveChannel) {
        val content = _state.value as? LiveUiState.Content ?: return
        viewModelScope.launch {
            val favorite = channel.url !in content.favorites
            repository.setFavorite(channel.url, favorite)
            _state.updateContent {
                it.copy(
                    favorites = if (favorite) it.favorites + channel.url else it.favorites - channel.url,
                )
            }
        }
    }

    fun loadEpg(channel: LiveChannel) {
        val content = _state.value as? LiveUiState.Content ?: return
        val channelUrl = channel.url
        if (
            channelUrl in content.epgByChannel ||
            channelUrl in content.epgErrors ||
            !epgInFlight.add(channelUrl)
        ) {
            return
        }
        viewModelScope.launch {
            try {
                val source = content.sources.firstOrNull {
                    it.url == channel.sourceUrl || channel.sourceUrl.isBlank()
                } ?: LiveSourceConfig(
                    id = channel.id,
                    name = channel.name,
                    url = channel.sourceUrl.ifBlank { channel.url },
                    epg = channel.epg,
                )
                when (val result = repository.loadEpg(source, channel)) {
                    is ApiResult.Success -> _state.updateContent {
                        it.copy(epgByChannel = it.epgByChannel + (channelUrl to result.value))
                    }
                    is ApiResult.HttpFailure -> markEpgError(channel)
                    is ApiResult.NetworkFailure -> markEpgError(channel)
                    is ApiResult.ParseFailure -> markEpgError(channel)
                }
            } finally {
                epgInFlight.remove(channelUrl)
            }
        }
    }

    fun retryEpg(channel: LiveChannel) {
        _state.updateContent { it.copy(epgErrors = it.epgErrors - channel.url) }
        loadEpg(channel)
    }

    fun buildPlaybackRequest(channel: LiveChannel): PlaybackRequest.Live {
        val content = _state.value as? LiveUiState.Content
        val catalogChannels = content?.channels ?: listOf(channel)
        val catalogIndex = catalogChannels.indexOfFirst { it.url == channel.url }
        val channels = if (catalogIndex >= 0) catalogChannels else listOf(channel)
        return PlaybackRequest.Live(
            title = channel.name,
            channels = channels,
            initialIndex = catalogIndex.coerceAtLeast(0),
            epg = content?.epgByChannel?.get(channel.url),
        )
    }

    fun rememberChannel(channel: LiveChannel) {
        viewModelScope.launch {
            repository.rememberChannel(channel)
            _state.updateContent { it.copy(lastChannel = channel) }
        }
    }

    fun visibleChannels(): List<LiveChannel> {
        val content = _state.value as? LiveUiState.Content ?: return emptyList()
        val query = content.query.trim()
        return content.channels.filter { channel ->
            val inGroup = content.selectedGroup == null || channel.group == content.selectedGroup
            val epg = content.epgByChannel[channel.url]
            val matchesQuery = query.isEmpty() ||
                channel.name.contains(query, ignoreCase = true) ||
                channel.group.contains(query, ignoreCase = true) ||
                epg?.current?.title?.contains(query, ignoreCase = true) == true ||
                epg?.next?.title?.contains(query, ignoreCase = true) == true
            inGroup && matchesQuery
        }
    }

    private fun markEpgError(channel: LiveChannel) {
        _state.updateContent { it.copy(epgErrors = it.epgErrors + channel.url) }
    }

    private inline fun MutableStateFlow<LiveUiState>.updateContent(
        transform: (LiveUiState.Content) -> LiveUiState.Content,
    ) {
        update { current -> if (current is LiveUiState.Content) transform(current) else current }
    }
}
