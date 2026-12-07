# LibreTV Mobile 3.0A 真机验收清单

- 目标设备：Redmi Turbo 4 Pro
- 执行日期：待执行（清单记录日期：2026-12-08）
- 当前环境：无 Android 设备或模拟器连接
- 构建方式：JDK 17 + 仓库 Gradle wrapper
- 构建命令：`./gradlew testDebugUnitTest lint assembleDebug`
- Debug APK：`app/build/outputs/apk/debug/app-debug.apk`

> 当前环境没有连接设备。以下所有验收项均为 `PENDING — no connected device`，未执行不等于通过。失败项必须记录执行日期、结果和最短复现步骤，并新建 bug 任务；在修复和复测前不得改为通过。

## 执行记录

| ID | 验收项 | 通过标准 | 状态 | 执行日期/结果 | 失败最短复现 / Bug 任务 |
|---|---|---|---|---|---|
| G-01 | 竖屏从顶部左侧、中间、右侧下拉通知栏 | 每个位置连续 10 次均能正常展开通知栏；播放进度、亮度和音量不变 | PENDING — no connected device | 未执行 | 失败时填写；新建 bug 任务 |
| G-02 | 横屏从顶部左侧、中间、右侧下拉通知栏 | 每个位置连续 10 次均能正常展开通知栏；播放进度、亮度和音量不变 | PENDING — no connected device | 未执行 | 失败时填写；新建 bug 任务 |
| G-03 | 双指从顶部下拉通知栏 | 通知栏正常展开；播放器不触发点击、双击、长按、亮度、音量或进度回调 | PENDING — no connected device | 未执行 | 失败时填写；新建 bug 任务 |
| G-04 | 系统返回/Home 手势 | 系统手势正常执行；播放器不误判为亮度、音量或进度操作 | PENDING — no connected device | 未执行 | 失败时填写；新建 bug 任务 |
| G-05 | 左侧双击 | 每次快退 10 秒，中央显示目标时间；不触发播放/暂停或快进 | PENDING — no connected device | 未执行 | 失败时填写；新建 bug 任务 |
| G-06 | 右侧双击 | 每次快进 10 秒，中央显示目标时间；不触发播放/暂停或快退 | PENDING — no connected device | 未执行 | 失败时填写；新建 bug 任务 |
| G-07 | 中间双击 | 暂停/继续切换；不触发快进或快退 | PENDING — no connected device | 未执行 | 失败时填写；新建 bug 任务 |
| G-08 | 左侧上下拖动 | 上滑增加亮度、下滑降低亮度；不改变音量或播放进度 | PENDING — no connected device | 未执行 | 失败时填写；新建 bug 任务 |
| G-09 | 右侧上下拖动 | 上滑增加媒体音量、下滑降低媒体音量；不改变亮度或播放进度 | PENDING — no connected device | 未执行 | 失败时填写；新建 bug 任务 |
| G-10 | 中间上下拖动 | 不响应亮度、音量或进度操作 | PENDING — no connected device | 未执行 | 失败时填写；新建 bug 任务 |
| G-11 | 水平拖动 | 按总时长比例调整进度；拖动结束才提交 seek；不改变亮度或音量 | PENDING — no connected device | 未执行 | 失败时填写；新建 bug 任务 |
| G-12 | 垂直拖动不误触进度 | 垂直手势锁定后只调整亮度或音量，不触发 seek；中途横向移动也不切换目标 | PENDING — no connected device | 未执行 | 失败时填写；新建 bug 任务 |
| G-13 | 中间长按临时 2x | 按住期间临时 2x，松开或取消后恢复用户选择的倍速；不触发双击动作 | PENDING — no connected device | 未执行 | 失败时填写；新建 bug 任务 |
| P-01 | HLS 播放 | 可开始播放、暂停、恢复、seek 和正常结束；播放器状态稳定 | PENDING — no connected device | 未执行 | 失败时填写；新建 bug 任务 |
| P-02 | MP4 播放 | 可开始播放、暂停、恢复、seek 和正常结束；播放器状态稳定 | PENDING — no connected device | 未执行 | 失败时填写；新建 bug 任务 |
| P-03 | FLV 播放 | 设备支持范围内可开始播放、暂停、恢复和正常结束；不支持时出现明确错误与恢复动作 | PENDING — no connected device | 未执行 | 失败时填写；新建 bug 任务 |
| P-04 | 直连失败后代理重试 | 直连失败后可通过 `/api/proxy` 重试并恢复播放；失败时显示明确错误和重试路径 | PENDING — no connected device | 未执行 | 失败时填写；新建 bug 任务 |
| P-05 | 401 后重新登录并回到原播放目标 | 播放中遇到 401 后进入重新登录；登录成功回到原 VOD 剧集或直播频道目标 | PENDING — no connected device | 未执行 | 失败时填写；新建 bug 任务 |
| P-06 | 换源失败保留当前播放器 | 选择新来源失败时当前播放器不退出、当前内容可继续操作，并显示失败提示 | PENDING — no connected device | 未执行 | 失败时填写；新建 bug 任务 |
| P-07 | PiP | 进入和退出画中画正常；后台 PiP 不因生命周期暂停，非 PiP 后台按预期暂停 | PENDING — no connected device | 未执行 | 失败时填写；新建 bug 任务 |
| P-08 | 旋转 | 横竖屏切换不重建播放器、不中断播放；控件和手势区域布局正确 | PENDING — no connected device | 未执行 | 失败时填写；新建 bug 任务 |
| P-09 | 切集 | 上一集、下一集和选集入口均正常；当前集数、标题和播放状态正确更新 | PENDING — no connected device | 未执行 | 失败时填写；新建 bug 任务 |
| P-10 | 自动连播 | 当前集结束后按设置自动进入下一集；无下一集时停止并显示正确状态 | PENDING — no connected device | 未执行 | 失败时填写；新建 bug 任务 |
| P-11 | 续播 | 退出后重新进入从保存位置继续；完成或清理历史后行为符合预期 | PENDING — no connected device | 未执行 | 失败时填写；新建 bug 任务 |
| P-12 | 网页兼容播放返回原生播放器 | 原生失败后可进入同源网页兼容播放；返回后恢复原生 Media3 播放器并保留可继续的播放上下文 | PENDING — no connected device | 未执行 | 失败时填写；新建 bug 任务 |
| L-01 | 直播重连 | 直播断开后重连入口可用；重连失败显示明确错误并可继续换台 | PENDING — no connected device | 未执行 | 失败时填写；新建 bug 任务 |
| L-02 | 直播换台 | 换台后频道、标题和播放状态正确更新；退出直播不影响 VOD 历史 | PENDING — no connected device | 未执行 | 失败时填写；新建 bug 任务 |
| L-03 | EPG 懒加载 | EPG 加载不阻塞频道播放；失败只影响节目信息并保留重试路径 | PENDING — no connected device | 未执行 | 失败时填写；新建 bug 任务 |

## 验收记录规则

1. 每项执行前记录构建 commit、APK 路径和设备系统版本。
2. 通知栏手势项必须分别完成竖屏和横屏各 10 次；任一次失败即记录为失败。
3. 失败项记录最短复现步骤、预期结果、实际结果、日期和截图/录屏路径，并新建 bug 任务。
4. 不记录密码、Cookie、`ltv_session`、完整播放 URL 或查询 token。
5. 只有修复后重新执行并通过，才能将对应状态改为通过。
