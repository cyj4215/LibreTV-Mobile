# LibreTV Mobile 番剧专区实现计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [x]`) syntax for tracking.

**Goal:** 按 `docs/superpowers/specs/2026-12-24-anime-zone-design.md` 实现“番剧专区”第一版：底边栏新增番剧一级入口、当季放送与番剧详情、基于中文名/原名/别名的多路找片源，并完成发现页收敛、旧偏好兼容、测试与文档。

**Architecture:** 新增 `AnimeRepository`（`LibreTvRepository` 实现，带内存缓存），数据经自己服务端现有 `/api/proxy?url=...` 读取 Bangumi 公开只读接口；纯解析器 `BangumiJson`、标题变体 `AnimeSearchVariants` 与 UI 状态机分离。UI 新增 `ui/screens/anime` 三个页面（列表/详情/找片源）与 `AnimeSummaryRouteCodec`，找片源复用现有 `SearchRepository` 与 `SearchGrouping`；发现页移除 BANGUMI 来源，旧偏好/旧导出回退默认。

**Tech Stack:** Kotlin 2.2.10、Jetpack Compose（BOM 2026.03.01，Material3、foundation grid）、Navigation Compose、OkHttp 5 / org.json、DataStore Preferences、kotlinx.coroutines；测试 JUnit4 + MockWebServer + 协程测试。

**Spec:** `docs/superpowers/specs/2026-12-24-anime-zone-design.md`

## Global Constraints

- 保留工作区既有未提交改动（播放器来源选择/启动页等）；**本计划不执行 git commit**，所有改动留在工作区由用户复核。
- 只读 Bangumi 公开资料，必须经自己服务端 `/api/proxy?url=...`；不得把 `ltv_session` 发给 Bangumi；不新增 Android 权限；不接资源站/不抓 HTML。
- 不修改上游服务端；不改播放器/直播/点播行为；不新增第三方依赖（使用已有 org.json、OkHttp、Compose、icons-extended）。
- 所有 UI 文案用中文与中文标点；复用“纸上影单”组件与主题 token，不新增配色常量；标题语义/点击区域/空态与错误态沿用现有组件。
- minSdk 26；日期用 `java.time`；ID 只接受纯数字（避免注入代理 URL）。
- 旧发现偏好/旧导出中的 `BANGUMI` 不崩：解码为 `null` 并回退默认；服务端 `defaultRecommendSource="bangumi"` 映射为 `null`。
- 文件读写使用当前运行环境允许的工具（本会话 filesystem MCP 未挂载）；验证命令：`JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home ./gradlew testDebugUnitTest lint assembleDebug`（并按需 `compileDebugAndroidTestKotlin`）。
- 当前无 Android 设备：UI 测试只保证源码编译；真机项在 README 标记 `PENDING — no connected device`。

## Review Focus

- Bangumi 日历/条目返回的字段缺失或类型变化（`rating` 缺失、`name_cn` 为空、`infobox` 别名是字符串而非数组、`images` 为空）：解析不能抛异常或丢整条，不能显示“null”。
- `/api/proxy` 失败形态：代理自身 502 文本、上游 404 JSON、会话 401、8 秒超时——分别映射为可重试错误、`番剧资料不存在或已下架`、重新登录、网络失败；不能白屏。
- 找片源自动补搜：中文名 0 结果才补原名/别名；有源级失败时停止自动补搜（避免把所有源都拖垮）；手动换名/重试失败源只请求目标源；旧请求结果不得覆盖新请求（generation）。
- 搜索结果合并：不同名字命中同一 `sourceKey|vodId` 只保留一条；分组命中标注取组内首选条目的命中词；无来源 key 时用名称兜底。
- 打开/刷新番剧页：刷新失败但已有数据时保留列表并标“上次结果”；首载失败给重试；空数组不崩；今天没有条目时给可操作空态。
- 旧数据兼容：旧偏好、旧导出（含 `source:"BANGUMI"`、`bangumiWeekday`）解码后回退默认；服务端默认源为 `bangumi` 时不出现空发现页。
- 底边栏 5 项（开直播）时标签不截断、点击路由正确；非“发现”顶级 tab 返回仍回发现；来源详情/找片源的返回栈不丢数据。

---

