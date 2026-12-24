# LibreTV Mobile 番剧专区设计（第一版）

- 日期：2026-12-24
- 状态：已实现并完成“类型浏览”二次修订（2026-12-24）；真实设备直连 Bangumi、真实片源命中率与真机项待验收
- 修订说明：用户随后明确番剧专区需要“翻看各种类型的番剧”。类型筛选需 Bangumi `POST /v0/search/subjects`，上游 `/api/proxy` 仅支持 GET，因此番剧资料通道改为**客户端直连 `api.bgm.tv`**，并新增**分类浏览（默认）+ 当季放送**双模式。修订内容见 [`2026-12-24-anime-zone-browse-design.md`](2026-12-24-anime-zone-browse-design.md)；本文 §3.2、§4.1、§5.2、§6、§7.1、§8、§9、§10、§11 中关于“经 `/api/proxy` 读取”“只做当季放送”“测试数量/文件”的描述已被取代，找片源、详情、兼容迁移与文案限制继续有效。
- 适用范围：本设计为 3.0 系列之后的增量功能，不改变 1.0–3.6 已发布的连接、点播、播放器、直播、片单与迁移行为，仅涉及发现页来源收敛、底边栏入口与新增番剧专区。
- 关联文档：`PRODUCT.md`、`DESIGN.md`、`README.md`、`AGENTS.md`；既有接口基线见 `docs/superpowers/specs/2026-12-07-libretv-mobile-design.md` 与 2.0/2.1/3.0 设计。

## 1. 意图与背景

用户想在客户端里**专门开一个番剧专区**：用专业的番剧资料回答“这季有什么、今天更新谁、这部讲什么”，并把它直接接到“用自己的片源找资源、播放”的日常闭环里。目标不是引入资源站，也不是做社区或追番工具。

现状（2026-12-24 核对代码与设计）：

- 发现页的来源 tabs 为“豆瓣热门 / 豆瓣榜单 / 新番放送”；“新番放送”走自己服务端的 `/api/bangumi/calendar`，按星期展示 Bangumi 每日放送。
- 上游 LibreTV 的 `/api/bangumi/calendar` 在返回前把 Bangumi 条目裁剪成 `DoubanItem`（`id/title/cover/rating/isTv`）；客户端 `DiscoverJson.parseBangumi` 也只解析这四项。简介、原名、别名、放送日期、话数都拿不到。
- 发现卡片点击只做一件事：按中文标题原样搜片源。Bangumi/豆瓣给的是中文名，片源里常是日文原名、英文名或带季数/字幕组后缀的名字，知道名字也可能搜不到。
- 项目现有非目标（2.1 / 3.0）明确写了“不新增第三方推荐 API、不抓第三方 HTML”；发现数据目前只走用户自己的服务端。本功能会放开其中一项：允许读取 Bangumi 公开只读资料。

## 2. 目标、非目标与反目标

### 2.1 目标（P0）

1. **入口**：底边栏新增“番剧”一级 tab，顺序为 发现、番剧、搜索、[直播]、我的；发现页的“新番放送”迁入专区，发现页不再保留第二份；旧推荐偏好、旧导出导入里的 Bangumi 推荐源回退到默认源，不崩。
2. **当季放送**：按星期查看当季新番，默认定位“今天”，可切周一至周日或“全部”（按评分排序）；卡片展示封面、中文名、原名、评分、放送星期/开播日期；缺字段条目不丢弃（无中文名用原名、无封面占位、无评分不显示）。
3. **番剧详情**：展示中文名、原名、别名、评分（与排名）、放送开始、放送星期、话数、简介、标签；主操作“找片源”，次入口“去搜索页”；标注“资料来自 Bangumi”。
4. **找片源（核心增值）**：在专区内用中文名 → 原名 → 一个别名（最多 3 个名字，先中后补）搜索已启用的片源；合并去重并按现有搜索分组展示、标注命中的名字；部分失败源可重试；点结果进入现有详情与播放；无结果时给出已尝试的名字、换名再搜与去搜索页出口。
5. **数据来源与合规**：只接 Bangumi 公开只读资料（日历、条目详情），经用户自己的服务端 `/api/proxy` 获取；不登录 Bangumi、不接其账号/收藏接口、不抓 HTML、不接外部资源站；请求 Bangumi 的链路不携带 `ltv_session`。
6. **状态可恢复**：资料加载/刷新失败可重试；有上次结果先显示并说明可能不是最新；无片源引导配置；会话失效沿用 401 → 重新登录；任何状态不白屏、不假装有片源。
7. **文档与验证**：补齐 JVM 测试、UI 测试源码、README/PRODUCT/DESIGN/AGENTS/THIRD_PARTY_NOTICES 与真机待验收项。

### 2.2 非目标（本版不做）

- P1（留位置）：往季切换、番剧排行/分类、追番与“看到第几集”、加入片单、更新提醒（另议通知权限）、片源命中预取（“你的片源有 N 个来源”）、别名手动纠错、第二个资料源（AniList/MAL）、离线持久化番剧资料。
- 明确不做：外部资源站（蜜柑计划、动漫花园等）采集、磁力/BT/下载、弹幕/字幕、评论/社区、Bangumi 账号登录或 OAuth、个性化推荐算法、推送通知、修改上游服务端、应用商店发布。

