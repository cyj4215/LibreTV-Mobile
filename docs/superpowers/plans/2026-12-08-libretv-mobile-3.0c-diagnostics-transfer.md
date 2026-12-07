# LibreTV Mobile 3.0C 诊断、更新与本地迁移 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 让自托管用户能查看真实服务端状态、生成脱敏诊断信息、检查更新，并导出/导入本机数据。

**Architecture:** 用 `ServerProfile` 保存 `/api/status` 的真实版本和能力摘要；用纯 `DiagnosticReportFactory` 生成脱敏报告；用 `LocalDataSnapshot` 编解码本地数据；更新检查通过 GitHub Release API，UI 只负责触发和展示。

**Tech Stack:** Kotlin、Jetpack Compose、DataStore Preferences、OkHttp、JUnit 4、MockWebServer、Compose UI Test、Gradle wrapper 8.13、JDK 17。

**Spec:** `docs/superpowers/specs/2026-12-08-libretv-mobile-3.0-design.md`

## Global Constraints

- 不新增统计、广告或遥测 SDK。
- 诊断报告不包含密码、Cookie、完整播放 URL、查询 token、历史标题或片名。
- 导出文件不包含密码和会话 Cookie。
- 片源 URL 可能包含第三方 token，导出前必须显示明确提示。
- 更新检查只打开 GitHub Release 页面，不自动下载安装。
- 所有网络失败必须有可重试或可返回的 UI 状态。
- 每个任务先写失败测试，再实现，再运行相关测试，再提交。

## Review Focus

- 服务端版本必须来自实际 `/api/status`，不能继续显示硬编码版本。
- 诊断报告不能因为异常消息或 URL 拼接而泄露 Cookie、token 或历史标题。
- 导出/导入必须拒绝损坏、空文件和不支持的版本。
- 导入失败不能覆盖当前本地数据。
- 更新检查失败不能阻塞设置页或登录流程。

---

### Task 1: 保存真实服务端版本和能力摘要

**Files:**
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/data/local/AppPreferences.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/data/repository/LibreTvRepository.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/settings/SettingsViewModel.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/settings/SettingsScreen.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/data/local/AppPreferencesTest.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/data/repository/LibreTvRepositoryTest.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/ui/screens/settings/SettingsViewModelTest.kt`

**Interfaces:**
- 新增：
  - `data class ServerCapabilities(val hasDiscoveryDefaults: Boolean, val hasLiveSources: Boolean, val hasSubscriptions: Boolean)`
  - `data class ServerProfile(val version: String, val capabilities: ServerCapabilities, val lastCheckedAt: Long)`
- `AppPreferences` 新增：
  - `val serverProfile: Flow<ServerProfile?>`
  - `suspend fun setServerProfile(profile: ServerProfile?)`
- `SettingsRepository` 新增：
  - `suspend fun currentServerProfile(): ServerProfile?`
  - `suspend fun currentSourceCount(): Int`
  - `suspend fun currentLiveSourceCount(): Int`
- `LibreTvRepository.persistConnected` 保存 `status.version` 和能力摘要。
- `SettingsUiState.Success` 新增 `serverProfile: ServerProfile?`。

- [ ] **Step 1: 写失败测试**

`AppPreferencesTest.kt`：

- `setServerProfile_roundTripsVersionAndCapabilities`
- `clearServerConfig_clearsServerProfile`

`LibreTvRepositoryTest.kt`：

- `connect_savesActualServerVersion`
- `loadSavedSession_updatesServerProfile`

`SettingsViewModelTest.kt`：

- `reload_exposesServerProfile`

- [ ] **Step 2: 运行测试确认失败**

Run:

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.data.local.AppPreferencesTest' --tests 'com.cyj4215.libretvmobile.data.repository.LibreTvRepositoryTest' --tests 'com.cyj4215.libretvmobile.ui.screens.settings.SettingsViewModelTest'
```

Expected: FAIL，因为 `ServerProfile` 尚不存在。

- [ ] **Step 3: 实现服务端 profile**

