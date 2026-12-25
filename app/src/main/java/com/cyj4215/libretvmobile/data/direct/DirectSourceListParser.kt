package com.cyj4215.libretvmobile.data.direct

import com.cyj4215.libretvmobile.data.api.LiveSourceConfig
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.data.api.UrlNormalizer
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener
import java.net.URI

object DirectSourceListParser {
    const val MAX_VOD_SOURCES = 100
    const val MAX_LIVE_SOURCES = 50
    private const val MAX_SAMPLES = 3

    private val HTTP_PREFIX = Regex("^https?://", RegexOption.IGNORE_CASE)
    private val EMPTY_TAIL = Regex("[?#]+$")
    private val SPIDER_ENGINE = Regex("^csp_|\\.(?:jar|js|py)(?:[?#].*)?$", RegexOption.IGNORE_CASE)
    private val LOCAL_SPIDER_PATH = Regex("^\\.{0,2}/")
    private val CMS_VOD_API = Regex("\\/api\\.php\\/provide\\/vod(?![^?#]*\\/at\\/xml)(?:[/?#]|$)", RegexOption.IGNORE_CASE)
    private val M3U_LIVE = Regex("\\.m3u8?(?:[?#].*)?$", RegexOption.IGNORE_CASE)
    private val TXT_LIVE = Regex("\\.txt(?:[?#].*)?$", RegexOption.IGNORE_CASE)
    private val CONTROL_ESCAPES = mapOf(
        '\n' to "\\n",
        '\r' to "\\r",
        '\t' to "\\t",
    )

    private data class RawSource(
        val fallbackName: String?,
        val url: String?,
        val name: String?,
        val detail: String?,
        val isAdult: Boolean,
    )

    private data class RawLive(
        val url: String?,
        val name: String?,
        val epg: String?,
    )

    /** 收集跳过原因统计、无效计数与样本（去重、保序、最多 3 个）。 */
    private class SkipTracker {
        private val counts = LinkedHashMap<DirectSkipReason, Int>()
        private val samples = LinkedHashSet<String>()
        private val sampleSet = HashSet<String>()
        var invalid: Int = 0

        fun skip(reason: DirectSkipReason, name: String?) {
            counts[reason] = (counts[reason] ?: 0) + 1
            if (samples.size < MAX_SAMPLES) {
                name?.trim()?.takeIf { it.isNotEmpty() }?.let { sample ->
                    if (sampleSet.add(sample)) samples += sample
                }
            }
        }

        fun invalidUrl(name: String? = null) {
            invalid++
            if (samples.size < MAX_SAMPLES) {
                name?.trim()?.takeIf { it.isNotEmpty() }?.let { sample ->
                    if (sampleSet.add(sample)) samples += sample
                }
            }
        }

        fun copyCounts(): Map<DirectSkipReason, Int> = counts.toMap()

        fun copySamples(): List<String> = samples.toList()

        fun totalSkipped(): Int = invalid + counts.values.sum()
    }

    private class VodResult(
        val sources: MutableList<SourceConfig>,
        val duplicates: Int,
        val truncated: Int,
    )

    private class LiveResult(
        val sources: MutableList<LiveSourceConfig>,
        val duplicates: Int,
        val truncated: Int,
    )

    fun parse(text: String, subscriptionUrl: String = ""): DirectSourceList {
        val root = parseLenientJson(text)
        return when (detectFormat(root)) {
            Detected.TVBOX -> parseTvbox(root as JSONObject, subscriptionUrl)
            Detected.SOURCE_CATALOG -> parseSourceCatalog(root as JSONArray, subscriptionUrl)
            Detected.LIBRETV -> parseLibreTvSourceList(root, subscriptionUrl)
        }
    }

    // ---------------------------------------------------------------- 格式识别

    private enum class Detected { TVBOX, SOURCE_CATALOG, LIBRETV }

    private fun detectFormat(root: Any): Detected = when (root) {
        is JSONObject -> if (root.optJSONArray("sites") != null || root.optJSONArray("lives") != null) {
            Detected.TVBOX
        } else {
            Detected.LIBRETV
        }
        is JSONArray -> detectCatalog(root)
        else -> throw IllegalArgumentException("订阅内容格式不正确（缺少 sources / liveSources 数组）")
    }

