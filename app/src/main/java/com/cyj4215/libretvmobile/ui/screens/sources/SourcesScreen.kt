package com.cyj4215.libretvmobile.ui.screens.sources

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.data.local.SourceHealth
import com.cyj4215.libretvmobile.data.repository.SourcesRepository
import com.cyj4215.libretvmobile.ui.components.ConfirmDialog
import com.cyj4215.libretvmobile.ui.components.PaperBadge
import com.cyj4215.libretvmobile.ui.components.PaperBadgeTone
import com.cyj4215.libretvmobile.ui.components.PaperButton
import com.cyj4215.libretvmobile.ui.components.PaperCard
import com.cyj4215.libretvmobile.ui.components.PaperEmptyState
import com.cyj4215.libretvmobile.ui.components.PaperErrorState
import com.cyj4215.libretvmobile.ui.components.PaperLoadingState
import com.cyj4215.libretvmobile.ui.components.PaperScaffold
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SourcesRoute(
    repository: SourcesRepository,
    onBack: () -> Unit,
) {
    val factory = viewModelFactory {
        initializer { SourcesViewModel(repository) }
    }
    val viewModel: SourcesViewModel = viewModel(factory = factory)
    val state by viewModel.state.collectAsStateWithLifecycle()

    SourcesScreen(
        state = state,
        onBack = onBack,
        onRefresh = viewModel::refresh,
        onToggle = viewModel::toggle,
        onAddManual = viewModel::addManual,
        onTest = viewModel::test,
        onTestAll = viewModel::testAll,
        onUpdateManual = viewModel::updateManual,
        onDeleteManual = viewModel::deleteManual,
    )
}

@Composable
fun SourcesScreen(
    state: SourcesUiState,
    onBack: () -> Unit = {},
    onRefresh: () -> Unit = {},
    onToggle: (String, Boolean) -> Unit = { _, _ -> },
    onAddManual: (String, String, String) -> Unit = { _, _, _ -> },
    onTest: (String) -> Unit = {},
    onUpdateManual: (String, String, String, String) -> Unit = { _, _, _, _ -> },
    onDeleteManual: (String) -> Unit = {},
    onTestAll: () -> Unit = {},
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var editTarget by remember { mutableStateOf<SourceConfig?>(null) }
    var deleteTarget by remember { mutableStateOf<SourceConfig?>(null) }
    PaperScaffold(
        title = "片源管理",
        leading = { TextButton(onClick = onBack) { Text("返回") } },
        action = {
            TextButton(onClick = { showAddDialog = true }) { Text("添加") }
        },
    ) {
        when (state) {
            is SourcesUiState.Loading -> PaperLoadingState(
                message = "正在加载片源…",
                modifier = Modifier.fillMaxWidth(),
            )
            is SourcesUiState.Error -> PaperErrorState(
                message = state.message,
                modifier = Modifier.padding(20.dp),
                onAction = onRefresh,
            )
            is SourcesUiState.Success -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = when {
                            state.testingAll -> "正在逐个测试片源"
                            state.testingIds.isNotEmpty() -> "正在测试单个片源"
                            else -> "逐个测试片源可用性"
                        },
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = onRefresh) { Text("刷新") }
                    TextButton(
                        onClick = onTestAll,
                        enabled = !state.testingAll &&
                            state.testingIds.isEmpty() &&
                            state.sources.isNotEmpty(),
                    ) {
                        Text(if (state.testingAll) "正在测试…" else "测试全部")
                    }
                }
                    if (state.warning != null) {
                        Text(
                            text = state.warning,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (state.sources.isEmpty()) {
                        PaperEmptyState(
                            title = "还没有可用的点播片源",
                            message = "可以点击右上角“添加”手动填写 CMS API 地址，或在服务端配置默认片源后刷新。",
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(state.sources, key = SourceConfig::id) { source ->
                                SourceRow(
                                    source = source,
                                    health = state.healthBySourceId[source.id],
                                    testing = source.id in state.testingIds,
                                    testAllRunning = state.testingAll,
                                    onToggle = onToggle,
                                    onTest = onTest,
                                    onEdit = { editTarget = source },
                                    onDelete = { deleteTarget = source },
                                )
                            }
                        }
                    }
                }
        }
    }

    if (showAddDialog) {
        SourceDialog(
            title = "添加 CMS 片源",
            confirmLabel = "添加",
            initial = null,
            onDismiss = { showAddDialog = false },
            onConfirm = { name, url, detail ->
                showAddDialog = false
                onAddManual(name, url, detail)
            },
        )
    }

    editTarget?.let { target ->
        SourceDialog(
            title = "编辑手动片源",
            confirmLabel = "保存",
            initial = target,
            onDismiss = { editTarget = null },
            onConfirm = { name, url, detail ->
                editTarget = null
                onUpdateManual(target.id, name, url, detail)
            },
        )
    }

    deleteTarget?.let { target ->
        ConfirmDialog(
            title = "删除片源",
            message = "将从本机移除「${target.name}」。服务端下发的配置不会被删除。",
            confirmLabel = "删除",
            onConfirm = {
                deleteTarget = null
                onDeleteManual(target.id)
            },
            onDismiss = { deleteTarget = null },
        )
    }
}

