# LibreTV Mobile 直连视频源（本地 CMS 片源）实施计划

- 日期：2026-12-25
- 设计：`docs/superpowers/specs/2026-12-25-libretv-direct-sources-design.md`
- 目标版本：3.12.0（versionCode 19）
- 执行方式：按任务顺序 TDD；每个任务结束跑指定命令并提交（commit）。

## 执行约定

- 环境：`export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home && export PATH=$JAVA_HOME/bin:$PATH`（后续命令默认已 export）。
- 工作目录：`/Users/bjanc/Desktop/github/Projects/LibreTV安卓客户端开发`
- 单元测试命令模板（替换类名）：
  `./gradlew :app:testDebugUnitTest --tests "com.cyj4215.libretvmobile.data.direct.DirectSourceListParserTest" --console=plain`
- 每个任务完成标准：新增测试通过 + 相关旧测试通过 + `git commit`。

---

## Task 1：数据模型与存储字段

**Files:**
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/data/api/ApiModels.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/direct/DirectModels.kt`
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/local/DirectSubscriptionCodec.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/data/local/AppPreferences.kt`
- Create test: `app/src/test/java/com/cyj4215/libretvmobile/data/local/DirectSourceStorageTest.kt`

**Interfaces produced:**
- `SourceOrigin.DIRECT`
- `SourceConfig.subscriptionUrl: String = ""`
- `SearchFailure.timedOut: Boolean = false`
- `DirectSourceList`, `DirectImportSummary`, `DirectSubscription`
- `AppPreferences.directSubscriptions: Flow<List<DirectSubscription>>`、`setDirectSubscriptions(...)`
- `DirectSubscriptionCodec.encode/decode`

**Steps:**

1. 改 `ApiModels.kt`：

```kotlin
enum class SourceOrigin {
    SERVER_DEFAULT,
    SERVER_SUBSCRIPTION,
    MANUAL,
    DIRECT,
}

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
    val subscriptionUrl: String = "",
)

data class SearchFailure(
    val sourceKey: String = "",
    val sourceName: String,
    val message: String = "",
    val timedOut: Boolean = false,
)
```

2. 新建 `DirectModels.kt`：

```kotlin
package com.cyj4215.libretvmobile.data.direct

import com.cyj4215.libretvmobile.data.api.SourceConfig

data class DirectSourceList(
    val name: String? = null,
    val sources: List<SourceConfig> = emptyList(),
    val liveIgnored: Int = 0,
    val duplicates: Int = 0,
    val invalid: Int = 0,
)

data class DirectImportSummary(
    val subscriptionName: String? = null,
    val imported: Int = 0,
    val duplicates: Int = 0,
    val invalid: Int = 0,
    val liveIgnored: Int = 0,
    val subscriptionUrl: String? = null,
) {
    fun summaryText(): String = buildString {
        append("已导入 ").append(imported).append(" 个点播源")
        val skipped = buildList {
            if (duplicates > 0) add("跳过 $duplicates 个重复源")
            if (invalid > 0) add("跳过 $invalid 个无效地址")
            if (liveIgnored > 0) add("未导入 $liveIgnored 个直播源")
        }
        if (skipped.isNotEmpty()) append("，").append(skipped.joinToString("、"))
        append("。")
    }
}

data class DirectSubscription(
    val url: String,
    val name: String = "",
    val lastSyncedAt: Long = 0L,
) {
    companion object {
        private val EMPTY_QUERY_OR_FRAGMENT = Regex("[?#]+$")
        private val TRAILING_SLASHES = Regex("/+$")

        /** 与 LibreTV normalizeSubscriptionUrl 一致：trim、去尾部空 ?/#、去尾部 /。 */
        fun normalizeUrl(raw: String): String =
            raw.trim()
                .replace(EMPTY_QUERY_OR_FRAGMENT, "")
                .replace(TRAILING_SLASHES, "")
    }
}
```

3. 新建 `DirectSubscriptionCodec.kt`：

```kotlin
package com.cyj4215.libretvmobile.data.local

import com.cyj4215.libretvmobile.data.direct.DirectSubscription
import org.json.JSONArray
import org.json.JSONObject

internal object DirectSubscriptionCodec {
    fun encode(items: List<DirectSubscription>): String {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("url", item.url)
                    put("name", item.name)
                    put("lastSyncedAt", item.lastSyncedAt)
                },
            )
        }
        return array.toString()
    }

    fun decode(raw: String): List<DirectSubscription> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val url = item.optString("url").trim()
                    if (url.isEmpty()) continue
                    add(
                        DirectSubscription(
                            url = url,
                            name = item.optString("name").trim(),
                            lastSyncedAt = item.optLong("lastSyncedAt", 0L),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
```

4. 改 `AppPreferences.kt`：

- 顶部 import：`com.cyj4215.libretvmobile.data.direct.DirectSubscription`
- 在 `showLiveTab` 附近添加：

```kotlin
val directSubscriptions: Flow<List<DirectSubscription>> = dataStore.safeData().map { preferences ->
    DirectSubscriptionCodec.decode(preferences[Keys.DIRECT_SUBSCRIPTIONS].orEmpty())
}
```

- 在 `setLiveSources` 附近添加：

```kotlin
suspend fun setDirectSubscriptions(value: List<DirectSubscription>) {
    dataStore.edit { it[Keys.DIRECT_SUBSCRIPTIONS] = DirectSubscriptionCodec.encode(value) }
}
```

- `Keys` 对象内添加：

```kotlin
val DIRECT_SUBSCRIPTIONS = stringPreferencesKey("direct_subscriptions")
```

- `SourceCodec.toJson()` 增加 `put("subscriptionUrl", subscriptionUrl)`；`toSourceConfig()` 的 `SourceConfig(...)` 最后增加：

```kotlin
subscriptionUrl = optString("subscriptionUrl"),
```

5. 新建测试 `DirectSourceStorageTest.kt`：

```kotlin
package com.cyj4215.libretvmobile.data.local

import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.data.direct.DirectSubscription
import org.junit.Assert.assertEquals
import org.junit.Test

class DirectSourceStorageTest {
    @Test
    fun directSubscriptionCodec_roundTripsAndSkipsBlankUrls() {
        val items = listOf(
            DirectSubscription("https://a.example.com/list.json", "A 列表", 123L),
            DirectSubscription("https://b.example.com/list.json", "", 0L),
        )
        val encoded = DirectSubscriptionCodec.encode(items)
        assertEquals(items, DirectSubscriptionCodec.decode(encoded))
        assertEquals(emptyList<DirectSubscription>(), DirectSubscriptionCodec.decode(""))
        assertEquals(emptyList<DirectSubscription>(), DirectSubscriptionCodec.decode("not-json"))
    }

    @Test
    fun sourceCodec_roundTripsDirectOriginAndSubscriptionUrl() {
        val source = SourceConfig(
            id = "direct-id",
            key = "direct-id",
            name = "直连源",
            url = "https://direct.example.com/api.php/provide/vod",
            detail = "https://direct.example.com",
            origins = setOf(SourceOrigin.DIRECT),
            subscriptionUrl = "https://subs.example.com/list.json",
        )
        val decoded = SourceCodec.decode(SourceCodec.encode(listOf(source)))
        assertEquals(listOf(source), decoded)
    }

    @Test
    fun sourceCodec_decodesLegacyJsonWithoutSubscriptionUrl() {
        val legacy = """[{"id":"x","key":"k","name":"旧源","url":"https://old.example.com/api.php/provide/vod","origins":["MANUAL"],"enabled":true}]"""
        val decoded = SourceCodec.decode(legacy).single()
        assertEquals("", decoded.subscriptionUrl)
        assertEquals(SourceOrigin.MANUAL, decoded.origins.single())
    }

    @Test
    fun normalizeSubscriptionUrl_matchesLibreTvRules() {
        assertEquals(
            "https://subs.example.com/list.json",
            DirectSubscription.normalizeUrl(" https://subs.example.com/list.json/? "),
        )
        assertEquals(
            "https://subs.example.com/list.json",
            DirectSubscription.normalizeUrl("https://subs.example.com/list.json#"),
        )
    }
}
```

6. 运行并提交：

```bash
./gradlew :app:testDebugUnitTest --tests "com.cyj4215.libretvmobile.data.local.DirectSourceStorageTest" --console=plain
# 期望：BUILD SUCCESSFUL
git add app/src/main/java/com/cyj4215/libretvmobile/data/api/ApiModels.kt \
  app/src/main/java/com/cyj4215/libretvmobile/data/direct/DirectModels.kt \
  app/src/main/java/com/cyj4215/libretvmobile/data/local/DirectSubscriptionCodec.kt \
  app/src/main/java/com/cyj4215/libretvmobile/data/local/AppPreferences.kt \
  app/src/test/java/com/cyj4215/libretvmobile/data/local/DirectSourceStorageTest.kt
git commit -m "feat: add direct source model and storage"
```

---

## Task 2：SourceMerger 支持直连源

**Files:**
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/data/repository/SourceMerger.kt`
- Modify test: `app/src/test/java/com/cyj4215/libretvmobile/data/repository/SourceMergerTest.kt`

**Interfaces consumed:** Task 1 的 `SourceOrigin.DIRECT`、`subscriptionUrl`。
**Interfaces produced:** `SourceMerger.merge(current, serverDefaults, subscriptionSources, manual, direct = emptyList())`（旧调用兼容）。

**Steps:**

1. 用以下完整内容替换 `SourceMerger.kt`：

```kotlin
package com.cyj4215.libretvmobile.data.repository

import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.data.api.UrlNormalizer

object SourceMerger {
    fun merge(
        current: List<SourceConfig>,
        serverDefaults: List<SourceConfig>,
        subscriptionSources: List<SourceConfig>,
        manual: List<SourceConfig>,
        direct: List<SourceConfig> = emptyList(),
    ): List<SourceConfig> {
        val currentByUrl = current.associateBy(::canonicalKey)
        val manualByUrl = manual.associateBy(::canonicalKey)
        val directByUrl = direct.associateBy(::canonicalKey)
        val mergedServer = (serverDefaults + subscriptionSources)
            .distinctBy(::canonicalKey)
            .filterNot { SourceOrigin.DIRECT in it.origins && it.origins.size == 1 }
            .map { server ->
                val key = canonicalKey(server)
                val existing = currentByUrl[key]
                val origins = buildSet {
                    addAll(server.origins.filterNot { it == SourceOrigin.DIRECT })
                    existing?.origins?.filterNot { it == SourceOrigin.DIRECT }?.let(::addAll)
                    if (manualByUrl.containsKey(key)) add(SourceOrigin.MANUAL)
                    if (directByUrl.containsKey(key)) add(SourceOrigin.DIRECT)
                }
                val canonicalId = UrlNormalizer.sourceId(key)
                server.copy(
                    id = canonicalId,
                    key = if (SourceOrigin.DIRECT in origins) canonicalId else server.key,
                    enabled = existing?.enabled ?: server.enabled,
                    sortOrder = existing?.sortOrder ?: server.sortOrder,
                    origins = origins,
                    subscriptionUrl = if (SourceOrigin.DIRECT in origins) {
                        existing?.subscriptionUrl.orEmpty()
                    } else {
                        server.subscriptionUrl
                    },
                )
            }

        val serverKeys = mergedServer.map(::canonicalKey).toSet()
        val mergedLocal = (manual + direct)
            .distinctBy(::canonicalKey)
            .filterNot { canonicalKey(it) in serverKeys }
            .map { source ->
                val key = canonicalKey(source)
                val existing = currentByUrl[key]
                val base = existing ?: source
                val isManual = manualByUrl.containsKey(key)
                val isDirect = directByUrl.containsKey(key)
                val origins = buildSet {
                    addAll(base.origins)
                    if (isManual) add(SourceOrigin.MANUAL)
                    if (isDirect) add(SourceOrigin.DIRECT)
                }
                val canonicalId = UrlNormalizer.sourceId(key)
                base.copy(
                    id = canonicalId,
                    key = if (SourceOrigin.DIRECT in origins) canonicalId else base.key,
                    name = source.name.ifBlank { base.name },
                    url = source.url.ifBlank { base.url },
                    detail = source.detail.ifBlank { base.detail },
                    isAdult = base.isAdult || source.isAdult,
                    enabled = existing?.enabled ?: source.enabled,
                    sortOrder = existing?.sortOrder ?: source.sortOrder,
                    origins = origins,
                    subscriptionUrl = source.subscriptionUrl.ifBlank { base.subscriptionUrl },
                )
            }

        return mergedServer + mergedLocal
    }

    private fun canonicalKey(source: SourceConfig): String =
        UrlNormalizer.canonicalSourceUrl(source.url).getOrElse { source.url.trim() }
}
```

说明：`.filterNot { SourceOrigin.DIRECT in it.origins && it.origins.size == 1 }` 防止把纯直连源误当服务端源；mergedServer 的 origins 不再从 `existing` 继承旧 DIRECT，DIRECT 归属只由本次传入的 `direct` 列表决定（这样删除直连订阅/单源后不会被服务端刷新悄悄恢复）；`key` 在含 DIRECT 时统一为 canonical id。

2. 在 `SourceMergerTest.kt` 末尾添加测试（放在类内最后一个 `}` 前）：

```kotlin
    @Test
    fun mergeSources_preservesDirectEntriesAndEnableState() {
        val existingDirect = source(
            name = "直连源",
            url = "https://direct.example.com/api.php/provide/vod",
            origins = setOf(SourceOrigin.DIRECT),
        ).copy(enabled = false, sortOrder = 3)
        val server = source(
            name = "服务端源",
            url = "https://server.example.com/api.php/provide/vod",
            origins = setOf(SourceOrigin.SERVER_DEFAULT),
        )

        val merged = SourceMerger.merge(
            current = listOf(existingDirect, server),
            serverDefaults = listOf(server),
            subscriptionSources = emptyList(),
            manual = emptyList(),
            direct = listOf(existingDirect),
        )

        val direct = merged.first { it.name == "直连源" }
        assertEquals(SourceOrigin.DIRECT, direct.origins.single())
        assertEquals(false, direct.enabled)
        assertEquals(3, direct.sortOrder)
        assertEquals(UrlNormalizer.sourceId(direct.url), direct.key)
    }

    @Test
    fun mergeSources_sameUrlInServerAndDirect_keepsBothOriginsAndPrefersDirectKey() {
        val direct = source(
            name = "直连同名",
            url = "https://same.example.com/api.php/provide/vod",
            origins = setOf(SourceOrigin.DIRECT),
        )
        val server = source(
            name = "服务端同名",
            url = "https://same.example.com/api.php/provide/vod/",
            origins = setOf(SourceOrigin.SERVER_DEFAULT),
        )

        val merged = SourceMerger.merge(
            current = emptyList(),
            serverDefaults = listOf(server),
            subscriptionSources = emptyList(),
            manual = emptyList(),
            direct = listOf(direct),
        )

        assertEquals(1, merged.size)
        val item = merged.single()
        assertEquals(setOf(SourceOrigin.SERVER_DEFAULT, SourceOrigin.DIRECT), item.origins)
        assertEquals(UrlNormalizer.sourceId(item.url), item.key)
        assertEquals(UrlNormalizer.sourceId(item.url), item.id)
    }

    @Test
    fun mergeSources_directUpdateKeepsEnabledButTakesNewNameAndSubscriptionUrl() {
        val current = source(
            name = "旧名字",
            url = "https://direct.example.com/api.php/provide/vod",
            origins = setOf(SourceOrigin.DIRECT),
        ).copy(enabled = false, subscriptionUrl = "https://subs.example.com/list.json")
        val refreshed = current.copy(
            name = "新名字",
            subscriptionUrl = "https://subs.example.com/list.json",
        )

        val merged = SourceMerger.merge(
            current = listOf(current),
            serverDefaults = emptyList(),
            subscriptionSources = emptyList(),
            manual = emptyList(),
            direct = listOf(refreshed),
        ).single()

        assertEquals("新名字", merged.name)
        assertEquals(false, merged.enabled)
        assertEquals("https://subs.example.com/list.json", merged.subscriptionUrl)
    }