- 在 `AppPreferences` 中用 JSON 保存 `ServerProfile`，key 为 `server_profile`。
- `ServerCapabilities` 从 `AppStatus` 计算：
  - `hasDiscoveryDefaults = defaultRecommendSource != null`
  - `hasLiveSources = defaultLiveSources.isNotEmpty()`
  - `hasSubscriptions = defaultSubscriptions.isNotEmpty()`
- `persistConnected` 每次成功 status 后更新 profile。
- `clearServerConfig` 清除 profile。
- 设置页显示实际版本；没有 profile 时显示“尚未获取”。

- [ ] **Step 4: 运行测试确认通过**

Run:

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.data.local.AppPreferencesTest' --tests 'com.cyj4215.libretvmobile.data.repository.LibreTvRepositoryTest' --tests 'com.cyj4215.libretvmobile.ui.screens.settings.SettingsViewModelTest'
```

Expected: PASS。

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/cyj4215/libretvmobile/data/local/AppPreferences.kt \
  app/src/main/java/com/cyj4215/libretvmobile/data/repository/LibreTvRepository.kt \
  app/src/main/java/com/cyj4215/libretvmobile/ui/screens/settings/SettingsViewModel.kt \
  app/src/main/java/com/cyj4215/libretvmobile/ui/screens/settings/SettingsScreen.kt \
  app/src/test/java/com/cyj4215/libretvmobile/data/local/AppPreferencesTest.kt \
  app/src/test/java/com/cyj4215/libretvmobile/data/repository/LibreTvRepositoryTest.kt \
  app/src/test/java/com/cyj4215/libretvmobile/ui/screens/settings/SettingsViewModelTest.kt
git commit -m "feat: persist actual server profile"
```

---

### Task 2: 生成脱敏诊断报告

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/diagnostics/DiagnosticReport.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/diagnostics/DiagnosticReportFactory.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/settings/SettingsViewModel.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/settings/SettingsScreen.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/data/diagnostics/DiagnosticReportFactoryTest.kt`

**Interfaces:**
- `data class DiagnosticReport(...)`
- `object DiagnosticReportFactory`：
  - `fun create(appVersion: String, serverOrigin: String, serverProfile: ServerProfile?, sourceCount: Int, liveSourceCount: Int, lastErrorCategory: String? = null, lastHttpStatus: Int? = null): DiagnosticReport`
  - `fun toShareText(report: DiagnosticReport): String`
  - `fun sanitizeServerOrigin(raw: String): String`
- `SettingsViewModel` 构造参数新增：
  - `sourcesRepository: SourcesRepository`
  - `liveRepository: LiveRepository`
  - `watchlistStore: WatchlistActions`

- [ ] **Step 1: 写失败测试**

`DiagnosticReportFactoryTest.kt` 至少断言：

- `sanitizeServerOrigin_removesQueryAndFragment`
- `sanitizeServerOrigin_removesUserInfo`
- `report_containsVersionAndCounts`
- `report_excludesPasswordCookiePlaybackUrlAndTitles`
- `toShareText_isStableForSameInput`

- [ ] **Step 2: 运行测试确认失败**

Run:

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.data.diagnostics.DiagnosticReportFactoryTest'
```

Expected: FAIL，因为诊断报告类尚不存在。

- [ ] **Step 3: 实现诊断报告**

- `sanitizeServerOrigin` 只保留 scheme + host + port，移除 userinfo、path、query 和 fragment。
- 报告只包含 App 版本、服务端 origin、服务端版本、能力布尔值、片源数量、直播源数量、错误类别和 HTTP 状态。
- `toShareText` 使用固定字段顺序，便于用户复制和排障。
- 设置页增加“复制诊断信息”按钮，使用系统分享/剪贴板，不写入文件。
- `SettingsViewModel` 从 `sourcesRepository.currentSources()`、`liveRepository.currentSources()`、`historyStore.history.first()` 和 `watchlistStore.entries.first()` 获取数量，不读取标题内容。
- 诊断生成失败时显示“无法生成诊断信息”，不影响其他设置。

