# LibreTV Android 项目规则

本文件补充全局 Codex 规则，只写本项目不看就会做错的事。与全局规则冲突时，以本文件为准。

## 事实源

- 产品范围、接口、取舍：`docs/superpowers/specs/2026-12-07-libretv-mobile-design.md`。
- 产品定位与长期原则：`PRODUCT.md`；视觉与组件规范：`DESIGN.md`（frontmatter token 为规范值）。
- 代码结构、构建命令以仓库实际文件为准；新增或变更命令后同步更新本文件。

## 技术方向

- 原生 Android 客户端：Kotlin + Jetpack Compose + Media3/ExoPlayer。
- 播放器使用原生 Media3；WebView 只用于必要的网页兼容场景，不作为主播放器。
- 数据仅保存在本机；第一版不引入多用户、云同步、离线下载、投屏、弹幕等非目标功能。

## 接口与安全

- 先核对 LibreTV API 的实际请求和响应，再实现 UI；重点覆盖 `/api/status`、`/api/auth`、`/api/search`、`/api/detail`、`/api/source-list`。
- 密码、`ltv_session`、cookie、token 不写日志、不提交、不放进错误信息。
- 网络错误、会话失效、空结果、片源失败都要有明确 UI 状态和重试路径。

## 验证

- 使用仓库的 Gradle wrapper；提交前至少运行：`./gradlew testDebugUnitTest lint assembleDebug`；发布前运行 `assembleRelease` 并验证 APK 签名。
- 本机默认 `java` 是 JDK 11，会直接构建失败；跑 Gradle 前先 `export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home`（或同名 JDK 17）。
- 每个功能至少验证：正常路径、网络失败、会话失效、空结果或无片源。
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
