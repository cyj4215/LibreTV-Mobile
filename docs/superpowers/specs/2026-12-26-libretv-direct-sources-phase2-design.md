# LibreTV Mobile 直连视频源二期（TVBOX / 接口目录 / liveSources 导入）设计

- 日期：2026-12-26
- 状态：设计已确认，待实施
- 版本：3.13.0（versionCode 20）
- 前置：`docs/superpowers/specs/2026-12-25-libretv-direct-sources-design.md`（3.12.0）
- 协议基线：LibreSpark/LibreTV v2.24.4 服务端源码（`src/lib/tvbox-parser.ts`、`src/lib/source-list.ts`、`src/lib/types.ts`）

## 1. 背景与目标

3.12.0 的直连片源只支持 LibreTV-SourceList 的三种形态（`{sources,liveSources}` / 裸数组 / 旧 `api_site` 对象），且明确把 TVBOX 配置、接口目录裸数组和 `liveSources` 列为 v1 非目标。二期把这三项补齐，对齐 LibreTV 服务端 `tvbox-parser.ts` 的解析规则，使同一份订阅/粘贴配置在 App 内可以得到与服务端一致的结果：

- 支持 TVBOX 配置 JSON：`{sites:[…], lives:[…]}`。
- 支持接口目录（source-catalog）裸数组：`[{name?, baseUrl, enabled?}]`。
- `liveSources`（LibreTV-SourceList）与 TVBOX `lives` 不再忽略，导入到本机直播源列表。
- 三种格式统一给出跳过原因统计与截断计数；摘要与错误文案可解释。

## 2. 产品决策

1. **格式自动识别**（与 LibreTV 服务端 `parseSubscriptionPayload` 同序）：TVBOX → 接口目录 → LibreTV-SourceList。粘贴 JSON 与订阅拉取都走同一解析入口。
2. **只导入客户端能用的直连条目**：点播只收 Apple CMS 直连接口（TVBOX `type=1`，或 type 缺失/0/4 但地址命中 CMS 特征）；直播只收 M3U 播放列表。Spider（`csp_` / `.jar` / `.js` / `.py` / 本地相对路径）、XML 接口、不可搜索、非 M3U 直播（txt/单仓 JSON/type≠0）、已停用条目一律跳过并计入统计，不阻断其余条目。
3. **跳过原因与上限对齐服务端**：点播上限 100、直播上限 50（去重后截断）；跳过原因使用服务端同一套分类与中文标签（Spider 引擎 / XML 接口 / 不支持搜索 / 非 M3U 直播 / 已停用 / 地址不可用）。
4. **直播源进入现有直播源模型**：导入的直播源写入 `preferences.liveSources`，来源加入 `SourceOrigin.DIRECT`，并新增 `subscriptionUrl` 记录归属（对齐点播直连源的做法）。直播播放链路不变（仍由服务端 `/api/live/playlist` 等解析 M3U）。
5. **与现有直播源合并语义一致**：服务端刷新、订阅刷新不删除直连直播源；同 URL 合并为一条并保留启停/顺序；登出/重连保留直连直播源。

## 3. 非目标（本版）

- 不运行 TVBOX Spider / XML 接口 / 单仓 JSON / txt 频道列表直播；不解析 TVBOX 的 `ext`、`jar`、`spider` 等字段。
- 不做 TVBOX 配置导出（服务端 tvbox-export 不在 App 范围）。
- 不改变点播 CMS 搜索 / 详情 / 详情页回退 / 播放 / 代理回退协议；不改变直播播放、EPG、换台的既有行为。
- 不做直连直播播放（直播流仍走服务端解析与代理）；不做定时自动刷新；不做直连源的批量编辑/分组。
- 不新增权限、不新增网络通道、不改上游服务端契约。

## 4. 现状与约束

