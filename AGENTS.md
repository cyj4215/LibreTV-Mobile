# LibreTV Android 项目规则

本文件补充全局 Codex 规则，只写本项目不看就会做错的事。与全局规则冲突时，以本文件为准。

## 事实源

- 产品范围、接口、取舍：`docs/superpowers/specs/2026-12-07-libretv-mobile-design.md`；番剧专区见 `docs/superpowers/specs/2026-12-24-anime-zone-design.md` 与 `docs/superpowers/specs/2026-12-24-anime-zone-browse-design.md`（后者修订数据通道与分类浏览）；直连片源见 `docs/superpowers/specs/2026-12-25-libretv-direct-sources-design.md` 与 `docs/superpowers/specs/2026-12-26-libretv-direct-sources-phase2-design.md`（二期：TVBOX / 接口目录 / liveSources）；推荐订阅与剪贴板识别见 `docs/superpowers/specs/2026-12-26-direct-recommended-subscriptions-design.md`。
- 产品定位与长期原则：`PRODUCT.md`；视觉与组件规范：`DESIGN.md`（frontmatter token 为规范值）。
- 代码结构、构建命令以仓库实际文件为准；新增或变更命令后同步更新本文件。

## 技术方向

- 原生 Android 客户端：Kotlin + Jetpack Compose + Media3/ExoPlayer。
- 播放器使用原生 Media3；WebView 只用于必要的网页兼容场景，不作为主播放器。
- 数据仅保存在本机；第一版不引入多用户、云同步、离线下载、投屏、弹幕等非目标功能。

## 接口与安全

- 先核对 LibreTV API 的实际请求和响应，再实现 UI；重点覆盖 `/api/status`、`/api/auth`、`/api/search`、`/api/detail`、`/api/source-list`。
- 番剧资料由客户端直连 Bangumi 公开只读接口（`https://api.bgm.tv`）：`GET /calendar`、`GET /v0/subjects/{id}`、`POST /v0/search/subjects`（分类/标签浏览）。请求带应用 UA `LibreTVMobile/<versionName> (Android; unofficial LibreTV client)`，**不发送 Cookie、账号、站点地址或设备标识**；不登录 Bangumi、不改上游服务端。分类筛选不要改用 `GET /v0/subjects` 的 `tag` 参数（实测被忽略，只有 `cat` 生效）；上游 `/api/proxy` 只有 GET，无法转发 POST，所以番剧不走代理（`/api/proxy` 仍用于封面与播放回退）。内容检索、账号与会话仍只走用户自己的服务端。
- 搜索请求要为没有 `key` 的订阅源/手动源补稳定本地 key，并把失败项映射回来源名（`sourceKey` 还原为来源原 key）；否则失败源会显示“未知来源”且无法只重试失败源。找片源复用现有 `/api/search`，按“中文名（缺则原名）→ 原名 → 一个中文别名”最多 3 个词，先中后补，自动搜索不写入最近搜索。
- 直连片源（`data/direct/`）：允许用户粘贴或订阅 LibreTV-SourceList JSON（`{sources,liveSources}`/裸数组/旧 `api_site` 对象）、TVBOX JSON（`{sites,lives}`）与接口目录裸数组（`[{name,baseUrl,enabled}]`）并由客户端直连苹果 CMS；格式识别顺序对齐 LibreTV 服务端 `parseSubscriptionPayload`（TVBOX → 接口目录 → 混用 `baseUrl`/`url` 报错 → LibreTV-SourceList）。只导入客户端可用的条目：点播仅收 TVBOX `type=1` 或命中 CMS 特征的 `type` 缺失/0/4 条目，直播仅收 M3U；跳过原因分类与中文标签对齐 `tvbox-parser.ts`（Spider 引擎 / XML 接口 / 不支持搜索 / 非 M3U 直播 / 已停用，另有无效地址计数），原因明细顺序固定；去重后上限点播 100、直播 50，超出计截断。请求 `GET {base}?ac=videolist&wd={词}&pg={页}`（搜索，保留 base 原有 query，最多 5 页，增量页并发）、`GET {base}?ac=videolist&ids={vodId}`（详情，无剧集/解析失败回退 `{origin}/index.php/vod/detail/id/{id}.html`）、`GET {base}?ac=videolist&wd=test`（源测试）、订阅拉取。独立 OkHttp 客户端：Chrome UA + `Accept: application/json`（详情页 HTML 用 `text/html`），**绝不带 Cookie / `ltv_session` / Authorization**，不忽略 TLS；单请求 8s、单源总死线 10s、并发 4、测试 6s、订阅 8s。`liveSources` 与 TVBOX `lives` 导入到本机直播源列表：来源 `SourceOrigin.DIRECT`，记录 `subscriptionUrl` 归属；与既有直播源同 URL 经 `LiveSourceMerger` 合并并保留启停/顺序/EPG；直播源页直连来源仅提供“删除”（`LiveRepository.deleteDirectSource`，共享来源只剥离 DIRECT）；直播播放仍走服务端 `/api/live/playlist`。直连源不内置、不分发源配置（推荐订阅仅允许内置 2 条第三方社区维护的订阅链接、jsDelivr 镜像，`RecommendedDirectSubscriptions`，不含源配置；点击走现有 `addDirectSubscription(url)`，同 URL 已添加则禁用）；不抓取资源站目录页，仅详情接口无剧集时回退用户指定源的详情页；不运行 TVBOX Spider/XML/单仓 JSON/txt 直播，不做 TVBOX 配置导出。导入弹窗的「从剪贴板粘贴」点击时只读当前剪贴板一次（`DirectClipboardClassifier` 归类为订阅链接或配置 JSON，仅填入对应标签页，不落盘、不自动提交，不读剪贴板历史）；搜索时含 `DIRECT` 的源不进服务端 `/api/search`，由手机直连；订阅元数据存本机 `directSubscriptions`，登出/切换服务器（`persistConnected(resetSources = true)`）保留直连点播源与直连直播源（`clearServerConfig()` 会清空 `LIVE_SOURCES`，须在清除后显式写回）。
- 密码、`ltv_session`、cookie、token 不写日志、不提交、不放进错误信息。
- 网络错误、会话失效、空结果、片源失败都要有明确 UI 状态和重试路径。