### 2.3 反目标

- 不把番剧资料或推荐伪装成“已有片源”；找不到源就是找不到，不自动播放、不伪造命中。
- 不把站点 Cookie、密码或会话信息发给 Bangumi 或任何第三方；不新增 Android 权限。
- 不因“找片源”进入新页面而丢失现有播放、历史或片单状态。
- 不为“以后可能扩展”提前引入 Room/Hilt/多数据源合并框架。
- 不改动播放器、直播或现有搜索行为（共享的搜索分组行只做提取复用，行为不变）。

## 3. 方案比较与决策

### 3.1 入口：新增底边栏“番剧” tab（选定）

| 方案 | 取舍 |
| --- | --- |
| A. 底边栏新增“番剧”一级 tab | 符合“专门开一个专区”；开直播时 5 个 tab，需验收 320dp/大字体 |
| B. 发现页内放“番剧专区”入口进独立页 | 不挤底边栏，但不像一级专区，发现页继续混排 |

选定 A：发现页 tabs 收敛为“豆瓣热门 / 豆瓣榜单”，番剧 tabs 去掉；旧偏好中的 `BANGUMI` 解码为 `null`，按无偏好回退默认（`HOT_LIST`）；服务端 `defaultRecommendSource=bangumi` 同样回退默认。5 个 tab 时用 2 字标签（发现/番剧/搜索/直播/我的），沿用现有 `NavigationBar` 样式，不在本版引入新导航组件。

### 3.2 数据来源与通道：Bangumi 公开接口 + 优先走服务端 `/api/proxy`（选定）

候选：

| 方案 | 结论 |
| --- | --- |
| A. Bangumi 公开只读接口（`api.bgm.tv`），经自己服务端 `/api/proxy` | **选定**。中文名/原名、当季放送、简介、别名、评分、放送日期齐全；已实测可用；不改上游 |
| B. 只用现有 `/api/bangumi/calendar` | 拒绝。上游裁剪为标题/封面/评分，做不出详情与别名找源 |
| C. AniList / MyAnimeList 多源 | 本版拒绝。英文优先、中文名与简介弱；多源合并与限流复杂，留作 P1 备用 |
| D. 服务端新增专用番剧接口 | 拒绝。需要改上游或另维护服务；与“不要求修改上游服务端”冲突 |

**已核实的事实（2026-12-24；含实现前复核）**：

- `GET https://api.bgm.tv/calendar` 公开可访问（无需登录），返回数组：`{weekday:{id,cn,en}, items:[{id,name,name_cn,summary,air_date,air_weekday,rating:{score},images:{large,common,...}}]}`；当天共 114 条；个别条目缺 `name_cn`、封面或评分；图片地址可能为 `http://lain.bgm.tv/...`。
- `GET https://api.bgm.tv/v0/subjects/{id}` 公开可访问；返回 `date/name/name_cn/summary/images/rating{score,rank,total}/infobox/tags/eps/total_episodes` 等；`infobox` 含“中文名”“别名”（数组，元素形如 `{v:"..."}`）、“话数”“放送开始”“放送星期”“放送结束”等。
- `GET https://api.bgm.tv/v0/subjects?type=2&year=&month=&sort=date|rank` 公开可访问（供 P1 往季使用，本版不调用）。
- Bangumi 要求非浏览器 API 使用者使用带应用名与版本的 User-Agent；公开接口无需 Bearer。限流数值未在文档中查到，因此客户端做缓存与低频请求。
- 上游 LibreTV 在基线提交 `f1e98e9d0977bd135ac125c7cabe86ebdca89935` 的 `src/lib/proxy-handlers.ts`：`handleProxyRequest` 需已登录会话（401 走现有重新登录），对非图片目标同样校验 SSRF；除 m3u8 外“图片 / JSON / 分片 / key”流式透传；默认 User-Agent 为桌面 Chrome UA（可用 `USER_AGENT` 环境变量覆盖）；超时默认 8 秒；非图片响应带 `Cache-Control: public, max-age=3600`。因此 `/api/proxy?url=<encoded Bangumi URL>` 可在不改服务端的前提下取回 JSON。
- 复核补充：上游把 `*.bgm.tv` 视为匿名图片主机（`isAnonymousImageHost`），所以 `api.bgm.tv` 经 `/api/proxy` 在基线服务端上通常无需登录会话也能取回；客户端仍只把 Cookie 发给自己的服务端。代理自身失败或超时返回 **HTTP 502 纯文本**（超时按“每次尝试 8 秒、默认重试 1 次”计），在客户端是 `HttpFailure` 而非 `NetworkFailure`；上游透传 Bangumi 的 404 状态，可映射为“番剧资料不存在或已下架”。
- 当前季 29 个条目抽查：`air_weekday` 全部有效且与日历分组一致；infobox“放送星期”多数是 `星期四` 这类单值，少数是 `星期三→星期日（64话起）`、`星期四、星期日` 这类多日原文；`date` 为 ISO，infobox“放送开始”为 `2026年10月5日`。封面 `https://lain.bgm.tv/...` 可直接加载，`http://` 会 301 到 https。

