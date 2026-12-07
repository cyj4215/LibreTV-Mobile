# LibreTV Mobile Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a sideloadable native Android client that logs into a self-hosted LibreTV 2.24.3 server, searches and browses its resources, and plays HLS/MP4 with a complete touch-first Media3 player.

**Architecture:** Single-module Kotlin + Jetpack Compose app. A focused data layer talks to LibreTV HTTP APIs through OkHttp, stores only non-sensitive preferences and encrypted session cookies locally, and feeds screen-specific ViewModels. `MainActivity` hosts the Compose navigation flow; `PlayerActivity` owns a Media3 `ExoPlayer`, a disabled-controller `PlayerView`, and a Compose control/gesture overlay.

**Tech Stack:** JDK 17, Gradle 8.13, AGP 8.13.2, Kotlin/Compose compiler 2.2.10, compile/target SDK 36, min SDK 26, Compose BOM 2026.03.01, Navigation Compose 2.9.8, Lifecycle Compose 2.10.0, DataStore 1.3.0, Media3 1.11.1 including `media3-datasource-okhttp`, OkHttp 5.3.2, Coil 3.3.0, Coroutines 1.10.2, JUnit 4.13.2, MockWebServer 5.3.2, coroutines-test.

**Spec:** `docs/superpowers/specs/2026-12-07-libretv-mobile-design.md`

## Global Constraints

- Application ID and namespace: `com.cyj4215.libretvmobile`.
- Display name: `LibreTV Mobile`; mark it clearly as an unofficial client.
- `minSdk = 26`, `compileSdk = 36`, `targetSdk = 36`.
- JDK 17, Gradle 8.13, AGP 8.13.2, Kotlin/Compose plugin 2.2.10.
- LibreTV compatibility baseline: official Next.js `2.24.3`, commit `f1e98e9d0977bd135ac125c7cabe86ebdca89935`.
- Credentials: never persist the server password; persist only `ltv_session`, encrypted with Android Keystore.
- Cookie scope: send `ltv_session` only to the configured LibreTV origin, including `/api/proxy`; never send it to third-party media CDNs.
- HTTP server URLs are allowed only with an explicit warning; TLS validation must never be disabled.
- First release excludes live TV, offline downloads, casting, cloud sync, WebView playback, and recommendations.
- No analytics, telemetry, ads, or unnecessary permissions.
- Repository license: GPL-3.0. Preserve LibreTV/DpadTV attribution and third-party notices.
- CI must run JVM tests, Android Lint, and produce an installable APK. Emulator UI tests are optional.
- Keep files focused; do not create giant Activities or ViewModels.

## Review Focus

- **Server URL edge cases:** preserve reverse-proxy subpaths while joining `/api/*` correctly; test a base URL with a path, trailing slash, missing scheme, and invalid scheme.
- **Session lifecycle:** 401 after restart must clear the stale session and return to login without losing the server URL; test this flow with a saved stale cookie.
- **Cookie leakage:** direct requests to third-party video hosts must never include `ltv_session`; test with two MockWebServer hosts.
- **Playback recovery:** a network/HLS error may retry once through `/api/proxy`; a second failure must stop and surface actionable UI instead of looping.
- **Player lifecycle:** rotation, background/PiP, and Activity recreation must save progress and release/restore the player without duplicate playback or leaked resources.

## File Structure Map

```text
.
├── .github/workflows/android.yml
├── .gitignore
├── LICENSE
├── README.md
├── THIRD_PARTY_NOTICES.md
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
├── gradle/libs.versions.toml
├── gradle/wrapper/gradle-wrapper.properties
├── gradlew
├── scripts/generate-signing-key.sh
├── app/build.gradle.kts
├── app/proguard-rules.pro
└── app/src/
    ├── main/
    │   ├── AndroidManifest.xml
    │   ├── java/com/cyj4215/libretvmobile/
    │   │   ├── LibreTvApplication.kt
    │   │   ├── MainActivity.kt
    │   │   ├── PlayerActivity.kt
    │   │   ├── di/AppContainer.kt
    │   │   ├── data/api/{ApiModels.kt,ApiResult.kt,LibreTvApi.kt,LibreTvApiClient.kt,LibreTvJson.kt,UrlNormalizer.kt}
    │   │   ├── data/local/{AppPreferences.kt,HistoryStore.kt,SecureSessionStore.kt,SessionCipher.kt}
    │   │   ├── data/repository/{LibreTvRepository.kt,PlaybackRepository.kt,SourceMerger.kt}
    │   │   ├── player/{PlaybackContract.kt,PlayerController.kt,PlayerUiState.kt,PlayerScreen.kt,PlayerControls.kt,PlayerGestureOverlay.kt,EpisodeSheet.kt,SeekGestureMath.kt,PlaybackHttp.kt,ProxyFallbackPolicy.kt}
    │   │   ├── ui/AppTheme.kt
    │   │   ├── ui/navigation/AppNavHost.kt
    │   │   ├── ui/screens/setup/{SetupScreen.kt,SetupViewModel.kt}
    │   │   ├── ui/screens/home/{HomeScreen.kt,HomeViewModel.kt}
    │   │   ├── ui/screens/search/{SearchScreen.kt,SearchViewModel.kt,SearchGrouping.kt}
    │   │   ├── ui/screens/detail/{DetailScreen.kt,DetailViewModel.kt}
    │   │   ├── ui/screens/sources/{SourcesScreen.kt,SourcesViewModel.kt}
    │   │   ├── ui/screens/settings/{SettingsScreen.kt,SettingsViewModel.kt}
    │   │   └── ui/components/{PosterCard.kt,LoadingState.kt,ErrorState.kt,ConfirmDialog.kt}
    │   └── res/{values,drawable,mipmap-anydpi-v26,xml}/...
    ├── test/java/com/cyj4215/libretvmobile/...
    └── androidTest/java/com/cyj4215/libretvmobile/...
```

---

### Task 1: Bootstrap the Android project and CI shell

**Files:**
- Create: `.gitignore`, `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `gradle/libs.versions.toml`
- Preserve: `AGENTS.md`; ignore the personal `AGENTS.global.md` file
- Create: `app/build.gradle.kts`, `app/proguard-rules.pro`, `app/src/main/AndroidManifest.xml`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/LibreTvApplication.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/MainActivity.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/ui/AppTheme.kt`
- Create: `app/src/main/res/values/strings.xml`, `app/src/main/res/values/themes.xml`
- Create: `app/src/test/java/com/cyj4215/libretvmobile/BuildSmokeTest.kt`
- Create: `.github/workflows/android.yml`

**Interfaces:**
- Consumes: nothing.
- Produces: buildable Compose app with `MainActivity`; version catalog aliases used by all later tasks.

- [ ] **Step 1: Install/verify JDK 17 and Android SDK 36 on the development host**

Run:

```bash
java -version
test -d "${ANDROID_HOME:-$HOME/Library/Android/sdk}/platforms/android-36"
```