```

3. 运行（新增+既有测试）并提交：

```bash
./gradlew :app:testDebugUnitTest --tests "com.cyj4215.libretvmobile.data.repository.SourceMergerTest" --console=plain
# 期望：BUILD SUCCESSFUL
git add app/src/main/java/com/cyj4215/libretvmobile/data/repository/SourceMerger.kt \
  app/src/test/java/com/cyj4215/libretvmobile/data/repository/SourceMergerTest.kt
git commit -m "feat: preserve direct sources in SourceMerger"
```

---

## Task 3：LibreTV 源配置解析（DirectSourceListParser）

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/direct/DirectSourceListParser.kt`
- Create test: `app/src/test/java/com/cyj4215/libretvmobile/data/direct/DirectSourceListParserTest.kt`

**Interfaces consumed:** Task 1 `SourceOrigin.DIRECT`。
**Interfaces produced:** `DirectSourceListParser.parse(text: String, subscriptionUrl: String = ""): DirectSourceList`（失败抛 `IllegalArgumentException`，message 为 UI 可展示中文）。

**Steps:**

1. 新建 `DirectSourceListParser.kt`：

```kotlin
package com.cyj4215.libretvmobile.data.direct

import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.data.api.UrlNormalizer
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.net.URI

object DirectSourceListParser {
    const val MAX_VOD_SOURCES = 100
    private val HTTP_PREFIX = Regex("^https?://", RegexOption.IGNORE_CASE)
    private val EMPTY_TAIL = Regex("[?#]+$")

    private data class RawSource(
        val fallbackName: String?,
        val url: String?,
        val name: String?,
        val detail: String?,
        val isAdult: Boolean,
    )

    fun parse(text: String, subscriptionUrl: String = ""): DirectSourceList {
        val root = parseLenientJson(text)
        val listName: String?
        val rawSources: List<RawSource>
        val rawLiveCount: Int
        when (root) {
            is JSONArray -> {
                listName = null
                rawSources = arrayObjects(root)
                rawLiveCount = 0
            }
            is JSONObject -> {
                val sources = root.optJSONArray("sources")
                val live = root.optJSONArray("liveSources")
                if (sources != null || live != null) {
                    listName = root.optString("name").trim().takeIf { it.isNotEmpty() }
                    rawSources = sources?.let(::arrayObjects).orEmpty()
                    rawLiveCount = live?.length() ?: 0
                } else {
                    val apiSite = parseApiSite(root)
                        ?: throw IllegalArgumentException("订阅内容格式不正确（缺少 sources 数组）")
                    listName = null
                    rawSources = apiSite
                    rawLiveCount = 0
                }
            }
            else -> throw IllegalArgumentException("订阅内容格式不正确（缺少 sources 数组）")
        }

        val seen = HashSet<String>()
        val sources = mutableListOf<SourceConfig>()
        var duplicates = 0
        var invalid = 0
        for (raw in rawSources) {
            val rawUrl = raw.url?.trim().orEmpty()
            if (rawUrl.isEmpty() || !HTTP_PREFIX.containsMatchIn(rawUrl)) {
                invalid++
                continue
            }
            val canonical = UrlNormalizer.canonicalSourceUrl(rawUrl.replace(EMPTY_TAIL, "")).getOrNull()
            if (canonical == null) {
                invalid++
                continue
            }
            if (!seen.add(canonical)) {
                duplicates++
                continue
            }
            if (sources.size >= MAX_VOD_SOURCES) break
            val id = UrlNormalizer.sourceId(canonical)
            val name = raw.name.orEmpty().trim()
                .ifEmpty { raw.fallbackName.orEmpty().trim() }
                .ifEmpty { hostOf(canonical) }
            sources += SourceConfig(
                id = id,
                key = id,
                name = name,
                url = canonical,
                detail = raw.detail.orEmpty().trim(),
                isAdult = raw.isAdult,
                enabled = true,
                origins = setOf(SourceOrigin.DIRECT),
                sortOrder = 0,
                subscriptionUrl = subscriptionUrl,
            )
        }
        if (sources.isEmpty()) {
            throw when {
                rawLiveCount > 0 -> IllegalArgumentException("只有直播源，当前版本未导入直播源")
                rawSources.isEmpty() -> IllegalArgumentException("订阅内容为空（没有点播源）")
                else -> IllegalArgumentException("没有可用的点播源（无效 $invalid 个，重复 $duplicates 个）")
            }
        }
        return DirectSourceList(
            name = listName,
            sources = sources,
            liveIgnored = rawLiveCount,
            duplicates = duplicates,
            invalid = invalid,
        )
    }

    private fun parseLenientJson(text: String): Any {
        val trimmed = text.trim().removePrefix("\uFEFF")
        if (trimmed.isEmpty()) throw IllegalArgumentException("订阅内容为空")
        var lastError: JSONException? = null
        for (candidate in listOf(trimmed, stripJsonNoise(trimmed))) {
            try {
                return if (candidate.trimStart().startsWith("[")) {
                    JSONArray(candidate)
                } else {
                    JSONObject(candidate)
                }
            } catch (error: JSONException) {
                lastError = error
            }
        }
        throw IllegalArgumentException("配置不是有效的 JSON：${lastError?.message ?: "格式错误"}")
    }

    /** 字符串感知地去除 JSON 注释与尾随逗号，不破坏 URL 中的 https://。 */
    private fun stripJsonNoise(raw: String): String {
        val out = StringBuilder(raw.length)
        var index = 0
        var inString = false
        var escaped = false
        while (index < raw.length) {
            val ch = raw[index]
            if (inString) {
                out.append(ch)
                when {
                    escaped -> escaped = false
                    ch == '\\' -> escaped = true
                    ch == '"' -> inString = false
                }
                index++
                continue
            }
            if (ch == '"') {
                inString = true
                out.append(ch)
                index++
                continue
            }
            if (ch == '/' && index + 1 < raw.length && raw[index + 1] == '/') {
                index += 2
                while (index < raw.length && raw[index] != '\n' && raw[index] != '\r') index++
                continue
            }
            if (ch == '/' && index + 1 < raw.length && raw[index + 1] == '*') {
                index += 2
                while (index + 1 < raw.length && !(raw[index] == '*' && raw[index + 1] == '/')) index++
                index += 2
                continue
            }
            if (ch == ',') {
                var next = index + 1
                while (next < raw.length && raw[next].isWhitespace()) next++
                if (next < raw.length && (raw[next] == '}' || raw[next] == ']')) {
                    index++
                    continue
                }
            }
            out.append(ch)
            index++
        }
        return out.toString()
    }

    private fun arrayObjects(array: JSONArray): List<RawSource> = buildList {
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            add(
                RawSource(
                    fallbackName = null,
                    url = item.optStringOrNull("url"),
                    name = item.optStringOrNull("name"),
                    detail = item.optStringOrNull("detail"),
                    isAdult = item.opt("isAdult") == true,
                ),
            )
        }
    }

    private fun parseApiSite(root: JSONObject): List<RawSource>? {
        val keys = root.keys()
        val entries = mutableListOf<RawSource>()
        var detected = false
        while (keys.hasNext()) {
            val key = keys.next()
            val item = root.optJSONObject(key) ?: continue
            val url = item.optStringOrNull("api") ?: item.optStringOrNull("url") ?: continue
            detected = true
            entries += RawSource(
                fallbackName = key,
                url = url,
                name = item.optStringOrNull("name"),
                detail = item.optStringOrNull("detail"),
                isAdult = item.opt("isAdult") == true,
            )
        }
        return if (detected) entries else null
    }

    private fun JSONObject.optStringOrNull(key: String): String? {
        val value = opt(key) ?: return null
        if (value == JSONObject.NULL || value !is String) return null
        return value.trim().takeIf { it.isNotEmpty() }
    }

    private fun hostOf(url: String): String =
        runCatching { URI(url).host }.getOrNull().orEmpty().ifEmpty { url }
}
```

2. 新建 `DirectSourceListParserTest.kt`：

```kotlin
package com.cyj4215.libretvmobile.data.direct

import com.cyj4215.libretvmobile.data.api.SourceOrigin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DirectSourceListParserTest {
    @Test
    fun parseSourceListObject_importsVodAndCountsSkippedLive() {
        val json = """
            {
              "name": "我的列表",
              "sources": [
                {"name": "源 A", "url": "https://a.example.com/api.php/provide/vod/", "detail": "https://a.example.com"},
                {"name": "重复 A", "url": "https://A.example.com/api.php/provide/vod"},
                {"name": "坏地址", "url": "ftp://bad.example.com/vod"},
                {"name": "源 B", "url": "http://b.example.com/api.php/provide/vod", "isAdult": true}
              ],
              "liveSources": [
                {"name": "直播 1", "url": "https://live1.example.com/list.m3u"},
                {"name": "直播 2", "url": "https://live2.example.com/list.m3u"}
              ]
            }
        """.trimIndent()

        val result = DirectSourceListParser.parse(json, "https://subs.example.com/list.json")

        assertEquals("我的列表", result.name)
        assertEquals(2, result.sources.size)
        assertEquals(1, result.duplicates)
        assertEquals(1, result.invalid)
        assertEquals(2, result.liveIgnored)
        val first = result.sources.first()
        assertEquals("源 A", first.name)
        assertEquals("https://a.example.com/api.php/provide/vod", first.url)
        assertEquals("https://a.example.com", first.detail)
        assertEquals(setOf(SourceOrigin.DIRECT), first.origins)
        assertEquals(first.id, first.key)
        assertEquals("https://subs.example.com/list.json", first.subscriptionUrl)
        assertTrue(result.sources.any { it.isAdult })
    }

    @Test
    fun parseBareArrayAndLegacyApiSite() {
        val bare = DirectSourceListParser.parse(
            """[{"name":"裸数组源","url":"https://bare.example.com/api.php/provide/vod"}]""",
        )
        assertEquals("裸数组源", bare.sources.single().name)

        val legacy = DirectSourceListParser.parse(
            """{
              "dyttzy": {"api": "https://dytt.example.com/api.php/provide/vod/", "name": "电影天堂", "detail": "https://dytt.example.com"},
              "noName": {"url": "http://noname.example.com/api.php/provide/vod"}
            }""",
        )
        assertEquals(2, legacy.sources.size)
        assertEquals("电影天堂", legacy.sources.first { it.name == "电影天堂" }.name)
        assertEquals("noName", legacy.sources.first { it.url.contains("noname") }.name)
        assertEquals("dytt.example.com", legacy.sources.first { it.name == "电影天堂" }.url.substringAfter("//").substringBefore("/"))
    }

    @Test
    fun parseLenientJson_keepsHttpsUrlsIntact() {
        val json = """
            {
              // 行注释
              "sources": [
                /* 块注释 */
                {"name": "带注释", "url": "https://c.example.com/api.php/provide/vod",},
              ],
            }
        """.trimIndent()

        val result = DirectSourceListParser.parse(json)

        assertEquals("https://c.example.com/api.php/provide/vod", result.sources.single().url)
    }

    @Test
    fun parse_onlyLiveSources_throwsClearMessage() {
        val error = runCatching {
            DirectSourceListParser.parse("""{"liveSources":[{"name":"L","url":"https://l.example.com/a.m3u"}]}""")
        }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertTrue(error!!.message!!.contains("只有直播源"))
    }

    @Test
    fun parse_invalidStructure_throwsFormatMessage() {
        val error = runCatching { DirectSourceListParser.parse("""{"foo":"bar"}""") }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertTrue(error!!.message!!.contains("缺少 sources 数组"))
    }
}
```

3. 运行并提交：

```bash
./gradlew :app:testDebugUnitTest --tests "com.cyj4215.libretvmobile.data.direct.DirectSourceListParserTest" --console=plain
# 期望：BUILD SUCCESSFUL
git add app/src/main/java/com/cyj4215/libretvmobile/data/direct/DirectSourceListParser.kt \
  app/src/test/java/com/cyj4215/libretvmobile/data/direct/DirectSourceListParserTest.kt
git commit -m "feat: parse LibreTV source list and legacy api_site configs"
```

---

## Task 4：CMS 响应解析与相关度过滤（CmsParser）

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/direct/CmsParser.kt`
- Create test: `app/src/test/java/com/cyj4215/libretvmobile/data/direct/CmsParserTest.kt`

**Interfaces produced:**
- `CmsParser.parseJson(text): JSONObject`
- `parseSearchList(data: JSONObject, source: SourceConfig): List<SearchItem>`
- `pageCount(data: JSONObject): Int`
- `parseDetail(data: JSONObject, source: SourceConfig): VideoDetail`
- `extractEpisodesFromPlayUrl(playUrl: String): List<String>`
- `extractM3u8FromContent(text: String): List<String>`
- `parseDetailPageHtml(html: String, source: SourceConfig): VideoDetail`
- `normalizeTitle(input: String): String`、`isRelevant(name, keyword)`、`filterRelevantResults(items, keyword)`

**Steps:**

1. 新建 `CmsParser.kt`：

```kotlin
package com.cyj4215.libretvmobile.data.direct

import com.cyj4215.libretvmobile.data.api.SearchItem
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.VideoDetail
import com.cyj4215.libretvmobile.data.api.VideoInfo
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

object CmsParser {
    private val LONG_INT_VALUE = Regex("""("(?:[^"\\]|\\.)*")\s*:\s*(-?\d{16,})(?=\s*[,}\]])""")
    private const val M3U8_QUERY_CHAR = "(?:[A-Za-z0-9\\-._~!&*+,;=:@/?%#\\[\\]()]|\\$(?!https?://))"
    private const val M3U8_QUERY = "(?:[?#]$M3U8_QUERY_CHAR+)?"
    private val M3U8_PATTERN = Regex("\\$https?://[^\"'\\s]+?\\.m3u8$M3U8_QUERY")
    private val DETAIL_PAGE_M3U8 = Regex("\\$(https?://[^\"'\\s]+?\\.m3u8$M3U8_QUERY)")
    private val DETAIL_PAGE_SPECIAL = Regex("\\$(https?://[^\"'\\s]+?/\\d{8}/\\d+_[a-f0-9]+/index\\.m3u8)")
    private val H1_PATTERN = Regex("<h1[^>]*>([^<]+)</h1>")
    private val SKETCH_PATTERN = Regex("<div[^>]*class=[\"']sketch[\"'][^>]*>([\\s\\S]*?)</div>")
    private val TRAILING_EMPTY_QUERY = Regex("[?#]+$")
    private val PUNCT_SPACE = Regex("[\\s\\p{P}\\p{S}]+")
    private val HTML_TAG = Regex("<[^>]+>")
    private val EXPLICIT_SEASON = Regex("^(.*?)\\s*第\\s*([1-9]\\d?|[一二两三四五六七八九十]{1,3})\\s*季$")
    private val EXPLICIT_SEASON_ANNOTATED = Regex("^(.*?)\\s*第\\s*([1-9]\\d?|[一二两三四五六七八九十]{1,3})\\s*季.*$")
    private val BARE_SEASON_WITH_SPACE = Regex("^(.*?)\\s+([1-9]\\d?)$")
    private val BARE_SEASON_NO_SPACE = Regex("^(.*?)\\s*([1-9]\\d?)$")
    private val CHINESE_ONE_DIGIT = Regex("^[一二三四五六七八九]$")
    private val CHINESE_TENS = Regex("^[一二三四五六七八九]?十[一二三四五六七八九]?$")