**通道决策**：客户端只请求自己服务端的 `/api/proxy?url=...`；用户会话 Cookie 只发给自己的服务端，由服务端去请求 Bangumi。若真机实测代理取 Bangumi 不稳定（8 秒超时、UA 被拒、网关限制），再评估退到客户端直连（需自带带应用名/版本的 UA 并同步修改本设计的边界声明）。本版不实现双通道自动降级，避免把“只连自己的服务端”悄悄放宽。

**边界变更**：3.0 的非目标“直接抓取第三方 HTML 或新增第三方推荐 API”调整为“只接入 Bangumi 公开只读番剧资料（经自己服务端代理）；不接资源站、不抓第三方 HTML、不登录第三方账号”。

### 3.3 找片源：专区内多名字自动搜索并合并（选定）

| 方案 | 结论 |
| --- | --- |
| A. 专区详情里“找片源”自动按名字变体搜索并合并 | **选定**。直接解决译名对不上的问题；代价是多次搜索与等待，用“先中后补”和缓存控制 |
| B. 点一下跳回搜索 tab 按中文名搜 | 拒绝。省事但不解决既有痛点，专区价值不足 |

规则：搜索词最多 3 个，顺序为 主标题（中文名，缺则原名）→ 原名（与主标题不同）→ 一个别名（优先含中文的别名）。初始执行从第 1 个词开始；某词搜索成功且无结果、且没有“全部片源失败”时，自动继续下一个词；一旦有结果、出现源级失败、或发生请求级错误就停止。默认不一次性并发 3 个搜索，避免加重服务端与片源压力。结果页始终提供“用其他名字再搜”的手动入口。

## 4. 用户流程

### 4.1 看当季放送

1. 底边栏点“番剧” → 首屏显示当季放送，默认选中“今天”；标题显示季度（如 `2026 秋 · 当季放送`）。
2. 顶部标签：`今天`、`周一`…`周日`、`全部`；切换后列表即时更新；`全部` 按评分从高到低（无评分排后）。
3. 卡片点击进入“番剧详情”；返回回到原来的标签与滚动位置（列表状态由 Compose 保留；重新进入默认今天）。
    说明：仅“全新进入”（进程重启、退出登录后重新进入或新建 ViewModel）默认今天；切到其他底边栏 tab 再切回会恢复上次的星期选择与滚动位置（沿用底部导航的 `saveState/restoreState` 行为）。

### 4.2 番剧详情

1. 顶部：返回、标题“番剧详情”。
2. 摘要区：封面（112×168）、中文名、原名（与中文名不同才显示）、评分/排名、放送开始、放送星期、话数。
3. 操作行：主按钮“找片源”；次按钮“去搜索页”（带着主标题跳现有搜索 tab）。
4. 详情加载中：摘要区仍可见，下方显示“正在获取番剧资料…”；失败：显示错误与“重试”，操作行仍可用（只用已拿到的标题搜索）。
5. 就绪后显示简介（长文可展开/收起）、别名、标签与“资料来自 Bangumi 番组计划”。无简介/别名/标签时对应分区不渲染或给“暂无简介”。

### 4.3 找片源

1. 从详情点“找片源”进入独立页面（标题“找片源”，副标题为番剧名；右上角“去搜索页”；返回回详情）。
2. 进入后先取条目详情以拿到别名（通常命中详情页的缓存，瞬间返回；失败则退回用摘要里的中文名/原名），再按 §3.3 的顺序搜索。
    详情里“放送星期”可能是多日或带说明的原文（如 `星期三→星期日（64话起）`、`星期四、星期日`）：此时不猜单一星期，保留原文 `weekdayText` 并在详情显示；日历条目的 `air_weekday` 作为摘要与兜底。
3. 搜索中：显示“正在用「中文名」搜你的片源…”与已尝试的名字；若当前词无结果会自动提示正在补搜下一个名字。
4. 结果：
   - 顶部摘要：“找到 N 部影片 · M 个来源”；“已尝试：中文名、原名”；若还有未尝试变体，显示“换名字再搜”入口。
   - 列表复用现有搜索分组行（76×108 封面、片名、年份/类型、来源数、备注），并在组上标注“命中：中文名/原名/别名”。
   - 部分来源失败：显示失败源数量、逐源原因（名称 + 原因）与“重试失败源”。
   - 点结果 → 现有资源详情 → 选源/选集/播放。
5. 无结果（干净 0 结果，尝试完变体）：空态“暂时没搜到可播放的源”，说明“已尝试：…；新番可能还没更新，可以稍后再试”，提供可点的变体按钮（换名字再搜）、“去搜索页”“重试”。
    若 0 结果是**源级失败**导致（`failures` 非空、自动补搜已停止）：空态文案改为“有片源请求失败，可能并不是真的没有资源。可以先重试失败源，或换名字再搜。”，主行动是“重试失败源”，并在下方列出失败源与原因；不把它说成“新番还没更新”。
6. 错误（网络/HTTP/解析/401）：错误态显示原因并保留“重试”“换名字再搜”“去搜索页”；401 仍由全局会话失效处理。无可用片源：空态“没有可用片源”+“去配置片源”。
    无可用片源时同时提供“重试”（重新检查 `hasEnabledSources()`，配置完片源返回后不必退出页面即可恢复）。
