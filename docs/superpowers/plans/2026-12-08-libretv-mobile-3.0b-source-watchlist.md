# LibreTV Mobile 3.0B 片源健康与观看连续性 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 让用户能定位和修复坏片源，并在下次打开应用时继续观看、看到片单和更完整的观看进度。

**Architecture:** 在现有 DataStore/Repository/ViewModel 结构上增加本地 `SourceHealthStore`、`WatchlistStore` 和 `RecentSearchStore`；片源健康与搜索失败由 repository 记录，UI 只消费状态和触发用户动作。

**Tech Stack:** Kotlin、Jetpack Compose、DataStore Preferences、OkHttp、JUnit 4、Compose UI Test、Gradle wrapper 8.13、JDK 17。

**Spec:** `docs/superpowers/specs/2026-12-08-libretv-mobile-3.0-design.md`

## Global Constraints

- 不新增第三方依赖、账号、云同步或遥测。
- 片源健康、片单和最近搜索只保存在本机。
- 不自动删除坏源；服务端来源只允许停用。
- 诊断和日志不得包含密码、Cookie、完整播放 URL 或查询 token。
- 所有列表操作保持至少 48dp 触控区域。
- 每个任务先写失败测试，再实现，再运行相关测试，再提交。

## Review Focus

- 搜索失败必须显示具体失败源，而不是只有数量。
- 失败源重试不能重复请求已经成功的来源。
- 手动源编辑后不能产生重复 URL 或丢失启停状态。
- 继续观看必须只在有有效进度时出现，并能在点击后恢复对应剧集。
- 片单和历史的本地数据必须在重装前可导出；本阶段至少保证存储结构稳定。

---

### Task 1: 解析搜索失败源明细

**Files:**
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/data/api/ApiModels.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/data/api/LibreTvJson.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/data/api/LibreTvJsonTest.kt`

**Interfaces:**
- 新增 `data class SearchFailure(val sourceKey: String = "", val sourceName: String, val message: String = "")`。
- `SearchResult` 新增 `val failures: List<SearchFailure> = emptyList()`。
- 保留 `failedSources: Int`，其值等于 `failures.size`。
- `LibreTvJson.parseSearch` 解析 `failures` 数组中的 `sourceKey`、`sourceName`、`name`、`error`、`message`。

- [ ] **Step 1: 写失败测试**

在 `LibreTvJsonTest.kt` 增加：

- `parseSearch_readsFailureDetails`
  - `failures` 中有一条 `{"sourceKey":"broken","sourceName":"坏源","error":"timeout"}`。
  - 断言 `result.failures.single().sourceName == "坏源"`。
  - 断言 `result.failures.single().message == "timeout"`。
- `parseSearch_failureWithoutName_usesSourceKeyFallback`
- `parseSearch_failureWithoutDetails_keepsCountOnly`

- [ ] **Step 2: 运行测试确认失败**

Run:

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.data.api.LibreTvJsonTest'
```

Expected: FAIL，因为 `SearchFailure` 和 `failures` 尚不存在。

- [ ] **Step 3: 实现模型和解析**

在 `ApiModels.kt` 增加 `SearchFailure`，在 `LibreTvJson.parseSearch` 中遍历 `failures` 数组。`sourceName` 为空时回退到 `sourceKey`，再回退到“未知来源”。

- [ ] **Step 4: 运行测试确认通过**

Run:

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.data.api.LibreTvJsonTest'
```

Expected: PASS。

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/cyj4215/libretvmobile/data/api/ApiModels.kt \
  app/src/main/java/com/cyj4215/libretvmobile/data/api/LibreTvJson.kt \
  app/src/test/java/com/cyj4215/libretvmobile/data/api/LibreTvJsonTest.kt
git commit -m "feat: parse search failure details"
```

---

