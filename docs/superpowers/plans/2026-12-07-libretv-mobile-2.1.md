# LibreTV Mobile 2.1 豆瓣榜单实现计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans (recommended) or superpowers:subagent-driven-development to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 在不新增第三方 API 的前提下，把发现页扩展为豆瓣电影/剧集主题标签、剧集地区热门、五个豆瓣固定榜单和可持续加载的分页。

**Architecture:** 新增纯配置/归一化层 `DiscoverCatalog`；`LibreTvRepository` 继续调用现有 `/api/douban` 和 `/api/hot-list`，固定豆瓣页大小为 50；`HomeViewModel` 管理分页游标、去重、取消旧请求和错误恢复；`HomeScreen` 渲染两组标签、榜单选择、自动加载和分页 footer。

**Tech Stack:** Kotlin、Jetpack Compose、Coroutines/StateFlow、现有 OkHttp API 客户端、JUnit 4、Compose UI Test、Gradle wrapper。

**Spec:** `docs/superpowers/specs/2026-12-07-libretv-mobile-2.1-design.md`

## Global Constraints

- 不接入 IMDb、烂番茄、Metacritic、Letterboxd、TMDb、MDBList、OMDb 或 What's on API。
- 不新增 API Key、第三方依赖、账号或客户端直接 HTML 抓取。
- 继续只调用用户自建 LibreTV 服务端的 `/api/douban` 和 `/api/hot-list`。
- 豆瓣分页固定使用 `pageSize=50`，偏移量为 `0, 50, 100, ...`。
- 短的非空页不能直接判定为最后一页；只有空页或整页无新增条目才结束。
- 所有网络失败、空结果、会话失效和分页失败都必须有可重试的 UI 状态。
- 不修改认证、片源、播放器、直播、历史和应用数据安全边界。

## Review Focus

- 电影/剧集切换时，旧标签不能带入新类型；无效标签必须回落到“热门”。
- `日剧`、`美剧`、`英剧`、`韩剧`、`港剧`、`国产剧` 必须真正进入 `/api/douban?type=tv&tag=...` 请求。
- `欧美` 和 `日本` 不能作为剧集泛化 tag；页面必须避免发送这两个无效 tag。
- `baidu_teleplay` 旧偏好不能继续请求；必须回落到 `douban_movie_weekly`。
- 快速切换筛选时，旧分页请求不能覆盖新筛选结果。
- Compose 自动加载不能在首屏组合时重复触发，也不能在加载失败状态无限重试。
- 分页失败后必须保留已显示条目，并用相同 `pageStart` 重试。

---

## File Structure

- **Create:** `app/src/main/java/com/cyj4215/libretvmobile/data/api/DiscoverCatalog.kt`
  - 集中定义豆瓣主题标签、地区热门、固定周榜、默认值和归一化函数。
- **Create:** `app/src/test/java/com/cyj4215/libretvmobile/data/api/DiscoverCatalogTest.kt`
  - 验证标签集合、无效标签回退和旧榜单回退。
- **Modify:** `app/src/main/java/com/cyj4215/libretvmobile/data/repository/LibreTvRepository.kt:211-247`
  - 使用 50 条页大小；在读取、保存和加载偏好时统一归一化。
- **Modify:** `app/src/test/java/com/cyj4215/libretvmobile/data/repository/LibreTvRepositoryTest.kt:303-341`
  - 更新页大小断言，增加旧榜单和地区 tag 测试。
- **Modify:** `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/home/HomeViewModel.kt:21-120`
  - 增加分页状态、`loadMore()`、`retryLoadMore()`、去重和请求取消。
- **Modify:** `app/src/test/java/com/cyj4215/libretvmobile/ui/screens/home/HomeViewModelTest.kt:31-203`
  - 增加分页、短页、空页、重复页、失败重试、筛选重置和旧偏好测试。
- **Modify:** `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/home/HomeScreen.kt:47-285`
  - 增加来源顺序、两组豆瓣标签、五个榜单、自动加载和分页 footer。
- **Modify:** `app/src/androidTest/java/com/cyj4215/libretvmobile/ui/screens/home/HomeScreenTest.kt`
  - 增加剧集地区标签、豆瓣榜单和分页 UI 测试。
- **Modify:** `app/build.gradle.kts:36-37`
  - 版本更新为 `versionCode=3`、`versionName="2.1.0"`。
