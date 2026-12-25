# LibreTV Mobile 直连视频源（本地 CMS 片源）设计

- 日期：2026-12-25
- 状态：设计已确认，待实施
- 版本：3.12.0（versionCode 19）
- 协议基线：LibreSpark/LibreTV v2.24.4 服务端源码（`src/lib/cms-parser.ts`、`src/app/api/search/route.ts`、`src/app/api/detail/route.ts`、`src/app/api/source/test/route.ts`、`src/lib/source-list.ts`、`src/lib/types.ts`）

## 1. 背景与目标

现有 LibreTV Mobile 通过用户自建的 LibreTV 服务端完成搜索、详情与播放（`/api/search`、`/api/detail`、`/api/source-list` 等）。用户希望在 App 内直接接入视频源，不再只能依赖服务端配置：

- 在现有 App 内新增**直连片源模式**，与现有服务端模式**混合共存**：服务端照常连接，影视推荐/榜单仍由服务端提供；用户导入的直连片源作为额外片源参与搜索。
- 直接兼容 LibreTV 片源配置/订阅 JSON：支持粘贴文本导入与订阅 URL 导入。
- 客户端按 LibreTV 的规则**直接请求用户导入的 Apple CMS 采集接口**（搜索、详情、源测试），并用现有 Media3 播放链路播放。

## 2. 产品决策

1. **混合共存**：不新增登录/连接模式；服务端连接仍是主流程。直连片源与现有片源同列，启用后参与搜索。影视页/榜单保持服务端来源。
2. **协议按 LibreTV 服务端规则复刻**：请求路径、查询参数、UA、分页上限、线路选择、详情页回退、相关度过滤全部与 LibreTV v2.24.4 对齐（见 §6）。
3. **配置文件兼容范围**（v1）：
   - 新版 LibreTV-SourceList JSON：`{ "name"?, "sources": [{ "name", "url", "detail"?, "isAdult"? }], "liveSources"?: [...] }`
   - 裸 `sources` 数组：`[{ "name", "url", "detail"?, "isAdult"? }]`
   - 旧版 `api_site` 对象：`{ "<key>": { "api" | "url", "name", "detail"? } }`
   - `liveSources` v1 **不导入**，仅在导入结果中提示忽略数量。
4. **不做资源站目录抓取**：不内置任何源、不请求分类/最新列表页，仅按 LibreTV 规则在详情接口无剧集时回退抓取用户指定源的详情页（`/index.php/vod/detail/id/{id}.html`）。
5. **播放**：直连源返回的剧集地址走现有 Media3 直链播放；失败时的 `/api/proxy` 回退继续使用已连接服务端（混合模式保留），不改变播放器行为。

## 3. 非目标（v1）

- 不兼容 TVBOX（`{sites:[…]}`）配置与“接口目录”裸数组（需要先拿到样例再定，后续可加 parser）。
- 不自动导入 `liveSources`；直播源继续走现有直播源管理。
- 直连订阅只支持手动刷新，不做定时自动刷新。
- 不支持直连源的批量编辑/移动分组；粘贴导入的源不支持单条编辑（可启停、测试、删除）。
- 不引入新的播放器能力、下载、弹幕、字幕等。
- 不改变现有服务端 API 契约，不要求修改上游服务端。

## 4. 现状与约束

- 数据层入口：`LibreTvRepository` 实现 `ConnectionRepository` / `SearchRepository` / `DetailRepository` / `SourcesRepository` / `SettingsRepository` / `DiscoverRepository`。
- 片源模型：`SourceConfig(id, key, name, url, detail, isAdult, enabled, origins, sortOrder)`，`SourceOrigin { SERVER_DEFAULT, SERVER_SUBSCRIPTION, MANUAL }`，全部持久化在 `preferences.sources`（`SourceCodec` JSON）。
- 服务端刷新：`LibreTvRepository.refreshSourcesInternal` 调 `SourceMerger.merge(current, serverDefaults, subscriptionSources, manual)`，manual 通过 `origins` 保留；`logout()` 调 `preferences.clearServerConfig()` 清空 sources。
- 搜索：`LibreTvRepository.search(keyword, sources?)` 把启用源整体发给服务端 `/api/search`；`detail(item)` 把 `source` 序列化给 `/api/detail`；`testSource(id)` 用 `api.search("1", [source])`。
- 详情换源（`DetailViewModel.loadAlternatives`）、番剧找片源（`AnimeFindViewModel`）都调用 `repository.search(...)`，因此只要 `search` 涵盖直连源，这些链路自动生效。
- 播放：`PlayerActivity` 用服务端 baseUrl 构造 `/api/proxy` 回退；直链播放不依赖服务端会话。
- 构建与测试：Kotlin + Compose + Media3，`mockwebserver` 已是 `testImplementation` 依赖；JVM 测试 549 项、模拟器 Compose UI 测试 207 项（3.11.0 基线）。

