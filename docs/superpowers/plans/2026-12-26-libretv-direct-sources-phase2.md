# LibreTV Mobile 直连片源二期实现计划

- 日期：2026-12-26
- 设计规格：`docs/superpowers/specs/2026-12-26-libretv-direct-sources-phase2-design.md`
- 基线：3.12.0（versionCode 19）；目标 3.13.0（versionCode 20）
- 执行方式：Hermes 编排/审查/验收，dsh（DeepSeek Harness）执行编码；每个任务独立验收后提交。

环境：

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
```

## 任务总览

| # | 内容 | 主要文件 | 提交信息 |
|---|------|----------|----------|
| 1 | 解析器与模型：TVBOX / 接口目录 / liveSources、跳过统计、摘要文案 | `DirectModels.kt`、`DirectSourceListParser.kt`、`DirectSourceListParserTest.kt` 及编译受影响的调用点 | `feat: parse TVBOX, source-catalog and liveSources in direct imports` |
| 2 | 直播源模型：`subscriptionUrl`、`DIRECT` 合并语义 | `LiveModels.kt`、`LiveSourceCodec.kt`、`LiveSourceMerger.kt` + 测试 | `feat: add direct-origin live source merging` |
| 3 | 仓库层：直播源导入/订阅刷新/删除/登出/重连 | `LibreTvRepository.kt`、`LiveRepository.kt` + 测试 | `feat: persist direct live sources across import, subscriptions and logout` |
| 4 | UI 文案与直播源管理 | `SourcesScreen.kt`、`SourcesViewModel.kt`、`LiveSourcesScreen.kt`、`LiveSourcesViewModel.kt` + androidTest | `feat: surface live source imports and TVBOX/catalog copy in UI` |
| 5 | 版本、文档与全量验证 | `app/build.gradle.kts`、`README.md`、`PRODUCT.md`、`AGENTS.md` | `docs: document direct source phase 2; chore: bump version to 3.13.0` |

---

## 任务 1：解析器与模型

目标：按规格 §5 扩展 `DirectSourceListParser`，支持 TVBOX、接口目录与 `liveSources`，输出跳过原因统计；更新 `DirectModels` 与摘要文案；同步修正受影响的调用点，使整个模块可编译、现有测试全部通过。

步骤：

1. `DirectModels.kt`
   - 新增 `DirectImportFormat { LIBRETV, TVBOX, SOURCE_CATALOG }`、`DirectSkipReason { SPIDER, XML, UNSEARCHABLE, NON_M3U_LIVE, DISABLED }`（含中文标签，供错误明细与摘要复用）。
   - `DirectSourceList` 增加 `liveSources`、`format`、`skippedByReason`、`truncated`、`skippedSamples`；移除 `liveIgnored`。
   - `DirectImportSummary` 增加 `importedLive`、`skippedByReason`、`truncated`；移除 `liveIgnored`；重写 `summaryText()` 按规格 §5.2。
   - 提供可复用的原因明细拼接函数（顺序与标签见规格 §5.1，含「地址不可用」）。
2. `DirectSourceListParser.kt`
   - 按规格 §5.3 实现格式识别（TVBOX → 接口目录 → 混用报错 → LibreTV）；JSON 宽容补充字符串内控制字符转义。
   - 按规格 §5.4 实现 TVBOX `sites` / `lives` 规则（正则、skip 原因、去重→上限的先后顺序、样本、地址归一化）。
   - 按规格 §5.5 实现接口目录；按规格 §5.6 实现 `liveSources` 导入与新文案；按规格 §5.7 实现错误文案。
   - 常量：`MAX_LIVE_SOURCES = 50`；`MAX_VOD_SOURCES = 100` 保持。
3. 调用点适配（保证编译与现有测试通过）：
   - `LibreTvRepository.persistDirectImport` 的 `DirectImportSummary(...)` 构造改为新字段（`importedLive = payload.liveSources.size`，`skippedByReason/truncated` 透传；本任务不落库直播源，任务 3 负责）。
   - `SourcesViewModel.summaryText()` 无需改逻辑（委托 `summaryText()`）；`SourcesUiState` 暂不加直播计数（任务 4）。
   - 全仓搜索 `liveIgnored`，清理所有引用。`DirectCmsClient.fetchSourceList` 的解析调用（若传 `subscriptionUrl`，保持传入）。
4. 测试 `DirectSourceListParserTest`：
   - 更新现有用例（`liveIgnored` → `liveSources` 断言；旧文案断言改新文案）。
   - 按规格 §9.1 新增 TVBOX、接口目录、混用、liveSources、控制字符、上限、样本、跳过原因、摘要文案等用例；fixture 尽量直接取自 `tvbox-parser.ts` 规则。

验收：

- `./gradlew testDebugUnitTest --tests '*DirectSourceListParserTest*'` 通过；`./gradlew testDebugUnitTest` 全通过（更新必要的旧断言）。
- 不引入新依赖；不修改 CMS 协议与网络代码。

---

## 任务 2：直播源模型与合并器

目标：`LiveSourceConfig` 增加 `subscriptionUrl`；`LiveSourceCodec` 编解码；`LiveSourceMerger` 支持 `direct` 列表并保留 DIRECT 来源，语义对齐 `SourceMerger`（规格 §6.1、§6.2）。

步骤：

1. `LiveModels.kt`：`LiveSourceConfig` 增加 `subscriptionUrl: String = ""`。
2. `LiveSourceCodec.kt`：`sourceToJson` 写 `subscriptionUrl`（可空字符串）；`sourceFromJson` 读取（缺失默认空）；`origins` 兼容 `DIRECT`。
3. `LiveSourceMerger.kt`：按规格 §6.2 实现新签名 `merge(current, serverDefaults, subscriptionSources, manual, direct = emptyList())`；重写服务端与本地两段合并逻辑（origin 并集、启停/顺序/EPG 保留、`subscriptionUrl` 回退链）。
4. 测试：
   - `LiveSourceMergerTest`：现有用例保持/按新语义更新；新增 direct 合并、origin 并集、`subscriptionUrl` 归属、同 URL 合并不丢 MANUAL/DIRECT、过滤服务端集合中 direct-only 条目等用例。
   - `LiveSourceCodec` 测试（若已有则补）：`subscriptionUrl` 与 `DIRECT` 往返、旧 JSON 缺字段默认空。

验收：

- `./gradlew testDebugUnitTest --tests '*LiveSourceMergerTest*' --tests '*LiveSourceCodec*'` 通过；全模块编译通过（`LiveRepository` 对新签名调用仍可用，默认参数保证兼容）。

---

## 任务 3：仓库层直播源生命周期

目标：实现规格 §6.3、§6.4：`LiveRepository` 合并/删除；`LibreTvRepository` 导入、订阅刷新、删除订阅、登出、重连行为；补齐测试。

步骤：

1. `LiveRepository.kt`
   - `refreshSourcesFromServer`：`manual` 与 `direct` 分别过滤并传入新 `merge`。
   - 新增 `suspend fun deleteDirectSource(id: String)`（`LiveRepository` 接口 + 实现），规则见规格 §6.3。
2. `LibreTvRepository.kt`
   - `persistDirectImport` 调用新的 `persistDirectLiveSources(payload.liveSources, subscription)`，规则见规格 §6.4（替换/追加/保留启停与顺序/服务端与手动来源并集）。
   - `deleteDirectSubscription(url)` 追加直播源清理（规格 §6.4）。
   - `logout()` 与 `persistConnected(resetSources = true)` 保留并写回 DIRECT 直播源（规格 §6.4）。
   - 摘要字段：`importedLive = payload.liveSources.size`（任务 1 已透传，确认）。
3. 测试：
   - `LiveRepositoryTest`：刷新合并保留 DIRECT；`deleteDirectSource` 单来源删除与多来源剥离。
   - `LibreTvRepositoryTest`：粘贴导入含 liveSources（新增、与手动/服务端同 URL 合并、保留启停顺序）；添加/刷新订阅替换该订阅名下直播源、远端移除清理、共享 origin 剥离；删除订阅清理直播源；登出保留 DIRECT 直播源；`persistConnected(resetSources=true)` 保留 DIRECT 直播源；摘要计数。
   - `LocalDataTransfer` 相关测试：带 `subscriptionUrl`/`DIRECT` 的 liveSources 导出导入往返；旧导出（无字段）导入成功且默认空。
4. `SourcesViewModel` 暂不改（任务 4）。

验收：

- 相关 `--tests` 通过；`./gradlew testDebugUnitTest` 全通过。
- 不改变点播直连源已有行为（原有 Repository 测试保持通过）。

---

## 任务 4：UI 文案与直播源管理

目标：实现规格 §7：点播片源页新文案与订阅直播计数；直播源页直连纸签与删除入口；androidTest 更新。

步骤：

1. `SourcesScreen.kt`：卡片说明、空态、弹窗 JSON label、空校验文案（规格 §7.1 精确文案）；订阅行在有直播源时追加 ` · 直播 M 个`。
2. `SourcesViewModel.kt`：`SourcesUiState.Success` 增加直播源列表或按订阅计数所需数据（从 `LiveRepository`/`AppContainer` 取，遵循现有注入方式）；摘要逻辑不变。
3. `LiveSourcesScreen.kt` / `LiveSourcesViewModel.kt`
   - `liveProvenanceLabel` 追加 `直连`。
   - 行操作：手动 → 编辑/删除（现有）；仅直连 → 删除；确认文案按规格 §7.2。
   - `deleteDirect` 动作与 ViewModel 方法；确认 `AppNavHost`/`AppContainer` 注入无需新增依赖。
4. androidTest：
   - `SourcesScreenTest`：更新牌面/空态/弹窗/校验文案断言；补订阅直播计数断言（如已有订阅测试）。
   - `LiveSourcesScreenTest`：直连纸签、删除入口与确认文案、删除回调。
   - 运行 `./gradlew :app:compileDebugAndroidTestKotlin`（只编译，不执行设备 UI 测试）。

验收：

- `./gradlew testDebugUnitTest lint assembleDebug :app:compileDebugAndroidTestKotlin` 通过。

---

## 任务 5：版本、文档与全量验证

目标：版本升级到 3.13.0（versionCode 20），更新文档与验证状态；执行全量验证。

步骤：

1. `app/build.gradle.kts`：`versionCode = 20`、`versionName = "3.13.0"`。
2. `README.md`：标题版本；开头概述加入 3.13.0 段落；「直连片源（3.12.0）」小节扩写二期行为（格式识别、TVBOX/接口目录、liveSources、跳过原因与上限、登出保留直播源）；验证状态数字按实际测试结果更新；文档链接加入新 spec 与 plan。
3. `PRODUCT.md`：直连片源能力段补二期；约束/数据位置补充直连直播源与 `subscriptionUrl`；待真机验证项补充 TVBOX/接口目录导入与直播源导入。
4. `AGENTS.md`：直连片源协议行改写（三格式 + liveSources 导入 + 上限/跳过统计 + 直播源 DIRECT origin）；直连片源验证条目补充本次覆盖点。
5. 全量验证：

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
./gradlew testDebugUnitTest lint assembleDebug :app:compileDebugAndroidTestKotlin
```

UI 测试只做编译验证，不执行设备 UI 测试。

验收：

- 上述命令通过；git 状态只包含本计划范围文件；README 测试计数与实际一致。

---

## 风险与注意点

- 解析顺序（去重 → 上限 → 收录）必须与 `tvbox-parser.ts` 一致，尤其超限重复项的计数归属。
- 直播 URL 与点播 URL 的归一化差异：点播去尾部 `/`，直播保留尾部 `/`；判重仍用 `canonicalSourceUrl`。
- `LiveSourceMerger` 现有行为中对 MANUAL 的强加 origin 需改为按 manual/direct 列表分别计算，避免把 DIRECT-only 条目误标为 MANUAL。
- `clearServerConfig()` 会删除 `LIVE_SOURCES`，所有保留直连直播源的路径都要在清除后显式写回。
- 不要改动 CMS 请求/播放/代理路径；不要新增权限或依赖；日志不输出凭据。
