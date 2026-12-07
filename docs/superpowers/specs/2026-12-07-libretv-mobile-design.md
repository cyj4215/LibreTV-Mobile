# LibreTV Mobile Android 客户端设计

- 日期：2026-12-07
- 状态：已由用户确认总体方案，待完成实现计划
- 目标设备：用户自用的 Redmi Turbo 4 Pro，通过 APK 侧载，不进入应用商店

## 1. 意图与背景

用户在远端 VPS 上自建了 LibreSpark/LibreTV。电脑浏览器访问正常，但 Android 浏览器无法提供可靠的全屏、手势和完整的视频播放器体验。

目标不是复制 LibreTV 服务端，也不是给网页套一个 WebView；而是构建一个手机原生客户端：

1. 输入并连接用户自己的 LibreTV 域名。
2. 使用站点密码登录，安全保存服务端会话。
3. 通过 LibreTV 的 HTTP API 原生浏览、搜索和选择资源。
4. 使用 Media3/ExoPlayer 原生播放 HLS/M3U8，提供完整、适合触屏的播放器体验。
5. 通过 GitHub Actions 构建可直接侧载的 APK。

## 2. 已确认的可行性依据

LibreTV 当前 Next.js 服务端提供第三方客户端可用的接口：

- `GET /api/status`
  - 返回 `passwordRequired`、`verified`、`version`、`defaultSources`、`defaultSubscriptions` 等。
- `POST /api/auth`
  - 请求体：`{"password":"..."}`。
  - 成功后通过 `Set-Cookie: ltv_session=...` 下发约 90 天会话。
- `POST /api/search`
  - 请求体：`{"wd":"关键词","sources":[...],"filterAdult":false}`。
  - 返回聚合结果和失败源信息。
- `GET /api/detail?id=<vodId>&source=<URL 编码的 source JSON>`
  - 返回 `episodes: string[]` 和 `videoInfo`。
  - `episodes` 是播放地址字符串数组，可直接交给 Media3。
- `GET /api/source-list?url=<订阅地址>`
  - 用于解析服务端 `defaultSubscriptions`。

兼容基线固定为 LibreSpark/LibreTV Next.js `2.24.3`，对应提交 `f1e98e9d0977bd135ac125c7cabe86ebdca89935`（2026-12-06）。第一版不兼容旧版静态 HTML/Express 接口；解析器对可选字段保持宽容，并在服务端版本明显不支持所需 API 时显示可诊断提示。

现有 `AresCNZJ/DpadTV` 已验证上述接口和 HLS 播放路径。本项目不复制其 TV 界面、名称或图标；只把其公开的接口事实作为实现与测试依据。若实际复用其受 GPL-3.0 覆盖的代码，将保留明确版权与来源说明。

## 3. 目标

### 3.1 第一版必须具备

- 可配置 LibreTV 基础 URL，支持 HTTPS；局域网 HTTP 可用但显示安全警告。
- 密码登录，登录后自动恢复会话；会话失效时回到登录界面。
- 自动读取并缓存服务端预置片源和订阅片源。
- 最少可用的片源管理：查看、启用/停用、手动添加、从服务端刷新。
- 首页搜索入口、最近观看。
- 聚合搜索；单部影片可按来源查看和切换。
- 详情页：封面、标题、简介、年份、地区、备注、剧集/线路列表。
- 独立原生全屏播放器，支持：
  - Media3 HLS、MP4 播放。
  - 播放/暂停、进度条、时间显示。
  - 左右双击快退/快进 10 秒。
  - 横向拖动调整进度；左侧上下拖动调亮度；右侧上下拖动调音量。
  - 长时间按住画面临时 2 倍速，松开恢复。
  - 0.5x、0.75x、1.0x、1.25x、1.5x、2.0x 倍速。
  - 适应、裁切、拉伸三种画面比例。
  - 上一集、下一集、自动连播、剧集面板。
  - 屏幕常亮。
  - 横屏/竖屏切换和沉浸式全屏。
  - 画中画（PiP）。
  - 断线错误提示与“直连失败后通过服务端代理重试”。
  - 按剧集 URL 保存续播进度。
- 所有历史、片源配置、会话与播放进度仅保存在本机。
- GitHub Actions 自动执行测试、Lint、构建 APK，并上传可下载产物。
- 仓库公开，使用 GPL-3.0；应用名、图标和包名与原 LibreTV、DpadTV 明确区分。

### 3.2 第一版明确不做