### Task 2: 增加片源健康本地存储

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/local/SourceHealthStore.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/di/AppContainer.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/data/local/SourceHealthStoreTest.kt`

**Interfaces:**
- 新增：
  - `data class SourceHealth(val lastCheckedAt: Long? = null, val lastSuccessAt: Long? = null, val lastFailureKind: String? = null, val consecutiveFailures: Int = 0)`
  - `interface SourceHealthActions`
  - `val health: Flow<Map<String, SourceHealth>>`
  - `suspend fun recordSuccess(sourceId: String, at: Long = System.currentTimeMillis())`
  - `suspend fun recordFailure(sourceId: String, kind: String, at: Long = System.currentTimeMillis())`
  - `suspend fun clear()`
  - `class SourceHealthStore(context: Context) : SourceHealthActions`

- [ ] **Step 1: 写失败测试**

`SourceHealthStoreTest.kt` 使用临时 DataStore 验证：

- `recordSuccess_setsCheckedAndSuccessTimes`
- `recordFailure_incrementsConsecutiveFailures`
- `recordFailureAfterSuccess_preservesLastSuccess`
- `recordSuccess_resetsConsecutiveFailures`
- `clear_removesAllHealth`

- [ ] **Step 2: 运行测试确认失败**

Run:

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.data.local.SourceHealthStoreTest'
```

Expected: FAIL，因为存储类尚不存在。

- [ ] **Step 3: 实现 DataStore 存储**

使用独立 DataStore 文件 `source_health`，以 JSON 保存 `Map<String, SourceHealth>`。只保存健康元数据，不保存请求 URL、响应体或异常堆栈。`recordFailure` 对连续失败计数加 1；`recordSuccess` 重置为 0。在 `AppContainer` 中暴露 `val sourceHealthStore`。

- [ ] **Step 4: 运行测试确认通过**

Run:

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.data.local.SourceHealthStoreTest'
```

Expected: PASS。

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/cyj4215/libretvmobile/data/local/SourceHealthStore.kt \
  app/src/main/java/com/cyj4215/libretvmobile/di/AppContainer.kt \
  app/src/test/java/com/cyj4215/libretvmobile/data/local/SourceHealthStoreTest.kt
git commit -m "feat: store source health locally"
```

---

### Task 3: 片源测试、编辑和删除

**Files:**
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/data/repository/LibreTvRepository.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/sources/SourcesViewModel.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/sources/SourcesScreen.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/data/repository/LibreTvRepositoryTest.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/ui/screens/sources/SourcesViewModelTest.kt`
- Test: `app/src/androidTest/java/com/cyj4215/libretvmobile/ui/screens/sources/SourcesScreenTest.kt`

**Interfaces:**
- `SourcesRepository` 新增：
  - `suspend fun health(): Map<String, SourceHealth>`
  - `suspend fun testSource(id: String): ApiResult<SourceHealth>`
  - `suspend fun updateManualSource(id: String, name: String, url: String, detail: String)`
  - `suspend fun deleteManualSource(id: String)`
- `SourcesUiState.Success` 新增：
  - `healthBySourceId: Map<String, SourceHealth> = emptyMap()`
  - `testingIds: Set<String> = emptySet()`
- `SourcesViewModel` 新增 `test(id)`、`updateManual(...)`、`deleteManual(id)`。

- [ ] **Step 1: 写失败测试**

在 `LibreTvRepositoryTest.kt` 增加：

- `testSource_successRecordsHealth`
- `testSource_failureRecordsHealth`
- `updateManualSource_changesNameAndUrlWithoutDuplicating`
- `deleteManualSource_removesManualOnlySource`
- `deleteManualSource_keepsServerOwnedSourceAndRemovesManualOrigin`

在 `SourcesViewModelTest.kt` 增加：

- `testSource_marksTestingAndUpdatesHealth`
- `updateManualSource_reloadsList`
- `deleteManualSource_reloadsList`

在 `SourcesScreenTest.kt` 增加：

- `sourceRow_showsHealthLabel`
- `manualSource_showsEditAndDelete`
- `serverSource_hidesDelete`

- [ ] **Step 2: 运行测试确认失败**

Run:

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.data.repository.LibreTvRepositoryTest' --tests 'com.cyj4215.libretvmobile.ui.screens.sources.SourcesViewModelTest'
```

