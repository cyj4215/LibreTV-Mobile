package com.cyj4215.libretvmobile.ui.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.cyj4215.libretvmobile.data.api.DiscoverCatalog
import com.cyj4215.libretvmobile.data.api.ImageUrlBuilder
import com.cyj4215.libretvmobile.data.api.RecommendItem
import com.cyj4215.libretvmobile.data.api.RecommendPreference
import com.cyj4215.libretvmobile.data.api.RecommendSource
import com.cyj4215.libretvmobile.data.local.AppPreferences
import com.cyj4215.libretvmobile.data.local.HistoryEntry
import com.cyj4215.libretvmobile.data.local.HistoryStore
import com.cyj4215.libretvmobile.data.local.WatchlistActions
import com.cyj4215.libretvmobile.data.local.WatchlistEntry
import com.cyj4215.libretvmobile.data.local.WatchlistStatus
import com.cyj4215.libretvmobile.data.local.progressFraction
import com.cyj4215.libretvmobile.data.local.remainingLabel
import com.cyj4215.libretvmobile.data.repository.DiscoverRepository
import com.cyj4215.libretvmobile.ui.components.DiscoverCard
import com.cyj4215.libretvmobile.ui.components.PaperEmptyState
import com.cyj4215.libretvmobile.ui.components.PaperErrorState
import com.cyj4215.libretvmobile.ui.components.PaperLoadingState
import com.cyj4215.libretvmobile.ui.components.PaperScaffold
import com.cyj4215.libretvmobile.ui.components.PaperSectionHeader
import com.cyj4215.libretvmobile.ui.components.PaperTabs
import com.cyj4215.libretvmobile.ui.components.PosterCard

private val sourceEntries = listOf(
    RecommendSource.DOUBAN,
    RecommendSource.HOT_LIST,
    RecommendSource.BANGUMI,
)
private val sourceLabels = listOf("豆瓣热门", "豆瓣榜单", "新番放送")
private val weekdays = listOf("全部", "周一", "周二", "周三", "周四", "周五", "周六", "周日")

@Composable
fun HomeRoute(
    discoverRepository: DiscoverRepository,
    historyStore: HistoryStore,
    preferences: AppPreferences,
    watchlistStore: WatchlistActions,
    onSearch: (String) -> Unit,
    onOpenHistory: (HistoryEntry) -> Unit,
    onSources: () -> Unit,
    onSettings: () -> Unit,
) {
    val factory = viewModelFactory {
        initializer { HomeViewModel(discoverRepository, historyStore, preferences, watchlistStore) }
    }
    val viewModel: HomeViewModel = viewModel(factory = factory)
    val state by viewModel.state.collectAsStateWithLifecycle()

    HomeScreen(
        state = state,
        onSearch = onSearch,
        onRefresh = viewModel::refresh,
        onPreferenceChange = viewModel::selectPreference,
        onLoadMore = viewModel::loadMore,
        onRetryLoadMore = viewModel::retryLoadMore,
        onOpenHistory = onOpenHistory,
        onSources = onSources,
        onSettings = onSettings,
    )
}