- 直播/IPTV 页面。
- 离线下载。
- Chromecast/DLNA/电视投屏。
- 多用户账号或云同步。
- 网页 IndexedDB 的收藏/历史迁移。
- 弹幕。
- 豆瓣/Bangumi 推荐首页。
- 应用商店发布、自动更新器和后台推送。

## 4. 非目标与反目标

- 不内嵌、修改或分发视频内容。
- 不抓取第三方 CMS HTML 页面；只使用用户自己 LibreTV 服务端返回的结构化 API。
- 不保存站点密码。
- 不依赖 WebView 完成核心播放。
- 不为了“以后可能扩展”提前引入 Hilt、Room、多模块或复杂插件系统。
- 不在第一版实现所有 TV 端能力和全量 LibreTV 功能。

## 5. 方案比较与决策

### 方案 A：增强 WebView 壳

优点：

- 能直接复用网页登录、片源、历史和播放器。
- 开发量最低。

拒绝原因：

- 用户遇到的核心问题正是 Android 浏览器/WebView 中的播放器体验不足。
- 网页全屏、手势、PiP 和系统栏控制依赖 WebView 异步回调，行为不稳定。
- 视频地址与播放器状态在页面内部，难以做可靠的原生控制。

### 方案 B：原生 API 客户端（选定）

优点：

- 登录、搜索、详情和播放器完全由 Android 原生代码控制。
- 可直接使用 Media3 的 HLS、缓冲、错误恢复和音视频能力。
- 可以围绕手机触屏实现所需全屏、手势、PiP 和续播。

代价：

- 需要实现一套新的手机 UI。
- 需要跟进 LibreTV 服务端 API 变更。
- 第三方源本身失效、编码不兼容或防盗链时仍可能失败。

### 方案 C：直接改造 DpadTV

优点：

- 已有大量接口、播放器和片源管理能力。

拒绝原因：

- 现有实现是 Android TV 横屏遥控器 UI，不适合手机触控。
- 直接改造其数千行单 Activity UI 会让手机体验和后续维护都受历史结构约束。
- 需求范围明显小于 DpadTV，YAGNI。

结论：采用方案 B。可参考 DpadTV 已验证的接口契约和播放器兜底策略，但建立精简、手机优先的新架构。

## 6. 用户流程

### 6.1 首次连接

1. 启动进入“连接服务器”页。
2. 输入域名，例如 `https://tv.example.com`。
3. 点击“连接”；客户端请求 `/api/status`。
4. 若服务端未配置密码，显示明确错误。
5. 若需要密码，显示密码框。
6. 登录成功后保存加密 Cookie，并加载服务端片源。
7. 若没有任何可用片源，进入片源管理并提示如何配置或手动添加。
8. 进入首页搜索。

### 6.2 日常启动

1. 读取基础 URL 和加密会话。
2. 请求 `/api/status` 校验会话。
3. 有效则直接进入首页；401 则进入重新登录页；网络失败则保留已缓存片源并显示重试。

### 6.3 搜索与播放

1. 首页输入关键词，执行聚合搜索。
2. 结果按片名聚合；卡片显示年份、类型、备注、可用来源数。
3. 选择影片后进入详情。
4. 若存在多个来源，展示“其他来源”；切换后重新获取该来源的详情和剧集。
5. 选择剧集后打开全屏 PlayerActivity。
6. 播放中记录进度；退出后从“最近观看”继续。
7. 一集播放结束自动进入下一集（可关闭）。
8. 播放失败时提示“换源/换集”，网络类错误自动尝试服务端代理。

## 7. 界面信息架构

### 7.1 MainActivity + Compose

- `SetupScreen`：服务器 URL、连接、登录、错误提示。
- `HomeScreen`：搜索框、最近观看、服务器/片源状态入口。
- `SearchScreen`：加载状态、按片名聚合的结果列表、失败源数量。
- `DetailScreen`：影片信息、来源选择、剧集网格、播放入口。
- `SourcesScreen`：服务端片源、启用开关、添加源、刷新。
- `SettingsScreen`：服务器信息、退出登录、播放设置、清理历史。

### 7.2 PlayerActivity

- 进入后默认沉浸式全屏，优先横屏。
- 支持手动旋转为竖屏。
- 播放控件自动隐藏；点击画面呼出。
- 顶栏：返回、标题、当前集数/倍速状态。
- 底栏：播放/暂停、上一集、下一集、进度条、时间、选集、倍速、画面比例、旋转、PiP。
- 中间状态：缓冲、错误、手势提示、临时倍速提示。
- 剧集面板：底部抽屉式网格，当前集高亮。

