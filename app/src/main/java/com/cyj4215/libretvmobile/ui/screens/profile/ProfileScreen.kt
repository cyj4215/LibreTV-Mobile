package com.cyj4215.libretvmobile.ui.screens.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.cyj4215.libretvmobile.BuildConfig
import com.cyj4215.libretvmobile.data.local.HistoryActions
import com.cyj4215.libretvmobile.data.local.HistoryEntry
import com.cyj4215.libretvmobile.data.local.WatchlistActions
import com.cyj4215.libretvmobile.data.local.WatchlistEntry
import com.cyj4215.libretvmobile.data.local.WatchlistStatus
import com.cyj4215.libretvmobile.data.local.progressFraction
import com.cyj4215.libretvmobile.data.local.remainingLabel
import com.cyj4215.libretvmobile.data.repository.SettingsRepository
import com.cyj4215.libretvmobile.ui.components.ConfirmDialog
import com.cyj4215.libretvmobile.ui.components.CoverImage
import com.cyj4215.libretvmobile.ui.components.PaperButton
import com.cyj4215.libretvmobile.ui.components.PaperEmptyState
import com.cyj4215.libretvmobile.ui.components.PaperListRow
import com.cyj4215.libretvmobile.ui.components.PaperLoadingState
import com.cyj4215.libretvmobile.ui.components.PaperScaffold
import com.cyj4215.libretvmobile.ui.components.PaperOutlinedButton
import com.cyj4215.libretvmobile.ui.components.PaperSectionHeader
import com.cyj4215.libretvmobile.ui.components.PosterCard

@Composable
fun ProfileRoute(
    historyStore: HistoryActions,
    watchlistStore: WatchlistActions,
    settings: SettingsRepository,
    onResume: (HistoryEntry) -> Unit,
    onSearch: (String) -> Unit,
    onSources: () -> Unit,
    onLiveSources: () -> Unit,
    onSettings: () -> Unit,
) {
    val factory = viewModelFactory {
        initializer { ProfileViewModel(historyStore, watchlistStore, settings) }
    }
    val viewModel: ProfileViewModel = viewModel(factory = factory)
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.refresh() }

    ProfileScreen(
        state = state,
        onResume = onResume,
        onRemoveHistory = viewModel::removeHistory,
        onClearHistory = viewModel::clearHistory,
        onSearch = onSearch,
        onSources = onSources,
        onLiveSources = onLiveSources,
        onSettings = onSettings,
        onShowLiveTabChanged = viewModel::setShowLiveTab,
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
    onSources: () -> Unit = {},
    onLiveSources: () -> Unit = {},
    onSettings: () -> Unit = {},
    onShowLiveTabChanged: (Boolean) -> Unit = {},
    onSetWatchlistStatus: (String, WatchlistStatus) -> Unit = { _, _ -> },
    onRemoveWatchlist: (String) -> Unit = {},
) {
    var confirmClearHistory by remember { mutableStateOf(false) }
    var manageWatchlistVisible by remember { mutableStateOf(false) }
    var historyRemoveTarget by remember { mutableStateOf<HistoryEntry?>(null) }

    PaperScaffold(title = "我的") {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item { ServerBlock(state) }

            item { PaperSectionHeader(title = "管理") }
            item {
                Column {
                    PaperListRow(
                        title = "片源管理",
                        metadata = "添加、启用或测试点播片源",
                        trailing = "›",
                        onClick = onSources,
                    )
                    PaperListRow(
                        title = "直播源",
                        metadata = "管理直播订阅与节目单",
                        trailing = "›",
                        onClick = onLiveSources,
                    )
                    PaperListRow(
                        title = "设置",
                        metadata = "主题、播放、诊断与账号",
                        trailing = "›",
                        onClick = onSettings,
                    )
                }
            }

            item { PaperSectionHeader(title = "底边栏") }
            item {
                ShowLiveTabRow(
                    checked = state.showLiveTab,
                    onCheckedChange = onShowLiveTabChanged,
                )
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
                PaperSectionHeader(
                    title = "播放历史",
                    action = {
                        TextButton(
                            onClick = { confirmClearHistory = true },
                            enabled = state.history.isNotEmpty(),
                        ) { Text("清空") }
                    },
                )
            }
            if (state.loading) {
                item {
                    PaperLoadingState(message = "正在读取观看记录…")
                }
            } else if (state.history.isEmpty()) {
                item {
                    PaperEmptyState(
                        title = "还没有播放记录",
                        message = "去发现页找一部，播放后会自动记录在这里。",
                    )
                }
            } else {
                items(state.history, key = { "${it.source.id}|${it.vodId}" }) { entry ->
                    HistoryRow(
                        entry = entry,
                        onClick = { onResume(entry) },
                        onRemove = { historyRemoveTarget = entry },
                    )
                }
            }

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

            item {
                Text(
                    text = "本应用是非官方 LibreTV 客户端，不提供、不存储或分发视频内容。项目以 GPL-3.0 开源。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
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
private fun ShowLiveTabRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .semantics(mergeDescendants = true) {}
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "显示直播入口",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                     text = "开启后底边栏额外出现“直播”；关闭后保留发现、番剧、搜索和我的。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
        )
    }
}

@Composable
private fun ServerBlock(state: ProfileUiState) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = serverLabel(state.serverUrl),
            style = MaterialTheme.typography.headlineSmall,
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        Text(
            text = "LibreTV ${state.serverVersion ?: "尚未获取"} · App ${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        state.error?.let { message ->
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun HistoryRow(
    entry: HistoryEntry,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(vertical = 8.dp),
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
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f))
    }
}

private fun historySubtitle(entry: HistoryEntry): String =
    "第 ${entry.episodeIndex + 1} 集 · ${entry.remainingLabel()}"

private fun watchlistLabel(status: WatchlistStatus): String = when (status) {
    WatchlistStatus.WANT_TO_WATCH -> "想看"
    WatchlistStatus.WATCHING -> "在看"
    WatchlistStatus.COMPLETED -> "看完"
}

private fun serverLabel(baseUrl: String): String =
    baseUrl.removePrefix("https://").removePrefix("http://").trimEnd('/').ifBlank { "未连接" }