Expected: FAIL，因为 repository 和 ViewModel 接口尚未扩展。

- [ ] **Step 3: 实现 repository 和 ViewModel**

- `testSource(id)` 找到已启用源，调用一次受限的 `/api/search` 请求，成功记录 `AVAILABLE`，失败记录失败类别。
- 测试请求必须由用户主动触发，不做后台轮询。
- `updateManualSource` 只允许编辑 `MANUAL` 来源；URL 规范化后不得与已有源重复。
- `deleteManualSource` 只删除纯手动源；如果来源同时有服务端 origin，则只移除 `MANUAL` origin 并保留服务端来源。
- `logout` 清除当前服务器的 source health，避免旧服务器状态污染新配置。
- `SourcesViewModel` 在测试期间把 id 加入 `testingIds`，完成后刷新 health。
- `SourcesScreen` 显示“未知 / 可用 / 最近失败 / 不可用”，手动源显示编辑/删除。

- [ ] **Step 4: 运行测试确认通过**

Run:

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.data.repository.LibreTvRepositoryTest' --tests 'com.cyj4215.libretvmobile.ui.screens.sources.SourcesViewModelTest'
./gradlew connectedDebugAndroidTest --tests 'com.cyj4215.libretvmobile.ui.screens.sources.SourcesScreenTest'
```

Expected: JVM 测试 PASS；有设备/模拟器时 UI 测试 PASS。

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/cyj4215/libretvmobile/data/repository/LibreTvRepository.kt \
  app/src/main/java/com/cyj4215/libretvmobile/ui/screens/sources/SourcesViewModel.kt \
  app/src/main/java/com/cyj4215/libretvmobile/ui/screens/sources/SourcesScreen.kt \
  app/src/test/java/com/cyj4215/libretvmobile/data/repository/LibreTvRepositoryTest.kt \
  app/src/test/java/com/cyj4215/libretvmobile/ui/screens/sources/SourcesViewModelTest.kt \
  app/src/androidTest/java/com/cyj4215/libretvmobile/ui/screens/sources/SourcesScreenTest.kt
git commit -m "feat: manage source health and manual sources"
```

---

### Task 4: 搜索失败源明细、失败源重试和最近搜索

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/local/RecentSearchStore.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/data/repository/LibreTvRepository.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/di/AppContainer.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/navigation/AppNavHost.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/search/SearchViewModel.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/search/SearchScreen.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/data/local/RecentSearchStoreTest.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/ui/screens/search/SearchViewModelTest.kt`
- Test: `app/src/androidTest/java/com/cyj4215/libretvmobile/ui/screens/search/SearchScreenTest.kt`

**Interfaces:**
- `SearchRepository` 新增：
  - `suspend fun enabledSources(): List<SourceConfig>`
  - `suspend fun search(keyword: String, sources: List<SourceConfig>? = null): ApiResult<SearchResult>`
- `RecentSearchActions`：
  - `val queries: Flow<List<String>>`
  - `suspend fun record(query: String)`
  - `suspend fun remove(query: String)`
  - `suspend fun clear()`
- `SearchUiState.Success` 新增 `failures: List<SearchFailure>`。
- `SearchViewModel` 构造参数新增 `recentSearchStore: RecentSearchActions`。
- `SearchViewModel` 新增 `retryFailedSources()`、`recordQuery()`、`removeRecentQuery()`、`clearRecentQueries()`。

- [ ] **Step 1: 写失败测试**

`RecentSearchStoreTest.kt` 验证去重、最多 10 条、最近项在前、清空。

`SearchViewModelTest.kt` 增加：

- `searchSuccess_exposesFailureDetails`
- `retryFailedSources_onlyRequestsFailedSources`
- `retryFailedSources_mergesNewItemsWithExistingGroups`
- `retryFailedSources_failureKeepsExistingResults`
- `recordQuery_savesTrimmedQuery`
- `blankQuery_doesNotSaveRecentSearch`

`SearchScreenTest.kt` 增加：

- `failureDetails_showSourceNames`
- `retryFailedButton_visibleWhenFailuresExist`
- `recentQueries_visibleInIdleState`

- [ ] **Step 2: 运行测试确认失败**

Run:

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.data.local.RecentSearchStoreTest' --tests 'com.cyj4215.libretvmobile.ui.screens.search.SearchViewModelTest'
```