## 验证

- 使用仓库的 Gradle wrapper；提交前至少运行：`./gradlew testDebugUnitTest lint assembleDebug`；发布前运行 `assembleRelease` 并验证 APK 签名。
- 本机默认 `java` 是 JDK 11，会直接构建失败；跑 Gradle 前先 `export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home`（或同名 JDK 17）。
- 每个功能至少验证：正常路径、网络失败、会话失效、空结果或无片源。
- 番剧专区改动需验证：资料解析缺字段兜底、Bangumi 直连失败可重试、分类页切类型/分页/刷新失败保留旧数据、找片源自动补搜与失败源重试、旧 `BANGUMI` 偏好/旧导出迁移；并运行 `./gradlew :app:compileDebugAndroidTestKotlin` 保证 UI 测试源码可编译（无设备时 UI 测试不执行）。
- 直连片源改动需验证：配置解析三形态与上限、TVBOX `sites`/`lives` 与接口目录规则（`type`/`searchable`/Spider/CMS 特征/`enabled:false`/混用 `baseUrl` 与 `url` 报错/上限 100·50 截断/跳过原因统计与样本）、`liveSources` 与 TVBOX `lives` 导入、CMS 搜索/详情/详情页回退解析、无 Cookie/超时/并发与失败矩阵（401 不掩盖、服务端失败+直连成功、直连失败合成、双失败）、订阅刷新保留启停/顺序与共享 origin 清理、直播源导入/合并/删除/登出与重连保留（`DIRECT` origin 与 `subscriptionUrl`）、导出导入含 `subscriptionUrl`/`DIRECT` 直播源与旧导出兼容、导入弹窗验证与 HTTP 警示、`DirectClipboardClassifier` 分类（http(s) 订阅链接含大小写 scheme/空白/`\uFEFF`、`{`/`[` JSON、空/null/多行/带说明文本与非 http(s) 归 null）与 `RecommendedDirectSubscriptions`（2 条、id/url 不重复、jsDelivr 前缀与文案）、推荐订阅已添加禁用与 busy 态、剪贴板粘贴不自动提交；UI 测试源码需通过 `./gradlew :app:compileDebugAndroidTestKotlin` 编译（含直播源页直连纸签与删除确认文案、推荐订阅小节与剪贴板按钮；不要求在模拟器或真机执行）。
- 修改播放器后验证 HLS、MP4、续播、切集、全屏/PiP 和代理重试。
- 不能本地运行时，说明原因并列出 CI 应执行的命令。

## 许可

- 仓库使用 GPL-3.0；复用第三方代码时保留版权、来源和许可证说明。

## graphify

This project has a knowledge graph at graphify-out/ with god nodes, community structure, and cross-file relationships.

When the user types `/graphify`, invoke the `skill` tool with `skill: "graphify"` before doing anything else.

Rules:
- ALWAYS read graphify-out/GRAPH_REPORT.md before reading any source files, running grep/glob searches, or answering codebase questions. The graph is your primary map of the codebase.
- IF graphify-out/wiki/index.md EXISTS, navigate it instead of reading raw files
- For cross-module "how does X relate to Y" questions, prefer `graphify query "<question>"`, `graphify path "<A>" "<B>"`, or `graphify explain "<concept>"` over grep — these traverse the graph's EXTRACTED + INFERRED edges instead of scanning files
- After modifying code, run `graphify update .` to keep the graph current (AST-only, no API cost).