## 5. 数据模型与存储

### 5.1 SourceOrigin 与 SourceConfig

- `SourceOrigin` 增加 `DIRECT`。
- `SourceConfig` 增加可选字段 `subscriptionUrl: String = ""`，表示该直连源来自哪个直连订阅（空 = 粘贴导入/独立源）。
- 直连源的 `id` 与 `key` 统一为规范化 URL 的稳定 id：`UrlNormalizer.sourceId(canonicalSourceUrl(url))`，保证失败源映射（`SearchFailure.sourceKey`）与结果 `SearchItem.sourceKey` 一致。
- 同一个 URL 被导入多次时按规范化 URL 去重；`isAdult` 保留，但搜索沿用现有客户端行为 `filterAdult=false`（不做额外成人过滤，与当前服务端搜索请求一致）。

### 5.2 SourceMerger

`SourceMerger.merge(current, serverDefaults, subscriptionSources, manual, direct = emptyList())`：

- `serverDefaults + subscriptionSources` 与 `manual + direct` 分别按规范化 URL 去重。
- 服务端源合并时 `origins` 取并集：服务端 origins ∪ 既有 origins ∪（若 URL 也在 manual 中）MANUAL ∪（若 URL 也在 direct 中）DIRECT。
- 本地源（manual + direct）不在服务端列表中的，保留并合并既有启停 `enabled` / `sortOrder`；`id` 归一化为 canonical id。
- 含 `DIRECT` 的源 `key` 统一取 canonical id（不再沿用服务端 key）。
- 服务端刷新/订阅同步**永不删除**直连源；同 URL 合并为一条，transport 规则见 §7.1。

### 5.3 直连订阅

- 新增模型 `DirectSubscription(url, name, lastSyncedAt)`（持久化在 `AppPreferences` 新 key `direct_subscriptions`）。
- 与 `SourceConfig.subscriptionUrl` 关联：属于该订阅的直连源都带 `subscriptionUrl = 规范化订阅 URL`。
- 同名/同 URL 订阅规范化处理与 LibreTV 一致：trim、去掉尾部空 `?` / `#` 与 `/`。
- 导入/刷新订阅：
  - 新解析出的源替换旧列表中 `subscriptionUrl == url` 的源；
  - 按 canonical URL 保留既有源的 `enabled` 与 `sortOrder`（新源默认启用、追加在末尾）；
  - 远端已不存在的旧订阅源被移除；
  - 拉取或解析失败时**不修改**旧源，只返回错误。
- 删除订阅：移除该订阅及其名下源（若某源同时有其他 origin，则只去掉 `DIRECT`/`subscriptionUrl` 归属，不整条删除；规则同 `deleteManualSource`）。

### 5.4 AppPreferences / 登出 / 导出导入

- 新 key：`direct_subscriptions`（JSON 数组，字段 `url/name/lastSyncedAt`）。
- `SourceCodec.toJson` / `toSourceConfig` 增加可选 `subscriptionUrl`（缺失默认空，兼容旧数据）。
- `logout()`：在 `clearServerConfig()` 前取出带 `DIRECT` 的源，清除后以 `origins = {DIRECT}` 写回；`cachedSources` 同步为这些源；`direct_subscriptions` 不受登出影响。
- `LocalDataSnapshot` 增加 `directSubscriptions: List<DirectSubscription> = emptyList()`；`LocalDataTransferCodec` 读写可选字段，`CURRENT_VERSION` 保持 1（旧导出可导入，新导出包含直连配置）；`LocalDataTransfer` 导出/导入/回滚同时保存恢复 `directSubscriptions`。
- `SettingsRepository` 的统计（`currentSourceCount` 等）直接读 `preferences.sources`，因此自动包含直连源；文案无需改动。

## 6. 直连协议层（新增 `data/direct/`）

### 6.1 DirectSourceListParser

输入文本或已解析 JSON，输出：

`DirectSourceList(name: String?, sources: List<SourceConfig>, ignoredLiveCount: Int, stats: DirectImportStats)`，其中 `DirectImportStats(vodImported, duplicates, invalidUrls, liveIgnored)`。

解析规则：