Expected: FAIL，因为最近搜索和失败源重试尚不存在。

- [ ] **Step 3: 实现搜索增强**

- `LibreTvRepository.search(keyword, sources)` 使用传入来源；`sources=null` 时使用已启用来源。
- `SearchViewModel` 保存最近一次失败源，重试时只提交匹配的启用来源。
- 重试成功后把新 `SearchItem` 与现有 `groups.flatMap { it.sources }` 合并，再调用 `SearchGrouping.group`。
- 重试失败保留旧结果，只更新错误提示。
- `AppContainer` 暴露 `recentSearchStore`，`AppNavHost` 把它传入 `SearchRoute`。
- `SearchScreen` 在成功状态下显示失败源名称和“重试失败源”；在 Idle 状态显示最近搜索。

- [ ] **Step 4: 运行测试确认通过**

Run:

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.data.local.RecentSearchStoreTest' --tests 'com.cyj4215.libretvmobile.ui.screens.search.SearchViewModelTest'
./gradlew connectedDebugAndroidTest --tests 'com.cyj4215.libretvmobile.ui.screens.search.SearchScreenTest'
```

Expected: JVM 测试 PASS；有设备/模拟器时 UI 测试 PASS。

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/cyj4215/libretvmobile/data/local/RecentSearchStore.kt \
  app/src/main/java/com/cyj4215/libretvmobile/data/repository/LibreTvRepository.kt \
  app/src/main/java/com/cyj4215/libretvmobile/ui/screens/search/SearchViewModel.kt \
  app/src/main/java/com/cyj4215/libretvmobile/ui/screens/search/SearchScreen.kt \
  app/src/test/java/com/cyj4215/libretvmobile/data/local/RecentSearchStoreTest.kt \
  app/src/test/java/com/cyj4215/libretvmobile/ui/screens/search/SearchViewModelTest.kt \
  app/src/androidTest/java/com/cyj4215/libretvmobile/ui/screens/search/SearchScreenTest.kt
git commit -m "feat: retry failed search sources"
```

---

### Task 5: 增加本地片单

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/local/WatchlistStore.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/di/AppContainer.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/detail/DetailViewModel.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/detail/DetailScreen.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/navigation/AppNavHost.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/data/local/WatchlistStoreTest.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/ui/screens/detail/DetailViewModelTest.kt`

**Interfaces:**
- `enum class WatchlistStatus { WANT_TO_WATCH, WATCHING, COMPLETED }`
- `data class WatchlistEntry(...)`
- `WatchlistActions`：
  - `val entries: Flow<List<WatchlistEntry>>`
  - `suspend fun upsert(entry: WatchlistEntry)`
  - `suspend fun remove(id: String)`
  - `suspend fun setStatus(id: String, status: WatchlistStatus)`
- `DetailViewModel` 构造参数新增 `watchlistStore: WatchlistActions`。
- `DetailViewModel` 新增 `addToWatchlist(status)`，使用当前详情和来源生成条目。
- `DetailRoute` 构造参数新增 `watchlistStore: WatchlistActions`，并传给 `DetailViewModel`。

- [ ] **Step 1: 写失败测试**

`WatchlistStoreTest.kt` 验证：

- `upsert_addsEntry`
- `upsert_sameIdReplacesOldEntry`
- `setStatus_updatesStatus`
- `remove_deletesEntry`
- `entries_sortedByUpdatedAtDescending`

`DetailViewModelTest.kt` 增加：

- `addToWatchlist_usesCurrentDetailAndSource`
- `addToWatchlist_withoutSuccess_doesNotCrash`

- [ ] **Step 2: 运行测试确认失败**

Run:

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.data.local.WatchlistStoreTest' --tests 'com.cyj4215.libretvmobile.ui.screens.detail.DetailViewModelTest'
```