Expected: Java reports 17.x and the SDK directory exists. If missing, install JDK 17 and Android SDK Platform 36 before continuing.

- [ ] **Step 2: Create the Gradle wrapper and version catalog**

Use exactly the versions in the Global Constraints. Include aliases for Compose BOM, activity-compose, lifecycle, navigation, DataStore, Media3 (including `media3-datasource-okhttp`), OkHttp, Coil, coroutines, coroutines-test, JUnit, MockWebServer, and Compose UI Test. Enable `buildConfig = true` and add `buildConfigField("int", "MIN_SDK_VERSION", "26")` for the smoke test. Add `.gradle/`, `build/`, `*/build/`, `local.properties`, `.signing/`, and `AGENTS.global.md` to `.gitignore`.

- [ ] **Step 3: Add a minimal Compose shell**

`MainActivity` displays `LibreTV Mobile` and the text `尚未连接服务器`. `LibreTvApplication` exists as the future container owner. The manifest declares only `INTERNET` and `ACCESS_NETWORK_STATE`, sets `usesCleartextTraffic="true"`, and uses the app theme.

- [ ] **Step 4: Add a failing build smoke test**

Test name: `buildConfiguration_hasExpectedApplicationContract()`.

Assertions:

```kotlin
assertEquals("com.cyj4215.libretvmobile", BuildConfig.APPLICATION_ID)
assertEquals(26, BuildConfig.MIN_SDK_VERSION)
```

- [ ] **Step 5: Run the smoke test and debug build**

Run:

```bash
./gradlew testDebugUnitTest assembleDebug
```

Expected: `BUILD SUCCESSFUL`; the smoke test passes; an APK exists under `app/build/outputs/apk/debug/`.

- [ ] **Step 6: Add the initial GitHub Actions workflow**

The workflow installs JDK 17 and Android SDK 36, runs `./gradlew testDebugUnitTest lint assembleDebug`, and uploads `app/build/outputs/apk/debug/*.apk`. It runs on push and `workflow_dispatch`.

- [ ] **Step 7: Commit**

```bash
git add .
git commit -m "chore: bootstrap Android app and CI"
```

---

### Task 2: URL normalization, API models, and tolerant JSON parsing

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/api/ApiResult.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/api/ApiModels.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/api/UrlNormalizer.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/api/LibreTvJson.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/data/api/UrlNormalizerTest.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/data/api/LibreTvJsonTest.kt`

**Interfaces:**
- Consumes: Android `org.json`, Kotlin standard library.
- Produces:

```kotlin
enum class SourceOrigin { SERVER_DEFAULT, SERVER_SUBSCRIPTION, MANUAL }

data class SubscriptionConfig(val url: String, val name: String = "")

data class SourceConfig(
    val id: String,
    val key: String = "",
    val name: String,
    val url: String,
    val detail: String = "",
    val isAdult: Boolean = false,
    val enabled: Boolean = true,
    val origins: Set<SourceOrigin> = setOf(SourceOrigin.MANUAL),
    val sortOrder: Int = 0,
)

data class AppStatus(
    val passwordRequired: Boolean,
    val verified: Boolean,
    val version: String,
    val defaultSources: List<SourceConfig>,
    val defaultSubscriptions: List<SubscriptionConfig>,
)

data class SearchItem(
    val sourceKey: String,
    val sourceName: String,
    val sourceUrl: String,
    val vodId: String,
    val name: String,
    val pic: String,
    val typeName: String,
    val year: String,
    val area: String,
    val remarks: String,
)

data class VideoInfo(
    val title: String,
    val cover: String,
    val description: String,
    val remarks: String,
    val year: String,
    val area: String,
    val actor: String,
)

data class VideoDetail(val episodes: List<String>, val info: VideoInfo)

data class SearchResult(val items: List<SearchItem>, val failedSources: Int)

object UrlNormalizer {
    fun normalizeBaseUrl(input: String): Result<String>
    fun apiUrl(baseUrl: String, path: String): String
    fun canonicalSourceUrl(input: String): Result<String>
    fun isSameOrigin(first: String, second: String): Boolean
    fun sourceId(url: String): String
}

object LibreTvJson {
    fun parseStatus(body: String): AppStatus
    fun parseSearch(body: String): SearchResult
    fun parseDetail(body: String): VideoDetail
    fun parseSourceList(body: String, origin: SourceOrigin = SourceOrigin.MANUAL): List<SourceConfig>
    fun parseSubscriptions(value: JSONArray?): List<SubscriptionConfig>
}
```

- [ ] **Step 1: Write failing URL tests**

Tests:
- `normalizeBaseUrl_addsHttpsAndRemovesTrailingSlash()`
- `normalizeBaseUrl_preservesReverseProxyPath()`
- `normalizeBaseUrl_allowsHttpAndRejectsFtp()`
- `apiUrl_joinsBasePathAndApiPathWithoutDoubleSlash()`
- `sourceId_isStableAcrossHostCaseAndTrailingSlash()`

Assert `https://tv.example.com/libretv/` becomes `https://tv.example.com/libretv`, and its status URL is `https://tv.example.com/libretv/api/status`.

- [ ] **Step 2: Run the URL tests to see them fail**

Run:

```bash
./gradlew testDebugUnitTest --tests '*UrlNormalizerTest'
```

Expected: compilation failure because `UrlNormalizer` does not exist.

- [ ] **Step 3: Implement `UrlNormalizer`**

Use `java.net.URI`; accept only `http` and `https`; preserve the path; strip fragment and query from the base URL; normalize host casing and trailing slash.

- [ ] **Step 4: Write failing parser tests**

Tests:
- `parseStatus_acceptsStringAndObjectSubscriptions()`
- `parseStatus_ignoresUnknownOptionalFields()`
- `parseSearch_returnsItemsAndFailureCount()`
- `parseSearch_missingSourceUrlUsesEmptyString()`
- `parseSourceList_preservesKeyAndOrigin()`
- `parseDetail_returnsEpisodeUrlsAndInfo()`
- `parseDetail_rejectsEmptyEpisodeList()`
- `parseSourceList_acceptsLibreTvAndTvBoxShapes()`

Include one fixture where `defaultSubscriptions` mixes `"https://a"` and `{"url":"https://b","name":"B"}`.

- [ ] **Step 5: Run parser tests to see them fail**

Run:

```bash
./gradlew testDebugUnitTest --tests '*LibreTvJsonTest'
```

Expected: compilation failure because `LibreTvJson` and models do not exist.

- [ ] **Step 6: Implement models and parsers**

`parseDetail` must throw a typed `ParseException` when no episode URL is present. Optional strings default to `""`; arrays default to empty. Generate source IDs from the canonical source URL only, so duplicate provenance entries merge to the same ID.

- [ ] **Step 7: Run both test classes and commit**

Run:

```bash
./gradlew testDebugUnitTest --tests '*UrlNormalizerTest' --tests '*LibreTvJsonTest'
git add app/src/main/java/com/cyj4215/libretvmobile/data/api app/src/test/java/com/cyj4215/libretvmobile/data/api
git commit -m "feat: add LibreTV models and parsers"
```

