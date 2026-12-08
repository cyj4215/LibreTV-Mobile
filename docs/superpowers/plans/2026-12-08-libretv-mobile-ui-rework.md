# LibreTV Mobile UI 重排实现计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 把发现页重排为「16:9 轮播 + 两列海报网格」并恢复可滑到底，新建真正的「我的」页承载继续观看/播放历史/片单，搜索页去掉返回按钮。

**Architecture:** 纯客户端改动。发现页从 `LazyColumn` 换成 `LazyVerticalGrid`（头部区块用 `GridItemSpan(maxLineSpan)` 跨列），尾部只留分页页脚；历史与片单移入新 `ProfileScreen` + `ProfileViewModel`；导航层把 `AppDestination.PROFILE` 的 `route` 从 `settings` 改为 `profile`，设置降为二级路由。

**Tech Stack:** Kotlin、Jetpack Compose（BOM 2026.03.01，Material3、foundation pager/grid）、Navigation Compose、Coil、DataStore。

**Spec:** `docs/superpowers/specs/2026-12-08-libretv-mobile-ui-rework-design.md`

## Global Constraints

- 不改服务端、不新增接口、不新增第三方依赖。发现页拿不到主演/年月，只展示 `rating` 与「电影/剧集」。
- 发现页不出现任何搜索输入控件；搜索只在底部「搜索」tab。
- 推荐条目不得伪装成可直接播放的资源：点击一律是「按片名搜索片源」，页面上要写明。
- 复用现有纸上影单主题（`MaterialTheme.colorScheme`、`PaperScaffold`/`PaperSectionHeader`/`PaperTabs`/`PosterCard`/`PaperEmptyState`），不引入新配色常量。
- UI 文案全部中文，标点用中文标点。
- minSdk 26：不得使用 `Modifier.blur` 之类 API 31+ 才有视觉效果的写法作为布局依赖。
- 不提交 `.serena/` 目录；`git add` 一律写明确路径。
- 提交信息沿用仓库风格：`feat:` / `fix:` / `refactor:` / `test:` / `docs:`。
- 每个任务结束必须能单独编译：`./gradlew :app:compileDebugKotlin`。

## Review Focus

- 推荐列表为空：轮播不渲染、网格走空态，不能崩。
- 推荐列表只有 1 条：轮播不自动翻页（不启动循环）。
- `rating` 为 null：封面角标不占位、meta 行不出现「豆瓣 null」。
- `cover` 为空或图片加载失败：`FallbackAsyncImage` 保持占位降级，轮播背景不能变成纯黑块而无文字。
- 历史记录 `durationMs == 0`：`remainingLabel()` 返回「剩余时间未知」，行不能用 NaN 进度。
- 设备旋转/进程重建后轮播页码不越界（`pages.size` 缩小时 `currentPage` 需夹取）。

---

### Task 1: 我的页数据层（ProfileViewModel）

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/profile/ProfileViewModel.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/ui/screens/profile/ProfileViewModelTest.kt`

**Interfaces:**
- Consumes: `HistoryActions`（`history: Flow<List<HistoryEntry>>`、`remove(entry)`、`clearHistory()`）、`WatchlistActions`（`entries: Flow<List<WatchlistEntry>>`）、`SettingsRepository`（`currentServerUrl()`、`currentServerProfile()`）、`HistoryEntry.progressFraction()`、`HistoryEntry.remainingLabel()`
- Produces:
  ```kotlin
  data class ProfileUiState(
      val serverUrl: String = "",
      val serverVersion: String? = null,
      val continueWatching: List<HistoryEntry> = emptyList(),
      val history: List<HistoryEntry> = emptyList(),
      val watchlist: List<WatchlistEntry> = emptyList(),
      val loading: Boolean = true,
      val error: String? = null,
  )

  class ProfileViewModel(
      private val historyStore: HistoryActions,
      private val watchlistStore: WatchlistActions,
      private val settings: SettingsRepository,
  ) : ViewModel() {
      val state: StateFlow<ProfileUiState>
      fun removeHistory(entry: HistoryEntry)
      fun clearHistory()
      fun refresh()
  }
  ```
  `continueWatching` 规则：`positionMs > 5_000 && durationMs > 0 && progressFraction() < 0.95f`，按 `updatedAt` 倒序，取前 10。`history` 为全部记录（已按 `updatedAt` 倒序，`HistoryStore` 保证）。`serverVersion` 取 `serverProfile?.version`。

- [ ] **Step 1: 写失败测试**

```kotlin
@Test
fun historyWithProgress_appearsInContinueWatching() = runTest { /* 断言 state.continueWatching == listOf(watched) */ }

