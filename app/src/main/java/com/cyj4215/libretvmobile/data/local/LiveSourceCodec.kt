package com.cyj4215.libretvmobile.data.local

import com.cyj4215.libretvmobile.data.api.LiveChannel
import com.cyj4215.libretvmobile.data.api.LiveSourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.data.api.UrlNormalizer
import org.json.JSONArray
import org.json.JSONObject

object LiveSourceCodec {
    fun encodeSources(sources: List<LiveSourceConfig>): String {
        val array = JSONArray()
        sources.forEach { source -> array.put(sourceToJson(source)) }
        return array.toString()
    }

    fun decodeSources(raw: String): List<LiveSourceConfig> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    sourceFromJson(item)?.let(::add)
                }
            }
        }.getOrDefault(emptyList())
    }

    fun encodeFavorites(values: Set<String>): String =
        JSONArray(values.sorted()).toString()

    fun decodeFavorites(raw: String): Set<String> {
        if (raw.isBlank()) return emptySet()
        return runCatching {
            val array = JSONArray(raw)
            buildSet {
                for (index in 0 until array.length()) {
                    array.optString(index).trim().takeIf(String::isNotEmpty)?.let(::add)
                }
            }
        }.getOrDefault(emptySet())
    }

    fun encodeChannel(channel: LiveChannel?): String =
        channel?.let(::channelToJson)?.toString().orEmpty()

    fun decodeChannel(raw: String): LiveChannel? {
        if (raw.isBlank()) return null
        return runCatching { channelFromJson(JSONObject(raw)) }.getOrNull()
    }

    private fun sourceToJson(source: LiveSourceConfig): JSONObject = JSONObject().apply {
        put("id", source.id)
        put("key", source.key)
        put("name", source.name)
        put("url", source.url)
        source.epg?.let { put("epg", it) }
        put("enabled", source.enabled)
        put("origins", JSONArray().apply { source.origins.forEach { put(it.name) } })
        put("sortOrder", source.sortOrder)
        if (source.subscriptionUrl.isNotEmpty()) put("subscriptionUrl", source.subscriptionUrl)
    }

    private fun sourceFromJson(item: JSONObject): LiveSourceConfig? {
        val url = item.optString("url").trim()
        if (url.isEmpty()) return null
        val origins = item.optJSONArray("origins")?.let { array ->
            buildSet {
                for (index in 0 until array.length()) {
                    runCatching { SourceOrigin.valueOf(array.optString(index)) }.getOrNull()?.let(::add)
                }
            }
        }.orEmpty().ifEmpty { setOf(SourceOrigin.MANUAL) }
        return LiveSourceConfig(
            id = item.optString("id").ifEmpty { UrlNormalizer.sourceId(url) },
            key = item.optString("key"),
            name = item.optString("name").ifEmpty { url },
            url = url,
            epg = item.optString("epg").trim().takeIf(String::isNotEmpty),
            enabled = item.optBoolean("enabled", true),
            origins = origins,
            sortOrder = item.optInt("sortOrder", 0),
            subscriptionUrl = item.optString("subscriptionUrl").trim(),
        )
    }

    private fun channelToJson(channel: LiveChannel): JSONObject = JSONObject().apply {
        put("id", channel.id)
        put("name", channel.name)
        put("url", channel.url)
        put("logo", channel.logo)
        put("group", channel.group)
        put("tvgId", channel.tvgId)
        put("rawName", channel.rawName)
        put("sourceUrl", channel.sourceUrl)
        channel.epg?.let { put("epg", it) }
    }

    private fun channelFromJson(item: JSONObject): LiveChannel? {
        val name = item.optString("name").trim()
        val url = item.optString("url").trim()
        if (name.isEmpty() || url.isEmpty()) return null
        return LiveChannel(
            id = item.optString("id").ifEmpty { UrlNormalizer.sourceId(url) },
            name = name,
            url = url,
            logo = item.optString("logo"),
            group = item.optString("group"),
            tvgId = item.optString("tvgId"),
            rawName = item.optString("rawName"),
            sourceUrl = item.optString("sourceUrl"),
            epg = item.optString("epg").trim().takeIf(String::isNotEmpty),
        )
    }
}
