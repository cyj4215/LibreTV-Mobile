# LibreTV Mobile 2.0 设计（纸上影单）

- 日期：2026-12-07
- 状态：用户已确认 2.0 包含点播 + 直播，视觉方向已选 C（纸上影单）；构建者检查已完成，待用户审阅
- 前置规格：`docs/superpowers/specs/2026-12-07-libretv-mobile-design.md`
- 目标：在不改变“自建服务器、原生播放、数据仅本机”的前提下，完成视觉、内容发现、点播兼容性和直播能力升级

## 1. 意图与背景

1.0 已经完成连接服务器、登录、片源、搜索、详情、原生 HLS/MP4 播放和基础手势。2.0 需要解决三个体验缺口：

1. UI 仍是功能型界面，首页只有搜索和最近观看，缺少统一的视觉语言。
2. 播放器没有完整覆盖 LibreTV 网页实际可能返回的容器和编码，也没有足够的兼容兜底。
3. 用户只能主动搜索片源，无法通过豆瓣、Bangumi 或榜单发现内容。

首页输入关键词后，只有存在已启用点播源时才发起聚合搜索；没有片源时保留搜索入口，但提交后显示“先配置片源”的可执行引导，不发送空 sources 请求。

用户已明确选择 **点播 + 直播**，并选择 **C · 纸上影单**：内容页采用纸白、黑色文字、细线、编号和节目表；播放器区域保持全黑影院模式；不做字幕。

“网页能播、App 也必须能播”需要拆成两层承诺：

- **容器和播放路径对等**：HLS、MP4/M4V/MOV、WebM、Ogg、MPEG-TS、FLV、无扩展名流都要有明确路由和代理重试。
- **最后的兼容兜底**：原生 Media3 遇到设备不支持的编码、DRM 或浏览器专有行为时，必须能转到 LibreTV 网页播放页，而不是只显示无法操作的解码错误。不能承诺任何编码在所有 Android 设备上都由 Media3 原生解码。

## 2. 目标、非目标与反目标

### 2.1 目标

- 用“纸上影单”统一首页、搜索、详情、片源、设置、直播和播放器的视觉层级。
- 首页展示服务端可用的发现内容：豆瓣热门、Bangumi 每日放送、影视热榜。
- 点击发现卡片后自动以标题搜索片源，而不是伪造搜索结果或直接猜测可播放资源。
- 点播播放器覆盖 LibreTV 网页当前使用的容器和路由，并保留代理及网页兼容兜底。
- 直播支持 M3U 订阅、频道分组、频道搜索、收藏、EPG、HLS/HTTP-FLV、全屏和 PiP。
- 保持会话、片源、历史、收藏、播放进度和推荐偏好只保存在本机。

### 2.2 非目标

- 字幕、字幕文件、字幕样式和字幕编辑。
- 离线下载、录制、投屏、Chromecast、DLNA。
- 多用户、云同步、跨设备进度同步。
- 弹幕、评论、社区和内容上传。
- 直接由客户端抓取豆瓣/Bangumi HTML；发现内容只走自建 LibreTV 服务端 API。
- 把 WebView 作为普通播放器。WebView 只作为“原生无法播放”时的显式兼容兜底。

### 2.3 反目标

- 不把播放器做成两套完全不同的 UI：点播和直播共享播放器外壳、系统栏、PiP 和错误交互。
- 不为未来可能出现的下载/投屏/多用户提前引入复杂抽象。
- 不用 fake 数据填充空首页；没有推荐时回退到搜索和服务器配置提示。
- 不把站点会话 Cookie 发给第三方视频 CDN、图片 CDN 或 WebView 外部页面。

## 3. 技术事实与约束

### 3.1 LibreTV 服务端基线

沿用并扩展 1.0 基线：LibreSpark/LibreTV Next.js `2.24.3`，提交 `f1e98e9d0977bd135ac125c7cabe86ebdca89935`。

新增使用的接口：