@Test
fun finishedHistory_isExcludedFromContinueWatching() { /* progressFraction >= 0.95 → continueWatching 为空 */ }

@Test
fun removeHistory_removesEntry() { /* remove(entry) 后 history 不含该条 */ }

@Test
fun clearHistory_emptiesHistory() { /* clearHistory() 后 history 为空 */ }

@Test
fun serverInfo_isExposed() { /* serverUrl == "https://tv.example.com"，serverVersion == "3.1.0" */ }
```

Fake 实现参照 `app/src/test/java/com/cyj4215/libretvmobile/ui/screens/home/HomeViewModelTest.kt` 里的 `FakeHistoryActions` / `FakeWatchlistActions`（`MutableStateFlow` 驱动）。

- [ ] **Step 2: 跑测试确认失败**

Run: `./gradlew :app:testDebugUnitTest --tests "com.cyj4215.libretvmobile.ui.screens.profile.ProfileViewModelTest"`
Expected: FAIL（`ProfileViewModel` 未定义，编译失败）

- [ ] **Step 3: 实现 `ProfileViewModel`**

`init` 里 `historyStore.history.onEach { }` 与 `watchlistStore.entries.onEach { }` 分别更新 state（参考 `HomeViewModel` 的 `launchIn(viewModelScope)` 写法）；服务器信息在 `refresh()` 里 `runCatching { settings.currentServerUrl() to settings.currentServerProfile() }`，失败写 `error`。

- [ ] **Step 4: 跑测试确认通过**

Run: `./gradlew :app:testDebugUnitTest --tests "com.cyj4215.libretvmobile.ui.screens.profile.ProfileViewModelTest"`
Expected: PASS

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/cyj4215/libretvmobile/ui/screens/profile/ProfileViewModel.kt app/src/test/java/com/cyj4215/libretvmobile/ui/screens/profile/ProfileViewModelTest.kt
git commit -m "feat: add profile view model for history and watchlist"
```

---

### Task 2: 轮播与网格卡片组件

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/ui/components/DiscoverBanner.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/components/DiscoverCard.kt`（整体替换）
- Test: `app/src/androidTest/java/com/cyj4215/libretvmobile/ui/components/DiscoverCardTest.kt`、`app/src/androidTest/java/com/cyj4215/libretvmobile/ui/components/DiscoverBannerTest.kt`

**Interfaces:**
- Consumes: `RecommendItem(id, title, cover, rating, isTv)`、`FallbackAsyncImage(candidates, contentDescription, modifier)`
- Produces:
  ```kotlin
  @Composable fun DiscoverCard(item: RecommendItem, imageCandidates: List<String>, onSearch: (String) -> Unit, modifier: Modifier = Modifier)

  @Composable fun DiscoverBanner(
      items: List<RecommendItem>,
      imageCandidates: (RecommendItem) -> List<String>,
      onSearch: (String) -> Unit,
      autoAdvanceMillis: Long = 5_000L,
      modifier: Modifier = Modifier,
  )
  ```
  `DiscoverCard` 去掉原 `index: Int` 参数。`DiscoverBanner` 在 `items.size < 2 || autoAdvanceMillis <= 0` 时不启动自动翻页循环。

- [ ] **Step 1: 写失败测试**

```kotlin
// DiscoverCardTest
@Test fun card_clickInvokesSearchWithTitle() { /* onNodeWithText("繁花").performClick(); assertEquals("繁花", searched) */ }
@Test fun card_withoutRating_hidesRatingBadge() { /* 无 "8.7" 与 "豆瓣" 文本 */ }
@Test fun card_withRating_showsBadgeAndMeta() { /* 存在 "8.7" 与 "剧集 · 豆瓣 8.7" */ }
@Test fun card_withoutCover_showsTitleInitial() { /* cover = "" → 占位显示 "繁"，点击仍触发 onSearch */ }

