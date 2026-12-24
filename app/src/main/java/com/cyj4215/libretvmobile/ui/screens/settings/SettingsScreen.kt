package com.cyj4215.libretvmobile.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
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
import com.cyj4215.libretvmobile.ui.components.PaperErrorState
import com.cyj4215.libretvmobile.ui.components.PaperLoadingState
import com.cyj4215.libretvmobile.ui.components.PaperCard
import com.cyj4215.libretvmobile.ui.components.PaperOutlinedButton
import com.cyj4215.libretvmobile.ui.components.PaperScaffold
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
    onImported: () -> Unit = {},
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
        onRetry = viewModel::retry,
        onAutoplayNextChanged = viewModel::setAutoplayNext,
        onResumeEnabledChanged = viewModel::setResumeEnabled,
        onThemeModeChanged = viewModel::setThemeMode,
        onShowLiveTabChanged = viewModel::setShowLiveTab,
        onOpenSources = onOpenSources,
        onOpenLiveSources = onOpenLiveSources,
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
            message = "将导出片源、直播源、历史（含播放地址）、片单、播放设置、主题和底边栏偏好，不包含密码和会话 Cookie。片源地址可能包含第三方 token，请妥善保管导出文件。",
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
            message = "将覆盖本机片源、直播源、历史、片单、播放设置、主题和底边栏偏好。导入失败不会写入任何数据。",
            confirmLabel = "导入",
            onConfirm = {
                confirmImport = false
                val raw = pendingImport.orEmpty()
                pendingImport = null
                scope.launch {
                    viewModel.importSnapshot(raw)
                        .onSuccess {
                            Toast.makeText(context, "导入完成", Toast.LENGTH_SHORT).show()
                            onImported()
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
    onRetry: () -> Unit = {},
    onAutoplayNextChanged: (Boolean) -> Unit = {},
    onResumeEnabledChanged: (Boolean) -> Unit = {},
    onThemeModeChanged: (ThemeMode) -> Unit = {},
    onShowLiveTabChanged: (Boolean) -> Unit = {},
    onOpenSources: () -> Unit = {},
    onOpenLiveSources: () -> Unit = {},
    onCopyDiagnostics: () -> Unit = {},
    onCheckForUpdate: () -> Unit = {},
    onOpenRelease: (String) -> Unit = {},
    onExportData: () -> Unit = {},
    onImportData: () -> Unit = {},
    onLogout: () -> Unit = {},
) {
    var confirmLogout by remember { mutableStateOf(false) }
    PaperScaffold(
        title = "设置",
        leading = { TextButton(onClick = onBack) { Text("返回") } },
    ) {
            when (state) {
                is SettingsUiState.Loading -> PaperLoadingState(
                    message = "正在读取设置…",
                    modifier = Modifier.fillMaxWidth(),
                )
                is SettingsUiState.Error -> PaperErrorState(
                    message = state.message,
                    modifier = Modifier.padding(20.dp),
                    onAction = onRetry,
                )
                is SettingsUiState.Success -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    PaperCard(contentPadding = PaddingValues(16.dp)) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("服务器连接", style = MaterialTheme.typography.titleMedium)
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
                                text = "API 能力：影视默认 ${capabilityLabel(state.serverProfile?.capabilities?.hasDiscoveryDefaults)} · " +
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

                    PaperCard(contentPadding = PaddingValues(16.dp)) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("数据源", style = MaterialTheme.typography.titleMedium)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                PaperOutlinedButton(
                                    onClick = onOpenSources,
                                    modifier = Modifier.weight(1f),
                                ) { Text("点播片源") }
                                PaperOutlinedButton(
                                    onClick = onOpenLiveSources,
                                    modifier = Modifier.weight(1f),
                                ) { Text("直播源") }
                            }
                        }
                    }

                    PaperCard(contentPadding = PaddingValues(16.dp)) {
                        Column(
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

                    PaperCard(contentPadding = PaddingValues(16.dp)) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Text("底边栏", style = MaterialTheme.typography.titleMedium)
                            SettingSwitchRow(
                                title = "显示直播入口",
                                description = "开启后底边栏额外出现“直播”；关闭后保留影视、番剧、搜索和我的。",
                                checked = state.showLiveTab,
                                onCheckedChange = onShowLiveTabChanged,
                            )
                        }
                    }

                    PaperCard(contentPadding = PaddingValues(16.dp)) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Text("播放", style = MaterialTheme.typography.titleMedium)
                            SettingSwitchRow(
                                title = "自动连播",
                                description = "当前集结束后自动播放下一集",
                                checked = state.settings.autoplayNext,
                                onCheckedChange = onAutoplayNextChanged,
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            SettingSwitchRow(
                                title = "继续播放",
                                description = "至少播放 5 秒后记录；距离片尾 10 秒内不恢复",
                                checked = state.settings.resumeEnabled,
                                onCheckedChange = onResumeEnabledChanged,
                            )
                        }
                    }

                    PaperCard(contentPadding = PaddingValues(16.dp)) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("本地数据", style = MaterialTheme.typography.titleMedium)
                            Text("观看记录：${state.historyCount} 条", style = MaterialTheme.typography.bodyMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PaperOutlinedButton(onClick = onExportData) { Text("导出数据") }
                                PaperOutlinedButton(onClick = onImportData) { Text("导入数据") }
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
                        }
                    }

                    PaperCard(contentPadding = PaddingValues(16.dp)) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("诊断与更新", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "诊断信息已脱敏，不包含密码、Cookie、播放地址或片名。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            PaperOutlinedButton(onClick = onCopyDiagnostics) { Text("复制诊断信息") }
                            PaperOutlinedButton(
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

                    PaperCard(contentPadding = PaddingValues(16.dp)) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("关于与许可", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "LibreTV Mobile ${BuildConfig.VERSION_NAME} · 非官方客户端",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = "本应用不提供、不存储或分发视频内容，只连接你自建的 LibreTV 服务端。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "隐私：密码不落盘，会话使用 Android Keystore 加密，数据仅保存在本机，不包含统计、广告或遥测。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "许可：GPL-3.0。感谢 LibreSpark/LibreTV（服务端与接口）与 AresCNZJ/DpadTV（GPL-3.0 参考实现）；完整许可证与第三方声明见仓库 LICENSE 与 THIRD_PARTY_NOTICES.md。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    PaperCard(contentPadding = PaddingValues(16.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("账户", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "退出登录会清除服务器地址、片源与登录会话，但保留本机观看记录。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            PaperOutlinedButton(
                                onClick = { confirmLogout = true },
                                modifier = Modifier.fillMaxWidth(),
                                contentColor = MaterialTheme.colorScheme.error,
                            ) { Text("退出登录并清除服务器配置") }
                        }
                    }
                }
            }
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
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .semantics(mergeDescendants = true) {}
            .padding(vertical = 8.dp),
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
        Switch(checked = checked, onCheckedChange = null)
    }
}

private fun capabilityLabel(value: Boolean?): String = if (value == true) "可用" else "未配置"