- `GET /api/status`
  - `defaultLiveSources: LiveSourceConfig[]`
  - `defaultRecommendSource: "douban" | "bangumi" | "hot-list" | null`
  - `defaultImageMode: "direct" | "proxy" | null`
- `GET /api/douban?type=movie|tv&tag=...&pageStart=...&pageSize=...`
- `GET /api/bangumi/calendar`
- `GET /api/hot-list?id=...`
- `GET /api/live/playlist?url=<m3u>&force=0|1`
- `GET /api/live/epg?url=<xmltv>&channel=<tvgId>&force=0|1`
- `GET /api/live/stream?url=<encoded target>`
- `/api/proxy?url=<encoded target>` 继续负责点播和封面的通用代理

播放页兼容兜底使用 LibreTV 页面参数：

```text
/watch?source=<sourceKey>&sourceUrl=<encoded sourceUrl>&detail=<encoded detail>&id=<vodId>&index=<episodeIndex>&title=<title>
/live?url=<channelUrl>&name=<channelName>&group=<group>&tvgId=<tvgId>&epg=<epgUrl>
```

`sourceUrl` 和 `detail` 必须一并传入，因为网页端的 `resolveSource` 会在本地 store 找不到服务器源时使用这两个参数重建来源。

如果服务端版本不返回 2.0 所需字段，客户端降级为仅搜索和 1.0 的点播路径，并显示“服务端版本需要升级/配置”的可诊断提示。

### 3.2 Media3 事实

当前依赖 Media3 `1.11.1`。官方支持范围包括：

- HLS：MPEG-TS、FMP4/CMAF、ADTS AAC、MP3；HLS 内的具体音视频编码仍依赖设备解码器。
- 渐进式容器：MP4、M4A、FMP4、WebM、Matroska、MPEG-TS、MPEG-PS、FLV 等。
- FLV 提取器支持 H.264；FLV 中的其他视频编码不能由默认 Extractor 直接处理。
- 设备是否支持 H.265/HEVC、AV1、Dolby Vision 等取决于 Android 平台和硬件；这不是更换 URL 能解决的问题。

因此播放器必须显示容器/协议相关错误，并在原生失败后提供可执行的代理和网页兜底，而不是把所有失败都归为“网络错误”。

### 3.3 Android 与项目约束

- Kotlin + Jetpack Compose + Media3/ExoPlayer。
- 单模块、手工依赖注入、DataStore、OkHttp。
- minSdk 26、targetSdk 36；播放器还要考虑后台、PiP、旋转和系统栏。
- 现有 Cookie 只发送到用户配置的 LibreTV 源站同源请求；第三方 CDN 不得携带 `ltv_session`。
- 继续使用 Gradle wrapper；提交前至少执行 `./gradlew testDebugUnitTest lint assembleDebug`。

## 4. 方案比较与已选方向

### 4.1 播放器架构

- **方案 A：原生优先的统一播放器（已选）**
  - 同一 PlayerActivity 支持 VOD/LIVE，共享黑白控制层。
  - Media3 优先，代理重试，最后 WebView 兼容兜底。
  - 工作量最大，但体验和后续维护最一致。
- 方案 B：Media3 点播 + WebView 直播。
  - 直播起步快，但全屏、PiP、手势、会话和错误处理会分成两套，长期成本高。
- 方案 C：VLC/MPV/IJK 等重型引擎全量替换。
  - 编码覆盖可能更广，但 APK、许可证、解码器维护和控制层成本不适合 2.0。

### 4.2 首页发现数据

- **方案 A：只用 LibreTV 服务端推荐 API（已选）**
  - 服务端已有缓存、代理、鉴权和字段归一；客户端不直接接触豆瓣/Bangumi 的 CORS 和防盗链。
- 方案 B：客户端直连公开 API。
  - 网络不稳定、隐私和限流不可控，且同一内容会在网页和 App 出现两套逻辑。
- 方案 C：内置固定片单。
  - 不需要网络，但内容很快过期，违背“方便找片”。

### 4.3 浏览器视觉方向

