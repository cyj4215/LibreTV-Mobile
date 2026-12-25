package com.cyj4215.libretvmobile.ui.screens.anime

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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

@Composable
fun AnimeSeasonScreen(
    state: AnimeZoneUiState,
    onOpenMode: (AnimeZoneMode) -> Unit = {},
    onRefresh: () -> Unit = {},
    onSelect: (AnimeCalendarSelection) -> Unit = {},
    onOpenAnime: (AnimeSummary) -> Unit = {},
) {
    PaperScaffold(
        title = "番剧",
        subtitle = listOf(state.seasonLabel, "当季放送").filter { it.isNotBlank() }.joinToString(" · "),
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
            state.loading && state.days.isEmpty() -> PaperLoadingState(
                message = "正在加载当季放送…",
                modifier = Modifier.fillMaxWidth(),
            )
            state.error != null && state.days.isEmpty() -> PaperErrorState(
                message = state.error,
                modifier = Modifier.padding(horizontal = 20.dp),
                onAction = onRefresh,
            )
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 100.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        AnimeModeTabs(current = AnimeZoneMode.SEASON, onOpenMode = onOpenMode)
                        PaperFilterChips(
                            labels = AnimeFormat.calendarTabs,
                            selectedIndex = tabIndexFor(state.selection),
                            onSelect = { index -> onSelect(selectionForTab(index)) },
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
                                text = "${state.visibleItems.size} 部",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                    )
                }
                if (state.visibleItems.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        PaperEmptyState(
                            title = "没有可显示的番剧",
                            message = "这个时段没有放送条目，可以切换其他星期或“全部”；也可能是本季数据尚未更新。",
                            actionLabel = "刷新",
                            onAction = onRefresh,
                        )
                    }
                } else {
                    items(state.visibleItems, key = { it.id }) { item ->
                        AnimeCard(item = item, onClick = { onOpenAnime(item) })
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

private fun tabIndexFor(selection: AnimeCalendarSelection): Int = when (selection) {
    AnimeCalendarSelection.Today -> 0
    is AnimeCalendarSelection.Weekday -> selection.weekday.coerceIn(1, 7)
    AnimeCalendarSelection.All -> 8
}

private fun selectionForTab(index: Int): AnimeCalendarSelection = when (index) {
    0 -> AnimeCalendarSelection.Today
    in 1..7 -> AnimeCalendarSelection.Weekday(index)
    else -> AnimeCalendarSelection.All
}