- 解析器：`data/direct/DirectSourceListParser.kt`（`parse(text, subscriptionUrl)` 返回 `DirectSourceList`）；`data/direct/DirectModels.kt`（`DirectSourceList` / `DirectImportSummary` / `DirectSubscription`）。
- 仓库：`data/repository/LibreTvRepository.kt` 的 `importDirectSources`、`addDirectSubscription`、`refreshDirectSubscription`、`deleteDirectSubscription`、`persistDirectImport`、`logout`、`persistConnected`；`LiveRepository` 的 `refreshSourcesFromServer`、`addManualSource`、`deleteManualSource` 等。
- 直播源模型：`data/api/LiveModels.kt` 的 `LiveSourceConfig(id, key, name, url, epg, enabled, origins, sortOrder)`；`SourceOrigin` 已有 `DIRECT`；`LiveSourceCodec` 按名称编解码 `origins`；`LiveSourceMerger.merge(current, serverDefaults, subscriptionSources, manual)` 目前只识别 `MANUAL`。
- UI：`ui/screens/sources/SourcesScreen.kt`（直连片源卡片与导入弹窗）、`ui/screens/sources/SourcesViewModel.kt`（`summaryText`）、`ui/screens/live/LiveSourcesScreen.kt`（`liveProvenanceLabel`、编辑/删除入口）与 `LiveSourcesViewModel`。
- 导出导入：`data/transfer/LocalDataTransfer(Codec)` 已包含 `liveSources`，经 `LiveSourceCodec` 编解码；`directSubscriptions` 已包含。`AppPreferences.clearServerConfig()` 会移除 `LIVE_SOURCES`。
- 构建与测试：JVM 测试 639 项（3.12.0 基线）；androidTest 含 `SourcesScreenTest`、`LiveSourcesScreenTest`；UI 测试只要求 `./gradlew :app:compileDebugAndroidTestKotlin` 编译通过（不在模拟器/真机执行设备 UI 测试）。

## 5. 数据模型与解析器

### 5.1 新枚举（`DirectModels.kt`）

```kotlin
enum class DirectImportFormat { LIBRETV, TVBOX, SOURCE_CATALOG }

enum class DirectSkipReason { SPIDER, XML, UNSEARCHABLE, NON_M3U_LIVE, DISABLED }
// 标签：Spider 引擎 / XML 接口 / 不支持搜索 / 非 M3U 直播 / 已停用
```

- 「地址不可用」（无效 URL）不进入 `skippedByReason`，由独立计数 `invalid` 表示；错误文案的原因明细里按服务端顺序追加「地址不可用 N」。
- 原因明细固定顺序（与 `tvbox-parser.ts` 一致）：`SPIDER`、`XML`、`UNSEARCHABLE`、`NON_M3U_LIVE`、`DISABLED`，最后是「地址不可用」（若 `invalid > 0`）。拼接格式 `Spider 引擎 3、XML 接口 2`。

### 5.2 DirectSourceList / DirectImportSummary

```kotlin
data class DirectSourceList(
    val name: String? = null,
    val sources: List<SourceConfig> = emptyList(),
    val liveSources: List<LiveSourceConfig> = emptyList(),
    val format: DirectImportFormat = DirectImportFormat.LIBRETV,
    val duplicates: Int = 0,
    val invalid: Int = 0,
    val skippedByReason: Map<DirectSkipReason, Int> = emptyMap(),
    val truncated: Int = 0,
    val skippedSamples: List<String> = emptyList(),
)

data class DirectImportSummary(
    val subscriptionName: String? = null,
    val imported: Int = 0,
    val importedLive: Int = 0,
    val duplicates: Int = 0,
    val invalid: Int = 0,
    val skippedByReason: Map<DirectSkipReason, Int> = emptyMap(),
    val truncated: Int = 0,
    val subscriptionUrl: String? = null,
)
```

- 移除 `liveIgnored` 字段（直播源现在会被导入）。
- `skippedSamples`：被跳过条目（不含重复、截断）的 `name`，去重、按遇到顺序、最多 3 个；无 name 的条目不入样本。
- 摘要文案 `summaryText()` 规则（段落以「，」连接，导入段之间用「、」，结尾「。」）：
  - `imported > 0` → `已导入 X 个点播源`
  - `importedLive > 0` → `已导入 Y 个直播源`
  - `duplicates > 0` → `跳过 N 个重复源`
  - `invalid > 0` → `跳过 N 个无效地址`
  - `skippedTotal > 0`（= `skippedByReason` 合计）→ `跳过 N 个不可用条目（原因明细）`
  - `truncated > 0` → `超出上限截断 N 条`
  - 例：`已导入 2 个点播源、已导入 1 个直播源，跳过 1 个重复源，跳过 2 个不可用条目（Spider 引擎 1、XML 接口 1）。`