- A 墨白编辑：电影杂志感，留白多。
- B 银幕目录：高密度海报网格。
- **C 纸上影单（已选）**
  - 纸白内容页、黑色影院播放器、编号影单、节目表，辨识度高，也能把“推荐理由”和片源可用性讲清楚。

## 5. 信息架构与用户流程

### 5.1 一级导航

底部四个入口：

1. **发现**：推荐内容、最近观看、服务器状态。
2. **搜索**：关键词搜索片源。
3. **直播**：频道、分组、收藏、EPG。
4. **我的**：片源管理、直播源管理、播放设置、历史、服务器信息、退出登录。

片源和直播源管理保留在“我的”内的二级页面，避免首页被工具入口占满。

### 5.2 首页发现

从上到下：

1. 站点名/当前服务器状态/搜索入口。
2. 推荐源选择：豆瓣热门、Bangumi 新番、影视热榜；首次打开采用 `/api/status.defaultRecommendSource`，没有配置时用热榜；用户手动切换后保存本地偏好。
3. 推荐卡只显示服务端可靠提供的标题、封面、评分和电影/剧集类型；不显示年份，也不声称该推荐已经有可用片源。卡片动作明确为“搜索片源”。
4. 最近观看：显示进度、剧集、来源；没有历史时隐藏大块空白，显示简洁提示。
5. 配置缺失提示：没有片源、推荐接口失败、服务器版本过旧时显示明确的重试/去配置入口。

点击任意发现卡片的动作：

- 将标题填入搜索框并执行现有聚合搜索。
- 不直接调用详情 API，因为发现 API 没有本服务器片源的 `vodId`/`source`。
- 搜索后按现有 1.0 逻辑展示多个来源和可用片源数量；无结果时显示“换关键词/检查片源”。
- 推荐卡的“搜索片源”是固定动作提示，不代表首页已提前验证该标题在当前片源中可搜到。

### 5.3 搜索与详情

- 搜索页风格改为纸上影单：结果以编号、缩略图、标题、来源数、年份、备注排列。
- 没有任何已启用点播源时，搜索按钮仍可点击；提交后不调用 `/api/search`，而是显示“服务器没有可用片源”的配置引导、刷新按钮和跳转到片源管理入口。
- 详情页保留封面、简介、来源切换、剧集网格。
- 剧集点击进入 VOD 播放器；详情页不出现字幕入口。
- 详情页和播放器显示“直连/代理”隐式状态只在错误时可诊断，不把内部 URL 暴露给用户。

### 5.4 直播

- 直播首页按“频道”为主，不按“源订阅”为主。
- 聚合已启用直播源的频道，按 URL 去重；单个订阅失败不影响其他订阅。
- 分组筛选、频道搜索、收藏、上次频道、当前节目和下一节目。
- 点击频道进入直播播放器；播放器内可打开频道抽屉，直接换台。
- EPG 查询失败只影响节目单区域，不阻塞播放。
- 无直播源时显示与点播源相同的配置引导。

### 5.5 播放器

VOD 和 LIVE 共享：

- 进入后沉浸式全屏，优先横屏，支持竖屏和旋转。
- 顶栏：返回、标题、来源/集数或频道名、画质/状态。
- 手势：点按呼出控制，双击左右快进/快退（VOD），拖动进度（VOD），左侧亮度、右侧音量、长按临时倍速（VOD）。
- PiP、屏幕常亮、系统栏恢复、错误恢复。
- 自动隐藏控制层；操作后重新计时。

VOD 额外：

- 进度条、时间、上一集/下一集、自动连播、断点续播、倍速 0.5x–2.0x、选集面板、画面比例。
- 直连失败 -> `/api/proxy` -> 重新准备媒体；仍失败时提供“换源/换集/网页兼容播放”。
- 解码失败不自动跳过用户的剧集；只有明确的网络/源失效策略才尝试下一集。

LIVE 额外：

