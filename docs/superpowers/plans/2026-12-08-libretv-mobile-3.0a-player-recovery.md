# LibreTV Mobile 3.0A 播放器手势与恢复 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 重构播放器手势，使系统通知栏手势优先，并建立播放失败后的重试、换源、换集、重新登录和网页兜底恢复链。

**Architecture:** 用统一的 Compose 指针状态机替换现有双检测器；用纯 `PlayerGesturePolicy` 负责安全区、三区双击、拖拽方向和垂直目标；播放器错误动作由纯 `PlayerRecoveryActionPolicy` 决定，UI 只负责渲染和回调。

**Tech Stack:** Kotlin、Jetpack Compose、Media3 1.11.1、JUnit 4、Compose UI Test、Gradle wrapper 8.13、JDK 17。

**Spec:** `docs/superpowers/specs/2026-12-08-libretv-mobile-3.0-design.md`

## Global Constraints

- 必须使用仓库的 Gradle wrapper；本地运行必须设置 JDK 17。
- `compileSdk = 36`、`targetSdk = 36`、`minSdk = 26`。
- 通知栏、系统返回和 Home 手势优先于播放器手势。
- 顶部安全区不显示可见黑条，只作为不可见手势让位区。
- 不新增字幕、下载、投屏、云同步、多用户、弹幕或第三方内容 API。
- 不把密码、Cookie、完整播放 URL、查询 token 写入日志、诊断或错误信息。
- 所有播放器核心操作仍保留按钮入口。
- 每个任务先写失败测试，再实现，再运行相关测试，再提交。

## Review Focus

- 从顶部任意位置下拉通知栏时，播放进度、亮度和音量都不能变化。
- 双指下拉通知栏不能被播放器状态机消费。
- 左侧双击只快退、右侧双击只快进、中间双击只暂停/继续。
- 左右上下拖动的目标在拖拽开始时锁定，不能滑到另一侧后串成音量或亮度。
- 换源失败或 401 重新登录不能丢失当前播放上下文。

---

### Task 1: 建立纯手势策略层

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/player/PlayerGesturePolicy.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/player/PlayerGesturePolicyTest.kt`

**Interfaces:**
- Produces:
  - `data class PlayerGestureInsets(val topPx: Float, val bottomPx: Float, val sidePx: Float)`
  - `enum class GestureZone { SYSTEM_GUARD, LEFT, CENTER, RIGHT }`
  - `enum class DoubleTapAction { SEEK_BACK, SEEK_FORWARD, TOGGLE_PLAY_PAUSE, NONE }`
  - `enum class DragAxis { NONE, HORIZONTAL, VERTICAL }`
  - `object PlayerGesturePolicy`
  - `fun zoneFor(x: Float, y: Float, width: Float, height: Float, insets: PlayerGestureInsets): GestureZone`
  - `fun doubleTapAction(zone: GestureZone, canSeek: Boolean, isLive: Boolean): DoubleTapAction`
  - `fun verticalTarget(zone: GestureZone): VerticalGestureTarget?`
  - `fun dragAxis(deltaX: Float, deltaY: Float, thresholdPx: Float): DragAxis`

- [ ] **Step 1: 写失败测试**

在 `PlayerGesturePolicyTest.kt` 中增加以下测试名和断言：

- `zoneFor_topAndBottomGuard_returnsSystemGuard`
  - `zoneFor(100f, 10f, 1000f, 600f, insets(32f, 24f, 16f)) == SYSTEM_GUARD`
  - `zoneFor(100f, 590f, 1000f, 600f, insets(32f, 24f, 16f)) == SYSTEM_GUARD`
- `zoneFor_leftCenterRight_uses35And30Percent`
  - `x = 100f` -> `LEFT`
  - `x = 500f` -> `CENTER`
  - `x = 900f` -> `RIGHT`
- `doubleTapActions_coverVodAndLive`
  - `LEFT + canSeek=true + isLive=false` -> `SEEK_BACK`
  - `CENTER + canSeek=true + isLive=false` -> `TOGGLE_PLAY_PAUSE`
  - `RIGHT + canSeek=true + isLive=false` -> `SEEK_FORWARD`
  - `LEFT/RIGHT + isLive=true` -> `NONE`
  - `LEFT/RIGHT + canSeek=false` -> `NONE`
- `verticalTarget_onlyLeftBrightnessAndRightVolume`
  - `LEFT` -> `BRIGHTNESS`
  - `RIGHT` -> `VOLUME`
  - `CENTER` -> `null`
- `dragAxis_locksAfterThreshold`
  - `dragAxis(20f, 5f, 10f) == HORIZONTAL`
  - `dragAxis(5f, 20f, 10f) == VERTICAL`
  - `dragAxis(5f, 5f, 10f) == NONE`

- [ ] **Step 2: 运行测试确认失败**

Run:

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.player.PlayerGesturePolicyTest'
```