Expected: FAIL，因为片单存储和 ViewModel 方法尚不存在。

- [ ] **Step 3: 实现片单**

- 使用独立 DataStore 文件 `watchlist`。
- `id` 优先使用 `source.id|vodId`，没有来源时使用规范化标题。
- 详情页增加“想看 / 在看 / 看完”操作。
- `AppNavHost` 把 `WatchlistStore` 传给 `DetailRoute`，并把同一个 store 传给首页 `HomeRoute`。
- 片单只保存在本机。

- [ ] **Step 4: 运行测试确认通过**

Run:

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.data.local.WatchlistStoreTest' --tests 'com.cyj4215.libretvmobile.ui.screens.detail.DetailViewModelTest'
```

Expected: PASS。

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/cyj4215/libretvmobile/data/local/WatchlistStore.kt \
  app/src/main/java/com/cyj4215/libretvmobile/di/AppContainer.kt \
  app/src/main/java/com/cyj4215/libretvmobile/ui/screens/detail/DetailViewModel.kt \
  app/src/main/java/com/cyj4215/libretvmobile/ui/screens/detail/DetailScreen.kt \
  app/src/main/java/com/cyj4215/libretvmobile/ui/navigation/AppNavHost.kt \
  app/src/test/java/com/cyj4215/libretvmobile/data/local/WatchlistStoreTest.kt \
  app/src/test/java/com/cyj4215/libretvmobile/ui/screens/detail/DetailViewModelTest.kt
git commit -m "feat: add local watchlist"
```

---

### Task 6: 首页继续观看与历史进度

**Files:**
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/data/local/HistoryStore.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/local/HistoryProgress.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/home/HomeViewModel.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/home/HomeScreen.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/navigation/AppNavHost.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/data/local/HistoryProgressTest.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/ui/screens/home/HomeViewModelTest.kt`
- Test: `app/src/androidTest/java/com/cyj4215/libretvmobile/ui/screens/home/HomeScreenTest.kt`

**Interfaces:**
- `HistoryActions` 新增 `suspend fun remove(entry: HistoryEntry)`。
- `HistoryEntry.progressFraction(): Float`
- `HistoryEntry.remainingLabel(): String`
- `HomeUiState` 新增 `continueWatching: List<HistoryEntry>` 和 `watchlist: List<WatchlistEntry>`。
- `HomeViewModel` 构造参数新增 `watchlistStore: WatchlistActions`。

- [ ] **Step 1: 写失败测试**

`HistoryProgressTest.kt` 验证：

- `progressFraction_handlesUnknownDuration`
- `progressFraction_clampsToZeroAndOne`
- `remainingLabel_formatsMinutes`
- `remainingLabel_handlesUnknownDuration`

`HomeViewModelTest.kt` 增加：

- `historyWithProgress_appearsInContinueWatching`
- `completedHistory_doesNotAppearInContinueWatching`
- `watchlistEntries_areExposedInHomeState`

`HomeScreenTest.kt` 增加：

- `continueWatchingSection_visibleWhenProgressExists`
- `watchlistSection_visibleWhenEntriesExist`
- `historyCard_showsProgressInsteadOfOnlyEpisode`

- [ ] **Step 2: 运行测试确认失败**

Run:

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.data.local.HistoryProgressTest' --tests 'com.cyj4215.libretvmobile.ui.screens.home.HomeViewModelTest'
```

Expected: FAIL，因为继续观看和进度展示尚不存在。

- [ ] **Step 3: 实现继续观看**

- `HistoryProgress.kt` 提供纯函数，未知时长返回 0 和“未知剩余”。
- `HistoryStore.remove(entry)` 按 `source.id|vodId` 删除，并清理对应剧集进度。
- `HomeViewModel` 从 history 过滤 `positionMs > 5_000` 且未接近片尾的条目，按更新时间排序，最多 5 条。
- `HomeScreen` 在推荐前显示“继续观看”，使用 `PosterCard` 和进度副标题。
- 片单条目在首页单独显示，不能和继续观看重复计算。

