package com.cyj4215.libretvmobile.ui.screens.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.cyj4215.libretvmobile.data.api.SearchItem
import com.cyj4215.libretvmobile.data.api.VideoDetail
import com.cyj4215.libretvmobile.data.local.WatchlistActions
import com.cyj4215.libretvmobile.data.local.WatchlistStatus
import com.cyj4215.libretvmobile.data.repository.DetailRepository
import com.cyj4215.libretvmobile.player.PlaybackRequest
import com.cyj4215.libretvmobile.ui.components.CoverImage
import com.cyj4215.libretvmobile.ui.components.PaperBadge
import com.cyj4215.libretvmobile.ui.components.PaperBadgeTone
import com.cyj4215.libretvmobile.ui.components.PaperButton
import com.cyj4215.libretvmobile.ui.components.PaperCard
import com.cyj4215.libretvmobile.ui.components.PaperErrorState
import com.cyj4215.libretvmobile.ui.components.PaperLoadingState
import com.cyj4215.libretvmobile.ui.components.PaperOutlinedButton
import com.cyj4215.libretvmobile.ui.components.PaperScaffold
import com.cyj4215.libretvmobile.ui.components.SourcePickerSheet
import com.cyj4215.libretvmobile.ui.components.sourceMetaLine

@Composable
fun DetailRoute(
    initialItem: SearchItem,
    repository: DetailRepository,
    watchlistStore: WatchlistActions,
    onBack: () -> Unit,
    onPlay: (PlaybackRequest) -> Unit,
) {
    val factory = viewModelFactory {
        initializer { DetailViewModel(initialItem, repository, watchlistStore) }
    }
    val viewModel: DetailViewModel = viewModel(factory = factory)
    val state by viewModel.state.collectAsStateWithLifecycle()

    DetailScreen(
        state = state,
        onBack = onBack,
        onRetry = viewModel::retry,
        onSwitchSource = viewModel::switchSource,
        onRetrySource = viewModel::retrySourceSwitch,
        onDismissSourceError = viewModel::dismissSourceError,
        onRetryAlternatives = viewModel::findAlternatives,
        onPlayEpisode = { index -> onPlay(viewModel.buildPlaybackRequest(index)) },
        onAddToWatchlist = viewModel::addToWatchlist,
        onRemoveFromWatchlist = viewModel::removeFromWatchlist,
    )
}

@Composable
fun DetailScreen(
    state: DetailUiState,
    onBack: () -> Unit = {},
    onRetry: () -> Unit = {},
    onSwitchSource: (SearchItem) -> Unit = {},
    onRetrySource: () -> Unit = {},
    onDismissSourceError: () -> Unit = {},
    onRetryAlternatives: () -> Unit = {},
    onPlayEpisode: (Int) -> Unit = {},
    onAddToWatchlist: (WatchlistStatus) -> Unit = {},
    onRemoveFromWatchlist: () -> Unit = {},
) {
    PaperScaffold(
        title = "资源详情",
        leading = { TextButton(onClick = onBack) { Text("返回") } },
    ) {
        when (state) {
            is DetailUiState.Loading -> PaperLoadingState(
                message = "正在获取剧集信息…",
                modifier = Modifier.fillMaxWidth(),
            )
            is DetailUiState.Error -> DetailErrorContent(
                state = state,
                onRetry = onRetry,
                onSwitchSource = onSwitchSource,
                onRetryAlternatives = onRetryAlternatives,
            )
            is DetailUiState.Success -> DetailContent(
                state = state,
                onSwitchSource = onSwitchSource,
                onRetrySource = onRetrySource,
                onDismissSourceError = onDismissSourceError,
                onRetryAlternatives = onRetryAlternatives,
                onPlayEpisode = onPlayEpisode,
                onAddToWatchlist = onAddToWatchlist,
                onRemoveFromWatchlist = onRemoveFromWatchlist,
            )
        }
    }
}