Expected: FAIL，因为 `PlayerGesturePolicy.kt` 尚不存在。

- [ ] **Step 3: 实现最小策略**

在 `PlayerGesturePolicy.kt` 中实现纯函数。`zoneFor` 先判断顶部、底部和左右安全区，再按水平宽度 35%/30%/35% 分区。`doubleTapAction` 只在 VOD 且 `canSeek=true` 时允许左右 seek，中间始终返回暂停/继续。`verticalTarget` 只允许左亮度和右音量。`dragAxis` 在总位移达到阈值后按绝对值较大的轴锁定。

- [ ] **Step 4: 运行测试确认通过**

Run:

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.player.PlayerGesturePolicyTest'
```

Expected: PASS。

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/cyj4215/libretvmobile/player/PlayerGesturePolicy.kt \
  app/src/test/java/com/cyj4215/libretvmobile/player/PlayerGesturePolicyTest.kt
git commit -m "feat: add player gesture policy"
```

---

### Task 2: 用统一指针状态机替换双检测器

**Files:**
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/player/PlayerGestureOverlay.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/player/PlayerScreen.kt`
- Test: `app/src/androidTest/java/com/cyj4215/libretvmobile/player/PlayerGestureOverlayTest.kt`

**Interfaces:**
- Consumes: Task 1 的 `PlayerGesturePolicy`、`GestureZone`、`DoubleTapAction`、`DragAxis`、`PlayerGestureInsets`。
- Produces:
  - `PlayerGestureOverlay` 参数新增 `isLive: Boolean`、`insets: PlayerGestureInsets`、`onPlayPause: () -> Unit`。
  - `PlayerScreen` 内部计算 `PlayerGestureInsets` 并传入 overlay。
  - 保持 `onTap`、`onSeek`、`onVerticalChange`、`onLongPressStart`、`onLongPressEnd` 原语义。

- [ ] **Step 1: 写失败 UI 测试**

在 `PlayerGestureOverlayTest.kt` 中设置一个 300dp × 600dp 的测试容器，并记录回调：

- `doubleTapLeft_rewindsTenSeconds`
  - 在左侧区域双击。
  - 断言 `seekCalls` 收到 `-10_000` 对应的目标位置。
- `doubleTapCenter_togglesPlayPause`
  - 在中间区域双击。
  - 断言 `playPauseCalls == 1`，且 `seekCalls` 为空。
- `doubleTapRight_forwardsTenSeconds`
  - 在右侧区域双击。
  - 断言 `seekCalls` 收到 `+10_000` 对应的目标位置。
- `doubleTapWithUnknownDuration_doesNotSeekOrConsume`
  - `durationMs = 0` 时在左右区域双击。
  - 断言不调用 `onSeek`，且不消费 seek 手势。
- `doubleTapTopGuard_doesNothing`
  - 在顶部 16dp 内双击。
  - 断言所有播放器回调为空。
- `verticalDragLeft_targetsBrightness`
  - 从左侧向上滑动。
  - 断言收到 `VerticalGestureTarget.BRIGHTNESS`。
- `verticalDragRight_targetsVolume`
  - 从右侧向上滑动。
  - 断言收到 `VerticalGestureTarget.VOLUME`。
- `horizontalDragWithUnknownDuration_doesNotSeekOrConsume`
  - `durationMs = 0` 时水平拖动。
  - 断言不调用 `onSeek`，且不消费 seek 手势。
- `calculatePlayerGestureInsets_addsBottomPaddingToNavigationInset`
  - 断言底部安全区为 `navigationBarsBottom + 16dp`。
- `calculatePlayerGestureInsets_keepsSixteenDpBottomFloor`
  - 断言导航栏 inset 为 0 时仍保留 16dp 底部安全区。

- [ ] **Step 2: 运行测试确认失败**

Run:

```bash
./gradlew connectedDebugAndroidTest --tests 'com.cyj4215.libretvmobile.player.PlayerGestureOverlayTest'
```

Expected: FAIL，因为当前 overlay 仍使用左右半屏双击和两个检测器。

- [ ] **Step 3: 实现统一状态机**

在 `PlayerGestureOverlay.kt` 中用 `awaitEachGesture` 实现状态机：

- 按下时先调用 `PlayerGesturePolicy.zoneFor`。
- `SYSTEM_GUARD` 直接返回，不消费事件。
- 指针数量大于 1 时直接返回，不消费事件。
- 第一次抬起后等待第二次按下；在双击超时内命中同一区域时执行 `doubleTapAction`。
- 没有第二次按下时执行单击 `onTap`。
- 中间区长按触发 `onLongPressStart`，松开触发 `onLongPressEnd`。
- 拖拽超过阈值后用 `PlayerGesturePolicy.dragAxis` 锁定方向。
- 水平拖拽只在 `canSeek=true` 且 `durationMs > 0` 时更新预览并最终调用 `onSeek`；未知时长不调用回调、不消费 seek 手势。
- 垂直拖拽只对左右区域调用 `onVerticalChange`；中间区不响应。
- 垂直目标由按下时的区域决定，不能使用当前手指位置重新判断。
- 只有识别为播放器手势后才调用 `change.consume()`。

在 `PlayerActivity.kt` / `PlayerScreen.kt` 中：

- 按设计规格 6.4，由 `PlayerActivity` 通过 `ViewCompat.setOnApplyWindowInsetsListener` 捕获稳定 inset：取状态栏顶部和导航栏底部，用 `getInsetsIgnoringVisibility` 读取，并在首次派发时先记录再隐藏系统栏；后续派发用 `StableSystemBarInsets.mergeWith` 保留最后一次非零值，避免隐藏后可见 inset 归零。
- `PlayerScreen` 只接收 `StableSystemBarInsets`，不再直接读取 `WindowInsets.systemBars` / `navigationBars`，并通过 `LocalDensity` 计算 `PlayerGestureInsets`。
- 顶部安全区至少为 `max(statusBarsTop, 24dp) + 8dp`。
- 底部安全区为 `navigationBarsBottom + 16dp`，并以 16dp 为最低值。
- 左右安全区固定为 16dp。
- 将 `session::togglePlayPause` 传给 `onPlayPause`。

- [ ] **Step 4: 运行策略测试和 UI 测试**

Run:

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.player.PlayerGesturePolicyTest'
./gradlew connectedDebugAndroidTest --tests 'com.cyj4215.libretvmobile.player.PlayerGestureOverlayTest'
```