---

### Task 3: LibreTV HTTP client, authentication, and error mapping

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/api/LibreTvApiClient.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/api/LibreTvApi.kt`
- Create: `app/src/test/java/com/cyj4215/libretvmobile/data/api/LibreTvApiTest.kt`
- Modify: `app/build.gradle.kts` to add MockWebServer as a test dependency.

**Interfaces:**
- Consumes: `AppStatus`, `SearchResult`, `VideoDetail`, `SearchItem`, `SourceConfig`, `ApiResult`, `LibreTvJson`, `UrlNormalizer`.
- Produces:

```kotlin
interface LibreTvApiClient {
    val baseUrl: String
    suspend fun status(): ApiResult<AppStatus>
    suspend fun login(password: String): ApiResult<AppStatus>
    suspend fun search(keyword: String, sources: List<SourceConfig>): ApiResult<SearchResult>
    suspend fun detail(vodId: String, source: SourceConfig): ApiResult<VideoDetail>
    suspend fun subscriptionSources(url: String): ApiResult<List<SourceConfig>>
    fun proxyUrl(original: String): String
    fun clearSession()
}

class LibreTvApi(
    override val baseUrl: String,
    client: OkHttpClient,
    sessionCookieProvider: () -> String?,
    sessionCookieWriter: (String?) -> Unit,
) : LibreTvApiClient
```

- [ ] **Step 1: Write failing authentication tests**

Tests:
- `login_postsJsonAndPersistsLtvSessionCookie()`
- `status_afterLogin_sendsCookieHeader()`
- `login_http401_mapsToAuthenticationFailure()`
- `login_http429_mapsToRateLimitMessage()`

Use `MockWebServer`; assert the login body equals `{"password":"secret"}` and subsequent `/api/status` includes `Cookie: ltv_session=abc`.

- [ ] **Step 2: Run tests and confirm they fail**

Run:

```bash
./gradlew testDebugUnitTest --tests '*LibreTvApiTest'
```

Expected: compilation failure because the API client does not exist.

- [ ] **Step 3: Implement login and status**

Execute OkHttp calls on `Dispatchers.IO`. Capture only the `ltv_session` cookie value from `Set-Cookie`. Store it via `sessionCookieWriter`.

- [ ] **Step 4: Write failing contract tests for search, detail, and subscriptions**

Tests:
- `search_sendsEnabledSourcesAndFilterAdultFalse()`
- `search_httpPartialFailure_returnsSuccessfulItems()`
- `detail_encodesSourceJsonAndIdInQuery()`
- `subscriptionSources_encodesRemoteUrl()`
- `malformedJson_mapsToParseFailure()`

For detail, assert `request.requestUrl!!.queryParameter("id") == "123"` and decode `source` back to the expected JSON object.

- [ ] **Step 5: Implement the remaining API methods and error mapper**

Map 401 to an authentication failure, 429 to rate limit, 503 to server-missing-password, other non-2xx to HTTP failure, IO exceptions to network failure, and JSON exceptions to parse failure.

- [ ] **Step 6: Run the API tests and commit**

```bash
./gradlew testDebugUnitTest --tests '*LibreTvApiTest'
git add app/build.gradle.kts app/src/main/java/com/cyj4215/libretvmobile/data/api app/src/test/java/com/cyj4215/libretvmobile/data/api
git commit -m "feat: add authenticated LibreTV API client"
```

---

### Task 4: Preferences, encrypted session storage, and history persistence

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/local/AppPreferences.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/local/SessionCipher.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/local/SecureSessionStore.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/local/HistoryStore.kt`
- Create: `app/src/main/res/xml/data_extraction_rules.xml`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/data/local/HistoryCodecTest.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/data/local/AppPreferencesTest.kt`
- Test: `app/src/androidTest/java/com/cyj4215/libretvmobile/data/local/KeystoreSessionCipherTest.kt`

**Interfaces:**
- Consumes: DataStore, Android Keystore, JSON models.
- Produces:

```kotlin
data class PlaybackSettings(
    val autoplayNext: Boolean = true,
    val resumeEnabled: Boolean = true,
    val resumeThresholdMs: Long = 5_000,
)

data class HistoryEntry(
    val title: String,
    val cover: String,
    val source: SourceConfig,
    val vodId: String,
    val episodes: List<String>,
    val episodeIndex: Int,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
)

interface SessionCipher {
    fun encrypt(plainText: String): String
    fun decrypt(encoded: String): String
}

class AppPreferences(context: Context) {
    val serverUrl: Flow<String>
    val sources: Flow<List<SourceConfig>>
    val settings: Flow<PlaybackSettings>
    suspend fun setServerUrl(value: String)
    suspend fun setSources(value: List<SourceConfig>)
    suspend fun updateSettings(value: PlaybackSettings)
    suspend fun clearServerConfig()
}

class SecureSessionStore(context: Context) {
    val cookie: Flow<String?>
    suspend fun saveCookie(value: String)
    suspend fun readCookie(): String?
    suspend fun clear()
}

class HistoryStore(context: Context) {
    val history: Flow<List<HistoryEntry>>
    suspend fun upsert(entry: HistoryEntry)
    suspend fun progressFor(playUrl: String): Long
    suspend fun saveProgress(playUrl: String, positionMs: Long)
    suspend fun clearProgress(playUrl: String)
    suspend fun clearHistory()
}
```

- [ ] **Step 1: Write failing codec and preference tests**

Tests:
- `historyCodec_roundTripsEpisodesAndProgress()`
- `historyCodec_dropsMalformedEntriesAndKeepsOthers()`
- `playbackSettings_defaultsMatchSpec()`
- `sourceList_roundTripsOriginEnableStateAndOrder()`

Use a temporary DataStore file and `runTest`.

- [ ] **Step 2: Run the tests to see them fail**

```bash
./gradlew testDebugUnitTest --tests '*HistoryCodecTest' --tests '*AppPreferencesTest'
```

Expected: compilation failure.

- [ ] **Step 3: Implement preferences and history JSON codecs**

Store sources and history as JSON strings inside Preferences DataStore. Keep at most 50 history entries, newest first. Hash playback URLs with SHA-256 for progress keys.

- [ ] **Step 4: Write the failing Keystore round-trip test**

Test name: `keystoreCipher_encryptsAndDecryptsSessionCookie()`.

Assert ciphertext is not equal to plaintext and decrypts back to `ltv_session=abc.def`.

- [ ] **Step 5: Implement `SessionCipher` and `SecureSessionStore`**

Use an Android Keystore AES-GCM key with alias `libretv_mobile_session_v1`. Encode nonce + ciphertext as Base64. `SecureSessionStore.clear()` removes both the encrypted value and the Keystore key reference.

- [ ] **Step 6: Exclude the session DataStore from backup**

Configure `android:dataExtractionRules` and exclude `datastore/secure_session.preferences_pb` from cloud backup and device transfer.

- [ ] **Step 7: Run JVM tests, compile Android tests, and commit**

```bash
./gradlew testDebugUnitTest :app:compileDebugAndroidTestKotlin
git add app/src/main app/src/test app/src/androidTest
git commit -m "feat: persist preferences, history, and encrypted session"
```

---

### Task 5: Repository, connection workflow, and source merging

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/repository/SourceMerger.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/repository/LibreTvRepository.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/di/AppContainer.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/data/repository/SourceMergerTest.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/data/repository/LibreTvRepositoryTest.kt`