### 5.3 格式识别与 JSON 宽容

`DirectSourceListParser.parse(text, subscriptionUrl = "")`：

1. 宽松 JSON 解析沿用现有实现，并补齐服务端 `parseSubscriptionJson` 的字符串控制字符宽容：字符串字面量内的裸控制字符（`< 0x20`）转义为 `\n` / `\r` / `\t` / `\uXXXX` 后再解析；注释与尾随逗号剥离保持现有「字符串感知」行为。仍失败：`配置不是有效的 JSON：…`（仓库层继续映射为 `配置不是有效的 JSON（格式错误）`）。
2. **TVBOX**：顶层为 JSONObject 且 `sites` 或 `lives` 是 JSONArray。
3. **接口目录**：顶层为非空 JSONArray，且**每个**条目都是带 `baseUrl` 键的 JSONObject。
4. **混用报错**：顶层为 JSONArray，部分（非全部）条目带 `baseUrl` → 抛出 `订阅内容混用了 baseUrl 与 url 两种条目，请统一为一种格式（接口目录用 baseUrl，LibreTV 源列表用 url）`。
5. 其余：LibreTV-SourceList 对象（`sources` / `liveSources` 数组）、裸 `sources` 数组、旧 `api_site` 对象（现有逻辑）。

### 5.4 TVBOX 解析

**sites → 点播源**（逐条，按 `tvbox-parser.ts: collectVodSources`）：

- 条目非对象跳过（不计数）。
- `name` 取非空字符串；`api` 取非空字符串，缺失 → 计入「地址不可用」（invalid）。
- `type` 数值化（数字或数值字符串，非有限值视为缺失）。
- `type == 3` 或 `api` 命中 Spider 特征 `^csp_|\.(?:jar|js|py)(?:[?#].*)?$`（忽略大小写）→ `SPIDER` 跳过。
- `api` 非 http(s)：本地相对路径 `^\.{0,2}/` → `SPIDER`；否则「地址不可用」。
- `searchable` 为数值 0 或字符串 `"0"` → `UNSEARCHABLE` 跳过。
- 可导入判定：`type == 1`，或 `type` 缺失/0/4 且 `api` 命中 CMS 特征 `\/api\.php\/provide\/vod(?![^?#]*\/at\/xml)(?:[/?#]|$)`（忽略大小写）。不满足时：`type == 4` → `SPIDER`，否则 `XML`。
- URL 归一化按现有 `normalizeUrl`（trim、去尾部空 `?/#`、去尾部 `/`、要求 http/https 与合法 host）→ 无效计入 invalid。
- 去重（先判重，重复计 `duplicates`）→ 上限 100（超出计 `truncated`）→ 入列。`name` 缺省用 hostname。
- 输出 `SourceConfig` 与现有直连源一致：`id/key = UrlNormalizer.sourceId(canonical)`、`origins = {DIRECT}`、`enabled = true`、`sortOrder = 0`、`subscriptionUrl` 由调用方传入。

**lives → 直播源**（`collectLiveSources`）：

- 条目非对象跳过；`url` 归一化规则：trim、去尾部空 `?/#`、**保留尾部 `/`**、要求 http/https；无效计入 invalid。
- `type` 数值化；`type` 存在且 ≠ 0 → `NON_M3U_LIVE` 跳过；URL 不匹配 M3U 特征 `\.m3u8?(?:[?#].*)?$` 且匹配 txt 特征 `\.txt(?:[?#].*)?$` → `NON_M3U_LIVE` 跳过。
- `epg`：可选；若是合法 http(s) 地址则按上面的「保留尾斜杠」规则归一化，否则丢弃（不报错）。
- 去重规则：按 `UrlNormalizer.canonicalSourceUrl`（去尾斜杠）判重；重复计 `duplicates`；上限 50（超出计 `truncated`）。
- 输出 `LiveSourceConfig(id = sourceId(canonical), key = id, name = name ?: hostname, url, epg, enabled = true, origins = {DIRECT}, sortOrder = 0, subscriptionUrl = 调用方传入)`。