## 8. 技术架构

### 8.1 总体结构

单模块 Android App，手机优先，手工依赖注入，不使用 Hilt。

```text
MainActivity (Compose host)
  ├─ Setup / Home / Search / Detail / Sources / Settings
  ├─ AppViewModel + screen-specific ViewModels
  └─ AppContainer (manual singletons)

PlayerActivity
  ├─ ExoPlayer / Media3
  ├─ PlayerView (controller disabled)
  ├─ Compose gesture + controls overlay
  ├─ PlaybackRepository (resume/history)
  └─ LibreTvApi (detail/proxy/cookie access)

Data layer
  ├─ LibreTvApi
  ├─ LibreTvRepository
  ├─ AppPreferences (DataStore)
  ├─ SecureSessionStore (Keystore + AES/GCM + DataStore)
  └─ HistoryStore (DataStore JSON)
```

### 8.2 包结构

```text
com.cyj4215.libretvmobile
  App.kt
  MainActivity.kt
  PlayerActivity.kt
  di/AppContainer.kt
  data/api/LibreTvApi.kt
  data/api/ApiModels.kt
  data/api/LibreTvJson.kt
  data/local/AppPreferences.kt
  data/local/HistoryStore.kt
  data/local/SecureSessionStore.kt
  data/repository/LibreTvRepository.kt
  data/repository/PlaybackRepository.kt
  player/PlayerUiState.kt
  player/PlayerScreen.kt
  player/PlayerGestureOverlay.kt
  player/PlayerControls.kt
  player/EpisodeSheet.kt
  player/PlayerHttpDataSourceFactory.kt
  ui/AppTheme.kt
  ui/navigation/AppNavHost.kt
  ui/screens/setup/SetupScreen.kt
  ui/screens/home/HomeScreen.kt
  ui/screens/search/SearchScreen.kt
  ui/screens/detail/DetailScreen.kt
  ui/screens/sources/SourcesScreen.kt
  ui/screens/settings/SettingsScreen.kt
  ui/components/...
```

每个文件只承担一类职责，避免再次形成数千行 Activity。

### 8.3 依赖与版本约束

- JDK：17
- Gradle：8.13
- Android Gradle Plugin：8.13.2
- Kotlin / Compose Compiler Plugin：2.2.10
- `compileSdk = 36`
- `targetSdk = 36`
- `minSdk = 26`
- Compose BOM：2026.03.01（Compose UI 1.10.6）
- Navigation Compose：2.9.8
- Lifecycle Compose：2.10.0
- DataStore Preferences：1.3.0
- Media3：1.11.1（`media3-exoplayer`、`media3-exoplayer-hls`、`media3-ui`、`media3-datasource-okhttp`）
- OkHttp：5.3.2
- Coil Compose：3.3.0
- Kotlin Coroutines：1.10.2
- 测试：JUnit 4.13.2、OkHttp MockWebServer 5.3.2、Compose UI Test
- 版本通过 `gradle/libs.versions.toml` 集中管理。

选择较新的稳定依赖但避免 Compose 1.12+ 对 `compileSdk 37` 的新要求。

### 8.4 状态管理

- 每个屏幕使用 `ViewModel` + 不可变 `UiState`。
- 异步数据通过 `StateFlow` 暴露，Compose 使用 `collectAsStateWithLifecycle()`。
- 一次性事件（Toast、导航）通过 `Channel`/`SharedFlow` 发送，避免重复执行。
- ViewModel 不持有 Activity/View。
- `PlayerActivity` 的播放状态由 `Player.Listener` 和协程 ticker 汇入 `PlayerUiState`。

## 9. 数据与 API 设计

### 9.1 模型

核心模型：

```kotlin
data class AppStatus(
    val passwordRequired: Boolean,
    val verified: Boolean,
    val version: String,
    val defaultSources: List<SourceConfig>,
    val defaultSubscriptions: List<SubscriptionConfig>,
)

data class SourceConfig(
    val key: String = "",
    val name: String,
    val url: String,
    val detail: String = "",
    val isAdult: Boolean = false,
    val enabled: Boolean = true,
    val origins: Set<SourceOrigin> = setOf(SourceOrigin.MANUAL),
)

data class SearchItem(
    val sourceKey: String,
    val sourceName: String,
    val sourceUrl: String,
    val vodId: String,
    val name: String,
    val pic: String,
    val typeName: String,
    val year: String,
    val area: String,
    val remarks: String,
)

data class VideoInfo(
    val title: String,
    val cover: String,
    val description: String,
    val remarks: String,
    val year: String,
    val area: String,
    val actor: String,
)

data class VideoDetail(
    val episodes: List<String>,
    val info: VideoInfo,
)
```

