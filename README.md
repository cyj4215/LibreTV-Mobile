# LibreTV Mobile

**非官方**的 LibreTV 原生 Android 客户端，用来连接你自建的 LibreTV 服务端。

LibreTV Mobile 不提供、不存储、不分发任何影视内容。它只访问用户自行部署和授权的服务端，并通过 Android 原生界面与 Media3 播放器呈现服务端返回的资源。

## 功能

- 输入并保存你的 LibreTV 域名。
- 使用服务端 `PASSWORD` 登录，会话 Cookie 使用 Android Keystore 加密保存。
- 自动读取服务端 `DEFAULT_SOURCES` 与 `DEFAULT_SUBSCRIPTIONS` 片源。
- 聚合搜索、按影片合并来源、详情、剧集与换源。
- Media3/ExoPlayer 原生 HLS/MP4 播放。
- 全屏、横竖屏切换、画中画、屏幕常亮。
- 播放/暂停、拖动、双击左右快进/快退、亮度/音量手势、长按 2x。
- 倍速、画面比例、选集、自动连播、断点续播。
- 服务端代理回退、错误重试与明确的网络/会话错误提示。
- 观看记录、搜索记录与配置只保存在本机；无广告、无遥测。

## 兼容范围

当前客户端以 LibreSpark/LibreTV Next.js **2.24.3**（提交 `f1e98e9d0977bd135ac125c7cabe86ebdca89935`）为接口基线：

- `GET /api/status`
- `POST /api/auth`
- `POST /api/search`
- `GET /api/detail`
- `GET /api/source-list`
- `GET /api/proxy`

第一版不包含直播/IPTV、离线下载、投屏、弹幕、多用户或云同步。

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

## 片源配置

客户端优先读取服务端环境变量：

```yaml
environment:
  - PASSWORD=your-password
  - DEFAULT_SOURCES=[{"name":"示例源","url":"https://example.com/api.php/provide/vod"}]
  - DEFAULT_SUBSCRIPTIONS=["https://example.com/sources.json"]
```

如果首页显示“服务器没有下发片源”，可以：

1. 在 VPS 上配置 `DEFAULT_SOURCES` 或 `DEFAULT_SUBSCRIPTIONS`。
2. 在 App 的“片源管理”中手动添加 Apple CMS 接口，例如 `https://example.com/api.php/provide/vod`。
3. 刷新片源列表。

网页浏览器的 localStorage 片源配置不会自动同步到原生客户端，因为客户端无法读取浏览器本地存储。

## 构建

要求：

- JDK 17
- Android SDK 36
- Gradle wrapper 8.13

```bash
./gradlew clean testDebugUnitTest lint assembleDebug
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
- 服务端地址、片源、观看历史和播放进度保存在应用私有目录。
- 站点 Cookie 只发送到用户配置的 LibreTV 源站，不发送给第三方视频 CDN。
- 不包含统计、广告或遥测 SDK。

## 已知限制

- 第三方片源可能因防盗链、H.265、地区限制或源站失效而无法播放。
- 代理回退依赖你的 LibreTV `/api/proxy` 可用。
- 第一版没有直播频道、DLNA/Chromecast、离线下载或字幕编辑。
- 部分老设备/旧 ROM 的 Media3 解码与 PiP 行为需要真机验证。

## 许可与致谢

本项目代码以 GPL-3.0 授权，完整条款见 `LICENSE`，依赖声明见 `THIRD_PARTY_NOTICES.md`。

致谢：

- [LibreSpark/LibreTV](https://github.com/LibreSpark/LibreTV) — 服务端与接口设计。
- [AresCNZJ/DpadTV](https://github.com/AresCNZJ/DpadTV) — GPL-3.0 Android 参考实现，用于验证 API 契约与播放器兜底策略。

本项目与 LibreSpark、LibreTV 官方无隶属关系。