    fun parseJson(text: String): JSONObject {
        val safe = LONG_INT_VALUE.replace(text) { match ->
            "${match.groupValues[1]}:\"${match.groupValues[2]}\""
        }
        return try {
            JSONObject(safe)
        } catch (error: Exception) {
            throw IllegalArgumentException("API返回的数据格式无效", error)
        }
    }

    fun parseSearchList(data: JSONObject, source: SourceConfig): List<SearchItem> {
        val listValue = data.opt("list")
        if (listValue == null || listValue == JSONObject.NULL) return emptyList()
        if (listValue !is JSONArray) throw IllegalArgumentException("API返回的数据格式无效")
        return buildList {
            for (index in 0 until listValue.length()) {
                val vod = listValue.optJSONObject(index) ?: continue
                val vodId = vod.valueString("vod_id")
                if (vodId.isEmpty()) continue
                add(
                    SearchItem(
                        sourceKey = source.key.ifBlank { source.id },
                        sourceName = source.name,
                        sourceUrl = source.url,
                        vodId = vodId,
                        name = vod.valueString("vod_name"),
                        pic = vod.valueString("vod_pic"),
                        typeName = vod.valueString("type_name"),
                        year = vod.valueString("vod_year"),
                        area = vod.valueString("vod_area"),
                        remarks = vod.valueString("vod_remarks"),
                    ),
                )
            }
        }
    }

    fun pageCount(data: JSONObject): Int =
        data.valueString("pagecount").toIntOrNull()?.coerceAtLeast(1) ?: 1

    fun parseDetail(data: JSONObject, source: SourceConfig): VideoDetail {
        val list = data.optJSONArray("list") ?: throw IllegalArgumentException("获取到的详情内容无效")
        val vod = list.optJSONObject(0) ?: throw IllegalArgumentException("获取到的详情内容无效")
        var episodes = extractEpisodesFromPlayUrl(vod.valueString("vod_play_url"))
        if (episodes.isEmpty()) episodes = extractM3u8FromContent(vod.valueString("vod_content"))
        return VideoDetail(
            episodes = episodes,
            info = VideoInfo(
                title = vod.valueString("vod_name"),
                cover = vod.valueString("vod_pic"),
                description = vod.valueString("vod_content"),
                remarks = vod.valueString("vod_remarks"),
                year = vod.valueString("vod_year"),
                area = vod.valueString("vod_area"),
                actor = vod.valueString("vod_actor"),
            ),
        )
    }

    fun extractEpisodesFromPlayUrl(playUrl: String): List<String> {
        if (playUrl.isEmpty()) return emptyList()
        val groups = playUrl.split("\$\$\$").map { group ->
            group.split('#').mapNotNull { episode ->
                val parts = episode.split('$')
                if (parts.size > 1) parts[1].trim() else ""
            }.filter { it.startsWith("http://") || it.startsWith("https://") }
        }.filter { it.isNotEmpty() }
        if (groups.isEmpty()) return emptyList()
        return groups.firstOrNull { episodes -> episodes.any { it.contains(".m3u8") } } ?: groups.first()
    }

    fun extractM3u8FromContent(text: String): List<String> {
        if (text.isEmpty()) return emptyList()
        return M3U8_PATTERN.findAll(text).map { match ->
            match.value.removePrefix("$").replace(TRAILING_EMPTY_QUERY, "")
        }.toList()
    }

    fun parseDetailPageHtml(html: String, source: SourceConfig): VideoDetail {
        val general = DETAIL_PAGE_M3U8.findAll(html).map { it.groupValues[1] }.toList()
        val links = if (general.isNotEmpty()) {
            general
        } else {
            DETAIL_PAGE_SPECIAL.findAll(html).map { it.groupValues[1] }.toList()
        }
        val episodes = links.map { raw ->
            var url = raw
            val parenIndex = url.indexOf('(')
            if (parenIndex > 0) url = url.substring(0, parenIndex)
            url.replace(TRAILING_EMPTY_QUERY, "")
        }.distinct()
        val title = H1_PATTERN.find(html)?.groupValues?.get(1)?.trim().orEmpty()
        val desc = SKETCH_PATTERN.find(html)?.groupValues?.get(1)
            ?.replace(HTML_TAG, " ")?.trim().orEmpty()
        return VideoDetail(
            episodes = episodes,
            info = VideoInfo(
                title = title,
                cover = "",
                description = desc,
                remarks = "",
                year = "",
                area = "",
                actor = "",
            ),
        )
    }

    fun normalizeTitle(input: String): String =
        input.lowercase(Locale.ROOT).replace(PUNCT_SPACE, "")

    fun filterRelevantResults(items: List<SearchItem>, keyword: String): List<SearchItem> {
        val query = prepareQuery(keyword) ?: return items
        return items.filter { isRelevantPrepared(it.name, query) }
    }

    fun isRelevant(name: String, keyword: String): Boolean {
        val query = prepareQuery(keyword) ?: return true
        return isRelevantPrepared(name, query)
    }

    private data class SeasonSuffix(
        val base: String,
        val season: Int,
        val explicit: Boolean,
    )

    private data class PreparedQuery(
        val normalized: String,
        val season: SeasonSuffix?,
        val tokens: List<String>,
    )

    private fun prepareQuery(keyword: String): PreparedQuery? {
        val normalized = normalizeTitle(keyword)
        if (normalized.isEmpty()) return null
        return PreparedQuery(
            normalized = normalized,
            season = parseSeasonSuffix(keyword, allowAnnotations = false, bareNeedsSpace = false),
            tokens = keyword.trim().split(Regex("\\s+")).map(::normalizeTitle).filter { it.isNotEmpty() },
        )
    }

    private fun matchesPrepared(name: String, query: PreparedQuery): Boolean {
        val normalizedName = normalizeTitle(name)
        if (includesKeyword(normalizedName, query.normalized)) return true
        return query.tokens.size > 1 && query.tokens.all { includesKeyword(normalizedName, it) }
    }

    private fun isRelevantPrepared(name: String, query: PreparedQuery): Boolean {
        val normalizedName = normalizeTitle(name)
        if (normalizedName.isEmpty()) return false
        val titleSeason = parseSeasonSuffix(name, allowAnnotations = true, bareNeedsSpace = true)
        if (query.season != null && titleSeason != null) {
            if (query.season.season != titleSeason.season) return false
            if (query.season.explicit || titleSeason.explicit) {
                val baseQuery = prepareQuery(query.season.base)
                if (baseQuery != null) return matchesPrepared(titleSeason.base, baseQuery)
            }
        }
        return matchesPrepared(normalizedName, query)
    }

    private fun parseSeasonSuffix(
        title: String,
        allowAnnotations: Boolean,
        bareNeedsSpace: Boolean,
    ): SeasonSuffix? {
        val trimmed = title.trim()
        val explicitPattern = if (allowAnnotations) EXPLICIT_SEASON_ANNOTATED else EXPLICIT_SEASON
        val barePattern = if (bareNeedsSpace) BARE_SEASON_WITH_SPACE else BARE_SEASON_NO_SPACE
        val explicitMatch = explicitPattern.matchEntire(trimmed)
        val bareMatch = if (explicitMatch == null) barePattern.matchEntire(trimmed) else null
        val match = explicitMatch ?: bareMatch ?: return null
        val base = match.groupValues[1]
        if (normalizeTitle(base).isEmpty()) return null
        val season = parseSeasonNumber(match.groupValues[2]) ?: return null
        return SeasonSuffix(base = base, season = season, explicit = explicitMatch != null)
    }

    private fun parseSeasonNumber(value: String): Int? {
        value.toIntOrNull()?.let { return it }
        val digits = "零一二三四五六七八九"
        val chinese = value.replace('两', '二')
        if (CHINESE_ONE_DIGIT.matches(chinese)) return digits.indexOf(chinese)
        if (CHINESE_TENS.matches(chinese)) {
            val parts = chinese.split('十')
            val tens = parts.getOrNull(0).orEmpty()
            val units = parts.getOrNull(1).orEmpty()
            val tensValue = if (tens.isEmpty()) 1 else digits.indexOf(tens)
            val unitsValue = if (units.isEmpty()) 0 else digits.indexOf(units)
            return tensValue * 10 + unitsValue
        }
        return null
    }

    private fun includesKeyword(title: String, keyword: String): Boolean {
        if (title.isEmpty() || keyword.isEmpty()) return false
        var index = title.indexOf(keyword)
        while (index >= 0) {
            val before = title.getOrNull(index - 1)
            val after = title.getOrNull(index + keyword.length)
            val beforeOk = !(keyword.first().isDigit() && before?.isDigit() == true)
            val afterOk = !(keyword.last().isDigit() && after?.isDigit() == true)
            if (beforeOk && afterOk) return true
            index = title.indexOf(keyword, index + 1)
        }
        return false
    }

    private fun JSONObject.valueString(key: String): String {
        val value = opt(key) ?: return ""
        return when (value) {
            JSONObject.NULL -> ""
            is String -> value.trim()
            is Number, is Boolean -> value.toString()
            else -> ""
        }
    }
}
```

2. 新建 `CmsParserTest.kt`：

```kotlin
package com.cyj4215.libretvmobile.data.direct

import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CmsParserTest {
    private val source = SourceConfig(
        id = "src-id",
        key = "src-id",
        name = "测试源",
        url = "https://cms.example.com/api.php/provide/vod",
        origins = setOf(SourceOrigin.DIRECT),
    )

    @Test
    fun parseJson_preservesLongVodId() {
        val data = CmsParser.parseJson(
            """{"code":1,"list":[{"vod_id":629547627293179909,"vod_name":"长ID影片"}]}""",
        )
        val items = CmsParser.parseSearchList(data, source)
        assertEquals("629547627293179909", items.single().vodId)
        assertEquals("src-id", items.single().sourceKey)
        assertEquals("测试源", items.single().sourceName)
    }

    @Test
    fun parseSearchList_handlesNullListAndInvalidList() {
        assertTrue(CmsParser.parseSearchList(CmsParser.parseJson("""{"list":null}"""), source).isEmpty())
        val error = runCatching {
            CmsParser.parseSearchList(CmsParser.parseJson("""{"list":{}}"""), source)
        }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertTrue(error!!.message!!.contains("格式无效"))
    }

    @Test
    fun parseDetail_prefersM3u8GroupAndFallsBackToContent() {
        val data = CmsParser.parseJson(
            """{"list":[{
                "vod_id":1,
                "vod_name":"详情片",
                "vod_pic":"https://img.example.com/a.jpg",
                "vod_content":"简介",
                "vod_play_url":"线路1\$https://a.example.com/share/1#第2集\$https://a.example.com/share/2\$\$\$线路2\$第1集\$https://cdn.example.com/ep1.m3u8#第2集\$https://cdn.example.com/ep2.m3u8"
            }]}""",
        )
        val detail = CmsParser.parseDetail(data, source)
        assertEquals(
            listOf("https://cdn.example.com/ep1.m3u8", "https://cdn.example.com/ep2.m3u8"),
            detail.episodes,
        )
        assertEquals("详情片", detail.info.title)
        assertEquals("https://img.example.com/a.jpg", detail.info.cover)
        assertEquals("简介", detail.info.description)

        val noPlayUrl = CmsParser.parseJson(
            """{"list":[{"vod_name":"内容兜底","vod_content":"第1集\$https://cdn.example.com/x.m3u8#第2集\$https://cdn.example.com/y.m3u8"}]}""",
        )
        assertEquals(
            listOf("https://cdn.example.com/x.m3u8", "https://cdn.example.com/y.m3u8"),
            CmsParser.parseDetail(noPlayUrl, source).episodes,
        )
    }

    @Test
    fun parseDetailPageHtml_extractsLinksTitleAndSketch() {
        val html = """
            <html><body>
              <h1>非凡影片</h1>
              <div class="sketch">这是<b>简介</b></div>
              <a href="">$https://cdn.example.com/20241225/1_abcdef/index.m3u8</a>
              <a href="">$https://cdn.example.com/20241225/2_abcdef/index.m3u8?token=abc</a>
            </body></html>
        """.trimIndent()
        val detail = CmsParser.parseDetailPageHtml(html, source)
        assertEquals(
            listOf(
                "https://cdn.example.com/20241225/1_abcdef/index.m3u8",
                "https://cdn.example.com/20241225/2_abcdef/index.m3u8?token=abc",
            ),
            detail.episodes,
        )
        assertEquals("非凡影片", detail.info.title)
        assertTrue(detail.info.description.contains("简介"))
    }

    @Test
    fun relevanceFilter_matchesLibreTvRules() {
        assertTrue(CmsParser.isRelevant("摔跤吧！爸爸", "摔跤吧!爸爸"))
        assertFalse(CmsParser.isRelevant("爸爸去哪儿", "摔跤吧爸爸"))
        assertTrue(CmsParser.isRelevant("庆余年 第二季", "庆余年2"))
        assertFalse(CmsParser.isRelevant("庆余年 第一季", "庆余年2"))
        assertFalse(CmsParser.isRelevant("电影12", "电影 2"))
        assertTrue(CmsParser.isRelevant("电影 2", "电影 2"))
        assertTrue(CmsParser.isRelevant("权力的游戏 第一季 粤语", "权力的游戏 第1季"))
    }

    @Test
    fun pageCount_parsesStringAndInvalid() {
        assertEquals(3, CmsParser.pageCount(CmsParser.parseJson("""{"pagecount":"3"}""")))
        assertEquals(1, CmsParser.pageCount(CmsParser.parseJson("""{"pagecount":"abc"}""")))
        assertEquals(1, CmsParser.pageCount(CmsParser.parseJson("""{}""")))
    }
}
```

3. 运行并提交（若 `\p{P}` 在 JVM 正则报错，改用 `Regex("[\\s\\p{Punct}\\p{S}]+")` 并保留测试断言）：

```bash
./gradlew :app:testDebugUnitTest --tests "com.cyj4215.libretvmobile.data.direct.CmsParserTest" --console=plain
# 期望：BUILD SUCCESSFUL
git add app/src/main/java/com/cyj4215/libretvmobile/data/direct/CmsParser.kt \
  app/src/test/java/com/cyj4215/libretvmobile/data/direct/CmsParserTest.kt
git commit -m "feat: parse Apple CMS search/detail responses and relevance"
```

---

## Task 5：DirectCmsClient（直连 HTTP 客户端）

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/direct/DirectCmsClient.kt`
- Create test: `app/src/test/java/com/cyj4215/libretvmobile/data/direct/DirectCmsClientTest.kt`

**Interfaces consumed:** Task 1 `SearchFailure.timedOut`、Task 3/4 parsers。
**Interfaces produced:**
- `interface DirectCms`（供仓库与测试 fake）
- `class DirectCmsClient(baseClient: OkHttpClient = OkHttpClient(), requestTimeoutMs: Long = 8_000L, sourceDeadlineMs: Long = 10_000L, maxPages: Int = 5, maxConcurrentSources: Int = 4) : DirectCms`

**Steps:**

1. 新建 `DirectCmsClient.kt`：