1. **LibreTV-SourceList 对象**：顶层含 `sources` 数组（或 `liveSources` 数组）→ 取 `name`（可选字符串）、`sources[]`；每个点播源 `url` 必须为 http/https 字符串（trim、去尾部空 `?/#`、去尾部 `/`），`name` 缺省用 hostname，`detail` 可选，`isAdult` 严格 `=== true`。
2. **裸数组**：顶层是数组 → 视为 `sources`。
3. **旧版 api_site 对象**：顶层对象、无 `sources`/`liveSources` 数组、且有至少一个成员值为对象且含字符串 `api` 或 `url` → 按 `key -> { api|url, name?, detail? }` 解析；`name` 缺省用 hostname。
4. 其他结构报错：“订阅内容格式不正确（缺少 sources 数组）”。
5. 先按 canonical URL 去重再截断，点播源上限 100（与 LibreTV `MAX_VOD_SOURCES` 一致）；无效 URL/重复项计入统计，不阻塞其余条目。
6. 没有任何有效点播源时报错：若原本只有 `liveSources` 提示“只有直播源，当前版本未导入直播源”；否则提示格式/为空错误。
7. 源 `id`/`key`、`origins = {DIRECT}`、`enabled = true`（由调用方/合并层再保留旧启停）。

JSON 宽容：优先标准 `JSONObject`/`JSONArray` 解析；失败后尝试“字符串感知”的宽松清理（仅对字符串字面量之外的区域去除 `//` 行注释、`/* */` 块注释与尾随逗号，**不得破坏 URL 中的 `https://`**），再解析；仍失败则报格式错误（不支持 Base64/压缩包装）。

`DirectImportSummary` 字段：`subscriptionName: String?`、`imported: Int`、`duplicates: Int`、`invalid: Int`、`liveIgnored: Int`、`subscriptionUrl: String?`。用于 UI 摘要文案与测试断言。

### 6.2 CmsParser（搜索/详情/详情页/相关度）

与 LibreTV `cms-parser.ts` 行为对齐：

- **大整数 ID**：解析前用正则将 `"键": 123456789012345678`（16 位以上整数字面量）改写为字符串，再用 `JSONObject` 解析，保证 `vod_id` 精度；`vod_id` 统一 `String`。
- **搜索响应** `parseSearchList(data, source)`：
  - `list` 为 `null`/缺失 → 空列表；非数组 → 抛 `API返回的数据格式无效`。
  - 映射 `SearchItem(sourceKey=source.key, sourceName=source.name, sourceUrl=source.url, vodId, name, pic, typeName, year, area, remarks)`；`name` 缺失为空串，其余缺失为空串。
- **相关度过滤**：与 LibreTV 一致实现 `normalizeTitle`（去空白、标点、符号，转小写）、季数别名解析（`第 N 季`/中文数字/独立末尾数字；查询侧允许无空格，标题侧独立数字需空格；显式季数带附注可匹配）、多词全命中、数字边界检查；`filterRelevantResults(items, keyword)` 在直连源结果进入合并前执行。直接移植 LibreTV `cms-parser.test.ts` 的用例为单测 fixture。
- **播放地址解析** `extractEpisodesFromPlayUrl(vod_play_url)`：
  - `$$$` 拆线路 → `#` 拆集 → 每集按 `$` 拆分，`$` 数量 >1 时取第 2 段作为 URL，过滤非 `http(s)`；
  - 有线且包含 `.m3u8` 的线路则取第一条含 m3u8 的线路，否则取第一条非空线路。
- **`vod_content` 兜底**：正则提取 `$https://…m3u8`（RFC 3986 合法查询字符；`$` 仅在不紧跟 `http(s)://` 时视为查询字符），去前缀 `$` 与尾部空 `?/#`。
- **详情响应** `parseDetail(data, source)`：`list[0]`；先 play_url 后 content；映射 `VideoDetail(episodes, VideoInfo(title=vod_name, cover=vod_pic, description=vod_content, remarks=vod_remarks, year=vod_year, area=vod_area, actor=vod_actor))`（空字符串按 `str` 规则转空串）。
- **详情页 HTML 回退** `parseDetailPageHtml(html, source)`：
  - 先通用 `$https?://…m3u8`，无则匹配非凡特征路径 `$https?://…/YYYYMMDD/N_hash/index.m3u8`；
  - 去重（保序）、去 `(` 后内容、去尾部空 `?/#`；
  - 标题取 `<h1>`，简介取 `class="sketch"` 的 div 去标签；映射 `VideoInfo`（sourceKey/sourceName/sourceUrl 填充）。