### 5.5 接口目录解析（`parseSourceCatalogPayload`）

- 条目非对象 → 计入「地址不可用」（invalid）。
- `enabled === false`（严格布尔 false）→ `DISABLED` 跳过（样本记其 name）。
- `baseUrl` 必须为 http(s)；归一化同点播（去尾斜杠）；无效计入 invalid。
- 去重（重复计 `duplicates`）；上限 100（超出计 `truncated`）；`name` 缺省 hostname。直播源为空。
- 无任何可导入条目时的报错：有跳过 → `配置中没有可导入的接口源：已跳过 N 个条目（原因明细）`，有样本追加 `，如「a」「b」`；无跳过 → `配置中没有可用的接口源`。

### 5.6 LibreTV-SourceList 的 liveSources

- 解析规则同 §5.4 直播条目（无 type 检查）：无效 URL 计入 invalid，重复计 `duplicates`，上限 50 计 `truncated`，epg 可空。
- 仅含 `liveSources` 的配置现在合法：点播为空、直播非空时返回成功（`sources` 空、`liveSources` 非空）。
- 出错文案：
  - 结构非对象/数组或缺少 `sources` / `liveSources` 数组 → `订阅内容格式不正确（缺少 sources / liveSources 数组）`
  - 两者都为空数组（或空裸数组）→ `订阅内容为空（没有点播源或直播源）`
  - 有条目但全部无效/重复 → `没有可用的点播源或直播源（无效 X 个，重复 Y 个）`
  - 旧文案「只有直播源，当前版本未导入直播源」删除。

### 5.7 TVBOX 无可用条目报错

- 有跳过（`invalid + skippedByReason 合计 > 0`）→ `配置中没有可直接导入的源：已跳过 N 个条目（原因明细）`，有样本追加 `，如「a」「b」`。
- 无跳过 → `配置中没有可用的站点（sites / lives 均为空）`。

## 6. 直播源模型与仓库

### 6.1 模型与编解码

- `LiveSourceConfig` 新增 `subscriptionUrl: String = ""`（默认可空，兼容旧数据）。
- `LiveSourceCodec.sourceToJson` 增加 `subscriptionUrl`（非空才写或恒写均可，读取缺失默认空）；`origins` 名称序列化天然支持 `DIRECT`。旧导出缺少 `subscriptionUrl` 时按 `""` 导入。

### 6.2 LiveSourceMerger

签名扩展为 `merge(current, serverDefaults, subscriptionSources, manual, direct = emptyList())`，语义对齐 `SourceMerger`：

- `serverDefaults + subscriptionSources` 按 canonical URL 去重；服务端条目 `origins` = 服务端 origins（剔除 DIRECT）∪ 既有 origins（剔除 DIRECT）∪（若在 manual 中）MANUAL ∪（若在 direct 中）DIRECT；保留既有 `enabled` / `sortOrder`；`epg = server.epg ?: existing?.epg`；含 DIRECT 时 `subscriptionUrl = existing?.subscriptionUrl.ifBlank { direct 条目的 subscriptionUrl }`，否则空。
- 本地条目 `(manual + direct)` 去重后排除已在服务端集合中的 URL；以既有条目（`currentByUrl`）为基底保留 `enabled` / `sortOrder`，`name/url/epg` 取非空的新值优先（`name = source.name.ifBlank { base.name }` 等）；`origins` = base.origins（剔除 DIRECT）∪（在 manual）MANUAL ∪（在 direct）DIRECT；`subscriptionUrl` 仅在含 DIRECT 时取 `source.subscriptionUrl` → direct 条目 → base 的回退链。
- 不改变既有「服务端来源不会被本地列表删除」的行为。

### 6.3 LiveRepository

- `refreshSourcesFromServer`：`manual = current.filter { MANUAL in origins }`、`direct = current.filter { DIRECT in origins }`，`merge(current, status.defaultLiveSources, subscriptionSources, manual, direct)`；订阅拉取的 `liveSources` 仍作为 `SERVER_SUBSCRIPTION` 进入现有路径。
- 新增 `suspend fun deleteDirectSource(id: String)`：仅处理含 `DIRECT` 的来源；`origins.size > 1` → 去掉 DIRECT 并清空 `subscriptionUrl`；否则整条移除。其余来源不动。

