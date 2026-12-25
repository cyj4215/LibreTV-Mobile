package com.cyj4215.libretvmobile.ui.screens.live

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.cyj4215.libretvmobile.data.api.LiveSourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.data.repository.LiveRepository
import com.cyj4215.libretvmobile.ui.components.ConfirmDialog
import com.cyj4215.libretvmobile.ui.components.PaperBadge
import com.cyj4215.libretvmobile.ui.components.PaperButton
import com.cyj4215.libretvmobile.ui.components.PaperCard
import com.cyj4215.libretvmobile.ui.components.PaperEmptyState
import com.cyj4215.libretvmobile.ui.components.PaperErrorState
import com.cyj4215.libretvmobile.ui.components.PaperLoadingState
import com.cyj4215.libretvmobile.ui.components.PaperScaffold
import com.cyj4215.libretvmobile.ui.components.PaperSectionHeader
import java.net.URI

@Composable
fun LiveSourcesRoute(
    repository: LiveRepository,
    onBack: () -> Unit,
) {
    val factory = viewModelFactory {
        initializer { LiveSourcesViewModel(repository) }
    }
    val viewModel: LiveSourcesViewModel = viewModel(factory = factory)
    val state by viewModel.state.collectAsStateWithLifecycle()

    LiveSourcesScreen(
        state = state,
        onBack = onBack,
        onRefresh = viewModel::refresh,
        onToggle = viewModel::toggle,
        onAddManual = viewModel::addManual,
        onUpdateManual = viewModel::updateManual,
        onDeleteManual = viewModel::deleteManual,
        onDeleteDirect = viewModel::deleteDirect,
    )
}

@Composable
fun LiveSourcesScreen(
    state: LiveSourcesUiState,
    onBack: () -> Unit = {},
    onRefresh: () -> Unit = {},
    onToggle: (String, Boolean) -> Unit = { _, _ -> },
    onAddManual: (String, String, String?) -> Unit = { _, _, _ -> },
    onUpdateManual: (String, String, String, String?) -> Unit = { _, _, _, _ -> },
    onDeleteManual: (String) -> Unit = {},
    onDeleteDirect: (String) -> Unit = {},
) {
    var addDialogVisible by remember { mutableStateOf(false) }
    var editTarget by remember { mutableStateOf<LiveSourceConfig?>(null) }
    var deleteTarget by remember { mutableStateOf<LiveSourceConfig?>(null) }
    PaperScaffold(
        title = "直播源",
        subtitle = "M3U 订阅与节目单",
        leading = { TextButton(onClick = onBack) { Text("返回") } },
        action = { TextButton(onClick = onRefresh) { Text("刷新") } },
    ) {
        when (state) {
            is LiveSourcesUiState.Loading -> PaperLoadingState(
                message = "正在加载直播源…",
                modifier = Modifier.fillMaxWidth(),
            )
            is LiveSourcesUiState.Error -> PaperErrorState(
                message = state.message,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                onAction = onRefresh,
            )
            is LiveSourcesUiState.Success -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                state.warning?.let { warning ->
                    item {
                        Text(
                            text = warning,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                item { PaperSectionHeader(title = "已配置") }
                if (state.sources.isEmpty()) {
                    item {
                        PaperEmptyState(
                            title = "还没有直播源",
                            message = "可以点击下方“添加直播源”手动填写 M3U 订阅地址，或在服务端配置默认直播源后刷新。",
                        )
                    }
                } else {
                    items(state.sources, key = { it.id }) { source ->
                        LiveSourceRow(
                            source = source,
                            onToggle = { enabled -> onToggle(source.id, enabled) },
                            onEdit = { editTarget = source },
                            onDelete = { deleteTarget = source },
                        )
                    }
                }
                item {
                    PaperButton(
                        onClick = { addDialogVisible = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("添加直播源")
                    }
                }
            }
        }
    }

    if (addDialogVisible) {
        LiveSourceDialog(
            title = "添加直播源",
            confirmLabel = "添加",
            initial = null,
            onDismiss = { addDialogVisible = false },
            onConfirm = { name, url, epg ->
                addDialogVisible = false
                onAddManual(name, url, epg)
            },
        )
    }

    editTarget?.let { target ->
        LiveSourceDialog(
            title = "编辑直播源",
            confirmLabel = "保存",
            initial = target,
            onDismiss = { editTarget = null },
            onConfirm = { name, url, epg ->
                editTarget = null
                onUpdateManual(target.id, name, url, epg)
            },
        )
    }

    deleteTarget?.let { target ->
        val isManual = SourceOrigin.MANUAL in target.origins
        ConfirmDialog(
            title = "删除直播源",
            message = if (isManual) {
                "将从本机移除「${target.name}」。若该源同时由服务端或订阅下发，仅移除手动添加部分。"
            } else {
                "将从本机移除直连导入的「${target.name}」。若该源同时由服务端或订阅下发，仅移除直连部分。"
            },
            confirmLabel = "确认删除",
            onConfirm = {
                deleteTarget = null
                if (isManual) onDeleteManual(target.id) else onDeleteDirect(target.id)
            },
            onDismiss = { deleteTarget = null },
        )
    }
}

@Composable
private fun LiveSourceRow(
    source: LiveSourceConfig,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val isManual = SourceOrigin.MANUAL in source.origins
    val isDirect = SourceOrigin.DIRECT in source.origins
    PaperCard(contentPadding = PaddingValues(14.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(
                    value = source.enabled,
                    role = Role.Switch,
                    onValueChange = onToggle,
                )
                .semantics(mergeDescendants = true) {}
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = source.name,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    PaperBadge(text = liveProvenanceLabel(source.origins))
                }
                Text(
                    text = hostOf(source.url),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                source.epg?.takeIf(String::isNotBlank)?.let { epg ->
                    Text(
                        text = "EPG · ${hostOf(epg)}",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Switch(checked = source.enabled, onCheckedChange = null)
        }
        if (isManual || isDirect) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (isManual) {
                    TextButton(onClick = onEdit) { Text("编辑") }
                }
                TextButton(onClick = onDelete) { Text("删除") }
            }
        }
        }
    }
}

@Composable
private fun LiveSourceDialog(
    title: String,
    confirmLabel: String,
    initial: LiveSourceConfig?,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String?) -> Unit,
) {
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var url by remember(initial) { mutableStateOf(initial?.url.orEmpty()) }
    var epg by remember(initial) { mutableStateOf(initial?.epg.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("名称") },
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("M3U 地址") },
                    placeholder = { Text("https://example.com/live.m3u") },
                )
                OutlinedTextField(
                    value = epg,
                    onValueChange = { epg = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("EPG 地址（可选）") },
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name, url, epg.ifBlank { null }) },
                enabled = url.isNotBlank(),
            ) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

private fun hostOf(url: String): String =
    runCatching { URI(url).host.orEmpty().ifBlank { url } }.getOrDefault(url)

private fun liveProvenanceLabel(origins: Set<SourceOrigin>): String = buildList {
    if (SourceOrigin.SERVER_DEFAULT in origins) add("服务端")
    if (SourceOrigin.SERVER_SUBSCRIPTION in origins) add("订阅")
    if (SourceOrigin.MANUAL in origins) add("手动")
    if (SourceOrigin.DIRECT in origins) add("直连")
}.joinToString(" · ").ifEmpty { "未知来源" }
