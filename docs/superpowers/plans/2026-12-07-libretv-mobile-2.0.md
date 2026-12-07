# LibreTV Mobile 2.0 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Ship LibreTV Mobile 2.0 with the “纸上影单” visual system, server-backed discovery content, complete VOD container routing plus compatibility fallback, and native live HLS/HTTP-FLV playback with EPG.

**Architecture:** Keep the single-module Compose app. Extend the existing OkHttp/DataStore repository layer with discovery and live APIs, add paper/ink design tokens and a bottom-navigation shell, split media routing from playback sessions, and share the Activity/PiP lifecycle between VOD and LIVE while keeping their controls and persistence rules distinct.

**Tech Stack:** JDK 17, Gradle 8.13, AGP 8.13.2, Kotlin/Compose compiler 2.2.10, compile/target SDK 36, min SDK 26, Compose BOM 2026.03.01, Navigation Compose 2.9.8, Lifecycle Compose 2.10.0, DataStore 1.3.0, Media3 1.11.1, OkHttp 5.3.2, Coil 3.3.0, Coroutines 1.10.2, JUnit 4.13.2, MockWebServer 5.3.2, AndroidX WebKit not required.

**Spec:** `docs/superpowers/specs/2026-12-07-libretv-mobile-2.0-design.md`

## Global Constraints

- Application ID and namespace stay `com.cyj4215.libretvmobile`.
- `minSdk = 26`, `compileSdk = 36`, `targetSdk = 36`; version becomes `versionCode = 2`, `versionName = "2.0.0"` only in the release task.
- JDK 17 is mandatory. The current host defaults to JDK 11; select/install JDK 17 before any Gradle verification and never commit a machine-specific `org.gradle.java.home`.
- LibreTV compatibility baseline remains Next.js `2.24.3`, commit `f1e98e9d0977bd135ac125c7cabe86ebdca89935`.
- All new optional API fields must be tolerant: missing discovery/live fields must not break 1.0 search/detail/player behavior.
- `ltv_session` is sent only to the configured LibreTV origin and `/api/proxy` or `/api/live/stream`; never to video or image CDNs.
- WebView is allowed only after native VOD/LIVE playback fails; it is not a normal player path.
- No subtitles, downloads, recording, casting, cloud sync, multi-user support, analytics, or telemetry.
- Do not add a heavyweight player/decoder dependency in 2.0. Media3 remains the primary engine.
- Every code task ends with a focused commit; Task 1 is an environment-only baseline and has no commit.
- Before release run `./gradlew testDebugUnitTest lint assembleDebug`; if signing credentials exist run `./gradlew assembleRelease` and verify the APK signature/install.

## Review Focus

- **No enabled VOD sources:** submitting search must not call `/api/search` with an empty source array; it must show a configuration guide and preserve the query. Tested in Task 9.
- **Live long connections:** `/api/live/stream` and HTTP-FLV must not inherit the 45-second global call timeout; reads must survive normal live idle gaps. Tested in Tasks 14 and 15.
- **Unknown/extensionless media:** HLS-first, progressive-second routing must handle signed query URLs, proxy URLs, and redirects without false container classification. Tested in Task 14.
- **Fallback safety:** proxy retry occurs once, WebView fallback appears only after native failure, and neither path loops or leaks cookies. Tested in Tasks 15 and 17.
- **Live/VOD separation:** live controls cannot write resume history, and VOD pause/rotation/PiP behavior must remain intact after the shared-session refactor. Tested in Tasks 16 and 17.

## File Structure Map

```text
app/src/main/java/com/cyj4215/libretvmobile/
├── data/
│   ├── api/
│   │   ├── ApiModels.kt                  # AppStatus + existing VOD models
│   │   ├── DiscoverModels.kt             # recommendation source/item/preference
│   │   ├── LiveModels.kt                 # live source/channel/EPG models
│   │   ├── DiscoverJson.kt               # recommendation parsers
│   │   ├── LiveJson.kt                   # live playlist/EPG parsers
│   │   ├── ImageUrlBuilder.kt            # direct/proxy cover candidates
│   │   ├── LibreTvApi.kt                 # HTTP endpoints + URL builders
│   │   ├── LibreTvApiClient.kt            # API contract
│   │   └── LibreTvJson.kt                # status/search/detail/source-list
│   ├── local/
│   │   ├── AppPreferences.kt             # theme/recommend/live/local state
│   │   ├── RecommendPreferenceCodec.kt   # persisted recommendation choice
│   │   ├── LiveSourceCodec.kt            # persisted live source/channel state
│   │   └── ThemeMode.kt                  # PAPER/INK/SYSTEM
│   └── repository/
│       ├── LibreTvRepository.kt          # existing + discovery/live contracts
│       ├── LiveRepository.kt             # catalog/EPG/favorites/last channel
│       ├── LiveSourceMerger.kt           # server/manual live source merge
│       └── SourceMerger.kt               # existing VOD merge
├── player/
│   ├── PlaybackContract.kt               # sealed VOD/LIVE intent contract
│   ├── PlaybackSession.kt                # common player abstraction
│   ├── VodPlayerController.kt             # existing VOD behavior
│   ├── LivePlayerController.kt            # live HLS/FLV behavior
│   ├── MediaSourceRouter.kt               # URL/content-type routing
│   ├── HttpMediaProbe.kt                  # HEAD/range probing for extensionless URLs
│   ├── PlaybackHttp.kt                   # VOD/live OkHttp clients and proxy builders
│   ├── PlayerFallbackPlanner.kt           # pure retry/proxy/WebView decisions
│   ├── LiveLoadControlPolicy.kt           # live buffer/target offset policy
│   ├── WebFallbackContract.kt             # watch/live URL generation
│   ├── WebFallbackActivity.kt             # explicit compatibility WebView
│   ├── PlayerUiState.kt                   # VOD/LIVE state + aspect modes
│   ├── PlayerScreen.kt                    # shared player host
│   ├── PlayerControls.kt                  # dispatcher + common chrome
│   ├── VodControls.kt                     # progress/speed/episodes/aspect
│   ├── LiveControls.kt                    # live status/EPG/channel switch
│   └── LiveChannelSheet.kt                # channel picker
├── ui/
│   ├── AppTheme.kt                        # paper/ink Material3 themes
│   ├── components/
│   │   ├── PaperComponents.kt             # scaffold/header/list row/section
│   │   ├── PaperTabs.kt                    # source/group selector
│   │   ├── PaperStates.kt                  # paper loading/error/empty
│   │   ├── FallbackAsyncImage.kt           # ordered cover fallback chain
│   │   └── DiscoverCard.kt                  # discovery item row
│   ├── navigation/
│   │   ├── AppNavHost.kt                  # routes + bottom shell
│   │   └── MainAppShell.kt                 # bottom nav + top-level destinations
│   └── screens/
│       ├── home/
│       │   ├── HomeScreen.kt              # discovery feed + history
│       │   └── HomeViewModel.kt
│       ├── search/
│       │   ├── SearchScreen.kt
│       │   └── SearchViewModel.kt
│       ├── detail/
│       │   ├── DetailScreen.kt
│       │   └── DetailViewModel.kt
│       ├── live/
│       │   ├── LiveScreen.kt
│       │   ├── LiveViewModel.kt
│       │   ├── LiveSourcesScreen.kt
│       │   └── LiveSourcesViewModel.kt
│       ├── sources/
│       │   ├── SourcesScreen.kt
│       │   └── SourcesViewModel.kt
│       └── settings/
│           ├── SettingsScreen.kt
│           └── SettingsViewModel.kt
└── di/AppContainer.kt
```

New tests live beside the production package under `app/src/test` and `app/src/androidTest` using the existing naming style.

## Verification Commands

Use these commands wherever the task says “run the focused test”:

```bash
./gradlew testDebugUnitTest --tests "com.cyj4215.libretvmobile.<TestClass>"
./gradlew testDebugUnitTest
./gradlew lint
./gradlew assembleDebug
./gradlew assembleDebugAndroidTest
./gradlew connectedDebugAndroidTest   # only when an emulator or device is available
```

Do not mark a task complete when Gradle fails because of Java 11 or missing SDK 36. Fix the environment first.

---

### Task 1: Establish a JDK 17 / SDK 36 baseline

**Files:**
- No source edits.

**Interfaces:**
- Consumes: existing repository state.
- Produces: a trustworthy baseline for all later TDD runs.

- [ ] **Step 1: Select JDK 17**

Run:

```bash
java -version
test -d "${ANDROID_HOME:-$HOME/Library/Android/sdk}/platforms/android-36"
```