- **Modify:** `README.md:1-24`
  - 更新 2.1 功能说明。

---

## Task 1: 建立豆瓣目录配置与归一化层

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/api/DiscoverCatalog.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/data/api/DiscoverCatalogTest.kt`

**Interfaces:**
- Consumes: `RecommendPreference`、`RecommendSource`。
- Produces:
  - `data class DoubanTagGroup(val label: String, val tags: List<String>)`
  - `data class DoubanHotList(val id: String, val label: String)`
  - `object DiscoverCatalog`
  - `movieTagGroups: List<DoubanTagGroup>`
  - `tvTagGroups: List<DoubanTagGroup>`
  - `hotLists: List<DoubanHotList>`
  - `DOUBAN_PAGE_SIZE: Int`，值为 `50`
  - `normalize(preference: RecommendPreference): RecommendPreference`
  - `normalizeDoubanType(type: String): String`
  - `normalizeDoubanTag(type: String, tag: String): String`
  - `normalizeHotListId(id: String): String`

- [ ] **Step 1: 写失败测试**

`DiscoverCatalogTest.kt` 至少断言：

- 电影标签包含 `热门`、`最新`、`经典`、`豆瓣高分`、`冷门佳片`、`华语`、`欧美`、`韩国`、`日本`、`动画`。
- 剧集标签包含 `热门`、`国产剧`、`日剧`、`韩剧`、`美剧`、`英剧`、`港剧`、`日本动画`、`综艺`、`纪录片`；不包含对剧集返回空数据的 `最新`、`经典`、`豆瓣高分`。
- 剧集标签不包含 `欧美` 和 `日本`。
- `normalizeDoubanTag("tv", "欧美") == "热门"`。
- `normalizeDoubanTag("tv", "日剧") == "日剧"`。
- `normalizeDoubanTag("movie", "不存在") == "热门"`。
- `normalizeHotListId("baidu_teleplay") == "douban_movie_weekly"`。
- `normalizeHotListId("douban_tv_chinese") == "douban_tv_chinese"`。
- `hotLists.map { it.id }` 精确等于五个豆瓣榜单 ID，不包含 `baidu_teleplay`。

- [ ] **Step 2: 运行测试确认失败**

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.data.api.DiscoverCatalogTest'
```

Expected: FAIL，原因是 `DiscoverCatalog` 尚不存在。

- [ ] **Step 3: 实现 `DiscoverCatalog`**

实现时使用以下目录：

```kotlin
电影主题：热门 / 最新 / 经典 / 豆瓣高分 / 冷门佳片
电影地区类型：华语 / 欧美 / 韩国 / 日本 / 动画
剧集主题：热门（最新/经典/豆瓣高分对 type=tv 返回空，不使用）
剧集地区类型：国产剧 / 日剧 / 韩剧 / 美剧 / 英剧 / 港剧 / 日本动画 / 综艺 / 纪录片
固定榜单：电影周榜 / 国产剧周榜 / 海外剧周榜 / 国内综艺 / 海外综艺
```

`normalizeDoubanTag` 必须对 `type` 归一化后检查标签是否属于该类型；无效标签返回“热门”。`normalizeHotListId` 只保留五个合法豆瓣榜单，其他值返回 `douban_movie_weekly`。

- [ ] **Step 4: 运行测试确认通过**

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.data.api.DiscoverCatalogTest'
```

Expected: PASS。

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/cyj4215/libretvmobile/data/api/DiscoverCatalog.kt \
  app/src/test/java/com/cyj4215/libretvmobile/data/api/DiscoverCatalogTest.kt
git commit -m "feat: add douban discovery catalog"
```

---

## Task 2: 接入 50 条页大小和偏好归一化

**Files:**
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/data/repository/LibreTvRepository.kt:211-247`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/data/repository/LibreTvRepositoryTest.kt:303-341`

**Interfaces:**
- Consumes: `DiscoverCatalog.normalize()`、`DiscoverCatalog.DOUBAN_PAGE_SIZE`、`DiscoverCatalog.normalizeHotListId()`。
- Produces: `currentPreference()`、`setPreference()`、`load()` 都输出归一化后的偏好；豆瓣请求固定 `pageSize=50`。

- [ ] **Step 1: 写失败测试**

修改现有 `discover_loadDoubanEncodesTypeTagAndPageStart`：