```kotlin
package com.cyj4215.libretvmobile.data.direct

import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.SearchFailure
import com.cyj4215.libretvmobile.data.api.SearchItem
import com.cyj4215.libretvmobile.data.api.SearchResult
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.VideoDetail
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

interface DirectCms {
    suspend fun search(keyword: String, sources: List<SourceConfig>): ApiResult<SearchResult>
    suspend fun detail(vodId: String, source: SourceConfig): ApiResult<VideoDetail>
    suspend fun test(source: SourceConfig): ApiResult<Unit>
    suspend fun fetchSourceList(url: String): ApiResult<DirectSourceList>
}

class DirectCmsClient(
    baseClient: OkHttpClient = OkHttpClient(),
    private val requestTimeoutMs: Long = 8_000L,
    private val sourceDeadlineMs: Long = 10_000L,
    private val maxPages: Int = DEFAULT_MAX_PAGES,
    private val maxConcurrentSources: Int = DEFAULT_MAX_CONCURRENT_SOURCES,
) : DirectCms {
    private val client: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(REQUEST_CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .readTimeout(REQUEST_READ_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .build()

    override suspend fun search(keyword: String, sources: List<SourceConfig>): ApiResult<SearchResult> {
        val targets = sources.filter { it.enabled }
        if (targets.isEmpty()) return ApiResult.Success(SearchResult(emptyList(), 0))
        val trimmedKeyword = keyword.trim()
        val semaphore = Semaphore(maxConcurrentSources)
        val outcomes = coroutineScope {
            targets.map { source ->
                async { semaphore.withPermit { searchSource(trimmedKeyword, source) } }
            }.awaitAll()
        }
        val failures = outcomes.mapNotNull { it.failure }
        return ApiResult.Success(
            SearchResult(
                items = outcomes.flatMap { it.items },
                failedSources = failures.size,
                failures = failures,
            ),
        )
    }

    override suspend fun detail(vodId: String, source: SourceConfig): ApiResult<VideoDetail> {
        if (!ID_PATTERN.matches(vodId)) return ApiResult.ParseFailure("无效的视频ID")
        val base = baseUrl(source.url) ?: return ApiResult.ParseFailure("无效的源地址")
        var firstFailure: ApiResult<VideoDetail> = ApiResult.ParseFailure("未找到播放资源")
        val detailResponse = fetchText(apiUrl(base, "ac" to "videolist", "ids" to vodId), DETAIL_TIMEOUT_MS)
        when (detailResponse) {
            is DirectResponse.Ok -> {
                try {
                    val detail = CmsParser.parseDetail(CmsParser.parseJson(detailResponse.body), source)
                    if (detail.episodes.isNotEmpty()) return ApiResult.Success(detail)
                } catch (error: Exception) {
                    firstFailure = ApiResult.ParseFailure(error.message ?: "获取到的详情内容无效")
                }
            }
            is DirectResponse.HttpError -> firstFailure =
                ApiResult.HttpFailure(detailResponse.code, "HTTP ${detailResponse.code}")
            is DirectResponse.NetworkError -> firstFailure = ApiResult.NetworkFailure(detailResponse.message)
            DirectResponse.Timeout -> firstFailure = ApiResult.NetworkFailure("请求超时")
        }
        val detailRoot = (source.detail.ifBlank { originOf(base) }).trimEnd('/')
        val detailPageUrl = "$detailRoot/index.php/vod/detail/id/$vodId.html".toHttpUrlOrNull()
        if (detailPageUrl != null) {
            when (val page = fetchText(detailPageUrl, DETAIL_TIMEOUT_MS, accept = "text/html,application/xhtml+xml")) {
                is DirectResponse.Ok -> {
                    val detail = CmsParser.parseDetailPageHtml(page.body, source)
                    if (detail.episodes.isNotEmpty()) return ApiResult.Success(detail)
                }
                is DirectResponse.HttpError -> if (firstFailure is ApiResult.ParseFailure) {
                    firstFailure = ApiResult.HttpFailure(page.code, "HTTP ${page.code}")
                }
                is DirectResponse.NetworkError -> if (firstFailure is ApiResult.ParseFailure) {
                    firstFailure = ApiResult.NetworkFailure(page.message)
                }
                DirectResponse.Timeout -> if (firstFailure is ApiResult.ParseFailure) {
                    firstFailure = ApiResult.NetworkFailure("请求超时")
                }
            }
        }
        return firstFailure
    }

    override suspend fun test(source: SourceConfig): ApiResult<Unit> {
        val base = baseUrl(source.url) ?: return ApiResult.ParseFailure("无效的源地址")
        return when (val response = fetchText(apiUrl(base, "ac" to "videolist", "wd" to "test"), TEST_TIMEOUT_MS)) {
            is DirectResponse.Ok -> try {
                CmsParser.parseSearchList(CmsParser.parseJson(response.body), source)
                ApiResult.Success(Unit)
            } catch (error: Exception) {
                ApiResult.ParseFailure(error.message ?: "API返回的数据格式无效")
            }
            is DirectResponse.HttpError -> ApiResult.HttpFailure(response.code, "HTTP ${response.code}")
            is DirectResponse.NetworkError -> ApiResult.NetworkFailure(response.message)
            DirectResponse.Timeout -> ApiResult.NetworkFailure("请求超时")
        }
    }

    override suspend fun fetchSourceList(url: String): ApiResult<DirectSourceList> {
        val normalized = DirectSubscription.normalizeUrl(url)
        val target = normalized.toHttpUrlOrNull()?.takeIf { it.scheme == "http" || it.scheme == "https" }
            ?: return ApiResult.ParseFailure("无效的订阅地址")
        return when (val response = fetchText(target, LIST_TIMEOUT_MS)) {
            is DirectResponse.Ok -> try {
                ApiResult.Success(DirectSourceListParser.parse(response.body))
            } catch (error: Exception) {
                ApiResult.ParseFailure(error.message ?: "订阅内容格式不正确")
            }
            is DirectResponse.HttpError -> ApiResult.HttpFailure(response.code, "订阅地址返回 HTTP ${response.code}")
            is DirectResponse.NetworkError -> ApiResult.NetworkFailure(response.message)
            DirectResponse.Timeout -> ApiResult.NetworkFailure("请求超时")
        }
    }

    private suspend fun searchSource(keyword: String, source: SourceConfig): SourceOutcome {
        val base = baseUrl(source.url) ?: return failureFor(source, "无效的源地址")
        return withTimeoutOrNull(sourceDeadlineMs) {
            runSearch(keyword, base, source)
        } ?: failureFor(source, "请求超时（>${sourceDeadlineMs / 1000}s）", timedOut = true)
    }

    private suspend fun runSearch(keyword: String, base: HttpUrl, source: SourceConfig): SourceOutcome {
        val first = fetchText(apiUrl(base, "ac" to "videolist", "wd" to keyword, "pg" to "1"), requestTimeoutMs)
        val firstResource = when (first) {
            is DirectResponse.Ok -> first
            is DirectResponse.HttpError -> return failureFor(source, "HTTP ${first.code}")
            is DirectResponse.NetworkError -> return failureFor(source, first.message)
            DirectResponse.Timeout -> return failureFor(source, "请求超时", timedOut = true)
        }
        val firstData = try {
            CmsParser.parseJson(firstResource.body)
        } catch (error: Exception) {
            return failureFor(source, error.message ?: "API返回的数据格式无效")
        }
        val firstItems = try {
            CmsParser.parseSearchList(firstData, source)
        } catch (error: Exception) {
            return failureFor(source, error.message ?: "API返回的数据格式无效")
        }
        val pages = CmsParser.pageCount(firstData).coerceIn(1, maxPages)
        val items = firstItems.toMutableList()
        if (pages > 1) {
            val extra = coroutineScope {
                (2..pages).map { page ->
                    async {
                        val response = fetchText(
                            apiUrl(base, "ac" to "videolist", "wd" to keyword, "pg" to page.toString()),
                            requestTimeoutMs,
                        )
                        val body = (response as? DirectResponse.Ok)?.body ?: return@async emptyList()
                        runCatching {
                            CmsParser.parseSearchList(CmsParser.parseJson(body), source)
                        }.getOrDefault(emptyList())
                    }
                }.awaitAll()
            }
            extra.forEach { items += it }
        }
        return SourceOutcome(items = CmsParser.filterRelevantResults(items, keyword))
    }

    private suspend fun fetchText(
        url: HttpUrl,
        timeoutMs: Long,
        accept: String = "application/json",
    ): DirectResponse {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", CMS_USER_AGENT)
            .header("Accept", accept)
            .get()
            .build()
        val raw = withTimeoutOrNull(timeoutMs) { awaitCall(request) } ?: return DirectResponse.Timeout
        return when (raw) {
            is RawResponse.Success -> if (raw.code in 200..299) {
                DirectResponse.Ok(raw.body)
            } else {
                DirectResponse.HttpError(raw.code)
            }
            is RawResponse.Failure -> DirectResponse.NetworkError(raw.error.message ?: "网络请求失败")
        }
    }

    private suspend fun awaitCall(request: Request): RawResponse = suspendCancellableCoroutine { continuation ->
        val call = client.newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (continuation.isActive) continuation.resume(RawResponse.Failure(e))
            }

            override fun onResponse(call: Call, response: Response) {
                val raw = try {
                    response.use { res ->
                        RawResponse.Success(res.code, res.body?.string().orEmpty())
                    }
                } catch (error: IOException) {
                    RawResponse.Failure(error)
                }
                if (continuation.isActive) continuation.resume(raw)
            }
        })
    }

    private fun failureFor(source: SourceConfig, message: String, timedOut: Boolean = false): SourceOutcome =
        SourceOutcome(
            failure = SearchFailure(
                sourceKey = source.key.ifBlank { source.id },
                sourceName = source.name,
                message = message,
                timedOut = timedOut,
            ),
        )

    private fun baseUrl(raw: String): HttpUrl? {
        val trimmed = raw.trim().trimEnd('/')
        if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) return null
        return trimmed.toHttpUrlOrNull()
    }

    private fun apiUrl(base: HttpUrl, vararg params: Pair<String, String>): HttpUrl =
        base.newBuilder().apply {
            params.forEach { (name, value) -> addQueryParameter(name, value) }
        }.build()

    private fun originOf(base: HttpUrl): String {
        val defaultPort = if (base.scheme == "https") 443 else 80
        return buildString {
            append(base.scheme).append("://").append(base.host)
            if (base.port != defaultPort) append(':').append(base.port)
        }
    }

    private data class SourceOutcome(
        val items: List<SearchItem> = emptyList(),
        val failure: SearchFailure? = null,
    )

    private sealed interface DirectResponse {
        data class Ok(val body: String) : DirectResponse
        data class HttpError(val code: Int) : DirectResponse
        data class NetworkError(val message: String) : DirectResponse
        data object Timeout : DirectResponse
    }

    private sealed interface RawResponse {
        data class Success(val code: Int, val body: String) : RawResponse
        data class Failure(val error: IOException) : RawResponse
    }

    companion object {
        const val CMS_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36"
        private const val DEFAULT_MAX_PAGES = 5
        private const val DEFAULT_MAX_CONCURRENT_SOURCES = 4
        private const val DETAIL_TIMEOUT_MS = 10_000L
        private const val TEST_TIMEOUT_MS = 6_000L
        private const val LIST_TIMEOUT_MS = 8_000L
        private const val REQUEST_CONNECT_TIMEOUT_MS = 10_000L
        private const val REQUEST_READ_TIMEOUT_MS = 10_000L
        private val ID_PATTERN = Regex("^[\\w-]+$")
    }
}
```

2. 新建 `DirectCmsClientTest.kt`：

```kotlin
package com.cyj4215.libretvmobile.data.direct

import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

class DirectCmsClientTest {
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun client(timeoutMs: Long = 2_000L): DirectCmsClient =
        DirectCmsClient(
            baseClient = OkHttpClient(),
            requestTimeoutMs = timeoutMs,
            sourceDeadlineMs = 3_000L,
        )

    private fun source(path: String = "/api.php/provide/vod", detail: String = ""): SourceConfig {
        val url = server.url(path).toString().trimEnd('/')
        return SourceConfig(
            id = "direct-id",
            key = "direct-id",
            name = "直连测试源",
            url = url,
            detail = detail,
            origins = setOf(SourceOrigin.DIRECT),
        )
    }

    @Test
    fun search_sendsCmsQueryPreservesLongIdAndSendsNoCookie() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """{"code":1,"pagecount":"1","list":[{"vod_id":629547627293179909,"vod_name":"测试影片","vod_pic":"https://img.example.com/a.jpg","type_name":"动作","vod_year":"2024"}]}""",
            ),
        )

        val result = client().search("测试", listOf(source()))

        assertTrue(result is ApiResult.Success)
        val search = (result as ApiResult.Success).value
        assertEquals(1, search.items.size)
        assertEquals("629547627293179909", search.items.single().vodId)
        assertEquals("测试影片", search.items.single().name)
        assertEquals("direct-id", search.items.single().sourceKey)
        val request = server.takeRequest()
        assertEquals("/api.php/provide/vod", request.requestUrl?.encodedPath)
        assertEquals("videolist", request.requestUrl?.queryParameter("ac"))
        assertEquals("测试", request.requestUrl?.queryParameter("wd"))
        assertEquals("1", request.requestUrl?.queryParameter("pg"))
        assertTrue(request.getHeader("User-Agent")!!.contains("Chrome/122"))
        assertEquals("application/json", request.getHeader("Accept"))
        assertNull(request.getHeader("Cookie"))
    }

    @Test
    fun search_fetchesExtraPagesUpToPagecount() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """{"pagecount":"3","list":[{"vod_id":1,"vod_name":"影片1"}]}""",
            ),
        )
        server.enqueue(MockResponse().setBody("""{"list":[{"vod_id":2,"vod_name":"影片2"}]}"""))
        server.enqueue(MockResponse().setBody("""{"list":[{"vod_id":3,"vod_name":"影片3"}]}"""))

        val result = client().search("影片", listOf(source())) as ApiResult.Success
        assertEquals(setOf("1", "2", "3"), result.value.items.map { it.vodId }.toSet())
        assertEquals(3, server.requestCount)
    }

    @Test
    fun search_requestTimeoutRecorducesTimedOutFailure() = runBlocking {
        server.enqueue(MockResponse().setSocketPolicy(okhttp3.mockwebserver.SocketPolicy.NO_RESPONSE))

        val result = client(timeoutMs = 300L).search("慢片", listOf(source())) as ApiResult.Success

        assertEquals(1, result.value.failures.size)
        val failure = result.value.failures.single()
        assertEquals("direct-id", failure.sourceKey)
        assertEquals("直连测试源", failure.sourceName)
        assertTrue(failure.timedOut)
        assertTrue(failure.message.contains("超时"))
        assertNull(server.takeRequest(1, TimeUnit.SECONDS)?.getHeader("Cookie"))
    }

    @Test
    fun detail_fallsBackToDetailPageHtmlWhenApiHasNoEpisodes() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"list":[{"vod_id":42,"vod_name":"空剧集","vod_play_url":""}]}"""))
        server.enqueue(
            MockResponse().setBody(
                """<h1>网页详情</h1><div class="sketch">网页简介</div><a>$https://cdn.example.com/20241225/1_abcdef/index.m3u8</a>""",
            ),
        )

        val result = client().detail("42", source())

        assertTrue(result is ApiResult.Success)
        val detail = (result as ApiResult.Success).value
        assertEquals(listOf("https://cdn.example.com/20241225/1_abcdef/index.m3u8"), detail.episodes)
        assertEquals("网页详情", detail.info.title)
        val first = server.takeRequest()
        assertEquals("videolist", first.requestUrl?.queryParameter("ac"))
        assertEquals("42", first.requestUrl?.queryParameter("ids"))
        val second = server.takeRequest()
        assertEquals("/index.php/vod/detail/id/42.html", second.requestUrl?.encodedPath)
    }

    @Test
    fun detail_apiEpisodes_returnsWithoutHtmlFallback() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """{"list":[{"vod_id":7,"vod_name":"直连片","vod_pic":"https://img.example.com/p.jpg","vod_play_url":"第1集\$https://cdn.example.com/1.m3u8#第2集\$https://cdn.example.com/2.m3u8"}]}""",
            ),
        )

        val result = client().detail("7", source())

        assertTrue(result is ApiResult.Success)
        assertEquals(
            listOf("https://cdn.example.com/1.m3u8", "https://cdn.example.com/2.m3u8"),
            (result as ApiResult.Success).value.episodes,
        )
        assertEquals(1, server.requestCount)
    }

    @Test
    fun test_usesWdTestAndFetchSourceList_parsesObject() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"list":[]}"""))
        assertTrue(client().test(source()) is ApiResult.Success)
        assertEquals("test", server.takeRequest().requestUrl?.queryParameter("wd"))

        val listUrl = server.url("/subs/list.json").toString()
        server.enqueue(
            MockResponse().setBody(
                """{"name":"订阅列表","sources":[{"name":"源1","url":"https://a.example.com/api.php/provide/vod"}]}""",
            ),
        )
        val listResult = client().fetchSourceList(listUrl)
        assertTrue(listResult is ApiResult.Success)
        val payload = (listResult as ApiResult.Success).value
        assertEquals("订阅列表", payload.name)
        assertEquals("https://a.example.com/api.php/provide/vod", payload.sources.single().url)
        val listRequest = server.takeRequest()
        assertNull(listRequest.getHeader("Cookie"))
        assertNotNull(listRequest.getHeader("User-Agent"))
    }
}
```