### 6.3 DirectCmsClient

独立 OkHttp 调用（**不经过** `LibreTvApi` 的 cookie 拦截器/`requestBuilder`）：

- 客户端：`httpClient.newBuilder().connectTimeout(8s).readTimeout(8s).build()`（可传入共享 base client；单请求超时通过 per-call client 或 `withTimeout` + `Call.cancel()` 控制；协程取消时取消在途请求）。
- 请求头：`User-Agent` 与 LibreTV 相同的 Chrome UA（`Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36`）、`Accept: application/json`。**绝不发送 `Cookie` / `ltv_session` / 服务端 Authorization**。
- URL 构造：以 `HttpUrl` 解析 source.url（首次解析时归一化并去尾斜杠），用 `newBuilder().addQueryParameter(...)` 保留基地址已有查询参数：
  - 搜索：`ac=videolist&wd={keyword}&pg={page}`（keyword 由 HttpUrl 编码）
  - 详情：`ac=videolist&ids={vodId}`
  - 源测试：`ac=videolist&wd=test`
- 搜索 `search(keyword, sources)`：
  - 每源先取第 1 页并解析 `pagecount`（缺省/非法按 1，范围 `1..5`），再并行取后续页（最多 5 页；单页失败丢弃该页，与 LibreTV 一致）。
  - 单请求超时 8s；单源总死线 10s（从该源实际开始执行时计时，到点取消在途请求并标记超时）；整体并发上限 4 个源（`Semaphore(4)`，等待名额的时间不计入单源死线）；每个源独立 try/catch，失败产出 `SearchFailure(sourceKey, sourceName, message, timedOut)`。
  - 每源结果先经 `filterRelevantResults` 再合并；去重键 `${sourceKey}_${vodId}`。
  - 返回 `SearchResult(items, failedSources = failures.size, failures)`（按源拼接后由聚合层排序，或在 client 内保留源顺序、聚合层统一排序）。
- 详情 `detail(vodId, source)`：
  - 第一步 `GET {base}?ac=videolist&ids={id}`（10s）→ `parseDetail`；解析结果 `episodes` 非空即成功。
  - 第二步（无剧集/解析失败）：`detailRoot = (source.detail.ifBlank { originOf(source.url) }).trimEnd('/')`，GET `{detailRoot}/index.php/vod/detail/id/{id}.html`（10s）→ `parseDetailPageHtml`。`originOf(url)` 取 `scheme://host[:port]`（非默认端口才带端口），与 LibreTV `new URL(source.url).origin` 一致。
  - 仍无剧集 → `ApiResult.ParseFailure("未找到播放资源")`；HTTP 非 2xx 保留状态码并返回 `HttpFailure`；IOException→`NetworkFailure`；解析失败→`ParseFailure`。
  - `id` 校验 `^[\w-]+$`（与 LibreTV 一致），否则 `ParseFailure("无效的视频ID")`。
- 源测试 `test(source)`：GET `?ac=videolist&wd=test`，6s 超时；HTTP 2xx 且搜索响应可解析（`list` 可空）→ 成功（返回结果数/耗时可选）；否则返回失败信息（`HTTP xxx`、`超时`、解析错误）。不要求返回非空列表。
- 订阅拉取 `fetchSourceList(url)`：GET 订阅 URL（Accept json + 同上 UA，8s，不带 Cookie）；非 2xx → `HttpFailure`/明确错误“HTTP xxx”；文本交 `DirectSourceListParser`；错误信息直接用于 UI（格式错误/为空等）。

### 6.4 错误与超时汇总

- 所有直连错误信息不得包含 Cookie、会话、完整播放 URL 的查询参数；文案与现有 `ApiResult` 失败语义一致（网络失败/HTTP 状态/解析失败）。
- 直连源超时/HTTP 失败/格式错误都会作为 `SearchFailure` 进入搜索失败卡；源测试失败写入现有 `SourceHealthStore`（key 使用 source.id）。

## 7. 仓库编排

### 7.1 搜索分流

`LibreTvRepository.search(keyword, sources?)`：

1. `targets = (sources ?: preferences.sources.first()).filter(SourceConfig::enabled)`（统一按 `enabled` 过滤；调用方传入列表时同样遵守启用状态，与 `enabledSources()` 一致）。
2. 按 `SourceOrigin.DIRECT in origins` 分流：
   - `serverTargets`（不含 DIRECT）：有则调用 `api.search(keyword, serverTargets)`（沿用 `toSearchRequestJson` 的 key 补全与 `enrichFailures`；HTTP 401 照旧 `handleUnauthorized` 并触发会话失效）。
   - `directTargets`（含 DIRECT）：有则调用 `directCms.search(keyword, directTargets)`。
   - 两边并行（`coroutineScope { async ... }`）。