### Task 1: 番剧数据层（模型、解析、变体、API、仓储、缓存、旧数据迁移）

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/api/AnimeModels.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/api/BangumiJson.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/api/AnimeSearchVariants.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/repository/AnimeRepository.kt`
- Modify: `data/api/LibreTvApiClient.kt`、`data/api/LibreTvApi.kt`、`data/api/DiscoverModels.kt`、`data/api/DiscoverCatalog.kt`、`data/api/DiscoverJson.kt`、`data/api/LibreTvJson.kt`、`data/local/RecommendPreferenceCodec.kt`、`data/repository/LibreTvRepository.kt`、`di/AppContainer.kt`
- Test: `data/api/BangumiJsonTest.kt`、`data/api/AnimeSearchVariantsTest.kt`、`data/api/LibreTvApiTest.kt`、`data/repository/LibreTvRepositoryTest.kt`、`data/api/DiscoverJsonTest.kt`、`data/api/DiscoverCatalogTest.kt`、`data/transfer/*Test.kt`、`ui/screens/home/HomeViewModelTest.kt` 及其他实现 `LibreTvApiClient` 的假实现

**Interfaces:**
- Consumes: `ApiResult`、`executeJson`、`requestBuilder`、`apiForSavedServer()`、`handleUnauthorized()`、`SearchRepository`、`SearchGrouping`、`SearchFailure`、`SourceConfig`。
- Produces: `AnimeSummary/AnimeCalendarDay/AnimeDetail/AnimeSearchVariant`、`BangumiJson.parseCalendar/parseSubject`、`AnimeSearchVariants.fromSummary/fromDetail`、`LibreTvApiClient.animeCalendar()/animeSubject(id)`、`AnimeRepository.calendar(force)/subject(id, force)`、`AppContainer.animeRepository`。发现页 `RecommendSource` 仅剩 `DOUBAN/HOT_LIST`。

**Steps:**
- [x] 写解析/变体/API/仓储测试并确认先失败。
- [x] 实现模型、解析、变体、API（代理目标 URL）、仓储缓存、DI 暴露。
- [x] 移除发现页 BANGUMI：`RecommendSource`、`BangumiCalendarDay`、`bangumiWeekday`、`DiscoverJson.parseBangumi`、`LibreTvApi.bangumiCalendar`、`LibreTvJson` 映射改为 `"bangumi" -> null`、`RecommendPreferenceCodec` 对旧名返回 `null`、仓储 load 去掉 BANGUMI 分支。
- [x] 更新受影响的单测与假实现；运行 `./gradlew testDebugUnitTest`（先跑相关测试类）。

---

### Task 2: 发现页与底边栏调整

**Files:**
- Modify: `ui/navigation/MainAppShell.kt`（新增 `AppDestination.ANIME`、标签/图标、顺序）
- Modify: `ui/screens/home/HomeViewModel.kt`、`ui/screens/home/HomeScreen.kt`（移除 BANGUMI 分支/星期筛选/文案）
- Modify: `ui/screens/profile/ProfileScreen.kt`（底边栏说明）
- Test: `ui/navigation/AppDestinationTest.kt`、`ui/screens/home/HomeViewModelTest.kt`、`androidTest/.../MainAppShellTest.kt`、`androidTest/.../ProfileScreenTest.kt`

**Interfaces:**
- Produces: `AppDestination.ANIME("anime")` 位于 `DISCOVER` 之后；`MainAppShell` 可见顺序 发现/番剧/搜索/[直播]/我的。

**Steps:**
- [x] 更新 `AppDestinationTest`（`anime` 顶级；5 项可见性只在 shell 层）与发现相关测试。
- [x] 修改 shell、HomeViewModel/HomeScreen、ProfileScreen 文案；更新 androidTest 断言。
- [x] 编译与相关单测通过。

---

### Task 3: 番剧页状态（AnimeFormat / AnimeZoneViewModel）与测试

**Files:**
- Create: `ui/screens/anime/AnimeFormat.kt`、`ui/screens/anime/AnimeZoneViewModel.kt`
- Test: `ui/screens/anime/AnimeFormatTest.kt`、`ui/screens/anime/AnimeZoneViewModelTest.kt`

**Interfaces:**
- Produces: `AnimeFormat.weekdayLabel(weekday): String`、`AnimeFormat.seasonLabel(date): String`、`AnimeFormat.todayWeekday(date): Int`、`AnimeFormat.cardMeta(item): String`；`AnimeCalendarSelection`、`AnimeZoneUiState`、`AnimeZoneViewModel(animeRepository, today = { LocalDate.now() })` 与 `refresh()/select(selection)`。

**Steps:**
- [x] 写格式与 ViewModel 测试（默认今天、切星期/全部、排序、刷新失败保留旧数据与 stale、首载失败、空列表、季度边界）。
- [x] 实现并跑通测试。

---

### Task 4: 番剧详情状态（AnimeDetailViewModel）与测试

**Files:**
- Create: `ui/screens/anime/AnimeDetailViewModel.kt`
- Test: `ui/screens/anime/AnimeDetailViewModelTest.kt`

**Interfaces:**
- Produces: `AnimeDetailUiState(summary, detail, loading, error)`、`AnimeDetailViewModel(initial, animeRepository)`、`retry()`；404 文案“番剧资料不存在或已下架”。

**Steps:**
- [x] 写成功/404/失败重试/详情失败摘要仍在的测试。
- [x] 实现并跑通。

---

### Task 5: 找片源状态（AnimeFindViewModel）与测试

**Files:**
- Create: `ui/screens/anime/AnimeFindViewModel.kt`
- Test: `ui/screens/anime/AnimeFindViewModelTest.kt`

**Interfaces:**
- Produces: `AnimeFindStatus`、`AnimeFindGroup`、`AnimeFindUiState`、`AnimeFindViewModel(initial, animeRepository, searchRepository)`、`searchWith(variant)`、`retry()`、`retryFailedSources()`；命中词合并规则（`sourceKey|vodId` 去重，缺失用 `sourceName|vodId`）。

**Steps:**
- [x] 写状态机测试：中文名命中、0 结果自动补原名、补到别名、全部 0 结果空态、请求错误与重试、源级失败停止自动补搜、重试失败源只请求失败源、手动换名、无片源、详情失败回退摘要、旧请求不覆盖新请求。
- [x] 实现并跑通。

---

### Task 6: 页面、导航与共享组件

**Files:**
- Create: `ui/navigation/AnimeSummaryRouteCodec.kt`、`ui/components/SearchGroupRow.kt`、`ui/screens/anime/AnimeComponents.kt`、`AnimeZoneScreen.kt`、`AnimeDetailScreen.kt`、`AnimeFindScreen.kt`
- Modify: `ui/screens/search/SearchScreen.kt`（改用共享行/失败行）、`ui/navigation/AppNavHost.kt`（`ANIME`、`ANIME_DETAIL`、`ANIME_FIND` 路由与回调）
- Test: `ui/navigation/AnimeSummaryRouteCodecTest.kt`；androidTest：`AnimeZoneScreenTest.kt`、`AnimeDetailScreenTest.kt`、`AnimeFindScreenTest.kt`、`AppNavHostTest.kt`（如有需要）

**Interfaces:**
- Consumes: 上述 ViewModel、`CoverImage`、`Paper*` 组件、`SearchGrouping`、`PlaybackContract` 不需要改动。
- Produces: 完整路由：`anime`（顶级）、`anime_detail/{anime}`、`anime_find/{anime}`；详情“找片源”进 find；find 结果点击进现有 `detail/{item}`；“去搜索页”进现有 `search?query=`；“去配置片源”进 `sources`。

**Steps:**
- [x] 提取 `SearchGroupRow`/`FailureRow`，保持搜索页行为不变。
- [x] 实现三屏与卡片、路由与返回栈；接入 `AppNavHost`。
- [x] 写 androidTest 源码；跑 `compileDebugAndroidTestKotlin` 与 `assembleDebug`。

---

### Task 7: 文档、构建与审查

**Files:**
- Modify: `README.md`、`PRODUCT.md`、`DESIGN.md`、`AGENTS.md`、`THIRD_PARTY_NOTICES.md`
- Verify: `./gradlew testDebugUnitTest lint assembleDebug`、`./gradlew compileDebugAndroidTestKotlin`、`graphify update .`（若可用）、`git diff` 审查。

**Steps:**
- [x] 更新文档：番剧专区功能与限制、入口/底边栏、数据来源与隐私、验证状态（测试数、真机待验收）、非目标措辞、Bangumi 致谢。
- [x] 运行完整验证命令并修复；记录实际输出与未验证项。
- [x] 最终审查 diff（确认未触碰播放器等既有未提交改动、无无关文件、文档与实际一致）。

## 完成记录（2026-12-24）

- Tasks 1–7 已实现；按 Global Constraints 未执行 git commit（工作区保留既有未提交改动）。
- 验证通过：`JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home ./gradlew testDebugUnitTest lint assembleDebug :app:compileDebugAndroidTestKotlin`；66 个测试类、525 个 JVM 测试、0 失败；debug APK 已生成；`graphify update .` 已更新图谱。
- 未验证（环境无设备与真实服务端凭证）：真实 `/api/proxy` 取 Bangumi 的连通性与耗时、真实片源命中率、真机 320dp/5 tab/返回栈、封面 `lain.bgm.tv` 直连/代理加载、Compose UI 测试实际执行。

## 第二阶段：类型浏览修订（2026-12-24，用户澄清后追加）

### 范围

用户澄清番剧专区应能“翻看各种类型的番剧 → 点开有简介 → 快速搜索有没有播放资源”。第一版缺少按题材浏览；本次追加分类浏览与数据通道修订。

### 任务

- [x] 实测 Bangumi：`GET /v0/subjects` 的 `tag` 参数被忽略；类型筛选只能 `POST /v0/search/subjects`（`filter.tag` + `sort=heat`）；上游 `/api/proxy` 仅 GET。
- [x] 数据层：新增 `BangumiApiClient` / `BangumiApi`（客户端直连 `api.bgm.tv`，应用 UA、无 Cookie；GET 日历/条目、POST 类型搜索）与 `AnimeRepositoryImpl`（30/10/10 分钟内存缓存）；`AnimeGenres` 词表与展示词表；`AnimeBrowsePage`、`AnimeSummary.genres`、`BangumiJson.parseSearchSubjects`。
- [x] 从服务端 API/仓储移除番剧代理方法（`LibreTvApi`、`LibreTvApiClient`、`LibreTvRepository`、`AppContainer`），清理相关测试/Fake；搜索失败源 key 映射保留。
- [x] `AnimeCatalogViewModel`：首屏、切类型重置、分页去重/到底/失败重试、刷新失败保留旧数据、过期结果丢弃。
- [x] UI：`AnimeZoneRoute`（模式切换，默认分类）、`AnimeCatalogScreen`（模式/类型标签、卡片、自动加载与底部状态、空/错/刷新失败）、`AnimeSeasonScreen`（原 `AnimeZoneScreen` + 模式标签）；`AnimeFormat.cardMeta` 支持类型；详情按钮下加“找片源”说明；路由 codec 增加 genres。
- [x] 测试：`BangumiApiTest`、`AnimeRepositoryImplTest`、`AnimeGenresTest`、`AnimeCatalogViewModelTest`；扩展 `BangumiJsonTest`、`AnimeFormatTest`、`AnimeSummaryRouteCodecTest`；AndroidTest 改为 `AnimeSeasonScreenTest` 并新增 `AnimeCatalogScreenTest`。
- [x] 文档：新增设计修订 `docs/superpowers/specs/2026-12-24-anime-zone-browse-design.md`；更新原设计状态、README、PRODUCT、DESIGN、AGENTS、THIRD_PARTY_NOTICES 与图谱。
- [x] 验证：`JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home ./gradlew testDebugUnitTest lint assembleDebug :app:compileDebugAndroidTestKotlin` 通过；70 个测试类、550 个 JVM 测试、0 失败；AndroidTest 仅编译未运行。

### 完成记录（第二阶段）

- 通道变化：番剧资料由“经服务端 `/api/proxy`”改为“客户端直连 `https://api.bgm.tv`”（应用 UA、无 Cookie、只读）；内容检索/账号/会话仍只走用户服务端。
- 未验证：真机直连 `api.bgm.tv` 连通性/耗时、Bangumi 对匿名 POST 的频率限制、`sort=heat` 的实际观感、320dp 双标签行布局、Compose UI 测试实际执行。
