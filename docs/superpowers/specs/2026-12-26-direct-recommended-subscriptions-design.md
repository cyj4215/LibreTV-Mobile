# LibreTV Mobile 直连片源推荐订阅与剪贴板识别设计

- 日期：2026-12-26
- 状态：设计已确认，待实施
- 版本：3.14.0（versionCode 21）
- 前置：`docs/superpowers/specs/2026-12-26-libretv-direct-sources-phase2-design.md`（3.13.0）

## 1. 背景与目标

直连片源二期已支持粘贴 LibreTV / TVBOX / 接口目录 JSON 与订阅链接（`liveSources` 一并导入）。用户希望常用社区源「开箱即用、方便直接添加」，但**不把任何源配置打进 APK**：

- 在「直连片源」卡片内置**推荐订阅**：仅包含 2 条由第三方社区维护的 LibreTV-SourceList 订阅链接（jsDelivr 镜像），用户点一下「添加订阅」走现有订阅导入流程；源清单由社区仓库维护更新，App 不内置任何点播/直播源地址。
- 导入弹窗增加「从剪贴板粘贴」：自动识别剪贴板文本是订阅 URL 还是配置 JSON，填入对应标签页。
- 同步修订项目文档中「不内置或分发源配置」的表述：允许内置第三方订阅链接入口（仍不内置源配置本身）。

## 2. 产品决策

1. **推荐的是订阅入口，不是源配置**：APK 只含 2 条社区订阅 URL（jsDelivr），不包含任何 CMS 接口/直播源地址；源内容与可用性由社区仓库负责。
2. **必须显式点击**：不自动添加、不在首次启动时提示；已添加过的同 URL 订阅显示「已添加」并禁用，防止重复添加。
3. **复用现有订阅流程**：点击「添加订阅」调用现有 `addDirectSubscription(url)`（8s 拉取、解析三格式、去重合并、摘要与失败警告、订阅列表刷新），不新增网络路径。
4. **明确免责声明**：推荐订阅区标题下固定展示「由第三方社区维护，与 LibreTV Mobile 无关；可用性随时间变化。」；README / PRODUCT 同步说明。
5. **剪贴板只做识别与填入**：不自动提交导入；识别失败给明确提示；不读取剪贴板历史、不保存剪贴板内容。
6. **原则修订**：`PRODUCT.md` 与 `AGENTS.md` 的「不内置或分发源配置」改为「不内置、不分发源配置（可内置少量第三方社区订阅链接作为推荐入口，不含源配置本身）」。

## 3. 非目标（本版）

- 不内置任何源配置 JSON 快照（assets/raw 均不放源列表）。
- 不做远端动态推荐列表（需服务端/托管，后续可议）；不扫描二维码。
- 不改解析器、CMS 请求、播放/代理、直播源合并与生命周期逻辑。
- 不做剪贴板历史、不做后台监听剪贴板。

## 4. 数据与分类器

### 4.1 RecommendedDirectSubscriptions（新文件 `data/direct/RecommendedDirectSubscriptions.kt`）

```kotlin
data class RecommendedDirectSubscription(
    val id: String,
    val name: String,
    val url: String,
    val note: String,
)

object RecommendedDirectSubscriptions {
    val entries: List<RecommendedDirectSubscription> = listOf(
        RecommendedDirectSubscription(
            id = "libretv-dual-sources",
            name = "LibreTV 双源合集",
            url = "https://cdn.jsdelivr.net/gh/haojun19980728-prog/libretv-source-list@main/libretv-sources.json",
            note = "约 41 个点播源 + 2 个直播源 · 第三方社区维护",
        ),
        RecommendedDirectSubscription(
            id = "libretv-available",
            name = "LibreTV 可用源订阅",
            url = "https://cdn.jsdelivr.net/gh/rss1126/libretv-sources@main/libretv-sources.json",
            note = "约 39 个点播源 + 8 个直播源 · 第三方社区维护",
        ),
    )
}
```

- 两条 URL 均已实测 jsDelivr 200 可拉取（41+2 / 39+8），使用 jsDelivr 镜像以规避 raw.githubusercontent 国内不可达。
- 常量保持 `val` 列表；`id` 仅用于 Compose key 与测试。

### 4.2 DirectClipboardClassifier（新文件 `data/direct/DirectClipboardClassifier.kt`，纯 Kotlin 可单测）

```kotlin
sealed interface DirectClipboardContent {
    data class SubscriptionUrl(val url: String) : DirectClipboardContent
    data class ConfigJson(val json: String) : DirectClipboardContent
}

object DirectClipboardClassifier {
    fun classify(raw: String?): DirectClipboardContent?
}
```

规则（顺序执行）：

1. `raw == null` → `null`；`trim()` 并去掉开头 `\uFEFF` 后为空 → `null`。
2. 清理后首字符为 `{` 或 `[` → `ConfigJson(清理后文本)`（不在此处校验 JSON 合法性，交给导入解析器报错）。
3. 清理后整体是一条约 http(s) 链接（不区分大小写 `^https?://\S+$`，中间无空白）→ `SubscriptionUrl(清理后文本)`。
4. 其他（含空白分隔的多段文本、非 URL 文本）→ `null`。

