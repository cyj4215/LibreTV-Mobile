# LibreTV Mobile 番剧专区 · 类型浏览修订

- 日期：2026-12-24
- 状态：已实现；真实设备直连 Bangumi、分页与热门排序的体验待真机验收
- 关系：本文是 [番剧专区设计（第一版）](2026-12-24-anime-zone-design.md) 的增量修订。本文生效后，原设计 §3.2、§4.1、§5.2、§6、§7.1、§8、§9、§10、§11 中关于“经服务端 /api/proxy 读取”“只做当季放送”“测试数量/文件”的描述以本文为准；找片源、番剧详情、迁移兼容与文案限制继续沿用原设计。

## 1. 需求澄清

用户明确：番剧专区不只是“看当季新番”，而是让用户**翻看各种类型的番剧** → 点开看**简介** → 用**快速搜索按钮**查有没有播放资源。

对照第一版实现，缺口只有一个但很关键：第一版只有“当季放送（今天 / 周一…周日 / 全部）”，没有跨季度、按题材（热血、恋爱、治愈、科幻、运动、音乐、历史…）浏览的入口。其余（详情简介、快速找片源）已具备。

## 2. 产品决策

1. **番剧专区改为双模式**：进入“番剧”默认是**分类**，顶部模式标签为 **分类 / 当季放送**；两个模式各自持有 ViewModel，切换回来保留已加载列表（滚动位置不保证）。
2. **分类浏览**：类型标签为 `全部 + 23 个题材`，按 Bangumi **热门（收藏人数）** 排序、每页 20 部；两列卡片显示封面、中文名、原名、评分、**类型（最多 2 个）· 开播日期**；滚动到底自动加载下一页，并保留“加载更多”按钮/加载中/失败重试/到底提示；点击卡片进入现有番剧详情。
3. **详情**：沿用现有详情页（中文名、原名、别名、评分与排名、开播日期、放送星期原文、话数、简介、标签）；在“找片源 / 去搜索页”下方补一行说明：**“找片源会用中文名、原名或别名搜索你已启用的片源，看看有没有可播放资源。”** 明确“快速搜索”按钮的作用；`找片源` 仍是主按钮并自动执行多名字搜索。
4. **当季放送**：保留第一版全部行为（今天/周X/全部、评分排序、刷新失败保留上次结果、缺字段兜底、来源标注），只是成为第二模式。
5. **发现页**：继续保持无“新番放送”，不因本次修订回退。

## 3. 数据通道修订（重要）

### 3.1 为什么必须改

原设计把 Bangumi 资料放在用户服务端的 `GET /api/proxy?url=...` 后面，初衷是“内容与元数据都只走自己的服务端、不直连第三方”。实测 Bangumi API 后：

- 类型筛选只有 `POST https://api.bgm.tv/v0/search/subjects` 支持（`filter.tag`，可叠加 type/tag，支持 sort=heat）；`GET /v0/subjects` 上的 `tag` 参数会被忽略（所有 tag 都返回同一份全量列表，只有 `cat` 生效）。
- 上游 `/api/proxy` 只有 GET（`src/app/api/proxy/route.ts`），无法转发 POST；要求改上游服务端不符合项目原则。
- 因此触发原设计 §3.2 写明的退路：**代理无法满足时改为客户端直连**。

### 3.2 选定通道

- **番剧资料（日历、条目、类型浏览）由客户端直连 `https://api.bgm.tv`**：
  - `GET /calendar`
  - `GET /v0/subjects/{id}`
  - `POST /v0/search/subjects?limit=20&offset=0`
- 每个请求带：
  - `User-Agent: LibreTVMobile/{versionName} (Android; unofficial LibreTV client)`（按 Bangumi 对 UA 的要求标识应用与版本）；
  - `Accept: application/json`；POST 另带 `Content-Type: application/json`。
- **不发** `Cookie`、站点会话、设备标识或账号；使用独立于站点会话的 OkHttp 调用路径（不经过带 Cookie 的 `LibreTvApi` requestBuilder）。不登录 Bangumi、不调用收藏/进度等写接口。
- 每次请求在 IO 线程执行；复用应用 OkHttpClient 的连接/读/总超时（10s/25s/45s）。
- 服务端 `/api/proxy` 不再用于番剧；仍用于封面候选与播放回退。内容检索（`/api/search`、`/api/detail` 等）与会话仍只走用户自己的服务端。
- 如果未来上游 `/api/proxy` 支持转发 POST，或 Bangumi 提供 GET 的标签浏览接口，可只替换 `BangumiApiClient` 实现切回代理，不动 UI/仓储/测试。

### 3.3 请求与解析

`POST /v0/search/subjects?limit={1..50}&offset={n}` 请求体：

```json
{"keyword":"","sort":"heat","filter":{"type":[2],"tag":["治愈"]}}
```

