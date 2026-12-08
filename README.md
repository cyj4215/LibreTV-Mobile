# LibreTV Mobile 3.2.0

**非官方**的 LibreTV 原生 Android 客户端，用来连接你自建的 LibreTV 服务端。

3.2.0 重排了发现页和「我的」：发现页换成顶部 16:9 轮播 + 两列海报网格并去掉搜索框，播放历史、继续观看和片单收进「我的」，滑不到底的问题随之消失。

LibreTV Mobile 不提供、不存储、不分发任何影视内容。它只访问用户自行部署和授权的服务端，并通过 Android 原生界面与 Media3 播放器呈现服务端返回的资源。

## 2.1 功能

### 纸上影单界面

- 默认使用纸白/黑色文字/细线的“纸上影单”视觉，适合浏览影单、剧集和直播节目表。
- 播放器区域保持全黑影院模式，与内容页面形成明确的“阅读/观看”切换。
- 设置中可选择“纸上”“墨黑”或“跟随系统”主题。
- 发现、搜索、我的三个一级入口；直播入口默认关闭，可在“我的 → 底边栏”中开启；片源和直播源管理收在“我的”中。

### 发现与找片

- 首页支持豆瓣电影/剧集主题标签、剧集地区热门、五个豆瓣固定榜单和 Bangumi 每日放送。
- 剧集地区热门包含国产剧、日剧、韩剧、美剧、英剧和港剧；欧美热门以美剧、英剧分开呈现，避免使用无效的泛化 tag。
- 豆瓣热门每页 50 条，支持滚动自动加载、手动加载更多、失败重试和到底提示。
- 豆瓣固定榜单包含电影周榜、国产剧周榜、海外剧周榜、国内综艺和海外综艺。
- 推荐卡片的动作是“搜索片源”，不会把推荐条目伪装成已可播放资源。
- 点击卡片会带着标题进入搜索；没有已启用点播源时，搜索会显示配置引导，而不是发送空片源请求。
- 支持服务端默认推荐源与用户偏好，封面支持直连、代理和加载失败降级。

### 发现页与我的页

- 发现页顶部是 16:9 轮播（当前筛选结果的前 5 部，约 5 秒自动切换，可手动滑），下方是两列海报网格。
- 发现页不再有搜索框：搜索只从底部“搜索”入口进入，搜索页常驻搜索框并可点“搜索”按钮触发。
- 播放历史、继续观看和片单都在“我的”：继续观看横向快速续播，播放历史竖向列表可删单条、可清空；片源管理、直播源和设置也从这里进入。
- “我的”页底部有“底边栏”开关，控制是否在底边栏显示直播入口；默认关闭，关闭后直播不可进入，只保留发现、搜索和我的。
- 推荐条目只能按片名搜索片源（发现页写明了这一点）；服务端推荐接口不返回主演和年份，发现页只展示评分与影片类型。

### 点播播放

- Media3/ExoPlayer 原生优先，支持 HLS、MP4/M4V/MOV、WebM、Ogg、MPEG-TS、FLV 等 LibreTV 常见容器路径。
- 无扩展名地址会通过一次 `GET Range` 探测 HLS/渐进式媒体；HLS 解析失败时会尝试渐进式路径。
- 直连失败后可走 `/api/proxy` 重试；原生仍无法解码、容器不支持或代理失败时，显示“网页兼容播放”。
- 网页兼容播放只在原生失败状态出现，使用 LibreTV 同源的 `/watch` 页面；不会把 WebView 当普通播放器。
- 播放器支持进度、倍速、上一集/下一集、选集、自动连播、断点续播、画中画、横竖屏和亮度/音量手势。
- 画面比例包含：适应、裁切、拉伸、16:9、4:3、21:9、原始比例。
- 字幕不做；2.1 不包含字幕文件、字幕样式或字幕编辑。

### 3.0A 播放器手势与恢复（已发布，真机验收待补）

以下行为已实现并随 3.0A 发布，但当前环境没有 Android 设备，Redmi Turbo 4 Pro 真机验收仍未完成：

- 播放器手势统一到单一指针状态机：顶部系统手势安全区与多指触摸不消费事件；左/中/右双击分别为快退 10 秒、暂停/继续、快进 10 秒；左侧上下调亮度、右侧上下调音量、中间上下不响应；水平拖动调进度，长按中间临时 2x。
- 播放失败时按错误类型提供重试、代理重试、换源、换集/换台、重新登录和网页兼容播放；换源失败保留当前播放器，401 重新登录后回到原播放目标。

### 3.0B 片源健康与观看连续性