- 不显示可拖动的长进度条、倍速和“上一集/下一集”；显示直播状态、当前节目、下一节目和频道切换。
- 支持 HLS 和 HTTP-FLV；未知扩展名先按 HLS 尝试，失败后按渐进式媒体重试，最后网页兜底。
- 直播代理使用 `/api/live/stream`，不使用 `/api/proxy` 的短超时路径。
- PiP、全屏和横屏行为与 VOD 一致；不把直播记录成可续播的 VOD 进度。

## 6. 视觉设计规范

### 6.1 设计语言：纸上影单

关键词：纸张、编号、细线、留白、节目表、影院黑场。

- 内容页不是卡片堆叠，而是“影单/节目表”：
  - 首页主标题使用系统衬线字体（`Songti SC`/`Noto Serif CJK SC` 回退），正文和控件使用系统无衬线字体。
  - 编号、短横线、表格分割线承担层级，不依赖大量圆角和阴影。
  - 大封面只在必要位置出现；列表默认使用缩略图和文字。
  - 播放器始终是黑色，与纸白页面形成明确的“阅读/观看”切换。
- 不引入 bundled 字体到 2.0 首版，避免字体授权和 APK 体积；后续可选增加品牌字体。
- 图标使用 Material Icons 和少量线性图标；不使用彩色插画或渐变强调色。

### 6.2 颜色与主题

浅色（默认，纸白）：

- 页面背景：`#F4F1E8`
- 主文本：`#111111`
- 次级文本：`#686868`
- 分隔线：`#C8C4BA`
- 内容表面：`#FBFAF6`
- 交互反色：`#111111` 背景 + `#F4F1E8` 文本
- 播放器：`#000000`

深色（用户选择“墨黑”或选择“跟随系统”且系统为深色时，墨黑）：

- 页面背景：`#0B0B0B`
- 主文本：`#F3F1EA`
- 次级文本：`#A6A39B`
- 分隔线：`#2D2D2A`
- 内容表面：`#141414`
- 交互反色：`#F3F1EA` 背景 + `#111111` 文本
- 播放器：`#000000`

不把红色作为普通强调色；错误状态使用可读的红色文本、图标和边界，结构色仍保持黑白。所有可点击区域至少 48dp，文字和控件对比度满足 WCAG AA。主题设置保存在本机：新安装默认“纸上影单”，设置中提供“墨黑”和“跟随系统”选项。

### 6.3 组件与页面规则

- 首页：纸白标题、日期/来源标签、下划线搜索、编号影单。
- 搜索：保留输入框，但结果采用“编号 + 缩略图 + 文本 + 来源数”的行式布局。
- 详情：封面和信息分为上下两段，剧集使用编号网格，不使用大圆角卡片墙。
- 直播：时间轴和频道分组，节目单使用“开始时间 + 节目 + 频道”的表格化列表。
- 设置：分组列表，使用分隔线而不是每项一张卡。
- 播放器：全黑；控制层透明度控制在可读性范围内，按钮以线框/文字为主。
- 动效：页面切换 150–220ms；只使用淡入、位移和布局过渡，不做循环或夸张弹跳。
- 空状态：用一句可执行的建议 + 一个明确按钮，不用大面积插图。

### 6.4 播放器控制层

VOD 底栏顺序：

`上一集` · `播放/暂停` · `下一集` · 时间/进度 · `倍速` · `画面比例` · `选集` · `PiP` · `更多`

画面比例菜单：

- 自适应
- 裁切（填满，保持比例）
- 拉伸（不保持比例）
- 16:9
- 4:3
- 21:9
- 原始比例

实现时“自适应/原始比例”使用 Media3 的自然视频比例；“16:9/4:3/21:9”使用外层固定比例视口，视频在该视口内 FIT；“裁切/拉伸”分别使用 ZOOM/FILL。直播复用同一菜单，不出现进度和倍速。

## 7. 数据与 API 设计

### 7.1 新增模型

