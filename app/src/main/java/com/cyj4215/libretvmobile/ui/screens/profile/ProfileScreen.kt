package com.cyj4215.libretvmobile.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.cyj4215.libretvmobile.data.local.HistoryActions
import com.cyj4215.libretvmobile.data.local.HistoryEntry
import com.cyj4215.libretvmobile.data.local.WatchlistActions
import com.cyj4215.libretvmobile.data.local.WatchlistEntry
import com.cyj4215.libretvmobile.data.local.WatchlistStatus
import com.cyj4215.libretvmobile.data.local.progressFraction
import com.cyj4215.libretvmobile.data.local.remainingLabel
import com.cyj4215.libretvmobile.ui.components.ConfirmDialog
import com.cyj4215.libretvmobile.ui.components.CoverImage
import com.cyj4215.libretvmobile.ui.components.PaperButton
import com.cyj4215.libretvmobile.ui.components.PaperEmptyState
import com.cyj4215.libretvmobile.ui.components.PaperListRow
import com.cyj4215.libretvmobile.ui.components.PaperLoadingState
import com.cyj4215.libretvmobile.ui.components.PaperOutlinedButton
import com.cyj4215.libretvmobile.ui.components.PaperScaffold
import com.cyj4215.libretvmobile.ui.components.PaperSectionHeader
import com.cyj4215.libretvmobile.ui.components.PosterCard

@Composable
fun ProfileRoute(
    historyStore: HistoryActions,
    watchlistStore: WatchlistActions,
    onResume: (HistoryEntry) -> Unit,
    onSearch: (String) -> Unit,
    onSettings: () -> Unit,
) {
    val factory = viewModelFactory {
        initializer { ProfileViewModel(historyStore, watchlistStore) }
    }
    val viewModel: ProfileViewModel = viewModel(factory = factory)
    val state by viewModel.state.collectAsStateWithLifecycle()

    ProfileScreen(
        state = state,
        onResume = onResume,
        onRemoveHistory = viewModel::removeHistory,
        onClearHistory = viewModel::clearHistory,
        onSearch = onSearch,
        onSettings = onSettings,
        onSetWatchlistStatus = viewModel::setWatchlistStatus,
        onRemoveWatchlist = viewModel::removeWatchlist,
    )
}