// DiscoverBannerTest
@Test fun banner_showsTitleAndSearchAction() { /* 两个 item，autoAdvanceMillis = 0；存在 "繁花" 与 "搜索片源 ›" */ }
@Test fun banner_emptyList_rendersNothing() { /* items = emptyList()，onNodeWithText("搜索片源 ›").assertDoesNotExist() */ }
@Test fun banner_singleItem_doesNotAutoAdvance() { /* autoAdvanceMillis = 5000，waitForIdle，页码不变 */ }
```

- [ ] **Step 2: 跑测试确认失败**

Run: `./gradlew :app:compileDebugAndroidTestKotlin`
Expected: FAIL（`DiscoverBanner` 未定义、`DiscoverCard` 仍要求 `index`）

- [ ] **Step 3: 实现两个组件**

`DiscoverCard`：`Column` + 2:3 封面（`FallbackAsyncImage`，`RoundedCornerShape(10.dp)`），右上角评分角标（仅 `rating != null` 时渲染，深色圆角背景 + 白字），标题 `maxLines = 2`、`titleSmall`，meta 行 `"${if (item.isTv) "剧集" else "电影"}" + rating?.let { " · 豆瓣 $it" }`、`bodySmall` + `onSurfaceVariant`。

`DiscoverBanner`：`items` 为空直接 `return`。`rememberPagerState(pageCount = { items.size })` + `HorizontalPager`，并在 `items.size` 变化时把越界页码夹回（`LaunchedEffect(items.size) { if (pagerState.currentPage > items.lastIndex) pagerState.scrollToPage(items.lastIndex) }`）。`Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp))`。每页：底层 `FallbackAsyncImage`（`ContentScale.Crop`）+ `Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)))`，上层 `Row`：缩略海报 `72.dp × 108.dp`、`Column`（标题 `titleMedium` 白字 2 行、meta 白字 70% 透明、"搜索片源 ›" 用 `TextButton`，点击 `onSearch(item.title)`）。底部一行圆点指示器（当前页 `primary`，其它 `outline`）。自动翻页：

```kotlin
LaunchedEffect(pagerState, items.size, autoAdvanceMillis) {
    if (items.size < 2 || autoAdvanceMillis <= 0L) return@LaunchedEffect
    while (true) {
        delay(autoAdvanceMillis)
        if (!pagerState.isScrollInProgress) {
            pagerState.animateScrollToPage((pagerState.currentPage + 1) % items.size)
        }
    }
}
```

- [ ] **Step 4: 跑测试确认通过**

Run: `./gradlew :app:compileDebugAndroidTestKotlin`（instrumentation 用例需要设备：`./gradlew :app:connectedDebugAndroidTest --tests "*DiscoverBannerTest"`）
Expected: 编译 PASS；有设备时用例 PASS

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/cyj4215/libretvmobile/ui/components/DiscoverBanner.kt app/src/main/java/com/cyj4215/libretvmobile/ui/components/DiscoverCard.kt app/src/androidTest/java/com/cyj4215/libretvmobile/ui/components/DiscoverCardTest.kt app/src/androidTest/java/com/cyj4215/libretvmobile/ui/components/DiscoverBannerTest.kt
git commit -m "feat: add discover banner and grid poster card"
```

---

### Task 3: 发现页重排（HomeScreen / HomeViewModel）

**Files:**
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/home/HomeScreen.kt`（整体重写）
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/home/HomeViewModel.kt`
- Test: `app/src/androidTest/java/com/cyj4215/libretvmobile/ui/screens/home/HomeScreenTest.kt`（整体重写）
- Test: `app/src/test/java/com/cyj4215/libretvmobile/ui/screens/home/HomeViewModelTest.kt`

**Interfaces:**
- Consumes: `DiscoverCard`、`DiscoverBanner`（Task 2）
- Produces:
  ```kotlin
  data class HomeUiState(
      val preference: RecommendPreference = RecommendPreference(RecommendSource.HOT_LIST),
      val items: List<RecommendItem> = emptyList(),
      val loading: Boolean = true,
      val loadingMore: Boolean = false,
      val error: String? = null,
      val loadMoreError: String? = null,
      val empty: Boolean = false,
      val hasMore: Boolean = false,
      val endReached: Boolean = false,
      val serverBaseUrl: String = "",
      val imageMode: ImageMode = ImageMode.DIRECT,
  )

  @Composable fun HomeRoute(discoverRepository: DiscoverRepository, preferences: AppPreferences, onSearch: (String) -> Unit)

  @Composable fun HomeScreen(
      state: HomeUiState,
      onSearch: (String) -> Unit = {},
      onRefresh: () -> Unit = {},
      onPreferenceChange: (RecommendPreference) -> Unit = {},
      onLoadMore: () -> Unit = {},
      onRetryLoadMore: () -> Unit = {},
      bannerAutoAdvanceMillis: Long = 5_000L,
  )
  ```
  `HomeViewModel` 构造改为 `HomeViewModel(discoverRepository, preferences)`；删除 `recentHistory` / `continueWatching` / `watchlist` 与对应订阅。

