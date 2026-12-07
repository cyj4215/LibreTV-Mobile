package com.cyj4215.libretvmobile.ui.screens.detail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import coil3.compose.AsyncImage
import com.cyj4215.libretvmobile.data.api.SearchItem
import com.cyj4215.libretvmobile.data.api.VideoDetail
import com.cyj4215.libretvmobile.data.local.WatchlistActions
import com.cyj4215.libretvmobile.data.local.WatchlistStatus
import com.cyj4215.libretvmobile.data.repository.DetailRepository
import com.cyj4215.libretvmobile.player.PlaybackRequest
import com.cyj4215.libretvmobile.ui.components.ErrorState
import com.cyj4215.libretvmobile.ui.components.LoadingState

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
) {
    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onBack) { Text("返回") }
                Text(
                    text = "资源详情",
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            when (state) {
                is DetailUiState.Loading -> LoadingState(
                    message = "正在获取剧集信息…",
                    modifier = Modifier.fillMaxWidth(),
                )
                is DetailUiState.Error -> ErrorState(
                    message = state.message,
                    modifier = Modifier.padding(20.dp),
                    onAction = onRetry,
                )
                is DetailUiState.Success -> DetailContent(
                    state = state,
                    onSwitchSource = onSwitchSource,
                    onRetrySource = onRetrySource,
                    onDismissSourceError = onDismissSourceError,
                    onRetryAlternatives = onRetryAlternatives,
                    onPlayEpisode = onPlayEpisode,
                    onAddToWatchlist = onAddToWatchlist,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailContent(
    state: DetailUiState.Success,
    onSwitchSource: (SearchItem) -> Unit,
    onRetrySource: () -> Unit,
    onDismissSourceError: () -> Unit,
    onRetryAlternatives: () -> Unit,
    onPlayEpisode: (Int) -> Unit,
    onAddToWatchlist: (WatchlistStatus) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var sourceDialogVisible by remember { mutableStateOf(false) }
    val info = state.detail.info
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                val posterModifier = Modifier
                    .size(width = 112.dp, height = 168.dp)
                    .clip(RoundedCornerShape(10.dp))
                if (info.cover.isBlank()) {
                    Box(
                        modifier = posterModifier,
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(text = state.currentItem.name.take(1), style = MaterialTheme.typography.headlineLarge)
                    }
                } else {
                    AsyncImage(
                        model = info.cover,
                        contentDescription = info.title,
                        modifier = posterModifier,
                        contentScale = ContentScale.Crop,
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = info.title.ifBlank { state.currentItem.name },
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Text(
                        text = state.currentItem.sourceName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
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
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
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
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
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
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "剧集（${state.detail.episodes.size}）",
                    style = MaterialTheme.typography.titleMedium,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.detail.episodes.forEachIndexed { index, _ ->
                        OutlinedButton(onClick = { onPlayEpisode(index) }) {
                            Text("${index + 1}")
                        }
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "片单",
                    style = MaterialTheme.typography.titleMedium,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WatchlistStatus.entries.forEach { status ->
                        OutlinedButton(onClick = { onAddToWatchlist(status) }) {
                            Text(watchlistLabel(status))
                        }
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

        if (state.alternativesLoading || state.alternativesError != null || state.alternatives.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "其他来源",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (state.alternatives.isNotEmpty()) {
                        TextButton(onClick = { sourceDialogVisible = true }) {
                            Text("其他来源（${state.alternatives.size}）")
                        }
                    }
                    if (state.alternativesLoading) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(text = "正在加载其他来源…", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    state.alternativesError?.let { error ->
                        Text(
                            text = "其他来源加载失败：$error",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                        TextButton(onClick = onRetryAlternatives) { Text("重试") }
                    }
                    if (
                        state.alternatives.isEmpty() &&
                        !state.alternativesLoading &&
                        state.alternativesError == null
                    ) {
                        Text(text = "暂无其他来源", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        item {
            Button(
                onClick = { onPlayEpisode(0) },
                modifier = Modifier.fillMaxWidth(),
                enabled = state.detail.episodes.isNotEmpty(),
            ) {
                Text("播放第 1 集")
            }
        }
    }

    if (sourceDialogVisible) {
        SourceDialog(
            current = state.currentItem,
            alternatives = state.alternatives,
            onDismiss = { sourceDialogVisible = false },
            onSelect = { item ->
                sourceDialogVisible = false
                onSwitchSource(item)
            },
        )
    }
}

private fun watchlistLabel(status: WatchlistStatus): String = when (status) {
    WatchlistStatus.WANT_TO_WATCH -> "想看"
    WatchlistStatus.WATCHING -> "在看"
    WatchlistStatus.COMPLETED -> "看完"
}

@Composable
private fun SourceDialog(
    current: SearchItem,
    alternatives: List<SearchItem>,
    onDismiss: () -> Unit,
    onSelect: (SearchItem) -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Card {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(text = "选择播放来源", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "当前：${current.sourceName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyColumn(
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(alternatives.size) { index ->
                        val item = alternatives[index]
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(item) }
                                .padding(vertical = 10.dp),
                        ) {
                            Text(text = item.sourceName, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = listOf(item.year, item.remarks)
                                    .filter(String::isNotBlank)
                                    .joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        }
    }
}