7. 所有搜索与重试结果都只在当前页面展示，不写入最近搜索（避免自动补搜污染“最近搜索”）；手动“去搜索页”后的搜索才按现有逻辑记录。

## 5. 信息架构与视觉

遵循 `DESIGN.md` 的“纸上影单”体系与现有组件（`PaperScaffold`、`PaperSectionHeader`、`PaperTabs`、`PaperButton`、`PaperOutlinedButton`、`PaperEmptyState`、`PaperErrorState`、`PaperLoadingState`、`CoverImage`）。

### 5.1 底边栏

- 顺序与标签：发现、番剧、搜索、[直播]、我的；直播仍默认隐藏，由“我的 → 底边栏 → 显示直播入口”控制。文案改为“开启后底边栏额外出现“直播”；关闭后保留发现、番剧、搜索和我的”。
- “番剧”使用 `Icons.Filled.Tv` / `Icons.Outlined.Tv`（选中实心、未选中描边），与其他项一致。
- 顶部一级 tab 返回行为保持现状：非“发现”的顶级 tab 按返回回“发现”，在“发现”按返回退出应用。

### 5.2 番剧页

```text
番剧                                          刷新
2026 秋 · 当季放送
──────────────────────────────────────────────
今天  周一  周二  周三  周四  周五  周六  周日  全部
──────────────────────────────────────────────
今天更新 · 周四                            12 部
[封面·评分] 中文名
            原名
            周一 · 2026-10-05
...
番剧资料来自 Bangumi 番组计划，仅供检索参考。
```

- 两列 `LazyVerticalGrid`，横向 16dp 边距、列距 12dp、行距 16dp；标签行与分区标题跨整行。
- 卡片（`AnimeCard`）：2:3 封面（10dp 圆角、`CoverImage` 兜底）；右上评分角标（有评分时，深色半透明底、白字，沿用 `DiscoverCard` 的做法）；下方中文名（titleMedium 衬线、最多 2 行）、原名（bodySmall 纸灰、与中文名不同才显示、1 行）、元信息（bodySmall 纸灰：`周一 · 2026-10-05`，缺日期则只显示星期）。
- 分区标题：`今天更新 · 周四` / `周四放送` / `本季全部 · 按评分`，右侧显示条目数。
- 空状态：加载中“正在加载当季放送…”；首载失败错误 + 重试；空列表“没有可显示的番剧” + “刷新”；刷新失败但已有数据：保留列表，在标签下方显示错误条（“刷新失败：… 当前显示上次结果”）+“重试”。
- 页尾标注数据来源与“仅供检索参考，不代表片源可用”。

### 5.3 番剧详情页

- 顶栏：返回 + “番剧详情”。
- 摘要区、操作行（`PaperButton` 找片源 / `PaperOutlinedButton` 去搜索页）、简介（`PaperSectionHeader` + 正文；超过约 6 行提供展开/收起）、别名、标签、来源标注。
- 失败/加载期间摘要区保持可见；错误用 `PaperErrorState` + 重试。

### 5.4 找片源页

- 顶栏：返回 + “找片源” + 右上“去搜索页”；副标题显示番剧名与“将从中文名、原名、别名依次搜索已启用的片源”。
- 结果列表复用提取出的 `SearchGroupRow`（含“N 个来源”、命中标注）；失败区复用提取出的 `FailureRow` 与现有文案规则（“有 N 个片源暂时不可用”“重试失败源”）。
- 变体入口用 `PaperTabFlow` 或横向排列的 `PaperOutlinedButton`，文案如“用原名再搜”“用别名「…」再搜”。

## 6. 数据与接口设计

### 6.1 模型（`data/api/AnimeModels.kt`）

```kotlin
data class AnimeSummary(
    val id: String,
    val nameCn: String = "",
    val name: String = "",
    val cover: String = "",
    val summary: String = "",
    val airDate: String = "",
    val weekday: Int? = null,   // 1=周一 … 7=周日
    val score: String? = null,  // 一位小数；无评分为 null
) {
    val displayTitle: String get() = nameCn.trim().ifBlank { name.trim() }
    val showOriginalTitle: Boolean get() = name.trim().isNotBlank() && name.trim() != displayTitle
}

data class AnimeCalendarDay(val weekday: Int, val items: List<AnimeSummary>)

data class AnimeDetail(
    val id: String,
    val nameCn: String = "",
    val name: String = "",
    val cover: String = "",
    val summary: String = "",
    val airDate: String = "",
    val weekday: Int? = null,
    val weekdayText: String = "", // infobox“放送星期”原文；多日/带说明时 weekday 为 null
    val score: String? = null,
    val rank: Int? = null,
    val episodes: String = "",       // 如 "12"、"*"
    val aliases: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
)

data class AnimeSearchVariant(val role: String, val query: String) // role: 中文名 / 原名 / 别名
```

### 6.2 接口与解析

- `LibreTvApiClient` 新增：
  - `suspend fun animeCalendar(): ApiResult<List<AnimeCalendarDay>>`
  - `suspend fun animeSubject(id: String): ApiResult<AnimeDetail>`