```kotlin
data class AppStatus(
    val passwordRequired: Boolean,
    val verified: Boolean,
    val version: String,
    val defaultSources: List<SourceConfig>,
    val defaultSubscriptions: List<SubscriptionConfig>,
    val defaultLiveSources: List<LiveSourceConfig> = emptyList(),
    val defaultRecommendSource: RecommendSource? = null,
    val defaultImageMode: ImageMode? = null,
)

enum class RecommendSource { DOUBAN, BANGUMI, HOT_LIST }
enum class ImageMode { DIRECT, PROXY }

data class RecommendItem(
    val id: String,
    val title: String,
    val cover: String,
    val rating: String?,
    val isTv: Boolean,
)

data class BangumiCalendarDay(
    val weekday: Int,
    val items: List<RecommendItem>,
)

data class LiveSourceConfig(
    val id: String,
    val key: String = "",
    val name: String,
    val url: String,
    val epg: String? = null,
    val enabled: Boolean = true,
    val origins: Set<SourceOrigin> = setOf(SourceOrigin.MANUAL),
)

data class LiveChannel(
    val id: String,
    val name: String,
    val url: String,
    val logo: String = "",
    val group: String = "",
    val tvgId: String = "",
    val rawName: String = "",
    val sourceUrl: String = "",
    val epg: String? = null,
)

data class LivePlaylist(
    val name: String = "",
    val channels: List<LiveChannel>,
    val groups: List<String>,
)

data class EpgProgram(
    val channelId: String,
    val startMs: Long,
    val stopMs: Long,
    val title: String,
    val description: String = "",
)

data class LiveEpg(
    val channelId: String,
    val current: EpgProgram? = null,
    val next: EpgProgram? = null,
    val programs: List<EpgProgram> = emptyList(),
)
```

所有可选字段必须宽容解析；推荐/直播字段缺失时保持空列表和 null，不导致 1.0 功能不可用。

### 7.2 API 客户端新增方法

```kotlin
suspend fun douban(type: String, tag: String, pageStart: Int, pageSize: Int): ApiResult<List<RecommendItem>>
suspend fun bangumiCalendar(): ApiResult<List<BangumiCalendarDay>>
suspend fun hotList(id: String): ApiResult<List<RecommendItem>>
suspend fun livePlaylist(url: String, force: Boolean = false): ApiResult<LivePlaylist>
suspend fun liveEpg(epgUrl: String, tvgId: String, force: Boolean = false): ApiResult<LiveEpg>
fun liveProxyUrl(original: String): String
fun watchUrl(request: PlaybackRequest): String
fun liveWatchUrl(channel: LiveChannel): String
```

推荐接口必须使用服务端返回的 `items`，不要假设豆瓣响应一定存在 `subjects`。`/api/hot-list` 的合法 id 固定为：

```text
douban_movie_weekly
douban_tv_chinese
douban_tv_global
douban_show_chinese
douban_show_global
baidu_teleplay
```

豆瓣视图默认 `type=movie&tag=热门`，提供电影/剧集切换和有限的热门 tag 选择；Bangumi 视图按周一至周日筛选；热榜视图使用上述六个固定榜单。服务端拒绝任意榜单时显示“该榜单不可用”。

### 7.3 封面加载

- `defaultImageMode` 为 `proxy` 时，发现封面使用 `/api/proxy?url=...`；直连失败时再尝试原图或服务端镜像。
- 代理请求只携带 LibreTV 源站 Cookie，不把 Cookie 加进第三方图片地址。
- 如果推荐接口返回的封面为空，使用文字占位，不阻塞整个首页。
- 图片请求失败不应导致“推荐接口失败”错误；只把该卡降级为占位。

### 7.4 订阅和直播源

- `/api/status.defaultLiveSources` 作为服务器默认直播源。
- `/api/source-list` 的 `liveSources` 数组必须与点播 `sources` 一起解析；旧服务端缺少 `liveSources` 时视为无直播源。
- 当前地手动添加点播源和直播源按 `normalized URL` 去重，保留服务器来源标记。
- 直播源启用/停用、顺序和收藏存 DataStore。
- 直播频道列表可由服务端 `/api/live/playlist` 在内存中缓存，缓存时间不短于服务端 10 分钟；刷新按钮强制 `force=1`。