- [ ] **Step 4: 运行测试确认通过**

Run:

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.data.diagnostics.DiagnosticReportFactoryTest'
```

Expected: PASS。

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/cyj4215/libretvmobile/data/diagnostics/DiagnosticReport.kt \
  app/src/main/java/com/cyj4215/libretvmobile/data/diagnostics/DiagnosticReportFactory.kt \
  app/src/main/java/com/cyj4215/libretvmobile/ui/screens/settings/SettingsViewModel.kt \
  app/src/main/java/com/cyj4215/libretvmobile/ui/screens/settings/SettingsScreen.kt \
  app/src/test/java/com/cyj4215/libretvmobile/data/diagnostics/DiagnosticReportFactoryTest.kt
git commit -m "feat: add redacted diagnostic report"
```

---

### Task 3: 本地数据导出/导入编解码

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/transfer/LocalDataSnapshot.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/transfer/LocalDataTransferCodec.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/data/transfer/LocalDataTransferCodecTest.kt`

**Interfaces:**
- `data class LocalDataSnapshot(version: Int = 1, sources: List<SourceConfig>, liveSources: List<LiveSourceConfig>, history: List<HistoryEntry>, watchlist: List<WatchlistEntry>, settings: PlaybackSettings, themeMode: ThemeMode)`
- `object LocalDataTransferCodec`：
  - `fun encode(snapshot: LocalDataSnapshot): String`
  - `fun decode(raw: String): Result<LocalDataSnapshot>`
  - `fun sanitizedForExport(snapshot: LocalDataSnapshot): LocalDataSnapshot`

- [ ] **Step 1: 写失败测试**

`LocalDataTransferCodecTest.kt` 至少断言：

- `encodeDecode_roundTripsSourcesHistoryWatchlistAndSettings`
- `decode_rejectsBlankInput`
- `decode_rejectsUnsupportedVersion`
- `decode_rejectsMalformedJson`
- `exportNeverContainsSessionCookieOrPassword`
- `exportKeepsSourceUrlsButWarnsThroughCaller`

- [ ] **Step 2: 运行测试确认失败**

Run:

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.data.transfer.LocalDataTransferCodecTest'
```

Expected: FAIL，因为快照和编解码器尚不存在。

- [ ] **Step 3: 实现编解码器**

- 使用 `JSONObject`/`JSONArray`，版本字段固定为 `1`。
- 复用现有 `SourceCodec`、`LiveSourceCodec`、`HistoryCodec` 的字段格式；不要复制敏感会话字段。
- `decode` 返回 `Result`，任何异常都转为失败，不抛出到 UI。
- `sanitizedForExport` 移除密码、会话和诊断字段；片源 URL 保留，由调用方在导出确认框提示可能包含第三方 token。

- [ ] **Step 4: 运行测试确认通过**

Run:

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.data.transfer.LocalDataTransferCodecTest'
```

Expected: PASS。

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/cyj4215/libretvmobile/data/transfer/LocalDataSnapshot.kt \
  app/src/main/java/com/cyj4215/libretvmobile/data/transfer/LocalDataTransferCodec.kt \
  app/src/test/java/com/cyj4215/libretvmobile/data/transfer/LocalDataTransferCodecTest.kt
git commit -m "feat: add local data transfer codec"
```

---