3. 合并见 §7.2/§7.3。

### 7.2 SearchAggregator

纯函数对象 `SearchAggregator.merge(server: ApiResult<SearchResult>?, direct: SearchResult?, keyword: String)`，实现：

- 合并 items 后按 `sourceKey_vodId` 去重（保序：服务端在前、直连在后，与 LibreTV `aggregateOutcomes` 类似）。
- 排序：`normalizeTitle(name) == normalizeTitle(keyword)` 的精确命中优先；其次按 `name` 用 `Collator.getInstance(Locale.SIMPLIFIED_CHINESE)` 比较；再按 `sourceName` 比较（对齐 LibreTV `zh-Hans-CN` localeCompare）。
- failures 合并；`failedSources = failures.size`。

### 7.3 失败语义矩阵

| 服务端源 | 直连源 | 结果 |
|---|---|---|
| 无 | 有 | 直接返回直连 `SearchResult`（含直连 failures）；直连返回失败则直接返回该失败 |
| 有 | 无 | 保持现状：返回 `api.search` 的 `ApiResult` |
| 有 | 有：服务端 Success | `Success(合并 items + 两边 failures)` |
| 有 | 有：服务端 HttpFailure(401) | 触发会话失效并返回该 401 失败（不让直连结果掩盖登录过期） |
| 有 | 有：服务端其他失败，直连 Success | `Success(items=直连 items, failures=直连 failures + SearchFailure(sourceKey="", sourceName="服务端", message=服务端错误))`（即使直连 items 为空也这样返回，保留失败信息） |
| 有 | 有：服务端 Success，直连失败 | `Success(服务端 items, failures=服务端 failures + SearchFailure(sourceName="直连片源", message=直连错误))` |
| 有 | 有：两边都失败 | 返回服务端失败 |

注：`DirectCmsClient.search` 逐源 try/catch，正常情况下总是返回 `Success`（全部源失败也以 failures 表达）；上表的“直连失败”仅指 client 自身异常/未初始化等意外情况。

### 7.4 详情、源测试与源管理

- `detail(item)`：`resolveSource(item)` 返回源；若 `DIRECT in source.origins` → `directCms.detail(item.vodId, source)`；否则原 `api.detail(item.vodId, source)`。`resolveSource` 需保证直连源能被合并后的 `cachedSources` 按 `sourceUrl` 找到；找不到时保留现有兜底构造（origins MANUAL）。
- `testSource(id)`：`DIRECT in source.origins` → `directCms.test(source)`，成功后写 `SourceHealthStore` 成功、失败按现有类别记录；其他源保持原逻辑。`testAll()` 循环调用 `testSource`，自动覆盖直连源。
- 新增 `SourcesRepository` 方法（默认参数/接口更新，同步更新测试 fake）：
  - `importDirectSources(text: String): ApiResult<DirectImportSummary>`（粘贴 JSON；解析后合并入 `preferences.sources`，保留同 URL 源启停）
  - `addDirectSubscription(url: String): ApiResult<DirectImportSummary>`（拉取 → 解析 → 保存订阅与源）
  - `refreshDirectSubscription(url: String): ApiResult<DirectImportSummary>`（成功替换该订阅源并更新 lastSyncedAt；失败保留旧源）
  - `deleteDirectSubscription(url: String)`（移除订阅及其源）
  - `deleteDirectSource(id: String)`（移除单条直连源；若源还有其他 origin，只去掉 DIRECT 归属；若是订阅源删除后订阅刷新会恢复，保持与现有订阅语义一致）
- `setSourceEnabled(id, enabled)` 复用现有实现（对直连源同样生效）。
- `addManualSource` / `updateManualSource` 保持仅服务端手动源语义不变；`provenanceLabel` 增加 `DIRECT → "直连"`。
- DI：`AppContainer` 创建共享 `DirectCmsClient(httpClient)` 注入 `LibreTvRepository`（单元测试可传入 MockWebServer 客户端；构造参数带默认实现以便既有测试无需全改）。

## 8. UI 设计

### 8.1 片源管理页「直连片源」区

入口：设置 → 数据源 → 点播片源（现有 `SourcesScreen`，标题“片源管理”）。

