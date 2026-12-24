package com.cyj4215.libretvmobile.ui.screens.anime

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyj4215.libretvmobile.data.api.AnimeSearchVariant
import com.cyj4215.libretvmobile.data.api.AnimeSearchVariants
import com.cyj4215.libretvmobile.data.api.AnimeSummary
import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.SearchFailure
import com.cyj4215.libretvmobile.data.api.SearchItem
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.repository.AnimeRepository
import com.cyj4215.libretvmobile.data.repository.SearchRepository
import com.cyj4215.libretvmobile.ui.screens.search.SearchGroup
import com.cyj4215.libretvmobile.ui.screens.search.SearchGrouping
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface AnimeFindStatus {
    data object Loading : AnimeFindStatus
    data object Success : AnimeFindStatus
    data object Empty : AnimeFindStatus
    data object Error : AnimeFindStatus
    data object NoSources : AnimeFindStatus
}

data class AnimeFindGroup(
    val group: SearchGroup,
    val matched: AnimeSearchVariant,
)

data class AnimeFindUiState(
    val anime: AnimeSummary,
    val variants: List<AnimeSearchVariant> = emptyList(),
    val status: AnimeFindStatus = AnimeFindStatus.Loading,
    val currentQuery: String? = null,
    val tried: List<AnimeSearchVariant> = emptyList(),
    val pending: List<AnimeSearchVariant> = emptyList(),
    val groups: List<AnimeFindGroup> = emptyList(),
    val failures: List<SearchFailure> = emptyList(),
    val error: String? = null,
    val retrying: Boolean = false,
    val retryError: String? = null,
) {
    val repositoryCount: Int
        get() = groups.flatMap { it.group.sources }
            .map { it.sourceKey.ifBlank { it.sourceName } }
            .distinct()
            .size
}

/**
 * 找片源状态机：中文名 → 原名 → 一个别名，先中后补；结果按 sourceKey|vodId 合并去重。
 *
 * 自动补搜只在“干净 0 结果”时继续；一旦命中、出现源级失败或请求错误就停下，
 * 由用户决定换名字或只重试失败源。
 */