### Task 4: 实现 GitHub Release 更新检查

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/update/UpdateChecker.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/settings/SettingsViewModel.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/data/update/UpdateCheckerTest.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/ui/screens/settings/SettingsViewModelTest.kt`

**Interfaces:**
- `data class UpdateInfo(val latestVersion: String, val releaseUrl: String)`
- `interface UpdateChecker { suspend fun latest(): ApiResult<UpdateInfo> }`
- `class GitHubUpdateChecker(client: OkHttpClient, repository: String = "cyj4215/LibreTV-Mobile") : UpdateChecker`
- `object VersionComparator { fun isNewer(latest: String, current: String): Boolean }`
- `sealed interface UpdateCheckState { data object Idle; data object Checking; data class Available(val info: UpdateInfo); data object UpToDate; data class Error(val message: String) }`
- `SettingsUiState.Success` 新增 `updateState: UpdateCheckState`。
- `SettingsViewModel` 构造参数新增 `updateChecker: UpdateChecker`。
- `SettingsViewModel` 新增 `checkForUpdate()`。

- [ ] **Step 1: 写失败测试**

`UpdateCheckerTest.kt` 使用 MockWebServer：

- `latestRelease_parsesTagAndHtmlUrl`
- `latestRelease_httpFailure_returnsHttpFailure`
- `latestRelease_malformedJson_returnsParseFailure`
- `versionComparator_handlesVPrefixAndNumericSegments`

`SettingsViewModelTest.kt`：

- `checkForUpdate_setsAvailableState`
- `checkForUpdate_failureKeepsSettingsVisible`

- [ ] **Step 2: 运行测试确认失败**

Run:

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.data.update.UpdateCheckerTest' --tests 'com.cyj4215.libretvmobile.ui.screens.settings.SettingsViewModelTest'
```

Expected: FAIL，因为更新检查器尚不存在。

- [ ] **Step 3: 实现更新检查**

- `GitHubUpdateChecker` 请求 `https://api.github.com/repos/cyj4215/LibreTV-Mobile/releases/latest`。
- 设置 `Accept: application/vnd.github+json`。
- 解析 `tag_name` 和 `html_url`。
- 版本比较按数字段比较，忽略 `v` 前缀；非数字后缀视为预发布，不能误判为正式新版本。
- 设置页显示“检查更新”和结果；只打开 Release 页面，不自动下载或安装。
- 网络失败只影响更新卡片，不影响设置页其他内容。

- [ ] **Step 4: 运行测试确认通过**

Run:

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.data.update.UpdateCheckerTest' --tests 'com.cyj4215.libretvmobile.ui.screens.settings.SettingsViewModelTest'
```

Expected: PASS。

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/cyj4215/libretvmobile/data/update/UpdateChecker.kt \
  app/src/main/java/com/cyj4215/libretvmobile/ui/screens/settings/SettingsViewModel.kt \
  app/src/test/java/com/cyj4215/libretvmobile/data/update/UpdateCheckerTest.kt \
  app/src/test/java/com/cyj4215/libretvmobile/ui/screens/settings/SettingsViewModelTest.kt
git commit -m "feat: check GitHub release updates"
```

---

### Task 5: 设置页接入导出/导入和诊断/更新

**Files:**
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/settings/SettingsScreen.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/settings/SettingsViewModel.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/navigation/AppNavHost.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/di/AppContainer.kt`
- Test: `app/src/androidTest/java/com/cyj4215/libretvmobile/ui/screens/settings/SettingsScreenTest.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/ui/screens/settings/SettingsViewModelTest.kt`

**Interfaces:**
- `SettingsScreen` 新增：
  - `onCheckForUpdate: () -> Unit`
  - `onShareDiagnostics: () -> Unit`
  - `onExportData: () -> Unit`
  - `onImportData: () -> Unit`
- `SettingsViewModel` 新增：
  - `fun diagnosticsText(): String?`
  - `suspend fun exportSnapshot(): LocalDataSnapshot`
  - `suspend fun importSnapshot(raw: String): Result<Unit>`
- 导出/导入使用 Android `CreateDocument`/`OpenDocument`，不新增文件权限。

- [ ] **Step 1: 写失败测试**

`SettingsScreenTest.kt` 增加：

- `settings_showActualServerVersion`
- `settings_showCheckUpdateButton`
- `settings_showShareDiagnosticsButton`
- `settings_showExportAndImportButtons`
- `importFailure_showsErrorAndKeepsExistingData`

`SettingsViewModelTest.kt` 增加：

- `diagnosticsText_excludesSensitiveValues`
- `exportSnapshot_containsLocalDataWithoutSession`
- `importSnapshot_invalidDataReturnsFailure`
- `importSnapshot_successReloadsSettings`

- [ ] **Step 2: 运行测试确认失败**

Run:

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.ui.screens.settings.SettingsViewModelTest'
./gradlew connectedDebugAndroidTest --tests 'com.cyj4215.libretvmobile.ui.screens.settings.SettingsScreenTest'
```