- `SourcesUiState.Success` 增加直连相关字段：`directSources`（或从 `sources` 按 origins 过滤）、`directSubscriptions`、`directBusy`（导入/刷新/删除中的标识）、`importSummary`（可选提示）。
- 页面顶部（测试行下方）新增「直连片源」纸面卡片区：
  - 标题“直连片源” + 纸签说明“本地直连”；
  - 说明文字：“兼容 LibreTV 源配置；搜索时由手机直连苹果CMS接口，不经过服务端。”；
  - 按钮「导入配置」→ 打开导入弹窗；
  - 订阅条目卡：名称（缺省 hostname）、订阅 URL 主机、点播源数量、上次同步时间（`yyyy-MM-dd HH:mm` 或“尚未同步”）、按钮「刷新」「删除」；刷新中禁用并显示“刷新中…”；失败在下方/警告区显示错误且保留旧源；
  - 独立直连源条目：名称、URL（maxLines 1 省略）、`PaperBadge` “直连”（来自订阅时加“订阅”标注）、Switch 启停、按钮「测试」（测试中“测试中…”）、健康状态纸签（复用现有 `sourceHealthLabel`）、删除按钮（`ConfirmDialog` 确认，提示“将从本机移除「名称」，不影响服务端片源。”）；
  - HTTP 地址（不以 https:// 开头）显示“不加密”警示纸签（与现有 HTTP 服务端警示语气一致）；
  - 空态：“还没有直连片源。粘贴 LibreTV 源配置 JSON，或添加订阅链接导入。”。
- 现有服务端/手动片源列表保持原位置与行为，只渲染非直连源（`DIRECT !in origins`）；全部源为空时的空态文案更新为：“可以点击右上角“添加”手动填写 CMS API 地址，在上方导入直连片源，或在服务端配置默认片源后刷新。”

### 8.2 导入弹窗

`ModalBottomSheet`（或现有 `Dialog` 风格的纸面弹窗）标题“导入直连片源”：

- 两种模式切换（纸切 `PaperFilterChips` 或 `PaperTabs`）：
  1. **粘贴 JSON**：多行输入框，标签/占位“粘贴 LibreTV 源配置 JSON（sources 数组或 api_site 对象）”，主按钮「导入」。
  2. **订阅链接**：单行 URL 输入框，占位“https://…/sources.json”，主按钮「添加」。
- 校验/错误内联显示在输入框下方（格式不正确、无有效点播源、网络失败、HTTP 错误等）；提交中禁用按钮并显示“导入中…/拉取中…”。
- 成功：关闭弹窗并在页面上方显示导入摘要（如“已导入 3 个点播源，跳过 1 个重复、1 个无效地址；未导入 2 个直播源。”；订阅为“已添加订阅「名称」，导入 N 个点播源…”）。
- 订阅 JSON 无 `name` 时用订阅 URL hostname；订阅名称不可编辑（v1）。

### 8.3 状态与无障碍

- 导入/刷新/删除/测试的加载、失败、重试路径明确；失败保留既有列表。
- 所有交互控件有中文文本标签（按钮文字）；开关为 `Role.Switch`（现有模式）；弹窗输入框有语义标签；错误文本不只靠颜色（现有 warning/error 区）。
- 遵循 DESIGN.md：纸面卡片、纸签、12dp 圆角、无新硬编码颜色、无装饰渐变；错误红不用于普通按钮；不使用衬线字体。

### 8.4 其他页面

- 搜索页：无需改布局。直连源结果与非直连源一起按分组显示；失败卡显示直连源名/“服务端”；直连源失败项支持只重试失败源（现有重试失败源逻辑按 source 列表调用 `repository.search(query, targets)`，需确认直连源包含在重试 target 内并被正确分流）。
- 详情页、番剧找片源页、片单、历史、播放器：不做 UI 改动；直连源详情成功后“播放第 1 集/来源切换/多来源”沿用现有逻辑。播放直链失败后的 `/api/proxy` 回退仅在已连接服务端时可用（混合模式即如此）。
- 空态提示：“还没有可用的点播片源”仍成立（直连源启用后 `hasEnabledSources` 为 true）。

## 9. 安全、隐私与产品边界