Expected: Java reports `17.x`; the Android SDK 36 directory exists. If Java is 11, set `JAVA_HOME` to a JDK 17 installation or install JDK 17 with the project-approved local method.

- [ ] **Step 2: Run the existing test and build baseline**

Run:

```bash
./gradlew testDebugUnitTest lint assembleDebug --console=plain
```

Expected: `BUILD SUCCESSFUL`. If a failure is unrelated to environment, record the failing test and stop before feature work.

- [ ] **Step 3: Confirm the repository is clean**

Run:

```bash
git status --short
```

Expected: no source changes. Do not commit an environment-only task.

---

### Task 2: Add theme mode and paper/ink design tokens

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/local/ThemeMode.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/data/local/AppPreferences.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/data/repository/LibreTvRepository.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/AppTheme.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/MainActivity.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/PlayerActivity.kt`
- Modify: `app/src/main/res/values/themes.xml`
- Modify: `app/src/main/res/values/colors.xml`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/data/local/AppPreferencesTest.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/ui/screens/settings/SettingsViewModelTest.kt`

**Interfaces:**
- Consumes: `AppPreferences`, `SettingsRepository`, `LibreTvMobileTheme`.
- Produces:
  - `enum class ThemeMode { PAPER, INK, SYSTEM }`
  - `val AppPreferences.themeMode: Flow<ThemeMode>`
  - `suspend fun AppPreferences.setThemeMode(mode: ThemeMode)`
  - `suspend fun SettingsRepository.currentThemeMode(): ThemeMode`
  - `suspend fun SettingsRepository.setThemeMode(mode: ThemeMode)`
  - `@Composable fun LibreTvMobileTheme(themeMode: ThemeMode = ThemeMode.PAPER, content: @Composable () -> Unit)`

- [ ] **Step 1: Write failing preference tests**

Add `themeMode_defaultsToPaper()` asserting `preferences.themeMode.first() == ThemeMode.PAPER`, and `themeMode_roundTripsInk()` asserting `setThemeMode(ThemeMode.INK)` then `INK`.

- [ ] **Step 2: Run the focused tests and verify failure**

Run:

```bash
./gradlew testDebugUnitTest --tests "com.cyj4215.libretvmobile.data.local.AppPreferencesTest"
```

Expected: FAIL because `themeMode` does not exist.

- [ ] **Step 3: Implement theme mode and the two color schemes**

Use the exact colors from the spec: paper `#F4F1E8`, ink `#111111`, line `#C8C4BA`, dark background `#0B0B0B`, dark text `#F3F1EA`, dark line `#2D2D2A`. `SYSTEM` resolves with `isSystemInDarkTheme()`; `PAPER` and `INK` are explicit. Define paper typography with system serif display/headline styles and system sans body/control styles. Update XML theme/window colors and the launcher background to black/paper; do not use the old teal. MainActivity collects `container.preferences.themeMode` and passes it to the theme. PlayerActivity always uses `ThemeMode.INK`.

- [ ] **Step 4: Update settings repository and test**

Add `currentThemeMode`/`setThemeMode` to the repository interface and implementation. Add `themeChange_updatesUiState()` to `SettingsViewModelTest` asserting the returned state contains `ThemeMode.INK`.

- [ ] **Step 5: Run focused and full unit tests**

Run:

```bash
./gradlew testDebugUnitTest --tests "com.cyj4215.libretvmobile.data.local.AppPreferencesTest" --tests "com.cyj4215.libretvmobile.ui.screens.settings.SettingsViewModelTest"
./gradlew testDebugUnitTest
```

Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/com/cyj4215/libretvmobile/data/local/ThemeMode.kt \
  app/src/main/java/com/cyj4215/libretvmobile/data/local/AppPreferences.kt \
  app/src/main/java/com/cyj4215/libretvmobile/data/repository/LibreTvRepository.kt \
  app/src/main/java/com/cyj4215/libretvmobile/ui/AppTheme.kt \
  app/src/main/java/com/cyj4215/libretvmobile/MainActivity.kt \
  app/src/main/java/com/cyj4215/libretvmobile/PlayerActivity.kt \
  app/src/main/res/values/themes.xml \
  app/src/main/res/values/colors.xml \
  app/src/test/java/com/cyj4215/libretvmobile/data/local/AppPreferencesTest.kt \
  app/src/test/java/com/cyj4215/libretvmobile/ui/screens/settings/SettingsViewModelTest.kt
git commit -m "feat: add paper and ink themes"
```

---

### Task 3: Build paper components and restyle existing secondary screens

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/ui/components/PaperComponents.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/ui/components/PaperTabs.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/ui/components/PaperStates.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/components/PosterCard.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/components/LoadingState.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/components/ErrorState.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/setup/SetupScreen.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/search/SearchScreen.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/detail/DetailScreen.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/sources/SourcesScreen.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/settings/SettingsScreen.kt`
- Test: `app/src/androidTest/java/com/cyj4215/libretvmobile/ui/components/PaperComponentsTest.kt`
- Test: `app/src/androidTest/java/com/cyj4215/libretvmobile/ui/screens/setup/SetupScreenTest.kt`
- Test: `app/src/androidTest/java/com/cyj4215/libretvmobile/ui/screens/settings/SettingsScreenTest.kt`

**Interfaces:**
- Consumes: `ThemeMode`, paper/ink `MaterialTheme` tokens.
- Produces:
  - `@Composable fun PaperScaffold(title: String, subtitle: String? = null, action: (@Composable () -> Unit)? = null, content: @Composable () -> Unit)`
  - `@Composable fun PaperSectionHeader(index: String? = null, title: String, action: (@Composable () -> Unit)? = null)`
  - `@Composable fun PaperListRow(index: String? = null, title: String, metadata: String, trailing: String? = null, onClick: (() -> Unit)? = null)`
  - `@Composable fun PaperTabs(labels: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit)`

- [ ] **Step 1: Write failing Compose component tests**

Add `paperScaffold_rendersTitleAndAction()` asserting the title and action text are visible, and `paperListRow_clickInvokesCallback()` asserting the row has a click action and the callback count becomes 1.

- [ ] **Step 2: Run the focused Android test and verify failure**

Run:

```bash
./gradlew connectedDebugAndroidTest --tests "com.cyj4215.libretvmobile.ui.components.PaperComponentsTest"
```

Expected: FAIL because the components do not exist. If no device is available, run `./gradlew assembleDebugAndroidTest` and record that execution is pending on a real device.

- [ ] **Step 3: Implement the paper component library**

Use flat surfaces, dividers, numeration, serif titles, system sans body text, and 48dp minimum touch targets. Do not nest cards or use decorative gradients. Restyle the listed screens without changing their ViewModel behavior or navigation callbacks. SettingsScreen must expose the `纸上影单 / 墨黑 / 跟随系统` theme selector and call the existing `SettingsViewModel.setThemeMode(mode)` method.

- [ ] **Step 4: Verify the existing setup UI test**

Run:

```bash
./gradlew connectedDebugAndroidTest --tests "com.cyj4215.libretvmobile.ui.screens.setup.SetupScreenTest"
```

Expected: PASS with the existing connection/password semantics preserved.

- [ ] **Step 5: Compile and commit**

```bash
./gradlew assembleDebug
git add app/src/main/java/com/cyj4215/libretvmobile/ui \
  app/src/androidTest/java/com/cyj4215/libretvmobile/ui
git commit -m "feat: apply paper design system"
```

---

### Task 4: Add the top-level app shell and bottom navigation

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/ui/navigation/MainAppShell.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/navigation/AppNavHost.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/home/HomeScreen.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/ui/navigation/AppDestinationTest.kt`
- Test: `app/src/androidTest/java/com/cyj4215/libretvmobile/ui/navigation/MainAppShellTest.kt`

**Interfaces:**
- Consumes: `Routes`, existing setup/search/live/settings callbacks.
- Produces:
  - `enum class AppDestination(val route: String) { DISCOVER, SEARCH, LIVE, PROFILE }`
  - `@Composable fun MainAppShell(currentRoute: String?, onNavigate: (AppDestination) -> Unit, content: @Composable () -> Unit)`
  - `fun AppDestination.isTopLevelRoute(route: String?): Boolean`

- [ ] **Step 1: Write failing destination tests**

Add `fromRoute_discover_returnsDiscover()` and `detailRoute_isNotTopLevel()` with exact route strings `discover`, `search?query=`, `live`, `settings`, and `detail/...`.

- [ ] **Step 2: Run the focused test and verify failure**

Run:

```bash
./gradlew testDebugUnitTest --tests "com.cyj4215.libretvmobile.ui.navigation.AppDestinationTest"
```

Expected: FAIL because `AppDestination` is missing.

- [ ] **Step 3: Implement the shell**

Use `Scaffold` with a paper-style bottom bar labeled `发现`, `搜索`, `直播`, `我的`. Hide it for setup, detail, sources, live sources, and playback. Selecting a top-level destination clears the previous top-level stack with `popUpTo` and `launchSingleTop`.

- [ ] **Step 4: Add the shell UI test**

Add `bottomBar_navigatesToLive()` asserting a click on `直播` invokes the callback with `AppDestination.LIVE`, and `bottomBar_hiddenForDetail()` asserting no bottom bar is displayed.

- [ ] **Step 5: Run tests and commit**

```bash
./gradlew testDebugUnitTest --tests "com.cyj4215.libretvmobile.ui.navigation.AppDestinationTest"
./gradlew assembleDebug
git add app/src/main/java/com/cyj4215/libretvmobile/ui/navigation \
  app/src/main/java/com/cyj4215/libretvmobile/ui/screens/home/HomeScreen.kt \
  app/src/test/java/com/cyj4215/libretvmobile/ui/navigation \
  app/src/androidTest/java/com/cyj4215/libretvmobile/ui/navigation
