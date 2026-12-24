package com.cyj4215.libretvmobile.ui.screens.anime

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyj4215.libretvmobile.data.api.AnimeGenres
import com.cyj4215.libretvmobile.data.api.AnimeSummary
import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.repository.AnimeRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AnimeZoneMode(val label: String) {
    CATALOG("分类"),
    SEASON("当季放送"),
}

data class AnimeCatalogUiState(
    val items: List<AnimeSummary> = emptyList(),
    val genres: List<String> = AnimeGenres.filters,
    val selectedGenre: String = AnimeGenres.ALL,
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val loadingMore: Boolean = false,
    val error: String? = null,
    val stale: Boolean = false,
    val loadMoreError: String? = null,
    val total: Int = 0,
    val endReached: Boolean = false,
    val sectionTitle: String = "全部番剧 · 按热门",
)

/** 分类浏览：按类型（Bangumi 标签）翻看番剧，按热门排序，分页加载；切换类型会清空并重新加载。 */
class AnimeCatalogViewModel(
    private val animeRepository: AnimeRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(AnimeCatalogUiState())
    val state: StateFlow<AnimeCatalogUiState> = _state.asStateFlow()

    private var loadJob: Job? = null
    private var loadMoreJob: Job? = null
    private var generation = 0

    init {
        loadFirstPage(genre = AnimeGenres.ALL, force = false)
    }

    fun selectGenre(genre: String) {
        val normalized = AnimeGenres.normalizeFilter(genre)
        if (normalized == _state.value.selectedGenre && _state.value.items.isNotEmpty()) return
        loadFirstPage(genre = normalized, force = false)
    }

    fun refresh() = loadFirstPage(genre = _state.value.selectedGenre, force = true)

    fun retry() = refresh()

    fun loadMore() {
        val snapshot = _state.value
        if (snapshot.loading || snapshot.refreshing || snapshot.loadingMore || snapshot.endReached) return
        if (snapshot.items.isEmpty()) return
        val genre = snapshot.selectedGenre
        val requestGeneration = generation
        val offset = snapshot.items.size
        loadMoreJob?.cancel()
        _state.update { it.copy(loadingMore = true, loadMoreError = null) }
        loadMoreJob = viewModelScope.launch {
            val result = animeRepository.browse(
                tag = AnimeGenres.tagFor(genre),
                offset = offset,
                limit = AnimeRepository.PAGE_SIZE,
            )
            if (requestGeneration != generation) return@launch
            when (result) {
                is ApiResult.Success -> {
                    val page = result.value
                    _state.update { current ->
                        if (current.selectedGenre != genre) return@update current
                        val existingIds = current.items.map { it.id }.toSet()
                        val newItems = page.items.filter { it.id !in existingIds }.distinctBy { it.id }
                        val appended = current.items + newItems
                        val total = maxOf(page.total, appended.size)
                        current.copy(
                            items = appended,
                            total = total,
                            loadingMore = false,
                            loadMoreError = null,
                            endReached = newItems.isEmpty() || appended.size >= total,
                        )
                    }
                }
                is ApiResult.HttpFailure -> failLoadMore(requestGeneration, result.message)
                is ApiResult.NetworkFailure -> failLoadMore(requestGeneration, result.message)
                is ApiResult.ParseFailure -> failLoadMore(requestGeneration, result.message)
            }
        }
    }

    private fun loadFirstPage(genre: String, force: Boolean) {
        loadJob?.cancel()
        loadMoreJob?.cancel()
        val requestGeneration = ++generation
        val targetGenre = AnimeGenres.normalizeFilter(genre)
        val previous = _state.value
        val keepItems = previous.selectedGenre == targetGenre && previous.items.isNotEmpty()
        _state.update { current ->
            current.copy(
                selectedGenre = targetGenre,
                items = if (keepItems) current.items else emptyList(),
                total = if (keepItems) current.total else 0,
                endReached = if (keepItems) current.endReached else false,
                sectionTitle = sectionTitleFor(targetGenre),
                loading = !keepItems,
                refreshing = keepItems,
                error = null,
                stale = false,
                loadingMore = false,
                loadMoreError = null,
            )
        }
        loadJob = viewModelScope.launch {
            val result = animeRepository.browse(
                tag = AnimeGenres.tagFor(targetGenre),
                offset = 0,
                limit = AnimeRepository.PAGE_SIZE,
                force = force,
            )
            if (requestGeneration != generation) return@launch
            when (result) {
                is ApiResult.Success -> {
                    val items = result.value.items.distinctBy { it.id }
                    val total = maxOf(result.value.total, items.size)
                    _state.update { current ->
                        current.copy(
                            items = items,
                            total = total,
                            loading = false,
                            refreshing = false,
                            error = null,
                            stale = false,
                            endReached = items.isEmpty() || items.size >= total,
                            sectionTitle = sectionTitleFor(targetGenre),
                        )
                    }
                }
                is ApiResult.HttpFailure -> failFirstPage(requestGeneration, targetGenre, result.message)
                is ApiResult.NetworkFailure -> failFirstPage(requestGeneration, targetGenre, result.message)
                is ApiResult.ParseFailure -> failFirstPage(requestGeneration, targetGenre, result.message)
            }
        }
    }

    private fun failFirstPage(requestGeneration: Int, genre: String, message: String) {
        if (requestGeneration != generation) return
        _state.update { current ->
            val hasItems = current.selectedGenre == genre && current.items.isNotEmpty()
            current.copy(
                loading = false,
                refreshing = false,
                error = message,
                stale = hasItems,
            )
        }
    }

    private fun failLoadMore(requestGeneration: Int, message: String) {
        if (requestGeneration != generation) return
        _state.update { it.copy(loadingMore = false, loadMoreError = message) }
    }

    private fun sectionTitleFor(genre: String): String =
        if (genre == AnimeGenres.ALL) "全部番剧 · 按热门" else "$genre · 按热门"
}