- [ ] **Step 1: 写失败测试（HomeScreenTest 重写）**

```kotlin
@Test fun discoverCard_clickInvokesSearchWithTitle()          // 保留，断言 onSearch("繁花")
@Test fun discoverPage_hasNoSearchField()                     // onNodeWithText("搜索片名").assertDoesNotExist()
@Test fun discoverPage_hasNoHistoryOrWatchlistSections()      // "最近观看"、"继续观看"、"片单" 都不存在
@Test fun banner_showsSearchAction()                          // 存在 "搜索片源 ›"
@Test fun tvMode_showsRegionalHotTagsAndSelectsJapaneseDrama()// 保留
@Test fun doubanCharts_showFiveDoubanLists()                  // 保留
@Test fun loadMoreButton_invokesCallback()                    // 保留
@Test fun loadMoreError_showsRetry()                          // 保留
@Test fun autoLoad_doesNotRunOnInitialComposition()           // 保留
```

所有用例传 `bannerAutoAdvanceMillis = 0L`。`HomeViewModelTest` 删除 `historyWithProgress_appearsInContinueWatching`、`finishedProgress_isNotContinueWatching`、`watchlistEntries_areExposedInHomeState`，并把全部 `HomeViewModel(repo, history, preferences, FakeWatchlistActions())` 改为 `HomeViewModel(repo, preferences)`。

- [ ] **Step 2: 跑测试确认失败**

Run: `./gradlew :app:testDebugUnitTest --tests "*HomeViewModelTest"` 与 `./gradlew :app:compileDebugAndroidTestKotlin`
Expected: FAIL（构造参数、`HomeUiState` 字段不存在）

- [ ] **Step 3: 实现**

`HomeViewModel`：删除 `historyStore` / `watchlistStore` 参数、`recentHistory` / `continueWatching` / `watchlist` 字段、`continueWatching()` 私有函数、两处 `onEach` 订阅、`MAX_WATCHLIST` 常量。

`HomeScreen`：`LazyVerticalGrid(columns = GridCells.Fixed(2), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp), state = gridState)`；所有头部区块用 `item(span = { GridItemSpan(maxLineSpan) })`，顺序为：`DiscoverBanner`（`state.items.take(5)`，`imageCandidates = { ImageUrlBuilder.candidates(state.serverBaseUrl, it.cover, state.imageMode) }`）→ 来源 `PaperTabs` → `RecommendationFilters` → `PaperSectionHeader("影单", action = 刷新)` + 说明文字「点击按片名搜索片源」→ 网格卡片 → `PaginationFooter`（跨列）。`PaperScaffold(title = "发现", subtitle = "纸上影单 · ${serverLabel(state.serverBaseUrl)}")`，不要 `action`。`AutoLoadMoreEffect` 改用 `LazyGridState`（`layoutInfo.visibleItemsInfo`、`firstVisibleItemIndex` 接口与 `LazyListState` 一致）。

- [ ] **Step 4: 跑测试确认通过**

Run: `./gradlew :app:testDebugUnitTest --tests "*HomeViewModelTest"`、`./gradlew :app:compileDebugKotlin`
Expected: PASS

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/cyj4215/libretvmobile/ui/screens/home/HomeScreen.kt app/src/main/java/com/cyj4215/libretvmobile/ui/screens/home/HomeViewModel.kt app/src/androidTest/java/com/cyj4215/libretvmobile/ui/screens/home/HomeScreenTest.kt app/src/test/java/com/cyj4215/libretvmobile/ui/screens/home/HomeViewModelTest.kt
git commit -m "refactor: rebuild discover page as banner plus poster grid"
```

---

### Task 4: 我的页 UI

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/profile/ProfileScreen.kt`
- Test: `app/src/androidTest/java/com/cyj4215/libretvmobile/ui/screens/profile/ProfileScreenTest.kt`