Expected: JVM 测试 PASS；有设备/模拟器时 UI 测试 PASS。

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/cyj4215/libretvmobile/player/PlayerGestureOverlay.kt \
  app/src/main/java/com/cyj4215/libretvmobile/player/PlayerScreen.kt \
  app/src/androidTest/java/com/cyj4215/libretvmobile/player/PlayerGestureOverlayTest.kt
git commit -m "feat: unify player gesture handling"
```

---

### Task 3: 建立播放错误映射与恢复动作策略

**Files:**
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/player/PlaybackSession.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/player/PlayerRecoveryActionPolicy.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/player/PlaybackErrorMappingTest.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/player/PlayerRecoveryActionPolicyTest.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/player/PlaybackRetryPreparationTest.kt`

**Interfaces:**
- Produces:
  - `enum class PlaybackRecoveryAction { RETRY, RETRY_PROXY, SWITCH_SOURCE, SWITCH_EPISODE, SWITCH_CHANNEL, RELOGIN, WEB_FALLBACK, BACK }`
  - `data class PlayerRecoveryActions(val primary: PlaybackRecoveryAction, val secondary: PlaybackRecoveryAction? = null, val more: List<PlaybackRecoveryAction> = emptyList())`
  - `object PlayerRecoveryActionPolicy { fun actions(errorKind: PlaybackErrorKind?, isLive: Boolean, hasNext: Boolean, webFallbackAvailable: Boolean): PlayerRecoveryActions }`
  - `PlaybackErrorKind.SESSION` 由 HTTP 401 映射产生。