```kotlin
val result = repository.load(preference, pageStart = 50)
assertEquals("movie", api.lastDoubanType)
assertEquals("热门", api.lastDoubanTag)
assertEquals(50, api.lastDoubanPageStart)
assertEquals(50, api.lastDoubanPageSize)
```

再增加：

- `currentPreference_normalizesLegacyBaiduHotList`
  - 保存 `RecommendPreference(HOT_LIST, hotListId = "baidu_teleplay")`；
  - 断言 `repository.currentPreference().hotListId == "douban_movie_weekly"`。
- `discover_hotListNormalizesLegacyBaiduIdBeforeRequest`
  - 调用 `repository.load(RecommendPreference(HOT_LIST, hotListId = "baidu_teleplay"))`；
  - 断言 `FakeApi.lastHotListId == "douban_movie_weekly"`。

- [ ] **Step 2: 运行测试确认失败**

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.data.repository.LibreTvRepositoryTest'
```

Expected: FAIL，当前页大小是 25，旧百度榜单不会被归一化。

- [ ] **Step 3: 修改 repository**

在 `currentPreference()` 返回前、`setPreference()` 保存前、`load()` 开始处调用 `DiscoverCatalog.normalize()`。豆瓣分支使用 `DiscoverCatalog.DOUBAN_PAGE_SIZE`；热榜分支使用归一化后的 `hotListId`。

- [ ] **Step 4: 运行 repository 测试**

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.data.repository.LibreTvRepositoryTest'
```

Expected: PASS。

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/cyj4215/libretvmobile/data/repository/LibreTvRepository.kt \
  app/src/test/java/com/cyj4215/libretvmobile/data/repository/LibreTvRepositoryTest.kt
git commit -m "feat: normalize douban discovery requests"
```

---

## Task 3: 为 HomeViewModel 增加分页状态

**Files:**
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/home/HomeViewModel.kt:21-120`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/ui/screens/home/HomeViewModelTest.kt:31-203`

**Interfaces:**
- Consumes: `DiscoverRepository.load(preference, pageStart)` 和 `DiscoverCatalog.DOUBAN_PAGE_SIZE`。
- Produces:
  - `HomeUiState.loadingMore: Boolean`
  - `HomeUiState.hasMore: Boolean`
  - `HomeUiState.loadMoreError: String?`
  - `HomeUiState.endReached: Boolean`
  - `HomeViewModel.loadMore()`
  - `HomeViewModel.retryLoadMore()`

- [ ] **Step 1: 扩展测试替身**

把 `FakeDiscoverRepository` 改成按 `pageStart` 返回不同结果，并记录：

```kotlin
val pageResults: MutableMap<Int, ApiResult<List<RecommendItem>>>
val requestedPageStarts: MutableList<Int>
var lastPreference: RecommendPreference?
```

提供 `preference`、`currentPreference()`、`setPreference()` 和 `load()`。

- [ ] **Step 2: 写分页失败测试**

增加以下测试名：

- `firstPage_reportsHasMoreForNonEmptyDoubanPage`
- `loadMore_appendsUniqueItemsAndRequestsNextFifty`
- `shortPage_advancesByConfiguredPageSize`
- `emptyPage_finishesPagination`
- `repeatedPage_finishesPagination`
- `loadMoreFailure_keepsItemsAndRetriesSameOffset`
- `switchFilter_resetsPagination`
- `setDoubanType_resetsInvalidTagToHot`
- `setHotListId_normalizesLegacyBaidu`
- `staleLoadResult_isIgnoredAfterPreferenceSwitch`

关键断言：

```kotlin
assertEquals(listOf(0, 50), repo.requestedPageStarts)
assertEquals(listOf("A", "B", "C"), state.items.map { it.title })
assertTrue(state.hasMore)
```

失败重试必须断言 `requestedPageStarts == [0, 50, 50]`；空页和重复页必须断言 `state.hasMore == false && state.endReached`。

短页测试：第一页 1 条、第二页 1 条后再次加载，必须请求 `100`，不能请求 `51`。

筛选切换测试：初始请求后再切到 `tv`，必须断言 `requestedPageStarts == [0, 0]`，且旧条目已被清掉。为此，测试替身可对第一次请求返回一个未完成的 `CompletableDeferred`，切换偏好后再完成旧请求，最终状态必须只包含新偏好的结果。

- [ ] **Step 3: 运行测试确认失败**

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.ui.screens.home.HomeViewModelTest'
```

Expected: FAIL，因为状态字段和分页方法尚不存在。

