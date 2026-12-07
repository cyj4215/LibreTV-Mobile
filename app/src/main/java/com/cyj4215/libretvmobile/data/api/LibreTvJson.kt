package com.cyj4215.libretvmobile.data.api

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.net.URI

object LibreTvJson {
    fun parseStatus(body: String): AppStatus = parseObject(body) { root ->
        val sourceArray = root.optJSONArray("defaultSources") ?: JSONArray()
        val sources = buildList {
            for (index in 0 until sourceArray.length()) {
                sourceArray.optJSONObject(index)?.let { item ->
                    parseSource(item, SourceOrigin.SERVER_DEFAULT, index)?.let(::add)
                }
            }
        }
        AppStatus(
            passwordRequired = root.optBoolean("passwordRequired", false),
            verified = root.optBoolean("verified", false),
            version = root.optStringOrEmpty("version"),
            defaultSources = sources,
            defaultSubscriptions = parseSubscriptions(root.optJSONArray("defaultSubscriptions")),
            defaultLiveSources = parseLiveSources(
                root.optJSONArray("defaultLiveSources"),
                SourceOrigin.SERVER_DEFAULT,
            ),
            defaultRecommendSource = root.optStringOrEmpty("defaultRecommendSource").toRecommendSource(),
            defaultImageMode = root.optStringOrEmpty("defaultImageMode").toImageMode(),
        )
    }

    fun parseSearch(body: String): SearchResult = parseObject(body) { root ->
        val list = root.optJSONArray("list") ?: JSONArray()
        val items = buildList {
            for (index in 0 until list.length()) {
                val item = list.optJSONObject(index) ?: continue
                val vodId = item.optStringOrEmpty("vodId")
                if (vodId.isEmpty()) continue
                add(
                    SearchItem(
                        sourceKey = item.optStringOrEmpty("sourceKey"),
                        sourceName = item.optStringOrEmpty("sourceName"),
                        sourceUrl = item.optStringOrEmpty("sourceUrl"),
                        vodId = vodId,
                        name = item.optStringOrEmpty("name"),
                        pic = item.optStringOrEmpty("pic"),
                        typeName = item.optStringOrEmpty("typeName"),
                        year = item.optStringOrEmpty("year"),
                        area = item.optStringOrEmpty("area"),
                        remarks = item.optStringOrEmpty("remarks"),
                    ),
                )
            }
        }
        val failures = parseFailures(root.optJSONArray("failures"))
        SearchResult(
            items = items,
            failedSources = failures.size,
            failures = failures,
        )
    }