- `PlaybackSession` 增加真实的 `retryWithProxy()`；`RETRY_PROXY` 不得复用普通直连重试。

- [ ] **Step 1: 写失败测试**

`PlaybackErrorMappingTest.kt` 至少断言：

- `http401_mapsToSession`
- `http403_mapsToHttp`
- `http404_mapsToHttp`
- `networkError_mapsToNetwork`
- `decoderError_mapsToCodec`

使用 `HttpDataSource.InvalidResponseCodeException(401, "Unauthorized", null, emptyMap(), DataSpec(Uri.EMPTY), null)` 作为 `PlaybackException` 的 cause。

`PlayerRecoveryActionPolicyTest.kt` 至少断言：

- 网络错误：主操作为 `RETRY`，次操作为 `RETRY_PROXY`。
- 401：主操作为 `RELOGIN`，次操作为 `BACK`。
- 403/404：主操作为 `SWITCH_SOURCE`，次操作为 `SWITCH_EPISODE`。
- 容器/解码错误：主操作为 `WEB_FALLBACK`。
- 直播断开：主操作为 `SWITCH_CHANNEL`，次操作为 `RETRY`；直播网络错误仍以 `RETRY` 为主、`SWITCH_CHANNEL` 为次。
- 无下一集时 `SWITCH_EPISODE` 不出现在动作中。

- [ ] **Step 2: 运行测试确认失败**

Run:

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.player.PlaybackErrorMappingTest' --tests 'com.cyj4215.libretvmobile.player.PlayerRecoveryActionPolicyTest'
```

Expected: FAIL，因为 401 映射和动作策略尚不存在。

- [ ] **Step 3: 实现映射和策略**

在 `PlaybackSession.kt` 中：

- 检查 `PlaybackException` cause chain 中的 `InvalidResponseCodeException`。
- `responseCode == 401` -> `PlaybackErrorKind.SESSION`。
- `responseCode == 403 || responseCode == 404` -> `PlaybackErrorKind.HTTP`。
- 更新 `PlaybackErrorKind.SESSION` 文案为“登录已过期，请重新登录”。
- 在播放会话中实现强制代理重试准备：`RETRY_PROXY` 使用代理 URL，并将代理尝试状态置为已尝试。

在 `PlayerRecoveryActionPolicy.kt` 中按设计文档 5.1 的错误矩阵返回动作。

- [ ] **Step 4: 运行测试确认通过**

Run:

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.player.PlaybackErrorMappingTest' --tests 'com.cyj4215.libretvmobile.player.PlayerRecoveryActionPolicyTest'
```

Expected: PASS。

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/cyj4215/libretvmobile/player/PlaybackSession.kt \
  app/src/main/java/com/cyj4215/libretvmobile/player/PlayerRecoveryActionPolicy.kt \
  app/src/test/java/com/cyj4215/libretvmobile/player/PlaybackErrorMappingTest.kt \
  app/src/test/java/com/cyj4215/libretvmobile/player/PlayerRecoveryActionPolicyTest.kt
git commit -m "feat: add playback recovery action policy"
```

---

### Task 4: 详情首屏异步加载替代来源，换源失败保留当前内容

**Files:**
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/detail/DetailViewModel.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/detail/DetailScreen.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/ui/screens/detail/DetailViewModelTest.kt`
- Test: `app/src/androidTest/java/com/cyj4215/libretvmobile/ui/screens/detail/DetailScreenTest.kt`