- [ ] **Step 4: 实现 ViewModel 分页**

实现时必须遵守：

1. `HomeUiState` 增加四个字段。
2. 内部维护 `nextPageStart`、`loadedKeys` 和 `loadJob`。
3. 首次加载、刷新、切换来源/类型/标签时：先调用 `DiscoverCatalog.normalize(preference)`，取消旧 `loadJob`，清空 `loadedKeys`，`nextPageStart=0`，清空旧条目和分页错误，重新请求 `pageStart=0`。写入 UI 状态和持久化的偏好都必须是归一化后的值。
4. 首屏成功后有非空条目时：`hasMore=true`，`endReached=false`，`nextPageStart=50`。
5. `loadMore()` 仅在豆瓣来源、`hasMore=true`、`loading=false`、`loadingMore=false` 且无 `loadMoreError` 时开始。
6. 加载更多成功时以 `id` 优先、标题兜底去重；有新增条目则追加并把 `nextPageStart` 增加 50；空页或全重复页设置 `hasMore=false`、`endReached=true`。
7. 加载更多失败时保留已有条目，设置 `loadMoreError`，不改变 `nextPageStart`。
8. `retryLoadMore()` 清除错误后使用同一偏移重试。
9. 异步完成后检查当前状态中的偏好仍等于请求偏好；不相等则丢弃结果。
10. 非豆瓣来源 `hasMore=false`，不进入分页。

- [ ] **Step 5: 运行 ViewModel 测试**

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.ui.screens.home.HomeViewModelTest'
```

Expected: PASS。

- [ ] **Step 6: 提交**

```bash
git add app/src/main/java/com/cyj4215/libretvmobile/ui/screens/home/HomeViewModel.kt \
  app/src/test/java/com/cyj4215/libretvmobile/ui/screens/home/HomeViewModelTest.kt
git commit -m "feat: paginate douban discovery feed"
```

---

## Task 4: 完成首页豆瓣标签、地区榜单和分页 UI

**Files:**
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/home/HomeScreen.kt:47-285`
- Test: `app/src/androidTest/java/com/cyj4215/libretvmobile/ui/screens/home/HomeScreenTest.kt`

**Interfaces:**
- Consumes: `DiscoverCatalog`、`HomeUiState.loadingMore/hasMore/loadMoreError/endReached`、`HomeViewModel.loadMore/retryLoadMore`。
- Produces:
  - `HomeRoute` 向 `HomeScreen` 传入分页回调。
  - `HomeScreen` 增加 `onLoadMore: () -> Unit` 和 `onRetryLoadMore: () -> Unit`。
  - 来源顺序固定为 `豆瓣热门 → 豆瓣榜单 → 新番放送`。

- [ ] **Step 1: 写 UI 测试**

增加以下测试：

- `tvMode_showsRegionalHotTagsAndSelectsJapaneseDrama`
  - 状态为 `DOUBAN, type=tv, tag=热门`；
  - 点击“日剧”；
  - 断言回调偏好为 `tv / 日剧`。
- `doubanCharts_showFiveDoubanLists`
  - 状态来源为 `HOT_LIST`；
  - 断言“电影周榜”“国产剧周榜”“海外剧周榜”“国内综艺”“海外综艺”可见；
  - 断言“百度热播剧”不可见。
- `loadMoreButton_invokesCallback`
  - 状态有 1 条、`hasMore=true`、`loading=false`；
  - 点击“加载更多”；
  - 断言 `onLoadMore` 被调用。
- `loadMoreError_showsRetry`
  - 状态 `loadMoreError="网络失败"`；
  - 点击“重试”；
  - 断言 `onRetryLoadMore` 被调用。
- `autoLoad_doesNotRunOnInitialComposition`
  - 状态有 1 条、`hasMore=true`、`loading=false`；
  - 首屏组合后短暂等待；
  - 断言 `onLoadMore` 没有被调用。

- [ ] **Step 2: 运行 UI 测试确认失败**

```bash
./gradlew connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.cyj4215.libretvmobile.ui.screens.home.HomeScreenTest
```

Expected: FAIL；当前没有地区标签和分页 footer，`HomeScreen` 也没有分页回调参数。

- [ ] **Step 3: 实现来源和筛选区**