- [ ] **Step 4: 运行测试确认通过**

Run:

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.data.local.HistoryProgressTest' --tests 'com.cyj4215.libretvmobile.ui.screens.home.HomeViewModelTest'
./gradlew connectedDebugAndroidTest --tests 'com.cyj4215.libretvmobile.ui.screens.home.HomeScreenTest'
```

Expected: JVM 测试 PASS；有设备/模拟器时 UI 测试 PASS。

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/cyj4215/libretvmobile/data/local/HistoryStore.kt \
  app/src/main/java/com/cyj4215/libretvmobile/data/local/HistoryProgress.kt \
  app/src/main/java/com/cyj4215/libretvmobile/ui/screens/home/HomeViewModel.kt \
  app/src/main/java/com/cyj4215/libretvmobile/ui/screens/home/HomeScreen.kt \
  app/src/main/java/com/cyj4215/libretvmobile/ui/navigation/AppNavHost.kt \
  app/src/test/java/com/cyj4215/libretvmobile/data/local/HistoryProgressTest.kt \
  app/src/test/java/com/cyj4215/libretvmobile/ui/screens/home/HomeViewModelTest.kt \
  app/src/androidTest/java/com/cyj4215/libretvmobile/ui/screens/home/HomeScreenTest.kt
git commit -m "feat: add continue watching and watchlist sections"
```

---

### Task 7: 直播 EPG 按可见频道懒加载

**Files:**
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/live/LiveScreen.kt`
- Test: `app/src/androidTest/java/com/cyj4215/libretvmobile/ui/screens/live/LiveScreenTest.kt`

**Interfaces:**
- `LiveChannelRow` 新增 `onVisible: () -> Unit`。
- `LiveScreen` 不再对 `channels.take(24)` 批量加载 EPG。
- 可见行组合时调用 `onVisible`；`LiveViewModel.loadEpg` 现有去重逻辑保持不变。

- [ ] **Step 1: 写失败测试**

`LiveScreenTest.kt` 增加：

- `visibleChannel_requestsEpg`
- `offscreenChannel_doesNotRequestEpg`
- `epgFailure_doesNotBlockChannelClick`

- [ ] **Step 2: 运行测试确认失败**

Run:

```bash
./gradlew connectedDebugAndroidTest --tests 'com.cyj4215.libretvmobile.ui.screens.live.LiveScreenTest'
```

Expected: FAIL，因为当前只批量加载前 24 个频道。

- [ ] **Step 3: 实现懒加载**

- 删除 `state.channels.take(24).forEach(onLoadEpg)`。
- 在 `LiveChannelRow` 内使用 `LaunchedEffect(channel.url)` 调用一次 `onVisible`。
- `LiveViewModel.loadEpg` 继续用 `epgByChannel` 和 `epgErrors` 去重。
- EPG 请求失败只影响节目单文本，不影响频道点击播放。

- [ ] **Step 4: 运行测试确认通过**

Run:

```bash
./gradlew connectedDebugAndroidTest --tests 'com.cyj4215.libretvmobile.ui.screens.live.LiveScreenTest'
```

Expected: PASS（有设备/模拟器时）。

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/cyj4215/libretvmobile/ui/screens/live/LiveScreen.kt \
  app/src/androidTest/java/com/cyj4215/libretvmobile/ui/screens/live/LiveScreenTest.kt
git commit -m "feat: lazy load live EPG for visible channels"
```

---

## 自检结果

- 设计文档 5.3 的片源健康由 Task 1–3 覆盖。
- 设计文档 5.4 的继续观看、片单和历史进度由 Task 5–6 覆盖。
- 设计文档 5.5 的搜索失败明细和最近搜索由 Task 1、Task 4 覆盖。
- 设计文档 5.7 的直播 EPG 由 Task 7 覆盖。
- 失败源重试、手动源编辑、片单去重、继续观看过滤和 EPG 懒加载均有对应测试。
