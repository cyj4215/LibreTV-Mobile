package com.cyj4215.libretvmobile.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.cyj4215.libretvmobile.BuildConfig
import com.cyj4215.libretvmobile.data.local.HistoryActions
import com.cyj4215.libretvmobile.data.local.ThemeMode
import com.cyj4215.libretvmobile.data.repository.SettingsRepository
import com.cyj4215.libretvmobile.data.transfer.LocalDataTransfer
import com.cyj4215.libretvmobile.data.transfer.LocalDataTransferCodec
import com.cyj4215.libretvmobile.data.update.UpdateCheckState
import com.cyj4215.libretvmobile.data.update.UpdateChecker
import com.cyj4215.libretvmobile.ui.components.ConfirmDialog
import com.cyj4215.libretvmobile.ui.components.ErrorState
import com.cyj4215.libretvmobile.ui.components.LoadingState
import com.cyj4215.libretvmobile.ui.components.PaperTabs

@Composable
fun SettingsRoute(
    repository: SettingsRepository,
    historyStore: HistoryActions,
    updateChecker: UpdateChecker,
    transfer: LocalDataTransfer,
    onBack: () -> Unit,
    onOpenSources: () -> Unit,
    onOpenLiveSources: () -> Unit,
    onLoggedOut: () -> Unit,
) {
    val factory = viewModelFactory {
        initializer { SettingsViewModel(repository, historyStore, updateChecker, transfer) }
    }
    val viewModel: SettingsViewModel = viewModel(factory = factory)
    val state by viewModel.state.collectAsStateWithLifecycle()
    var logoutRequested by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingExport by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingImport by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmExport by remember { mutableStateOf(false) }
    var confirmImport by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri: Uri? ->
        val text = pendingExport
        pendingExport = null
        if (uri != null && text != null) {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri, "wt")?.use { output ->
                            output.write(text.toByteArray(Charsets.UTF_8))
                        } ?: error("无法写入文件")
                    }
                }.onSuccess {
                    Toast.makeText(context, "数据已导出", Toast.LENGTH_SHORT).show()
                }.onFailure { error ->
                    Toast.makeText(context, "导出失败：${error.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val text = runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()
                            ?.use { it.readText() }
                    }
                }.getOrNull()
                if (text == null) {
                    Toast.makeText(context, "无法读取文件", Toast.LENGTH_SHORT).show()
                } else {
                    pendingImport = text
                    confirmImport = true
                }
            }
        }
    }

    LaunchedEffect(state, logoutRequested) {
        val success = state as? SettingsUiState.Success
        if (logoutRequested && success?.serverUrl.isNullOrBlank()) onLoggedOut()
    }

    SettingsScreen(
        state = state,
        onBack = onBack,
        onAutoplayNextChanged = viewModel::setAutoplayNext,
        onResumeEnabledChanged = viewModel::setResumeEnabled,
        onThemeModeChanged = viewModel::setThemeMode,
        onOpenSources = onOpenSources,
        onOpenLiveSources = onOpenLiveSources,
        onClearHistory = viewModel::clearHistory,
        onCopyDiagnostics = {
            val text = viewModel.diagnosticsText()
            if (text == null) {
                Toast.makeText(context, "无法生成诊断信息", Toast.LENGTH_SHORT).show()
            } else {
                val clipboard = context.getSystemService(ClipboardManager::class.java)
                clipboard?.setPrimaryClip(ClipData.newPlainText("LibreTV 诊断信息", text))
                Toast.makeText(context, "诊断信息已复制", Toast.LENGTH_SHORT).show()
            }
        },
        onCheckForUpdate = viewModel::checkForUpdate,
        onOpenRelease = { url ->
            if (url.startsWith("https://")) {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                }.onFailure {
                    Toast.makeText(context, "无法打开浏览器", Toast.LENGTH_SHORT).show()
                }
            }
        },
        onExportData = { confirmExport = true },
        onImportData = { importLauncher.launch(arrayOf("application/json", "text/plain")) },
        onLogout = {
            logoutRequested = true
            viewModel.logout()
        },
    )

    if (confirmExport) {
        ConfirmDialog(
            title = "导出本地数据",
            message = "将导出片源、直播源、历史（含播放地址）、片单和播放设置，不包含密码和会话 Cookie。片源地址可能包含第三方 token，请妥善保管导出文件。",
            confirmLabel = "选择保存位置",
            onConfirm = {
                confirmExport = false
                scope.launch {
                    runCatching {
                        LocalDataTransferCodec.encode(viewModel.exportSnapshot())
                    }.onSuccess { text ->
                        pendingExport = text
                        exportLauncher.launch("libretv-data.json")
                    }.onFailure { error ->
                        Toast.makeText(context, "导出失败：${error.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onDismiss = { confirmExport = false },
        )
    }
    if (confirmImport) {
        ConfirmDialog(
            title = "导入本地数据",
            message = "将覆盖本机片源、直播源、历史、片单和播放设置。导入失败不会写入任何数据。",
            confirmLabel = "导入",
            onConfirm = {
                confirmImport = false
                val raw = pendingImport.orEmpty()
                pendingImport = null
                scope.launch {
                    viewModel.importSnapshot(raw)
                        .onSuccess {
                            Toast.makeText(context, "导入完成", Toast.LENGTH_SHORT).show()
                        }
                        .onFailure { error ->
                            Toast.makeText(
                                context,
                                "导入失败：${error.message}",
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                }
            },
            onDismiss = {
                confirmImport = false
                pendingImport = null
            },
        )
    }
}

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onBack: () -> Unit = {},
    onAutoplayNextChanged: (Boolean) -> Unit = {},
    onResumeEnabledChanged: (Boolean) -> Unit = {},
    onThemeModeChanged: (ThemeMode) -> Unit = {},
    onOpenSources: () -> Unit = {},
    onOpenLiveSources: () -> Unit = {},
    onClearHistory: () -> Unit = {},
    onCopyDiagnostics: () -> Unit = {},
    onCheckForUpdate: () -> Unit = {},
    onOpenRelease: (String) -> Unit = {},
    onExportData: () -> Unit = {},
    onImportData: () -> Unit = {},
    onLogout: () -> Unit = {},
) {
    var confirmClearHistory by remember { mutableStateOf(false) }
    var confirmLogout by remember { mutableStateOf(false) }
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
                Text(text = "设置", style = MaterialTheme.typography.titleLarge)
            }

            when (state) {
                is SettingsUiState.Loading -> LoadingState(
                    message = "正在读取设置…",
                    modifier = Modifier.fillMaxWidth(),
                )
                is SettingsUiState.Error -> ErrorState(
                    message = state.message,
                    modifier = Modifier.padding(20.dp),
                )
                is SettingsUiState.Success -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Card {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("服务器", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = state.serverUrl.ifBlank { "未配置" },
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = "LibreTV ${state.serverProfile?.version ?: "尚未获取"} · App ${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "API 能力：发现默认 ${capabilityLabel(state.serverProfile?.capabilities?.hasDiscoveryDefaults)} · " +
                                    "直播源 ${capabilityLabel(state.serverProfile?.capabilities?.hasLiveSources)} · " +
                                    "订阅 ${capabilityLabel(state.serverProfile?.capabilities?.hasSubscriptions)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (state.serverUrl.startsWith("http://", ignoreCase = true)) {
                                Text(
                                    text = "当前使用 HTTP，密码和会话可能被同一网络监听。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }

                    Card {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("数据源", style = MaterialTheme.typography.titleMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = onOpenSources) { Text("点播片源") }
                                OutlinedButton(onClick = onOpenLiveSources) { Text("直播源") }
                            }
                        }
                    }

                    Card {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("主题", style = MaterialTheme.typography.titleMedium)
                            PaperTabs(
                                labels = listOf("纸上影单", "墨黑", "跟随系统"),
                                selectedIndex = state.themeMode.ordinal,
                                onSelect = { index ->
                                    ThemeMode.entries.getOrNull(index)?.let(onThemeModeChanged)
                                },
                            )
                        }
                    }

                    Card {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Text("播放", style = MaterialTheme.typography.titleMedium)
                            SettingSwitchRow(
                                title = "自动连播",
                                description = "当前集结束后自动播放下一集",
                                checked = state.settings.autoplayNext,
                                onCheckedChange = onAutoplayNextChanged,
                            )
                            SettingSwitchRow(
                                title = "继续播放",
                                description = "至少播放 5 秒后记录；距离片尾 10 秒内不恢复",
                                checked = state.settings.resumeEnabled,
                                onCheckedChange = onResumeEnabledChanged,
                            )
                        }
                    }

                    Card {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("本地数据", style = MaterialTheme.typography.titleMedium)
                            Text("观看记录：${state.historyCount} 条", style = MaterialTheme.typography.bodyMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = onExportData) { Text("导出数据") }
                                OutlinedButton(onClick = onImportData) { Text("导入数据") }
                            }
                            state.localDataMessage?.let { message ->
                                Text(
                                    text = message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (state.localDataError) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                )
                            }
                            OutlinedButton(
                                onClick = { confirmClearHistory = true },
                                enabled = state.historyCount > 0,
                            ) { Text("清空观看记录") }
                        }
                    }

                    Card {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("诊断与更新", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "诊断信息已脱敏，不包含密码、Cookie、播放地址或片名。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedButton(onClick = onCopyDiagnostics) { Text("复制诊断信息") }
                            OutlinedButton(
                                onClick = onCheckForUpdate,
                                enabled = state.updateState !is UpdateCheckState.Checking,
                            ) {
                                Text(
                                    if (state.updateState is UpdateCheckState.Checking) {
                                        "正在检查…"
                                    } else {
                                        "检查更新"
                                    },
                                )
                            }
                            when (val update = state.updateState) {
                                is UpdateCheckState.Available -> {
                                    Text(
                                        text = "发现新版本 ${update.info.latestVersion}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    TextButton(
                                        onClick = { onOpenRelease(update.info.releaseUrl) },
                                    ) { Text("打开 Release 页面") }
                                }
                                is UpdateCheckState.UpToDate -> Text(
                                    text = "已是最新版本",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                is UpdateCheckState.Error -> Text(
                                    text = "检查更新失败：${update.message}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                                else -> Unit
                            }
                        }
                    }

                    Button(
                        onClick = { confirmLogout = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("退出登录并清除服务器配置") }

                    Text(
                        text = "本应用是非官方 LibreTV 客户端，不提供、不存储或分发视频内容。项目以 GPL-3.0 开源。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (confirmClearHistory) {
        ConfirmDialog(
            title = "清空观看记录",
            message = "将删除最近观看和续播进度，无法撤销。",
            confirmLabel = "清空",
            onConfirm = {
                confirmClearHistory = false
                onClearHistory()
            },
            onDismiss = { confirmClearHistory = false },
        )
    }
    if (confirmLogout) {
        ConfirmDialog(
            title = "退出登录",
            message = "将清除服务器地址、片源和登录会话，但保留本机观看记录。",
            confirmLabel = "退出",
            onConfirm = {
                confirmLogout = false
                onLogout()
            },
            onDismiss = { confirmLogout = false },
        )
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun capabilityLabel(value: Boolean?): String = if (value == true) "可用" else "未配置"
