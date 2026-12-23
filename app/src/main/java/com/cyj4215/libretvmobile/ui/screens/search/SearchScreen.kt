package com.cyj4215.libretvmobile.ui.screens.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Search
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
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
import com.cyj4215.libretvmobile.ui.components.CoverImage
import com.cyj4215.libretvmobile.ui.components.PaperErrorState
import com.cyj4215.libretvmobile.ui.components.PaperLoadingState
import com.cyj4215.libretvmobile.ui.components.PaperEmptyState
import com.cyj4215.libretvmobile.ui.components.PaperButton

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
                is SearchUiState.Idle -> Column(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (state.recentQueries.isEmpty()) {
                        Text(
                            text = "输入关键词开始搜索",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "最近搜索",
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            TextButton(onClick = onClearRecent) { Text("清空") }
                        }
                        state.recentQueries.forEach { recent ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TextButton(
                                    onClick = { onRecentQuery(recent) },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(recent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = { onRemoveRecent(recent) }) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "删除 $recent",
                                    )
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
                    modifier = Modifier.padding(horizontal = 20.dp),
                ) {
                    PaperEmptyState(
                        title = "服务器没有可用片源",
                        message = "请先配置或启用一个点播片源，然后再搜索片名。",
                        actionLabel = "去配置片源",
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
                    if (state.failures.isNotEmpty()) {
                        Column(
                            modifier = Modifier.padding(horizontal = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "有 ${state.failures.size} 个片源暂时不可用",
                                style = MaterialTheme.typography.bodySmall,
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
                            TextButton(
                                onClick = onRetryFailed,
                                enabled = !state.retrying,
                            ) {
                                Text(if (state.retrying) "正在重试…" else "重试失败源")
                            }
                        }
                    } else if (state.failedSources > 0) {
                        Text(
                            text = "有 ${state.failedSources} 个片源暂时不可用",
                            modifier = Modifier.padding(horizontal = 20.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    if (state.groups.isEmpty()) {
                        PaperEmptyState(
                            title = "没有找到相关影片",
                            message = "可以换个关键词，或到片源管理检查可用片源。",
                            modifier = Modifier.padding(horizontal = 20.dp),
                            actionLabel = "去片源管理",
                            onAction = onConfigureSources,
                        )
                    } else {
                        Text(
                            text = "找到 ${state.movieCount} 部影片 · ${state.sourceCount} 个来源",
                            modifier = Modifier.padding(horizontal = 20.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(state.groups, key = { "${it.title}|${it.preferredItem.year}" }) { group ->
                                SearchGroupRow(group = group, onClick = { onOpenItem(group.preferredItem) })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FailureRow(failure: SearchFailure) {
    Column {
        Text(
            text = failure.sourceName,
            style = MaterialTheme.typography.bodyMedium,
        )
        if (failure.message.isNotBlank()) {
            Text(
                text = failure.message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SearchGroupRow(
    group: SearchGroup,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val posterModifier = Modifier
                .size(width = 76.dp, height = 108.dp)
                .clip(RoundedCornerShape(8.dp))
            CoverImage(
                rawUrl = group.preferredItem.pic,
                contentDescription = group.title,
                modifier = posterModifier,
                contentScale = ContentScale.Crop,
                fallbackText = group.title.take(1),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = group.title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium,
                )
                val meta = listOf(group.preferredItem.year, group.preferredItem.typeName)
                    .filter(String::isNotBlank)
                    .joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = "${group.sources.size} 个来源",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (group.preferredItem.remarks.isNotBlank()) {
                    Text(
                        text = group.preferredItem.remarks,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
