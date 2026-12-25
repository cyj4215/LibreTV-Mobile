package com.cyj4215.libretvmobile.ui.screens.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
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
import com.cyj4215.libretvmobile.data.repository.DiscoverRepository
import com.cyj4215.libretvmobile.ui.components.DiscoverBanner
import com.cyj4215.libretvmobile.ui.components.DiscoverCard
import com.cyj4215.libretvmobile.ui.components.PaperEmptyState
import com.cyj4215.libretvmobile.ui.components.PaperErrorState
import com.cyj4215.libretvmobile.ui.components.PaperLoadingState
import com.cyj4215.libretvmobile.ui.components.PaperOutlinedButton
import com.cyj4215.libretvmobile.ui.components.PaperScaffold
import com.cyj4215.libretvmobile.ui.components.PaperSectionHeader
import com.cyj4215.libretvmobile.ui.components.PaperTabFlow
import com.cyj4215.libretvmobile.ui.components.PaperTabs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import java.time.LocalDate

private val sourceEntries = listOf(
    RecommendSource.DOUBAN,
    RecommendSource.HOT_LIST,
)
private val sourceLabels = listOf("豆瓣热门", "豆瓣榜单")
private const val BANNER_SIZE = 5

@Composable
fun HomeRoute(
    discoverRepository: DiscoverRepository,
    preferences: AppPreferences,
    onSearch: (String) -> Unit,
    dataChanged: Flow<Unit> = emptyFlow(),
) {
    val factory = viewModelFactory {
        initializer { HomeViewModel(discoverRepository, preferences, dataChanged) }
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
    bannerAutoAdvanceMillis: Long = 5_000L,
) {
    val gridState = rememberLazyGridState()
    var filtersExpanded by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.preference) {
        gridState.scrollToItem(0)
    }
    AutoLoadMoreEffect(
        state = state,
        gridState = gridState,
        onLoadMore = onLoadMore,
    )

    PaperScaffold(
        title = "影视",
        subtitle = todayLabel(),
    ) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 100.dp),
            modifier = Modifier.fillMaxSize(),
            state = gridState,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            if (state.items.size >= 2) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    key(state.preference) {
                        DiscoverBanner(
                            items = state.items.take(BANNER_SIZE),
                            imageCandidates = { item -> candidates(state, item) },
                            onSearch = onSearch,
                            autoAdvanceMillis = bannerAutoAdvanceMillis,
                        )
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                val selectedIndex = sourceEntries.indexOf(state.preference.source).coerceAtLeast(0)
                PaperTabs(
                    labels = sourceLabels,
                    selectedIndex = selectedIndex,
                    onSelect = { index ->
                        onPreferenceChange(state.preference.copy(source = sourceEntries[index]))
                    },
                )
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = filterSummary(state.preference),
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        PaperOutlinedButton(
                            onClick = { filtersExpanded = !filtersExpanded },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Tune,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (filtersExpanded) "收起筛选" else "筛选")
                            Icon(
                                imageVector = if (filtersExpanded) {
                                    Icons.Outlined.ExpandLess
                                } else {
                                    Icons.Outlined.ExpandMore
                                },
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    AnimatedVisibility(
                        visible = filtersExpanded,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        RecommendationFilters(
                            preference = state.preference,
                            onPreferenceChange = onPreferenceChange,
                        )
                    }
                }
            }
            when {
                state.loading && state.items.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                    PaperLoadingState(message = "正在加载推荐…")
                }
                state.error != null && state.items.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                    PaperErrorState(
                        message = state.error,
                        onAction = onRefresh,
                    )
                }
                state.items.isEmpty() && state.empty -> item(span = { GridItemSpan(maxLineSpan) }) {
                    PaperEmptyState(
                        title = "暂时没有推荐内容",
                        message = "换一个推荐源，或直接到搜索页找片名。",
                        actionLabel = "重试",
                        onAction = onRefresh,
                    )
                }
                else -> {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            PaperSectionHeader(
                                title = "影单",
                                action = {
                                    TextButton(onClick = onRefresh) { Text("刷新") }
                                },
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Search,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = "点击按片名搜索片源",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    if (state.error != null) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                text = state.error,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    itemsIndexed(
                        items = state.items,
                        key = { _, item -> itemKey(item) },
                    ) { _, item ->
                        DiscoverCard(
                            item = item,
                            imageCandidates = candidates(state, item),
                            onSearch = onSearch,
                        )
                    }
                    if (state.preference.source == RecommendSource.DOUBAN && state.items.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            PaginationFooter(
                                state = state,
                                onLoadMore = onLoadMore,
                                onRetryLoadMore = onRetryLoadMore,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun candidates(state: HomeUiState, item: RecommendItem): List<String> =
    ImageUrlBuilder.candidates(
        baseUrl = state.serverBaseUrl,
        rawUrl = item.cover,
        mode = state.imageMode,
    )

@Composable
private fun AutoLoadMoreEffect(
    state: HomeUiState,
    gridState: LazyGridState,
    onLoadMore: () -> Unit,
) {
    val shouldLoadMore by remember(
        gridState,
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
            val layoutInfo = gridState.layoutInfo
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index
                ?: return@derivedStateOf false
            val hasScrolled = gridState.firstVisibleItemIndex > 0 ||
                gridState.firstVisibleItemScrollOffset > 0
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
private fun RecommendationFilters(
    preference: RecommendPreference,
    onPreferenceChange: (RecommendPreference) -> Unit,
) {
    when (preference.source) {
        RecommendSource.DOUBAN -> {
            PaperTabFlow(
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
                PaperTabFlow(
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
        RecommendSource.HOT_LIST -> {
            val selected = DiscoverCatalog.hotLists
                .indexOfFirst { it.id == preference.hotListId }
                .coerceAtLeast(0)
            PaperTabFlow(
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

private fun filterSummary(preference: RecommendPreference): String = when (preference.source) {
    RecommendSource.DOUBAN -> {
        val type = if (preference.doubanType == "tv") "剧集" else "电影"
        val tag = preference.doubanTag.ifBlank { DiscoverCatalog.DEFAULT_DOUBAN_TAG }
        "$type · $tag"
    }
    RecommendSource.HOT_LIST -> {
        DiscoverCatalog.hotLists
            .firstOrNull { it.id == preference.hotListId }
            ?.label
            ?: DiscoverCatalog.DEFAULT_HOT_LIST_ID
    }
}

private fun itemKey(item: RecommendItem): String =
    item.id.trim().ifBlank { item.title.trim() }

private fun todayLabel(): String {
    val date = LocalDate.now()
    val weekday = when (date.dayOfWeek.value) {
        1 -> "周一"
        2 -> "周二"
        3 -> "周三"
        4 -> "周四"
        5 -> "周五"
        6 -> "周六"
        else -> "周日"
    }
    return "${date.monthValue}月${date.dayOfMonth}日 $weekday"
}