### 6.4 LibreTvRepository：导入、订阅、登出、重连

- `persistDirectImport(payload, subscription)` 增加直播源落库（`persistDirectLiveSources`）：
  - `incoming = payload.liveSources.map { it.copy(subscriptionUrl = subscription?.url.orEmpty()) }`。
  - `remainingDirect = current.filter { DIRECT in origins && (subscription == null || subscriptionUrl != subscription.url) }`；按 canonical URL 用 `incoming` 替换同 URL 的旧直连条目（`existingOrdered`），`incoming` 中新增的追加在末尾（`appended`）。
  - `serverDefaults = current.filter { SERVER_DEFAULT in origins || SERVER_SUBSCRIPTION in origins }`，`manual = current.filter { MANUAL in origins }`；调用 `LiveSourceMerger.merge(current, serverDefaults, emptyList(), manual, existingOrdered + appended)` 后写回 `preferences.setLiveSources`。
  - 粘贴导入（`subscription == null`）为增量合并：已有直连/手动/服务端同 URL 条目保留启停与顺序并补上 DIRECT 来源；不删除已有直连直播源。
  - 订阅添加/刷新：该订阅名下旧直播源被新列表替换；远端不再存在的旧条目若 `origins.size > 1` 则去 DIRECT 并清 `subscriptionUrl`，否则移除。
  - 摘要：`imported = payload.sources.size`、`importedLive = payload.liveSources.size`、`duplicates/invalid/skippedByReason/truncated` 取自 payload。
- `deleteDirectSubscription(url)`：在现有点播清理后，再处理直播源：`subscriptionUrl == 规范化 url` 的条目：`origins.size > 1` → 去 DIRECT + 清 `subscriptionUrl`；否则移除。
- `logout()`：清除服务端配置前取出 `DIRECT in origins` 的直播源（origins 归一为 `{DIRECT}`），`clearServerConfig()` 后写回；点播直连源处理不变。
- `persistConnected(resetSources = true)`：`setLiveSources(emptyList())` 前同样保留并写回直连直播源。
- 登录重连（`resetSources = false`）不清理直播源，无需改动。

### 6.5 导出导入

`LocalDataSnapshot.liveSources` 已包含全部直播源；`LiveSourceCodec` 带 `subscriptionUrl` 后自动随导出/导入/回滚往返；旧导出无该字段按空处理。无需新增 Snapshot 字段或版本号变更。

## 7. UI

### 7.1 点播片源页（`SourcesScreen` / `SourcesViewModel`）

- 直连片源卡片说明：`兼容 LibreTV 源配置、TVBOX 与接口目录；搜索时由手机直连苹果CMS接口，不经过服务端；导入的直播源会进入直播源列表。`
- 空态：`还没有直连片源。粘贴 LibreTV / TVBOX / 接口目录 JSON，或添加订阅链接导入。`
- 导入弹窗：JSON 输入框 label 改 `源配置 JSON（LibreTV / TVBOX / 接口目录）`；为空的校验文案改 `请粘贴源配置 JSON`；弹窗标题与「订阅链接」页不变。
- 订阅条目摘要：`${host} · 点播 N 个` 后若该订阅有直播源则加 ` · 直播 M 个`（`directSources`/直播源按 `subscriptionUrl` 计数，`SourcesUiState` 需带 live 计数或直接带 liveSources）。
- 导入摘要文字由 `DirectImportSummary.summaryText()` 生成（前缀「订阅「name」：」保持）。

### 7.2 直播源页（`LiveSourcesScreen` / `LiveSourcesViewModel`）

- `liveProvenanceLabel` 增加 `DIRECT` → `直连`（追加在「手动」之后，保持现有组合顺序：服务端 · 订阅 · 手动 · 直连）。
- 行操作：`MANUAL in origins` → 现有「编辑」「删除」；否则 `DIRECT in origins` → 仅「删除」。删除确认文案：
  - 手动：保持现有 `将从本机移除「name」。若该源同时由服务端或订阅下发，仅移除手动添加部分。`
  - 直连：`将从本机移除直连导入的「name」。若该源同时由服务端或订阅下发，仅移除直连部分。`
