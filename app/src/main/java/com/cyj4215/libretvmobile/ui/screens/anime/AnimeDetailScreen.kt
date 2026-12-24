package com.cyj4215.libretvmobile.ui.screens.anime

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.cyj4215.libretvmobile.data.api.AnimeSummary
import com.cyj4215.libretvmobile.data.repository.AnimeRepository
import com.cyj4215.libretvmobile.ui.components.CoverImage
import com.cyj4215.libretvmobile.ui.components.PaperButton
import com.cyj4215.libretvmobile.ui.components.PaperErrorState
import com.cyj4215.libretvmobile.ui.components.PaperLoadingState
import com.cyj4215.libretvmobile.ui.components.PaperOutlinedButton
import com.cyj4215.libretvmobile.ui.components.PaperScaffold
import com.cyj4215.libretvmobile.ui.components.PaperSectionHeader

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
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Box(
                        modifier = Modifier
                            .size(width = 112.dp, height = 168.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        CoverImage(
                            rawUrl = cover,
                            contentDescription = title,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                            fallbackText = title.take(1),
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = title.ifBlank { "未命名番剧" },
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        if (originalName.isNotBlank() && originalName != title) {
                            Text(
                                text = originalName,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (metaItems.isNotEmpty()) {
                            Text(
                                text = metaItems.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PaperButton(
                        onClick = onFindSources,
                        modifier = Modifier.weight(1f),
                    ) { Text("找片源") }
                    PaperOutlinedButton(
                        onClick = onOpenSearch,
                        modifier = Modifier.weight(1f),
                    ) { Text("去搜索页") }
                }
            }
            item {
                Text(
                    text = "找片源会用中文名、原名或别名搜索你已启用的片源，看看有没有可播放资源。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.loading) {
                item {
                    PaperLoadingState(
                        message = "正在获取番剧资料…",
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            if (state.error != null) {
                item {
                    PaperErrorState(
                        message = state.error,
                        modifier = Modifier.fillMaxWidth(),
                        onAction = onRetry,
                    )
                }
            }
            if (summaryText.isNotBlank()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        PaperSectionHeader(title = "简介")
                        val longText = summaryText.length > SUMMARY_COLLAPSE_LENGTH
                        Text(
                            text = summaryText,
                            maxLines = if (expanded || !longText) Int.MAX_VALUE else 6,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (longText) {
                            TextButton(onClick = { expanded = !expanded }) {
                                Text(if (expanded) "收起" else "展开")
                            }
                        }
                    }
                }
            }
            if (aliases.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        PaperSectionHeader(title = "别名")
                        Text(
                            text = aliases.joinToString(" / "),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
            if (tags.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        PaperSectionHeader(title = "标签")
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
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private const val SUMMARY_COLLAPSE_LENGTH = 140