Expected: FAIL，因为设置页尚未接入这些操作。

- [ ] **Step 3: 实现设置页操作**

- 在设置页增加“诊断与更新”卡片：
  - 复制/分享诊断信息
  - 检查更新
- 在“本地数据”卡片增加：
  - 导出数据
  - 导入数据
- 导出前显示确认框，明确提示片源 URL 可能包含第三方 token。
- 导入前显示确认框，说明会覆盖本机片源、历史、片单和播放设置。
- 导入失败只显示错误，不写入任何数据。
- 导入成功刷新设置页和首页状态。
- `AppNavHost` 把 `AppContainer` 的 store 和 update checker 传入设置页。

- [ ] **Step 4: 运行测试确认通过**

Run:

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.ui.screens.settings.SettingsViewModelTest'
./gradlew connectedDebugAndroidTest --tests 'com.cyj4215.libretvmobile.ui.screens.settings.SettingsScreenTest'
```

Expected: JVM 测试 PASS；有设备/模拟器时 UI 测试 PASS。

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/cyj4215/libretvmobile/ui/screens/settings/SettingsScreen.kt \
  app/src/main/java/com/cyj4215/libretvmobile/ui/screens/settings/SettingsViewModel.kt \
  app/src/main/java/com/cyj4215/libretvmobile/ui/navigation/AppNavHost.kt \
  app/src/main/java/com/cyj4215/libretvmobile/di/AppContainer.kt \
  app/src/androidTest/java/com/cyj4215/libretvmobile/ui/screens/settings/SettingsScreenTest.kt \
  app/src/test/java/com/cyj4215/libretvmobile/ui/screens/settings/SettingsViewModelTest.kt
git commit -m "feat: add diagnostics update and data transfer settings"
```

---

### Task 6: 发布前验证与文档

**Files:**
- Modify: `README.md`
- Create: `docs/superpowers/plans/2026-12-08-libretv-mobile-3.0c-release-checklist.md`

- [ ] **Step 1: 写发布验收清单**

清单至少包含：

- 服务端版本来自实际 `/api/status`。
- 诊断信息不包含密码、Cookie、完整播放 URL、查询 token、历史标题。
- 导出文件不包含会话；导入失败不覆盖现有数据。
- 更新检查成功、失败、无网络三种状态。
- 诊断/更新/导出入口在深色和浅色主题下可读。
- 设置页在 320dp 宽度和大字体下不截断关键按钮。

- [ ] **Step 2: 运行完整测试**

Run:

```bash
./gradlew testDebugUnitTest lint assembleDebug
```

Expected: BUILD SUCCESSFUL。

- [ ] **Step 3: 构建 Release**

Run:

```bash
./gradlew assembleRelease
```

Expected: BUILD SUCCESSFUL，版本号、签名和 APK 路径正确。

- [ ] **Step 4: 更新 README**

记录实际服务端版本显示、诊断、更新检查、数据导出/导入和安全边界。

- [ ] **Step 5: 提交**

```bash
git add README.md docs/superpowers/plans/2026-12-08-libretv-mobile-3.0c-release-checklist.md
git commit -m "docs: document diagnostics and local transfer"
```

---

## 自检结果

- 设计文档 5.6 的服务端版本、诊断、更新和迁移由 Task 1–5 覆盖。
- 设计文档 9 的安全与隐私约束由 Task 2、Task 3 和 Task 6 覆盖。
- 设计文档 10.4 的构建验收由 Task 6 覆盖。
- 诊断脱敏、导出不含会话、导入失败不覆盖、更新失败不阻塞设置均有对应测试。