**Interfaces:**
- Produces `DetailUiState.Success` 新字段：
  - `switchingSource: Boolean = false`
  - `sourceError: String? = null`
  - `alternativesLoading: Boolean = false`
  - `alternativesError: String? = null`
- `DetailViewModel.switchSource(item)` 在已有 `Success` 时保留旧内容。
- `DetailViewModel.findAlternatives()` 不改变主详情成功状态。

- [ ] **Step 1: 写失败测试**

在 `DetailViewModelTest.kt` 中增加：

- `initialDetail_showsBeforeAlternativesFinish`
  - 详情立即返回；替代来源搜索使用 `CompletableDeferred` 挂起。
  - `advanceUntilIdle()` 后断言状态为 `Success`，`alternativesLoading=true`。
- `switchSourceFailure_keepsCurrentDetail`
  - 初始详情成功；切换来源返回 `NetworkFailure`。
  - 断言 `currentItem` 仍是旧来源，`sourceError` 非空，`detail` 未丢失。
- `switchSourceSuccess_replacesCurrentItem`
  - 切换来源成功。
  - 断言 `currentItem` 变为新来源，`sourceError=null`。
- `alternativesFailure_doesNotClearDetail`
  - 替代来源搜索失败。
  - 断言主详情仍为 `Success`，`alternativesError` 非空。

在 `DetailScreenTest.kt` 中增加：

- `sourceError_keepsEpisodesVisible`
- `alternativesLoading_doesNotShowFullPageLoading`

- [ ] **Step 2: 运行测试确认失败**

Run:

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.ui.screens.detail.DetailViewModelTest'
```

Expected: FAIL，因为 `DetailViewModel` 仍先清空为 `Loading`，并同步等待替代来源。

- [ ] **Step 3: 实现状态保留和后台替代来源加载**

在 `DetailViewModel` 中：

- 首次详情成功后立即发布 `Success`。
- 另起协程加载替代来源，更新 `alternativesLoading` 和 `alternativesError`。
- `switchSource` 若当前为 `Success`，只设置 `switchingSource=true` 和 `sourceError=null`。
- 新来源失败时恢复旧 `Success`，写入 `sourceError`。
- 新来源成功时替换 `detail` 和 `currentItem`，并把旧来源重新加入 `alternatives`；去重且排除新来源。
- 替代来源请求失败不改变主详情。

在 `DetailScreen` 中：

- 主详情始终渲染已有内容。
- `switchingSource` 显示局部 loading。
- `sourceError` 显示局部错误和“重试/关闭”。
- `alternativesLoading` 和 `alternativesError` 只显示在“其他来源”区域；已有替代来源在这些状态下仍保持可见和可打开。

- [ ] **Step 4: 运行测试确认通过**

Run:

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.ui.screens.detail.DetailViewModelTest'
./gradlew connectedDebugAndroidTest --tests 'com.cyj4215.libretvmobile.ui.screens.detail.DetailScreenTest'
```

Expected: JVM 测试 PASS；有设备/模拟器时 UI 测试 PASS。

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/cyj4215/libretvmobile/ui/screens/detail/DetailViewModel.kt \
  app/src/main/java/com/cyj4215/libretvmobile/ui/screens/detail/DetailScreen.kt \
  app/src/test/java/com/cyj4215/libretvmobile/ui/screens/detail/DetailViewModelTest.kt \
  app/src/androidTest/java/com/cyj4215/libretvmobile/ui/screens/detail/DetailScreenTest.kt
git commit -m "fix: preserve detail state while switching sources"
```

---

### Task 5: 在播放器中提供换源，并保留当前剧集序号

**Files:**
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/player/PlaybackContract.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/detail/DetailViewModel.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/player/PlayerSourceSheet.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/player/PlayerScreen.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/PlayerActivity.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/player/PlaybackContractTest.kt`
- Test: `app/src/androidTest/java/com/cyj4215/libretvmobile/player/PlayerSourceSheetTest.kt`