**Interfaces:**
- Consumes: `LibreTvApiClient`, `LibreTvApi`, `AppPreferences`, `SecureSessionStore`, `LibreTvJson`.
- Produces:

```kotlin
sealed interface ConnectResult {
    data class Connected(val status: AppStatus) : ConnectResult
    data object NotConfigured : ConnectResult
    data class PasswordRequired(val baseUrl: String) : ConnectResult
    data class Failure(
        val message: String,
        val requiresLogin: Boolean = false,
        val baseUrl: String? = null,
    ) : ConnectResult
}

interface ConnectionRepository {
    suspend fun loadSavedSession(): ConnectResult
    suspend fun connect(baseUrl: String, password: String?): ConnectResult
}

object SourceMerger {
    fun merge(
        current: List<SourceConfig>,
        serverDefaults: List<SourceConfig>,
        subscriptionSources: List<SourceConfig>,
        manual: List<SourceConfig>,
    ): List<SourceConfig>
}

class LibreTvRepository(
    private val apiFactory: (
        baseUrl: String,
        cookieProvider: () -> String?,
        cookieWriter: (String?) -> Unit,
    ) -> LibreTvApiClient,
    private val preferences: AppPreferences,
    private val sessionStore: SecureSessionStore,
) {
    suspend fun loadSavedSession(): ConnectResult
    suspend fun connect(baseUrl: String, password: String?): ConnectResult
    suspend fun refreshSources(status: AppStatus): ApiResult<List<SourceConfig>>
    suspend fun search(keyword: String): ApiResult<SearchResult>
    suspend fun detail(item: SearchItem): ApiResult<VideoDetail>
    fun resolveSource(item: SearchItem): SourceConfig?
    suspend fun addManualSource(name: String, url: String, detail: String)
    suspend fun setSourceEnabled(id: String, enabled: Boolean)
    suspend fun logout()
}
```

- [ ] **Step 1: Write failing source-merge tests**

Tests:
- `mergeSources_preservesManualEntriesAndEnableState()`
- `mergeSources_deduplicatesSameCanonicalUrlAcrossProvenance()`
- `mergeSources_removesMissingServerDefaultsButKeepsManualEntries()`
- `mergeSources_ordersServerSourcesBeforeManualSources()`

- [ ] **Step 2: Run tests and confirm failure**

```bash
./gradlew testDebugUnitTest --tests '*SourceMergerTest'
```

- [ ] **Step 3: Implement `SourceMerger`**

Match by canonical source URL. Preserve `enabled` and `sortOrder` from current entries. Merge provenance records for duplicates. Give new server sources stable IDs.

- [ ] **Step 4: Write failing repository tests with a fake API**

Tests:
- `loadSavedSession_withoutServer_returnsNotConfigured()`
- `connect_statusWithoutPassword_savesServerAndSources()`
- `connect_statusWithPasswordRequired_returnsPasswordRequired()`
- `connect_loginFailure_keepsPreviousSession()`
- `loadSavedSession_http401_clearsSessionButKeepsServerUrl()`
- `refreshSources_loadsDefaultAndSubscriptionSourcesOnce()`
- `detail_withoutSourceUrl_resolvesSourceByKeyOrName()`
- `detail_withUnknownSource_returnsActionableFailure()`

- [ ] **Step 5: Implement repository connection behavior**

Persist the server URL only after `/api/status` succeeds. On login, save the encrypted cookie and then read `/api/status` again. Deduplicate subscription URLs before fetching. Resolve a search item's source by `sourceUrl`, then `sourceKey`, then source name.

- [ ] **Step 6: Implement `AppContainer` with manual factories**

Expose the DataStore instances, OkHttp client, repository, and a `currentApi` accessor used by the player. No service locator globals beyond the application-level container.

- [ ] **Step 7: Run tests and commit**

```bash
./gradlew testDebugUnitTest --tests '*SourceMergerTest' --tests '*LibreTvRepositoryTest'
git add app/src/main app/src/test
git commit -m "feat: add connection repository and source merging"
```

---

### Task 6: Compose shell, navigation, and setup/login screen

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/ui/navigation/AppNavHost.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/setup/SetupViewModel.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/setup/SetupScreen.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/ui/components/LoadingState.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/ui/components/ErrorState.kt`
- Modify: `MainActivity.kt`, `LibreTvApplication.kt`, `AppTheme.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/ui/screens/setup/SetupViewModelTest.kt`
- Test: `app/src/androidTest/java/com/cyj4215/libretvmobile/ui/screens/setup/SetupScreenTest.kt`

**Interfaces:**
- Consumes: `LibreTvRepository`, `ConnectResult`, Compose Navigation.
- Produces:

```kotlin
sealed interface SetupUiState {
    data object Idle : SetupUiState
    data object Probing : SetupUiState
    data class NeedsPassword(val baseUrl: String) : SetupUiState
    data object LoggingIn : SetupUiState
    data class Connected(val status: AppStatus) : SetupUiState
    data class Error(val message: String, val canRetry: Boolean = true) : SetupUiState
}

class SetupViewModel(repository: ConnectionRepository) : ViewModel() {
    val state: StateFlow<SetupUiState>
    val serverInput: StateFlow<String>
    val passwordInput: StateFlow<String>
    val passwordRequired: StateFlow<Boolean>
    fun loadSavedSession()
    fun onServerChanged(value: String)
    fun onPasswordChanged(value: String)
    fun connect()
    fun login()
}
```

- [ ] **Step 1: Write failing ViewModel tests**

Tests:
- `connect_passwordRequired_showsPasswordStep()`
- `connect_loginSuccess_emitsConnected()`
- `connect_networkFailure_emitsRetryableError()`
- `emptyServer_doesNotCallRepository()`

- [ ] **Step 2: Run the tests to see them fail**

```bash
./gradlew testDebugUnitTest --tests '*SetupViewModelTest'
```

- [ ] **Step 3: Implement `SetupViewModel` and navigation state**

Use a private `_state = MutableStateFlow`; prevent duplicate connect/login taps while loading. Do not retain password after a successful login.

- [ ] **Step 4: Build the setup UI**

The screen must include the server URL field, conditional password field, HTTPS/HTTP warning, connect/login button, loading state, and an error card with retry. Use Material 3 and 48dp minimum touch targets.

- [ ] **Step 5: Wire `AppNavHost` and saved-session startup**

Startup calls `loadSavedSession()`: `Connected` navigates to home, `PasswordRequired` stays on setup, `Failure(requiresLogin=true)` shows login, and network failures permit retry.

- [ ] **Step 6: Add the Compose setup test**

Test `setupScreen_serverFieldAndConnectButtonAreDisplayed()` and `setupScreen_passwordFieldAppearsAfterPasswordRequired()` using a fake setup state.

- [ ] **Step 7: Run unit tests, build, and commit**

```bash
./gradlew testDebugUnitTest assembleDebug
git add app/src/main app/src/test app/src/androidTest
git commit -m "feat: add app shell and setup flow"
```

---

### Task 7: Home, recent history, search, and result grouping

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/home/HomeViewModel.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/home/HomeScreen.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/search/SearchGrouping.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/search/SearchViewModel.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/search/SearchScreen.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/ui/components/PosterCard.kt`
- Modify: `AppNavHost.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/ui/screens/search/SearchGroupingTest.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/ui/screens/search/SearchViewModelTest.kt`