- `LibreTvApi` 实现：通过 `ApiUrl.proxyTarget(baseUrl, target)`（`GET {base}/api/proxy?url=...`）请求：
  - `https://api.bgm.tv/calendar`
  - `https://api.bgm.tv/v0/subjects/{id}`（仅接受纯数字 id；非法 id 直接返回 `ParseFailure("番剧编号无效")`）
- 解析器 `BangumiJson`（`data/api/BangumiJson.kt`）：
  - `parseCalendar(body)`：根为数组；逐日读取 `weekday.id`（1..7，非法丢弃）；逐条读取 `id`（缺失或非数字丢弃）、`name/name_cn/summary/air_date/air_weekday/rating.score/images.*`；标题取 `name_cn` 优先、回退 `name`，均为空则丢弃；条目 `weekday` 取 `air_weekday`（1..7）否则当日星期；评分取 `rating.score > 0` 并格式化为一位小数（`Locale.US`）；封面取 `large > common > medium > grid > small`，并把 `http://lain.bgm.tv` 归一为 `https://`；缺封面保留（UI 占位）。
  - `parseSubject(id, body)`：必需 `id` 与标题（`name_cn`/ `name` 任一非空）；`airDate` 取顶层 `date`，否则 infobox“放送开始”原文；`weekday` 仅在 infobox“放送星期”是单一值（“星期一”…“星期日/天”/“周一”…）时解析为 1..7，多日/带说明原文解析为 `null`，并保留原文 `weekdayText` 供详情展示（不猜单一星期、不丢原文）；`episodes` 取 infobox“话数”（字符串或数组首项），否则 `total_episodes > 0` 时转字符串；`aliases` 取 infobox“别名”（数组元素取 `v` 或字符串；单值字符串也接受），去空、去重、去掉与中文名/原名相同者、过滤 URL/超长（> 40 字）项；`tags` 取顶层 `tags` 前 6 个非空 `name`；`rank` 仅 `> 0` 时保留；`score` 规则同日历。
  - 解析失败抛 `LibreTvParseException`（由 `executeJson` 映射 `ParseFailure`）。
- 旧接口 `bangumiCalendar()/BangumiCalendarDay/DiscoverJson.parseBangumi/RecommendSource.BANGUMI/bangumiWeekday` 删除；`/api/bangumi/calendar` 不再由客户端调用。`LibreTvJson.parseStatus` 的 `defaultRecommendSource` 中 `"bangumi"` 映射为 `null`（回退默认），`RecommendPreferenceCodec.decode` 对 `"BANGUMI"` 返回 `null`（旧偏好/旧导出自动回退默认）。

### 6.3 仓储与缓存

```kotlin
interface AnimeRepository {
    suspend fun calendar(force: Boolean = false): ApiResult<List<AnimeCalendarDay>>
    suspend fun subject(id: String, force: Boolean = false): ApiResult<AnimeDetail>
}
```

- `LibreTvRepository` 实现 `AnimeRepository`；`AppContainer.animeRepository get() = repository`。
- 内存缓存：日历成功结果缓存 30 分钟；条目详情按 id 缓存 10 分钟；`force=true` 跳过缓存。刷新失败保留 UI 上次结果（由 ViewModel 负责），冷启动失败不返回旧缓存。缓存不落盘（P1 可加）。
- 所有请求复用 `apiForSavedServer()` 与现有错误映射（401 清理会话并触发重新登录；429/503/超时等沿用现有文案）。条目 404 由详情 ViewModel 映射为“番剧资料不存在或已下架”。
- 找片源复用现有 `SearchRepository`（`search(keyword, sources?)`、`hasEnabledSources()`、`enabledSources()`），不新增搜索服务端接口。
- **失败源身份补齐（共享搜索路径）**：上游 `/api/search` 的失败项只有 `sourceKey`（无 `sourceName`），而订阅源/手动源原本没有 `key`，导致失败显示为 `未知来源` 且无法重试。实现为：搜索请求对 `key` 为空的来源补一个稳定的本地 key（`id`，否则 `UrlNormalizer.sourceId(url)`）；有原始 `key` 的来源不变。解析后把失败项按请求 key 映射回来源：`sourceName` 用来源显示名、`sourceKey` 还原为来源原始 `key`（空则保持空）。这样现有搜索页与找片源页都能显示真实来源名、按名称匹配并只重试失败源；`detail` 请求的 `source` JSON 不变。

### 6.4 标题变体（`data/api/AnimeSearchVariants.kt`）

```kotlin
object AnimeSearchVariants {
    const val MAX_VARIANTS = 3
    fun fromSummary(summary: AnimeSummary): List<AnimeSearchVariant>
    fun fromDetail(detail: AnimeDetail): List<AnimeSearchVariant>
}
```

规则：主标题 = `name_cn`（缺则 `name`），角色标“中文名”（缺中文名时标“原名”）；原名 = `name`（与主标题不同时加入，标“原名”）；别名 = 从 `aliases` 中按“含中文字符优先、保持原顺序”选第一个未重复的别名（标“别名”）。查询词去首尾空白，按忽略大小写去重；总数为 1–3。属于纯函数，单测覆盖。

## 7. 状态与交互状态机