**Interfaces:**
- `PlaybackRequest.Vod` 新增 `alternatives: List<SearchItem> = emptyList()`。
- `PlaybackContract` 新增 `EXTRA_ALTERNATIVES`，编码/解码 `SearchItem` 列表。
- `DetailViewModel.buildPlaybackRequest` 把 `alternatives` 写入请求。
- `PlayerScreen` 新增 `onSwitchSource: (SearchItem) -> Unit`。
- `PlayerActivity` 新增 `switchSource(item)`：拉取新来源详情，保持当前剧集序号（越界时回到第 1 集），启动新的 `PlayerActivity` 并结束当前页面；401 进入与“重新登录”相同的恢复目标保存路径。

- [ ] **Step 1: 写失败测试**

`PlaybackContractTest.kt` 增加：

- `vodRoundTrip_keepsAlternatives`
- `vodDecodeWithoutAlternatives_defaultsToEmptyList`

`PlayerSourceSheetTest.kt` 增加：

- `sourceSheet_showsSourceNames`
- `sourceSheet_selectionInvokesCallback`

- [ ] **Step 2: 运行测试确认失败**

Run:

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.player.PlaybackContractTest'
```

Expected: FAIL，因为 `PlaybackRequest.Vod` 没有 `alternatives`。

- [ ] **Step 3: 实现换源请求和播放器内来源面板**

在 `PlaybackContract` 中：

- 使用 `JSONObject`/`JSONArray` 编码 `SearchItem` 的现有字段。
- 解码失败时回退为空列表，不阻塞播放。

在 `DetailViewModel.buildPlaybackRequest` 中传入当前替代来源。

在 `PlayerSourceSheet` 中显示来源名称、年份、备注和当前来源标记。

在 `PlayerScreen` 中：

- 错误动作为 `SWITCH_SOURCE` 且存在 alternatives 时打开来源面板。
- 选择来源后调用 `onSwitchSource`。
- 没有 alternatives 时显示“暂无其他来源”，保留返回详情。

在 `PlayerActivity` 中：

- 用 `container.repository.detail(item)` 拉取新详情。
- 保持当前 `episodeIndex`，越界时 `coerceIn(0, episodes.lastIndex)`。
- 启动新播放请求并 `finish()`。
- 非 401 失败时用 Toast 提示“该来源暂不可用”，不结束当前播放器；401 保存当前播放请求和索引，复用重新登录恢复路径，避免重复发送会话失效通知。

- [ ] **Step 4: 运行测试确认通过**

Run:

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.player.PlaybackContractTest'
./gradlew connectedDebugAndroidTest --tests 'com.cyj4215.libretvmobile.player.PlayerSourceSheetTest'
```

Expected: JVM 测试 PASS；有设备/模拟器时 UI 测试 PASS。

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/cyj4215/libretvmobile/player/PlaybackContract.kt \
  app/src/main/java/com/cyj4215/libretvmobile/ui/screens/detail/DetailViewModel.kt \
  app/src/main/java/com/cyj4215/libretvmobile/player/PlayerSourceSheet.kt \
  app/src/main/java/com/cyj4215/libretvmobile/player/PlayerScreen.kt \
  app/src/main/java/com/cyj4215/libretvmobile/PlayerActivity.kt \
  app/src/test/java/com/cyj4215/libretvmobile/player/PlaybackContractTest.kt \
  app/src/androidTest/java/com/cyj4215/libretvmobile/player/PlayerSourceSheetTest.kt
git commit -m "feat: switch playback source in player"
```

---

### Task 6: 401 重新登录后回到原播放目标

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/local/PlaybackRecoveryStore.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/di/AppContainer.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/navigation/AppNavHost.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/PlayerActivity.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/player/PlayerScreen.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/data/local/PlaybackRecoveryStoreTest.kt`
- Test: `app/src/androidTest/java/com/cyj4215/libretvmobile/ui/navigation/AppNavHostTest.kt`

