package com.cyj4215.libretvmobile.ui.screens.sources

import android.content.ClipboardManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.cyj4215.libretvmobile.data.api.LiveSourceConfig
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.data.direct.DirectClipboardClassifier
import com.cyj4215.libretvmobile.data.direct.DirectClipboardContent
import com.cyj4215.libretvmobile.data.direct.DirectSubscription
import com.cyj4215.libretvmobile.data.direct.RecommendedDirectSubscriptions
import com.cyj4215.libretvmobile.data.local.SourceHealth
import com.cyj4215.libretvmobile.data.repository.LiveRepository
import com.cyj4215.libretvmobile.data.repository.SourcesRepository
import com.cyj4215.libretvmobile.ui.components.ConfirmDialog
import com.cyj4215.libretvmobile.ui.components.PaperBadge
import com.cyj4215.libretvmobile.ui.components.PaperBadgeTone
import com.cyj4215.libretvmobile.ui.components.PaperButton
import com.cyj4215.libretvmobile.ui.components.PaperCard
import com.cyj4215.libretvmobile.ui.components.PaperEmptyState
import com.cyj4215.libretvmobile.ui.components.PaperErrorState
import com.cyj4215.libretvmobile.ui.components.PaperFilterChips
import com.cyj4215.libretvmobile.ui.components.PaperLoadingState
import com.cyj4215.libretvmobile.ui.components.PaperScaffold
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SourcesRoute(
    repository: SourcesRepository,
    liveRepository: LiveRepository,
    onBack: () -> Unit,
) {
    val factory = viewModelFactory {
        initializer { SourcesViewModel(repository, liveRepository) }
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
        onImportDirectJson = viewModel::importDirectJson,
        onAddDirectSubscription = viewModel::addDirectSubscription,
        onRefreshDirectSubscription = viewModel::refreshDirectSubscription,
        onDeleteDirectSubscription = viewModel::deleteDirectSubscription,
        onDeleteDirectSource = viewModel::deleteDirectSource,
        onAddRecommendedSubscription = { url -> viewModel.addDirectSubscription(url) },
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
    onImportDirectJson: (String, (String?) -> Unit) -> Unit = { _, _ -> },
    onAddDirectSubscription: (String, (String?) -> Unit) -> Unit = { _, _ -> },
    onRefreshDirectSubscription: (String) -> Unit = {},
    onDeleteDirectSubscription: (String) -> Unit = {},
    onDeleteDirectSource: (String) -> Unit = {},
    onAddRecommendedSubscription: (String) -> Unit = {},
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var editTarget by remember { mutableStateOf<SourceConfig?>(null) }
    var deleteTarget by remember { mutableStateOf<SourceConfig?>(null) }
    var showImportDialog by remember { mutableStateOf(false) }
    var deleteSubscriptionTarget by remember { mutableStateOf<DirectSubscription?>(null) }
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
                val directSources = state.sources.filter { SourceOrigin.DIRECT in it.origins }
                val otherSources = state.sources.filterNot { SourceOrigin.DIRECT in it.origins }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "direct-header") {
                        DirectHeaderCard(
                            subscriptions = state.directSubscriptions,
                            directSources = directSources,
                            liveSources = state.liveSources,
                            busy = state.directBusy,
                            summary = state.directSummary,
                            onImportClick = { showImportDialog = true },
                            onRefreshSubscription = onRefreshDirectSubscription,
                            onDeleteSubscription = { deleteSubscriptionTarget = it },
                            onAddRecommendedSubscription = onAddRecommendedSubscription,
                        )
                    }
                    items(directSources, key = { "direct-${it.id}" }) { source ->
                        SourceRow(
                            source = source,
                            health = state.healthBySourceId[source.id],
                            testing = source.id in state.testingIds,
                            testAllRunning = state.testingAll,
                            onToggle = onToggle,
                            onTest = onTest,
                            onEdit = {},
                            onDelete = { deleteTarget = source },
                        )
                    }
                    if (state.sources.isEmpty()) {
                        item(key = "empty") {
                            PaperEmptyState(
                                title = "还没有可用的点播片源",
                                message = "可以在上方导入直连片源，点击右上角“添加”手动填写 CMS API 地址，或在服务端配置默认片源后刷新。",
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                    }
                    items(otherSources, key = SourceConfig::id) { source ->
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
        val isDirect = SourceOrigin.DIRECT in target.origins
        ConfirmDialog(
            title = "删除片源",
            message = when {
                isDirect && target.origins.size > 1 ->
                    "将移除「${target.name}」的直连来源，不影响其他来源与服务端片源。"
                isDirect -> "将从本机移除「${target.name}」，不影响服务端片源。"
                else -> "将从本机移除「${target.name}」。服务端下发的配置不会被删除。"
            },
            confirmLabel = "删除",
            onConfirm = {
                deleteTarget = null
                if (isDirect) {
                    onDeleteDirectSource(target.id)
                } else {
                    onDeleteManual(target.id)
                }
            },
            onDismiss = { deleteTarget = null },
        )
    }

    if (showImportDialog) {
        DirectImportDialog(
            onDismiss = { showImportDialog = false },
            onImportJson = onImportDirectJson,
            onAddSubscription = onAddDirectSubscription,
        )
    }

    deleteSubscriptionTarget?.let { target ->
        ConfirmDialog(
            title = "删除直连订阅",
            message = "将移除订阅「${target.name.ifBlank { target.url }}」及其导入的直连片源，不影响服务端片源。",
            confirmLabel = "删除",
            onConfirm = {
                deleteSubscriptionTarget = null
                onDeleteDirectSubscription(target.url)
            },
            onDismiss = { deleteSubscriptionTarget = null },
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
    val isDirect = SourceOrigin.DIRECT in source.origins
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
                        PaperBadge(text = provenanceLabel(source.origins, source.subscriptionUrl))
                    }
                    Text(
                        text = hostOf(source.url),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (source.url.startsWith("http://", ignoreCase = true)) {
                        Text(
                            text = "HTTP 地址不加密",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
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
                if (isManual && !isDirect) {
                    TextButton(onClick = onEdit) { Text("编辑") }
                    TextButton(onClick = onDelete) { Text("删除") }
                } else if (isDirect) {
                    TextButton(onClick = onDelete) { Text("删除") }
                }
            }
        }
    }
}

@Composable
private fun DirectHeaderCard(
    subscriptions: List<DirectSubscription>,
    directSources: List<SourceConfig>,
    liveSources: List<LiveSourceConfig>,
    busy: Boolean,
    summary: String?,
    onImportClick: () -> Unit,
    onRefreshSubscription: (String) -> Unit,
    onDeleteSubscription: (DirectSubscription) -> Unit,
    onAddRecommendedSubscription: (String) -> Unit,
) {
    PaperCard(contentPadding = PaddingValues(14.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "直连片源",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                )
                PaperBadge(text = "本地直连")
            }
            Text(
                text = "兼容 LibreTV 源配置、TVBOX 与接口目录；搜索时由手机直连苹果CMS接口，不经过服务端；导入的直播源会进入直播源列表。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            summary?.let { text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = onImportClick, enabled = !busy) {
                Text(if (busy) "处理中…" else "导入配置")
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            RecommendedSubscriptionsSection(
                addedUrls = remember(subscriptions) {
                    subscriptions.map { DirectSubscription.normalizeUrl(it.url) }.toSet()
                },
                busy = busy,
                onAddRecommendedSubscription = onAddRecommendedSubscription,
            )
            if (subscriptions.isEmpty() && directSources.isEmpty()) {
                Text(
                    text = "还没有直连片源。粘贴 LibreTV / TVBOX / 接口目录 JSON，或添加订阅链接导入。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            subscriptions.forEach { subscription ->
                val count = directSources.count { it.subscriptionUrl == subscription.url }
                val liveCount = liveSources.count { it.subscriptionUrl == subscription.url }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = subscription.name.ifBlank { hostOf(subscription.url) },
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleSmall,
                        )
                        PaperBadge(text = "订阅")
                    }
                    Text(
                        text = buildString {
                            append(hostOf(subscription.url))
                            append(" · 点播 $count 个")
                            if (liveCount > 0) append(" · 直播 $liveCount 个")
                            append(" · ${lastSyncedLabel(subscription.lastSyncedAt)}")
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            onClick = { onRefreshSubscription(subscription.url) },
                            enabled = !busy,
                        ) { Text(if (busy) "处理中…" else "刷新") }
                        TextButton(
                            onClick = { onDeleteSubscription(subscription) },
                            enabled = !busy,
                        ) { Text("删除") }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecommendedSubscriptionsSection(
    addedUrls: Set<String>,
    busy: Boolean,
    onAddRecommendedSubscription: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "推荐订阅",
            style = MaterialTheme.typography.titleSmall,
        )
        Text(
            text = "由第三方社区维护，与 LibreTV Mobile 无关；可用性随时间变化。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        RecommendedDirectSubscriptions.entries.forEach { entry ->
            key(entry.id) {
                val added = DirectSubscription.normalizeUrl(entry.url) in addedUrls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = entry.name,
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = entry.note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(
                        onClick = { onAddRecommendedSubscription(entry.url) },
                        enabled = !busy && !added,
                    ) {
                        Text(
                            when {
                                busy -> "处理中…"
                                added -> "已添加"
                                else -> "添加订阅"
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DirectImportDialog(
    onDismiss: () -> Unit,
    onImportJson: (String, (String?) -> Unit) -> Unit,
    onAddSubscription: (String, (String?) -> Unit) -> Unit,
) {
    var mode by remember { mutableIntStateOf(0) }
    var jsonText by remember { mutableStateOf("") }
    var urlText by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var submitting by remember { mutableStateOf(false) }
    val context = LocalContext.current
    Dialog(onDismissRequest = { if (!submitting) onDismiss() }) {
        PaperCard(contentPadding = PaddingValues(18.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(text = "导入直连片源", style = MaterialTheme.typography.titleLarge)
                PaperFilterChips(
                    labels = listOf("粘贴 JSON", "订阅链接"),
                    selectedIndex = mode,
                    onSelect = { index ->
                        if (!submitting) {
                            mode = index
                            error = null
                        }
                    },
                )
                TextButton(
                    onClick = {
                        val raw = runCatching {
                            val manager = context.getSystemService(ClipboardManager::class.java)
                            manager?.primaryClip
                                ?.takeIf { it.itemCount > 0 }
                                ?.getItemAt(0)
                                ?.coerceToText(context)
                                ?.toString()
                        }.getOrNull()
                        if (raw.isNullOrBlank()) {
                            error = "剪贴板没有可粘贴的内容"
                        } else {
                            when (val content = DirectClipboardClassifier.classify(raw)) {
                                is DirectClipboardContent.SubscriptionUrl -> {
                                    mode = 1
                                    urlText = content.url
                                    error = null
                                }
                                is DirectClipboardContent.ConfigJson -> {
                                    mode = 0
                                    jsonText = content.json
                                    error = null
                                }
                                null -> error = "剪贴板内容不是订阅链接或配置 JSON"
                            }
                        }
                    },
                    enabled = !submitting,
                ) { Text("从剪贴板粘贴") }
                if (mode == 0) {
                    OutlinedTextField(
                        value = jsonText,
                        onValueChange = { jsonText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 160.dp)
                            .testTag("direct-json-input"),
                        label = { Text("源配置 JSON（LibreTV / TVBOX / 接口目录）") },
                        placeholder = { Text("{\"sources\":[{\"name\":\"…\",\"url\":\"https://…/api.php/provide/vod\"}]}") },
                        enabled = !submitting,
                    )
                } else {
                    OutlinedTextField(
                        value = urlText,
                        onValueChange = { urlText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("direct-url-input"),
                        singleLine = true,
                        label = { Text("订阅链接") },
                        placeholder = { Text("https://example.com/sources.json") },
                        enabled = !submitting,
                    )
                }
                error?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = onDismiss,
                        enabled = !submitting,
                    ) { Text("取消") }
                    PaperButton(
                        onClick = {
                            val handle: (String?) -> Unit = { message ->
                                submitting = false
                                if (message == null) onDismiss() else error = message
                            }
                            when {
                                mode == 0 && jsonText.isBlank() -> error = "请粘贴源配置 JSON"
                                mode == 1 && urlText.isBlank() -> error = "请输入订阅链接"
                                else -> {
                                    submitting = true
                                    error = null
                                    if (mode == 0) onImportJson(jsonText, handle) else onAddSubscription(urlText, handle)
                                }
                            }
                        },
                        enabled = !submitting,
                    ) { Text(if (submitting) "导入中…" else if (mode == 0) "导入" else "添加") }
                }
            }
        }
    }
}

private fun lastSyncedLabel(timestamp: Long): String =
    if (timestamp <= 0L) "尚未同步" else
        "上次同步 " + SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))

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

private fun provenanceLabel(
    origins: Set<SourceOrigin>,
    subscriptionUrl: String = "",
): String = buildList {
    if (SourceOrigin.SERVER_DEFAULT in origins) add("服务端")
    if (SourceOrigin.SERVER_SUBSCRIPTION in origins) add("订阅")
    if (SourceOrigin.MANUAL in origins) add("手动")
    if (SourceOrigin.DIRECT in origins) add("直连")
    if (SourceOrigin.DIRECT in origins && subscriptionUrl.isNotBlank()) add("订阅")
}.distinct().joinToString(" · ").ifEmpty { "未知来源" }