**Interfaces:**
- Consumes: `LibreTvRepository`, `HistoryStore`, `SearchItem`.
- Produces:

```kotlin
data class SearchGroup(
    val title: String,
    val preferredItem: SearchItem,
    val sources: List<SearchItem>,
)

object SearchGrouping {
    fun group(items: List<SearchItem>): List<SearchGroup>
}

sealed interface SearchUiState {
    data object Idle : SearchUiState
    data object Loading : SearchUiState
    data class Success(val groups: List<SearchGroup>, val failedSources: Int) : SearchUiState
    data class Error(val message: String) : SearchUiState
}

interface SearchRepository {
    suspend fun search(keyword: String): ApiResult<SearchResult>
}

class SearchViewModel(repository: SearchRepository) : ViewModel() {
    val state: StateFlow<SearchUiState>
    fun search(query: String)
    fun retry()
}
```

- [ ] **Step 1: Write failing grouping tests**

Tests:
- `groupSearchResults_mergesSameNormalizedTitleAcrossSources()`
- `groupSearchResults_keepsDifferentYearsAsSeparateGroups()`
- `groupSearchResults_ordersGroupsByOriginalResultOrder()`
- `groupSearchResults_deduplicatesSameSourceAndVodId()`

- [ ] **Step 2: Implement `SearchGrouping` and run tests**

```bash
./gradlew testDebugUnitTest --tests '*SearchGroupingTest'
```

Expected: PASS.

- [ ] **Step 3: Write failing search ViewModel tests**

Tests:
- `blankQuery_doesNotCallRepository()`
- `searchSuccess_exposesGroupsAndFailureCount()`
- `searchError_exposesRetryableMessage()`

- [ ] **Step 4: Implement `SearchViewModel`**

Use a request token so an older search response cannot overwrite a newer one. Cancel the prior coroutine when a new query starts.

- [ ] **Step 5: Build home and search screens**

Home contains a search field, recent-history cards, and navigation to sources/settings. Search screen displays a loading indicator, grouped result cards, source count, and failed-source count. Use Coil for posters with a placeholder and `contentScale = Crop`.

- [ ] **Step 6: Wire navigation**

Home search navigates to the search route with an encoded query. Search result click navigates to detail using the initial `SearchItem` encoded in route arguments.

- [ ] **Step 7: Verify and commit**

```bash
./gradlew testDebugUnitTest --tests '*Search*' assembleDebug
git add app/src/main app/src/test
git commit -m "feat: add home, history, and grouped search"
```

---

### Task 8: Detail screen, episode grid, source switching, and playback request

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/detail/DetailViewModel.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/detail/DetailScreen.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/player/PlaybackContract.kt`
- Modify: `AppNavHost.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/ui/screens/detail/DetailViewModelTest.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/player/PlaybackContractTest.kt`

**Interfaces:**
- Consumes: `LibreTvRepository`, `SearchItem`, `VideoDetail`, `HistoryStore`.
- Produces:

```kotlin
data class PlaybackRequest(
    val title: String,
    val cover: String,
    val source: SourceConfig,
    val vodId: String,
    val episodes: List<String>,
    val initialIndex: Int,
)

object PlaybackContract {
    fun encode(request: PlaybackRequest): Map<String, String>
    internal fun decodeFields(fields: Map<String, String>): PlaybackRequest
    fun decode(extras: Bundle): PlaybackRequest
    fun toIntent(context: Context, request: PlaybackRequest): Intent
}

sealed interface DetailUiState {
    data object Loading : DetailUiState
    data class Success(
        val detail: VideoDetail,
        val currentItem: SearchItem,
        val alternatives: List<SearchItem>,
    ) : DetailUiState
    data class Error(val message: String) : DetailUiState
}

interface DetailRepository : SearchRepository {
    suspend fun detail(item: SearchItem): ApiResult<VideoDetail>
    fun resolveSource(item: SearchItem): SourceConfig?
}

class DetailViewModel(
    initialItem: SearchItem,
    repository: DetailRepository,
) : ViewModel() {
    val state: StateFlow<DetailUiState>
    fun switchSource(item: SearchItem)
    fun findAlternatives()
    fun buildPlaybackRequest(episodeIndex: Int): PlaybackRequest
}
```

- [ ] **Step 1: Write failing detail ViewModel tests**

Tests:
- `initialItem_loadsDetailAndExposesSourceAlternatives()`
- `switchSource_reloadsDetailAndReplacesCurrentItem()`
- `detailEpisodes_empty_showsNoPlayableEpisodesError()`
- `buildPlaybackRequest_keepsSelectedEpisodeIndex()`

- [ ] **Step 2: Run the tests to see them fail**

```bash
./gradlew testDebugUnitTest --tests '*DetailViewModelTest'
```

- [ ] **Step 3: Implement `DetailViewModel`**

Load detail in `init`. Find alternatives by searching the normalized title and matching year/name. Cap alternatives at the current search result set or repository response. Keep the selected item and detail consistent.

- [ ] **Step 4: Write failing playback-contract tests**

Tests:
- `playbackContract_roundTripsAllFields()`
- `playbackContract_preservesNonAsciiTitle()`
- `playbackContract_rejectsEmptyEpisodes()`

- [ ] **Step 5: Implement `PlaybackContract` with JSON-encoded string extras**

Do not pass Cookie or password through Intent extras. Include `episodes` as a JSON array string and validate the initial index range on decode.

- [ ] **Step 6: Build the detail UI**

Display poster, title, metadata, expandable description, source name, “其他来源” action, episode grid, and play button. Disable play when no episodes. Show a loading skeleton and error card with retry. On episode click, launch `PlayerActivity` through `PlaybackContract.toIntent`.

- [ ] **Step 7: Run tests, build, and commit**

```bash
./gradlew testDebugUnitTest --tests '*DetailViewModelTest' --tests '*PlaybackContractTest' assembleDebug
git add app/src/main app/src/test
git commit -m "feat: add detail, episodes, and source switching"
```

---

### Task 9: Playback network scope, proxy fallback policy, and resume repository

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/player/PlaybackHttp.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/player/ProxyFallbackPolicy.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/repository/PlaybackRepository.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/player/PlaybackHttpTest.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/player/ProxyFallbackPolicyTest.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/data/repository/PlaybackRepositoryTest.kt`