- 来源顺序使用 `listOf(DOUBAN, HOT_LIST, BANGUMI)`，标签为“豆瓣热门、豆瓣榜单、新番放送”；不要直接使用 `RecommendSource.entries[index]`。
- `DOUBAN` 使用 `DiscoverCatalog.tagGroupsFor()` 渲染两组标签：主题、地区/类型。每组一个 `PaperTabs`，选择标签时发出 `copy(source = DOUBAN, doubanTag = tag)`。
- `HOT_LIST` 使用 `DiscoverCatalog.hotLists` 渲染五个豆瓣固定榜单。
- `BANGUMI` 保留现有星期筛选。
- 保留电影/剧集类型切换。

- [ ] **Step 4: 实现分页 footer 和自动加载**

- `HomeScreen` 创建 `rememberLazyListState()` 并传给 `LazyColumn`。
- 豆瓣来源且有条目时渲染 footer：加载中、失败重试、已到底、加载更多。
- 自动加载仅在列表已滚动（`firstVisibleItemIndex > 0` 或 `firstVisibleItemScrollOffset > 0`）且接近底部时触发，避免首屏组合重复请求。
- 自动加载必须检查 `hasMore`、`loading`、`loadingMore` 和 `loadMoreError`。
- `HomeRoute` 传入 `viewModel::loadMore` 和 `viewModel::retryLoadMore`。

- [ ] **Step 5: 运行 UI 测试和编译**

```bash
./gradlew connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.cyj4215.libretvmobile.ui.screens.home.HomeScreenTest
./gradlew assembleDebug
```

Expected: 测试 PASS，Debug 构建成功；如无连接设备，记录未执行并至少运行 `assembleDebug`。

- [ ] **Step 6: 提交**

```bash
git add app/src/main/java/com/cyj4215/libretvmobile/ui/screens/home/HomeScreen.kt \
  app/src/androidTest/java/com/cyj4215/libretvmobile/ui/screens/home/HomeScreenTest.kt
git commit -m "feat: expose douban categories and paging"
```

---

## Task 5: 更新版本和 README，执行完整验证

**Files:**
- Modify: `app/build.gradle.kts:36-37`
- Modify: `README.md:1-24`

**Interfaces:**
- Consumes: 前面任务的最终行为。
- Produces: 2.1 版本元数据和用户可见的功能说明。

- [ ] **Step 1: 更新版本**

将：

```kotlin
versionCode = 2
versionName = "2.0.0"
```

改为：

```kotlin
versionCode = 3
versionName = "2.1.0"
```

- [ ] **Step 2: 更新 README**

标题改为 `# LibreTV Mobile 2.1`，并在“发现与找片”中写明：

- 豆瓣电影/剧集主题标签。
- 剧集地区热门：国产剧、日剧、韩剧、美剧、英剧、港剧。
- 豆瓣美剧/英剧分开，不用 `欧美` 泛化 tag。
- 五个豆瓣固定周榜。
- 每页 50 条、自动加载、手动加载更多、失败重试和到底提示。

- [ ] **Step 3: 运行完整自动化验证**

```bash
./gradlew testDebugUnitTest lint assembleDebug
```

Expected: 全部通过。

- [ ] **Step 4: 检查变更**

```bash
git diff --check
git status --short
git diff --stat
```

Expected: 无空白错误；变更只包含设计文档、计划文档、实现文件和对应测试。

- [ ] **Step 5: 发布前验证（可选，取决于签名环境）**

如果 `ANDROID_KEYSTORE_FILE` 等签名环境变量可用：

```bash
./gradlew assembleRelease
```

Expected: 成功生成签名 Release APK；如无法运行，记录原因并将在 CI 执行同一命令。

- [ ] **Step 6: 提交**

```bash
git add app/build.gradle.kts README.md \
  docs/superpowers/specs/2026-12-07-libretv-mobile-2.1-design.md \
  docs/superpowers/plans/2026-12-07-libretv-mobile-2.1.md
git commit -m "chore: prepare libretv mobile 2.1"
```

---

## Execution Notes

- 先完成 Task 1、Task 2，再修改 ViewModel，最后接入 UI，避免测试依赖未确定的接口。
- 每个任务完成后运行该任务列出的最小测试，不要等到最后才发现类型或状态不匹配。
- 不在代码中记录 API Key、Cookie、`ltv_session` 或其他会话信息。
- 如果真实设备没有连接，Compose instrumented test 不能执行时，运行 JVM 单元测试和 `assembleDebug`，在最终报告明确说明设备测试未执行。