### 9.2 错误模型

```kotlin
sealed interface ApiResult<out T> {
    data class Success<T>(val value: T) : ApiResult<T>
    data class HttpFailure(val code: Int, val message: String) : ApiResult<Nothing>
    data class NetworkFailure(val message: String) : ApiResult<Nothing>
    data class ParseFailure(val message: String) : ApiResult<Nothing>
}
```

- 401：触发重新登录状态，不显示原始堆栈。
- 429：显示服务端限流说明。
- 503：提示 VPS 未配置 `PASSWORD`。
- 404：提示资源或接口不存在。
- 超时/DNS/TLS：显示可恢复网络错误和重试按钮。
- 搜索部分源失败但其他源成功：正常展示结果，并在页头提示失败数量。

### 9.3 URL 与 Cookie

- 用户输入没有协议时默认补 `https://`。
- 保留合法的反向代理子路径；每次 API 请求使用 `baseUrl + /api/...`。
- 规范化时仅去掉末尾 `/`，不擅自删除路径。
- 登录成功后提取 `ltv_session=...`，只向用户配置的 LibreTV 基址同源 API 和 `/api/proxy` 携带 Cookie。
- 第三方视频 CDN 直连请求绝不携带 `ltv_session`，避免把站点会话泄露给视频源域名。
- 退出登录清除 Cookie 与服务端片源缓存，但默认保留本地观看历史；用户可在设置里单独清空历史。

### 9.4 片源来源

1. `/api/status.defaultSources`。
2. 对每个 `defaultSubscriptions[].url` 调用 `/api/source-list`，合并其 `sources`。
3. 用户在 SourcesScreen 手动添加的源。
4. 每个源保存 `origins: Set<SourceOrigin>`，来源可为 `SERVER_DEFAULT`、`SERVER_SUBSCRIPTION`、`MANUAL`，并以 `id = SHA-256(normalizedSourceUrl)` 作为稳定标识。
5. 刷新时删除已不存在的服务端来源标记，但保留手动来源；同一个 URL 的用户启停状态和自定义顺序优先保留。
6. 以规格化后的 URL 去重；若同一 URL 同时由服务端和手动配置出现，则合并来源集合；服务端条目决定名称和详情地址。
7. 若所有来源均为空，显示服务器配置说明，不静默失败。

## 10. 本地存储与安全

### 10.1 非敏感数据

Preferences DataStore 保存：

- 服务器 URL。
- 片源列表及启停状态。
- 自动连播、续播开关、续播阈值。
- 最近观看列表。

### 10.2 会话 Cookie

- 不保存密码。
- 使用 Android Keystore 生成仅本应用可用的 AES-GCM 密钥。
- Cookie 加密后以 Base64 保存到独立 DataStore key。
- 排除敏感 DataStore 文件的云备份和设备迁移（`data_extraction_rules.xml`）。
- 解密失败或密钥失效时清除会话并要求重新登录。
- 日志中禁止输出 Cookie、密码、完整播放 URL 的查询参数。

### 10.3 网络

- 只申请 `INTERNET` 和 `ACCESS_NETWORK_STATE`。
- 使用 HTTPS 时不覆盖系统证书验证。
- 允许用户输入 HTTP，但设置页和连接页显示“密码和视频请求可能被同网段窃听”。
- 第三方播放地址可以是 HTTP；这只影响视频内容本身，站点 Cookie 仍只发送给用户配置的 LibreTV 源站。
- 不忽略 TLS 错误。

## 11. 播放器设计

### 11.1 Media3 初始化

- `ExoPlayer.Builder` + HLS 模块。
- 单集模式：每次只加载当前播放地址；上一集、下一集由应用维护索引。
- 搜索结果的 `sourceUrl` 为空时，按 `sourceKey`/来源名称从当前启用的服务端片源中解析 `SourceConfig`，再请求详情。
- 使用 `PlayerView`，关闭内置控制器，由 Compose 提供控制层。
- 支持嵌入式/内嵌字幕以及 HLS 自适应码率；第一版不提供手动画质列表。
- `OkHttpDataSource.Factory` 统一附加：
  - 仅对 LibreTV 源站附加会话 Cookie。
  - 应用 User-Agent。
  - 合理连接/读取超时。