**Interfaces:**
- Consumes: OkHttp, Media3 `OkHttpDataSource.Factory`, `HistoryStore`, `AppPreferences`, `LibreTvApiClient`.
- Produces:

```kotlin
class SessionCookieInterceptor(
    private val serverOrigin: String,
    private val cookieProvider: () -> String?,
) : Interceptor

object PlaybackHttp {
    fun createClient(serverOrigin: String, cookieProvider: () -> String?): OkHttpClient
    fun dataSourceFactory(client: OkHttpClient): DataSource.Factory
    fun proxyUrl(serverBaseUrl: String, originalUrl: String): String
}

object ProxyFallbackPolicy {
    fun shouldProxyRetry(error: PlaybackException, alreadyProxied: Boolean): Boolean
    internal fun shouldProxyRetry(errorCode: Int, alreadyProxied: Boolean): Boolean
}

class PlaybackRepository(
    private val historyStore: HistoryStore,
    private val preferences: AppPreferences,
) {
    suspend fun ensureHistoryEntry(request: PlaybackRequest): HistoryEntry
    suspend fun autoplayNextEnabled(): Boolean
    suspend fun createHistoryEntry(request: PlaybackRequest): HistoryEntry
    suspend fun restorePosition(url: String): Long
    suspend fun savePosition(url: String, positionMs: Long, durationMs: Long)
    suspend fun markCompleted(url: String)
    suspend fun recentHistory(): List<HistoryEntry>
}
```

- [ ] **Step 1: Write failing cookie-scope tests**

Tests:
- `cookieInterceptor_addsCookieOnlyToServerOrigin()`
- `cookieInterceptor_doesNotAddCookieToThirdPartyCdn()`
- `cookieInterceptor_addsCookieToServerApiProxyPath()`

Use two local MockWebServer instances so the CDN host is clearly different.

- [ ] **Step 2: Implement `PlaybackHttp` and run the tests**

Use a custom OkHttp interceptor that compares normalized scheme, host, and port. Build a Media3 `OkHttpDataSource.Factory`.

- [ ] **Step 3: Write failing proxy-policy tests**

Tests:
- `networkPlaybackError_retriesProxyOnce()`
- `alreadyProxiedError_doesNotLoop()`
- `decoderError_doesNotProxyRetry()`

- [ ] **Step 4: Implement `ProxyFallbackPolicy`**

Proxy-retry only a bounded set of network, source, and manifest/HLS load errors. Never retry decoder errors. The caller must allow no more than one proxy transition per episode.

- [ ] **Step 5: Write failing resume tests**

Tests:
- `restorePosition_ignoresValuesAtOrBelowFiveSeconds()`
- `restorePosition_ignoresPositionsWithinTenSecondsOfEnd()`
- `savePosition_doesNotOverwriteHistoryWhenUnderThreshold()`
- `completedEpisode_clearsResumePosition()`

- [ ] **Step 6: Implement `PlaybackRepository` and run tests**

```bash
./gradlew testDebugUnitTest --tests '*PlaybackHttpTest' --tests '*ProxyFallbackPolicyTest' --tests '*PlaybackRepositoryTest'
```

- [ ] **Step 7: Commit**

```bash
git add app/src/main app/src/test
git commit -m "feat: add secure playback networking and resume persistence"
```

---

### Task 10: Player Activity, ExoPlayer lifecycle, fullscreen, and orientation

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/player/PlayerUiState.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/player/PlayerController.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/player/PlayerScreen.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/PlayerActivity.kt`
- Modify: `app/src/main/AndroidManifest.xml`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/player/PlayerUiStateTest.kt`

**Interfaces:**
- Consumes: `PlaybackRequest`, `PlaybackRepository`, `PlaybackHttp`, `PlaybackFallbackPolicy`, Media3.
- Produces:

```kotlin
data class PlayerUiState(
    val title: String,
    val episodeIndex: Int,
    val episodeCount: Int,
    val isPlaying: Boolean,
    val isBuffering: Boolean,
    val positionMs: Long,
    val durationMs: Long,
    val bufferedMs: Long,
    val speed: Float,
    val aspectMode: AspectMode,
    val controlsVisible: Boolean,
    val errorMessage: String?,
    val message: String? = null,
)

enum class AspectMode { FIT, CROP, STRETCH }

class PlayerController(
    private val context: Context,
    private val request: PlaybackRequest,
    private val playbackRepository: PlaybackRepository,
    private val dataSourceFactory: DataSource.Factory,
    private val proxyUrlBuilder: (String) -> String,
) {
    val player: ExoPlayer
    val state: StateFlow<PlayerUiState>
    fun togglePlayPause()
    fun seekTo(positionMs: Long)
    fun seekBy(deltaMs: Long)
    fun setSpeed(speed: Float)
    fun setAspectMode(mode: AspectMode)
    fun playIndex(index: Int, saveCurrent: Boolean = true)
    fun release()
}
```

- [ ] **Step 1: Write failing player-state tests**

Tests:
- `formatClock_handlesMinutesAndHours()`
- `playerUiState_progressFractionClampsToZeroAndOne()`
- `nextEpisodeDisabledAtLastIndex()`

- [ ] **Step 2: Implement `PlayerUiState` and `PlayerController` creation**

Use `ExoPlayer.Builder`, `MediaItem.fromUri`, `DefaultLoadControl`, HLS modules, and the Task 9 `OkHttpDataSource.Factory`. Observe player state via `Player.Listener` and a 500ms coroutine ticker while active.

- [ ] **Step 3: Add `PlayerActivity`**

`onCreate` decodes `PlaybackRequest`, builds the controller, sets `setContent { PlayerScreen(...) }`, keeps the screen on, hides system bars, and requests landscape by default. `onPause` saves progress. `onStop` pauses playback only when not in PiP. `onDestroy` releases the controller exactly once.

- [ ] **Step 4: Render video with `AndroidView`**

Use `PlayerView` with `useController = false`, `resizeMode` updated from `AspectMode`, and a black background. Add a Compose loading/error overlay; do not put video inside a scrollable container.

- [ ] **Step 5: Handle Activity configuration and system chrome**

Declare `configChanges` needed for rotation. Restore system bars and orientation policy on finish. Add PiP support flags but leave the actual PiP action for Task 11.

- [ ] **Step 6: Run unit tests, build, and commit**

```bash
./gradlew testDebugUnitTest assembleDebug
git add app/src/main app/src/test
git commit -m "feat: add native Media3 player shell"
```

---

