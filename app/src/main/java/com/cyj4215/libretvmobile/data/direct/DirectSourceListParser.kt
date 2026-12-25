package com.cyj4215.libretvmobile.data.direct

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
                    listName = root.optStringOrNull("name")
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
            if (sources.size >= MAX_VOD_SOURCES) continue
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
            val value = try {
                JSONTokener(candidate).nextValue()
            } catch (error: JSONException) {
                lastError = error
                continue
            }
            return when (value) {
                is JSONObject, is JSONArray -> value
                else -> throw IllegalArgumentException("订阅内容格式不正确（缺少 sources 数组）")
            }
        }
        throw IllegalArgumentException("配置不是有效的 JSON：${lastError?.message ?: "格式错误"}")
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

    private fun arrayObjects(array: JSONArray): List<RawSource> = buildList {
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index)
            if (item == null) {
                add(RawSource(fallbackName = null, url = null, name = null, detail = null, isAdult = false))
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

    private fun hostOf(url: String): String =
        runCatching { URI(url).host }.getOrNull().orEmpty().ifEmpty { url }
}
