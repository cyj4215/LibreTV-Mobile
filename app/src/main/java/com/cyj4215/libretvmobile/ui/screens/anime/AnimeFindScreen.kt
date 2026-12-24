package com.cyj4215.libretvmobile.ui.screens.anime

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.cyj4215.libretvmobile.data.api.AnimeSearchVariant
import com.cyj4215.libretvmobile.data.api.AnimeSearchVariants
import com.cyj4215.libretvmobile.data.api.AnimeSummary
import com.cyj4215.libretvmobile.data.api.SearchItem
import com.cyj4215.libretvmobile.data.repository.AnimeRepository
import com.cyj4215.libretvmobile.data.repository.SearchRepository
import com.cyj4215.libretvmobile.ui.components.FailureRow
import com.cyj4215.libretvmobile.ui.components.PaperEmptyState
import com.cyj4215.libretvmobile.ui.components.PaperErrorState
import com.cyj4215.libretvmobile.ui.components.PaperLoadingState
import com.cyj4215.libretvmobile.ui.components.PaperOutlinedButton
import com.cyj4215.libretvmobile.ui.components.PaperScaffold
import com.cyj4215.libretvmobile.ui.components.SearchGroupRow

@Composable
fun AnimeFindRoute(
    initial: AnimeSummary,
    animeRepository: AnimeRepository,
    searchRepository: SearchRepository,
    onBack: () -> Unit,
    onOpenItem: (SearchItem) -> Unit,
    onOpenSearch: (String) -> Unit,
    onConfigureSources: () -> Unit,
) {
    val factory = viewModelFactory {
        initializer { AnimeFindViewModel(initial, animeRepository, searchRepository) }
    }
    val viewModel: AnimeFindViewModel = viewModel(factory = factory)
    val state by viewModel.state.collectAsStateWithLifecycle()
    AnimeFindScreen(
        state = state,
        onBack = onBack,
        onSearchWith = viewModel::searchWith,
        onRetry = viewModel::retry,
        onRetryFailedSources = viewModel::retryFailedSources,
        onOpenItem = onOpenItem,
        onOpenSearch = onOpenSearch,
        onConfigureSources = onConfigureSources,
    )
}

@Composable
fun AnimeFindScreen(
    state: AnimeFindUiState,
    onBack: () -> Unit = {},
    onSearchWith: (AnimeSearchVariant) -> Unit = {},
    onRetry: () -> Unit = {},
    onRetryFailedSources: () -> Unit = {},
    onOpenItem: (SearchItem) -> Unit = {},
    onOpenSearch: (String) -> Unit = {},
    onConfigureSources: () -> Unit = {},
) {
    val primaryQuery = state.variants.firstOrNull()?.query ?: state.anime.displayTitle
    PaperScaffold(
        title = "找片源",
        subtitle = "《${state.anime.displayTitle}》",
        leading = { TextButton(onClick = onBack) { Text("返回") } },
        action = {
            TextButton(onClick = { onOpenSearch(primaryQuery) }) { Text("去搜索页") }
        },
    ) {
        when (state.status) {
            AnimeFindStatus.Loading -> FindLoading(state)
            AnimeFindStatus.NoSources -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
            ) {
                PaperEmptyState(
                    title = "没有可用片源",
                    message = "找片源需要至少一个已启用的点播片源。请先到片源管理配置或启用片源，再回来重试。",
                    actionLabel = "去配置片源",
                    onAction = onConfigureSources,
                )
                TextButton(onClick = onRetry) { Text("重试") }
            }
            AnimeFindStatus.Error -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PaperErrorState(
                    message = state.error ?: "搜索失败，请稍后重试",
                    modifier = Modifier.fillMaxWidth(),
                    onAction = onRetry,
                )
                TriedVariantsText(state)
                VariantActions(state = state, enabled = true, onSearchWith = onSearchWith)
                TextButton(onClick = { onOpenSearch(primaryQuery) }) { Text("去搜索页") }
            }
            AnimeFindStatus.Empty, AnimeFindStatus.Success -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (state.status == AnimeFindStatus.Empty) {
                    item {
                        val hasFailures = state.failures.isNotEmpty()
                        PaperEmptyState(
                            title = "暂时没搜到可播放的源",
                            message = if (hasFailures) {
                                "有片源请求失败，可能并不是真的没有资源。可以先重试失败源，或换名字再搜。"
                            } else {
                                emptyMessage(state)
                            },
                            actionLabel = if (hasFailures) null else "重试",
                            onAction = if (hasFailures) null else onRetry,
                        )
                    }
                } else {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "找到 ${state.groups.size} 部影片 · ${state.repositoryCount} 个来源",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TriedVariantsText(state)
                        }
                    }
                }
                if (state.failures.isNotEmpty()) {
                    item { FailureSection(state = state, onRetryFailedSources = onRetryFailedSources) }
                }
                if (state.status == AnimeFindStatus.Success) {
                    items(state.groups, key = { findGroupKey(it) }) { group ->
                        SearchGroupRow(
                            group = group.group,
                            onClick = { onOpenItem(group.group.preferredItem) },
                            matchLabel = group.matched.role,
                        )
                    }
                }
                item {
                    VariantActions(
                        state = state,
                        enabled = !state.retrying,
                        onSearchWith = onSearchWith,
                    )
                }
                item { SearchPageFooter(onOpenSearch = { onOpenSearch(primaryQuery) }) }
            }
        }
    }
}