- 搜索失败时显示失败源名称、原因和“重试失败源”，重试只请求失败来源，不重复请求已成功的来源。
- 片源管理支持手动测试连接、查看最近失败类别和时间、编辑/删除手动源；服务端来源只允许停用，不直接删除。
- 片源健康状态（未知/可用/最近失败/不可用）只保存在本机，不做后台轮询。
- 最近搜索最多保存 10 条，支持单条删除和清空。
- 本地片单支持想看/在看/看完；继续观看进度和片单入口在“我的”。
- 继续观看只显示已播放超过 5 秒且未接近片尾的条目，点击后恢复对应剧集和进度。
- 直播 EPG 只对可见频道懒加载，单个频道 EPG 失败不阻塞点击播放。

### 3.0C 诊断、更新与本地迁移

- 设置页显示 `/api/status` 返回的真实服务端版本和 API 能力摘要，不再显示硬编码的兼容版本；清空观看记录已移到「我的」。
- “复制诊断信息”生成脱敏报告：App 版本、服务端 origin、服务端版本、能力布尔值、片源数量、错误类别和 HTTP 状态（错误类别/状态暂无记录时显示“无”）；不包含密码、Cookie、完整播放 URL、查询 token、历史标题或片名。
- “检查更新”通过 GitHub Release API 判断是否有新版本，只打开 Release 页面，不自动下载或安装；失败只影响更新卡片。
- 本地数据可导出/导入片源、直播源、历史（含播放地址）、片单、播放设置、主题、底边栏偏好和续播进度；导出前提示片源 URL 可能含第三方 token 且历史含播放地址，导入前提示覆盖本机数据，导入失败不写入。

### 直播

- 从服务端下发的 M3U 和手动添加的直播源聚合频道，按 URL 去重。
- 支持频道分组、搜索、收藏、上次频道恢复和 EPG 当前/下一节目。
- 直播原生播放支持 HLS、HTTP-FLV 和渐进式直链；未知格式会先探测，再按直播代理重试。
- 直连失败后可走 `/api/live/stream`；直播不使用 VOD 进度条、倍速或断点续播。
- 直播播放器内可直接换台；退出直播不影响 VOD 历史和续播。

## 兼容范围

当前客户端以 LibreSpark/LibreTV Next.js **2.24.3**（提交 `f1e98e9d0977bd135ac125c7cabe86ebdca89935`）为接口基线，实际服务端版本和 API 能力以设置页展示的 `/api/status` 返回为准：

- `GET /api/status`
- `POST /api/auth`
- `POST /api/search`
- `GET /api/detail`
- `GET /api/source-list`
- `GET /api/douban`
- `GET /api/bangumi/calendar`
- `GET /api/hot-list`
- `GET /api/live/playlist`
- `GET /api/live/epg`
- `GET /api/proxy`
- `GET /api/live/stream`

服务端不返回 2.0/2.1 所需字段时，发现和直播区域会降级，点播搜索与 1.0 路径仍然可用。

## 验证状态

### 已自动化覆盖

仓库内的 JVM 测试覆盖播放器手势纯策略、HTTP 401/403/404 错误映射、恢复动作选择、换源剧集索引与来源保留、待恢复播放目标的一次性消费，以及媒体路由/直连与代理回退规划；3.0B/3.0C 还覆盖搜索失败源解析、片源健康存储、失败源重试、最近搜索、片单、继续观看、EPG 懒加载策略、服务端 profile、诊断脱敏、数据编解码、导入校验和版本比较。`app/src/androidTest` 中的 Compose UI 测试源码会参与编译，但当前环境没有 Android 设备或模拟器，因此这些 UI 测试未实际执行。

仓库验证命令：

```bash
./gradlew testDebugUnitTest lint assembleDebug
```

### 仍需 Redmi Turbo 4 Pro 真机验证

以下行为尚未在真机上证明通过，统一标记为 `PENDING — no connected device`：

- 竖屏/横屏从顶部左、中、右下拉通知栏，以及双指下拉和系统返回/Home 手势让位。
- 三区双击、亮度/音量纵向拖动、水平拖动进度和中间长按 2x 的实际触控体验。
- HLS、MP4、FLV 解码，直连失败后的代理重试，以及网页兼容播放返回原生播放器。
- 401 重新登录回到原播放目标、换源失败保留当前播放器。
- PiP、旋转、切集、自动连播、续播，以及直播重连、换台和 EPG 懒加载。

完整执行步骤和失败记录模板见 [`docs/superpowers/plans/2026-12-08-libretv-mobile-3.0a-device-checklist.md`](docs/superpowers/plans/2026-12-08-libretv-mobile-3.0a-device-checklist.md)。

## 安装

从本仓库的 GitHub Actions 构建产物下载 APK，或使用 Android 设备侧载：

```bash
adb install -r app-debug.apk
```

首次启动填写你的 LibreTV 地址，例如：

```text
https://tv.example.com
```

如果服务端设置了 `PASSWORD`，输入密码即可。公网访问必须使用 HTTPS；HTTP 仅建议用于可信局域网，密码和会话可能被同网络监听。