git commit -m "feat: add top-level app navigation"
```

---

### Task 5: Add discovery and live API models, parsers, and endpoints

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/api/DiscoverModels.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/api/LiveModels.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/api/DiscoverJson.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/api/LiveJson.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/data/api/ApiModels.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/data/api/LibreTvApiClient.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/data/api/LibreTvApi.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/data/api/LibreTvJson.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/data/api/DiscoverJsonTest.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/data/api/LiveJsonTest.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/data/api/LibreTvJsonTest.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/data/api/LibreTvApiTest.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/data/repository/LibreTvRepositoryTest.kt`

**Interfaces:**
- Consumes: LibreTV `/api/status`, `/api/douban`, `/api/bangumi/calendar`, `/api/hot-list`, `/api/live/playlist`, `/api/live/epg`.
- Produces:
  - `enum class RecommendSource { DOUBAN, BANGUMI, HOT_LIST }`
  - `enum class ImageMode { DIRECT, PROXY }`
  - `data class RecommendItem(id, title, cover, rating, isTv)`
  - `data class RecommendPreference(source: RecommendSource, doubanType: String = "movie", doubanTag: String = "热门", bangumiWeekday: Int? = null, hotListId: String = "douban_movie_weekly")`
  - `data class LiveSourceConfig(id, key, name, url, epg, enabled, origins, sortOrder)`
  - `data class LiveChannel(id, name, url, logo, group, tvgId, rawName, sourceUrl, epg)`
  - `data class LivePlaylist(name, channels, groups)`
  - `data class EpgProgram(channelId, startMs, stopMs, title, description)`
  - `data class LiveEpg(channelId, current, next, programs)`
  - `data class SourceListPayload(sources, liveSources)`
  - `suspend fun LibreTvApiClient.subscriptionSourcePayload(url: String): ApiResult<SourceListPayload>` alongside the existing `subscriptionSources()` until Task 6 migrates repository call sites.
  - `LibreTvJson.parseStatus()` populates `defaultLiveSources`, `defaultRecommendSource`, `defaultImageMode`.
  - `LibreTvJson.parseSourceListPayload()` returns both VOD and live sources.
  - API methods for Douban, Bangumi, hot list, live playlist, and live EPG.
  - Hot-list IDs are exactly `douban_movie_weekly`, `douban_tv_chinese`, `douban_tv_global`, `douban_show_chinese`, `douban_show_global`, `baidu_teleplay`.

- [ ] **Step 1: Write failing parser tests**

Add these test methods with exact assertions:

```kotlin
@Test fun parseStatus_readsRecommendAndLiveDefaults() {
    val status = LibreTvJson.parseStatus(statusWithDiscoverFields())
    assertEquals(RecommendSource.HOT_LIST, status.defaultRecommendSource)
    assertEquals(ImageMode.PROXY, status.defaultImageMode)
    assertEquals("央视组", status.defaultLiveSources.single().name)
}

@Test fun parseDoubanItems_mapsIdTitleCoverRatingAndType() {
    val items = DiscoverJson.parseItems("""{"items":[{"id":"1","title":"繁花","cover":"https://img/1.jpg","rating":"8.7","isTv":true}]}""")
    assertEquals(RecommendItem("1", "繁花", "https://img/1.jpg", "8.7", true), items.single())
}

@Test fun parseBangumiCalendar_preservesWeekdayOrder() {
    val days = DiscoverJson.parseBangumi("""{"days":[{"weekday":1,"items":[]},{"weekday":7,"items":[]}]}""")
    assertEquals(listOf(1, 7), days.map { it.weekday })
}

@Test fun parseHotList_readsItems() {
    val items = DiscoverJson.parseItems("""{"items":[{"id":"2","title":"沙丘 2","cover":"https://img/2.jpg","rating":"8.3","isTv":false}]}""")
    assertEquals("沙丘 2", items.single().title)
}

@Test fun parseSourceListPayload_readsBothSourceKinds() {
    val payload = LibreTvJson.parseSourceListPayload(
        """{"sources":[{"name":"点播","url":"https://vod.example/api.php/provide/vod"}],"liveSources":[{"name":"直播","url":"https://live.example/list.m3u","epg":"https://live.example/epg.xml"}]}""",
    )
    assertEquals("点播", payload.sources.single().name)
    assertEquals("直播", payload.liveSources.single().name)
    assertEquals("https://live.example/epg.xml", payload.liveSources.single().epg)
}

@Test fun parseLivePlaylist_readsChannelsAndGroups() {
    val playlist = LiveJson.parsePlaylist("""{"name":"IPTV","groups":["央视"],"channels":[{"id":"c1","name":"CCTV-1","url":"https://live.example/1.m3u8","group":"央视","tvgId":"cctv1"}]}""")
    assertEquals("CCTV-1", playlist.channels.single().name)
    assertEquals(listOf("央视"), playlist.groups)
}

@Test fun parseLiveEpg_readsCurrentAndNext() {
    val epg = LiveJson.parseEpg("""{"channelId":"cctv1","current":{"start":1,"stop":2,"title":"新闻"},"next":{"start":2,"stop":3,"title":"焦点访谈"},"programs":[]}""")
    assertEquals("新闻", epg.current?.title)
    assertEquals("焦点访谈", epg.next?.title)
}
```

- [ ] **Step 2: Run parser tests and verify failure**

Run:

```bash
./gradlew testDebugUnitTest --tests "com.cyj4215.libretvmobile.data.api.DiscoverJsonTest" --tests "com.cyj4215.libretvmobile.data.api.LiveJsonTest" --tests "com.cyj4215.libretvmobile.data.api.LibreTvJsonTest"
```

Expected: FAIL because the models/parsers do not exist.

- [ ] **Step 3: Implement tolerant parsers and API methods**

Use `HttpUrl.addQueryParameter` for every URL. Keep endpoint query names exactly:

```text
/api/douban?type=movie&tag=热门&pageStart=0&pageSize=25
/api/hot-list?id=douban_movie_weekly
/api/bangumi/calendar
/api/live/playlist?url=...
/api/live/epg?url=...&channel=...
```

Missing arrays become empty lists; missing current/next become null. Add `subscriptionSourcePayload(url): ApiResult<SourceListPayload>` alongside `subscriptionSources(url)` so this task compiles; update all API fakes and add the new method to `LibreTvRepositoryTest`. Task 6 migrates the repository and removes the old method when no call sites remain.

- [ ] **Step 4: Add API endpoint tests**

In `LibreTvApiTest` assert the encoded path and query parameters for all five new endpoints. Add a test that a 502 recommendation response maps to `ApiResult.HttpFailure(502, ...)`.

- [ ] **Step 5: Run tests and commit**

```bash
./gradlew testDebugUnitTest --tests "com.cyj4215.libretvmobile.data.api.*"
git add app/src/main/java/com/cyj4215/libretvmobile/data/api \
  app/src/test/java/com/cyj4215/libretvmobile/data/api
git commit -m "feat: add discovery and live API models"
```

---