## 8. 播放器架构设计

### 8.1 共享 PlayerActivity

建议把现有 `PlaybackContract` 扩展成两个模式：

```kotlin
enum class PlaybackMode { VOD, LIVE }

data class PlaybackRequest(
    val mode: PlaybackMode,
    val title: String,
    val cover: String,
    val source: SourceConfig,
    val vodId: String,
    val episodes: List<String>,
    val initialIndex: Int,
    val liveChannel: LiveChannel? = null,
    val liveEpg: String? = null,
)
```

VOD 继续使用现有剧集和进度；LIVE 使用 `liveChannel.url` 作为单集源，不写 VOD 续播进度。

### 8.2 MediaRouter

新建 `MediaSourceRouter`，按以下优先级决策：

1. URL 扩展名/路径：
   - `.m3u8` -> HLS。
   - `.flv` -> 渐进式 FLV。
   - `.mp4/.m4v/.mov/.webm/.ogv/.ogg/.ts` -> 渐进式媒体。
2. HTTP `Content-Type`：
   - `application/vnd.apple.mpegurl`、`application/x-mpegurl` -> HLS。
   - `video/*`、`application/octet-stream` -> 渐进式嗅探。
3. 无扩展名：
   - HLS 优先；若 manifest 解析失败，尝试渐进式源。
   - 直播无扩展名按 HLS 优先，失败后按视频直链重试。
4. 若 URL 来自代理：
   - HLS 代理地址必须显式指定 `MimeTypes.APPLICATION_M3U8` 或使用 HLS MediaSource；不能只依赖 URL 后缀。

路由器输出：

```kotlin
data class MediaRoute(
    val uri: String,
    val kind: MediaKind,
    val mimeType: String? = null,
    val proxyKind: ProxyKind = ProxyKind.NONE,
)
```

### 8.3 恢复和重试链

| 阶段 | 操作 | 适用 |
|---|---|---|
| 1 | Media3 直连 | 所有 VOD/LIVE |
| 2 | 使用源站代理重建同一媒体 | VOD 网络、防盗链、CORS 类错误 |
| 3 | 使用 `/api/live/stream` 重建 | LIVE HLS/FLV |
| 4 | WebView 兼容播放 | 原生 Media3 明确失败后出现，含编码/DRM/解析不支持 |

WebView 兜底：

- 使用用户当前会话 cookie 打开对应 LibreTV 页面。
- 只在原生失败后的错误状态中提供“网页兼容播放”，不放入正常播放的常驻菜单。
- 页面返回或关闭后回到原生播放器。
- 不抓取网页内容、不注入第三方脚本；只作为网页播放器壳。

### 8.4 画面比例实现

现有 `AspectMode` 扩展为：

```kotlin
enum class AspectMode {
    FIT,
    CROP,
    STRETCH,
    RATIO_16_9,
    RATIO_4_3,
    RATIO_21_9,
    ORIGINAL,
}
```

- `FIT/ORIGINAL`：自然比例，使用 FIT。
- `CROP`：ZOOM。
- `STRETCH`：FILL。
- `RATIO_16_9/4_3/21_9`：外层固定比例容器 + 内层 FIT，容器外黑边。
- 比例模式只在 VOD 和直播播放页内生效，不改变主页面布局。

### 8.5 直播缓冲

- 直播使用独立 `LiveHttp` 客户端：不设置全局 `callTimeout`，读取超时放宽到 60 秒；重定向安全规则保持。
- 使用较小的 live buffer 和 `targetOffsetMs`；具体数值由真机测试确定，默认目标延迟控制在约 2–4 秒。
- 直播 EOF、长时间无数据、代理断开要显示“频道可能已失效/网络中断”，并提供重连和换台。
- 直播不写入断点续播；只记录最后频道和收藏。

## 9. 状态、错误与恢复

### 9.1 首页

