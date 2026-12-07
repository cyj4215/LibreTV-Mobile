package com.cyj4215.libretvmobile.ui.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import com.cyj4215.libretvmobile.data.api.ImageUrlBuilder
import com.cyj4215.libretvmobile.data.api.RecommendPreference
import com.cyj4215.libretvmobile.data.api.RecommendSource
import com.cyj4215.libretvmobile.data.local.AppPreferences
import com.cyj4215.libretvmobile.data.local.HistoryEntry
import com.cyj4215.libretvmobile.data.local.HistoryStore
import com.cyj4215.libretvmobile.data.repository.DiscoverRepository
import com.cyj4215.libretvmobile.ui.components.DiscoverCard
import com.cyj4215.libretvmobile.ui.components.PaperEmptyState
import com.cyj4215.libretvmobile.ui.components.PaperErrorState
import com.cyj4215.libretvmobile.ui.components.PaperLoadingState
import com.cyj4215.libretvmobile.ui.components.PaperScaffold
import com.cyj4215.libretvmobile.ui.components.PaperSectionHeader
import com.cyj4215.libretvmobile.ui.components.PaperTabs
import com.cyj4215.libretvmobile.ui.components.PosterCard

private val sourceLabels = listOf("豆瓣热门", "新番放送", "影视热榜")
private val doubanTags = listOf("热门", "最新", "经典", "高分")
private val weekdays = listOf("全部", "周一", "周二", "周三", "周四", "周五", "周六", "周日")
private val hotLists = listOf(
    "douban_movie_weekly" to "电影周榜",
    "douban_tv_chinese" to "国产剧",
    "douban_tv_global" to "海外剧",
    "douban_show_chinese" to "国内综艺",
    "douban_show_global" to "海外综艺",
    "baidu_teleplay" to "百度热播剧",
)

@Composable
fun HomeRoute(
    discoverRepository: DiscoverRepository,
    historyStore: HistoryStore,
    preferences: AppPreferences,
    onSearch: (String) -> Unit,
    onOpenHistory: (HistoryEntry) -> Unit,
    onSources: () -> Unit,
    onSettings: () -> Unit,
) {
    val factory = viewModelFactory {
        initializer { HomeViewModel(discoverRepository, historyStore, preferences) }
    }
    val viewModel: HomeViewModel = viewModel(factory = factory)
    val state by viewModel.state.collectAsStateWithLifecycle()

    HomeScreen(
        state = state,
        onSearch = onSearch,
        onRefresh = viewModel::refresh,
        onPreferenceChange = viewModel::selectPreference,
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
    onOpenHistory: (HistoryEntry) -> Unit = {},
    onSources: () -> Unit = {},
    onSettings: () -> Unit = {},
) {
    var query by rememberSaveable { mutableStateOf("") }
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
                PaperTabs(
                    labels = sourceLabels,
                    selectedIndex = state.preference.source.ordinal,
                    onSelect = { index ->
                        onPreferenceChange(
                            state.preference.copy(
                                source = RecommendSource.entries[index],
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
            when {
                state.loading -> item {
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
                    items(state.items, key = { it.id.ifBlank { it.title } }) { item ->
                        val index = state.items.indexOf(item) + 1
                        DiscoverCard(
                            index = index,
                            item = item,
                            imageCandidates = ImageUrlBuilder.candidates(
                                baseUrl = state.serverBaseUrl,
                                rawUrl = item.cover,
                                mode = state.imageMode,
                            ),
                            onSearch = onSearch,
                        )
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
                                subtitle = "第 ${entry.episodeIndex + 1} 集",
                                onClick = { onOpenHistory(entry) },
                            )
                        }
                    }
                }
            }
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
            PaperTabs(
                labels = doubanTags,
                selectedIndex = doubanTags.indexOf(preference.doubanTag).coerceAtLeast(0),
                onSelect = { index ->
                    onPreferenceChange(preference.copy(doubanTag = doubanTags[index]))
                },
            )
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
            val selected = hotLists.indexOfFirst { it.first == preference.hotListId }.coerceAtLeast(0)
            PaperTabs(
                labels = hotLists.map { it.second },
                selectedIndex = selected,
                onSelect = { index ->
                    onPreferenceChange(preference.copy(hotListId = hotLists[index].first))
                },
            )
        }
    }
}

private fun serverLabel(baseUrl: String): String =
    baseUrl.removePrefix("https://").removePrefix("http://").trimEnd('/').ifBlank { "未连接" }