### 7.1 番剧页（`AnimeZoneViewModel`）

```kotlin
sealed interface AnimeCalendarSelection {
    data object Today : AnimeCalendarSelection
    data class Weekday(val weekday: Int) : AnimeCalendarSelection
    data object All : AnimeCalendarSelection
}

data class AnimeZoneUiState(
    val days: List<AnimeCalendarDay> = emptyList(),
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val error: String? = null,            // 首载错误或刷新失败提示
    val stale: Boolean = false,           // 已有数据但最近一次刷新失败
    val selection: AnimeCalendarSelection = AnimeCalendarSelection.Today,
    val todayWeekday: Int = 1,
    val seasonLabel: String = "",
    val visibleItems: List<AnimeSummary> = emptyList(),
    val sectionTitle: String = "",
)
```

- 初始化：计算今天星期与季度（`AnimeFormat`，可注入时钟）；`calendar()` 加载；默认 Today。
- `select(selection)`：仅当选中变化时更新；按 `AnimeFormat`/过滤规则重算 `visibleItems` 与 `sectionTitle`（Today → 今日星期；Weekday → 该星期；All → 全部按评分降序、无评分排后、同分保持接口顺序）。
- `refresh()`：强制请求；成功替换数据并清错误；失败且已有数据 → 保留数据、`stale=true`、`error=原因`；失败且无数据 → `loading=false`、`error=原因`。
- 空/缺字段：不丢条目；`AirDate`/评分缺省由 UI 隐藏对应片段；无封面由 `CoverImage` 占位。

### 7.2 番剧详情（`AnimeDetailViewModel`）

```kotlin
data class AnimeDetailUiState(
    val summary: AnimeSummary,
    val detail: AnimeDetail? = null,
    val loading: Boolean = true,
    val error: String? = null,
)
```

- 初始化加载 `subject(id)`（走缓存）；成功填 `detail`；404 → “番剧资料不存在或已下架”；其他错误展示原因；`retry()` 强制重新加载。
- 摘要区始终用 `summary` 渲染；详情到达后用 `detail` 补全别名/简介/话数等。找片源按钮始终可用。

### 7.3 找片源（`AnimeFindViewModel`）

```kotlin
enum class AnimeFindStatus { Loading, Success, Empty, Error, NoSources }

data class AnimeFindGroup(
    val group: SearchGroup,
    val matched: AnimeSearchVariant,
)

data class AnimeFindUiState(
    val anime: AnimeSummary,
    val variants: List<AnimeSearchVariant> = emptyList(),
    val status: AnimeFindStatus = AnimeFindStatus.Loading,
    val currentQuery: String? = null,          // 正在搜索的词
    val tried: List<AnimeSearchVariant> = emptyList(),
    val pending: List<AnimeSearchVariant> = emptyList(),
    val groups: List<AnimeFindGroup> = emptyList(),
    val failures: List<SearchFailure> = emptyList(),
    val error: String? = null,
    val retrying: Boolean = false,
    val retryError: String? = null,
)
```

构造：`AnimeFindViewModel(initial: AnimeSummary, animeRepository: AnimeRepository, searchRepository: SearchRepository)`。

流程：

1. 初始化：`hasEnabledSources()` 为假 → `NoSources`；否则加载条目详情（失败不阻塞，退回摘要变体）得到 `variants`，再执行 `runFrom(0)`。
2. `runFrom(startIndex)`（取消在途任务，用 generation 防旧结果覆盖）：对 `variants[start..]` 顺序执行：
   - 置 `Loading`、`currentQuery=当前词`、`tried += 当前词`、`pending=后续词`；
   - 调 `searchRepository.search(query)`：
     - `Success`：把本条结果的条目按“命中词”记录并合并去重（key = `sourceKey|vodId`，key 为空时用 `sourceName|vodId`），失败按源去重合并到 `failures`；
       - 有结果 → 计算分组（`SearchGrouping.group`）与命中词（按组首选条目的命中词）→ `Success`，停止；
       - 无结果但有源级失败 → `Empty`（保留 failures），停止（源挂了换名字也没用，交给重试失败源）；
       - 无结果且无失败 → 继续下一个词；
     - 失败（Http/Network/Parse）：`Error(message)`，保留已尝试列表与失败信息，停止。
   - 全部词跑完仍干净无结果 → `Empty`。
3. `searchWith(variant)`（换名字再搜）：从该变体在有序 `variants` 中的位置开始重新 `runFrom(index)`，清空旧结果。
4. `retry()`：从 0 重新开始（清空旧结果与失败）。
5. `retryFailedSources()`：按失败源匹配当前启用片源并仅对这些源重搜（对每个已尝试变体调 `search(query, targets)`）；合并新条目、移除已重试源的旧失败、追加新失败；期间 `retrying=true`，无目标或失败时写 `retryError`；结果重新分组并更新 `Success/Empty`（与现有搜索页重试逻辑一致）。
    说明：`Empty` + `failures` 是“源级失败导致的 0 结果”，与“干净 0 结果”共用 `Empty` 状态但由 UI 按 `failures` 是否为空区分文案与主行动；自动补搜不会在源级失败后继续尝试剩余变体（避免在源故障时扩大请求）。
