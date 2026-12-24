# Third-Party Notices

LibreTV Mobile is an unofficial client and is not affiliated with LibreSpark or the LibreTV project.

## Runtime dependencies

| Component | Version | License |
| --- | --- | --- |
| AndroidX Core, Activity, Lifecycle, Navigation, DataStore | Current resolved versions | Apache-2.0 |
| Jetpack Compose / Material 3 | Compose BOM 2026.03.01 | Apache-2.0 |
| AndroidX Media3 / ExoPlayer | 1.11.1 | Apache-2.0 |
| OkHttp | 5.3.2 | Apache-2.0 |
| Coil | 3.3.0 | Apache-2.0 |
| Kotlin Standard Library | 2.2.10 | Apache-2.0 |
| kotlinx.coroutines | 1.10.2 | Apache-2.0 |

## Test-only dependencies

| Component | Version | License |
| --- | --- | --- |
| JUnit 4 | 4.13.2 | Eclipse Public License 1.0 |
| OkHttp MockWebServer | 5.3.2 | Apache-2.0 |
| org.json | 20240303 | JSON License |
| AndroidX Test / Compose UI Test | Current resolved versions | Apache-2.0 |

## Data sources

- [Bangumi 番组计划](https://bgm.tv/) — 番剧资料来自 Bangumi 公开只读接口（`https://api.bgm.tv`：日历、条目与分类浏览），运行时由客户端直连带应用 UA、不发送 Cookie，不随应用分发；本项目与 Bangumi 无隶属关系。

## Project references

- [LibreSpark/LibreTV](https://github.com/LibreSpark/LibreTV) — server API and product behavior reference. LibreTV is AGPL-3.0-or-later.
- [AresCNZJ/DpadTV](https://github.com/AresCNZJ/DpadTV) — GPL-3.0 Android reference implementation used to validate the LibreTV API contract and player fallback strategy. Its name, icon, package, and TV UI are not reused.

LibreTV Mobile itself is licensed under GPL-3.0. See `LICENSE`.