- 播放地址先直连；网络型播放错误时通过应用服务端 `/api/proxy?url=...` 重试一次。
- 代理 URL 同样携带会话 Cookie。

### 11.2 全屏和系统 UI

- PlayerActivity 使用沉浸式 `WindowInsetsControllerCompat`。
- 默认进入横屏；提供旋转按钮切换横竖屏。
- 不因旋转重建 Activity 或中断播放，声明必要的 `configChanges`。
- 播放期间添加 `FLAG_KEEP_SCREEN_ON`。
- Activity 进入后台但未进入 PiP 时暂停播放并保存进度；PiP 状态下不得因 `onStop` 暂停。
- 退出播放页恢复系统栏和正常旋转策略。

### 11.3 手势

- 单击：显示/隐藏控制层。
- 双击左侧/右侧：快退/快进 10 秒，中央显示目标时间。
- 横向拖动：以总时长比例映射 seek，拖动结束才 commit。
- 左侧纵向拖动：调整当前窗口亮度。
- 右侧纵向拖动：调整媒体音量。
- 长按：临时 2.0x；松开恢复用户选择的倍速。
- 手势命中检测避开顶部/底部控制按钮。
- 错误或剧集面板打开时不触发播放手势。

### 11.4 控制层

- 自动隐藏：播放中 3 秒无操作后隐藏；暂停时保持显示。
- 进度条显示已缓冲与已播放区域。
- 倍速和画面比例使用底部选择面板。
- 剧集面板显示集数网格，当前集高亮。
- 错误状态提供“重试”“换下一集”“返回详情”。
- PiP 按钮在 API 26+ 可用；进入 PiP 时隐藏控制层。

### 11.5 续播和历史

- 以剧集播放 URL 的哈希作为续播 key。
- 已播放超过 5 秒才记录。
- 每 5 秒、暂停、切集、Activity 停止时保存。
- 距结尾 10 秒内不自动恢复，直接从头播放。
- 最近观看记录保存：标题、封面、来源配置、vodId、当前播放地址、剧集地址列表、当前集索引、最后进度、更新时间；最多保留 50 条。
- 点击最近观看时直接进入 PlayerActivity，使用已保存的剧集列表续播，不先请求详情；若保存的地址已失效，播放器提供“重新获取详情/返回搜索”出口。
- 第一版不做多设备同步。

## 12. 构建、签名与分发

- 新 GitHub 仓库：`cyj4215/LibreTV-Mobile`，公开。
- 本地开发目录继续使用当前工作区。
- GitHub Actions：
  1. 安装 JDK 17。
  2. 安装 Android SDK 36。
  3. 运行 `./gradlew testDebugUnitTest lint assembleRelease`。
  4. 上传签名 APK artifact。

CI 不要求启动 Android 模拟器；`androidTest` 作为可选本地验证任务保留。
- Release 签名：
  - 密钥文件不提交到 Git。
  - 本地生成一次并备份。
  - 通过 `ANDROID_KEYSTORE_BASE64`、`ANDROID_KEYSTORE_PASSWORD`、`ANDROID_KEY_ALIAS`、`ANDROID_KEY_PASSWORD` 注入 GitHub Actions Secrets。
  - 若 Secrets 尚未配置，CI 仍构建 debug APK 供首次验证。
- APK 命名包含 `libretv-mobile-<version>-<abi>.apk`；第一版可构建 universal APK，方便侧载。
- `README.md` 必须写明：
  - 非官方客户端。
  - 只连接用户自己的服务端。
  - 如何配置 GitHub Secrets、构建和安装 APK。
  - 不存储或分发影视内容。

## 13. 许可与合规

- 仓库代码使用 GPL-3.0。
- 保留 LibreTV 与 DpadTV 的署名和链接。
- 若复用 DpadTV 代码，在文件头或 `THIRD_PARTY_NOTICES.md` 明确标注来源、许可证和修改。
- 不使用 LibreTV/DpadTV 的名称、图标作为本项目品牌。
- 应用内提供隐私与许可证说明。

## 14. 测试策略

### 14.1 单元测试

- 基础 URL 规范化与校验。
- `status`、`search`、`detail`、`source-list` JSON 解析。
- SearchItem 到 SourceConfig 的转换。
- 搜索结果的按标题聚合与来源排序。
- 401/429/503/超时错误映射。
- Cookie 提取。
- 播放进度保存/恢复边界。
- 代理 URL 构造与直接播放失败后的回退决策。
- 时间格式化与 seek 手势目标时间计算。

### 14.2 MockWebServer 集成测试