- `LiveSourcesViewModel` 新增 `deleteDirect(id)`（调 `repository.deleteDirectSource(id)`）；页面将删除动作按来源分发到手动/直连。

## 8. 版本与文档

- `app/build.gradle.kts`：`versionCode = 20`、`versionName = "3.13.0"`。
- `README.md`：标题与开头新增 3.13.0 说明（TVBOX / 接口目录 / liveSources 导入）；「直连片源（3.12.0）」小节扩写为二期行为；验证状态数字按实际测试结果更新。
- `PRODUCT.md`：直连片源能力与约束中补 TVBOX / 接口目录 / 直播源导入、跳过原因与上限、登出保留直连直播源。
- `AGENTS.md`：直连片源协议行更新为三种格式 + liveSources 导入 + 上限/跳过统计；验证条目补充新覆盖点。
- 本规格与计划文档链接加入 README。

## 9. 测试与验收

### 9.1 单元测试（JVM）

- `DirectSourceListParserTest`：
  - TVBOX sites：type 0/1/2/3/4 与字符串 type、`csp_`/`.jar`/`.js`/`.py`、本地 `./` 路径、`searchable` 0 与 `"0"`、CMS 特征命中与被 `/at/xml` 排除、缺 api、非 http、去重、上限 100 截断、name 缺省 hostname、`isAdult` 不接受字符串、跳过原因统计与样本（最多 3、去重、保序）。
  - TVBOX lives：M3U 正常、`type` 非 0、txt 非 M3U、未知扩展保留、epg 合法/非法、去重、上限 50 截断。
  - 接口目录：正常解析、`enabled:false`、非法 baseUrl、非对象条目、去重、截断、混用 baseUrl/url 报错、空数组。
  - LibreTV-SourceList：`liveSources` 正常导入、仅 liveSources 成功、无效/重复/上限、旧 api_site 与注释/尾逗号/控制字符宽容保持。
  - 报错文案精确断言（§5.6 / §5.7 / 混用）。
  - `DirectImportSummary.summaryText()` 组合断言。
- `LiveSourceCodec`：`subscriptionUrl` 往返、旧 JSON 缺字段默认空、`DIRECT` origin 往返。
- `LiveSourceMergerTest`：direct 合并、origin 并集、启停/顺序保留、`subscriptionUrl` 归属、同 URL 合并不丢来源。
- `LiveRepositoryTest`：刷新保留 DIRECT 直播源（与 server/manual 并存）；`deleteDirectSource` 单来源删除与多来源剥离。
- `LibreTvRepositoryTest`：粘贴导入含 liveSources；订阅添加/刷新替换订阅名下直播源并保留启停/顺序；共享 origin 剥离；删除订阅清理直播源归属；登出保留 DIRECT 直播源；重连（resetSources）保留 DIRECT 直播源；摘要数值。
- `LocalDataTransfer` 测试：导出/导入/回滚包含带 subscriptionUrl/DIRECT 的直播源；旧导出兼容。
- `SourcesViewModelTest`：新摘要文案；`LiveSourcesViewModelTest`：`deleteDirect` 调用与状态。

### 9.2 UI 测试（androidTest，仅编译验证）

- `SourcesScreenTest`：卡片说明、空态、弹窗 label、空校验文案更新；摘要显示。
- `LiveSourcesScreenTest`：直连纸签、「删除」入口与确认文案。
- 按项目约定 UI 测试源码只要求 `./gradlew :app:compileDebugAndroidTestKotlin` 编译通过，不要求在模拟器或真机执行。

### 9.3 构建与验证命令

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
./gradlew testDebugUnitTest lint assembleDebug :app:compileDebugAndroidTestKotlin
```

UI 测试只做编译验证，不执行设备 UI 测试。

- 真机（Redmi Turbo 4 Pro）验收项：TVBOX / 接口目录导入、直播源导入后直播播放、登出/重连保留直接列入待验收清单（README 验证状态）。