    private fun parseFailures(array: JSONArray?): List<SearchFailure> {
        if (array == null) return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val sourceKey = item.optStringOrEmpty("sourceKey")
                val sourceName = item.optStringOrEmpty("sourceName")
                    .ifEmpty { item.optStringOrEmpty("name") }
                    .ifEmpty { sourceKey }
                    .ifEmpty { "未知来源" }
                val message = item.optStringOrEmpty("error")
                    .ifEmpty { item.optStringOrEmpty("message") }
                add(SearchFailure(sourceKey = sourceKey, sourceName = sourceName, message = message))
            }
        }
    }

    fun parseDetail(body: String): VideoDetail = parseObject(body) { root ->
        val episodeArray = root.optJSONArray("episodes") ?: JSONArray()
        val episodes = buildList {
            for (index in 0 until episodeArray.length()) {
                val url = episodeArray.optString(index).trim()
                if (url.isNotEmpty()) add(url)
            }
        }
        if (episodes.isEmpty()) {
            throw LibreTvParseException("该资源没有可播放剧集")
        }
        val info = root.optJSONObject("videoInfo") ?: JSONObject()
        VideoDetail(
            episodes = episodes,
            info = VideoInfo(
                title = info.optStringOrEmpty("title").ifEmpty { info.optStringOrEmpty("name") },
                cover = info.optStringOrEmpty("cover").ifEmpty { info.optStringOrEmpty("pic") },
                description = info.optStringOrEmpty("desc").ifEmpty { info.optStringOrEmpty("description") },
                remarks = info.optStringOrEmpty("remarks"),
                year = info.optStringOrEmpty("year"),
                area = info.optStringOrEmpty("area"),
                actor = info.optStringOrEmpty("actor"),
            ),
        )
    }

    fun parseSourceList(
        body: String,
        origin: SourceOrigin = SourceOrigin.MANUAL,
    ): List<SourceConfig> = parseSourceListPayload(body, origin).sources

    fun parseSourceListPayload(
        body: String,
        origin: SourceOrigin = SourceOrigin.MANUAL,
    ): SourceListPayload {
        try {
            val root: Any = try {
                JSONObject(body)
            } catch (_: JSONException) {
                JSONArray(body)
            }
            val sourceArray = when (root) {
                is JSONObject -> root.optJSONArray("sources") ?: root.optJSONArray("sites")
                is JSONArray -> root
                else -> null
            } ?: JSONArray()
            val liveArray = (root as? JSONObject)?.optJSONArray("liveSources")
            return SourceListPayload(
                sources = parseSources(sourceArray, origin),
                liveSources = parseLiveSources(liveArray, origin),
            )
        } catch (error: Throwable) {
            if (error is LibreTvParseException) throw error
            throw LibreTvParseException(error.message ?: "解析片源列表失败", error)
        }
    }

    private fun parseSources(array: JSONArray, origin: SourceOrigin): List<SourceConfig> = buildList {
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            parseSource(item, origin, index)?.let(::add)
        }
    }

    private fun parseLiveSources(
        array: JSONArray?,
        origin: SourceOrigin,
    ): List<LiveSourceConfig> {
        if (array == null) return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                LiveJson.parseLiveSource(item, origin, index)?.let(::add)
            }
        }
    }

    fun parseSubscriptions(value: JSONArray?): List<SubscriptionConfig> {
        if (value == null) return emptyList()
        return buildList {
            for (index in 0 until value.length()) {
                when (val item = value.opt(index)) {
                    is String -> item.trim().takeIf { it.isNotEmpty() }?.let {
                        add(SubscriptionConfig(url = it))
                    }
                    is JSONObject -> {
                        val url = item.optStringOrEmpty("url")
                        if (url.isNotEmpty()) {
                            add(
                                SubscriptionConfig(
                                    url = url,
                                    name = item.optStringOrEmpty("name"),
                                ),
                            )
                        }
                    }
                }
            }
        }
    }

    private fun parseSource(
        item: JSONObject,
        origin: SourceOrigin,
        index: Int,
    ): SourceConfig? {
        val tvBoxType = item.optStringOrEmpty("type")
        if (item.has("api") && tvBoxType !in setOf("", "0", "1")) return null
        val url = item.optStringOrEmpty("api").ifEmpty { item.optStringOrEmpty("url") }
        if (url.isEmpty()) return null
        val fallbackName = runCatching { URI(url).host.orEmpty() }.getOrDefault(url)
        return SourceConfig(
            id = UrlNormalizer.sourceId(url),
            key = item.optStringOrEmpty("key"),
            name = item.optStringOrEmpty("name").ifEmpty { fallbackName },
            url = url,
            detail = item.optStringOrEmpty("detail"),
            isAdult = item.optBoolean("isAdult", false),
            enabled = item.optBoolean("enabled", true),
            origins = setOf(origin),
            sortOrder = item.optInt("sortOrder", index),
        )
    }

    private inline fun <T> parseObject(body: String, block: (JSONObject) -> T): T {
        try {
            return block(JSONObject(body))
        } catch (error: Throwable) {
            if (error is LibreTvParseException) throw error
            throw LibreTvParseException(error.message ?: "解析服务端数据失败", error)
        }
    }

    private fun JSONObject.optStringOrEmpty(name: String): String {
        if (!has(name) || isNull(name)) return ""
        return optString(name, "").trim()
    }

    private fun String.toRecommendSource(): RecommendSource? = when (this) {
        "douban" -> RecommendSource.DOUBAN
        "bangumi" -> RecommendSource.BANGUMI
        "hot-list" -> RecommendSource.HOT_LIST
        else -> null
    }

    private fun String.toImageMode(): ImageMode? = when (this) {
        "direct" -> ImageMode.DIRECT
        "proxy" -> ImageMode.PROXY
        else -> null
    }
}