3. 运行并提交：

```bash
./gradlew :app:testDebugUnitTest --tests "com.cyj4215.libretvmobile.data.direct.DirectCmsClientTest" --console=plain
# 期望：BUILD SUCCESSFUL
git add app/src/main/java/com/cyj4215/libretvmobile/data/direct/DirectCmsClient.kt \
  app/src/test/java/com/cyj4215/libretvmobile/data/direct/DirectCmsClientTest.kt
git commit -m "feat: add DirectCmsClient for Apple CMS requests"
```

---

## Task 6：SearchAggregator 合并与排序

**Files:**
- Create: `app/src/main/java/com/cyj4215/libretvmobile/data/repository/SearchAggregator.kt`
- Create test: `app/src/test/java/com/cyj4215/libretvmobile/data/repository/SearchAggregatorTest.kt`

**Interfaces consumed:** `SearchResult`、`SearchItem`、`SearchFailure`、`CmsParser.normalizeTitle`。
**Interfaces produced:** `SearchAggregator.merge(server, direct, keyword, extraServerFailure = null): SearchResult`

**Steps:**

1. 新建 `SearchAggregator.kt`：

```kotlin
package com.cyj4215.libretvmobile.data.repository

import com.cyj4215.libretvmobile.data.api.SearchFailure
import com.cyj4215.libretvmobile.data.api.SearchItem
import com.cyj4215.libretvmobile.data.api.SearchResult
import com.cyj4215.libretvmobile.data.direct.CmsParser
import java.text.Collator
import java.util.Locale

object SearchAggregator {
    fun merge(
        server: SearchResult,
        direct: SearchResult,
        keyword: String,
        extraServerFailure: SearchFailure? = null,
    ): SearchResult {
        val seen = HashSet<String>()
        val items = (server.items + direct.items).filter { item ->
            seen.add("${item.sourceKey}_${item.vodId}")
        }
        val failures = server.failures + direct.failures + listOfNotNull(extraServerFailure)
        return SearchResult(
            items = sortItems(items, keyword),
            failedSources = failures.size,
            failures = failures,
        )
    }

    fun sortItems(items: List<SearchItem>, keyword: String): List<SearchItem> {
        val exact = CmsParser.normalizeTitle(keyword)
        val collator = Collator.getInstance(Locale.SIMPLIFIED_CHINESE)
        return items.sortedWith(
            Comparator { first, second ->
                val firstExact = if (CmsParser.normalizeTitle(first.name) == exact) 0 else 1
                val secondExact = if (CmsParser.normalizeTitle(second.name) == exact) 0 else 1
                val exactCompare = firstExact.compareTo(secondExact)
                if (exactCompare != 0) return@Comparator exactCompare
                val nameCompare = collator.compare(first.name, second.name)
                if (nameCompare != 0) return@Comparator nameCompare
                collator.compare(first.sourceName, second.sourceName)
            },
        )
    }
}
```

2. 新建 `SearchAggregatorTest.kt`：

```kotlin
package com.cyj4215.libretvmobile.data.repository

import com.cyj4215.libretvmobile.data.api.SearchFailure
import com.cyj4215.libretvmobile.data.api.SearchItem
import com.cyj4215.libretvmobile.data.api.SearchResult
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchAggregatorTest {
    private fun item(sourceKey: String, sourceName: String, vodId: String, name: String) = SearchItem(
        sourceKey = sourceKey,
        sourceName = sourceName,
        sourceUrl = "https://$sourceKey.example.com/api.php/provide/vod",
        vodId = vodId,
        name = name,
        pic = "",
        typeName = "",
        year = "",
        area = "",
        remarks = "",
    )

    @Test
    fun merge_deduplicatesBySourceKeyAndVodIdAndSortsExactMatchFirst() {
        val server = SearchResult(
            items = listOf(item("s1", "源1", "1", "测试影片 2"), item("s1", "源1", "2", "测试影片")),
            failedSources = 0,
        )
        val direct = SearchResult(
            items = listOf(
                item("d1", "直连源", "2", "测试影片"),
                item("s1", "源1", "1", "测试影片 2"),
                item("d1", "直连源", "3", "其他测试影片"),
            ),
            failedSources = 0,
        )

        val merged = SearchAggregator.merge(server, direct, "测试影片")

        assertEquals("测试影片", merged.items.first().name)
        assertEquals(3, merged.items.size)
        assertEquals(listOf("d1_2"), merged.items.take(2).filter { it.sourceKey == "d1" }.map { "${it.sourceKey}_${it.vodId}" })
    }

    @Test
    fun merge_keepsFailuresAndAddsServerFailure() {
        val merged = SearchAggregator.merge(
            server = SearchResult(emptyList(), 0),
            direct = SearchResult(
                items = listOf(item("d1", "直连源", "1", "直连片")),
                failedSources = 1,
                failures = listOf(SearchFailure("d2", "直连源 2", "HTTP 500")),
            ),
            keyword = "直连片",
            extraServerFailure = SearchFailure("", "服务端", "网络请求失败"),
        )

        assertEquals(2, merged.failedSources)
        assertEquals(listOf("直连源 2", "服务端"), merged.failures.map { it.sourceName })
    }
}
```

3. 运行并提交：

```bash
./gradlew :app:testDebugUnitTest --tests "com.cyj4215.libretvmobile.data.repository.SearchAggregatorTest" --console=plain
# 期望：BUILD SUCCESSFUL
git add app/src/main/java/com/cyj4215/libretvmobile/data/repository/SearchAggregator.kt \
  app/src/test/java/com/cyj4215/libretvmobile/data/repository/SearchAggregatorTest.kt
git commit -m "feat: aggregate server and direct search results"
```

---

## Task 7：LibreTvRepository 直连编排与源管理

**Files:**
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/data/repository/LibreTvRepository.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/di/AppContainer.kt`
- Modify test: `app/src/test/java/com/cyj4215/libretvmobile/data/repository/LibreTvRepositoryTest.kt`

**Interfaces consumed:** Tasks 1-6。
**Interfaces produced:**
- `SourcesRepository` 新增：
  - `suspend fun importDirectSources(text: String): ApiResult<DirectImportSummary>`
  - `suspend fun addDirectSubscription(url: String): ApiResult<DirectImportSummary>`
  - `suspend fun refreshDirectSubscription(url: String): ApiResult<DirectImportSummary>`
  - `suspend fun deleteDirectSubscription(url: String)`
  - `suspend fun deleteDirectSource(id: String)`
  - `suspend fun currentDirectSubscriptions(): List<DirectSubscription>`
- `LibreTvRepository` 构造参数末尾新增 `private val directCms: DirectCms = DirectCmsClient()`。

**Steps:**

1. 修改 `LibreTvRepository.kt`：

a. 新增 import：

```kotlin
import com.cyj4215.libretvmobile.data.direct.DirectCms
import com.cyj4215.libretvmobile.data.direct.DirectCmsClient
import com.cyj4215.libretvmobile.data.direct.DirectImportSummary
import com.cyj4215.libretvmobile.data.direct.DirectSourceList
import com.cyj4215.libretvmobile.data.direct.DirectSourceListParser
import com.cyj4215.libretvmobile.data.direct.DirectSubscription
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
```

b. 接口 `SourcesRepository` 增加上述 6 个方法。

c. 构造函数签名末尾加分号字段：

```kotlin
    private val directCms: DirectCms = DirectCmsClient(),
```

d. 替换 `search`、`detail`、`testSource`，并新增直连源方法（放在 `deleteManualSource` 之后即可）：

```kotlin
    override suspend fun search(
        keyword: String,
        sources: List<SourceConfig>?,
    ): ApiResult<SearchResult> {
        val api = apiForSavedServer() ?: return ApiResult.NetworkFailure("尚未配置服务器")
        val targets = (sources ?: preferences.sources.first()).filter(SourceConfig::enabled)
        if (targets.isEmpty()) return ApiResult.ParseFailure("尚未配置可用片源")
        val directTargets = targets.filter { SourceOrigin.DIRECT in it.origins }
        val serverTargets = targets.filterNot { SourceOrigin.DIRECT in it.origins }
        return coroutineScope {
            val serverDeferred = serverTargets.takeIf { it.isNotEmpty() }?.let { queryTargets ->
                async { api.search(keyword, queryTargets).also { handleUnauthorized(it) } }
            }
            val directDeferred = directTargets.takeIf { it.isNotEmpty() }?.let {
                async { directCms.search(keyword, directTargets) }
            }
            val serverResult = serverDeferred?.await()
            val directResult = directDeferred?.await()
            when {
                serverResult == null && directResult == null ->
                    ApiResult.ParseFailure("尚未配置可用片源")
                serverResult == null -> directResult!!
                directResult == null -> serverResult
                serverResult is ApiResult.HttpFailure && serverResult.code == 401 -> serverResult
                else -> mergeSearchResults(serverResult, directResult, keyword)
            }
        }
    }

    private fun mergeSearchResults(
        serverResult: ApiResult<SearchResult>,
        directResult: ApiResult<SearchResult>,
        keyword: String,
    ): ApiResult<SearchResult> {
        val directValue = (directResult as? ApiResult.Success)?.value
        return when {
            serverResult is ApiResult.Success && directValue != null ->
                ApiResult.Success(SearchAggregator.merge(serverResult.value, directValue, keyword))
            serverResult is ApiResult.Success -> ApiResult.Success(
                SearchAggregator.merge(
                    serverResult.value,
                    SearchResult(
                        items = emptyList(),
                        failedSources = 1,
                        failures = listOf(
                            SearchFailure(
                                sourceKey = "",
                                sourceName = "直连片源",
                                message = directResult.failureMessage(),
                            ),
                        ),
                    ),
                    keyword,
                ),
            )
            directValue != null -> ApiResult.Success(
                SearchAggregator.merge(
                    server = SearchResult(emptyList(), 0, emptyList()),
                    direct = directValue,
                    keyword = keyword,
                    extraServerFailure = SearchFailure(
                        sourceKey = "",
                        sourceName = "服务端",
                        message = serverResult.failureMessage(),
                    ),
                ),
            )
            else -> serverResult
        }
    }

    private fun ApiResult<*>.failureMessage(): String = when (this) {
        is ApiResult.HttpFailure -> message
        is ApiResult.NetworkFailure -> message
        is ApiResult.ParseFailure -> message
        is ApiResult.Success -> ""
    }

    override suspend fun detail(item: SearchItem): ApiResult<VideoDetail> {
        ensureSourcesCache()
        val source = resolveSource(item)
            ?: return ApiResult.ParseFailure("未找到对应片源，请刷新片源列表后重试")
        if (SourceOrigin.DIRECT in source.origins) {
            return directCms.detail(item.vodId, source)
        }
        val api = apiForSavedServer() ?: return ApiResult.NetworkFailure("尚未配置服务器")
        return api.detail(item.vodId, source).also { handleUnauthorized(it) }
    }

    override suspend fun testSource(id: String): ApiResult<SourceHealth> {
        ensureSourcesCache()
        val source = cachedSources.firstOrNull { it.id == id }
            ?: return ApiResult.ParseFailure("片源不存在，请刷新后重试")
        if (SourceOrigin.DIRECT in source.origins) {
            return when (val result = directCms.test(source)) {
                is ApiResult.Success -> ApiResult.Success(markSourceHealthy(id))
                is ApiResult.HttpFailure -> {
                    recordSourceFailure(id, "http_${result.code}")
                    result
                }
                is ApiResult.NetworkFailure -> {
                    recordSourceFailure(id, "network")
                    result
                }
                is ApiResult.ParseFailure -> {
                    recordSourceFailure(id, "parse")
                    result
                }
            }
        }
        val api = apiForSavedServer() ?: return ApiResult.NetworkFailure("尚未配置服务器")
        val probe = source.copy(enabled = true)
        return when (val result = api.search(SOURCE_TEST_KEYWORD, listOf(probe))) {
            is ApiResult.Success -> {
                val failure = result.value.failures.firstOrNull { it.matchesSource(source) }
                if (failure != null) {
                    recordSourceFailure(id, "source_failure")
                    ApiResult.ParseFailure(failure.message.ifBlank { "片源返回失败" })
                } else {
                    ApiResult.Success(markSourceHealthy(id))
                }
            }
            is ApiResult.HttpFailure -> {
                if (result.code == 401) clearExpiredSession() else recordSourceFailure(id, "http_${result.code}")
                result
            }
            is ApiResult.NetworkFailure -> {
                recordSourceFailure(id, "network")
                result
            }
            is ApiResult.ParseFailure -> {
                recordSourceFailure(id, "parse")
                result
            }
        }
    }

    override suspend fun importDirectSources(text: String): ApiResult<DirectImportSummary> {
        val parsed = try {
            DirectSourceListParser.parse(text)
        } catch (error: IllegalArgumentException) {
            return ApiResult.ParseFailure(error.message ?: "配置格式不正确")
        }
        return ApiResult.Success(persistDirectImport(parsed, subscription = null))
    }

    override suspend fun addDirectSubscription(url: String): ApiResult<DirectImportSummary> {
        val normalized = DirectSubscription.normalizeUrl(url)
        if (!normalized.startsWith("http://", true) && !normalized.startsWith("https://", true)) {
            return ApiResult.ParseFailure("无效的订阅地址")
        }
        return when (val fetched = directCms.fetchSourceList(normalized)) {
            is ApiResult.Success -> {
                val existing = preferences.directSubscriptions.first().firstOrNull { it.url == normalized }
                val name = fetched.value.name?.takeIf { it.isNotBlank() }
                    ?: existing?.name?.takeIf { it.isNotBlank() }
                    ?: hostOf(normalized)
                ApiResult.Success(
                    persistDirectImport(
                        fetched.value,
                        DirectSubscription(normalized, name, System.currentTimeMillis()),
                    ),
                )
            }
            is ApiResult.HttpFailure -> fetched
            is ApiResult.NetworkFailure -> fetched
            is ApiResult.ParseFailure -> fetched
        }
    }

    override suspend fun refreshDirectSubscription(url: String): ApiResult<DirectImportSummary> {
        val normalized = DirectSubscription.normalizeUrl(url)
        return when (val fetched = directCms.fetchSourceList(normalized)) {
            is ApiResult.Success -> {
                val existing = preferences.directSubscriptions.first().firstOrNull { it.url == normalized }
                val name = fetched.value.name?.takeIf { it.isNotBlank() }
                    ?: existing?.name?.takeIf { it.isNotBlank() }
                    ?: hostOf(normalized)
                ApiResult.Success(
                    persistDirectImport(
                        fetched.value,
                        DirectSubscription(normalized, name, System.currentTimeMillis()),
                    ),
                )
            }
            is ApiResult.HttpFailure -> fetched
            is ApiResult.NetworkFailure -> fetched
            is ApiResult.ParseFailure -> fetched
        }
    }

    override suspend fun deleteDirectSubscription(url: String) {
        val normalized = DirectSubscription.normalizeUrl(url)
        ensureSourcesCache()
        val updated = cachedSources.mapNotNull { source ->
            if (source.subscriptionUrl != normalized) {
                source
            } else if (source.origins.size > 1) {
                source.copy(origins = source.origins - SourceOrigin.DIRECT, subscriptionUrl = "")
            } else {
                null
            }
        }
        persistSources(updated)
        preferences.setDirectSubscriptions(
            preferences.directSubscriptions.first().filterNot { it.url == normalized },
        )
    }

    override suspend fun deleteDirectSource(id: String) {
        ensureSourcesCache()
        val existing = cachedSources.firstOrNull { it.id == id } ?: return
        if (SourceOrigin.DIRECT !in existing.origins) return
        val updated = if (existing.origins.size > 1) {
            cachedSources.map {
                if (it.id == id) it.copy(origins = it.origins - SourceOrigin.DIRECT, subscriptionUrl = "") else it
            }
        } else {
            cachedSources.filterNot { it.id == id }
        }
        persistSources(updated)
    }

    override suspend fun currentDirectSubscriptions(): List<DirectSubscription> =
        preferences.directSubscriptions.first()

    private suspend fun persistDirectImport(
        payload: DirectSourceList,
        subscription: DirectSubscription?,
    ): DirectImportSummary {
        ensureSourcesCache()
        val current = cachedSources
        val incoming = payload.sources.map { it.copy(subscriptionUrl = subscription?.url.orEmpty()) }
        val remainingDirect = current.filter { source ->
            SourceOrigin.DIRECT in source.origins &&
                (subscription == null || source.subscriptionUrl != subscription.url)
        }
        val merged = SourceMerger.merge(
            current = current,
            serverDefaults = current.filter {
                SourceOrigin.SERVER_DEFAULT in it.origins || SourceOrigin.SERVER_SUBSCRIPTION in it.origins
            },
            subscriptionSources = emptyList(),
            manual = current.filter { SourceOrigin.MANUAL in it.origins },
            direct = incoming + remainingDirect,
        )
        persistSources(merged)
        if (subscription != null) {
            val subscriptions = preferences.directSubscriptions.first()
                .filterNot { it.url == subscription.url } + subscription
            preferences.setDirectSubscriptions(subscriptions.sortedBy { it.url })
        }
        return DirectImportSummary(
            subscriptionName = subscription?.name,
            imported = payload.sources.size,
            duplicates = payload.duplicates,
            invalid = payload.invalid,
            liveIgnored = payload.liveIgnored,
            subscriptionUrl = subscription?.url,
        )
    }