**Interfaces:**
- Consumes: `ProfileUiState`、`ProfileViewModel`（Task 1）、`PosterCard`、`PaperSectionHeader`、`PaperEmptyState`、`ConfirmDialog`、`HistoryEntry.progressFraction()/remainingLabel()`
- Produces:
  ```kotlin
  @Composable fun ProfileRoute(
      historyStore: HistoryActions,
      watchlistStore: WatchlistActions,
      settings: SettingsRepository,
      onResume: (HistoryEntry) -> Unit,
      onSearch: (String) -> Unit,
      onSources: () -> Unit,
      onLiveSources: () -> Unit,
      onSettings: () -> Unit,
  )

  @Composable fun ProfileScreen(
      state: ProfileUiState,
      onResume: (HistoryEntry) -> Unit = {},
      onRemoveHistory: (HistoryEntry) -> Unit = {},
      onClearHistory: () -> Unit = {},
      onSearch: (String) -> Unit = {},
      onSources: () -> Unit = {},
      onLiveSources: () -> Unit = {},
      onSettings: () -> Unit = {},
  )
  ```

- [ ] **Step 1: 写失败测试**

```kotlin
@Test fun historyList_showsEpisodeAndRemainingTime()   // "第 1 集 · 剩余 6 分钟"
@Test fun historyWithoutDuration_showsUnknownRemaining() // durationMs = 0 → "第 1 集 · 剩余时间未知"，进度条不崩
@Test fun emptyHistory_showsEmptyHint()                // "还没有播放记录"
@Test fun removeButton_invokesRemoveCallback()         // 点 contentDescription "删除 测试历史" → 回调收到该 entry
@Test fun clearButton_requiresConfirmation()           // 点 "清空" 出现 ConfirmDialog，点 "清空记录" 后才回调
@Test fun continueWatching_shownWhenPresent()          // "继续观看" 存在
@Test fun watchlistRail_showsStatusLabel()             // "想看"
@Test fun entries_openTargetScreens()                  // "片源管理" → onSources，"直播源" → onLiveSources，"设置" → onSettings
```

- [ ] **Step 2: 跑测试确认失败**

Run: `./gradlew :app:compileDebugAndroidTestKotlin`
Expected: FAIL（`ProfileScreen` 未定义）

- [ ] **Step 3: 实现**

`ProfileScaffold` 用 `PaperScaffold(title = "我的")`（无 action、无返回）。内容 `LazyColumn`（`contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)`）：

1. 服务器区块：`serverUrl` 去协议前缀（复用 discover 页的 `serverLabel` 写法，本文件内私有实现），第二行 `"LibreTV ${serverVersion ?: "尚未获取"} · App ${BuildConfig.VERSION_NAME}"`。
2. `PaperSectionHeader("继续观看")` + `LazyRow` 的 `PosterCard(title, cover, subtitle = "第 ${episodeIndex + 1} 集 · ${remainingLabel()}", progress = progressFraction(), onClick = onResume)`；空则整块不渲染。
3. `PaperSectionHeader("播放历史", action = 清空 TextButton enabled = history.isNotEmpty())` + 有则逐条 `HistoryRow`，无则 `PaperEmptyState(title = "还没有播放记录", message = "去发现页找一部，播放后会自动记录。")`。
4. `PaperSectionHeader("我的片单")` + `LazyRow` 的 `PosterCard(subtitle = 想看/在看/看完, onClick = { onSearch(entry.title) })`；空则整块不渲染。
5. 入口三行（`PaperListRow(title, metadata, trailing = "›", onClick)`）：片源管理、直播源、设置。
6. 页脚 GPL 声明文字（从设置页搬同一句）。

`HistoryRow`：`Row`，封面 `FallbackAsyncImage` `56.dp × 84.dp`，中列标题 2 行 + `"第 ${episodeIndex + 1} 集 · ${remainingLabel()}"` + `LinearProgressIndicator(progressFraction())`，尾列 `IconButton(Icons.Outlined.Delete, contentDescription = "删除 ${entry.title}")`。整行 `clickable { onResume(entry) }`，删除按钮的 `clickable` 覆盖在外层之上（`Box` 内层可点击即可，注意 `IconButton` 自带点击域）。