6. 变体与详情：若进入时详情获取失败但后续搜索正常，仍可用摘要变体；不因此报错。

## 8. 文件结构（新增与修改）

**新增**

- `app/src/main/java/com/cyj4215/libretvmobile/data/api/AnimeModels.kt`
- `app/src/main/java/com/cyj4215/libretvmobile/data/api/BangumiJson.kt`
- `app/src/main/java/com/cyj4215/libretvmobile/data/api/AnimeSearchVariants.kt`
- `app/src/main/java/com/cyj4215/libretvmobile/data/repository/AnimeRepository.kt`
- `app/src/main/java/com/cyj4215/libretvmobile/ui/components/SearchGroupRow.kt`（从 `SearchScreen` 提取，供搜索页与找片源页复用）
- `app/src/main/java/com/cyj4215/libretvmobile/ui/navigation/AnimeSummaryRouteCodec.kt`
- `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/anime/AnimeFormat.kt`
- `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/anime/AnimeZoneViewModel.kt`
- `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/anime/AnimeZoneScreen.kt`
- `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/anime/AnimeDetailViewModel.kt`
- `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/anime/AnimeDetailScreen.kt`
- `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/anime/AnimeFindViewModel.kt`
- `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/anime/AnimeFindScreen.kt`
- `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/anime/AnimeComponents.kt`（`AnimeCard` 等）

**修改**

- `LibreTvApiClient.kt`、`LibreTvApi.kt`（新接口、旧 Bangumi 日历接口替换、代理目标 URL）。
- `LibreTvRepository.kt` / `AppContainer.kt`（实现并暴露 `AnimeRepository`；移除发现 BANGUMI 分支）。
- `DiscoverModels.kt`、`DiscoverCatalog.kt`、`DiscoverJson.kt`、`LibreTvJson.kt`、`RecommendPreferenceCodec.kt`（移除 BANGUMI 发现源与相关解析/映射）。
- `HomeViewModel.kt`、`HomeScreen.kt`（发现页 tabs 与筛选移除 BANGUMI）。
- `MainAppShell.kt`（新增 `AppDestination.ANIME`、标签、图标）。
- `AppNavHost.kt`（新增 `ANIME`、`ANIME_DETAIL`、`ANIME_FIND` 路由与回调）。
- `ProfileScreen.kt`（底边栏说明文案）。
- `SearchScreen.kt`（改用提取后的 `SearchGroupRow/FailureRow`，行为不变）。
- 测试、README、PRODUCT、DESIGN、AGENTS、THIRD_PARTY_NOTICES。

## 9. 测试策略

**JVM 单测（新增/更新）**

- `BangumiJsonTest`：日历/条目解析（真实字段形状、缺字段、http 图片归一、别名数组与字符串、放送星期映射、评分格式、非法周几/空标题丢弃、坏 JSON 抛错、非法 id）。
- `AnimeSearchVariantsTest`：中/原名/别名组合、去重、上限 3、中文别名优先、噪声过滤、缺中文名。
- `AnimeFormatTest`：星期标签、季度（1/4/7/10 月边界）、今天星期、元信息拼装。
- `AnimeSummaryRouteCodecTest`：编码/解码回环、坏输入返回 null。
- `LibreTvApiTest`：`animeCalendar()` / `animeSubject()` 通过 `/api/proxy?url=...` 发请求（校验 `url` 参数为编码后的 Bangumi 地址、带 Cookie、解析返回）；替换原 `bangumiCalendar_readsDays`。
- `LibreTvRepositoryTest`：`AnimeRepository` 结果透传、缓存命中/强制刷新、401 触发会话失效；移除旧 BANGUMI 发现测试并补“旧偏好/服务端 bangumi 回退默认”。
- `AnimeZoneViewModelTest`：默认今天、切星期/全部排序、刷新失败保留旧数据并标 stale、首载失败、空列表、季度文案。
- `AnimeDetailViewModelTest`：成功、404 文案、失败重试、详情失败时摘要仍在。
- `AnimeFindViewModelTest`：中文名命中；中文名 0 结果自动补原名并合并；补到别名；全部 0 结果空态；请求失败错误与重试；源级失败停止并保留失败；重试失败源只搜失败源并合并；手动换名字；无片源；详情获取失败仍用摘要变体；自定义搜索词顺序。
- 更新现有受影响的测试：`HomeViewModelTest`、`DiscoverJsonTest`、`DiscoverCatalogTest`、`LocalDataTransferCodecTest`、`DefaultLocalDataTransferTest`、`LibreTvRepositoryTest`、`LiveRepositoryTest` 等（删除 BANGUMI 断言/假实现，补迁移断言）。
- 另覆盖：无 `key` 来源的搜索请求补 key 与失败名映射（`LibreTvApiTest`）；多日/带说明的 `weekdayText`；旧导出（`recommendPreference = null`）导入不清空本机当前推荐偏好；`AnimeDetailScreen` 多日星期原文展示；`AnimeFindScreen` 干净空态与源级失败空态的区别。

**UI 测试源码（androidTest，编译但不要求本机执行）**