### Task 11: Player controls, gestures, speed, aspect, rotation, and PiP

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/player/SeekGestureMath.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/player/PlayerGestureOverlay.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/player/PlayerControls.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/player/EpisodeSheet.kt`
- Modify: `PlayerScreen.kt`, `PlayerController.kt`, `PlayerActivity.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/player/SeekGestureMathTest.kt`
- Test: `app/src/androidTest/java/com/cyj4215/libretvmobile/player/PlayerControlsTest.kt`

**Interfaces:**
- Consumes: `PlayerUiState`, `PlayerController`, `PlaybackRequest`.
- Produces:

```kotlin
data class DragResult(
    val finalPositionMs: Long,
    val deltaMs: Long,
)

object SeekGestureMath {
    fun dragSeek(startMs: Long, dragFraction: Float, durationMs: Long): DragResult
    fun doubleTapSeek(positionMs: Long, deltaMs: Long, durationMs: Long): Long
}

enum class VerticalGestureTarget { BRIGHTNESS, VOLUME }

fun verticalGestureTarget(x: Float, width: Float): VerticalGestureTarget
```

- [ ] **Step 1: Write failing gesture and control tests**

Tests:
- `dragSeek_mapsHalfWidthToHalfDuration()`
- `dragSeek_clampsBeforeZeroAndAfterDuration()`
- `doubleTapSeek_clampsAtEndAndStart()`
- `verticalGestureTarget_usesLeftForBrightnessAndRightForVolume()`
- `speedOptions_containsSpecifiedValues()`

- [ ] **Step 2: Run tests to see them fail**

```bash
./gradlew testDebugUnitTest --tests '*SeekGestureMathTest'
```

- [ ] **Step 3: Implement gesture math and overlay**

Use one pointer-input detector per overlay: tap/double-tap/long-press handling and drag handling must not intercept taps on visible controls. During horizontal drag, update only a preview time; commit on drag end. Use `AudioManager` for media volume and `Window.attributes.screenBrightness` for brightness.

- [ ] **Step 4: Implement control overlay**

Add back/title, play/pause, previous/next, custom seek bar with buffered range, time text, episode sheet button, speed selector, aspect selector, rotate button, and PiP button. Auto-hide after 3 seconds while playing; stay visible while paused or errored. Use 48dp targets.

- [ ] **Step 5: Implement episode sheet and long-press 2x**

The sheet lists every episode and highlights the current one. Long press sets 2x only while gesture is held, then restores the user-selected speed.

- [ ] **Step 6: Implement rotation and PiP**

Rotate toggles sensor landscape and portrait without recreating playback. PiP uses the video aspect ratio and hides controls. If `enterPictureInPictureMode` is unavailable or fails, reveal a non-blocking message.

- [ ] **Step 7: Add Compose control tests and run build**

Tests: `controls_showPlayWhenPaused()` and `episodeSheet_highlightsCurrentEpisode()`. Run:

```bash
./gradlew testDebugUnitTest :app:compileDebugAndroidTestKotlin assembleDebug
```

- [ ] **Step 8: Commit**

```bash
git add app/src/main app/src/test app/src/androidTest
git commit -m "feat: add touch-first player controls and gestures"
```

---

### Task 12: Resume, auto-next, proxy recovery, and playback completion

**Files:**
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/player/PlayerController.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/player/PlayerScreen.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/player/PlayerActivity.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/player/PlaybackSequenceTest.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/player/PlayerErrorRecoveryTest.kt`

**Interfaces:**
- Consumes: `PlaybackRepository`, `ProxyFallbackPolicy`, `PlaybackHttp`.
- Produces:

```kotlin
data class PlaybackSequence(
    val episodeCount: Int,
    var currentIndex: Int = 0,
) {
    fun canGoNext(): Boolean
    fun canGoPrevious(): Boolean
    fun advance(): Int?
    fun previous(): Int?
}

sealed interface RecoveryDecision {
    data object RetryProxy : RecoveryDecision
    data object WaitForUser : RecoveryDecision
    data object TryNextEpisode : RecoveryDecision
}
```

- [ ] **Step 1: Write failing sequence and recovery tests**

Tests:
- `sequence_advanceStopsAtLastEpisode()`
- `sequence_previousStopsAtFirstEpisode()`
- `networkError_firstAttemptReturnsRetryProxy()`
- `networkError_afterProxyReturnsWaitForUser()`
- `decoderError_returnsWaitForUser()`

- [ ] **Step 2: Implement playback sequencing and error decisions**

On `STATE_ENDED`, advance if auto-play is enabled; otherwise show a replay/next state. On network error, rebuild the current item with the proxy URL only once. On the second failure, stop retrying and show a persistent error card.

- [ ] **Step 3: Integrate resume and history**

Seek to the saved position after `STATE_READY` for the current URL. Save every 5 seconds, on pause, on episode transition, and in `onStop` (including PiP). Create/update a history entry when playback starts; cap history to 50.

- [ ] **Step 4: Add error actions**

Error card offers “重试”, “下一集”, and “返回详情”. “下一集” is disabled on the final episode. A successful proxy retry shows a brief “已切换服务端代理” hint.

- [ ] **Step 5: Run tests and build**

```bash
./gradlew testDebugUnitTest --tests '*PlaybackSequenceTest' --tests '*PlayerErrorRecoveryTest' assembleDebug
```

- [ ] **Step 6: Commit**

```bash
git add app/src/main app/src/test
git commit -m "feat: add playback recovery, autoplay, and resume"
```

---

### Task 13: Sources and Settings screens with logout and cleanup

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/sources/SourcesViewModel.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/sources/SourcesScreen.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/settings/SettingsViewModel.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/settings/SettingsScreen.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/ui/components/ConfirmDialog.kt`
- Modify: `AppNavHost.kt`, `AppContainer.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/ui/screens/sources/SourcesViewModelTest.kt`
- Test: `app/src/test/java/com/cyj4215/libretvmobile/ui/screens/settings/SettingsViewModelTest.kt`

**Interfaces:**
- Consumes: `LibreTvRepository`, `AppPreferences`, `HistoryStore`, `SourceMerger`.
- Produces:

```kotlin
sealed interface SourcesUiState {
    data object Loading : SourcesUiState
    data class Success(val sources: List<SourceConfig>, val warning: String? = null) : SourcesUiState
    data class Error(val message: String) : SourcesUiState
}

interface SourcesRepository {
    suspend fun currentSources(): List<SourceConfig>
    suspend fun refreshSourcesFromServer(): ApiResult<List<SourceConfig>>
    suspend fun addManualSource(name: String, url: String, detail: String)
    suspend fun setSourceEnabled(id: String, enabled: Boolean)
}

class SourcesViewModel(repository: SourcesRepository) : ViewModel() {
    val state: StateFlow<SourcesUiState>
    fun refresh()
    fun toggle(id: String, enabled: Boolean)
    fun addManual(name: String, url: String, detail: String)
}

sealed interface SettingsUiState {
    data class Success(
        val serverUrl: String,
        val settings: PlaybackSettings,
        val historyCount: Int,
    ) : SettingsUiState
}