- 直连请求由手机直接发起，目标 CMS/订阅服务器会看到用户 IP；**绝不向直连源发送** `ltv_session`、Cookie、服务端地址或 Authorization。使用独立 `DirectCmsClient`（不经过 `LibreTvApi.redirectSafeClient` 的 Cookie 拦截器）。
- 仅接受 http/https 源地址；HTTP 源在 UI 明确警示“不加密”；不忽略 TLS 证书错误。
- 不内置任何片源或订阅配置；不发布/分享源列表；不抓取分类/目录页，仅按 LibreTV 规则在详情接口无剧集时回退抓取用户指定源的详情页。
- 诊断报告不新增直连 URL/配置全文（保持现有脱敏字段）；本地导出导入包含直连源与订阅元数据（用户主动导出文件）。
- 更新文档：
  - `PRODUCT.md`：Capabilities 增加直连片源说明；约束中“明确不做：抓取第三方 CMS HTML 页面或采集外部资源站”改写为“不内置、不分发源配置；允许用户自行导入 LibreTV 兼容直连源并由客户端直连；不抓取资源站目录页，仅在详情接口无剧集时回退用户指定源的详情页”；Operating Context 说明直连源不带服务端 Cookie；健康状态/数据位置补充直连源与订阅元数据。
  - `AGENTS.md`：接口与安全补充直连片源协议（请求路径、UA、不带 cookie、不发服务端）、验证项。
  - `DESIGN.md`：片源管理“直连片源”区/导入弹窗/纸签/HTTP 警示/空态文案规范。
  - `README.md`：功能更新、验证状态与测试数量。

## 10. 测试与验收

### 10.1 JVM 单元测试

- `DirectSourceListParserTest`：对象/裸数组/旧 `api_site` 对象解析；URL 归一化（尾斜杠、空 `?/#`、http/https 校验）；去重与 100 上限；非法/缺字段跳过与统计；仅 `liveSources` 报错；宽容 JSON（注释/尾逗号）。
- `CmsParserTest`：移植 LibreTV `cms-parser.test.ts` 关键用例——18 位 `vod_id` 精度；`list:null`/非数组；`vod_play_url` 线路选择（优先 m3u8、否则首条、空线路）；`vod_content` 提 m3u8；详情页 HTML 提取与日期哈希路径；`normalizeTitle`/季数/多词/数字边界相关度；`VideoInfo` 字段映射。
- `DirectCmsClientTest`（MockWebServer）：搜索请求路径与 query（`ac=videolist&wd=…&pg=1`）、UA/Accept 头、**断言无 Cookie 头**、`pagecount` 分页上限 5 与后续页失败容错、单源超时（短超时测试）、HTTP 非 2xx 与解析失败；详情请求 `ids=…`、剧集为空时回退详情页 HTML 与 URL 构造；源测试 `wd=test`；订阅拉取与异常。
- `SearchAggregatorTest`：去重、精确命中优先、中文 Collator 排序、failure 合并、失败矩阵各分支（含 401 不被掩盖、服务端失败合成 failure）。
- `SourceMergerTest` 扩展：直连源保留/启停/排序保留、同 URL 合并 origins 并带 DIRECT、服务端刷新不删直连源。
- `AppPreferences`/`SourceCodec`：`subscriptionUrl` 编解码兼容、旧 JSON 缺字段解码；`DirectSubscription` 存取；`LocalDataTransfer` 新字段导出导入往返与旧快照兼容；`logout()` 保留直连源并清服务端源。
- 现有 549 项 JVM 测试保持通过（接口新增方法更新 fake/默认实现）。

### 10.2 Compose UI 测试

- `SourcesScreenTest`（或新增直连测试）：直连区空态与「导入配置」按钮；导入弹窗两种模式切换、空输入校验、错误提示、成功摘要、订阅条目刷新/删除、直连源启停/测试/删除确认、直连纸签与 HTTP 警示；现有 SourcesScreen 测试更新。
- `SearchScreenTest` / 相关 ViewModel 测试：直连源失败卡（fake repository 返回带直连源名的 failures）；现有测试全通过。
- 更新 `SourcesRepository` 的所有测试 fake。

### 10.3 模拟器与手工走查

- 扩展 `~/.hermes/cache/scratch/mock/server.py`：新增 CMS 路由（如 `/cms/api.php/provide/vod` 支持 `ac=videolist&wd=&pg=` 搜索、`ac=videolist&ids=` 详情、`wd=test` 源测试；`/cms2/...` 第二源；`/sub/sources.json` 返回 SourceList JSON；详情页 HTML 回退源）；记录请求头验证无 `Cookie`。
- 走查流程：连接 mock 服务端 → 片源管理导入粘贴 JSON（含 sources + liveSources）→ 搜索关键词命中直连源 → 进入详情 → 播放 m3u8；添加订阅 URL → 刷新/删除；源测试与启停；HTTP 源警示；服务端失败/直连成功场景（临时停 mock 服务端接口）与 401 场景。
- 复查：1.3×/2.0× 字体下导入弹窗、直连区列表、搜索失败卡；横屏/320dp 宽度无溢出；`uiautomator`/截图 + `vision_analyze`（按 `android-compose-ui` skill）。