- `Loading`：推荐骨架屏，不影响搜索入口。
- `Error`：推荐区域显示重试；搜索和最近观看继续可用。
- `Empty`：显示“当前推荐源没有内容，切换到其他榜单或直接搜索”。
- 推荐源不能因为某个接口失败而清空用户已保存的片源和历史。

### 9.2 搜索/详情

- 保留 1.0 的会话失效、限流、网络、空结果、部分片源失败状态。
- 发现卡点击后，搜索失败必须明确显示关键词和返回发现入口。
- 多来源详情切换失败时不清空当前可播放来源。

### 9.3 播放器

统一错误分类：

1. 网络/DNS/超时：重试和代理。
2. HTTP 401/403/404：会话失效、防盗链、资源失效；提供重新登录、换源/换台。
3. HLS manifest/分片解析：代理重试、换源/换台。
4. 容器不支持：网页兼容播放。
5. 编码/解码失败：说明设备编码限制，提供换源、换集/换台、网页兼容播放。
6. 直播断开：重连、换台，不显示可拖动进度。
7. 会话失效：清空加密会话，回登录页；不显示原始 Cookie 或 URL。

## 10. 本地存储

Preferences/DataStore 新增：

- `recommendSource`：用户主动选择的推荐源；无值则使用服务端默认。
- `liveSources`：直播源配置、启停、顺序、EPG。
- `liveFavorites`：频道 URL 集合。
- `lastLiveChannel`：只保留一条最后频道，不建立可浏览的直播历史列表；记录 URL、名称、分组和台标，删除订阅后若频道不存在则清空。
- `imageModeOverride`：用户可覆盖推荐封面加载方式（可选，默认跟随服务端）。

继续使用：

- `SecureSessionStore` 加密 Cookie。
- `HistoryStore` 保存 VOD 历史和进度。
- `AppPreferences` 保存点播源、播放设置和服务器 URL。
- 不保存直播流中的临时 token 到日志；频道 URL 只保存在应用私有数据中。

## 11. 测试与验收

### 11.1 自动测试

新增单元测试：

- `AppStatus` 缺失新增字段的宽容解析。
- 豆瓣、Bangumi、热榜字段归一化和空数据。
- `SourceListPayload` 点播/直播混合解析。
- 直播 M3U 频道、分组、EPG 字段解析。
- 直播 EPG 时间窗口和时区显示。
- `MediaSourceRouter` 对扩展名、Content-Type、代理 URL、无后缀 URL 的路由。
- 比例模式映射到 `AspectMode`/Media3 resize mode。
- 代理和 WebView 兜底决策。
- `watchUrl`/`liveWatchUrl` 编码和会话路径。

MockWebServer 集成测试：

- `/api/status` 新增字段。
- 三个推荐接口的分页/错误/缓存响应。
- 直播播放列表、EPG、直播代理。
- 401/403/429/503 和 malformed JSON。
- Cookie 只发送到同源 API 和代理。

Compose UI 测试：

- 发现页点击卡片触发搜索标题。
- 推荐源切换和失败重试。
- 直播源禁用、频道筛选、收藏。
- 播放器 VOD/LIVE 控制项差异。
- 网页兼容播放按钮只在原生失败状态出现。

### 11.2 手动真机测试矩阵

在 Redmi Turbo 4 Pro 上至少验证：

- 普通 HTTPS 登录、会话恢复、退出。
- 豆瓣热门、Bangumi、热榜三种首页。
- 多来源搜索结果、详情、换源。
- HLS 多码率、HLS 单码率、MP4/M4V/MOV、WebM、Ogg、MPEG-TS、FLV。
- 无扩展名 HLS、无扩展名 MP4。
- 直连失败后点播代理回退。
- 直播 HLS、HTTP-FLV、直播代理、清屏后重连。
- H.264/H.265 源；H.265 不支持时网页兼容播放路径。
- 画面比例六种模式、横竖屏、全屏、PiP、亮度/音量/长按倍速。
- 直播换台、EPG 当前/下一节目、无 EPG 时只播放频道。
- 弱网、DNS 失败、401、播放中代理断开、空推荐、无片源/无直播源。