```

e. 改 `refreshSourcesInternal` 中 `SourceMerger.merge(...)` 调用，增加：

```kotlin
            direct = current.filter { SourceOrigin.DIRECT in it.origins },
```

f. 改 `persistConnected` 的 `resetSources` 分支，保留直连源：

```kotlin
        if (resetSources) {
            val direct = preferences.sources.first()
                .filter { SourceOrigin.DIRECT in it.origins }
                .map { it.copy(origins = setOf(SourceOrigin.DIRECT)) }
            preferences.setSources(emptyList())
            preferences.setLiveSources(emptyList())
            if (direct.isNotEmpty()) preferences.setSources(direct)
        }
```

g. 改 `logout()`：

```kotlin
    override suspend fun logout() {
        val direct = preferences.sources.first()
            .filter { SourceOrigin.DIRECT in it.origins }
            .map { it.copy(origins = setOf(SourceOrigin.DIRECT)) }
        sessionStore.clear()
        preferences.clearServerConfig()
        if (direct.isNotEmpty()) preferences.setSources(direct)
        sourceHealthStore?.clear()
        cachedSources = direct
    }
```

2. 修改 `AppContainer.kt`：import `DirectCmsClient`，在 `repository = LibreTvRepository(...)` 末尾传：

```kotlin
        directCms = DirectCmsClient(httpClient),
```

3. 修改 `LibreTvRepositoryTest.kt`：

- 增加 import：`com.cyj4215.libretvmobile.data.direct.*`、`org.junit.Assert.assertFalse`、`org.junit.Assert.assertNotNull`（按需）。
- 修改 `Support.repository` helper 为：

```kotlin
    private fun Support.repository(
        directCms: DirectCms = FakeDirectCms(),
        factory: (String, () -> String?, (String?) -> Unit) -> LibreTvApiClient,
    ): LibreTvRepository = LibreTvRepository(
        apiFactory = factory,
        preferences = preferences,
        sessionStore = sessionStore,
        directCms = directCms,
    )
```

- 在类内（`createSupport` 前）添加测试：

```kotlin
    @Test
    fun search_hybrid_sendsOnlyServerSourcesToServerAndMergesDirect() = runTest {
        val support = createSupport()
        support.preferences.setServerUrl("https://tv.example.com")
        val serverSource = source("服务端源", "https://server.example.com/api.php/provide/vod")
        val directSource = source(
            "直连源",
            "https://direct.example.com/api.php/provide/vod",
            setOf(SourceOrigin.DIRECT),
        )
        support.preferences.setSources(listOf(serverSource, directSource))
        val api = FakeApi("", { null }, {})
        api.searchResult = ApiResult.Success(
            SearchResult(
                items = listOf(
                    SearchItem("k", "服务端源", serverSource.url, "1", "同名影片", "", "", "", "", ""),
                ),
                failedSources = 0,
            ),
        )
        val directCms = FakeDirectCms()
        directCms.searchResult = ApiResult.Success(
            SearchResult(
                items = listOf(
                    SearchItem(directSource.id, "直连源", directSource.url, "2", "同名影片", "", "", "", "", ""),
                ),
                failedSources = 1,
                failures = listOf(SearchFailure(directSource.id, "直连源", "HTTP 500")),
            ),
        )
        val repository = support.repository(directCms) { _, _, _ -> api }

        val result = repository.search("同名影片")

        assertTrue(result is ApiResult.Success)
        val merged = (result as ApiResult.Success).value
        assertEquals(2, merged.items.size)
        assertEquals(1, merged.failedSources)
        assertEquals("直连源", merged.failures.single().sourceName)
        assertEquals(listOf(serverSource.url), api.lastSearchSources?.map { it.url })
        assertEquals(listOf(directSource.url), directCms.lastSearchSources?.map { it.url })
    }

    @Test
    fun search_onlyDirectSources_returnsDirectResult() = runTest {
        val support = createSupport()
        support.preferences.setServerUrl("https://tv.example.com")
        val directSource = source(
            "直连源",
            "https://direct.example.com/api.php/provide/vod",
            setOf(SourceOrigin.DIRECT),
        )
        support.preferences.setSources(listOf(directSource))
        val api = FakeApi("", { null }, {})
        val directCms = FakeDirectCms()
        directCms.searchResult = ApiResult.Success(
            SearchResult(
                items = listOf(SearchItem(directSource.id, "直连源", directSource.url, "9", "直连影片", "", "", "", "", "")),
                failedSources = 0,
            ),
        )
        val repository = support.repository(directCms) { _, _, _ -> api }

        val result = repository.search("直连影片")

        assertTrue(result is ApiResult.Success)
        assertEquals("直连影片", (result as ApiResult.Success).value.items.single().name)
        assertNull(api.lastSearchSources)
    }

    @Test
    fun detail_directSource_usesDirectCms() = runTest {
        val support = createSupport()
        val directSource = source(
            "直连源",
            "https://direct.example.com/api.php/provide/vod",
            setOf(SourceOrigin.DIRECT),
        )
        support.preferences.setSources(listOf(directSource))
        val api = FakeApi("", { null }, {})
        val directCms = FakeDirectCms()
        directCms.detailResult = ApiResult.Success(
            VideoDetail(
                episodes = listOf("https://cdn.example.com/1.m3u8"),
                info = VideoInfo("直连片", "", "", "", "", "", ""),
            ),
        )
        val repository = support.repository(directCms) { _, _, _ -> api }
        val item = SearchItem(directSource.id, directSource.name, directSource.url, "42", "直连片", "", "", "", "", "")

        val result = repository.detail(item)

        assertTrue(result is ApiResult.Success)
        assertEquals("42", directCms.lastDetailId)
        assertNull(api.detailSource)
    }

    @Test
    fun importDirectSources_addsAndMergePreservesServerSources() = runTest {
        val support = createSupport()
        val serverSource = source("服务端源", "https://server.example.com/api.php/provide/vod")
        support.preferences.setSources(listOf(serverSource))
        val repository = support.repository { _, _, _ -> FakeApi("", { null }, {}) }

        val result = repository.importDirectSources(
            """{"sources":[{"name":"直连 A","url":"https://direct.example.com/api.php/provide/vod"}]}""",
        )

        assertTrue(result is ApiResult.Success)
        assertEquals(1, (result as ApiResult.Success).value.imported)
        val sources = support.preferences.sources.first()
        assertEquals(2, sources.size)
        assertTrue(sources.any { it.name == "直连 A" && SourceOrigin.DIRECT in it.origins })
        assertTrue(sources.any { it.name == "服务端源" })
    }

    @Test
    fun addAndRefreshDirectSubscription_replacesSubscriptionSourcesKeepsEnabled() = runTest {
        val support = createSupport()
        val directCms = FakeDirectCms()
        directCms.fetchResult = ApiResult.Success(
            DirectSourceList(
                name = "订阅 A",
                sources = listOf(
                    source("订阅源 1", "https://sub1.example.com/api.php/provide/vod", setOf(SourceOrigin.DIRECT)),
                ),
            ),
        )
        val repository = support.repository(directCms) { _, _, _ -> FakeApi("", { null }, {}) }

        val added = repository.addDirectSubscription("https://subs.example.com/list.json/")
        assertTrue(added is ApiResult.Success)
        assertEquals("订阅 A", (added as ApiResult.Success).value.subscriptionName)
        val first = support.preferences.sources.first().single()
        assertEquals("https://subs.example.com/list.json", first.subscriptionUrl)

        repository.setSourceEnabled(first.id, false)
        directCms.fetchResult = ApiResult.Success(
            DirectSourceList(
                name = "订阅 A",
                sources = listOf(
                    source("订阅源 1 新", "https://sub1.example.com/api.php/provide/vod", setOf(SourceOrigin.DIRECT)),
                    source("订阅源 2", "https://sub2.example.com/api.php/provide/vod", setOf(SourceOrigin.DIRECT)),
                ),
            ),
        )

        val refreshed = repository.refreshDirectSubscription("https://subs.example.com/list.json")
        assertTrue(refreshed is ApiResult.Success)
        val sources = support.preferences.sources.first()
        assertEquals(2, sources.size)
        assertFalse(sources.first { it.name == "订阅源 1 新" }.enabled)
        assertEquals(1, support.preferences.directSubscriptions.first().size)
    }

    @Test
    fun logout_keepsDirectSourcesButClearsServerSources() = runTest {
        val support = createSupport()
        val serverSource = source("服务端源", "https://server.example.com/api.php/provide/vod")
        val directSource = source(
            "直连源",
            "https://direct.example.com/api.php/provide/vod",
            setOf(SourceOrigin.DIRECT),
        )
        support.preferences.setSources(listOf(serverSource, directSource))
        support.preferences.setDirectSubscriptions(
            listOf(DirectSubscription("https://subs.example.com/list.json", "订阅 A", 1L)),
        )
        val repository = support.repository { _, _, _ -> FakeApi("", { null }, {}) }

        repository.logout()

        val remaining = support.preferences.sources.first()
        assertEquals(listOf("直连源"), remaining.map { it.name })
        assertEquals(setOf(SourceOrigin.DIRECT), remaining.single().origins)
        assertEquals(1, support.preferences.directSubscriptions.first().size)
    }
```

- 在类末尾（`FakeSourceHealthActions` 前或后）新增 fake：

```kotlin
    private class FakeDirectCms : DirectCms {
        var searchResult: ApiResult<SearchResult> = ApiResult.Success(SearchResult(emptyList(), 0))
        var detailResult: ApiResult<VideoDetail> = ApiResult.NetworkFailure("unused")
        var testResult: ApiResult<Unit> = ApiResult.Success(Unit)
        var fetchResult: ApiResult<DirectSourceList> = ApiResult.NetworkFailure("unused")
        var lastSearchSources: List<SourceConfig>? = null
        var lastDetailId: String? = null

        override suspend fun search(keyword: String, sources: List<SourceConfig>): ApiResult<SearchResult> {
            lastSearchSources = sources
            return searchResult
        }

        override suspend fun detail(vodId: String, source: SourceConfig): ApiResult<VideoDetail> {
            lastDetailId = vodId
            return detailResult
        }

        override suspend fun test(source: SourceConfig): ApiResult<Unit> = testResult

        override suspend fun fetchSourceList(url: String): ApiResult<DirectSourceList> = fetchResult
    }
```

4. 运行相关测试并提交：

```bash
./gradlew :app:testDebugUnitTest --tests "com.cyj4215.libretvmobile.data.repository.LibreTvRepositoryTest" --console=plain
# 期望：BUILD SUCCESSFUL
git add app/src/main/java/com/cyj4215/libretvmobile/data/repository/LibreTvRepository.kt \
  app/src/main/java/com/cyj4215/libretvmobile/di/AppContainer.kt \
  app/src/test/java/com/cyj4215/libretvmobile/data/repository/LibreTvRepositoryTest.kt
git commit -m "feat: route direct sources through repository search and detail"
```

---

## Task 8：本地数据导出/导入包含直连订阅

**Files:**
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/data/transfer/LocalDataSnapshot.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/data/transfer/LocalDataTransfer.kt`
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/data/transfer/LocalDataTransferCodec.kt`
- Modify test: `app/src/test/java/com/cyj4215/libretvmobile/data/transfer/LocalDataTransferCodecTest.kt`
- Modify test: `app/src/test/java/com/cyj4215/libretvmobile/data/transfer/DefaultLocalDataTransferTest.kt`

**Steps:**

1. `LocalDataSnapshot.kt`：import `DirectSubscription`，在字段末尾加：

```kotlin
    val directSubscriptions: List<DirectSubscription> = emptyList(),
```

2. `LocalDataTransfer.kt`：

- `export()` 增加：

```kotlin
        directSubscriptions = preferences.directSubscriptions.first(),
```

- `import()` 在 `preferences.setLiveSources(snapshot.liveSources)` 块之后加：

```kotlin
            preferences.setDirectSubscriptions(snapshot.directSubscriptions)
            undoSteps += { preferences.setDirectSubscriptions(rollbackSnapshot.directSubscriptions) }
```

3. `LocalDataTransferCodec.kt`：

- import `DirectSubscriptionCodec`。
- `decode` 的 `LocalDataSnapshot(...)` 末尾加：

```kotlin
                directSubscriptions = DirectSubscriptionCodec.decode(arrayText(root, "directSubscriptions")),
```

- `encodeRaw` 加：

```kotlin
        put("directSubscriptions", JSONArray(DirectSubscriptionCodec.encode(snapshot.directSubscriptions)))
