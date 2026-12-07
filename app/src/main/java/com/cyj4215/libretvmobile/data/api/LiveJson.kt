package com.cyj4215.libretvmobile.data.api

import org.json.JSONArray
import org.json.JSONObject

object LiveJson {
    fun parsePlaylist(body: String): LivePlaylist {
        val root = JSONObject(body)
        val channelArray = root.optJSONArray("channels") ?: JSONArray()
        val channels = buildList {
            for (index in 0 until channelArray.length()) {
                val item = channelArray.optJSONObject(index) ?: continue
                parseChannel(item)?.let(::add)
            }
        }
        val declaredGroups = root.optJSONArray("groups").toStringList()
        val groups = declaredGroups.ifEmpty {
            channels.mapNotNull { it.group.takeIf(String::isNotBlank) }.distinct().sorted()
        }
        return LivePlaylist(
            name = root.optString("name").trim(),
            channels = channels,
            groups = groups,
        )
    }

    fun parseEpg(body: String): LiveEpg {
        val root = JSONObject(body)
        val channelId = root.optString("channelId").trim()
        val programs = parsePrograms(root.optJSONArray("programs") ?: JSONArray(), channelId)
        return LiveEpg(
            channelId = channelId,
            current = root.optJSONObject("current")?.let { parseProgram(it, channelId) },
            next = root.optJSONObject("next")?.let { parseProgram(it, channelId) },
            programs = programs,
        )
    }

    internal fun parseLiveSource(
        item: JSONObject,
        origin: SourceOrigin,
        index: Int,
    ): LiveSourceConfig? {
        val url = item.optString("url").trim()
        if (url.isEmpty()) return null
        val fallbackName = runCatching { java.net.URI(url).host.orEmpty() }.getOrDefault(url)
        return LiveSourceConfig(
            id = UrlNormalizer.sourceId(url),
            key = item.optString("key").trim(),
            name = item.optString("name").trim().ifEmpty { fallbackName },
            url = url,
            epg = item.optString("epg").trim().takeIf(String::isNotEmpty),
            enabled = item.optBoolean("enabled", true),
            origins = setOf(origin),
            sortOrder = item.optInt("sortOrder", index),
        )
    }

    private fun parseChannel(item: JSONObject): LiveChannel? {
        val url = item.optString("url").trim()
        val name = item.optString("name").trim()
        if (url.isEmpty() || name.isEmpty()) return null
        return LiveChannel(
            id = item.optString("id").trim().ifEmpty { UrlNormalizer.sourceId(url) },
            name = name,
            url = url,
            logo = item.optString("logo").trim(),
            group = item.optString("group").trim(),
            tvgId = item.optString("tvgId").trim(),
            rawName = item.optString("rawName").trim(),
            sourceUrl = item.optString("sourceUrl").trim(),
            epg = item.optString("epg").trim().takeIf(String::isNotEmpty),
        )
    }

    private fun parsePrograms(array: JSONArray, fallbackChannelId: String): List<EpgProgram> = buildList {
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            parseProgram(item, fallbackChannelId)?.let(::add)
        }
    }

    private fun parseProgram(item: JSONObject, fallbackChannelId: String): EpgProgram? {
        val title = item.optString("title").trim()
        if (title.isEmpty()) return null
        return EpgProgram(
            channelId = item.optString("channelId").trim().ifEmpty { fallbackChannelId },
            startMs = item.optLong("start", 0),
            stopMs = item.optLong("stop", 0),
            title = title,
            description = item.optString("desc").trim().ifEmpty { item.optString("description").trim() },
        )
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return buildList {
            for (index in 0 until length()) {
                optString(index).trim().takeIf(String::isNotEmpty)?.let(::add)
            }
        }
    }
}
