package com.cyj4215.libretvmobile.ui.screens.live

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.cyj4215.libretvmobile.data.api.LiveChannel
import com.cyj4215.libretvmobile.data.repository.LiveRepository
import com.cyj4215.libretvmobile.player.PlaybackRequest
import com.cyj4215.libretvmobile.ui.components.PaperBadge
import com.cyj4215.libretvmobile.ui.components.PaperEmptyState
import com.cyj4215.libretvmobile.ui.components.PaperErrorState
import com.cyj4215.libretvmobile.ui.components.PaperLoadingState
import com.cyj4215.libretvmobile.ui.components.PaperScaffold
import com.cyj4215.libretvmobile.ui.components.PaperSectionHeader
import com.cyj4215.libretvmobile.ui.components.PaperTabs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

@Composable
fun LiveRoute(
    repository: LiveRepository,
    onOpenChannel: (PlaybackRequest.Live) -> Unit,
    dataChanged: Flow<Unit> = emptyFlow(),
) {
    val factory = viewModelFactory {
        initializer { LiveViewModel(repository, dataChanged) }
    }
    val viewModel: LiveViewModel = viewModel(factory = factory)
    val state by viewModel.state.collectAsStateWithLifecycle()

    LiveScreen(
        state = state,
        visibleChannels = viewModel.visibleChannels(),
        onRefresh = viewModel::refresh,
        onGroupSelected = viewModel::selectGroup,
        onQueryChanged = viewModel::setQuery,
        onFavorite = viewModel::toggleFavorite,
        onLoadEpg = viewModel::loadEpg,
        onRetryEpg = viewModel::retryEpg,
        onOpenChannel = { channel ->
            viewModel.rememberChannel(channel)
            onOpenChannel(viewModel.buildPlaybackRequest(channel))
        },
    )
}

@Composable
fun LiveScreen(
    state: LiveUiState,
    visibleChannels: List<LiveChannel>,
    onRefresh: () -> Unit = {},
    onGroupSelected: (String?) -> Unit = {},
    onQueryChanged: (String) -> Unit = {},
    onFavorite: (LiveChannel) -> Unit = {},
    onLoadEpg: (LiveChannel) -> Unit = {},
    onRetryEpg: (LiveChannel) -> Unit = {},
    onOpenChannel: (LiveChannel) -> Unit = {},
) {
    PaperScaffold(
        title = "直播",
        subtitle = "频道与节目单",
        action = { TextButton(onClick = onRefresh) { Text("刷新") } },
    ) {
        when (state) {
            is LiveUiState.Loading -> PaperLoadingState(
                message = "正在加载直播频道…",
                modifier = Modifier.fillMaxWidth(),
            )
            is LiveUiState.Error -> PaperErrorState(
                message = state.message,
                modifier = Modifier.padding(horizontal = 20.dp),
                onAction = onRefresh,
            )
            is LiveUiState.Empty -> PaperEmptyState(
                title = "没有可用直播频道",
                message = "可以到“设置 → 数据源 → 直播源”添加 M3U 订阅，或在服务端配置默认直播源后刷新。",
                modifier = Modifier.padding(horizontal = 20.dp),
                actionLabel = "重试",
                onAction = onRefresh,
            )
            is LiveUiState.Content -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item {
                        OutlinedTextField(
                            value = state.query,
                            onValueChange = onQueryChanged,
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("搜索频道") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Search,
                                    contentDescription = null,
                                )
                            },
                        )
                    }
                    item {
                        PaperTabs(
                            labels = listOf("全部") + state.groups,
                            selectedIndex = state.groups.indexOf(state.selectedGroup) + 1,
                            onSelect = { index -> onGroupSelected(state.groups.getOrNull(index - 1)) },
                        )
                    }
                    state.lastChannel?.let { channel ->
                        item {
                            PaperSectionHeader(title = "上次频道")
                            LiveChannelRow(
                                channel = channel,
                                epg = state.epgByChannel[channel.url],
                                favorite = channel.url in state.favorites,
                                onVisible = { onLoadEpg(channel) },
                                onFavorite = { onFavorite(channel) },
                                onRetryEpg = { onRetryEpg(channel) },
                                onClick = { onOpenChannel(channel) },
                            )
                        }
                    }
                    val favoriteChannels = state.channels.filter { it.url in state.favorites }
                    if (favoriteChannels.isNotEmpty()) {
                        item {
                            PaperSectionHeader(title = "收藏")
                        }
                        items(favoriteChannels, key = { "fav:${it.url}" }) { channel ->
                            LiveChannelRow(
                                channel = channel,
                                epg = state.epgByChannel[channel.url],
                                favorite = true,
                                onVisible = { onLoadEpg(channel) },
                                onFavorite = { onFavorite(channel) },
                                onRetryEpg = { onRetryEpg(channel) },
                                onClick = { onOpenChannel(channel) },
                            )
                        }
                    }
                    item {
                        PaperSectionHeader(
                            title = "频道",
                            action = {
                                Text(
                                    text = "${visibleChannels.size} 个",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                        )
                    }
                    if (visibleChannels.isEmpty()) {
                        item {
                            PaperEmptyState(
                                title = "没有匹配频道",
                                message = "换一个分组或关键词。按节目名称搜索前，需先浏览频道加载节目单。",
                            )
                        }
                    } else {
                        items(visibleChannels, key = LiveChannel::url) { channel ->
                            LiveChannelRow(
                                channel = channel,
                                epg = state.epgByChannel[channel.url],
                                favorite = channel.url in state.favorites,
                                epgError = channel.url in state.epgErrors,
                                onVisible = { onLoadEpg(channel) },
                                onFavorite = { onFavorite(channel) },
                                onRetryEpg = { onRetryEpg(channel) },
                                onClick = { onOpenChannel(channel) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveChannelRow(
    channel: LiveChannel,
    epg: com.cyj4215.libretvmobile.data.api.LiveEpg?,
    favorite: Boolean,
    onClick: () -> Unit,
    onFavorite: () -> Unit,
    onVisible: () -> Unit,
    onRetryEpg: () -> Unit,
    epgError: Boolean = false,
) {
    LaunchedEffect(channel.url) { onVisible() }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant,
                        RoundedCornerShape(8.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = channel.name.take(2),
                    maxLines = 1,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = channel.name,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (channel.group.isNotBlank()) {
                        PaperBadge(text = channel.group)
                    }
                }
                Text(
                    text = buildProgramText(epg, epgError),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (epgError) {
                    TextButton(onClick = onRetryEpg) { Text("重试节目单") }
                }
            }
            IconButton(onClick = onFavorite) {
                Icon(
                    imageVector = if (favorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = if (favorite) "取消收藏 ${channel.name}" else "收藏 ${channel.name}",
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

private fun buildProgramText(
    epg: com.cyj4215.libretvmobile.data.api.LiveEpg?,
    epgError: Boolean,
): String = when {
    epg?.current != null && epg.next != null -> "${epg.current.title}  /  接下来：${epg.next.title}"
    epg?.current != null -> epg.current.title
    epgError -> "节目单暂不可用"
    else -> "直播频道"
}