清空走 `ConfirmDialog(title = "清空播放记录", message = "将删除全部播放历史和续播进度，无法撤销。", confirmLabel = "清空记录")`。

- [ ] **Step 4: 跑测试确认通过**

Run: `./gradlew :app:compileDebugAndroidTestKotlin`；有设备时 `./gradlew :app:connectedDebugAndroidTest --tests "*ProfileScreenTest"`
Expected: PASS

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/cyj4215/libretvmobile/ui/screens/profile/ProfileScreen.kt app/src/androidTest/java/com/cyj4215/libretvmobile/ui/screens/profile/ProfileScreenTest.kt
git commit -m "feat: add profile screen with continue watching and history"
```

---

### Task 5: 导航与底栏

**Files:**
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/navigation/MainAppShell.kt:20-33,88-92`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/navigation/AppNavHost.kt:42-54,85-149,199-233`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/ui/navigation/AppDestinationTest.kt`
- Test: `app/src/androidTest/java/com/cyj4215/libretvmobile/ui/navigation/MainAppShellTest.kt`

**Interfaces:**
- Consumes: `HomeRoute(discoverRepository, preferences, onSearch)`（Task 3）、`ProfileRoute(...)`（Task 4）
- Produces: `AppDestination.PROFILE.route == "profile"`；`Routes.PROFILE = "profile"`；`Routes.SETTINGS = "settings"` 保留。

- [ ] **Step 1: 写失败测试**

```kotlin
// AppDestinationTest
@Test fun fromRoute_profileMapToTopLevelDestinations() {
    assertEquals(AppDestination.PROFILE, AppDestination.fromRoute("profile"))
    assertEquals(AppDestination.LIVE, AppDestination.fromRoute("live"))
    assertEquals(AppDestination.SEARCH, AppDestination.fromRoute("search?query={query}"))
    assertNull(AppDestination.fromRoute("settings"))
}

// MainAppShellTest
@Test fun bottomBar_navigatesToProfile() { /* 点 "我的" → AppDestination.PROFILE */ }
```

- [ ] **Step 2: 跑测试确认失败**

Run: `./gradlew :app:testDebugUnitTest --tests "*AppDestinationTest"`
Expected: FAIL（`profile` 仍映射不到 PROFILE）

- [ ] **Step 3: 实现**

`MainAppShell`：`PROFILE("profile")`。`AppNavHost`：新增 `Routes.PROFILE`；`onNavigate` 里 `AppDestination.PROFILE -> Routes.PROFILE`；新增 `composable(Routes.PROFILE)` 组装 `ProfileRoute`，`onResume` 用与发现页历史一致的方式构造 `PlaybackRequest.Vod` 并 `context.startActivity(PlaybackContract.toIntent(context, request))`；`DISCOVER` 的 `HomeRoute` 只传 `discoverRepository`、`preferences`、`onSearch`；`SEARCH` 的 `SearchRoute` 去掉 `onBack`；`SETTINGS` 仍从我的进入并保留返回。新增返回键策略：

```kotlin
val currentTopLevel = AppDestination.fromRoute(backStackEntry?.destination?.route)
BackHandler(enabled = currentTopLevel != null && currentTopLevel != AppDestination.DISCOVER) {
    navController.navigate(Routes.DISCOVER) { popUpTo(Routes.DISCOVER); launchSingleTop = true }
}
```

- [ ] **Step 4: 跑测试确认通过**

Run: `./gradlew :app:testDebugUnitTest --tests "*AppDestinationTest"`、`./gradlew :app:compileDebugKotlin`
Expected: PASS

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/cyj4215/libretvmobile/ui/navigation/MainAppShell.kt app/src/main/java/com/cyj4215/libretvmobile/ui/navigation/AppNavHost.kt app/src/test/java/com/cyj4215/libretvmobile/ui/navigation/AppDestinationTest.kt app/src/androidTest/java/com/cyj4215/libretvmobile/ui/navigation/MainAppShellTest.kt
git commit -m "feat: route bottom bar profile tab to profile screen"
```

---

### Task 6: 搜索页去返回、设置页去清空按钮

**Files:**
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/search/SearchScreen.kt:52-130`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/settings/SettingsScreen.kt:130-165,228,352-379`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/settings/SettingsViewModel.kt:77-82`
- Test: `app/src/androidTest/java/com/cyj4215/libretvmobile/ui/screens/search/SearchScreenTest.kt`、`app/src/androidTest/java/com/cyj4215/libretvmobile/ui/screens/settings/SettingsScreenTest.kt`