**Interfaces:**
- `PlaybackRecoveryStore`:
  - `fun set(request: PlaybackRequest)`
  - `fun consume(): PlaybackRequest?`
  - `fun clear()`
- `AppContainer` 新增 `val playbackRecoveryStore: PlaybackRecoveryStore` 和 `fun notifySessionExpired()`。
- `PlayerScreen` 新增 `onRelogin: () -> Unit`。
- 登录成功后若存在 pending playback，启动对应 `PlayerActivity`。

- [ ] **Step 1: 写失败测试**

`PlaybackRecoveryStoreTest.kt`：

- `setThenConsume_returnsRequestOnce`
- `consumeWithoutPending_returnsNull`
- `clear_removesPendingRequest`

`AppNavHostTest.kt` 至少断言登录成功后 pending request 被消费并触发播放回调。

- [ ] **Step 2: 运行测试确认失败**

Run:

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.data.local.PlaybackRecoveryStoreTest'
./gradlew connectedDebugAndroidTest --tests 'com.cyj4215.libretvmobile.ui.navigation.AppNavHostTest'
```

Expected: JVM 测试 FAIL，因为恢复存储尚不存在；有设备/模拟器时导航测试也 FAIL。

- [ ] **Step 3: 实现内存恢复目标和登录回跳**

- `PlaybackRecoveryStore` 只保存在内存，不写 DataStore，不写日志。
- `PlayerActivity` 在用户点击“重新登录”时：
  - 将当前请求复制为当前 `episodeIndex`。
  - 写入 `playbackRecoveryStore`。
  - 调用 `container.notifySessionExpired()`。
  - `finish()` 当前播放器。
- `PlayerActivity.switchSource()` 收到 `HttpFailure(401)` 时复用上述恢复目标保存逻辑，但不再重复调用 `container.notifySessionExpired()`，因为仓库请求已经触发会话失效通知。
- `AppNavHost` 在 `SetupRoute.onConnected` 中：
  - 先 `consume()` pending request。
  - 有 pending 时启动 `PlaybackContract.toIntent`。
  - 然后导航到发现页。
- 用户取消登录或退出应用时清空 pending request。

- [ ] **Step 4: 运行测试确认通过**

Run:

```bash
./gradlew testDebugUnitTest --tests 'com.cyj4215.libretvmobile.data.local.PlaybackRecoveryStoreTest'
./gradlew connectedDebugAndroidTest --tests 'com.cyj4215.libretvmobile.ui.navigation.AppNavHostTest'
```

Expected: JVM 测试 PASS；有设备/模拟器时导航测试 PASS。

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/cyj4215/libretvmobile/data/local/PlaybackRecoveryStore.kt \
  app/src/main/java/com/cyj4215/libretvmobile/di/AppContainer.kt \
  app/src/main/java/com/cyj4215/libretvmobile/ui/navigation/AppNavHost.kt \
  app/src/main/java/com/cyj4215/libretvmobile/PlayerActivity.kt \
  app/src/main/java/com/cyj4215/libretvmobile/player/PlayerScreen.kt \
  app/src/test/java/com/cyj4215/libretvmobile/data/local/PlaybackRecoveryStoreTest.kt \
  app/src/androidTest/java/com/cyj4215/libretvmobile/ui/navigation/AppNavHostTest.kt
git commit -m "feat: restore playback after session reauthentication"
```

---