- `tag` 在“全部”时省略；`type:[2]` 限定动画；`sort:"heat"` 为收藏人数热门；未传 `nsfw` 时 Bangumi 默认排除 NSFW。
- 实测 `sort:"rank"` 会按排名号从小到大返回冷门老番（排名数字小≠热门），`sort:"score"` 会把未开播/评分人数极少的 10 分新作排前面；`heat` 结果稳定且符合“翻看热门番”的预期，因此第一版只用热门排序，不做排序切换。
- 响应 `{data, total, limit, offset}`；`data` 条目包含 `id, name, name_cn, date, summary, rating.score, tags[{name}], images` 等，与 `/v0/subjects` 列表一致。
- 解析复用日历/列表的摘要解析：`airDate` 取 `air_date`，缺则 `date`；分类项无 `air_weekday`，`weekday=null`；`genres` 取 `tags` 中命中已知题材词表的名称（最多 3 个，过滤制作人员/年份/TV/日本等噪声）。
- 错误映射：404 → “番剧资料不存在或已下架”；429 → “请求过于频繁，请稍后再试”；5xx → “Bangumi 服务暂时不可用（码）”；其他 HTTP → 服务端 description/title 或“请求失败 (码)”；IOException → “网络请求失败，请检查网络连接”。

### 3.4 类型标签表（2026-12-24 实测总数）

筛选项固定为 `全部` + 以下 23 个 Bangumi 实际标签（均返回足够结果）：

| 标签 | 总数 | 标签 | 总数 | 标签 | 总数 |
| --- | --- | --- | --- | --- | --- |
| 热血 | 2054 | 奇幻 | 5497 | 恋爱 | 2575 |
| 科幻 | 3102 | 治愈 | 2219 | 日常 | 3041 |
| 搞笑 | 5224 | 校园 | 2201 | 悬疑 | 654 |
| 机战 | 1021 | 运动 | 520 | 音乐 | 627 |
| 历史 | 426 | 冒险 | 1708 | 异世界 | 817 |
| 推理 | 300 | 百合 | 1569 | 催泪 | 288 |
| 后宫 | 1363 | 偶像 | 433 | 竞技 | 380 |
| 穿越 | 618 | 战斗 | 4764 |  |  |

- 卡片展示用更宽的已知题材词表（另含 喜剧、爱情、美食、青春、惊悚、机甲、魔法、致郁、群像、武侠、仙侠、温馨、萌、恋爱喜剧、校园恋爱），避免把“漫画改/2026年1月/日本/TV/制作人名”当题材。
- “全部”共约 29256 部（按热门分页可一直翻）。
- 词表与展示规则在 `data/api/AnimeGenres.kt`；新增/调整标签时需用真实 Bangumi tag 验证总数，不臆造标签。

## 4. 界面与状态

### 4.1 路由与 ViewModel

- `AnimeZoneRoute(animeRepository, onOpenAnime)`：用 `rememberSaveable` 保存当前模式，默认 `CATALOG`；两个模式各自持有 ViewModel（key `anime-catalog` / `anime-season`），切换后保留已加载数据。**当季放送的日历请求只在首次进入“当季放送”时发出**，默认进入专区只请求分类第一页。
- `AnimeCatalogViewModel`：`AnimeCatalogUiState(items, genres, selectedGenre, loading, refreshing, loadingMore, error, stale, loadMoreError, total, endReached, sectionTitle)`。
  - 首次 `browse(tag=null, offset=0, limit=20, force=false)`。
  - 切换类型：清空旧列表与总数、清空错误、进入 loading，`generation++` 并使旧请求结果作废；同一类型且有数据时重复点击不请求。
  - 刷新/重试：`force=true`，保留列表并置 `refreshing`；失败保留旧列表并置 `stale+error`；首屏失败（无旧数据）显示错误态。
  - 加载更多：`offset = items.size`，`force=false`；按 id 去重追加；`endReached = 新条目为空 || 已加载 >= total`（无新增也停止，避免死循环）；失败保留列表并置 `loadMoreError`，重试仍从同一 offset 请求。
- `AnimeZoneViewModel`（当季）保持第一版状态机与测试不变（只由新路由驱动）。
- 分类页标题 `全部番剧 · 按热门` 或 `{类型} · 按热门`；右上动作 `共 N 部`（N 为 Bangumi total；未拿到时显示已加载数量）；列表尾部：加载中“正在加载更多…”、失败“错误 + 重试”、到底“已显示全部 N 部”（若 total 大于已显示则“已显示 N 部”）、否则“加载更多”按钮；滚动接近底部自动触发加载（需要已滚动，避免首屏自动翻页）。
- 分类页空态：标题“没有找到这类番剧”，说明“可以换一个类型，或刷新重试；也可能是 Bangumi 暂时没有返回这类内容。”+“刷新”；与错误态（PaperErrorState + 重试）区分。
- 分类页刷新失败已有数据：显示“刷新失败：{error}，当前显示上次结果”+“重试”，保留卡片。
- 当季页新增顶部模式标签，其余与第一版一致（副标题“{季度} · 当季放送”）。