interface SettingsRepository {
    suspend fun currentServerUrl(): String
    suspend fun currentPlaybackSettings(): PlaybackSettings
    suspend fun updatePlaybackSettings(settings: PlaybackSettings)
    suspend fun logout()
}

interface HistoryActions {
    val history: Flow<List<HistoryEntry>>
    suspend fun clearHistory()
}

class SettingsViewModel(
    private val repository: SettingsRepository,
    private val historyStore: HistoryActions,
) : ViewModel() {
    val state: StateFlow<SettingsUiState>
    fun setAutoplayNext(enabled: Boolean)
    fun setResumeEnabled(enabled: Boolean)
    fun clearHistory()
    fun logout()
}
```

- [ ] **Step 1: Write failing sources ViewModel tests**

Tests:
- `refresh_keepsManualWhenServerRemovesDefaults()`
- `addManualSource_deduplicatesByCanonicalUrl()`
- `toggle_persistsEnableStateAndSortOrder()`

- [ ] **Step 2: Implement Sources screen and ViewModel**

Show source name, host, provenance badge, enabled switch, and test/refresh state. Provide an add dialog with name, API URL, and optional detail URL. Show the empty-state instructions when the list is empty.

- [ ] **Step 3: Write failing settings tests**

Tests:
- `logout_clearsCookieAndServerSourcesButKeepsHistory()`
- `clearHistory_removesAllLocalHistory()`
- `settings_updatesPersistAcrossReload()`

- [ ] **Step 4: Implement Settings screen and ViewModel**

Show server URL and version, playback toggles, resume threshold, storage counts, clear-history confirmation, and logout confirmation. Show HTTP warnings when applicable. Include links to the app’s license/privacy text.

- [ ] **Step 5: Run tests, build, and commit**

```bash
./gradlew testDebugUnitTest assembleDebug
git add app/src/main app/src/test
git commit -m "feat: add source management and settings"
```

---

### Task 14: Release hardening, documentation, signing, GitHub repository, and final verification

**Files:**
- Create: `README.md`, `LICENSE`, `THIRD_PARTY_NOTICES.md`, `scripts/generate-signing-key.sh`
- Modify: `.gitignore`, `.github/workflows/android.yml`, `app/build.gradle.kts`
- Create: `app/src/main/res/drawable/ic_launcher_foreground.xml`, `mipmap-anydpi-v26` adaptive icon files
- Modify: `app/src/main/res/values/strings.xml`, `themes.xml`
- Test: run all unit tests, lint, assemble, and the optional installed-device smoke check.

**Interfaces:**
- Consumes: all earlier tasks.
- Produces: public GitHub repository, signed release APK, reproducible CI workflow, and final usage instructions.

- [ ] **Step 1: Add app identity and branding**

Use `LibreTV Mobile` in strings, an original simple play/TV icon, and `com.cyj4215.libretvmobile` package metadata. Add a visible “非官方客户端” label in README and About.

- [ ] **Step 2: Add license and third-party notices**

Include GPL-3.0 text. List Media3, OkHttp, Coil, Kotlin, AndroidX, and ZXing if used, with their licenses. Credit LibreSpark/LibreTV and AresCNZJ/DpadTV for API/behavior reference.

- [ ] **Step 3: Add signing support**

`scripts/generate-signing-key.sh` must refuse to overwrite an existing key, generate a PKCS12 keystore under `.signing/`, and print the exact GitHub secret names. Add `.signing/` and `local.properties` to `.gitignore`. Configure release signing only when all required environment variables are present.

- [ ] **Step 4: Extend CI for release**

CI must run unit tests and lint, then:

- Build a signed release APK when signing secrets exist.
- Otherwise build the debug APK.
- Upload both any produced APK and test reports.
- Fail if unit tests or lint fail.

- [ ] **Step 5: Write README instructions**

Cover:
- What the project is and is not.
- How to connect to a self-hosted LibreTV 2.24.3 server.
- How to add sources if the VPS has no `DEFAULT_SOURCES`.
- How to build and sideload.
- How signing secrets work.
- Privacy and content disclaimers.

- [ ] **Step 6: Run full local verification**

Run:

```bash
./gradlew clean testDebugUnitTest lint assembleDebug
```

Expected: `BUILD SUCCESSFUL` and an APK under `app/build/outputs/apk/debug/`.

If an Android device is available, run:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.cyj4215.libretvmobile/.MainActivity
```

Expected: app launches; if no device is attached, explicitly record that manual device verification remains pending.

- [ ] **Step 7: Create the public GitHub repository and push**

Run:

```bash
gh repo create cyj4215/LibreTV-Mobile --public --source=. --remote=origin --push
```

If the repository already exists, add it as `origin` only after confirming it is empty or belongs to this project.

- [ ] **Step 8: Configure signing and GitHub Actions**

Generate the keystore locally, back it up outside the repo, then set:

```bash
gh secret set ANDROID_KEYSTORE_BASE64 --repo cyj4215/LibreTV-Mobile
gh secret set ANDROID_KEYSTORE_PASSWORD --repo cyj4215/LibreTV-Mobile
gh secret set ANDROID_KEY_ALIAS --repo cyj4215/LibreTV-Mobile
gh secret set ANDROID_KEY_PASSWORD --repo cyj4215/LibreTV-Mobile
```

Run the workflow and inspect the result:

```bash
gh run list --repo cyj4215/LibreTV-Mobile --limit 5
```

Expected: tests, lint, and APK build succeed. Report the APK artifact URL and any remaining manual device checks.

- [ ] **Step 9: Final commit**

```bash
git add .
git commit -m "chore: prepare initial LibreTV Mobile release"
git push origin main
```

---

## Plan Self-Review

### Spec coverage

- Server URL/login/session: Tasks 2–6.
- Server default/subscription/manual sources: Tasks 2, 3, 5, 13.
- Search and grouped results: Tasks 7.
- Detail, episodes, source switching: Task 8.
- Native HLS/MP4 playback: Tasks 9–12.
- Fullscreen, rotation, PiP, gestures, speed, aspect, episode controls: Tasks 10–12.
- Resume, history, auto-next, proxy fallback: Tasks 9 and 12.
- Cookie scope, HTTPS/HTTP policy, encryption: Tasks 3, 4, 9.
- GitHub Actions, license, docs, APK: Tasks 1, 14.
- Non-goals are excluded from all tasks.

### Type consistency

- `SourceConfig.id`, `key`, `origins`, `sortOrder`, `enabled` are defined in Task 2 and reused in Tasks 5, 7, 8, 13.
- `PlaybackRequest` is defined before the player and reused unchanged in Tasks 8–12.
- `ApiResult`, `ConnectResult`, and `HistoryEntry` are defined at their first use and referenced by exact names later.
- `HistoryStore` has the exact methods used by `PlaybackRepository` and `SettingsViewModel`.

### Verification

Every task ends with a targeted test/build command and a commit. The final task runs a clean full build and CI verification. Device-dependent behavior is explicitly listed as pending when no Android device is available.
