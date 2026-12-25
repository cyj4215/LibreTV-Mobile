package com.cyj4215.libretvmobile.ui.screens.anime

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cyj4215.libretvmobile.data.api.AnimeSummary
import com.cyj4215.libretvmobile.ui.components.PaperEmptyState
import com.cyj4215.libretvmobile.ui.components.PaperErrorState
import com.cyj4215.libretvmobile.ui.components.PaperFilterChips
import com.cyj4215.libretvmobile.ui.components.PaperLoadingState
import com.cyj4215.libretvmobile.ui.components.PaperScaffold
import com.cyj4215.libretvmobile.ui.components.PaperSectionHeader
import com.cyj4215.libretvmobile.ui.components.PaperTabs

@Composable
fun AnimeCatalogScreen(
    state: AnimeCatalogUiState,
    onOpenMode: (AnimeZoneMode) -> Unit = {},
    onRefresh: () -> Unit = {},
    onSelectGenre: (String) -> Unit = {},
    onLoadMore: () -> Unit = {},
    onOpenAnime: (AnimeSummary) -> Unit = {},
) {
    PaperScaffold(
        title = "番剧",
        subtitle = "类型浏览 · 资料来自 Bangumi",
        action = {
            TextButton(
                onClick = onRefresh,
                enabled = !state.loading && !state.refreshing,
            ) {
                Text(if (state.refreshing) "刷新中…" else "刷新")
            }
        },
    ) {
        when {
            state.loading && state.items.isEmpty() -> PaperLoadingState(
                message = "正在加载番剧…",
                modifier = Modifier.fillMaxWidth(),
            )
            state.error != null && state.items.isEmpty() -> PaperErrorState(
                message = state.error,
                modifier = Modifier.padding(horizontal = 20.dp),
                onAction = onRefresh,
            )
            else -> {
                val gridState = rememberLazyGridState()
                AutoLoadMoreEffect(state = state, gridState = gridState, onLoadMore = onLoadMore)
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 100.dp),
                    state = gridState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            AnimeModeTabs(current = AnimeZoneMode.CATALOG, onOpenMode = onOpenMode)
                            PaperFilterChips(
                                labels = state.genres,
                                selectedIndex = state.genres.indexOf(state.selectedGenre).coerceAtLeast(0),
                                onSelect = { index -> state.genres.getOrNull(index)?.let(onSelectGenre) },
                            )
                            if (state.stale && state.error != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = "刷新失败：${state.error}，当前显示上次结果",
                                        modifier = Modifier.weight(1f),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                    TextButton(onClick = onRefresh) { Text("重试") }
                                }
                            }
                        }
                    }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        PaperSectionHeader(
                            title = state.sectionTitle,
                            action = {
                                Text(
                                    text = if (state.total > 0) "共 ${state.total} 部" else "${state.items.size} 部",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                        )
                    }
                    if (state.items.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            PaperEmptyState(
                                title = "没有找到这类番剧",
                                message = "可以换一个类型，或刷新重试；也可能是 Bangumi 暂时没有返回这类内容。",
                                actionLabel = "刷新",
                                onAction = onRefresh,
                            )
                        }
                    } else {
                        items(state.items, key = { it.id }) { item ->
                            AnimeCard(item = item, onClick = { onOpenAnime(item) })
                        }
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            CatalogFooter(state = state, onLoadMore = onLoadMore)
                        }
                    }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            text = "番剧资料来自 Bangumi 番组计划，仅供检索参考，不代表片源可用。",
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp, bottom = 12.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun AnimeModeTabs(
    current: AnimeZoneMode,
    onOpenMode: (AnimeZoneMode) -> Unit,
) {
    PaperTabs(
        labels = AnimeZoneMode.entries.map { it.label },
        selectedIndex = current.ordinal,
        onSelect = { index ->
            val mode = AnimeZoneMode.entries.getOrNull(index) ?: return@PaperTabs
            if (mode != current) onOpenMode(mode)
        },
    )
}

@Composable
private fun AutoLoadMoreEffect(
    state: AnimeCatalogUiState,
    gridState: LazyGridState,
    onLoadMore: () -> Unit,
) {
    val shouldLoadMore by remember(
        gridState,
        state.selectedGenre,
        state.loading,
        state.refreshing,
        state.loadingMore,
        state.error,
        state.loadMoreError,
        state.endReached,
        state.items.size,
    ) {
        derivedStateOf {
            if (
                state.loading ||
                state.refreshing ||
                state.loadingMore ||
                state.error != null ||
                state.loadMoreError != null ||
                state.endReached ||
                state.items.isEmpty()
            ) {
                return@derivedStateOf false
            }
            val layoutInfo = gridState.layoutInfo
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index
                ?: return@derivedStateOf false
            val hasScrolled = gridState.firstVisibleItemIndex > 0 ||
                gridState.firstVisibleItemScrollOffset > 0
            hasScrolled && lastVisible >= layoutInfo.totalItemsCount - 4
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) onLoadMore()
    }
}

@Composable
private fun CatalogFooter(
    state: AnimeCatalogUiState,
    onLoadMore: () -> Unit,
) {
    when {
        state.loadingMore -> Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
            )
            Text(
                text = "正在加载更多…",
                modifier = Modifier.padding(start = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        state.loadMoreError != null -> Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = state.loadMoreError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            TextButton(onClick = onLoadMore) { Text("重试") }
        }
        state.endReached -> Text(
            text = if (state.total > state.items.size) {
                "已显示 ${state.items.size} 部"
            } else {
                "已显示全部 ${state.items.size} 部"
            },
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        else -> TextButton(
            onClick = onLoadMore,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("加载更多")
        }
    }
}