### Task 6: Persist recommendation/live preferences and merge live sources

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/local/RecommendPreferenceCodec.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/local/LiveSourceCodec.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/repository/LiveSourceMerger.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/data/local/AppPreferences.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/data/api/LibreTvApiClient.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/data/api/LibreTvApi.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/data/repository/LibreTvRepository.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/data/local/AppPreferencesTest.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/data/api/LibreTvApiTest.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/data/repository/LiveSourceMergerTest.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/data/repository/LibreTvRepositoryTest.kt`

**Interfaces:**
- Consumes: `LiveSourceConfig`, `RecommendPreference`, parsed `/api/source-list` payload.
- Produces:
  - `val AppPreferences.recommendPreference: Flow<RecommendPreference?>`
  - `val AppPreferences.serverDiscoveryDefaults: Flow<ServerDiscoveryDefaults?>`
  - `val AppPreferences.liveSources: Flow<List<LiveSourceConfig>>`
  - `val AppPreferences.liveFavorites: Flow<Set<String>>`
  - `val AppPreferences.lastLiveChannel: Flow<LiveChannel?>`
  - setters for each flow.
  - `data class ServerDiscoveryDefaults(recommendSource: RecommendSource?, imageMode: ImageMode?)`
  - `LiveSourceMerger.merge(current, serverDefaults, subscriptionSources, manual): List<LiveSourceConfig>`
  - `LibreTvRepository.refreshSourcesInternal()` persists both VOD and live sources from subscription payloads.

- [ ] **Step 1: Write failing persistence and merge tests**

Add `recommendPreference_roundTripsDoubanSelection()`, `liveSource_roundTripsEpgAndEnabled()`, and `liveFavoritesAndLastChannel_roundTrip()`. In `LiveSourceMergerTest`, assert that a server URL and manual URL with the same canonical URL merge origins and preserve the manual `enabled=false` state. The source-list payload parser is covered in Task 5.

- [ ] **Step 2: Run focused tests and verify failure**

Run:

```bash
./gradlew testDebugUnitTest --tests "com.cyj4215.libretvmobile.data.local.AppPreferencesTest" --tests "com.cyj4215.libretvmobile.data.repository.LiveSourceMergerTest"
```

Expected: FAIL because the new flows and merger do not exist.

- [ ] **Step 3: Implement codecs, preferences, and merge**

JSON encode each model with stable fields. Missing or malformed stored values return empty lists/null rather than throwing. `clearServerConfig()` removes server discovery defaults but leaves the local theme and explicit recommendation preference. `logout()` clears the encrypted session, server URL, VOD/live source caches, server discovery defaults, and last live channel; it preserves local history, theme, favorites, and explicit recommendation preference.

- [ ] **Step 4: Wire the repository refresh**

Change `LibreTvJson.parseSourceList` usage to `parseSourceListPayload` and migrate `LibreTvRepository` from `subscriptionSources()` to `subscriptionSourcePayload()`. Remove the old API method once no call sites remain. When `/api/status` connects successfully, persist `defaultRecommendSource`/`defaultImageMode` and refresh both source kinds. Merge `status.defaultLiveSources`, subscription `liveSources`, and manual live sources through `LiveSourceMerger`; a live subscription failure increments the live failure count but never discards existing live sources.

- [ ] **Step 5: Run repository tests and commit**

```bash
./gradlew testDebugUnitTest --tests "com.cyj4215.libretvmobile.data.local.AppPreferencesTest" --tests "com.cyj4215.libretvmobile.data.api.LibreTvApiTest" --tests "com.cyj4215.libretvmobile.data.repository.LiveSourceMergerTest" --tests "com.cyj4215.libretvmobile.data.repository.LibreTvRepositoryTest"
git add app/src/main/java/com/cyj4215/libretvmobile/data/local \
  app/src/main/java/com/cyj4215/libretvmobile/data/api/LibreTvApiClient.kt \
  app/src/main/java/com/cyj4215/libretvmobile/data/api/LibreTvApi.kt \
  app/src/main/java/com/cyj4215/libretvmobile/data/repository \
  app/src/test/java/com/cyj4215/libretvmobile/data/local \
  app/src/test/java/com/cyj4215/libretvmobile/data/api \
  app/src/test/java/com/cyj4215/libretvmobile/data/repository
git commit -m "feat: persist discovery and live preferences"
```

---

### Task 7: Add the discovery repository API

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/repository/DiscoverRepository.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/data/repository/LibreTvRepository.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/di/AppContainer.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/data/repository/LibreTvRepositoryTest.kt`

**Interfaces:**
- Consumes: `LibreTvApiClient`, `serverDiscoveryDefaults`, `recommendPreference`.
- Produces:
  - `interface DiscoverRepository { suspend fun currentPreference(): RecommendPreference; suspend fun setPreference(preference: RecommendPreference); suspend fun load(preference: RecommendPreference, pageStart: Int = 0): ApiResult<List<RecommendItem>> }`
  - `LibreTvRepository : DiscoverRepository`
  - `AppContainer.discoverRepository`

- [ ] **Step 1: Write failing discovery repository tests**

Add `discover_usesServerDefaultWhenNoUserPreference()` asserting `RecommendPreference(source = HOT_LIST)` when server default is `null`; `discover_usesUserOverride()` asserting a stored Douban preference wins; `discover_loadDoubanEncodesTypeAndTag()`; `discover_unauthorizedClearsSession()`.

- [ ] **Step 2: Run focused test and verify failure**

Run:

```bash
./gradlew testDebugUnitTest --tests "com.cyj4215.libretvmobile.data.repository.LibreTvRepositoryTest"
```

Expected: FAIL because `DiscoverRepository` is missing.

- [ ] **Step 3: Implement the repository**

Map `RecommendSource.DOUBAN` to `/api/douban`, `BANGUMI` to `/api/bangumi/calendar`, and `HOT_LIST` to `/api/hot-list`. Apply `handleUnauthorized` to all results. The first page uses `pageSize=25`; Douban pages use the caller’s `pageStart`.

- [ ] **Step 4: Run tests and commit**

```bash
./gradlew testDebugUnitTest --tests "com.cyj4215.libretvmobile.data.repository.LibreTvRepositoryTest"
git add app/src/main/java/com/cyj4215/libretvmobile/data/repository/DiscoverRepository.kt \
  app/src/main/java/com/cyj4215/libretvmobile/data/repository/LibreTvRepository.kt \
  app/src/main/java/com/cyj4215/libretvmobile/di/AppContainer.kt \
  app/src/test/java/com/cyj4215/libretvmobile/data/repository/LibreTvRepositoryTest.kt
git commit -m "feat: add discovery repository"
```

---

### Task 8: Build the discovery home and click-to-search flow

**Files:**
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/home/HomeViewModel.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/home/HomeScreen.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/navigation/AppNavHost.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/ui/components/DiscoverCard.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/ui/components/FallbackAsyncImage.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/api/ImageUrlBuilder.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/ui/screens/home/HomeViewModelTest.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/data/api/ImageUrlBuilderTest.kt`
- Test: `app/src/androidTest/java/com/cyj4215/libretvmobile/ui/screens/home/HomeScreenTest.kt`
- Test: `app/src/androidTest/java/com/cyj4215/libretvmobile/ui/components/FallbackAsyncImageTest.kt`

**Interfaces:**
- Consumes: `DiscoverRepository`, `HistoryStore`, `AppPreferences.serverUrl`, `ServerDiscoveryDefaults`.
- Produces:
  - `HomeUiState(preference, recentHistory, items, loading, error, empty, serverBaseUrl, imageMode)`
  - `HomeViewModel.selectPreference(preference)`
  - `HomeViewModel.refresh()`
  - `ImageUrlBuilder.candidates(baseUrl, rawUrl, mode): List<String>`
  - `@Composable fun FallbackAsyncImage(candidates: List<String>, contentDescription: String, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop)`
  - Discover card click -> `onSearch(title)`.

- [ ] **Step 1: Write failing ViewModel and image tests**

Add `home_loadsRecommendationsAndRecentHistory()`, `home_recommendationFailure_keepsHistoryAndSearch()`, `selectPreference_reloadsFeed()`, `doubanTypeChange_updatesPreferenceAndReloads()`, `doubanTagChange_updatesPreferenceAndReloads()`, `bangumiWeekdaySelection_updatesPreferenceAndReloads()`, `hotListSelection_reloadsFeed()`, `imageProxyMode_returnsServerProxyFirst()`, and `imageDirectMode_returnsRawFirst()`.

- [ ] **Step 2: Run focused unit tests and verify failure**

Run:

```bash
./gradlew testDebugUnitTest --tests "com.cyj4215.libretvmobile.ui.screens.home.HomeViewModelTest" --tests "com.cyj4215.libretvmobile.data.api.ImageUrlBuilderTest"
```

Expected: FAIL because the new Home state and image builder do not exist.

- [ ] **Step 3: Implement the Home ViewModel and UI**

Show a paper masthead, search entry, recommendation source tabs (`豆瓣热门`, `新番放送`, `影视热榜`), numbered recommendation rows, recent history, and a compact server/status line. Each recommendation row shows title, `电影`/`剧集`, rating if present, and a fixed `搜索片源` action. Do not display year or an “available” claim. Under Douban show `电影/剧集` and a limited tag selector; under Bangumi show weekday chips; under the hot-list show the six fixed list chips. All sub-selections update `RecommendPreference` and reload the feed.

- [ ] **Step 4: Implement image proxy candidates**

For `PROXY`, return `[serverBaseUrl/api/proxy?url=<encoded raw>, raw]`; for `DIRECT`, return `[raw, serverBaseUrl/api/proxy?url=<encoded raw>]`. Build the server proxy URL through `UrlNormalizer.apiUrl` and `HttpUrl.addQueryParameter` so reverse-proxy subpaths are preserved. Deduplicate candidates and return an empty list for blank URLs. Do not attach session data to image URLs. `FallbackAsyncImage` tries candidates in order and shows the existing text placeholder after all fail.

- [ ] **Step 5: Add Compose card and image fallback tests**

Add `discoverCard_clickInvokesSearchWithTitle()` asserting clicking a card with `繁花` invokes the callback once with `繁花`. Add `fallbackImage_advancesWhenFirstCandidateFails()` using two local/mock image candidates and asserting the second candidate is requested after the first error.

- [ ] **Step 6: Run tests and commit**

```bash
./gradlew testDebugUnitTest --tests "com.cyj4215.libretvmobile.ui.screens.home.HomeViewModelTest" --tests "com.cyj4215.libretvmobile.data.api.ImageUrlBuilderTest"
./gradlew assembleDebug
git add app/src/main/java/com/cyj4215/libretvmobile/ui/screens/home \
  app/src/main/java/com/cyj4215/libretvmobile/ui/components/DiscoverCard.kt \
  app/src/main/java/com/cyj4215/libretvmobile/ui/components/FallbackAsyncImage.kt \
  app/src/main/java/com/cyj4215/libretvmobile/data/api/ImageUrlBuilder.kt \
  app/src/main/java/com/cyj4215/libretvmobile/ui/navigation/AppNavHost.kt \
  app/src/test/java/com/cyj4215/libretvmobile/ui/screens/home \
  app/src/test/java/com/cyj4215/libretvmobile/data/api/ImageUrlBuilderTest.kt \
  app/src/androidTest/java/com/cyj4215/libretvmobile/ui/screens/home \
  app/src/androidTest/java/com/cyj4215/libretvmobile/ui/components/FallbackAsyncImageTest.kt