- `MainAppShellTest`：默认隐藏直播时显示 发现/番剧/搜索/我的，点番剧回调 `ANIME`；开启直播时 5 项与“直播”可点。
- 新增 `AnimeZoneScreenTest`：默认“今天”选中、切星期/全部、空态、错误重试、点卡片回调、来源标注可见。
- 新增 `AnimeDetailScreenTest`：摘要/简介/别名/“找片源”/“去搜索页”回调、加载与错误态。
- 新增 `AnimeFindScreenTest`：搜索中、结果与命中标注、失败区、空态变体按钮与“去搜索页”、错误重试。
- 更新 `AppNavHostTest` / 发现相关测试中依赖旧 tabs 或入口的断言（如有）。

**验证命令与限制**

- `./gradlew testDebugUnitTest lint assembleDebug`（JDK 17）；另外运行 `./gradlew compileDebugAndroidTestKotlin` 确保 UI 测试源码可编译。
- 当前环境无 Android 设备/模拟器：UI 测试与真机交互（底边栏 5 项、320dp、代理取数、卡片/详情/找片源流程、返回栈）列为真机待验收。
- 真实服务端不在仓库内：`/api/proxy` 取 Bangumi 的真实连通性、8 秒超时与缓存行为需在真机/真实服务端验证；本机只以 MockWebServer 验证请求形状与解析。

## 10. 风险与限制

- **代理取数不确定**：上游代理 8 秒超时（默认重试 1 次）、1 小时公共缓存、UA 受 `USER_AGENT` 影响；首次冷缓存取 86KB 日历可能偏慢。超时/代理错误以 `HttpFailure(502)` 返回并显示可重试错误（不是 `NetworkFailure`）；若实测不可用，按 §3.2 再评估客户端直连。
- **译名命中率**：中文名搜不到的根因无法靠资料完全消除；用原名/别名补搜，但别名可能含噪声（如“第二季”“WEB”等），本版只做基础过滤。验收以抽样实测为准。
- **数据不完整**：Bangumi 日历存在缺中文名、缺封面、缺评分的条目；保留条目并占位，不把缺失当错误。
- **封面**：日历图片为 `http` 且可能无 Referer 要求；已归一为 https 并走现有直连/代理候选，实际可加载性待真机验证。
- **5 个 tab 窄屏**：开直播时 320dp 下需真机验收。
- **缓存不落盘**：冷启动离线时只能显示错误与重试；同一次进程内刷新失败可继续看上次结果。P1 再做持久化。
- **发现页变化**：去掉“新番放送”后，旧偏好/旧导出中的 BANGUMI 回退默认热榜；服务端 `defaultRecommendSource=bangumi` 同样回退。需要在导入测试与 README 中说明。
  精确语义：本机旧偏好或服务端默认源中的 `bangumi` 解码为 `null`，`currentPreference()` 再按现有规则取服务端默认源（若配置了 `douban` 等则为该源），否则回退 `HOT_LIST`；旧导出文件里的 `BANGUMI` 解码为 `recommendPreference = null`，导入时不覆盖本机当前发现偏好（等同于“文件未携带可用推荐偏好”）。
- **不污染最近搜索**：找片源自动搜索不写最近搜索；只有“去搜索页”后的手动搜索沿用现有记录逻辑。

## 11. 验收标准

1. 底边栏默认显示 发现/番剧/搜索/我的；开启直播后 5 项可点击且不溢出（320dp 待真机）。
2. 进入番剧默认看到今天更新的当季放送；可切周一至周日与“全部”；“全部”按评分降序且无评分排后；缺字段条目不丢。
3. 任一详情显示摘要、评分/放送信息、简介、别名/标签（有则显示）与“资料来自 Bangumi”标注；详情加载失败仍可点“找片源”并重试。
4. 抽 5 部当季热门番点“找片源”：≥4 部能在已启用片源中命中至少 1 个可播放来源；从进入专区到开始播放 ≤ 5 次点击；结果标注命中词，部分失败可只重试失败源。
5. 全部变体干净无结果时显示“暂时没搜到可播放的源”、已尝试名字、换名/搜索页/重试入口；请求失败有原因与重试；无片源引导配置；401 走重新登录。
6. 资料加载失败/刷新失败可重试；刷新失败保留上次结果并提示；不白屏。
7. 请求 Bangumi 经 `/api/proxy`，不携带 `ltv_session` 到 Bangumi，不新增权限；不出现第三方资源链接。
8. 旧 BANGUMI 偏好/旧导出导入不崩并回退默认；发现页不再出现“新番放送”；现有搜索、详情、播放、片单、直播、迁移测试保持通过。
9. 构建与检查通过：`testDebugUnitTest`、`lint`、`assembleDebug`（以及 androidTest 源码编译）。

## 12. 构建者保留项

- 卡片/分区/空态/错误态的具体间距与措辞微调（保持中文标点与“纸”风格）。
- 加载中的小动画、标签切换的滚动复位细节。
- 简介展开阈值与“展开/收起”文案。
- 找片源页在搜索中是否展示已返回的部分结果（本设计默认为顺序等待，可保留未来渐进展示空间）。
- 别名噪声过滤的具体阈值（长度、关键词）可在不改变“最多 3 个词、中文优先”的前提下调整。
- 测试文件内部组织与 fixture 命名。
