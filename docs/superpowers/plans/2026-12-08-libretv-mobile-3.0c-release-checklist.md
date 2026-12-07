# LibreTV Mobile 3.0C 发布验收清单

- 日期：2026-12-08
- 计划：`docs/superpowers/plans/2026-12-08-libretv-mobile-3.0c-diagnostics-transfer.md`
- 设计：`docs/superpowers/specs/2026-12-08-libretv-mobile-3.0-design.md`

## 自动检查

- [ ] `./gradlew testDebugUnitTest lint assembleDebug` 返回 `BUILD SUCCESSFUL`
- [ ] `./gradlew assembleRelease` 返回 `BUILD SUCCESSFUL`
- [ ] `apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk` 通过，证书与 `.signing/libretv-mobile-release.p12` 一致
- [ ] `versionName` 为 `3.0C`，`versionCode` 为 `6`
- [ ] `app/src/androidTest` 在连接设备后编译并执行（无设备时记录为 `PENDING — no connected device`）

## 服务端版本

- [ ] 设置页“服务器”卡片显示 `/api/status` 返回的真实 `version`
- [ ] 尚未成功连接或清除配置后显示“尚未获取”，不再出现硬编码的兼容版本号
- [ ] 重新登录/重新连接后版本与能力摘要刷新

## 诊断脱敏

- [ ] “复制诊断信息”可复制文本，内容包含 App 版本、服务端 origin、服务端版本、能力布尔值、点播源/直播源数量
- [ ] 不包含密码、Cookie、`ltv_session`、完整播放 URL、URL 查询参数中的 token、历史标题或片名
- [ ] 含 userinfo、path、query、fragment 的服务端地址被裁剪为 `scheme://host[:port]`
- [ ] 非 http/https 的 origin 不写入报告
- [ ] 异常的自由文本不会被当作错误类别输出

## 本地数据导出/导入

- [ ] “导出数据”先显示确认框，明确提示片源 URL 的查询参数可能包含第三方 token
- [ ] 导出文件包含片源、直播源、历史、片单、播放设置和主题
- [ ] 导出文件不包含密码、会话 Cookie、`ltv_session`
- [ ] “导入数据”先显示确认框，说明会覆盖本机片源、直播源、历史、片单和播放设置
- [ ] 空文件、损坏 JSON、不支持的版本均返回失败提示，且现有数据不被覆盖
- [ ] 导入成功后设置页和首页读取到新的片源、历史、片单和主题
- [ ] 导出/导入使用系统文件选择器，未申请存储权限

## 更新检查

- [ ] 点击“检查更新”显示检查中状态，不阻塞设置页其他内容
- [ ] 有新版本时显示版本号，并可打开 GitHub Release 页面（仅 HTTPS）
- [ ] 已是最新时显示“已是最新版本”
- [ ] 无网络/HTTP 失败/解析失败只影响更新卡片，设置页仍可操作
- [ ] 不自动下载、不自动安装

## 布局与可读性

- [ ] 深色主题（墨黑）与浅色主题（纸上）下，诊断、更新、导出、导入入口文字可读
- [ ] 320dp 宽度下关键按钮不截断、可滚动到
- [ ] 大字体设置下按钮仍可点击，文案不重叠
- [ ] 列表操作保持至少 48dp 触控区域

## 失败记录模板

```text
日期：
构建：3.0C (versionCode 6)
设备/系统：
场景：
步骤：
期望：
实际：
日志/截图：
是否阻塞发布：
```