git commit -m "feat: add discovery home feed"
```

---

### Task 9: Add the no-source search state and finish search/detail paper layout

**Files:**
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/data/repository/LibreTvRepository.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/search/SearchViewModel.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/search/SearchViewModelTest.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/search/SearchScreen.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/detail/DetailScreen.kt`
- Test: `app/src/androidTest/java/com/cyj4215/libretvmobile/ui/screens/search/SearchScreenTest.kt`

**Interfaces:**
- Consumes: existing `SearchRepository`.
- Produces:
  - `suspend fun SearchRepository.hasEnabledSources(): Boolean`
  - `SearchUiState.NoSources`
  - `SearchScreen` receives `onConfigureSources: () -> Unit`.

- [ ] **Step 1: Write the failing no-source test**

Add:

```kotlin
@Test fun noEnabledSources_returnsNoSourcesWithoutCallingSearch() = runTest {
    val repo = FakeSearchRepository(enabled = false)
    val vm = SearchViewModel(repo)
    vm.search("繁花")
    advanceUntilIdle()
    assertEquals(SearchUiState.NoSources, vm.state.value)
    assertEquals(0, repo.searchCalls)
}
```

- [ ] **Step 2: Run focused test and verify failure**

Run:

```bash
./gradlew testDebugUnitTest --tests "com.cyj4215.libretvmobile.ui.screens.search.SearchViewModelTest"
```

Expected: FAIL because `NoSources` and `hasEnabledSources()` do not exist.

- [ ] **Step 3: Implement the guard and UI**

Before setting Loading, call `hasEnabledSources()` inside the coroutine and only then call the API. On false, set `NoSources` and do not call `/api/search`. The UI displays “服务器没有可用片源”, a retry button, and “去配置片源” to the source-management route. Preserve the current query text.

- [ ] **Step 4: Finish search/detail paper layout**

Use `PaperListRow` for grouped search results and numbered episode buttons for details. Keep source-switch dialogs and existing callbacks unchanged. Do not add subtitle controls.

- [ ] **Step 5: Run tests and commit**

```bash
./gradlew testDebugUnitTest --tests "com.cyj4215.libretvmobile.ui.screens.search.SearchViewModelTest"
./gradlew assembleDebugAndroidTest
git add app/src/main/java/com/cyj4215/libretvmobile/data/repository/LibreTvRepository.kt \
  app/src/main/java/com/cyj4215/libretvmobile/ui/screens/search \
  app/src/main/java/com/cyj4215/libretvmobile/ui/screens/detail/DetailScreen.kt \
  app/src/test/java/com/cyj4215/libretvmobile/ui/screens/search \
  app/src/androidTest/java/com/cyj4215/libretvmobile/ui/screens/search/SearchScreenTest.kt
git commit -m "feat: handle empty source search gracefully"
```

---

### Task 10: Refactor playback requests and add Web fallback URL builders

**Files:**
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/player/PlaybackContract.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/data/repository/PlaybackRepository.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/detail/DetailViewModel.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/navigation/AppNavHost.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/player/WebFallbackContract.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/player/PlaybackContractTest.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/player/WebFallbackContractTest.kt`

**Interfaces:**
- Consumes: VOD history and live channel selection.
- Produces:
  - `sealed interface PlaybackRequest { data class Vod(...); data class Live(val channels: List<LiveChannel>, val initialIndex: Int, val epg: LiveEpg?, override val title: String) : PlaybackRequest }`
  - `PlaybackContract.encode/decode` supports both modes; missing mode defaults to VOD for old intents.
  - `WebFallbackContract.watchUrl(serverBaseUrl, request: PlaybackRequest.Vod, episodeIndex: Int): String`
  - `WebFallbackContract.liveUrl(serverBaseUrl, request: PlaybackRequest.Live): String` using the selected live channel.
  - `PlaybackRepository.ensureHistoryEntry(request: PlaybackRequest.Vod)`.

- [ ] **Step 1: Write failing contract tests**

Add `playbackContract_roundTripsVodMode()`, `playbackContract_roundTripsLiveChannelsAndEpg()`, `playbackContract_missingModeDefaultsToVod()`, and `webFallbackUrls_includeSourceUrlDetailIndexAndChannelParams()`.

- [ ] **Step 2: Run focused tests and verify failure**

Run:

```bash
./gradlew testDebugUnitTest --tests "com.cyj4215.libretvmobile.player.PlaybackContractTest" --tests "com.cyj4215.libretvmobile.player.WebFallbackContractTest"
```

Expected: FAIL because the sealed request and WebFallbackContract do not exist.

- [ ] **Step 3: Implement the sealed request and compatibility encoding**

Use an explicit `mode` extra (`vod`/`live`). Encode live channels and the optional EPG snapshot as JSON. Validate VOD `source != null`, non-empty episodes, and valid index; validate LIVE non-empty channels and valid index. Keep old intent extras readable.

- [ ] **Step 4: Generate exact Web fallback URLs**

The watch URL must include all of:

```text
source, sourceUrl, detail, id, index, title
```

The live URL must include `url`, `name`, `group`, `tvgId`, and `epg` when present. Use `HttpUrl`/`Uri` builders, not hand-concatenated unescaped strings. Test non-ASCII titles and URLs with query strings.

- [ ] **Step 5: Update callers and run the full unit suite**

Run:

```bash
./gradlew testDebugUnitTest
```

Expected: PASS after `DetailViewModel`, history launch, and live channel launch compile against the sealed type. The live channel launch is wired in Task 12; this task only updates the contract and fallback URLs.

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/com/cyj4215/libretvmobile/player/PlaybackContract.kt \
  app/src/main/java/com/cyj4215/libretvmobile/player/WebFallbackContract.kt \
  app/src/main/java/com/cyj4215/libretvmobile/data/repository/PlaybackRepository.kt \
  app/src/main/java/com/cyj4215/libretvmobile/ui/screens/detail/DetailViewModel.kt \
  app/src/main/java/com/cyj4215/libretvmobile/ui/navigation/AppNavHost.kt \
  app/src/test/java/com/cyj4215/libretvmobile/player/PlaybackContractTest.kt \
  app/src/test/java/com/cyj4215/libretvmobile/player/WebFallbackContractTest.kt
git commit -m "refactor: support vod and live playback contracts"
```

---