```

（`arrayText` 对旧快照缺字段返回空字符串，decode 返回空列表；version 保持 1。）

4. 在 `LocalDataTransferCodecTest.kt` 添加：

```kotlin
    @Test
    fun codec_roundTripsDirectSubscriptionsAndAcceptsLegacySnapshot() {
        val snapshot = LocalDataSnapshot(
            directSubscriptions = listOf(
                com.cyj4215.libretvmobile.data.direct.DirectSubscription(
                    "https://subs.example.com/list.json",
                    "订阅 A",
                    123L,
                ),
            ),
        )
        val decoded = LocalDataTransferCodec.decode(LocalDataTransferCodec.encode(snapshot)).getOrThrow()
        assertEquals(snapshot.directSubscriptions, decoded.directSubscriptions)

        val legacy = org.json.JSONObject(LocalDataTransferCodec.encode(LocalDataSnapshot()))
            .apply { remove("directSubscriptions") }
            .toString()
        assertEquals(emptyList<Any>(), LocalDataTransferCodec.decode(legacy).getOrThrow().directSubscriptions)
    }
```

5. 在 `DefaultLocalDataTransferTest.kt` 添加（沿用文件内的 `preferences()` helper 与 `MemoryHistory`/`MemoryWatchlist`）：

```kotlin
    @Test
    fun importAndExport_includeDirectSubscriptions() = runTest {
        val preferences = preferences()
        val subscriptions = listOf(
            com.cyj4215.libretvmobile.data.direct.DirectSubscription(
                "https://subs.example.com/list.json",
                "订阅 A",
                42L,
            ),
        )
        val transfer = DefaultLocalDataTransfer(
            preferences = preferences,
            history = MemoryHistory(emptyList()),
            watchlist = MemoryWatchlist(emptyList()),
        )

        transfer.import(LocalDataSnapshot(directSubscriptions = subscriptions))

        assertEquals(subscriptions, preferences.directSubscriptions.first())
        assertEquals(subscriptions, transfer.export().directSubscriptions)
    }
```

6. 运行并提交：

```bash
./gradlew :app:testDebugUnitTest --tests "com.cyj4215.libretvmobile.data.transfer.*" --console=plain
# 期望：BUILD SUCCESSFUL
git add app/src/main/java/com/cyj4215/libretvmobile/data/transfer app/src/test/java/com/cyj4215/libretvmobile/data/transfer
git commit -m "feat: include direct subscriptions in local data transfer"
```

---

## Task 9：SourcesViewModel 直连状态与动作

**Files:**
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/sources/SourcesViewModel.kt`
- Modify test: `app/src/test/java/com/cyj4215/libretvmobile/ui/screens/sources/SourcesViewModelTest.kt`

**Interfaces consumed:** Task 7 的 `SourcesRepository` 新方法。
**Interfaces produced：**
- `SourcesUiState.Success` 新增 `directSubscriptions`、`directBusy`、`directSummary`
- ViewModel 方法：`importDirectJson(text, onResult)`、`addDirectSubscription(url, onResult)`、`refreshDirectSubscription(url)`、`deleteDirectSubscription(url)`、`deleteDirectSource(id)`

**Steps:**

1. 修改 `SourcesUiState.Success`：

```kotlin
    data class Success(
        val sources: List<SourceConfig>,
        val warning: String? = null,
        val healthBySourceId: Map<String, SourceHealth> = emptyMap(),
        val testingIds: Set<String> = emptySet(),
        val testingAll: Boolean = false,
        val directSubscriptions: List<DirectSubscription> = emptyList(),
        val directBusy: Boolean = false,
        val directSummary: String? = null,
    ) : SourcesUiState
```

2. 添加 import：`com.cyj4215.libretvmobile.data.direct.DirectImportSummary`、`com.cyj4215.libretvmobile.data.direct.DirectSubscription`。

3. 在 ViewModel 中添加方法（放在 `deleteManual` 后）：

```kotlin
    fun importDirectJson(text: String, onResult: (String?) -> Unit = {}) {
        if (text.isBlank()) {
            onResult("请粘贴 LibreTV 源配置 JSON")
            return
        }
        launchDirectAction(onResult) { repository.importDirectSources(text) }
    }

    fun addDirectSubscription(url: String, onResult: (String?) -> Unit = {}) {
        if (url.isBlank()) {
            onResult("请输入订阅链接")
            return
        }
        launchDirectAction(onResult) { repository.addDirectSubscription(url) }
    }

    fun refreshDirectSubscription(url: String) {
        launchDirectAction({}) { repository.refreshDirectSubscription(url) }
    }

    fun deleteDirectSubscription(url: String) {
        val current = _state.value as? SourcesUiState.Success ?: return
        if (current.directBusy) return
        viewModelScope.launch {
            _state.value = current.copy(directBusy = true)
            repository.deleteDirectSubscription(url)
            loadCurrent()
        }
    }

    fun deleteDirectSource(id: String) {
        viewModelScope.launch {
            repository.deleteDirectSource(id)
            loadCurrent()
        }
    }

    private fun launchDirectAction(
        onResult: (String?) -> Unit,
        call: suspend () -> ApiResult<DirectImportSummary>,
    ) {
        val current = _state.value as? SourcesUiState.Success ?: return
        if (current.directBusy) {
            onResult("正在处理中，请稍候")
            return
        }
        _state.value = current.copy(directBusy = true, warning = null)
        viewModelScope.launch {
            try {
                when (val result = call()) {
                    is ApiResult.Success -> {
                        val summaryText = summaryText(result.value)
                        loadCurrent(directSummary = summaryText)
                        onResult(null)
                    }
                    else -> {
                        val message = result.message()
                        loadCurrent(warning = message)
                        onResult(message)
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                val message = error.message ?: "操作失败"
                loadCurrent(warning = message)
                onResult(message)
            }
        }
    }

    private fun summaryText(summary: DirectImportSummary): String {
        val prefix = summary.subscriptionName?.takeIf { it.isNotBlank() }
            ?.let { "订阅「$it」：" }
            .orEmpty()
        return prefix + summary.summaryText()
    }
```

4. 修改 `loadCurrent`：

```kotlin
    private suspend fun loadCurrent(
        warning: String? = null,
        completedTestId: String? = null,
        testingAll: Boolean? = null,
        directSummary: String? = null,
    ) {
        val current = _state.value as? SourcesUiState.Success
        val pendingTests = current
            ?.testingIds
            .orEmpty()
            .minus(setOfNotNull(completedTestId))
        _state.value = SourcesUiState.Success(
            sources = repository.currentSources(),
            warning = warning,
            healthBySourceId = repository.health(),
            testingIds = pendingTests,
            testingAll = testingAll ?: current?.testingAll ?: false,
            directSubscriptions = repository.currentDirectSubscriptions(),
            directBusy = false,
            directSummary = directSummary,
        )
    }
```

5. 更新 `SourcesViewModelTest` 中实现 `SourcesRepository` 的 fake：增加 6 个方法（返回默认成功/空列表），并新增测试：

```kotlin
    @Test
    fun importDirectJson_success_setsSummaryAndClearsBusy() = runTest {
        val repository = FakeSourcesRepository()
        repository.importResult = ApiResult.Success(
            DirectImportSummary(imported = 2, duplicates = 1, liveIgnored = 1),
        )
        val viewModel = SourcesViewModel(repository)
        advanceUntilIdle()

        var result: String? = "not-called"
        viewModel.importDirectJson("""{"sources":[]}""") { result = it }
        advanceUntilIdle()

        assertEquals(null, result)
        val state = viewModel.state.value as SourcesUiState.Success
        assertEquals("已导入 2 个点播源，跳过 1 个重复源、未导入 1 个直播源。", state.directSummary)
        assertEquals(false, state.directBusy)
    }

    @Test
    fun importDirectJson_failure_reportsInlineErrorAndKeepsSources() = runTest {
        val repository = FakeSourcesRepository()
        repository.importResult = ApiResult.ParseFailure("订阅内容格式不正确（缺少 sources 数组）")
        val viewModel = SourcesViewModel(repository)
        advanceUntilIdle()

        var result: String? = null
        viewModel.importDirectJson("{}") { result = it }
        advanceUntilIdle()

        assertEquals("订阅内容格式不正确（缺少 sources 数组）", result)
        assertEquals(false, (viewModel.state.value as SourcesUiState.Success).directBusy)
    }
```

（`FakeSourcesRepository` 若在测试文件内已有，则在其类中补 `importResult` 字段与新增方法；若没有，新建实现 `SourcesRepository` 的 fake，所有既有方法按现有测试实现补齐，新增方法默认返回 `ApiResult.Success(DirectImportSummary())`、`emptyList()`。）

6. 运行并提交：

```bash
./gradlew :app:testDebugUnitTest --tests "com.cyj4215.libretvmobile.ui.screens.sources.SourcesViewModelTest" --console=plain
# 期望：BUILD SUCCESSFUL
git add app/src/main/java/com/cyj4215/libretvmobile/ui/screens/sources/SourcesViewModel.kt \
  app/src/test/java/com/cyj4215/libretvmobile/ui/screens/sources/SourcesViewModelTest.kt
git commit -m "feat: add direct source actions to SourcesViewModel"
```

---

## Task 10：SourcesScreen 直连片区与导入弹窗

**Files:**
- Modify: `app/src/main/java/com/cyj4215/libretvmobile/ui/screens/sources/SourcesScreen.kt`
- Modify test: `app/src/androidTest/java/com/cyj4215/libretvmobile/ui/screens/sources/SourcesScreenTest.kt`

**Interfaces consumed:** Task 9 状态与回调。

**Steps:**

1. `SourcesScreen.kt` 改动：

a. 加上新回调参数（带默认值，避免破坏既有测试调用）：

```kotlin
    onImportDirectJson: (String, (String?) -> Unit) -> Unit = { _, _ -> },
    onAddDirectSubscription: (String, (String?) -> Unit) -> Unit = { _, _ -> },
    onRefreshDirectSubscription: (String) -> Unit = {},
    onDeleteDirectSubscription: (String) -> Unit = {},
    onDeleteDirectSource: (String) -> Unit = {},
```

`SourcesRoute` 传入：

```kotlin
        onImportDirectJson = viewModel::importDirectJson,
        onAddDirectSubscription = viewModel::addDirectSubscription,
        onRefreshDirectSubscription = viewModel::refreshDirectSubscription,
        onDeleteDirectSubscription = viewModel::deleteDirectSubscription,
        onDeleteDirectSource = viewModel::deleteDirectSource,
```

b. 在 `SourcesScreen` 中增加状态：

```kotlin
    var showImportDialog by remember { mutableStateOf(false) }
    var deleteSubscriptionTarget by remember { mutableStateOf<DirectSubscription?>(null) }
```

c. 替换 `is SourcesUiState.Success ->` 分支内内容（在 warning 之后）：

```kotlin
                    val directSources = state.sources.filter { SourceOrigin.DIRECT in it.origins }
                    val otherSources = state.sources.filterNot { SourceOrigin.DIRECT in it.origins }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item(key = "direct-header") {
                            DirectHeaderCard(
                                subscriptions = state.directSubscriptions,
                                directSources = directSources,
                                busy = state.directBusy,
                                summary = state.directSummary,
                                onImportClick = { showImportDialog = true },
                                onRefreshSubscription = onRefreshDirectSubscription,
                                onDeleteSubscription = { deleteSubscriptionTarget = it },
                            )
                        }
                        items(directSources, key = { "direct-${it.id}" }) { source ->
                            SourceRow(
                                source = source,
                                health = state.healthBySourceId[source.id],
                                testing = source.id in state.testingIds,
                                testAllRunning = state.testingAll,
                                onToggle = onToggle,
                                onTest = onTest,
                                onEdit = {},
                                onDelete = { deleteTarget = source },
                            )
                        }
                        if (state.sources.isEmpty()) {
                            item(key = "empty") {
                                PaperEmptyState(
                                    title = "还没有可用的点播片源",
                                    message = "可以在上方导入直连片源，点击右上角“添加”手动填写 CMS API 地址，或在服务端配置默认片源后刷新。",
                                    modifier = Modifier.padding(horizontal = 4.dp),
                                )
                            }
                        }
                        items(otherSources, key = SourceConfig::id) { source ->
                            SourceRow(
                                source = source,
                                health = state.healthBySourceId[source.id],
                                testing = source.id in state.testingIds,
                                testAllRunning = state.testingAll,
                                onToggle = onToggle,
                                onTest = onTest,
                                onEdit = { editTarget = source },
                                onDelete = { deleteTarget = source },
                            )
                        }
                    }
```

（删除原先 `if (state.sources.isEmpty()) PaperEmptyState else LazyColumn` 分支。）

d. 在 `SourcesScreen` 末尾的现有 dialogs 之后增加：

```kotlin
    if (showImportDialog) {
        DirectImportDialog(
            onDismiss = { showImportDialog = false },
            onImportJson = onImportDirectJson,
            onAddSubscription = onAddDirectSubscription,
        )
    }

    deleteSubscriptionTarget?.let { target ->
        ConfirmDialog(
            title = "删除直连订阅",
            message = "将移除订阅「${target.name.ifBlank { target.url }}」及其导入的直连片源，不影响服务端片源。",
            confirmLabel = "删除",
            onConfirm = {
                deleteSubscriptionTarget = null
                onDeleteDirectSubscription(target.url)
            },
            onDismiss = { deleteSubscriptionTarget = null },
        )
    }
```

e. 修改原有 `deleteTarget` 的 ConfirmDialog `onConfirm`：

```kotlin
            onConfirm = {
                val target = deleteTarget
                deleteTarget = null
                if (target != null) {
                    if (SourceOrigin.DIRECT in target.origins) {
                        onDeleteDirectSource(target.id)
                    } else {
                        onDeleteManual(target.id)
                    }
                }
            },
```

f. 修改 `SourceRow`：

- 末尾操作行：

```kotlin
                if (isManual) {
                    TextButton(onClick = onEdit) { Text("编辑") }
                    TextButton(onClick = onDelete) { Text("删除") }
                } else if (SourceOrigin.DIRECT in source.origins) {
                    TextButton(onClick = onDelete) { Text("删除") }
                }
```

- 在 host Text 之后加：

```kotlin
                    if (source.url.startsWith("http://", ignoreCase = true)) {
                        Text(
                            text = "HTTP 地址不加密",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
```

g. `provenanceLabel` 增加：

```kotlin
    if (SourceOrigin.DIRECT in origins) add("直连")
```

h. 新增 composables（放在 `SourceDialog` 前）：