## 片源与直播源

客户端优先读取服务端环境变量：

```yaml
environment:
  - PASSWORD=your-password
  - DEFAULT_SOURCES=[{"name":"示例源","url":"https://example.com/api.php/provide/vod"}]
  - DEFAULT_SUBSCRIPTIONS=["https://example.com/sources.json"]
```

如果首页显示“服务器没有下发片源”，可以：

1. 在 VPS 上配置 `DEFAULT_SOURCES` 或 `DEFAULT_SUBSCRIPTIONS`。
2. 在 App 的“我的 → 片源管理”中手动添加 Apple CMS 接口，例如 `https://example.com/api.php/provide/vod`。
3. 刷新片源列表。

直播源可在“我的 → 直播源”中添加 M3U 地址、启停和刷新。网页浏览器的 localStorage 配置不会自动同步到原生客户端，因为客户端无法读取浏览器本地存储。

## 构建

要求：

- JDK 17
- Android SDK 36
- Gradle wrapper 8.13

```bash
./gradlew testDebugUnitTest lint assembleDebug
```

Debug APK：

```text
app/build/outputs/apk/debug/app-debug.apk
```

签名 Release APK 需要四个环境变量：

```text
ANDROID_KEYSTORE_FILE
ANDROID_KEYSTORE_PASSWORD
ANDROID_KEY_ALIAS
ANDROID_KEY_PASSWORD
```

生成一次本地签名材料：

```bash
./scripts/generate-signing-key.sh
```

脚本生成 `.signing/libretv-mobile-release.p12` 和 `.signing/signing.properties`，两者都被 `.gitignore` 排除。请将它们备份到仓库之外。

GitHub Actions 使用以下 Secrets：

```text
ANDROID_KEYSTORE_BASE64
ANDROID_KEYSTORE_PASSWORD
ANDROID_KEY_ALIAS
ANDROID_KEY_PASSWORD
```

配置 Secrets 后，`.github/workflows/android.yml` 会构建签名 Release APK；没有 Secrets 时回退为 Debug APK。

## 隐私

- 密码只用于登录请求，不写入磁盘。
- 登录会话 Cookie 使用 Android Keystore AES-GCM 加密。
- 会话 DataStore 被排除在云备份和设备迁移之外。
- 服务端地址、片源、直播源、观看历史、播放进度、片源健康、最近搜索和片单保存在应用私有目录。
- 诊断报告只包含版本、origin、能力布尔值、数量和错误类别，不包含密码、Cookie、完整播放 URL、查询 token、历史标题或片名。
- 导出文件不包含密码和会话 Cookie；片源 URL 可能含第三方 token，导出确认框会明确提示。
- 站点 Cookie 只发送到用户配置的 LibreTV 源站，不发送给第三方视频/图片 CDN。
- 网页兼容播放只允许同源 LibreTV 页面，并为它设置同源 Cookie；禁用第三方 Cookie。
- 不包含统计、广告或遥测 SDK。
- 全量数据仅保存在本机；不包含多用户、云同步、离线下载、投屏、弹幕或字幕功能。

## 已知限制

- 原生播放仍受 Android 设备解码器限制；H.265、AV1、特殊 DRM 或浏览器专有行为可能需要网页兼容播放。
- FLV 主要覆盖 H.264；其他编码是否能播取决于设备与网页播放器。
- 代理和网页兜底依赖你的 LibreTV 服务端接口与网页部署可用。
- 第三方片源可能因防盗链、地区限制、源站失效或频道鉴权而无法播放。
- 直播 EPG 失败只影响节目信息，不阻塞频道播放。
- WebView 兜底不是普通播放路径；进入前会保留原生播放器状态，返回后继续使用原生 Media3。
- 自动化 JVM 测试和 Compose UI 测试源码编译不等于真机验收；当前环境没有连接 Android 设备，通知栏手势、HLS/MP4/FLV、弱网代理、PiP、旋转、会话失效和直播流程仍需按真机清单在 Redmi Turbo 4 Pro 上验证。
- 更新检查只打开 GitHub Release 页面，不提供应用内下载或静默安装。
- 3.0C 设置页新增入口较多，320dp 窄屏和大字体下的实际滚动与截断仍需真机确认。

## 许可与致谢

本项目代码以 GPL-3.0 授权，完整条款见 `LICENSE`，依赖声明见 `THIRD_PARTY_NOTICES.md`。

致谢：

- [LibreSpark/LibreTV](https://github.com/LibreSpark/LibreTV) — 服务端与接口设计。
- [AresCNZJ/DpadTV](https://github.com/AresCNZJ/DpadTV) — GPL-3.0 Android 参考实现，用于验证 API 契约与播放器兜底策略。

本项目与 LibreSpark、LibreTV 官方无隶属关系。
