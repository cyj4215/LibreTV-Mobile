package com.cyj4215.libretvmobile.ui.screens.sources

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.data.repository.SourcesRepository
import com.cyj4215.libretvmobile.ui.components.ErrorState
import com.cyj4215.libretvmobile.ui.components.LoadingState
import java.net.URI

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
    )
}

@Composable
fun SourcesScreen(
    state: SourcesUiState,
    onBack: () -> Unit = {},
    onRefresh: () -> Unit = {},
    onToggle: (String, Boolean) -> Unit = { _, _ -> },
    onAddManual: (String, String, String) -> Unit = { _, _, _ -> },
) {
    var showAddDialog by remember { mutableStateOf(false) }
    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onBack) { Text("返回") }
                Text(
                    text = "片源管理",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                )
                TextButton(onClick = onRefresh) { Text("刷新") }
                TextButton(onClick = { showAddDialog = true }) { Text("添加") }
            }

            when (state) {
                is SourcesUiState.Loading -> LoadingState(
                    message = "正在加载片源…",
                    modifier = Modifier.fillMaxWidth(),
                )
                is SourcesUiState.Error -> ErrorState(
                    message = state.message,
                    modifier = Modifier.padding(20.dp),
                    onAction = onRefresh,
                )
                is SourcesUiState.Success -> {
                    if (state.warning != null) {
                        Text(
                            text = state.warning,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (state.sources.isEmpty()) {
                        Card(modifier = Modifier.padding(20.dp)) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text("服务器没有下发片源", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "请在 VPS 的 DEFAULT_SOURCES 或 DEFAULT_SUBSCRIPTIONS 中配置片源，也可以点击右上角“添加”手动填写 CMS API 地址。",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(state.sources, key = SourceConfig::id) { source ->
                                SourceRow(source = source, onToggle = onToggle)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddSourceDialog(
            onDismiss = { showAddDialog = false },
            onConfirm = { name, url, detail ->
                showAddDialog = false
                onAddManual(name, url, detail)
            },
        )
    }
}

@Composable
private fun SourceRow(
    source: SourceConfig,
    onToggle: (String, Boolean) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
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
                Text(
                    text = provenanceLabel(source.origins),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Switch(
                checked = source.enabled,
                onCheckedChange = { onToggle(source.id, it) },
            )
        }
    }
}

@Composable
private fun AddSourceDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String, String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var detail by remember { mutableStateOf("") }
    Dialog(onDismissRequest = onDismiss) {
        Card {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(text = "添加 CMS 片源", style = MaterialTheme.typography.titleLarge)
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
                    Button(
                        onClick = { onConfirm(name, url, detail) },
                        enabled = url.isNotBlank(),
                    ) { Text("添加") }
                }
            }
        }
    }
}

private fun hostOf(url: String): String = runCatching { URI(url).host.orEmpty() }.getOrDefault(url)

private fun provenanceLabel(origins: Set<SourceOrigin>): String = buildList {
    if (SourceOrigin.SERVER_DEFAULT in origins) add("服务端")
    if (SourceOrigin.SERVER_SUBSCRIPTION in origins) add("订阅")
    if (SourceOrigin.MANUAL in origins) add("手动")
}.joinToString(" · ").ifEmpty { "未知来源" }
