package com.cyj4215.libretvmobile.ui.screens.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.cyj4215.libretvmobile.data.api.SearchFailure
import com.cyj4215.libretvmobile.data.api.SearchItem
import com.cyj4215.libretvmobile.data.local.RecentSearchActions
import com.cyj4215.libretvmobile.data.repository.SearchRepository
import com.cyj4215.libretvmobile.ui.components.FailureRow
import com.cyj4215.libretvmobile.ui.components.SearchGroupRow
import com.cyj4215.libretvmobile.ui.components.PaperErrorState
import com.cyj4215.libretvmobile.ui.components.PaperLoadingState
import com.cyj4215.libretvmobile.ui.components.PaperEmptyState
import com.cyj4215.libretvmobile.ui.components.PaperButton
import com.cyj4215.libretvmobile.ui.components.PaperCard
import com.cyj4215.libretvmobile.ui.components.PaperSectionHeader

@Composable
fun SearchRoute(
    repository: SearchRepository,
    recentSearchStore: RecentSearchActions,
    initialQuery: String,
    onOpenItem: (SearchItem) -> Unit,
    onConfigureSources: () -> Unit,
) {
    val factory = viewModelFactory {
        initializer { SearchViewModel(repository, recentSearchStore) }
    }
    val viewModel: SearchViewModel = viewModel(factory = factory)
    val state by viewModel.state.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf(initialQuery) }

    LaunchedEffect(initialQuery) {
        if (initialQuery.isNotBlank()) viewModel.search(initialQuery)
    }

    SearchScreen(
        query = query,
        state = state,
        onQueryChanged = { query = it },
        onClearQuery = {
            query = ""
            viewModel.clearQuery()
        },
        onSearch = { viewModel.search(query) },
        onRetry = viewModel::retry,
        onRetryFailed = viewModel::retryFailedSources,
        onRecentQuery = { recent ->
            query = recent
            viewModel.search(recent)
        },
        onRemoveRecent = viewModel::removeRecentQuery,
        onClearRecent = viewModel::clearRecentQueries,
        onOpenItem = onOpenItem,
        onConfigureSources = onConfigureSources,
    )
}

@Composable
fun SearchScreen(
    query: String,
    state: SearchUiState,
    onQueryChanged: (String) -> Unit = {},
    onClearQuery: () -> Unit = {},
    onSearch: () -> Unit = {},
    onRetry: () -> Unit = {},
    onRetryFailed: () -> Unit = {},
    onRecentQuery: (String) -> Unit = {},
    onRemoveRecent: (String) -> Unit = {},
    onClearRecent: () -> Unit = {},
    onOpenItem: (SearchItem) -> Unit = {},
    onConfigureSources: () -> Unit = {},
) {
    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChanged,
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    label = { Text("搜索片名") },
                    leadingIcon = {
                        Icon(imageVector = Icons.Outlined.Search, contentDescription = null)
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = onClearQuery) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "清除搜索词",
                                )
                            }
                        }
                    },
                )
                PaperButton(
                    onClick = onSearch,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                ) { Text("搜索") }
            }

            when (state) {
                is SearchUiState.Idle -> LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                ) {
                    if (state.recentQueries.isEmpty()) {
                        item {
                            PaperEmptyState(
                                title = "开始找片",
                                message = "输入片名关键词，一次搜索所有已启用的点播片源。",
                            )
                        }
                    } else {
                        item {
                            PaperCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
                                Column {
                                    PaperSectionHeader(
                                        title = "最近搜索",
                                        action = {
                                            TextButton(onClick = onClearRecent) { Text("清空") }
                                        },
                                    )
                                    state.recentQueries.forEachIndexed { index, recent ->
                                        RecentSearchRow(
                                            query = recent,
                                            onClick = { onRecentQuery(recent) },
                                            onRemove = { onRemoveRecent(recent) },
                                        )
                                        if (index != state.recentQueries.lastIndex) {
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                is SearchUiState.Loading -> PaperLoadingState(
                    message = "正在搜索多个片源…",
                    modifier = Modifier.fillMaxWidth(),
                )
                is SearchUiState.NoSources -> Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                ) {
                    PaperEmptyState(
                        title = "还没有可用的点播片源",
                        message = "请先配置或启用一个点播片源，然后再搜索片名。",
                        actionLabel = "去片源管理",
                        onAction = onConfigureSources,
                    )
                    TextButton(onClick = onRetry) { Text("重试") }
                }
                is SearchUiState.Error -> PaperErrorState(
                    message = state.message,
                    modifier = Modifier.padding(horizontal = 20.dp),
                    onAction = onRetry,
                )
                is SearchUiState.Success -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (state.failures.isNotEmpty()) {
                            item {
                                SearchFailureCard(
                                    state = state,
                                    onRetryFailed = onRetryFailed,
                                )
                            }
                        } else if (state.failedSources > 0) {
                            item {
                                Text(
                                    text = "有 ${state.failedSources} 个片源暂时不可用",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                        if (state.groups.isEmpty()) {
                            item {
                                PaperEmptyState(
                                    title = "没有找到相关影片",
                                    message = "可以换个关键词，或到片源管理检查可用片源。",
                                    actionLabel = "去片源管理",
                                    onAction = onConfigureSources,
                                )
                            }
                        } else {
                            item {
                                Text(
                                    text = "找到 ${state.movieCount} 部影片 · ${state.sourceCount} 个来源",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            itemsIndexed(
                                items = state.groups,
                                key = { _, group -> "${group.title}|${group.preferredItem.year}" },
                            ) { _, group ->
                                SearchGroupRow(
                                    group = group,
                                    onClick = { onOpenItem(group.preferredItem) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentSearchRow(
    query: String,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = Icons.Outlined.History,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(
            onClick = onClick,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
        ) {
            Text(
                text = query,
                modifier = Modifier.fillMaxWidth(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        IconButton(onClick = onRemove) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "删除 $query",
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SearchFailureCard(
    state: SearchUiState.Success,
    onRetryFailed: () -> Unit,
) {
    PaperCard(contentPadding = PaddingValues(14.dp)) {
        Text(
            text = "有 ${state.failures.size} 个片源暂时不可用",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.error,
        )
        state.failures.forEach { failure ->
            FailureRow(failure)
        }
        state.retryError?.let { error ->
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(
                onClick = onRetryFailed,
                enabled = !state.retrying,
            ) {
                Text(if (state.retrying) "正在重试…" else "重试失败源")
            }
        }
    }
}