@Composable
private fun DetailContent(
    state: DetailUiState.Success,
    onSwitchSource: (SearchItem) -> Unit,
    onRetrySource: () -> Unit,
    onDismissSourceError: () -> Unit,
    onRetryAlternatives: () -> Unit,
    onPlayEpisode: (Int) -> Unit,
    onAddToWatchlist: (WatchlistStatus) -> Unit,
    onRemoveFromWatchlist: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var sourceDialogVisible by remember { mutableStateOf(false) }
    val info = state.detail.info
    val episodeRows = remember(state.detail.episodes) {
        state.detail.episodes.chunked(EPISODE_GRID_COLUMNS)
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                val posterModifier = Modifier
                    .size(width = 112.dp, height = 168.dp)
                    .clip(RoundedCornerShape(10.dp))
                CoverImage(
                    rawUrl = info.cover,
                    contentDescription = info.title.ifBlank { state.currentItem.name },
                    modifier = posterModifier,
                    contentScale = ContentScale.Crop,
                    fallbackText = state.currentItem.name.take(1).ifBlank { info.title.take(1) },
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = info.title.ifBlank { state.currentItem.name },
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    val meta = listOf(info.year, info.area, info.remarks)
                        .filter(String::isNotBlank)
                        .joinToString(" · ")
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        item {
            DetailSourceSection(
                currentSourceName = state.currentItem.sourceName,
                alternatives = state.alternatives,
                alternativesLoading = state.alternativesLoading,
                alternativesError = state.alternativesError,
                switchingSource = state.switchingSource,
                onOpenSources = { sourceDialogVisible = true },
                onRetryAlternatives = onRetryAlternatives,
            )
        }

        if (state.switchingSource) {
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(
                        text = "正在切换来源…",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }

        state.sourceError?.let { message ->
            item {
                PaperCard(contentPadding = PaddingValues(14.dp)) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(text = "换源失败", style = MaterialTheme.typography.titleSmall)
                        Text(text = message, style = MaterialTheme.typography.bodyMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = onRetrySource) { Text("重试") }
                            TextButton(onClick = onDismissSourceError) { Text("关闭") }
                        }
                    }
                }
            }
        }

        if (info.description.isNotBlank()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Text(text = "简介", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = info.description,
                        maxLines = if (expanded) Int.MAX_VALUE else 4,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    TextButton(onClick = { expanded = !expanded }) {
                        Text(if (expanded) "收起" else "展开简介")
                    }
                }
            }
        }

        item {
            Text(
                text = "剧集（${state.detail.episodes.size}）",
                style = MaterialTheme.typography.titleMedium,
            )
        }
        items(episodeRows.size) { rowIndex ->
            val startIndex = rowIndex * EPISODE_GRID_COLUMNS
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                repeat(EPISODE_GRID_COLUMNS) { column ->
                    val index = startIndex + column
                    if (index < state.detail.episodes.size) {
                        PaperOutlinedButton(
                            onClick = { onPlayEpisode(index) },
                            modifier = Modifier
                                .weight(1f)
                                .semantics { contentDescription = "播放第 ${index + 1} 集" },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        ) {
                            Text("${index + 1}")
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        item {
            PaperCard(contentPadding = PaddingValues(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = if (state.watchlistStatus != null) {
                            Icons.Filled.Bookmark
                        } else {
                            Icons.Outlined.BookmarkBorder
                        },
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = if (state.watchlistStatus != null) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    Text(
                        text = "片单",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    state.watchlistStatus?.let { current ->
                        PaperBadge(
                            text = "已在片单：${watchlistLabel(current)}",
                            tone = PaperBadgeTone.Ink,
                        )
                    }
                }
                Text(
                    text = "想看、在看或看完，随时可以调整。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    WatchlistStatus.entries.forEach { status ->
                        val selected = state.watchlistStatus == status
                        val buttonModifier = Modifier
                            .weight(1f)
                            .semantics {
                                this.selected = selected
                            }
                        if (selected) {
                            PaperButton(
                                onClick = { onAddToWatchlist(status) },
                                modifier = buttonModifier,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            ) {
                                Text(watchlistLabel(status))
                            }
                        } else {
                            PaperOutlinedButton(
                                onClick = { onAddToWatchlist(status) },
                                modifier = buttonModifier,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            ) {
                                Text(watchlistLabel(status))
                            }
                        }
                    }
                }
                if (state.watchlistStatus != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = onRemoveFromWatchlist) { Text("移出片单") }
                    }
                }
                state.watchlistMessage?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        item {
            PaperButton(
                onClick = { onPlayEpisode(0) },
                modifier = Modifier.fillMaxWidth(),
                enabled = state.detail.episodes.isNotEmpty(),
            ) {
                Text("播放第 1 集")
            }
        }
    }

    if (sourceDialogVisible) {
        SourcePickerSheet(
            filmTitle = info.title.ifBlank { state.currentItem.name },
            currentSourceName = state.currentItem.sourceName,
            currentSourceMeta = sourceMetaLine(state.currentItem),
            currentSourceKey = state.currentItem.sourceKey,
            currentVodId = state.currentItem.vodId,
            alternatives = state.alternatives,
            alternativesLoading = state.alternativesLoading,
            alternativesError = state.alternativesError,
            onRetryAlternatives = onRetryAlternatives,
            onSelect = { item ->
                sourceDialogVisible = false
                onSwitchSource(item)
            },
            onDismiss = { sourceDialogVisible = false },
        )
    }
}

@Composable
private fun DetailErrorContent(
    state: DetailUiState.Error,
    onRetry: () -> Unit,
    onSwitchSource: (SearchItem) -> Unit,
    onRetryAlternatives: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PaperErrorState(
            message = state.message,
            modifier = Modifier.fillMaxWidth(),
            onAction = onRetry,
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(text = "其他来源", style = MaterialTheme.typography.titleMedium)
            if (state.alternativesLoading) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(text = "正在查找其他来源…", style = MaterialTheme.typography.bodyMedium)
                }
            }
            state.alternativesError?.let { error ->
                Text(
                    text = "其他来源查找失败：$error",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                TextButton(onClick = onRetryAlternatives) { Text("重试查找") }
            }
            if (state.alternatives.isNotEmpty()) {
                state.alternatives.forEach { item ->
                    PaperOutlinedButton(
                        onClick = { onSwitchSource(item) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = "换源到 ${item.sourceName}" },
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(text = item.sourceName, style = MaterialTheme.typography.bodyLarge)
                            val meta = listOf(item.year, item.remarks)
                                .filter(String::isNotBlank)
                                .joinToString(" · ")
                            if (meta.isNotBlank()) {
                                Text(
                                    text = meta,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            } else if (!state.alternativesLoading && state.alternativesError == null) {
                if (state.alternativesLoaded) {
                    Text(
                        text = "暂无其他来源",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    TextButton(onClick = onRetryAlternatives) { Text("查找其他来源") }
                }
            }
        }
    }
}

private fun watchlistLabel(status: WatchlistStatus): String = when (status) {
    WatchlistStatus.WANT_TO_WATCH -> "想看"
    WatchlistStatus.WATCHING -> "在看"
    WatchlistStatus.COMPLETED -> "看完"
}

internal const val EPISODE_GRID_COLUMNS = 4

@Composable
private fun DetailSourceSection(
    currentSourceName: String,
    alternatives: List<SearchItem>,
    alternativesLoading: Boolean,
    alternativesError: String?,
    switchingSource: Boolean,
    onOpenSources: () -> Unit,
    onRetryAlternatives: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "播放来源",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = currentSourceName.ifBlank { "未知来源" },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (alternatives.isNotEmpty()) {
                PaperOutlinedButton(
                    onClick = onOpenSources,
                    enabled = !switchingSource,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Text("换源（${alternatives.size}）")
                }
            }
        }
        when {
            alternativesLoading -> Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Text(
                    text = if (alternatives.isEmpty()) "正在加载其他来源…" else "正在更新其他来源…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            alternativesError != null -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "其他来源加载失败：$alternativesError",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                TextButton(onClick = onRetryAlternatives) { Text("重试") }
            }
            alternatives.isEmpty() -> Text(
                text = "暂无可换来源",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