**Interfaces:**
- Produces: `SearchRoute(repository, recentSearchStore, initialQuery, onOpenItem, onConfigureSources)`（无 `onBack`）；`SettingsRoute` 无 `onClearHistory`；`SettingsViewModel` 无 `clearHistory()`。

- [ ] **Step 1: 写失败测试**

```kotlin
// SearchScreenTest
@Test fun searchField_hasSearchButton() { /* 点 "搜索" 触发 onSearch */ }
@Test fun searchPage_hasNoBackButton() { /* onNodeWithText("返回").assertDoesNotExist() */ }

// SettingsScreenTest
@Test fun settings_hasNoClearHistoryButton() { /* onNodeWithText("清空观看记录").assertDoesNotExist() */ }
```

- [ ] **Step 2: 跑测试确认失败**

Run: `./gradlew :app:compileDebugAndroidTestKotlin`
Expected: FAIL（`SearchScreen` 仍带返回按钮、设置页仍有清空按钮）

- [ ] **Step 3: 实现**

`SearchScreen`：删除 `onBack` 参数与 `TextButton("返回")`；`Row` 里改为搜索框 `weight(1f)` + `TextButton(onClick = onSearch) { Text("搜索") }`。`SearchRoute` 同步删除 `onBack`。`SettingsScreen` / `SettingsRoute` 删除 `onClearHistory` 参数、`confirmClearHistory` 状态、`ConfirmDialog(清空观看记录)` 与对应 `OutlinedButton`；`SettingsViewModel` 删除 `clearHistory()` 与 `HistoryActions` 依赖（`historyCount` 仍需从 `historyStore.history.first().size` 取，故保留构造参数，仅删方法）。

- [ ] **Step 4: 跑测试确认通过**

Run: `./gradlew :app:compileDebugKotlin`、`./gradlew :app:compileDebugAndroidTestKotlin`
Expected: PASS

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/cyj4215/libretvmobile/ui/screens/search/SearchScreen.kt app/src/main/java/com/cyj4215/libretvmobile/ui/screens/settings/SettingsScreen.kt app/src/main/java/com/cyj4215/libretvmobile/ui/screens/settings/SettingsViewModel.kt app/src/androidTest/java/com/cyj4215/libretvmobile/ui/screens/search/SearchScreenTest.kt app/src/androidTest/java/com/cyj4215/libretvmobile/ui/screens/settings/SettingsScreenTest.kt
git commit -m "refactor: drop back button from search and clear-history from settings"
```

---

### Task 7: 全量验证与文档同步

**Files:**
- Modify: `README.md`（若「我的 → 片源管理」等路径描述与实际不符则更新）
- Modify: `AGENTS.md`（若新增构建/验证命令）
- Modify: `docs/superpowers/specs/2026-12-08-libretv-mobile-ui-rework-design.md`（状态改为已实现）

- [ ] **Step 1: 全量构建与静态检查**

Run: `./gradlew testDebugUnitTest lint assembleDebug`
Expected: BUILD SUCCESSFUL；lint 无新增 Error

- [ ] **Step 2: 真机/模拟器 UI 测试**

Run: `./gradlew connectedDebugAndroidTest`（无设备时跳过并在交付说明列出该命令）
Expected: PASS

- [ ] **Step 3: 手工验收清单**

1. 发现页一路滑到「已显示全部 N 部推荐」，途中无历史/片单区块。
2. 发现页无搜索输入框；底部「搜索」进入后无返回按钮。
3. 发现页封面为两列大图，顶部轮播可滑动、约 5 秒自动切换。
4. 「我的」有继续观看、播放历史（可删单条、可清空）、片单、片源管理、直播源、设置。
5. 在「我的」按返回键回到「发现」而不是退出。
6. 设置页可进，导出/导入、主题、播放开关、诊断、退出登录均可用。

- [ ] **Step 4: 提交**

```bash
git add README.md AGENTS.md docs/superpowers/specs/2026-12-08-libretv-mobile-ui-rework-design.md
git commit -m "docs: record ui rework verification"
```
