package com.cyj4215.libretvmobile.player

import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.cyj4215.libretvmobile.data.api.EpgProgram
import com.cyj4215.libretvmobile.data.api.LiveChannel
import com.cyj4215.libretvmobile.data.api.LiveEpg
import com.cyj4215.libretvmobile.data.api.SearchItem
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import org.json.JSONArray
import org.json.JSONObject

sealed interface PlaybackRequest {
    val title: String
    val initialIndex: Int

    data class Vod(
        override val title: String,
        val cover: String,
        val source: SourceConfig,
        val vodId: String,
        val episodes: List<String>,
        override val initialIndex: Int,
        val alternatives: List<SearchItem> = emptyList(),
        val currentItem: SearchItem? = null,
    ) : PlaybackRequest

    data class Live(
        override val title: String,
        val channels: List<LiveChannel>,
        override val initialIndex: Int,
        val epg: LiveEpg? = null,
    ) : PlaybackRequest
}

object PlaybackContract {
    private const val EXTRA_MODE = "playback.mode"
    private const val EXTRA_TITLE = "playback.title"
    private const val EXTRA_COVER = "playback.cover"
    private const val EXTRA_SOURCE = "playback.source"
    private const val EXTRA_VOD_ID = "playback.vod_id"
    private const val EXTRA_EPISODES = "playback.episodes"
    private const val EXTRA_INDEX = "playback.index"
    private const val EXTRA_ALTERNATIVES = "playback.alternatives"
    private const val EXTRA_CURRENT_ITEM = "playback.current_item"
    private const val EXTRA_LIVE_CHANNELS = "playback.live_channels"
    private const val EXTRA_LIVE_EPG = "playback.live_epg"

    fun encode(request: PlaybackRequest): Map<String, String> = when (request) {
        is PlaybackRequest.Vod -> encodeVod(request)
        is PlaybackRequest.Live -> encodeLive(request)
    }

    internal fun decodeFields(fields: Map<String, String>): PlaybackRequest {
        return when (fields[EXTRA_MODE].orEmpty().ifBlank { "vod" }) {
            "live" -> decodeLive(fields)
            else -> decodeVod(fields)
        }
    }

    fun decode(extras: Bundle): PlaybackRequest = decodeFields(
        mapOf(
            EXTRA_MODE to extras.getString(EXTRA_MODE).orEmpty(),
            EXTRA_TITLE to extras.getString(EXTRA_TITLE).orEmpty(),
            EXTRA_COVER to extras.getString(EXTRA_COVER).orEmpty(),
            EXTRA_SOURCE to extras.getString(EXTRA_SOURCE).orEmpty(),
            EXTRA_VOD_ID to extras.getString(EXTRA_VOD_ID).orEmpty(),
            EXTRA_EPISODES to extras.getString(EXTRA_EPISODES).orEmpty(),
            EXTRA_INDEX to extras.getString(EXTRA_INDEX).orEmpty(),
            EXTRA_ALTERNATIVES to extras.getString(EXTRA_ALTERNATIVES).orEmpty(),
            EXTRA_CURRENT_ITEM to extras.getString(EXTRA_CURRENT_ITEM).orEmpty(),
            EXTRA_LIVE_CHANNELS to extras.getString(EXTRA_LIVE_CHANNELS).orEmpty(),
            EXTRA_LIVE_EPG to extras.getString(EXTRA_LIVE_EPG).orEmpty(),
        ),
    )

    fun toIntent(context: Context, request: PlaybackRequest): Intent {
        val intent = Intent().setClassName(
            context.packageName,
            "${context.packageName}.PlayerActivity",
        )
        encode(request).forEach(intent::putExtra)
        return intent
    }