## 5. UI

### 5.1 直连片源卡片（`SourcesScreen.kt` 的 `DirectHeaderCard`）

在「导入配置」按钮之后、现有订阅列表之前新增「推荐订阅」小节：

- 小节标题：`推荐订阅`
- 固定说明：`由第三方社区维护，与 LibreTV Mobile 无关；可用性随时间变化。`
- 每条推荐（`RecommendedDirectSubscriptions.entries`，Compose key 用 `id`）：
  - 名称（titleSmall）+ 说明 `note`（bodySmall，onSurfaceVariant）
  - 右侧按钮（PaperButton 或 TextButton，样式与卡片一致）：
    - 该条 `url` 已在 `directSubscriptions` 中（按 `DirectSubscription.normalizeUrl` 规范化后比较）→ 禁用，文案 `已添加`
    - 否则可用，文案 `添加订阅`；卡片 `busy` 时全部禁用并显示 `处理中…`
  - 点击 → 调用新增回调 `onAddRecommendedSubscription(url: String)`；`SourcesRoute` 映射到 `{ url -> viewModel.addDirectSubscription(url) }`（走现有拉取/摘要/警告路径）。
- `SourcesScreen` 新增参数 `onAddRecommendedSubscription: (String) -> Unit = {}`（附加在现有回调之后，保持默认值以兼容既有测试调用）。

### 5.2 导入弹窗（`DirectImportDialog`）

- 在标签 chips 下方、输入框上方新增 `TextButton`：`从剪贴板粘贴`（提交中禁用）。
- 点击行为：
  - 通过 Android `ClipboardManager`（`LocalContext.current.getSystemService`）读取当前主剪贴板文本；无文本/空白 → `error = "剪贴板没有可粘贴的内容"`。
  - `DirectClipboardClassifier.classify(text)`：
    - `SubscriptionUrl` → 切到「订阅链接」标签（mode = 1）、`urlText = url`、清空 error；
    - `ConfigJson` → 切到「粘贴 JSON」标签（mode = 0）、`jsonText = json`、清空 error；
    - `null` → `error = "剪贴板内容不是订阅链接或配置 JSON"`。
  - 读取剪贴板/分类异常（SecurityException 等）→ 同 `null` 的提示。
- 不自动提交；用户仍需点「导入」/「添加」确认。
- 弹窗内现有占位符、label、空校验文案保持不变。

## 6. 文档与版本

- `app/build.gradle.kts`：`versionCode = 21`、`versionName = "3.14.0"`。
- `README.md`：标题改 3.14.0；开头新增 3.14.0 段落（推荐订阅 + 剪贴板识别）；「直连片源」小节补两点；文档链接加入新 spec/plan；验证状态数字按实测更新。
- `PRODUCT.md`：直连片源能力补推荐订阅与剪贴板识别；约束/明确不做中的「不内置或分发源配置」按 §2.6 修订；Operating Context 补推荐订阅链接说明（仅链接、第三方维护）；待真机验证项补推荐订阅添加与剪贴板粘贴。
- `AGENTS.md`：直连片源协议行补「推荐订阅仅内置第三方订阅链接（jsDelivr），不含源配置」「剪贴板识别只读当前剪贴板一次、不落盘」；验证条目补推荐订阅与剪贴板分类器覆盖点。
- 新文档：本 spec 与对应 plan。

## 7. 测试与验收

### 7.1 JVM 单测

- `DirectClipboardClassifierTest`（新文件）：
  - https/http 订阅 URL（含大小写 scheme、前后空白、`\uFEFF`）→ `SubscriptionUrl`；
  - `{...}` 与 `[...]` JSON（含前后空白/换行）→ `ConfigJson`；
  - 空、null、纯文本、URL 后带空格与说明文字、多行文本 → `null`；
  - 非 http(s) 链接（`ftp://`、`www.example.com`）→ `null`。
- `RecommendedDirectSubscriptions` 简单断言（可放在同文件或新测试）：2 条、id/url 不重复、url 均为 `https://cdn.jsdelivr.net/gh/` 开头。
- 其它已有测试保持通过（ViewModel/Repository 行为不变）。

### 7.2 UI 测试（androidTest，仅编译验证）

- `SourcesScreenTest`：
  - 卡片显示「推荐订阅」标题、说明文字与 2 条推荐（名称/说明/按钮）；
  - 点击某条「添加订阅」触发 `onAddRecommendedSubscription` 并回传对应 URL；
  - `directSubscriptions` 含对应 URL 时按钮为「已添加」且禁用；
  - 弹窗含「从剪贴板粘贴」按钮。
- 按项目约定 UI 测试只要求 `./gradlew :app:compileDebugAndroidTestKotlin` 编译通过（不执行设备 UI 测试）。

### 7.3 构建与验证命令

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
./gradlew testDebugUnitTest lint assembleDebug :app:compileDebugAndroidTestKotlin
```

UI 测试只做编译验证，不执行设备 UI 测试。

- 真机待验收（README 验证状态）：推荐订阅一键添加（jsDelivr 实际拉取与摘要）、已添加禁用态、剪贴板粘贴两种识别与提示、失败重试路径。