@Composable
fun HomeScreen(
    state: HomeUiState,
    onSearch: (String) -> Unit = {},
    onRefresh: () -> Unit = {},
    onPreferenceChange: (RecommendPreference) -> Unit = {},
    onLoadMore: () -> Unit = {},
    onRetryLoadMore: () -> Unit = {},
    onOpenHistory: (HistoryEntry) -> Unit = {},
    onSources: () -> Unit = {},
    onSettings: () -> Unit = {},
) {
    var query by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    LaunchedEffect(state.preference) {
        listState.scrollToItem(0)
    }
    AutoLoadMoreEffect(
        state = state,
        listState = listState,
        onLoadMore = onLoadMore,
    )

    PaperScaffold(
        title = "发现",
        subtitle = "纸上影单 · ${serverLabel(state.serverBaseUrl)}",
        action = {
            Row {
                TextButton(onClick = onSources) { Text("片源") }
                TextButton(onClick = onSettings) { Text("设置") }
            }
        },
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                SearchEntry(
                    query = query,
                    onQueryChange = { query = it },
                    onSearch = { onSearch(query) },
                )
            }
            item {
                val selectedIndex = sourceEntries.indexOf(state.preference.source).coerceAtLeast(0)
                PaperTabs(
                    labels = sourceLabels,
                    selectedIndex = selectedIndex,
                    onSelect = { index ->
                        onPreferenceChange(
                            state.preference.copy(
                                source = sourceEntries[index],
                            ),
                        )
                    },
                )
            }
            item {
                RecommendationFilters(
                    preference = state.preference,
                    onPreferenceChange = onPreferenceChange,
                )
            }
            if (state.continueWatching.isNotEmpty()) {
                item {
                    PaperSectionHeader(title = "继续观看")
                }
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(
                            state.continueWatching,
                            key = { "continue:${it.source.id}|${it.vodId}" },
                        ) { entry ->
                            PosterCard(
                                title = entry.title,
                                posterUrl = entry.cover,
                                subtitle = historySubtitle(entry),
                                progress = entry.progressFraction(),
                                onClick = { onOpenHistory(entry) },
                            )
                        }
                    }
                }
            }
            when {
                state.loading && state.items.isEmpty() -> item {
                    PaperLoadingState(message = "正在加载推荐…")
                }
                state.error != null && state.items.isEmpty() -> item {
                    PaperErrorState(
                        message = state.error,
                        onAction = onRefresh,
                    )
                }
                state.items.isEmpty() && state.empty -> item {
                    PaperEmptyState(
                        title = "暂时没有推荐内容",
                        message = "换一个推荐源，或直接搜索片名。",
                        actionLabel = "重试",
                        onAction = onRefresh,
                    )
                }
                else -> {
                    if (state.error != null) {
                        item {
                            Text(
                                text = state.error,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    item {
                        PaperSectionHeader(
                            title = "影单",
                            action = {
                                TextButton(onClick = onRefresh) { Text("刷新") }
                            },
                        )
                    }
                    itemsIndexed(
                        items = state.items,
                        key = { _, item -> itemKey(item) },
                    ) { index, item ->
                        DiscoverCard(
                            index = index + 1,
                            item = item,
                            imageCandidates = ImageUrlBuilder.candidates(
                                baseUrl = state.serverBaseUrl,
                                rawUrl = item.cover,
                                mode = state.imageMode,
                            ),
                            onSearch = onSearch,
                        )
                    }
                    if (state.preference.source == RecommendSource.DOUBAN && state.items.isNotEmpty()) {
                        item {
                            PaginationFooter(
                                state = state,
                                onLoadMore = onLoadMore,
                                onRetryLoadMore = onRetryLoadMore,
                            )
                        }
                    }
                }
            }
            if (state.recentHistory.isNotEmpty()) {
                item {
                    PaperSectionHeader(title = "最近观看")
                }
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(state.recentHistory, key = { "${it.source.id}|${it.vodId}" }) { entry ->
                            PosterCard(
                                title = entry.title,
                                posterUrl = entry.cover,
                                subtitle = historySubtitle(entry),
                                progress = entry.progressFraction(),
                                onClick = { onOpenHistory(entry) },
                            )
                        }
                    }
                }
            }
            if (state.watchlist.isNotEmpty()) {
                item {
                    PaperSectionHeader(title = "片单")
                }
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(state.watchlist, key = { "watchlist:${it.id}" }) { entry ->
                            PosterCard(
                                title = entry.title,
                                posterUrl = entry.cover,
                                subtitle = watchlistLabel(entry),
                                onClick = { onSearch(entry.title) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AutoLoadMoreEffect(
    state: HomeUiState,
    listState: LazyListState,
    onLoadMore: () -> Unit,
) {
    val shouldLoadMore by remember(
        listState,
        state.preference,
        state.hasMore,
        state.loading,
        state.loadingMore,
        state.loadMoreError,
        state.items.size,
    ) {
        derivedStateOf {
            if (
                state.preference.source != RecommendSource.DOUBAN ||
                !state.hasMore ||
                state.loading ||
                state.loadingMore ||
                state.loadMoreError != null ||
                state.items.isEmpty()
            ) {
                return@derivedStateOf false
            }
            val layoutInfo = listState.layoutInfo
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: return@derivedStateOf false
            val hasScrolled = listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
            hasScrolled && lastVisible >= layoutInfo.totalItemsCount - 3
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) onLoadMore()
    }
}

@Composable
private fun PaginationFooter(
    state: HomeUiState,
    onLoadMore: () -> Unit,
    onRetryLoadMore: () -> Unit,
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
            TextButton(onClick = onRetryLoadMore) { Text("重试") }
        }
        state.endReached -> Text(
            text = "已显示全部 ${state.items.size} 部推荐",
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        state.hasMore -> TextButton(
            onClick = onLoadMore,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("加载更多")
        }
    }
}

@Composable
private fun SearchEntry(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.weight(1f),
            singleLine = true,
            label = { Text("搜索片名") },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        )
        TextButton(onClick = onSearch) { Text("搜索") }
    }
}

@Composable
private fun RecommendationFilters(
    preference: RecommendPreference,
    onPreferenceChange: (RecommendPreference) -> Unit,
) {
    when (preference.source) {
        RecommendSource.DOUBAN -> {
            PaperTabs(
                labels = listOf("电影", "剧集"),
                selectedIndex = if (preference.doubanType == "tv") 1 else 0,
                onSelect = { index ->
                    onPreferenceChange(
                        preference.copy(doubanType = if (index == 0) "movie" else "tv"),
                    )
                },
            )
            DiscoverCatalog.tagGroupsFor(preference.doubanType).forEach { group ->
                Text(
                    text = group.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                PaperTabs(
                    labels = group.tags,
                    selectedIndex = group.tags.indexOf(preference.doubanTag),
                    onSelect = { index ->
                        onPreferenceChange(
                            preference.copy(
                                source = RecommendSource.DOUBAN,
                                doubanTag = group.tags[index],
                            ),
                        )
                    },
                )
            }
        }
        RecommendSource.BANGUMI -> {
            val selected = preference.bangumiWeekday ?: 0
            PaperTabs(
                labels = weekdays,
                selectedIndex = selected,
                onSelect = { index ->
                    onPreferenceChange(
                        preference.copy(
                            bangumiWeekday = index.takeIf { it > 0 },
                        ),
                    )
                },
            )
        }
        RecommendSource.HOT_LIST -> {
            val selected = DiscoverCatalog.hotLists
                .indexOfFirst { it.id == preference.hotListId }
                .coerceAtLeast(0)
            PaperTabs(
                labels = DiscoverCatalog.hotLists.map { it.label },
                selectedIndex = selected,
                onSelect = { index ->
                    onPreferenceChange(
                        preference.copy(
                            source = RecommendSource.HOT_LIST,
                            hotListId = DiscoverCatalog.hotLists[index].id,
                        ),
                    )
                },
            )
        }
    }
}

private fun itemKey(item: RecommendItem): String =
    item.id.trim().ifBlank { item.title.trim() }

private fun historySubtitle(entry: HistoryEntry): String =
    "第 ${entry.episodeIndex + 1} 集 · ${entry.remainingLabel()}"

private fun watchlistLabel(entry: WatchlistEntry): String = when (entry.status) {
    WatchlistStatus.WANT_TO_WATCH -> "想看"
    WatchlistStatus.WATCHING -> "在看"
    WatchlistStatus.COMPLETED -> "看完"
}

private fun serverLabel(baseUrl: String): String =
    baseUrl.removePrefix("https://").removePrefix("http://").trimEnd('/').ifBlank { "未连接" }