### Task 11: Add the live repository for catalog, EPG, favorites, and last channel

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/repository/LiveRepository.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/di/AppContainer.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/data/repository/LiveRepositoryTest.kt`

**Interfaces:**
- Consumes: `LibreTvApiClient.livePlaylist`, `.liveEpg`, `AppPreferences.liveSources`, `.liveFavorites`, `.lastLiveChannel`.
- Produces:
  - `data class LiveCatalog(channels, groups, failedSources)`
  - `interface LiveRepository { suspend fun currentSources(): List<LiveSourceConfig>; suspend fun refreshSourcesFromServer(): ApiResult<List<LiveSourceConfig>>; suspend fun addManualSource(name: String, url: String, epg: String?); suspend fun setSourceEnabled(id: String, enabled: Boolean); suspend fun loadCatalog(force: Boolean = false): ApiResult<LiveCatalog>; suspend fun loadEpg(source: LiveSourceConfig, channel: LiveChannel): ApiResult<LiveEpg>; suspend fun favorites(): Set<String>; suspend fun setFavorite(channelUrl: String, favorite: Boolean); suspend fun lastChannel(): LiveChannel?; suspend fun rememberChannel(channel: LiveChannel) }`
  - `LiveRepositoryImpl`
  - `AppContainer.liveRepository`

- [ ] **Step 1: Write failing repository tests**

Add `loadCatalog_mergesEnabledSourcesAndDeduplicatesByUrl()`, `loadCatalog_oneSourceFailure_returnsOtherChannelsAndCount()`, `loadEpg_usesSourceEpgAndTvgId()`, `rememberChannel_persistsOnlyOneChannel()`, `setFavorite_persistsImmediately()`, and `refreshLiveSources_keepsExistingOnFailure()`. Use a fake live API that records `force` values.

- [ ] **Step 2: Run focused test and verify failure**

Run:

```bash
./gradlew testDebugUnitTest --tests "com.cyj4215.libretvmobile.data.repository.LiveRepositoryTest"
```

Expected: FAIL because `LiveRepository` is missing.

- [ ] **Step 3: Implement the repository**

Load all enabled live sources concurrently or sequentially without failing the whole catalog when one source fails. Deduplicate channels by normalized URL. Attach the source EPG URL to each channel. `force=true` is passed to `/api/live/playlist`; default is false. Favorites persist immediately when the user toggles them; `lastLiveChannel` is persisted only after a successful selection. `refreshSourcesFromServer()` fetches `/api/status`, combines `defaultLiveSources`, subscription `liveSources`, and manual entries through `LiveSourceMerger`, then persists the result. `addManualSource` requires a non-blank URL and stores a blank EPG as null.

- [ ] **Step 4: Run tests and commit**

```bash
./gradlew testDebugUnitTest --tests "com.cyj4215.libretvmobile.data.repository.LiveRepositoryTest"
git add app/src/main/java/com/cyj4215/libretvmobile/data/repository/LiveRepository.kt \
  app/src/main/java/com/cyj4215/libretvmobile/di/AppContainer.kt \
  app/src/test/java/com/cyj4215/libretvmobile/data/repository/LiveRepositoryTest.kt
git commit -m "feat: add live catalog repository"
```

---

### Task 12: Build the live guide screen and channel selection

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/live/LiveViewModel.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/live/LiveScreen.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/navigation/AppNavHost.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/ui/screens/live/LiveViewModelTest.kt`
- Test: `app/src/androidTest/java/com/cyj4215/libretvmobile/ui/screens/live/LiveScreenTest.kt`

**Interfaces:**
- Consumes: `LiveRepository`.
- Produces:
  - `LiveUiState.Loading`
  - `LiveUiState.Content(channels, groups, failedSources, selectedGroup, query, favorites, lastChannel, epgByChannel, error)`
  - `LiveUiState.Empty`
  - `LiveViewModel.refresh()`, `selectGroup(group)`, `setQuery(query)`, `toggleFavorite(channel)`, `loadEpg(channel)`, `buildPlaybackRequest(channel): PlaybackRequest.Live`
  - `LiveScreen` callbacks for refresh, group, query, favorite, channel open, and EPG.

- [ ] **Step 1: Write failing ViewModel tests**

Add `liveGroupFilter_matchesChannelGroup()`, `liveQuery_matchesNameAndProgram()`, `toggleFavorite_updatesVisibleState()`, `lastChannel_isExposedSeparatelyFromHistory()`, and `liveEpgFailure_doesNotBlockChannelOpen()`.

- [ ] **Step 2: Run focused test and verify failure**

Run:

```bash
./gradlew testDebugUnitTest --tests "com.cyj4215.libretvmobile.ui.screens.live.LiveViewModelTest"
```

Expected: FAIL because the live screen state does not exist.

- [ ] **Step 3: Implement the live ViewModel and paper guide UI**

Use a paper title, date/time label, group tabs, channel search, favorites section, last-channel row, and schedule rows with current/next program. EPG failures show a small per-channel message, not a full-screen error. A channel click builds a LIVE playback request with the current channel and its EPG snapshot when available.

- [ ] **Step 4: Add the Compose channel test**

Add `liveChannelRow_clickInvokesOpenChannel()` and `favoriteButton_togglesFavorite()`. Verify the live screen does not display a VOD progress bar.

- [ ] **Step 5: Run tests and commit**

```bash
./gradlew testDebugUnitTest --tests "com.cyj4215.libretvmobile.ui.screens.live.LiveViewModelTest"
./gradlew assembleDebugAndroidTest
git add app/src/main/java/com/cyj4215/libretvmobile/ui/screens/live \
  app/src/main/java/com/cyj4215/libretvmobile/ui/navigation/AppNavHost.kt \
  app/src/test/java/com/cyj4215/libretvmobile/ui/screens/live \
  app/src/androidTest/java/com/cyj4215/libretvmobile/ui/screens/live
git commit -m "feat: add live guide screen"
```

---

### Task 13: Add live source management and wire it into “我的”

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/live/LiveSourcesViewModel.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/live/LiveSourcesScreen.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/settings/SettingsScreen.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/navigation/AppNavHost.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/ui/screens/live/LiveSourcesViewModelTest.kt`
- Test: `app/src/androidTest/java/com/cyj4215/libretvmobile/ui/screens/live/LiveSourcesScreenTest.kt`

**Interfaces:**
- Consumes: `LiveRepository` source methods, `AppPreferences.liveSources`.
- Produces:
  - `LiveSourcesUiState.Loading/Success/Error`
  - `LiveSourcesViewModel.refresh()`, `toggle(id, enabled)`, `addManual(name, url, epg)`
  - Route `Routes.LIVE_SOURCES`
  - “我的” row `直播源` opening the route.

- [ ] **Step 1: Write failing source-management tests**

Add `manualLiveSource_requiresUrl()`, `refreshFailure_keepsExistingSources()`, `toggleLiveSource_persistsState()`, and `blankEpg_isStoredAsNull()`.

- [ ] **Step 2: Run focused test and verify failure**

Run:

```bash
./gradlew testDebugUnitTest --tests "com.cyj4215.libretvmobile.ui.screens.live.LiveSourcesViewModelTest"
```

Expected: FAIL because the screen state does not exist.

- [ ] **Step 3: Implement the source manager**

Provide list, enable switch, refresh, and add manual source fields (`name`, M3U URL, optional EPG URL). Use paper list rows, not cards. Failed refresh keeps existing rows and displays a warning. Empty state explains `DEFAULT_LIVE_SOURCES` and manual add paths.

- [ ] **Step 4: Wire “我的” and route**

Add a `直播源` row beside `点播片源`, `主题`, `播放设置`, and `清理历史`. Opening the row navigates to `LIVE_SOURCES`; back returns to the profile screen.

- [ ] **Step 5: Run tests and commit**

```bash
./gradlew testDebugUnitTest --tests "com.cyj4215.libretvmobile.ui.screens.live.LiveSourcesViewModelTest"
./gradlew assembleDebug
git add app/src/main/java/com/cyj4215/libretvmobile/ui/screens/live \
  app/src/main/java/com/cyj4215/libretvmobile/ui/screens/settings/SettingsScreen.kt \
  app/src/main/java/com/cyj4215/libretvmobile/ui/navigation/AppNavHost.kt \
  app/src/test/java/com/cyj4215/libretvmobile/ui/screens/live \
  app/src/androidTest/java/com/cyj4215/libretvmobile/ui/screens/live
git commit -m "feat: add live source management"
```

---

### Task 14: Implement media routing and extensionless probing

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/player/MediaSourceRouter.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/player/HttpMediaProbe.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/player/PlaybackHttp.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/player/MediaSourceRouterTest.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/player/HttpMediaProbeTest.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/player/PlaybackHttpTest.kt`