@Composable
private fun FindLoading(state: AnimeFindUiState) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PaperLoadingState(
            message = state.currentQuery?.let { "正在用「$it」搜索已启用的片源…" } ?: "正在准备搜索…",
            modifier = Modifier.fillMaxWidth(),
        )
        TriedVariantsText(state)
        if (state.pending.isNotEmpty()) {
            Text(
                text = "当前名字没有结果时，会继续用：${state.pending.joinToString("、") { it.role }}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TriedVariantsText(state: AnimeFindUiState) {
    if (state.tried.isEmpty()) return
    Text(
        text = "已尝试：${state.tried.joinToString("、") { "${it.role}「${it.query}」" }}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VariantActions(
    state: AnimeFindUiState,
    enabled: Boolean,
    onSearchWith: (AnimeSearchVariant) -> Unit,
) {
    if (state.variants.size <= 1) return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "换名字再搜",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            state.variants.forEach { variant ->
                PaperOutlinedButton(
                    onClick = { onSearchWith(variant) },
                    enabled = enabled,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = variantActionLabel(variant),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun FailureSection(
    state: AnimeFindUiState,
    onRetryFailedSources: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "有 ${state.failures.size} 个片源暂时不可用",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
        state.failures.forEach { failure -> FailureRow(failure) }
        state.retryError?.let { error ->
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        TextButton(
            onClick = onRetryFailedSources,
            enabled = !state.retrying,
        ) {
            Text(if (state.retrying) "正在重试失败源…" else "重试失败源")
        }
    }
}

@Composable
private fun SearchPageFooter(onOpenSearch: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = "没有想看的？也可以到搜索页换个关键词。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = onOpenSearch) { Text("去搜索页") }
    }
}

private fun variantActionLabel(variant: AnimeSearchVariant): String {
    if (variant.role != AnimeSearchVariants.ROLE_ALIAS) return "用${variant.role}再搜"
    val query = if (variant.query.length > 12) variant.query.take(12) + "…" else variant.query
    return "用别名「$query」再搜"
}

private fun emptyMessage(state: AnimeFindUiState): String {
    val tried = state.tried.joinToString("、") { "${it.role}「${it.query}」" }
    return if (tried.isBlank()) {
        "没有可用于搜索的标题，可以到搜索页手动输入片名。"
    } else {
        "已尝试：$tried。新番可能还没更新，或片源里暂时没有；可以换个名字再搜，或稍后再试。"
    }
}

private fun findGroupKey(group: AnimeFindGroup): String =
    "${group.group.title}|${group.group.preferredItem.year}|${group.matched.query}"