### 10.4 门槛

- `./gradlew testDebugUnitTest lint assembleDebug :app:compileDebugAndroidTestKotlin`
- `./gradlew connectedDebugAndroidTest`（模拟器全量，新增测试计入总数）
- `./gradlew assembleRelease` + `apksigner verify` + `aapt2 dump badging` 确认 versionCode 19 / 3.12.0；签名与既有证书一致（`811818152afeac4a46ded5b923fde422bc291e42630e28da602ed87110b482a2`）。
- 更新 `android-compose-ui` skill 与 vault 记录；按既有发布流程打 tag 与 GitHub Release。

## 11. 风险与兼容性

- **旧版 `api_site` 实际样例**：设计按 LibreTV 历史 `config.js` 的常见形态 `{key:{api,name,detail?}}` 实现，实施前用真实样例 fixture 验证；若字段不同，只调整 `DirectSourceListParser` 的该分支，不改数据模型/UI。
- **源站差异**：部分采集接口返回分页/字段不一致；对齐 LibreTV 的 `list:null`、大整数、线路优先级与回退策略；失败作为源级失败呈现而不崩溃。
- **直连手机请求暴露 IP、部分 HTTP 源被系统明文策略拦截**：UI 警示；若系统策略禁止明文，请求以网络失败呈现并可重试/删除该源。
- **同 URL 同时存在于服务端与直连**：源合并后带 DIRECT，优先本地直连且不再向服务端发送；`key` 统一为 canonical id 可能改变原有 key（仅在该源被导入直连后），接受该权衡并在测试覆盖。
- **服务端登出**：直连源保留、订阅保留；健康记录仍随现有 `logout` 清空（与现有行为一致）。
- **本地数据兼容**：旧快照无 `directSubscriptions`/`subscriptionUrl` 时按空值导入；新导出的快照被旧版本导入时，新字段被忽略（旧版本可能把 DIRECT 源归入 MANUAL，属可接受降级）。
- **旧版 App 导入含 DIRECT 的导出**：`SourceOrigin.valueOf` 不识别新枚举时会走 fallback `MANUAL`（现有 `SourceCodec` 行为），不崩溃。

## 12. 关键文件清单

新增：
- `app/src/main/java/com/cyj4215/libretvmobile/data/direct/DirectModels.kt`（`DirectSourceList`、`DirectImportStats`、`DirectImportSummary`、`DirectSubscription`）
- `app/src/main/java/com/cyj4215/libretvmobile/data/direct/DirectSourceListParser.kt`
- `app/src/main/java/com/cyj4215/libretvmobile/data/direct/CmsParser.kt`
- `app/src/main/java/com/cyj4215/libretvmobile/data/direct/DirectCmsClient.kt`
- `app/src/main/java/com/cyj4215/libretvmobile/data/repository/SearchAggregator.kt`
- 对应单元测试（`DirectSourceListParserTest`、`CmsParserTest`、`DirectCmsClientTest`、`SearchAggregatorTest`）

修改：
- `data/api/ApiModels.kt`（`SourceOrigin.DIRECT`、`SourceConfig.subscriptionUrl`）
- `data/local/AppPreferences.kt`（direct_subscriptions key、SourceCodec 字段、clearServerConfig/logout 相关存取）
- `data/repository/SourceMerger.kt`
- `data/repository/LibreTvRepository.kt`（search 分流/合并、detail 分流、testSource、直连导入/订阅接口、logout 保留）
- `data/transfer/LocalDataSnapshot.kt`、`LocalDataTransfer.kt`、`LocalDataTransferCodec.kt`
- `di/AppContainer.kt`
- `ui/screens/sources/SourcesViewModel.kt`、`SourcesScreen.kt`（直连区、导入弹窗、摘要/错误、状态）
- `ui/components` 如复用现有 Paper 组件则不改；`SourceOrigin` 相关 `when`/标签（如 `SourcesScreen` 的 `provenanceLabel`）
- `app/build.gradle.kts`（versionCode 19 / versionName 3.12.0，发布前）
- 测试：现有 `SourceMergerTest`、`LibreTvRepository` 相关测试、`SourcesViewModelTest`、`SourcesScreenTest` 等按接口变更更新；androidTest fakes 同步
- 文档：`PRODUCT.md`、`DESIGN.md`、`AGENTS.md`、`README.md`、`dist/RELEASE_NOTES-3.12.0.md`