@Composable
private fun SourceRow(
    source: SourceConfig,
    health: SourceHealth?,
    testing: Boolean,
    testAllRunning: Boolean,
    onToggle: (String, Boolean) -> Unit,
    onTest: (String) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val isManual = SourceOrigin.MANUAL in source.origins
    val healthLabel = sourceHealthLabel(health)
    PaperCard(contentPadding = PaddingValues(14.dp)) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = source.enabled,
                        role = Role.Switch,
                        onValueChange = { onToggle(source.id, it) },
                    )
                    .semantics(mergeDescendants = true) {}
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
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
                        PaperBadge(text = provenanceLabel(source.origins))
                    }
                    Text(
                        text = hostOf(source.url),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        PaperBadge(
                            text = healthLabel,
                            tone = when (healthLabel) {
                                "可用" -> PaperBadgeTone.Ink
                                "未知" -> PaperBadgeTone.Neutral
                                else -> PaperBadgeTone.Error
                            },
                        )
                        sourceHealthDetail(health)?.let { detail ->
                            Text(
                                text = detail,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Switch(
                    checked = source.enabled,
                    onCheckedChange = null,
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TextButton(
                    onClick = { onTest(source.id) },
                    enabled = !testing && !testAllRunning,
                ) {
                    Text(if (testing) "测试中…" else "测试")
                }
                if (isManual) {
                    TextButton(onClick = onEdit) { Text("编辑") }
                    TextButton(onClick = onDelete) { Text("删除") }
                }
            }
        }
    }
}

@Composable
private fun SourceDialog(
    title: String,
    confirmLabel: String,
    initial: SourceConfig?,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String) -> Unit,
) {
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var url by remember(initial) { mutableStateOf(initial?.url.orEmpty()) }
    var detail by remember(initial) { mutableStateOf(initial?.detail.orEmpty()) }
    Dialog(onDismissRequest = onDismiss) {
        PaperCard(contentPadding = PaddingValues(18.dp)) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(text = title, style = MaterialTheme.typography.titleLarge)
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
                    label = { Text("API 地址") },
                    placeholder = { Text("https://example.com/api.php/provide/vod") },
                )
                OutlinedTextField(
                    value = detail,
                    onValueChange = { detail = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("详情页地址（可选）") },
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) { Text("取消") }
                    PaperButton(
                        onClick = { onConfirm(name, url, detail) },
                        enabled = url.isNotBlank(),
                    ) { Text(confirmLabel) }
                }
            }
        }
    }
}

internal fun sourceHealthLabel(health: SourceHealth?): String {
    if (health?.lastCheckedAt == null) return "未知"
    if (health.consecutiveFailures >= SOURCE_HEALTH_FAILURE_THRESHOLD) return "不可用"
    val failedAfterSuccess = health.lastFailureKind != null &&
        (health.lastSuccessAt == null || health.lastSuccessAt < health.lastCheckedAt)
    return when {
        failedAfterSuccess -> "最近失败"
        health.lastSuccessAt != null -> "可用"
        else -> "未知"
    }
}

private fun sourceHealthDetail(health: SourceHealth?): String? {
    val checkedAt = health?.lastCheckedAt ?: return null
    val time = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(checkedAt))
    return health.lastFailureKind?.let { kind -> "最近失败：$kind · $time" }
        ?: "最近检查：$time"
}

internal const val SOURCE_HEALTH_FAILURE_THRESHOLD = 3

private fun hostOf(url: String): String = runCatching { URI(url).host.orEmpty() }.getOrDefault(url)

private fun provenanceLabel(origins: Set<SourceOrigin>): String = buildList {
    if (SourceOrigin.SERVER_DEFAULT in origins) add("服务端")
    if (SourceOrigin.SERVER_SUBSCRIPTION in origins) add("订阅")
    if (SourceOrigin.MANUAL in origins) add("手动")
}.joinToString(" · ").ifEmpty { "未知来源" }