```kotlin
@Composable
private fun DirectHeaderCard(
    subscriptions: List<DirectSubscription>,
    directSources: List<SourceConfig>,
    busy: Boolean,
    summary: String?,
    onImportClick: () -> Unit,
    onRefreshSubscription: (String) -> Unit,
    onDeleteSubscription: (DirectSubscription) -> Unit,
) {
    PaperCard(contentPadding = PaddingValues(14.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "直连片源",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                )
                PaperBadge(text = "本地直连")
            }
            Text(
                text = "兼容 LibreTV 源配置；搜索时由手机直连苹果CMS接口，不经过服务端。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            summary?.let { text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = onImportClick, enabled = !busy) {
                Text(if (busy) "处理中…" else "导入配置")
            }
            if (subscriptions.isEmpty() && directSources.isEmpty()) {
                Text(
                    text = "还没有直连片源。粘贴 LibreTV 源配置 JSON，或添加订阅链接导入。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            subscriptions.forEach { subscription ->
                val count = directSources.count { it.subscriptionUrl == subscription.url }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = subscription.name.ifBlank { hostOf(subscription.url) },
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleSmall,
                        )
                        PaperBadge(text = "订阅")
                    }
                    Text(
                        text = "${hostOf(subscription.url)} · 点播 $count 个 · ${lastSyncedLabel(subscription.lastSyncedAt)}",
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            onClick = { onRefreshSubscription(subscription.url) },
                            enabled = !busy,
                        ) { Text(if (busy) "处理中…" else "刷新") }
                        TextButton(
                            onClick = { onDeleteSubscription(subscription) },
                            enabled = !busy,
                        ) { Text("删除") }
                    }
                }
            }
        }
    }
}

@Composable
private fun DirectImportDialog(
    onDismiss: () -> Unit,
    onImportJson: (String, (String?) -> Unit) -> Unit,
    onAddSubscription: (String, (String?) -> Unit) -> Unit,
) {
    var mode by remember { mutableStateOf(0) }
    var jsonText by remember { mutableStateOf("") }
    var urlText by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var submitting by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = { if (!submitting) onDismiss() }) {
        PaperCard(contentPadding = PaddingValues(18.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(text = "导入直连片源", style = MaterialTheme.typography.titleLarge)
                PaperFilterChips(
                    labels = listOf("粘贴 JSON", "订阅链接"),
                    selectedIndex = mode,
                    onSelect = { index ->
                        if (!submitting) {
                            mode = index
                            error = null
                        }
                    },
                )
                if (mode == 0) {
                    OutlinedTextField(
                        value = jsonText,
                        onValueChange = { jsonText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 160.dp)
                            .testTag("direct-json-input"),
                        label = { Text("LibreTV 源配置 JSON") },
                        placeholder = { Text("{\"sources\":[{\"name\":\"…\",\"url\":\"https://…/api.php/provide/vod\"}]}") },
                        enabled = !submitting,
                    )
                } else {
                    OutlinedTextField(
                        value = urlText,
                        onValueChange = { urlText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("direct-url-input"),
                        singleLine = true,
                        label = { Text("订阅链接") },
                        placeholder = { Text("https://example.com/sources.json") },
                        enabled = !submitting,
                    )
                }
                error?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = onDismiss,
                        enabled = !submitting,
                    ) { Text("取消") }
                    PaperButton(
                        onClick = {
                            val handle: (String?) -> Unit = { message ->
                                submitting = false
                                if (message == null) onDismiss() else error = message
                            }
                            when {
                                mode == 0 && jsonText.isBlank() -> error = "请粘贴 LibreTV 源配置 JSON"
                                mode == 1 && urlText.isBlank() -> error = "请输入订阅链接"
                                else -> {
                                    submitting = true
                                    error = null
                                    if (mode == 0) onImportJson(jsonText, handle) else onAddSubscription(urlText, handle)
                                }
                            }
                        },
                        enabled = !submitting,
                    ) { Text(if (submitting) "导入中…" else if (mode == 0) "导入" else "添加") }
                }
            }
        }
    }
}

private fun lastSyncedLabel(timestamp: Long): String =
    if (timestamp <= 0L) "尚未同步" else
        "上次同步 " + SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))
```

需要新增 import：`com.cyj4215.libretvmobile.data.direct.DirectSubscription`、`androidx.compose.foundation.layout.heightIn`、`com.cyj4215.libretvmobile.ui.components.PaperFilterChips`、`androidx.compose.ui.platform.testTag`。

2. 在 `SourcesScreenTest.kt` 添加测试并更新既有空态文案断言：

- 既有 `emptySources_showsUserFriendlyEmptyCopyWithoutInternalConfig` 的期望文案改为：
  `"可以在上方导入直连片源，点击右上角“添加”手动填写 CMS API 地址，或在服务端配置默认片源后刷新。"`
- 新增测试（imports 需补 `onAllNodesWithText`、`performTextInput`、`onNodeWithTag`、`SourceConfig`、`SourceOrigin`）：

```kotlin
    @Test
    fun directSection_empty_showsImportGuideAndButton() {
        composeRule.setContent {
            LibreTvMobileTheme {
                SourcesScreen(state = SourcesUiState.Success(sources = emptyList()))
            }
        }
        composeRule.onNodeWithText("直连片源").assertIsDisplayed()
        composeRule.onNodeWithText("还没有直连片源。粘贴 LibreTV 源配置 JSON，或添加订阅链接导入。").assertIsDisplayed()
        composeRule.onNodeWithText("导入配置").assertIsDisplayed()
    }

    @Test
    fun directSource_showsDirectBadgeHttpWarningAndDeletes() {
        val direct = SourceConfig(
            id = "direct-1",
            key = "direct-1",
            name = "直连源",
            url = "http://direct.example.com/api.php/provide/vod",
            origins = setOf(SourceOrigin.DIRECT),
        )
        var deletedId: String? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                SourcesScreen(
                    state = SourcesUiState.Success(sources = listOf(direct)),
                    onDeleteDirectSource = { deletedId = it },
                )
            }
        }
        composeRule.onNodeWithText("直连").assertIsDisplayed()
        composeRule.onNodeWithText("HTTP 地址不加密").assertIsDisplayed()
        composeRule.onAllNodesWithText("删除")[0].performClick()
        composeRule.onNodeWithText("删除片源").assertIsDisplayed()
        composeRule.onAllNodesWithText("删除")
            .fetchSemanticsNodes()
            .lastIndex
            .let { last -> composeRule.onAllNodesWithText("删除")[last].performClick() }
        assertEquals("direct-1", deletedId)
    }

    @Test
    fun importDialog_validatesAndShowsInlineError() {
        var capturedText: String? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                SourcesScreen(
                    state = SourcesUiState.Success(sources = emptyList()),
                    onImportDirectJson = { text, onResult ->
                        capturedText = text
                        onResult("订阅内容格式不正确（缺少 sources 数组）")
                    },
                )
            }
        }
        composeRule.onNodeWithText("导入配置").performClick()
        composeRule.onNodeWithText("导入直连片源").assertIsDisplayed()
        composeRule.onNodeWithText("导入").performClick()
        composeRule.onNodeWithText("请粘贴 LibreTV 源配置 JSON").assertIsDisplayed()
        composeRule.onNodeWithTag("direct-json-input").performTextInput("{\"sources\":[]}")
        composeRule.onNodeWithText("导入").performClick()
        composeRule.onNodeWithText("订阅内容格式不正确（缺少 sources 数组）").assertIsDisplayed()
        assertEquals("{\"sources\":[]}", capturedText)
    }
```

说明：删除确认对话框复用现有 `deleteTarget` ConfirmDialog（标题 `"删除片源"`、确认按钮 `"删除"`），所以测试里第一次点击行内“删除”后，标题仍是 `"删除片源"`，再点击列表里最后一个 `"删除"`（确认按钮）完成删除。

3. 编译测试并走查（模拟器保持关闭时只编译）：

```bash
./gradlew :app:compileDebugAndroidTestKotlin --console=plain
# 期望：BUILD SUCCESSFUL
git add app/src/main/java/com/cyj4215/libretvmobile/ui/screens/sources/SourcesScreen.kt \
  app/src/androidTest/java/com/cyj4215/libretvmobile/ui/screens/sources/SourcesScreenTest.kt
git commit -m "feat: add direct sources section and import dialog to SourcesScreen"
```

---

## Task 11：模拟器走查、文档更新与发布前验证

**Files:**
- Modify: `~/.hermes/cache/scratch/mock/server.py`（扩展 CMS 路由）
- Modify: `PRODUCT.md`、`DESIGN.md`、`AGENTS.md`、`README.md`
- Modify: `app/build.gradle.kts`（versionCode 19 / versionName 3.12.0）
- Create: `dist/RELEASE_NOTES-3.12.0.md`

**Steps:**

1. 给 mock server 的 `Handler.do_GET` 在 `if path == "/source/a" or path == "/source/b":` 之前插入：

```python
        if path == "/cms/api.php/provide/vod":
            ac = (query.get("ac") or [""])[0]
            if ac == "videolist" and "ids" in query:
                vid = query["ids"][0]
                body = {
                    "code": 1,
                    "list": [{
                        "vod_id": vid,
                        "vod_name": "直连测试影片",
                        "vod_pic": "http://10.0.2.2:8787/img/a.jpg",
                        "vod_content": "直连片源简介",
                        "vod_year": "2026",
                        "vod_area": "大陆",
                        "vod_actor": "测试演员",
                        "vod_remarks": "更新至2集",
                        "vod_play_url": "线路一$第1集$http://10.0.2.2:8787/hls/index.m3u8#第2集$http://10.0.2.2:8787/hls/index.m3u8",
                    }],
                }
                return self._send(200, json.dumps(body))
            wd = (query.get("wd") or [""])[0]
            pg = (query.get("pg") or ["1"])[0]
            items = []
            if pg == "1":
                items = [{
                    "vod_id": 629547627293179909,
                    "vod_name": "直连测试影片",
                    "vod_pic": "http://10.0.2.2:8787/img/a.jpg",
                    "type_name": "剧情",
                    "vod_year": "2026",
                    "vod_area": "大陆",
                    "vod_remarks": "更新至2集",
                }]
            return self._send(200, json.dumps({"code": 1, "pagecount": 1, "list": items}))
        if path == "/sub/sources.json":
            return self._send(200, json.dumps({
                "name": "演示直连订阅",
                "sources": [{"name": "演示直连源", "url": "http://10.0.2.2:8787/cms/api.php/provide/vod"}],
            }))
```

2. 启动 mock + 模拟器（与 3.11.0 走查相同命令），安装 debug APK，完整走查：

```bash
lsof -ti :8787 | xargs kill 2>/dev/null; python3 ~/.hermes/cache/scratch/mock/server.py &
export ANDROID_HOME=$HOME/Library/Android/sdk
$ANDROID_HOME/emulator/emulator -avd libretv_test -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect -memory 2048 &
adb wait-for-device && (until [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]; do sleep 2; done)
adb shell settings put system font_scale 1.0
adb shell cmd window user-rotation lock 0
./gradlew assembleDebug --console=plain && adb install -r app/build/outputs/apk/debug/app-debug.apk
```

手工走查清单（用 `uiautomator dump` + 截图 + `vision_analyze`）：

- 连接 mock 服务端（http://10.0.2.2:8787，密码按之前 mock 配置）→ 设置 → 数据源 → 点播片源 → 直连片源区可见。
- 导入配置 → 粘贴 JSON `{"sources":[{"name":"演示直连源","url":"http://10.0.2.2:8787/cms/api.php/provide/vod"}],"liveSources":[{"name":"L","url":"http://x/list.m3u"}]}` → 导入 → 摘要显示“已导入 1 个点播源，未导入 1 个直播源。”→ 列表出现“直连”纸签 + “HTTP 地址不加密”。
- 搜索“直连测试” → 结果出现“直连测试影片 / 演示直连源” → 进入详情 → “播放第 1 集” → 播放 HLS 成功。
- 订阅链接 `http://10.0.2.2:8787/sub/sources.json` → 添加 → 订阅条目出现「演示直连订阅」→ 刷新/删除。
- 源测试按钮 → 健康状态变为“可用”。
- 检查 mock 请求日志确认 `/cms/...` 请求无 Cookie（可在 server.py 的 do_GET 开头临时打印 `self.headers.get("Cookie")`，走查后删除或保留仅日志）。
- 1.3× 与 2.0× 字体下复查片源管理页与导入弹窗；横屏下复查。
- `adb shell settings put system font_scale 1.0` 复位；走查后关闭 mock 与模拟器。

3. 文档更新（按 spec §9 与 §12 的最终状态改写）：
   - `PRODUCT.md`：Capabilities 增加「直连片源」条目（粘贴/订阅 LibreTV-SourceList JSON、`api_site` 对象、搜索/详情本地直连、源测试、HTTP 警示、liveSources 忽略）；约束中把“明确不做：抓取第三方 CMS HTML 页面或采集外部资源站”改为“不内置、不分发源配置；允许用户自行导入 LibreTV 兼容直连源并由客户端直连；不抓取资源站目录页，仅在详情接口无剧集时回退用户指定源的详情页”；Operating Context 数据位置补充直连源与订阅元数据；验证段落更新测试数量。
   - `AGENTS.md`：接口与安全章节补充直连片源协议（`?ac=videolist&wd=&pg=`、`?ac=videolist&ids=`、`wd=test`、Chrome UA、绝不发送 `ltv_session`、liveSources v1 忽略、详情页回退规则；不内置源）。
   - `DESIGN.md`：片源管理新增「直连片源」区/导入弹窗规范（标题、说明、纸签“本地直连/直连/订阅”、HTTP 警示、空态文案、导入摘要、按钮文案）。
   - `README.md`：功能列表、当前版本 3.12.0、验证状态与测试数量（以实际跑完为准）。

4. 版本号：`app/build.gradle.kts` 改 `versionCode = 19`、`versionName = "3.12.0"`。

5. 全量验证（按顺序，先 JVM/lint/构建再模拟器全量）：

```bash
./gradlew testDebugUnitTest :app:compileDebugAndroidTestKotlin lint assembleDebug --console=plain
# 期望：BUILD SUCCESSFUL；lint 0 errors
./gradlew connectedDebugAndroidTest --console=plain
# 期望：全部通过（原 207 项 + 新增测试），0 failed
```

`connectedDebugAndroidTest` 后清理模拟器与 mock：

```bash
lsof -ti :8787 | xargs kill 2>/dev/null
adb emu kill >/dev/null 2>&1
```

6. 提交文档与版本号：

```bash
git add PRODUCT.md DESIGN.md AGENTS.md README.md app/build.gradle.kts
git commit -m "docs: document direct video sources; chore: bump version to 3.12.0"
```

7. 发布（用户确认后执行，沿用既有流程）：

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
export PATH=$JAVA_HOME/bin:$HOME/Library/Android/sdk/build-tools/36.0.0:$PATH
# 载入 .signing/signing.properties 后：
export ANDROID_KEYSTORE_FILE="$(grep '^keystore=' .signing/signing.properties | cut -d= -f2-)" \
  ANDROID_KEYSTORE_PASSWORD="$(grep '^storePassword=' .signing/signing.properties | cut -d= -f2-)" \
  ANDROID_KEY_ALIAS="$(grep '^keyAlias=' .signing/signing.properties | cut -d= -f2-)" \
  ANDROID_KEY_PASSWORD="$(grep '^keyPassword=' .signing/signing.properties | cut -d= -f2-)"
./gradlew testDebugUnitTest :app:compileDebugAndroidTestKotlin lint assembleDebug assembleRelease --console=plain
APK=app/build/outputs/apk/release/app-release.apk
apksigner verify --verbose --print-certs $APK
aapt2 dump badging $APK | grep '^package:'
mkdir -p dist/3.12.0 && cp $APK dist/3.12.0/LibreTV-Mobile-3.12.0.apk
cp $APK dist/3.12.0/LibreTV-Mobile-3.12.0-release.apk
sha256sum dist/3.12.0/LibreTV-Mobile-3.12.0.apk | awk '{print $1 "  LibreTV-Mobile-3.12.0.apk"}' > dist/3.12.0/LibreTV-Mobile-3.12.0.apk.sha256
# 写 dist/RELEASE_NOTES-3.12.0.md（含实际 SHA-256/测试数），commit + tag v3.12.0 + push
# gh release create v3.12.0 dist/3.12.0/LibreTV-Mobile-3.12.0.apk --title "LibreTV Mobile 3.12.0" --notes-file dist/RELEASE_NOTES-3.12.0.md --latest
# 下载附件复核 sha256sum 一致；更新 scripts? 更新 vault 的 architecture.md/development-log.md 与 android-compose-ui skill
```