@Composable
fun ProfileScreen(
    state: ProfileUiState,
    onResume: (HistoryEntry) -> Unit = {},
    onRemoveHistory: (HistoryEntry) -> Unit = {},
    onClearHistory: () -> Unit = {},
    onSearch: (String) -> Unit = {},
    onSettings: () -> Unit = {},
    onSetWatchlistStatus: (String, WatchlistStatus) -> Unit = { _, _ -> },
    onRemoveWatchlist: (String) -> Unit = {},
) {
    var historySheetVisible by remember { mutableStateOf(false) }
    var manageWatchlistVisible by remember { mutableStateOf(false) }
    var historyRemoveTarget by remember { mutableStateOf<HistoryEntry?>(null) }
    var confirmClearHistory by remember { mutableStateOf(false) }

    PaperScaffold(
        title = "我的",
        action = {
            TextButton(onClick = onSettings) { Text("设置") }
        },
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                PaperSectionHeader(
                    title = "我的片单",
                    action = {
                        if (state.watchlist.isNotEmpty()) {
                            TextButton(onClick = { manageWatchlistVisible = true }) { Text("管理") }
                        }
                    },
                )
            }
            if (state.watchlist.isEmpty()) {
                item {
                    Text(
                        text = "还没有片单条目，可在影片详情页选择「想看」「在看」或「看完」加入。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(state.watchlist, key = { "watchlist:${it.id}" }) { entry ->
                            PosterCard(
                                title = entry.title,
                                posterUrl = entry.cover,
                                subtitle = watchlistLabel(entry.status),
                                onClick = { onSearch(entry.title) },
                            )
                        }
                    }
                }
            }

            if (state.continueWatching.isNotEmpty()) {
                item { PaperSectionHeader(title = "继续观看") }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(
                            state.continueWatching,
                            key = { "continue:${it.source.id}|${it.vodId}" },
                        ) { entry ->
                            PosterCard(
                                title = entry.title,
                                posterUrl = entry.cover,
                                subtitle = historySubtitle(entry),
                                progress = entry.progressFraction(),
                                onClick = { onResume(entry) },
                            )
                        }
                    }
                }
            }

            item {
                PaperListRow(
                    title = "播放历史",
                    metadata = historySummary(state),
                    trailing = "查看全部",
                    onClick = { historySheetVisible = true },
                )
            }

            item {
                Text(
                    text = "本应用是非官方 LibreTV 客户端，不提供、不存储或分发视频内容。项目以 GPL-3.0 开源。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (historySheetVisible) {
        HistorySheet(
            state = state,
            onResume = onResume,
            onRequestRemove = { historyRemoveTarget = it },
            onRequestClear = { confirmClearHistory = true },
            onDismiss = { historySheetVisible = false },
        )
    }

    if (confirmClearHistory) {
        ConfirmDialog(
            title = "清空播放记录",
            message = "将删除全部播放历史和续播进度，无法撤销。",
            confirmLabel = "清空记录",
            onConfirm = {
                confirmClearHistory = false
                onClearHistory()
            },
            onDismiss = { confirmClearHistory = false },
        )
    }

    historyRemoveTarget?.let { entry ->
        ConfirmDialog(
            title = "删除播放记录",
            message = "将删除「${entry.title}」的播放记录和续播进度，无法撤销。",
            confirmLabel = "删除",
            onConfirm = {
                historyRemoveTarget = null
                onRemoveHistory(entry)
            },
            onDismiss = { historyRemoveTarget = null },
        )
    }

    if (manageWatchlistVisible) {
        WatchlistManagerDialog(
            entries = state.watchlist,
            onSetStatus = onSetWatchlistStatus,
            onRemove = onRemoveWatchlist,
            onDismiss = { manageWatchlistVisible = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HistorySheet(
    state: ProfileUiState,
    onResume: (HistoryEntry) -> Unit,
    onRequestRemove: (HistoryEntry) -> Unit,
    onRequestClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val windowHeightDp = with(density) {
        LocalWindowInfo.current.containerSize.height.toDp().value
    }
    // Same warm-paper sheet geometry as SourcePickerSheet: whole sheet scrolls under a
    // window-constrained height so long histories never push the header off screen.
    val sheetContentMaxHeight = (windowHeightDp * 0.78f).coerceIn(200f, 620f).dp

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetMaxWidth = 560.dp,
        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        scrimColor = Color.Black.copy(alpha = 0.6f),
        dragHandle = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 32.dp, height = 3.dp)
                        .background(
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(2.dp),
                        ),
                )
            }
        },
    ) {
        Column(
            modifier = Modifier
                .testTag("history-sheet")
                .fillMaxWidth()
                .heightIn(max = sheetContentMaxHeight)
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "播放历史",
                        modifier = Modifier
                            .testTag("history-sheet-title")
                            .semantics { heading() },
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = if (state.loading) "正在读取…" else "${state.history.size} 条记录",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(
                    onClick = onRequestClear,
                    enabled = !state.loading && state.history.isNotEmpty(),
                ) { Text("清空") }
                TextButton(onClick = onDismiss) { Text("关闭") }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            when {
                state.loading -> PaperLoadingState(message = "正在读取观看记录…")
                state.history.isEmpty() -> PaperEmptyState(
                    title = "还没有播放记录",
                    message = "去影视页找一部，播放后会自动记录在这里。",
                )
                else -> Column {
                    state.history.forEachIndexed { index, entry ->
                        HistoryRow(
                            entry = entry,
                            onClick = { onResume(entry) },
                            onRemove = { onRequestRemove(entry) },
                        )
                        if (index != state.history.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WatchlistManagerDialog(
    entries: List<WatchlistEntry>,
    onSetStatus: (String, WatchlistStatus) -> Unit,
    onRemove: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Card {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(text = "管理片单", style = MaterialTheme.typography.titleLarge)
                if (entries.isEmpty()) {
                    Text(
                        text = "片单已清空",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(entries, key = { it.id }) { entry ->
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = entry.title,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    TextButton(
                                        onClick = { onRemove(entry.id) },
                                        modifier = Modifier.semantics {
                                            contentDescription = "移除 ${entry.title}"
                                        },
                                    ) { Text("移除") }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    WatchlistStatus.entries.forEach { status ->
                                        val selected = entry.status == status
                                        val buttonModifier = Modifier.semantics {
                                            contentDescription = "将 ${entry.title} 设为 ${watchlistLabel(status)}"
                                        }
                                        if (selected) {
                                            PaperButton(
                                                onClick = { onSetStatus(entry.id, status) },
                                                modifier = buttonModifier,
                                            ) { Text(watchlistLabel(status)) }
                                        } else {
                                            PaperOutlinedButton(
                                                onClick = { onSetStatus(entry.id, status) },
                                                modifier = buttonModifier,
                                            ) { Text(watchlistLabel(status)) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                TextButton(onClick = onDismiss) { Text("关闭") }
            }
        }
    }
}

@Composable
private fun HistoryRow(
    entry: HistoryEntry,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CoverImage(
            rawUrl = entry.cover,
            contentDescription = entry.title,
            modifier = Modifier
                .size(width = 56.dp, height = 84.dp)
                .clip(RoundedCornerShape(6.dp)),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = entry.title,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = historySubtitle(entry),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LinearProgressIndicator(
                progress = { entry.progressFraction() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
            )
        }
        IconButton(onClick = onRemove) {
            Icon(
                imageVector = Icons.Outlined.Delete,
                contentDescription = "删除 ${entry.title}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun historySummary(state: ProfileUiState): String = when {
    state.loading -> "正在读取播放记录…"
    state.history.isEmpty() -> "还没有观看记录"
    else -> {
        val latest = state.history.maxByOrNull { it.updatedAt } ?: state.history.first()
        "${state.history.size} 条记录 · 最近：${latest.title}"
    }
}

private fun historySubtitle(entry: HistoryEntry): String =
    "第 ${entry.episodeIndex + 1} 集 · ${entry.remainingLabel()}"

private fun watchlistLabel(status: WatchlistStatus): String = when (status) {
    WatchlistStatus.WANT_TO_WATCH -> "想看"
    WatchlistStatus.WATCHING -> "在看"
    WatchlistStatus.COMPLETED -> "看完"
}
