package com.cyj4215.libretvmobile.ui.screens.anime

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.cyj4215.libretvmobile.data.api.AnimeSummary
import com.cyj4215.libretvmobile.data.repository.AnimeRepository
import com.cyj4215.libretvmobile.ui.components.DetailHero
import com.cyj4215.libretvmobile.ui.components.PaperButton
import com.cyj4215.libretvmobile.ui.components.PaperErrorState
import com.cyj4215.libretvmobile.ui.components.PaperLoadingState
import com.cyj4215.libretvmobile.ui.components.PaperOutlinedButton
import com.cyj4215.libretvmobile.ui.components.PaperScaffold

@Composable
fun AnimeDetailRoute(
    initial: AnimeSummary,
    animeRepository: AnimeRepository,
    onBack: () -> Unit,
    onFindSources: (AnimeSummary) -> Unit,
    onOpenSearch: (String) -> Unit,
) {
    val factory = viewModelFactory {
        initializer { AnimeDetailViewModel(initial, animeRepository) }
    }
    val viewModel: AnimeDetailViewModel = viewModel(factory = factory)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val searchTitle = state.detail?.displayTitle?.trim()?.takeIf { it.isNotEmpty() }
        ?: state.summary.displayTitle
    AnimeDetailScreen(
        state = state,
        onBack = onBack,
        onRetry = viewModel::retry,
        onFindSources = { onFindSources(state.summary) },
        onOpenSearch = { onOpenSearch(searchTitle) },
    )
}

@Composable
fun AnimeDetailScreen(
    state: AnimeDetailUiState,
    onBack: () -> Unit = {},
    onRetry: () -> Unit = {},
    onFindSources: () -> Unit = {},
    onOpenSearch: () -> Unit = {},
) {
    val summary = state.summary
    val detail = state.detail
    val title = detail?.displayTitle?.trim()?.takeIf { it.isNotEmpty() } ?: summary.displayTitle
    val originalName = detail?.name?.trim().orEmpty().ifBlank { summary.name.trim() }
    val cover = detail?.cover?.trim().orEmpty().ifBlank { summary.cover }
    val summaryText = detail?.summary?.trim().orEmpty().ifBlank { summary.summary.trim() }
    val score = detail?.score ?: summary.score
    val airDate = detail?.airDate?.trim().orEmpty().ifBlank { summary.airDate }
    val weekday = detail?.weekday ?: summary.weekday
    val weekdayText = detail?.weekdayText?.trim().orEmpty().ifBlank { AnimeFormat.weekdayLabel(weekday) }
    val aliases = detail?.aliases.orEmpty()
    val tags = detail?.tags.orEmpty()
    val metaItems = listOfNotNull(
        score?.trim()?.takeIf { it.isNotEmpty() }?.let { "评分 $it" },
        AnimeFormat.rankLabel(detail?.rank).takeIf { it.isNotBlank() },
        airDate.trim().takeIf { it.isNotBlank() }?.let { "$it 开播" },
        weekdayText.takeIf { it.isNotBlank() }?.let { "放送 $it" },
        AnimeFormat.episodesLabel(detail?.episodes.orEmpty()).takeIf { it.isNotBlank() },
    )
    var expanded by rememberSaveable(summary.id) { mutableStateOf(false) }

    PaperScaffold(
        title = "番剧详情",
        leading = { TextButton(onClick = onBack) { Text("返回") } },
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                DetailHero(
                    title = title.ifBlank { "未命名番剧" },
                    posterUrl = cover,
                    posterFallbackText = title.take(1),
                    originalTitle = originalName.takeIf { it.isNotBlank() && it != title },
                    badges = metaItems,
                )
            }
            item {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PaperButton(
                            onClick = onFindSources,
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                        ) { Text("找片源") }
                        PaperOutlinedButton(
                            onClick = onOpenSearch,
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                        ) { Text("去搜索页") }
                    }
                    Text(
                        text = "找片源会用中文名、原名或别名搜索你已启用的片源，看看有没有可播放资源。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (state.loading) {
                item {
                    PaperLoadingState(
                        message = "正在获取番剧资料…",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                    )
                }
            }
            if (state.error != null) {
                item {
                    PaperErrorState(
                        message = state.error,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        onAction = onRetry,
                    )
                }
            }
            if (summaryText.isNotBlank()) {
                item {
                    Column(
                        modifier = Modifier.padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(text = "简介", style = MaterialTheme.typography.titleMedium)
                        val longText = summaryText.length > SUMMARY_COLLAPSE_LENGTH
                        Text(
                            text = summaryText,
                            maxLines = if (expanded || !longText) Int.MAX_VALUE else 6,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (longText) {
                            TextButton(
                                onClick = { expanded = !expanded },
                                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 8.dp),
                            ) {
                                Text(if (expanded) "收起" else "展开")
                            }
                        }
                    }
                }
            }
            if (aliases.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier.padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(text = "别名", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = aliases.joinToString(" / "),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
            if (tags.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier.padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(text = "标签", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = tags.joinToString(" · "),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
            item {
                Text(
                    text = "资料来自 Bangumi 番组计划，仅供检索参考，不代表片源可用。",
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private const val SUMMARY_COLLAPSE_LENGTH = 140