- 登录请求体、Cookie 持久化和后续鉴权。
- 搜索请求使用正确来源列表。
- 详情请求对 source JSON 正确编码。
- 订阅解析合并去重。
- 服务端返回 malformed JSON 时不崩溃。

### 14.3 UI 测试

- 连接 → 登录 → 首页流程。
- 空片源提示与手动添加。
- 搜索结果 → 详情 → 剧集点击。
- 旋转、PiP 按钮在可用 API 级别上的可见性。
- 播放器错误状态和重试按钮。
- 自动化 UI 测试用 `androidTest` + Compose UI Test 编写；GitHub Actions 第一版只强制运行 JVM 单元测试、Lint 和 APK 构建，避免模拟器基础设施阻塞交付。UI 测试可在本地模拟器或真机手动执行。

### 14.4 手动真机验证

在 Redmi Turbo 4 Pro 上验证：

- HTTPS 域名登录和会话恢复。
- 至少一个多码率 HLS 和一个 MP4 直链。
- 全屏、横竖屏、PiP、系统栏恢复。
- 亮度/音量/进度手势与长按倍速。
- 切集、自动连播、续播。
- 直接播放失败时服务端代理回退。
- 弱网、DNS 失败、服务端 401。

若无法连接真机，至少通过 GitHub Actions 构建、单元测试、Lint 和可安装 APK 验证。

## 15. 实施阶段

### 阶段 1：可构建骨架

- 初始化仓库与 Android 工程。
- Compose 主题、导航、依赖版本目录。
- CI 构建空壳 APK。

### 阶段 2：认证与数据层

- URL 规范化、API 客户端、Cookie 加密存储。
- Setup/登录。
- 服务端片源与订阅解析。
- 单元测试与 MockWebServer 测试。

### 阶段 3：浏览链路

- 首页、搜索、结果聚合、详情、剧集、来源切换。
- 最近观看与历史入口。
- 首次完整导航闭环。

### 阶段 4：原生播放器

- PlayerActivity、Media3、全屏、控制层。
- 手势、倍速、画面比例、切集。
- 续播和自动连播。
- 代理回退与错误恢复。

### 阶段 5：质量与交付

- Lint、测试、无障碍与触控尺寸检查。
- GitHub Actions 签名 APK。
- README、许可证、隐私说明。
- 推送 GitHub 并创建首个可下载构建。

## 16. 验收标准

第一版完成必须同时满足：

1. 从空白安装启动，能输入用户自己的域名。
2. 能使用服务端密码登录，重启后无需再次输入密码。
3. 能显示服务端配置的片源；若没有片源，UI 给出可执行提示。
4. 能搜索、选择影片、切换来源、看到剧集。
5. 点击剧集进入原生全屏播放器并可播放 HLS。
6. 全屏、旋转、播放/暂停、拖动、±10 秒、倍速、画面比例、切集、续播、PiP 可用。
7. 网络中断和会话失效有明确、可恢复的错误提示。
8. 单元测试和 Lint 通过。
9. GitHub Actions 产出可安装 APK。
10. 仓库包含 GPL-3.0、第三方声明和非官方说明。

## 17. 已知风险与应对

- **服务器片源只存在浏览器 localStorage**
  - 原生客户端读不到。
  - 应对：优先使用 `/api/status` 的 `defaultSources/defaultSubscriptions`，并提供手动添加源。
- **第三方 CMS 流有防盗链、编码或地域限制**
  - 应对：直连失败后走 `/api/proxy`；仍失败则提示换源。
- **H.265 或异常编码在部分设备不可硬解**
  - 应对：显示明确解码错误，支持换源；Media3 自动选择可用解码器。
- **LibreTV API 发生版本变化**
  - 应对：集中 JSON 解析、版本显示、可诊断错误；保持与官方 API 文档和实现同步。
- **HTTP 域名泄露密码/会话**
  - 应对：默认 HTTPS，HTTP 明确警告。
- **后台会话与 PiP 生命周期复杂**
  - 应对：集中管理播放器生命周期，真机验证；必要时将 PiP 作为可降级功能。

## 18. 构建者保留项

以下细节留给实现计划决定，但不得改变已确认的产品行为：

- 具体 Compose 组件拆分和视觉样式细节。
- 是否使用 type-safe Navigation API。
- 图标资源的具体设计。
- 播放器控制层的精确动画时长。
- 单元测试的具体命名和 fixture 组织。
- 代理回退时对哪些 Media3 错误类型触发重试的精确白名单。