class AnimeFindViewModel(
    initial: AnimeSummary,
    private val animeRepository: AnimeRepository,
    private val searchRepository: SearchRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(
        AnimeFindUiState(
            anime = initial,
            variants = AnimeSearchVariants.fromSummary(initial),
        ),
    )
    val state: StateFlow<AnimeFindUiState> = _state.asStateFlow()

    private var job: Job? = null
    private var generation = 0
    private var detailLoaded = false
    private var hits: List<AnimeSearchHit> = emptyList()
    private var failures: List<SearchFailure> = emptyList()

    init {
        startFind(startIndex = 0, prepareDetail = true)
    }

    fun retry() {
        startFind(startIndex = 0, prepareDetail = !detailLoaded)
    }

    fun searchWith(variant: AnimeSearchVariant) {
        val index = _state.value.variants.indexOfFirst { it.query.equals(variant.query, ignoreCase = true) }
        if (index < 0) return
        startFind(startIndex = index, prepareDetail = false)
    }

    fun retryFailedSources() {
        val current = _state.value
        if (current.retrying || current.status == AnimeFindStatus.Loading) return
        if (current.failures.isEmpty() || current.tried.isEmpty()) return
        val requestGeneration = generation
        val triedVariants = current.tried
        _state.update { it.copy(retrying = true, retryError = null) }
        viewModelScope.launch {
            val targets = searchRepository.enabledSources()
                .filter { source -> current.failures.any { it.matches(source) } }
            if (targets.isEmpty()) {
                if (requestGeneration == generation) {
                    _state.update {
                        it.copy(retrying = false, retryError = "没有可重试的片源，请刷新片源列表")
                    }
                }
                return@launch
            }
            var latestHits = hits
            var latestFailures = failures
            var firstError: String? = null
            for (variant in triedVariants) {
                if (requestGeneration != generation) return@launch
                when (val result = searchRepository.search(variant.query, targets)) {
                    is ApiResult.Success -> {
                        if (requestGeneration != generation) return@launch
                        latestFailures = removeFailuresFor(latestFailures, targets)
                        latestHits = mergeHits(latestHits, result.value.items.map { AnimeSearchHit(it, variant) })
                        latestFailures = mergeFailures(latestFailures, result.value.failures)
                    }
                    is ApiResult.HttpFailure -> {
                        firstError = result.message
                        break
                    }
                    is ApiResult.NetworkFailure -> {
                        firstError = result.message
                        break
                    }
                    is ApiResult.ParseFailure -> {
                        firstError = result.message
                        break
                    }
                }
            }
            if (requestGeneration != generation) return@launch
            hits = latestHits
            failures = latestFailures
            _state.update { state ->
                val updated = state.copy(
                    retrying = false,
                    retryError = firstError,
                    groups = buildGroups(hits),
                    failures = failures,
                )
                if (firstError != null) {
                    updated
                } else {
                    updated.copy(status = resolvedStatus(state.status))
                }
            }
        }
    }

    private fun startFind(startIndex: Int, prepareDetail: Boolean) {
        job?.cancel()
        val requestGeneration = ++generation
        hits = emptyList()
        failures = emptyList()
        _state.update { current ->
            current.copy(
                status = AnimeFindStatus.Loading,
                currentQuery = current.variants.getOrNull(startIndex)?.query,
                tried = emptyList(),
                pending = current.variants.drop(startIndex),
                groups = emptyList(),
                failures = emptyList(),
                error = null,
                retrying = false,
                retryError = null,
            )
        }
        job = viewModelScope.launch {
            if (!searchRepository.hasEnabledSources()) {
                if (requestGeneration != generation) return@launch
                _state.update {
                    it.copy(
                        status = AnimeFindStatus.NoSources,
                        currentQuery = null,
                        pending = emptyList(),
                    )
                }
                return@launch
            }
            var variants = _state.value.variants
            if (prepareDetail && !detailLoaded) {
                when (val detail = animeRepository.subject(_state.value.anime.id)) {
                    is ApiResult.Success -> {
                        detailLoaded = true
                        val fromDetail = AnimeSearchVariants.fromDetail(detail.value)
                        if (fromDetail.isNotEmpty()) variants = fromDetail
                    }
                    is ApiResult.HttpFailure -> Unit
                    is ApiResult.NetworkFailure -> Unit
                    is ApiResult.ParseFailure -> Unit
                }
                if (requestGeneration != generation) return@launch
                if (variants != _state.value.variants) {
                    _state.update {
                        it.copy(
                            variants = variants,
                            pending = if (variants.isEmpty()) {
                                emptyList()
                            } else {
                                variants.drop(startIndex.coerceIn(0, variants.lastIndex))
                            },
                        )
                    }
                }
            }
            if (variants.isEmpty()) {
                variants = AnimeSearchVariants.fromSummary(_state.value.anime)
                _state.update { it.copy(variants = variants) }
            }
            if (variants.isEmpty()) {
                _state.update {
                    it.copy(
                        status = AnimeFindStatus.Empty,
                        currentQuery = null,
                        pending = emptyList(),
                    )
                }
                return@launch
            }
            val start = startIndex.coerceIn(0, variants.lastIndex)
            for (index in start until variants.size) {
                if (requestGeneration != generation) return@launch
                val variant = variants[index]
                _state.update {
                    it.copy(
                        status = AnimeFindStatus.Loading,
                        currentQuery = variant.query,
                        tried = it.tried + variant,
                        pending = variants.drop(index + 1),
                        error = null,
                    )
                }
                when (val result = searchRepository.search(variant.query)) {
                    is ApiResult.Success -> {
                        if (requestGeneration != generation) return@launch
                        hits = mergeHits(hits, result.value.items.map { AnimeSearchHit(it, variant) })
                        failures = mergeFailures(failures, result.value.failures)
                        _state.update {
                            it.copy(
                                groups = buildGroups(hits),
                                failures = failures,
                            )
                        }
                        if (hits.isNotEmpty() || failures.isNotEmpty()) {
                            finishFind()
                            return@launch
                        }
                    }
                    is ApiResult.HttpFailure -> {
                        failFind(requestGeneration, result.message)
                        return@launch
                    }
                    is ApiResult.NetworkFailure -> {
                        failFind(requestGeneration, result.message)
                        return@launch
                    }
                    is ApiResult.ParseFailure -> {
                        failFind(requestGeneration, result.message)
                        return@launch
                    }
                }
            }
            if (requestGeneration != generation) return@launch
            finishFind()
        }
    }

    private fun finishFind() {
        _state.update { current ->
            current.copy(
                status = if (hits.isNotEmpty()) AnimeFindStatus.Success else AnimeFindStatus.Empty,
                currentQuery = null,
                pending = emptyList(),
                groups = buildGroups(hits),
                failures = failures,
                error = null,
            )
        }
    }

    private fun failFind(requestGeneration: Int, message: String) {
        if (requestGeneration != generation) return
        _state.update { current ->
            current.copy(
                status = AnimeFindStatus.Error,
                error = message,
                currentQuery = null,
                pending = emptyList(),
                groups = buildGroups(hits),
                failures = failures,
            )
        }
    }

    private fun resolvedStatus(previous: AnimeFindStatus): AnimeFindStatus = when {
        hits.isNotEmpty() -> AnimeFindStatus.Success
        failures.isNotEmpty() -> AnimeFindStatus.Empty
        previous == AnimeFindStatus.Success -> AnimeFindStatus.Empty
        else -> previous
    }

    private fun buildGroups(currentHits: List<AnimeSearchHit>): List<AnimeFindGroup> {
        if (currentHits.isEmpty()) return emptyList()
        val hitByKey = currentHits.associateBy { hitKey(it.item) }
        val fallback = currentHits.first().variant
        return SearchGrouping.group(currentHits.map { it.item }).mapNotNull { group ->
            val matched = hitByKey[hitKey(group.preferredItem)]?.variant ?: fallback
            AnimeFindGroup(group = group, matched = matched)
        }
    }

    private fun mergeHits(
        existing: List<AnimeSearchHit>,
        incoming: List<AnimeSearchHit>,
    ): List<AnimeSearchHit> = (existing + incoming).distinctBy { hitKey(it.item) }

    private fun mergeFailures(
        existing: List<SearchFailure>,
        incoming: List<SearchFailure>,
    ): List<SearchFailure> {
        val bySource = LinkedHashMap<String, SearchFailure>()
        (existing + incoming).forEach { failure ->
            bySource[failure.sourceKey.ifBlank { failure.sourceName }] = failure
        }
        return bySource.values.toList()
    }

    private fun removeFailuresFor(
        currentFailures: List<SearchFailure>,
        targets: List<SourceConfig>,
    ): List<SearchFailure> = currentFailures.filterNot { failure ->
        targets.any { failure.matches(it) }
    }

    private fun SearchFailure.matches(source: SourceConfig): Boolean =
        (sourceKey.isNotBlank() && sourceKey == source.key) ||
            (sourceName.isNotBlank() && sourceName == source.name)

    private fun hitKey(item: SearchItem): String =
        "${item.sourceKey.ifBlank { item.sourceName }}|${item.vodId.ifBlank { item.name }}"

    private data class AnimeSearchHit(
        val item: SearchItem,
        val variant: AnimeSearchVariant,
    )
}