    private fun encodeVod(request: PlaybackRequest.Vod): Map<String, String> {
        require(request.episodes.isNotEmpty()) { "播放列表不能为空" }
        require(request.initialIndex in request.episodes.indices) { "播放索引无效" }
        return mapOf(
            EXTRA_MODE to "vod",
            EXTRA_TITLE to request.title,
            EXTRA_COVER to request.cover,
            EXTRA_SOURCE to sourceToJson(request.source).toString(),
            EXTRA_VOD_ID to request.vodId,
            EXTRA_EPISODES to JSONArray(request.episodes).toString(),
            EXTRA_INDEX to request.initialIndex.toString(),
            EXTRA_ALTERNATIVES to JSONArray().apply {
                request.alternatives.forEach { put(searchItemToJson(it)) }
            }.toString(),
        ).toMutableMap().apply {
            request.currentItem?.let { put(EXTRA_CURRENT_ITEM, searchItemToJson(it).toString()) }
        }
    }

    private fun encodeLive(request: PlaybackRequest.Live): Map<String, String> {
        require(request.channels.isNotEmpty()) { "直播频道列表不能为空" }
        require(request.initialIndex in request.channels.indices) { "直播频道索引无效" }
        return buildMap {
            put(EXTRA_MODE, "live")
            put(EXTRA_TITLE, request.title)
            put(
                EXTRA_LIVE_CHANNELS,
                JSONArray().apply {
                    request.channels.forEach { put(channelToJson(it)) }
                }.toString(),
            )
            put(EXTRA_INDEX, request.initialIndex.toString())
            request.epg?.let { put(EXTRA_LIVE_EPG, epgToJson(it).toString()) }
        }
    }

    private fun decodeVod(fields: Map<String, String>): PlaybackRequest.Vod {
        val episodes = JSONArray(fields[EXTRA_EPISODES] ?: "[]").let { array ->
            buildList {
                for (index in 0 until array.length()) {
                    array.optString(index).trim().takeIf(String::isNotEmpty)?.let(::add)
                }
            }
        }
        require(episodes.isNotEmpty()) { "播放列表不能为空" }
        val source = sourceFromJson(JSONObject(fields[EXTRA_SOURCE] ?: "{}"))
        val index = fields[EXTRA_INDEX]?.toIntOrNull() ?: 0
        return PlaybackRequest.Vod(
            title = fields[EXTRA_TITLE].orEmpty(),
            cover = fields[EXTRA_COVER].orEmpty(),
            source = source,
            vodId = fields[EXTRA_VOD_ID].orEmpty(),
            episodes = episodes,
            initialIndex = index.coerceIn(0, episodes.lastIndex),
            alternatives = decodeAlternatives(fields[EXTRA_ALTERNATIVES]),
            currentItem = decodeCurrentItem(fields[EXTRA_CURRENT_ITEM]),
        )
    }

    private fun decodeCurrentItem(value: String?): SearchItem? {
        if (value.isNullOrBlank()) return null
        return runCatching { searchItemFromJson(JSONObject(value)) }.getOrNull()
    }