**Interfaces:**
- Consumes: signed URLs, `/api/proxy?url=`, `/api/live/stream?url=`, HTTP content types.
- Produces:
  - `enum class MediaKind { HLS, PROGRESSIVE }`
  - `data class MediaRoute(uri: String, kind: MediaKind, mimeType: String? = null)`
  - `object MediaSourceRouter { fun route(url: String, contentType: String? = null): MediaRoute }`
  - `class HttpMediaProbe(client: OkHttpClient) { suspend fun probe(url: String, fallbackKind: MediaKind): MediaRoute }`
  - `PlaybackHttp.createLiveClient(serverOrigin, cookieProvider): OkHttpClient`
  - `PlaybackHttp.liveDataSourceFactory(client): DataSource.Factory`
  - `PlaybackHttp.liveProxyUrl(serverBaseUrl, originalUrl): String`

- [ ] **Step 1: Write failing router tests**

Add `m3u8WithQuery_isHls()`, `mp4_isProgressive()`, `flv_isProgressive()`, `proxyUrl_usesEncodedOriginalExtension()`, `unknownWithMpegUrlContentType_isHls()`, and `unknownVideoContentType_isProgressive()`. Assert the route URI remains the original passed URI and only `kind`/`mimeType` change. Add `probeExtM3uBodyWithoutExtension_isHls()` and `probeVideoContentType_isProgressive()` in `HttpMediaProbeTest`.

- [ ] **Step 2: Run focused router tests and verify failure**

Run:

```bash
./gradlew testDebugUnitTest --tests "com.cyj4215.libretvmobile.player.MediaSourceRouterTest"
```

Expected: FAIL because the router is missing.

- [ ] **Step 3: Implement URL/content-type routing**

Recognize exact extensions after stripping query/hash: `.m3u8`, `.mp4`, `.m4v`, `.mov`, `.webm`, `.ogv`, `.ogg`, `.ts`, `.flv`. Treat `application/vnd.apple.mpegurl`, `application/x-mpegurl`, and `audio/mpegurl` as HLS. Treat `video/*` and `application/octet-stream` as progressive. For proxy paths, decode the `url` query parameter for classification while returning the proxy URI.

- [ ] **Step 4: Implement the probe**

Use a lightweight `HEAD`; if HEAD is unsupported or has no useful type, issue `GET` with `Range: bytes=0-1023`. If the body starts with `#EXTM3U`, return HLS; otherwise use the response `Content-Type`. If probing fails, return the caller-provided fallback kind.

- [ ] **Step 5: Add live HTTP client test and implement**

Assert `createLiveClient()` has a read timeout of at least `60_000` ms, no `callTimeout`, and still uses the origin-scoped cookie interceptor. Use `/api/live/stream?url=` for `liveProxyUrl`.

- [ ] **Step 6: Run tests and commit**

```bash
./gradlew testDebugUnitTest --tests "com.cyj4215.libretvmobile.player.MediaSourceRouterTest" --tests "com.cyj4215.libretvmobile.player.PlaybackHttpTest"
git add app/src/main/java/com/cyj4215/libretvmobile/player/MediaSourceRouter.kt \
  app/src/main/java/com/cyj4215/libretvmobile/player/HttpMediaProbe.kt \
  app/src/main/java/com/cyj4215/libretvmobile/player/PlaybackHttp.kt \
  app/src/test/java/com/cyj4215/libretvmobile/player/MediaSourceRouterTest.kt \
  app/src/test/java/com/cyj4215/libretvmobile/player/HttpMediaProbeTest.kt \
  app/src/test/java/com/cyj4215/libretvmobile/player/PlaybackHttpTest.kt
git commit -m "feat: route hls flv and progressive media"
```

---

### Task 15: Implement the fallback planner and live buffer policy

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/player/PlayerFallbackPlanner.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/player/LiveLoadControlPolicy.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/player/PlaybackSequence.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/player/ProxyFallbackPolicy.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/player/PlayerUiState.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/player/PlayerFallbackPlannerTest.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/player/PlayerErrorRecoveryTest.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/player/ProxyFallbackPolicyTest.kt`

**Interfaces:**
- Consumes: `PlaybackException`, `PlaybackMode`, direct/proxy attempt flags.
- Produces:
  - `enum class PlaybackMode { VOD, LIVE }`
  - `enum class FallbackAction { RETRY_PROXY, RETRY_LIVE_PROXY, WAIT_FOR_USER, NEXT_ITEM, WEB_FALLBACK }`
  - `object PlayerFallbackPlanner { fun decide(error, mode, direct, proxied): FallbackAction }`
  - `object LiveLoadControlPolicy { fun create(): DefaultLoadControl }`
  - `PlayerUiState.errorKind` values `Network`, `Http`, `Manifest`, `Container`, `Codec`, `LiveOffline`, `Session`.

- [ ] **Step 1: Write failing planner tests**

Add `vodNetworkError_retriesProxyOnce()`, `liveNetworkError_retriesLiveProxyOnce()`, `secondProxyFailure_requestsWebFallback()`, `decoderFailure_requestsWebFallbackWithoutProxy()`, `liveEof_requestsNextChannel()`, and `vodEof_requestsNextEpisode()`.

- [ ] **Step 2: Run focused tests and verify failure**

Run:

```bash
./gradlew testDebugUnitTest --tests "com.cyj4215.libretvmobile.player.PlayerFallbackPlannerTest" --tests "com.cyj4215.libretvmobile.player.PlayerErrorRecoveryTest"
```

Expected: FAIL because the planner and/or actions are missing.

- [ ] **Step 3: Implement the planner and error classification**

Treat network/manifest/HTTP 403/404 as retryable once through the correct proxy. Treat decoder, container, and unsupported format errors as `WEB_FALLBACK` without a proxy retry. Treat EOF as `NEXT_ITEM` only when another item exists; otherwise `WAIT_FOR_USER`. Never emit `RETRY_PROXY` twice for the same URL.

- [ ] **Step 4: Add the live load-control policy**

Create a `DefaultLoadControl` with a small buffer suitable for live playback and document the chosen values in a comment or constant. Keep VOD load control unchanged. The unit test asserts the builder returns a non-null control; exact live timing values are a builder-decided tuning value and must not be asserted.

- [ ] **Step 5: Run tests and commit**

```bash
./gradlew testDebugUnitTest --tests "com.cyj4215.libretvmobile.player.*"
git add app/src/main/java/com/cyj4215/libretvmobile/player/PlayerFallbackPlanner.kt \
  app/src/main/java/com/cyj4215/libretvmobile/player/LiveLoadControlPolicy.kt \
  app/src/main/java/com/cyj4215/libretvmobile/player/PlaybackSequence.kt \
  app/src/main/java/com/cyj4215/libretvmobile/player/ProxyFallbackPolicy.kt \
  app/src/main/java/com/cyj4215/libretvmobile/player/PlayerUiState.kt \
  app/src/test/java/com/cyj4215/libretvmobile/player
git commit -m "feat: plan media fallback and live buffering"
```

---

### Task 16: Split VOD and live player sessions

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/player/PlaybackSession.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/player/VodPlayerController.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/player/LivePlayerController.kt`
- Remove: `app/src/main/java/com/cyj4215/libretvmobile/player/PlayerController.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/PlayerActivity.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/player/PlayerUiState.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/player/PlayerScreen.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/player/PlaybackSessionTest.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/player/PlayerLifecyclePolicyTest.kt`

**Interfaces:**
- Consumes: `PlaybackRequest`, `MediaSourceRouter`, `HttpMediaProbe`, `PlayerFallbackPlanner`, proxy builders, `PlaybackRepository`.
- Produces:
  - `interface PlaybackSession { val player: ExoPlayer; val state: StateFlow<PlayerUiState>; fun togglePlayPause(); fun pause(); fun resume(); fun seekTo(ms: Long); fun seekBy(ms: Long); fun playIndex(index: Int); fun setSpeed(speed: Float); fun beginTemporarySpeed(); fun endTemporarySpeed(); fun setAspectMode(mode: AspectMode); fun setControlsVisible(visible: Boolean); fun toggleControls(); fun release() }`
  - `VodPlayerController(context, request: PlaybackRequest.Vod, ...) : PlaybackSession`
  - `LivePlayerController(context, request: PlaybackRequest.Live, ...) : PlaybackSession`
  - `PlaybackSession.isLive`, `PlaybackSession.canSeek`, `PlaybackSession.canChangeSpeed`.

- [ ] **Step 1: Write failing session contract tests**

Add `vodSession_exposesProgressAndHistoryCapability()`, `liveSession_exposesChannelNavigationWithoutResumeCapability()`, and `liveSession_rejectsEmptyChannelList()`. Use lightweight fake session implementations or pure mode helpers; do not instantiate ExoPlayer in JVM tests.