### 11.3 构建验收

```bash
./gradlew testDebugUnitTest lint assembleDebug
```

2.0 发布前额外执行：

```bash
./gradlew assembleRelease
```

并验证签名 APK 可安装、可启动、可播放。自动化 UI 测试不在 CI 强制阻塞，但本地模拟器/真机结果必须记录在 PR 或发布说明中。

## 12. 验收标准

1. 视觉上能从旧版青绿色界面明确切换为“纸上影单”：纸白内容页、黑色播放器、编号/节目表结构；深色主题可用。
2. 首页能展示至少一种发现内容，且推荐源跟随服务端默认并允许用户切换；没有片源时仍能搜索。
3. 点击推荐卡片能以标题搜索，不把推荐条目误当成可播放详情。
4. VOD 播放器对 HLS、MP4/M4V/MOV、WebM、Ogg、MPEG-TS、FLV 和无扩展名常见源有明确路由。
5. VOD 直连失败能走代理；原生仍不能解码时能进入网页兼容播放，而不是只有错误文本。
6. 画面比例包含自适应、裁切、拉伸、16:9、4:3、21:9、原始比例，并且在 VOD/直播中均可用。
7. 直播能从服务端下发或手动添加的 M3U 源加载频道，支持分组、搜索、收藏、EPG、HLS/FLV、换台、全屏和 PiP。
8. 直播不使用 VOD 进度条和续播逻辑；不影响 VOD 历史。
9. 会话、Cookie、频道 token 和密码不写入日志或明文存储。
10. `./gradlew testDebugUnitTest lint assembleDebug` 通过；真机完成关键路径验证。

## 13. 实施顺序

1. **视觉与基础导航**：主题、纸上影单组件、底部导航、发现/直播入口、状态模型兼容。
2. **发现首页**：推荐 API、服务端默认、推荐源切换、封面代理、点击搜索。
3. **播放器路由与点播兼容**：MediaSourceRouter、格式矩阵、比例菜单、代理/网页兜底、错误状态。
4. **直播**：直播源解析、频道列表、EPG、直播播放器、长连接代理、频道切换/PiP。
5. **质量收尾**：无障碍、性能、真机矩阵、Lint/构建、README 和变更说明。

每阶段都要能独立通过测试；直播依赖第 3 阶段的播放器代理/路由接口，因此不能先于第 3 阶段实现。

## 14. 风险与缓解

- **WebView 兼容兜底与原生播放器不一致**：只作为失败路径，默认不展示；保留返回、错误和会话恢复。
- **FLV 只支持 H.264**：在错误分类中明确；H.265/AV1 FLV 走网页兜底或换台。
- **直播长连接被 OkHttp/代理超时切断**：独立 LiveHttp，放宽读取超时，不设全局 callTimeout。
- **EPG 文件大、时区复杂**：服务端做窗口化解析，客户端只显示 current/next 和有限节目；解析失败不阻塞播放。
- **推荐 API 失效或限流**：推荐区域单独降级，搜索和历史保持可用。
- **黑白低对比导致可读性下降**：所有状态使用文字/边框辅助，不只靠颜色；执行对比度和字体缩放检查。
- **服务端版本变化**：新增字段全部宽容解析；状态页显示版本，错误提示给出升级/配置方向。

## 15. 构建者保留项

以下细节可留给实现计划决定，但不得改变本文已确认的产品行为：

- Compose 组件拆分和导航具体 API。
- 字体大小、间距、动画时长的精确数值。
- 直播 buffer/target offset 的具体毫秒值。
- WebView 兜底页的具体返回按钮样式。
- 测试 fixture 的具体频道/EPG URL。
- 图标资源的具体选择和线性图标风格。

## 16. 与 1.0 规格的关系

本文是 1.0 规格的增量版本。1.0 中“不做直播/IPTV”和“不做豆瓣/Bangumi 推荐首页”的限制在本版本被明确取代；其余非目标、安全约束、数据仅本机和 GPL-3.0 要求继续有效。