    private fun detectCatalog(array: JSONArray): Detected {
        if (array.length() == 0) return Detected.LIBRETV
        var withBaseUrl = 0
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            if (item.has("baseUrl")) withBaseUrl++
        }
        return when (withBaseUrl) {
            0 -> Detected.LIBRETV
            array.length() -> Detected.SOURCE_CATALOG
            else -> throw IllegalArgumentException(
                "订阅内容混用了 baseUrl 与 url 两种条目，请统一为一种格式（接口目录用 baseUrl，LibreTV 源列表用 url）",
            )
        }
    }

    // ---------------------------------------------------------------- TVBOX（sites / lives）

    private fun parseTvbox(root: JSONObject, subscriptionUrl: String): DirectSourceList {
        val sites = root.optJSONArray("sites")
        val lives = root.optJSONArray("lives")
        val skipper = SkipTracker()
        val vodResult = collectVodSources(sites, subscriptionUrl, skipper)
        val liveResult = collectTvboxLiveSources(lives, subscriptionUrl, skipper)

        if (vodResult.sources.isEmpty() && liveResult.sources.isEmpty()) {
            val skipped = skipper.totalSkipped()
            throw IllegalArgumentException(
                if (skipped > 0) {
                    "配置中没有可直接导入的源：已跳过 $skipped 个条目（${skipReasonBreakdown(skipper.copyCounts(), skipper.invalid)}）" +
                        skippedSamplesSuffix(skipper.copySamples())
                } else {
                    "配置中没有可用的站点（sites / lives 均为空）"
                },
            )
        }
        return DirectSourceList(
            name = root.optStringOrNull("name"),
            sources = vodResult.sources,
            liveSources = liveResult.sources,
            format = DirectImportFormat.TVBOX,
            duplicates = vodResult.duplicates + liveResult.duplicates,
            invalid = skipper.invalid,
            skippedByReason = skipper.copyCounts(),
            truncated = vodResult.truncated + liveResult.truncated,
            skippedSamples = skipper.copySamples(),
        )
    }

    private fun collectVodSources(array: JSONArray?, subscriptionUrl: String, skipper: SkipTracker): VodResult {
        val seen = HashSet<String>()
        val sources = mutableListOf<SourceConfig>()
        var duplicates = 0
        var truncated = 0
        if (array != null) {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val name = item.optStringOrNull("name")
                val type = numberValue(item.opt("type"))
                val api = item.optStringOrNull("api")
                if (api == null) {
                    skipper.invalidUrl(name)
                    continue
                }
                if (type != null && type.toDouble() == 3.0) {
                    skipper.skip(DirectSkipReason.SPIDER, name)
                    continue
                }
                if (SPIDER_ENGINE.containsMatchIn(api)) {
                    skipper.skip(DirectSkipReason.SPIDER, name)
                    continue
                }
                if (HTTP_PREFIX.containsMatchIn(api)) {
                    // http(s) 地址，后续按 CMS 特征判定
                } else if (LOCAL_SPIDER_PATH.containsMatchIn(api)) {
                    skipper.skip(DirectSkipReason.SPIDER, name)
                    continue
                } else {
                    skipper.invalidUrl(name)
                    continue
                }
                val searchable = numberValue(item.opt("searchable"))
                if (searchable != null && searchable.toDouble() == 0.0) {
                    skipper.skip(DirectSkipReason.UNSEARCHABLE, name)
                    continue
                }
                val typeValue = type?.toDouble() ?: 0.0
                val importable = when (typeValue) {
                    1.0 -> true
                    0.0, 4.0 -> CMS_VOD_API.containsMatchIn(api)
                    else -> false
                }
                if (!importable) {
                    skipper.skip(if (typeValue == 4.0) DirectSkipReason.SPIDER else DirectSkipReason.XML, name)
                    continue
                }
                val canonical = normalizeVodUrl(api)
                if (canonical == null) {
                    skipper.invalidUrl(name)
                    continue
                }
                if (!seen.add(canonical)) {
                    duplicates++
                    continue
                }
                if (sources.size >= MAX_VOD_SOURCES) {
                    truncated++
                    continue
                }
                val id = UrlNormalizer.sourceId(canonical)
                sources += SourceConfig(
                    id = id,
                    key = id,
                    name = name ?: hostOf(canonical),
                    url = canonical,
                    detail = item.optStringOrNull("detail").orEmpty(),
                    isAdult = item.opt("isAdult") == true,
                    enabled = true,
                    origins = setOf(SourceOrigin.DIRECT),
                    sortOrder = 0,
                    subscriptionUrl = subscriptionUrl,
                )
            }
        }
        return VodResult(sources, duplicates, truncated)
    }

    private fun collectTvboxLiveSources(array: JSONArray?, subscriptionUrl: String, skipper: SkipTracker): LiveResult {
        val seen = HashSet<String>()
        val lives = mutableListOf<LiveSourceConfig>()
        var duplicates = 0
        var truncated = 0
        if (array != null) {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val name = item.optStringOrNull("name")
                val rawUrl = item.optStringOrNull("url")
                val url = normalizeLiveUrl(rawUrl)
                if (url == null) {
                    skipper.invalidUrl(name)
                    continue
                }
                val type = numberValue(item.opt("type"))
                if (type != null && type.toDouble() != 0.0) {
                    skipper.skip(DirectSkipReason.NON_M3U_LIVE, name)
                    continue
                }
                if (!M3U_LIVE.containsMatchIn(url) && TXT_LIVE.containsMatchIn(url)) {
                    skipper.skip(DirectSkipReason.NON_M3U_LIVE, name)
                    continue
                }
                val canonical = UrlNormalizer.canonicalSourceUrl(url).getOrNull()
                if (canonical == null) {
                    skipper.invalidUrl(name)
                    continue
                }
                if (!seen.add(canonical)) {
                    duplicates++
                    continue
                }
                if (lives.size >= MAX_LIVE_SOURCES) {
                    truncated++
                    continue
                }
                val id = UrlNormalizer.sourceId(canonical)
                lives += LiveSourceConfig(
                    id = id,
                    key = id,
                    name = name ?: hostOf(canonical),
                    url = url,
                    epg = normalizeLiveUrl(item.optStringOrNull("epg")),
                    enabled = true,
                    origins = setOf(SourceOrigin.DIRECT),
                    sortOrder = 0,
                    subscriptionUrl = subscriptionUrl,
                )
            }
        }
        return LiveResult(lives, duplicates, truncated)
    }

    // ---------------------------------------------------------------- 接口目录

    private fun parseSourceCatalog(array: JSONArray, subscriptionUrl: String): DirectSourceList {
        val skipper = SkipTracker()
        val seen = HashSet<String>()
        val sources = mutableListOf<SourceConfig>()
        var duplicates = 0
        var truncated = 0
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index)
            if (item == null) {
                skipper.invalidUrl()
                continue
            }
            val name = item.optStringOrNull("name")
            if (item.opt("enabled") == false) {
                skipper.skip(DirectSkipReason.DISABLED, name)
                continue
            }
            val canonical = normalizeVodUrl(item.optStringOrNull("baseUrl"))
            if (canonical == null) {
                skipper.invalidUrl(name)
                continue
            }
            if (!seen.add(canonical)) {
                duplicates++
                continue
            }
            if (sources.size >= MAX_VOD_SOURCES) {
                truncated++
                continue
            }
            val id = UrlNormalizer.sourceId(canonical)
            sources += SourceConfig(
                id = id,
                key = id,
                name = name ?: hostOf(canonical),
                url = canonical,
                detail = item.optStringOrNull("detail").orEmpty(),
                isAdult = item.opt("isAdult") == true,
                enabled = true,
                origins = setOf(SourceOrigin.DIRECT),
                sortOrder = 0,
                subscriptionUrl = subscriptionUrl,
            )
        }
        if (sources.isEmpty()) {
            val skipped = skipper.totalSkipped()
            throw IllegalArgumentException(
                if (skipped > 0) {
                    "配置中没有可导入的接口源：已跳过 $skipped 个条目（${skipReasonBreakdown(skipper.copyCounts(), skipper.invalid)}）" +
                        skippedSamplesSuffix(skipper.copySamples())
                } else {
                    "配置中没有可用的接口源"
                },
            )
        }
        return DirectSourceList(
            name = null,
            sources = sources,
            liveSources = emptyList(),
            format = DirectImportFormat.SOURCE_CATALOG,
            duplicates = duplicates,
            invalid = skipper.invalid,
            skippedByReason = skipper.copyCounts(),
            truncated = truncated,
            skippedSamples = skipper.copySamples(),
        )
    }

    // ---------------------------------------------------------------- LibreTV-SourceList / 旧 api_site / 裸数组

    private fun parseLibreTvSourceList(root: Any, subscriptionUrl: String): DirectSourceList {
        val listName: String?
        val rawSources: List<RawSource?>
        val rawLives: List<RawLive?>
        if (root is JSONObject) {
            val sources = root.optJSONArray("sources")
            val live = root.optJSONArray("liveSources")
            if (sources != null || live != null) {
                listName = root.optStringOrNull("name")
                rawSources = sources?.let(::arrayObjects).orEmpty()
                rawLives = live?.let(::arrayLives).orEmpty()
            } else {
                val apiSite = parseApiSite(root)
                    ?: throw IllegalArgumentException("订阅内容格式不正确（缺少 sources / liveSources 数组）")
                listName = null
                rawSources = apiSite
                rawLives = emptyList()
            }
        } else {
            listName = null
            rawSources = (root as JSONArray).let(::arrayObjects)
            rawLives = emptyList()
        }

        val skipper = SkipTracker()
        val vodResult = collectLibreTvSources(rawSources, subscriptionUrl, skipper)
        val liveResult = collectLibreTvLiveSources(rawLives, subscriptionUrl, skipper)
        if (vodResult.sources.isEmpty() && liveResult.sources.isEmpty()) {
            val looksLikeEmpty = rawSources.isEmpty() && rawLives.isEmpty()
            throw IllegalArgumentException(
                if (looksLikeEmpty) {
                    "订阅内容为空（没有点播源或直播源）"
                } else {
                    "没有可用的点播源或直播源（无效 ${skipper.invalid} 个，重复 ${vodResult.duplicates + liveResult.duplicates} 个）"
                },
            )
        }
        return DirectSourceList(
            name = listName,
            sources = vodResult.sources,
            liveSources = liveResult.sources,
            format = DirectImportFormat.LIBRETV,
            duplicates = vodResult.duplicates + liveResult.duplicates,
            invalid = skipper.invalid,
            skippedByReason = skipper.copyCounts(),
            truncated = vodResult.truncated + liveResult.truncated,
            skippedSamples = skipper.copySamples(),
        )
    }

    private fun collectLibreTvSources(
        rawSources: List<RawSource?>,
        subscriptionUrl: String,
        skipper: SkipTracker,
    ): VodResult {
        val seen = HashSet<String>()
        val sources = mutableListOf<SourceConfig>()
        var duplicates = 0
        var truncated = 0
        for (raw in rawSources) {
            if (raw == null) {
                skipper.invalidUrl()
                continue
            }
            val rawUrl = raw.url?.trim().orEmpty()
            if (rawUrl.isEmpty() || !HTTP_PREFIX.containsMatchIn(rawUrl)) {
                skipper.invalidUrl(raw.name)
                continue
            }
            val canonical = normalizeVodUrl(rawUrl) ?: run {
                skipper.invalidUrl(raw.name)
                null
            }
            if (canonical == null) continue
            if (!seen.add(canonical)) {
                duplicates++
                continue
            }
            if (sources.size >= MAX_VOD_SOURCES) {
                truncated++
                continue
            }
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
        return VodResult(sources, duplicates, truncated)
    }

    private fun collectLibreTvLiveSources(
        rawLives: List<RawLive?>,
        subscriptionUrl: String,
        skipper: SkipTracker,
    ): LiveResult {
        val seen = HashSet<String>()
        val lives = mutableListOf<LiveSourceConfig>()
        var duplicates = 0
        var truncated = 0
        for (live in rawLives) {
            if (live == null) {
                skipper.invalidUrl()
                continue
            }
            val url = normalizeLiveUrl(live.url)
            if (url == null) {
                skipper.invalidUrl(live.name)
                continue
            }
            val canonical = UrlNormalizer.canonicalSourceUrl(url).getOrNull()
            if (canonical == null) {
                skipper.invalidUrl(live.name)
                continue
            }
            if (!seen.add(canonical)) {
                duplicates++
                continue
            }
            if (lives.size >= MAX_LIVE_SOURCES) {
                truncated++
                continue
            }
            val id = UrlNormalizer.sourceId(canonical)
            lives += LiveSourceConfig(
                id = id,
                key = id,
                name = live.name ?: hostOf(canonical),
                url = url,
                epg = normalizeLiveUrl(live.epg),
                enabled = true,
                origins = setOf(SourceOrigin.DIRECT),
                sortOrder = 0,
                subscriptionUrl = subscriptionUrl,
            )
        }
        return LiveResult(lives, duplicates, truncated)
    }

    // ---------------------------------------------------------------- URL 归一化

    /** 点播/接口地址：trim，要求 http(s)，去尾部空 `?/#` 与尾部 `/`。 */
    private fun normalizeVodUrl(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty() || !HTTP_PREFIX.containsMatchIn(trimmed)) return null
        return UrlNormalizer.canonicalSourceUrl(trimmed.replace(EMPTY_TAIL, "")).getOrNull()
    }

    /** 直播地址：trim，要求 http(s)，去尾部空 `?/#`，保留尾部 `/`。 */
    private fun normalizeLiveUrl(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty() || !HTTP_PREFIX.containsMatchIn(trimmed)) return null
        val cleaned = trimmed.replace(EMPTY_TAIL, "")
        val uri = runCatching { URI(cleaned) }.getOrNull() ?: return null
        if (uri.host.isNullOrBlank()) return null
        return cleaned
    }

    // ---------------------------------------------------------------- 宽容 JSON

    private fun parseLenientJson(text: String): Any {
        val trimmed = text.trim().removePrefix("\uFEFF")
        if (trimmed.isEmpty()) throw IllegalArgumentException("订阅内容为空")
        val sanitized = escapeControlCharsInStrings(trimmed)
        var lastError: JSONException? = null
        for (candidate in listOf(sanitized, stripJsonNoise(sanitized))) {
            val value = try {
                JSONTokener(candidate).nextValue()
            } catch (error: JSONException) {
                lastError = error
                continue
            }
            return when (value) {
                is JSONObject, is JSONArray -> value
                else -> throw IllegalArgumentException("订阅内容格式不正确（缺少 sources / liveSources 数组）")
            }
        }
        throw IllegalArgumentException("配置不是有效的 JSON：${lastError?.message ?: "格式错误"}")
    }

    /** 字符串字面量内的裸控制字符转义为合法转义序列，与 LibreTV `parseSubscriptionJson` 一致。 */
    private fun escapeControlCharsInStrings(raw: String): String {
        val out = StringBuilder(raw.length)
        var inString = false
        var escaped = false
        for (ch in raw) {
            if (!inString) {
                if (ch == '"') inString = true
                out.append(ch)
                continue
            }
            if (escaped) {
                escaped = false
                out.append(ch)
                continue
            }
            when {
                ch == '\\' -> {
                    escaped = true
                    out.append(ch)
                }
                ch == '"' -> {
                    inString = false
                    out.append(ch)
                }
                ch < ' ' -> out.append(CONTROL_ESCAPES[ch] ?: "\\u%04x".format(ch.code))
                else -> out.append(ch)
            }
        }
        return out.toString()
    }

    /** 字符串感知地去除 JSON 注释与尾随逗号，不破坏 URL 中的 https://。 */
    private fun stripJsonNoise(raw: String): String = stripTrailingCommas(stripComments(raw))

    private fun stripComments(raw: String): String {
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
            out.append(ch)
            index++
        }
        return out.toString()
    }

    private fun stripTrailingCommas(raw: String): String {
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

    private fun arrayObjects(array: JSONArray): List<RawSource?> = buildList {
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index)
            if (item == null) {
                add(null)
                continue
            }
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

    private fun arrayLives(array: JSONArray): List<RawLive?> = buildList {
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index)
            if (item == null) {
                add(null)
                continue
            }
            add(
                RawLive(
                    url = item.optStringOrNull("url"),
                    name = item.optStringOrNull("name"),
                    epg = item.optStringOrNull("epg"),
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
                fallbackName = null,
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

    /** `type` / `searchable` 数值化：数字或数值字符串，非有限值视为缺失。 */
    private fun numberValue(value: Any?): Number? = when (value) {
        is Number -> value.takeUnless { it is Double && !it.isFinite() || it is Float && !it.isFinite() }
        is String -> value.trim().toDoubleOrNull()?.takeIf { it.isFinite() }
        else -> null
    }

    private fun hostOf(url: String): String =
        runCatching { URI(url).host }.getOrNull().orEmpty().ifEmpty { url }
}
