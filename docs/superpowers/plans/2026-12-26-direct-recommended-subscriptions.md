# LibreTV Mobile 直连片源推荐订阅与剪贴板识别实现计划

- 日期：2026-12-26
- 设计规格：`docs/superpowers/specs/2026-12-26-direct-recommended-subscriptions-design.md`
- 基线：3.13.0（versionCode 20）；目标 3.14.0（versionCode 21）
- 执行方式：Hermes 编排/审查/验收，dsh（DeepSeek Harness）执行编码；每任务验收后提交。

环境：

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
```

## 任务总览

| # | 内容 | 主要文件 | 提交信息 |
|---|------|----------|----------|
| 1 | 推荐订阅常量与剪贴板分类器 + 单测 | `RecommendedDirectSubscriptions.kt`、`DirectClipboardClassifier.kt`、对应测试 | `feat: add recommended direct subscriptions and clipboard classifier` |
| 2 | UI：推荐订阅小节、剪贴板粘贴按钮、androidTest | `SourcesScreen.kt`、`SourcesScreenTest.kt` | `feat: add recommended subscriptions card and clipboard paste to sources UI` |
| 3 | 版本、文档与全量验证 | `app/build.gradle.kts`、`README.md`、`PRODUCT.md`、`AGENTS.md` | `docs: document recommended subscriptions and clipboard import; chore: bump version to 3.14.0` |

---

## 任务 1：推荐订阅常量与剪贴板分类器

目标：按规格 §4 新增数据与纯函数分类器，并补单测（规格 §7.1）。

步骤：

1. `data/direct/RecommendedDirectSubscriptions.kt`：按规格 §4.1 定义 `RecommendedDirectSubscription` 与 `RecommendedDirectSubscriptions.entries`（两条：LibreTV 双源合集 / LibreTV 可用源订阅，jsDelivr URL 与 note 文案逐字对齐）。
2. `data/direct/DirectClipboardClassifier.kt`：按规格 §4.2 实现 `DirectClipboardContent`（`SubscriptionUrl` / `ConfigJson`）与 `classify(raw: String?)`，规则顺序见规格。
3. 测试：
   - `DirectClipboardClassifierTest.kt`：覆盖规格 §7.1 全部情形。
   - `RecommendedDirectSubscriptionsTest.kt`：2 条、id/url 不重复、URL 均为 `https://cdn.jsdelivr.net/gh/` 开头。

验收：

- `./gradlew testDebugUnitTest` 通过；未改 UI 与仓库逻辑；不引入新依赖。

---

## 任务 2：UI（推荐订阅小节 + 剪贴板粘贴）

目标：按规格 §5 修改 `SourcesScreen.kt` 与 androidTest；不新增 ViewModel 方法（复用现有 `addDirectSubscription(url)`）。

步骤：

1. `SourcesScreen.kt`
   - `SourcesRoute`：给 `SourcesScreen` 传 `onAddRecommendedSubscription = { url -> viewModel.addDirectSubscription(url) }`。
   - `SourcesScreen` 新增参数 `onAddRecommendedSubscription: (String) -> Unit = {}`（放现有回调末尾）。
   - `DirectHeaderCard`：新增推荐订阅小节（规格 §5.1 精确文案与状态：`推荐订阅`、`由第三方社区维护，与 LibreTV Mobile 无关；可用性随时间变化。`、每条 `name`/`note`/按钮 `添加订阅` / 已存在（按 `DirectSubscription.normalizeUrl` 比较）→ `已添加` 禁用 / `busy` → 禁用且 `处理中…`）。新增回调参数 `onAddRecommendedSubscription` 并透传。
   - `DirectImportDialog`：按规格 §5.2 在 chips 下方加 `从剪贴板粘贴` TextButton；用 `LocalContext.current.getSystemService(ClipboardManager::class.java)` 读取 `primaryClip` 文本；空/空白 → error `剪贴板没有可粘贴的内容`；`DirectClipboardClassifier.classify` 的 `SubscriptionUrl` → mode=1 + urlText；`ConfigJson` → mode=0 + jsonText；`null`/异常 → error `剪贴板内容不是订阅链接或配置 JSON`；不自动提交；弹窗其余文案不动。
2. androidTest `SourcesScreenTest`：按规格 §7.2 补推荐订阅小节显示、点击回调、已添加禁用态、弹窗含「从剪贴板粘贴」按钮的用例；保证 `./gradlew :app:compileDebugAndroidTestKotlin` 通过。

验收：

- `./gradlew testDebugUnitTest lint assembleDebug :app:compileDebugAndroidTestKotlin` 通过；不改数据层与解析逻辑。

---

## 任务 3：版本、文档与全量验证

目标：版本升级到 3.14.0（versionCode 21），按规格 §6 更新文档并全量验证（规格 §7.3）。

步骤：

1. `app/build.gradle.kts`：`versionCode = 21`、`versionName = "3.14.0"`。
2. `README.md`：标题 3.14.0；开头 3.14.0 段落（推荐订阅一键添加 + 剪贴板识别）；「直连片源（3.13.0）」小节更新（推荐订阅仅内置第三方订阅链接、jsDelivr、第三方维护免责声明、已添加禁用；剪贴板粘贴识别规则）；文档链接加入新 spec/plan；验证状态数字按实测更新。
3. `PRODUCT.md`：直连片源能力补推荐订阅与剪贴板识别；约束/明确不做中「不内置或分发源配置」按规格 §2.6 修订；Operating Context 补推荐链接说明；待真机验证项补推荐订阅与剪贴板粘贴。
4. `AGENTS.md`：直连片源协议行补推荐订阅（仅第三方订阅链接，jsDelivr）与剪贴板识别（只读当前剪贴板一次、不落盘/不自动提交）；验证条目补分类器与推荐订阅覆盖点。
5. 全量验证（如实报告）：

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
./gradlew testDebugUnitTest lint assembleDebug :app:compileDebugAndroidTestKotlin
```

验收：

- 命令通过；README 测试计数与实际一致；不改行为代码。

---

## 风险与注意点

- 推荐 URL 使用 jsDelivr 镜像（国内可达；缓存约 12 小时），不要换成 raw.githubusercontent。
- 已添加判断用 `DirectSubscription.normalizeUrl` 规范化后比较，避免尾斜杠差异导致重复。
- 剪贴板读取仅发生在用户点击按钮时；不得后台监听或持久化剪贴板内容。
- 不改变现有订阅导入/解析/直播源行为与文案；core 测试保持通过。
