package com.cyj4215.libretvmobile.ui.screens.live

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.cyj4215.libretvmobile.data.api.LiveSourceConfig
import com.cyj4215.libretvmobile.data.repository.LiveRepository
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
    )
}

@Composable
fun LiveSourcesScreen(
    state: LiveSourcesUiState,
    onBack: () -> Unit = {},
    onRefresh: () -> Unit = {},
    onToggle: (String, Boolean) -> Unit = { _, _ -> },
    onAddManual: (String, String, String?) -> Unit = { _, _, _ -> },
) {
    var addDialogVisible by remember { mutableStateOf(false) }
    PaperScaffold(
        title = "直播源",
        subtitle = "M3U 订阅与节目单",
        action = {
            Row {
                TextButton(onClick = onBack) { Text("返回") }
                TextButton(onClick = onRefresh) { Text("刷新") }
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (state) {
                is LiveSourcesUiState.Loading -> PaperLoadingState(
                    message = "正在加载直播源…",
                    modifier = Modifier.fillMaxWidth(),
                )
                is LiveSourcesUiState.Error -> PaperErrorState(
                    message = state.message,
                    onAction = onRefresh,
                )
                is LiveSourcesUiState.Success -> {
                    if (state.warning != null) {
                        Text(
                            text = state.warning,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    PaperSectionHeader(title = "已配置")
                    if (state.sources.isEmpty()) {
                        PaperEmptyState(
                            title = "还没有直播源",
                            message = "服务器未下发 DEFAULT_LIVE_SOURCES，可以手动添加 M3U 订阅地址。",
                        )
                    } else {
                        state.sources.forEach { source ->
                            LiveSourceRow(
                                source = source,
                                onToggle = { enabled -> onToggle(source.id, enabled) },
                            )
                        }
                    }
                    Button(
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
        AddLiveSourceDialog(
            onDismiss = { addDialogVisible = false },
            onConfirm = { name, url, epg ->
                addDialogVisible = false
                onAddManual(name, url, epg)
            },
        )
    }
}

@Composable
private fun LiveSourceRow(
    source: LiveSourceConfig,
    onToggle: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = source.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium,
            )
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
        Switch(checked = source.enabled, onCheckedChange = onToggle)
    }
}

@Composable
private fun AddLiveSourceDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String, String?) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var epg by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加直播源") },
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
            ) { Text("添加") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

private fun hostOf(url: String): String =
    runCatching { URI(url).host.orEmpty().ifBlank { url } }.getOrDefault(url)