    private fun decodeAlternatives(value: String?): List<SearchItem> {
        if (value.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(value)
            buildList {
                for (index in 0 until array.length()) {
                    array.optJSONObject(index)?.let(::searchItemFromJson)?.let(::add)
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun searchItemToJson(item: SearchItem): JSONObject = JSONObject().apply {
        put("sourceKey", item.sourceKey)
        put("sourceName", item.sourceName)
        put("sourceUrl", item.sourceUrl)
        put("vodId", item.vodId)
        put("name", item.name)
        put("pic", item.pic)
        put("typeName", item.typeName)
        put("year", item.year)
        put("area", item.area)
        put("remarks", item.remarks)
    }

    private fun searchItemFromJson(json: JSONObject): SearchItem = SearchItem(
        sourceKey = json.optString("sourceKey"),
        sourceName = json.optString("sourceName"),
        sourceUrl = json.optString("sourceUrl"),
        vodId = json.optString("vodId"),
        name = json.optString("name"),
        pic = json.optString("pic"),
        typeName = json.optString("typeName"),
        year = json.optString("year"),
        area = json.optString("area"),
        remarks = json.optString("remarks"),
    )

    private fun decodeLive(fields: Map<String, String>): PlaybackRequest.Live {
        val channels = buildList {
            val array = JSONArray(fields[EXTRA_LIVE_CHANNELS] ?: "[]")
            for (index in 0 until array.length()) {
                array.optJSONObject(index)?.let(::channelFromJson)?.let(::add)
            }
        }
        require(channels.isNotEmpty()) { "直播频道列表不能为空" }
        val index = fields[EXTRA_INDEX]?.toIntOrNull() ?: 0
        val epg = fields[EXTRA_LIVE_EPG]
            ?.takeIf(String::isNotBlank)
            ?.let { epgFromJson(JSONObject(it)) }
        return PlaybackRequest.Live(
            title = fields[EXTRA_TITLE].orEmpty(),
            channels = channels,
            initialIndex = index.coerceIn(0, channels.lastIndex),
            epg = epg,
        )
    }

    private fun sourceToJson(source: SourceConfig): JSONObject = JSONObject().apply {
        put("id", source.id)
        put("key", source.key)
        put("name", source.name)
        put("url", source.url)
        put("detail", source.detail)
        put("isAdult", source.isAdult)
        put("enabled", source.enabled)
        put("origins", JSONArray(source.origins.map(SourceOrigin::name)))
        put("sortOrder", source.sortOrder)
    }

    private fun sourceFromJson(json: JSONObject): SourceConfig {
        val url = json.optString("url")
        val origins = json.optJSONArray("origins")?.let { array ->
            buildSet {
                for (index in 0 until array.length()) {
                    runCatching { SourceOrigin.valueOf(array.optString(index)) }.getOrNull()?.let(::add)
                }
            }
        }.orEmpty().ifEmpty { setOf(SourceOrigin.MANUAL) }
        return SourceConfig(
            id = json.optString("id"),
            key = json.optString("key"),
            name = json.optString("name"),
            url = url,
            detail = json.optString("detail"),
            isAdult = json.optBoolean("isAdult", false),
            enabled = json.optBoolean("enabled", true),
            origins = origins,
            sortOrder = json.optInt("sortOrder", 0),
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

    private fun channelFromJson(json: JSONObject): LiveChannel? {
        val name = json.optString("name").trim()
        val url = json.optString("url").trim()
        if (name.isEmpty() || url.isEmpty()) return null
        return LiveChannel(
            id = json.optString("id").ifEmpty { url },
            name = name,
            url = url,
            logo = json.optString("logo"),
            group = json.optString("group"),
            tvgId = json.optString("tvgId"),
            rawName = json.optString("rawName"),
            sourceUrl = json.optString("sourceUrl"),
            epg = json.optString("epg").trim().takeIf(String::isNotEmpty),
        )
    }

    private fun epgToJson(epg: LiveEpg): JSONObject = JSONObject().apply {
        put("channelId", epg.channelId)
        epg.current?.let { put("current", programToJson(it)) }
        epg.next?.let { put("next", programToJson(it)) }
        put(
            "programs",
            JSONArray().apply { epg.programs.forEach { put(programToJson(it)) } },
        )
    }

    private fun epgFromJson(json: JSONObject): LiveEpg = LiveEpg(
        channelId = json.optString("channelId"),
        current = json.optJSONObject("current")?.let(::programFromJson),
        next = json.optJSONObject("next")?.let(::programFromJson),
        programs = json.optJSONArray("programs")?.let { array ->
            buildList {
                for (index in 0 until array.length()) {
                    array.optJSONObject(index)?.let(::programFromJson)?.let(::add)
                }
            }
        }.orEmpty(),
    )

    private fun programToJson(program: EpgProgram): JSONObject = JSONObject().apply {
        put("channelId", program.channelId)
        put("start", program.startMs)
        put("stop", program.stopMs)
        put("title", program.title)
        put("description", program.description)
    }

    private fun programFromJson(json: JSONObject): EpgProgram = EpgProgram(
        channelId = json.optString("channelId"),
        startMs = json.optLong("start"),
        stopMs = json.optLong("stop"),
        title = json.optString("title"),
        description = json.optString("description"),
    )
}