### 4.2 卡片与详情

- `AnimeFormat.cardMeta`：有放送星期时仍为“周X · 开播日期”；无星期（分类项）时为“类型1 · 类型2 · 开播日期”，缺类型则只显示日期，全缺则空串。
- 分类页点卡片 → 现有 `AnimeDetailRoute`（传 `AnimeSummary`，路由 codec 增加 `genres` 字段并保持对旧编码兼容）；详情立即显示已有摘要，同时拉取 `/v0/subjects/{id}` 补别名、标签、排名等。
- 详情按钮行下新增说明文案（见 §2.3），不改变“找片源”文案与行为。

## 5. 缓存与隐私

- `AnimeRepositoryImpl`（直连）：日历 30 分钟、条目 10 分钟、分类页按 `tag|offset|limit` 10 分钟；仅内存、不落盘、不导出；失败不缓存；`force=true` 绕过缓存；分类缓存上限 100 页（超过即清空重来）。不再与“退出登录/切换服务器”绑定（直连资料与站点会话无关）。
- 直连意味着设备会向 `api.bgm.tv` 暴露 IP 与 UA（含应用名/版本，不含设备标识）；不发 Cookie、账号或站点信息；不发送站点地址/密码。相关说明写入 README 隐私、PRODUCT 原则与 AGENTS 规则。
- 仍保留 Bangumi 来源标注与致谢；封面仍由 Coil 直接加载 `lain.bgm.tv` 图片。

## 6. 测试

新增/更新：

- `BangumiApiTest`（MockWebServer）：GET /calendar、GET /v0/subjects/{id} 的路径/UA/无 Cookie；非法 id 不发请求；404 友好文案；POST /v0/search/subjects 的方法、查询参数、请求体（空 keyword、heat、type=[2]、tag 可选）；429/503/网络失败映射。
- `AnimeRepositoryImplTest`：日历 30 分钟/条目 10 分钟/分类页 10 分钟缓存、force、过期、失败不缓存、非法 id、offset 校验、limit 夹取、按 tag/offset 区分缓存键。
- `AnimeGenresTest`：词表顺序/去重、未知类型回退、全部→无 tag、展示词表过滤噪声与上限。
- `BangumiJsonTest`：分类页解析（date、genres、total、无效项跳过、缺 data 抛错、total 至少为条目数）。
- `AnimeCatalogViewModelTest`：首屏、切类型重置与去重点击、加载态清旧数据、分页追加/去重/到底、无新增即停止、加载更多失败重试、刷新失败保留旧数据、首屏失败重试、切类型失败、过期结果丢弃、首屏恰好到底。
- `AnimeFormatTest` / `AnimeSummaryRouteCodecTest`：分类卡片元信息、genres 往返。
- 服务端相关测试清理：`LibreTvApiTest` / `LibreTvRepositoryTest` / `LiveRepositoryTest` 移除番剧代理方法；原有搜索失败源映射测试保留。
- AndroidTest：`AnimeSeasonScreenTest`（原 AnimeZoneScreenTest，增加模式切换）、`AnimeCatalogScreenTest`（模式/类型标签、卡片、切类型/切模式/点卡片/刷新、加载中/到底/加载失败/加载更多、刷新失败条、首屏错误、空态）、既有详情/找片源/底边栏测试。仅编译，未在设备执行。

## 7. 未验证与风险

- 真机直连 `api.bgm.tv` 的连通性、延迟与弱网表现；未实测 Bangumi 对匿名 POST 的频率限制（应用侧只做用户触发的分页与 10 分钟缓存，不做后台轮询）。
- `sort=heat` 的排序稳定性与“热门”是否符合用户口味；翻到很后面的分页可能包含冷门老番。
- 固定标签词表覆盖有限；部分番剧可能没有打上用户预期的类型 tag（例如运动/音乐数量少），导致某类型结果偏少；可后续按真实使用调整词表。
- 直接连接与“只走自己的服务端”的边界已变化：内容检索/账号/会话仍只走自己的服务端，只有 Bangumi 公开元数据直连；若坚持全部经服务端，需要上游代理支持 POST，或退回仅“当季放送”的第一版方案。
- 分类页“默认入口 + 当季放送二级”是新信息架构；真机首屏高度、双标签行占用与 320dp 布局待验收。
- 分类分页依赖 Bangumi 返回的 `total` 与 `offset` 语义；若上游行为变化，以“无新增即停止”兜底。