### Task 7: 渲染错误恢复动作卡片

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/player/PlayerErrorCard.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/player/PlayerScreen.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/PlayerActivity.kt`
- Test: `app/src/androidTest/java/com/cyj4215/libretvmobile/player/PlayerErrorCardTest.kt`

**Interfaces:**
- `PlayerErrorCard` 参数：
  - `message: String`
  - `actions: PlayerRecoveryActions`
  - `onAction: (PlaybackRecoveryAction) -> Unit`
- `PlayerScreen` 将动作映射到：
  - `RETRY` -> `session::retryCurrent`
  - `RETRY_PROXY` -> `session::retryWithProxy`
  - `onRelogin`
  - `onSwitchSource`
  - `onSwitchEpisode`
  - `onSwitchChannel`
  - `onWebFallback`
  - `onBack`

- [ ] **Step 1: 写失败 UI 测试**

`PlayerErrorCardTest.kt` 至少断言：

- `networkError_showsRetryAndProxy`
- `sessionError_showsReloginAndBack`
- `codecError_showsWebFallback`
- `liveError_showsSwitchChannel`
- `moreMenu_exposesSecondaryActions`

- [ ] **Step 2: 运行测试确认失败**

Run:

```bash
./gradlew connectedDebugAndroidTest --tests 'com.cyj4215.libretvmobile.player.PlayerErrorCardTest'
```

Expected: FAIL，因为 `PlayerErrorCard` 尚不存在。

- [ ] **Step 3: 实现错误卡片和动作映射**

- 错误卡片最多显示两个主按钮。
- 其余动作放入“更多”菜单。
- 错误卡片按钮优先于全屏手势层。
- 所有错误卡片保留“返回”。
- 动作不可用时禁用或隐藏。

- [ ] **Step 4: 运行测试确认通过**

Run:

```bash
./gradlew connectedDebugAndroidTest --tests 'com.cyj4215.libretvmobile.player.PlayerErrorCardTest'
```

Expected: PASS（有设备/模拟器时）。

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/cyj4215/libretvmobile/player/PlayerErrorCard.kt \
  app/src/main/java/com/cyj4215/libretvmobile/player/PlayerScreen.kt \
  app/src/main/java/com/cyj4215/libretvmobile/PlayerActivity.kt \
  app/src/androidTest/java/com/cyj4215/libretvmobile/player/PlayerErrorCardTest.kt
git commit -m "feat: render typed playback recovery actions"
```

---

### Task 8: 真机验收与文档收尾

**Files:**
- Modify: `README.md`
- Create: `docs/superpowers/plans/2026-12-08-libretv-mobile-3.0a-device-checklist.md`

- [ ] **Step 1: 写真机验收清单**

清单至少包含：

- 竖屏从顶部左、中、右下拉通知栏，10/10 正常。
- 横屏从顶部左、中、右下拉通知栏，10/10 正常。
- 双指下拉通知栏不触发播放器回调。
- 左侧双击快退 10 秒。
- 右侧双击快进 10 秒。
- 中间双击暂停/继续。
- 左侧上下调亮度，右侧上下调音量，中间上下不响应。
- 水平拖动调进度，垂直拖动不误触进度。
- 长按中间临时 2x，松开恢复。
- HLS、MP4、FLV 播放。
- 直连失败后代理重试。
- 401 后重新登录并回到原播放目标。
- 换源失败保留当前播放器。
- PiP、旋转、切集、自动连播、续播。
- 网页兼容播放返回原生播放器。

- [ ] **Step 2: 在 Redmi Turbo 4 Pro 上执行**

记录每项结果、日期和失败时的最短复现步骤。失败项必须写成新的 bug 任务，不得标记为通过。

- [ ] **Step 3: 更新 README**

把已验证的播放器行为写入“功能”或“已知限制”，并明确未验证项。

- [ ] **Step 4: 运行完整验证**

Run:

```bash
./gradlew testDebugUnitTest lint assembleDebug
```

Expected: BUILD SUCCESSFUL。

发布前：

```bash
./gradlew assembleRelease
```

Expected: BUILD SUCCESSFUL，APK 签名和版本号正确。

- [ ] **Step 5: 提交**

```bash
git add README.md docs/superpowers/plans/2026-12-08-libretv-mobile-3.0a-device-checklist.md
git commit -m "test: record player gesture device verification"
```

---

## 自检结果

- 设计文档 6.1–6.6 的手势要求由 Task 1–2 覆盖。
- 设计文档 5.1–5.2 的恢复和详情状态由 Task 3–7 覆盖。
- 设计文档 10.3 的真机验收由 Task 8 覆盖。
- 通知栏、双指、中心双击、目标锁定和换源失败均有对应测试或真机验收项。