- [ ] **Step 2: Run focused tests and verify failure**

Run:

```bash
./gradlew testDebugUnitTest --tests "com.cyj4215.libretvmobile.player.PlaybackSessionTest"
```

Expected: FAIL because the session interface is missing.

- [ ] **Step 3: Move existing VOD behavior into `VodPlayerController`**

Preserve every existing behavior: history, resume, save interval, autoplay, temporary speed, proxy retry, manual orientation/PiP through Activity, error state, and lifecycle pause/resume. Use `MediaSourceRouter.route()` and the existing `PlaybackRepository` only for `PlaybackRequest.Vod`.

- [ ] **Step 4: Implement `LivePlayerController`**

Use live HTTP client, live load control, `/api/live/stream` proxy retry, HLS/FLV routing, no resume/history writes, and channel navigation through the `Live` request channel list. It must expose current/next program from the request's EPG snapshot or empty values when EPG is absent.

- [ ] **Step 5: Update PlayerActivity to choose the session**

Decode a sealed `PlaybackRequest`, choose `VodPlayerController` or `LivePlayerController`, and keep the Activity responsible only for orientation, PiP, brightness, volume, and lifecycle. `PlayerScreen` takes `PlaybackSession` plus the request. A session `release()` must be called exactly once.

- [ ] **Step 6: Run unit and compile checks, then commit**

```bash
./gradlew testDebugUnitTest --tests "com.cyj4215.libretvmobile.player.*"
./gradlew assembleDebug
git add app/src/main/java/com/cyj4215/libretvmobile/player \
  app/src/main/java/com/cyj4215/libretvmobile/PlayerActivity.kt \
  app/src/test/java/com/cyj4215/libretvmobile/player
git commit -m "refactor: split vod and live playback sessions"
```

---

### Task 17: Build unified player controls, aspect modes, and Web fallback

**Files:**
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/player/PlayerUiState.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/player/PlayerScreen.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/player/PlayerControls.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/PlayerActivity.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/player/VodControls.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/player/LiveControls.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/player/LiveChannelSheet.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/player/PlayerGestureOverlay.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/player/WebFallbackActivity.kt`
- Modify: `app/src/main/AndroidManifest.xml`
- Test: `app/src/androidTest/java/com/cyj4215/libretvmobile/player/PlayerControlsTest.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/player/PlayerAspectModeTest.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/player/WebFallbackContractTest.kt`

**Interfaces:**
- Consumes: `PlaybackSession`, `PlayerUiState`, `WebFallbackContract`.
- Produces:
  - `enum class AspectMode { FIT, CROP, STRETCH, RATIO_16_9, RATIO_4_3, RATIO_21_9, ORIGINAL }`
  - `PlayerScreen` dispatches `VodControls` or `LiveControls`.
  - `PlayerUiState.webFallbackAvailable`, `errorKind`, `qualityLabel`, `currentProgram`, `nextProgram`.
  - `WebFallbackActivity` opens only the generated same-origin LibreTV watch/live URL with the encrypted session.

- [ ] **Step 1: Write failing aspect and UI tests**

Add `aspectMode_mapsFitCropStretchAndFixedRatios()`, `vodControls_showProgressAndHideChannelSwitcher()`, `liveControls_hideProgressAndShowEpg()`, and `webFallbackButton_appearsOnlyWithCompatibilityFailure()`.

- [ ] **Step 2: Run focused tests and verify failure**

Run:

```bash
./gradlew assembleDebugAndroidTest
```

Expected: FAIL because the new controls/state do not exist.

- [ ] **Step 3: Implement the control split and aspect viewport**

Keep the player background black. VOD shows progress, times, prev/next, speed, aspect, episodes, PiP, and web fallback only in error state. LIVE shows live status, current/next program, channel switch, aspect, PiP, and no seek/speed/resume. Implement fixed ratio modes with an outer `AspectRatioFrameLayout`-equivalent Compose/AndroidView viewport; `FIT`/`ORIGINAL` use natural video ratio, `CROP` uses ZOOM, and `STRETCH` uses FILL.

- [ ] **Step 4: Implement the Web fallback Activity**

Add the activity to the manifest with `android:exported="false"`. Set WebView JavaScript, DOM storage, same-origin cookie, and media playback flags. Use `CookieManager.setAcceptThirdPartyCookies(webView, false)` and set the session cookie only for the configured server origin. Do not use a WebView for normal playback. Show a native paper error screen if the session is missing or the page cannot load.

- [ ] **Step 5: Run focused and full checks**

Run:

```bash
./gradlew testDebugUnitTest --tests "com.cyj4215.libretvmobile.player.PlayerAspectModeTest" --tests "com.cyj4215.libretvmobile.player.WebFallbackContractTest"
./gradlew assembleDebugAndroidTest
./gradlew assembleDebug
```

Expected: PASS for unit tests and successful compile of instrumentation tests/app.

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/com/cyj4215/libretvmobile/player \
  app/src/main/java/com/cyj4215/libretvmobile/PlayerActivity.kt \
  app/src/main/AndroidManifest.xml \
  app/src/test/java/com/cyj4215/libretvmobile/player \
  app/src/androidTest/java/com/cyj4215/libretvmobile/player
git commit -m "feat: unify vod and live player controls"
```

---

### Task 18: Integrate, document, and verify the 2.0 release

**Files:**
- Modify: `app/build.gradle.kts`
- Modify: `README.md`
- Modify: `docs/superpowers/specs/2026-12-07-libretv-mobile-2.0-design.md` only if implementation exposes a real contradiction
- Test: all existing tests plus any new tests
- Verify: `app/build/outputs/apk/...`

**Interfaces:**
- Consumes: all previous tasks.
- Produces: installable `2.0.0` debug/release APK, updated user documentation, and final verification report.

- [ ] **Step 1: Bump application version**

Set `versionCode = 2`, `versionName = "2.0.0"`.

- [ ] **Step 2: Update README**

Document:
- Paper/ink visual mode and theme setting.
- Discovery sources and click-to-search behavior.
- VOD container matrix and WebView compatibility fallback.
- Live M3U/HLS/HTTP-FLV/EPG behavior.
- No subtitles/downloads/casting, local-only data, and known device codec limits.
- JDK 17 requirement.

- [ ] **Step 3: Run the complete verification suite**

Run:

```bash
./gradlew testDebugUnitTest lint assembleDebug
git diff --check
git status --short
```

Expected: all tests/lint/build pass; no whitespace errors; only intended files are modified. If a physical device/emulator is available, also run `connectedDebugAndroidTest` and record the device name/API level.

- [ ] **Step 4: Build/verify the release artifact**

If signing env is configured:

```bash
./gradlew assembleRelease
```

Verify the APK exists and is signed. If signing is unavailable locally, rely on the existing GitHub Actions signing path and state that local release signing was not verified.

- [ ] **Step 5: Manual acceptance pass**

On the Redmi Turbo 4 Pro or available emulator/device verify:

```text
login → discovery → click card → search → detail → VOD play
HLS / MP4 / WebM / Ogg / MPEG-TS / FLV routes
aspect menu all seven modes
native failure → proxy → Web compatibility fallback
live subscription → channel list → HLS/FLV play → EPG → channel switch
PiP / rotation / system bars / session expiry / network failure
```

Expected: every path has a visible retry or change-source/channel action; no secrets appear in logs.

- [ ] **Step 6: Commit**

```bash
git add app/build.gradle.kts README.md
git commit -m "chore: prepare LibreTV Mobile 2.0 release"
```

---

## Self-Review Checklist

- [ ] Spec coverage: Task 2–4 covers paper/ink and navigation; Tasks 5–9 discovery and search; Tasks 10 and 14–17 playback contract/routing/fallback/player; Tasks 11–13 live catalog/sources/EPG; Task 18 release.
- [ ] Step scan: every implementation step names an exact file/signature; every test step names a test and expected result; no TBD or undecided placeholder remains.
- [ ] Type consistency: `RecommendPreference`, `LiveChannel`, `LiveEpg`, `PlaybackRequest.Vod`, `PlaybackRequest.Live`, `PlaybackSession`, `MediaRoute`, and `FallbackAction` names are used consistently.
- [ ] Review focus coverage: no-source search is pinned in Task 9; live timeouts in Tasks 14/15; unknown media in Task 14; fallback safety in Tasks 15/17; VOD/live lifecycle separation in Tasks 16/17.
- [ ] Proportion: tasks contain signatures and assertions, not full implementation bodies; UI pixel values and buffer tuning remain builder-owned.
