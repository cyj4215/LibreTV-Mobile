package com.cyj4215.libretvmobile.player

import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import org.json.JSONArray
import org.json.JSONObject

data class PlaybackRequest(
    val title: String,
    val cover: String,
    val source: SourceConfig,
    val vodId: String,
    val episodes: List<String>,
    val initialIndex: Int,
)

object PlaybackContract {
    private const val EXTRA_TITLE = "playback.title"
    private const val EXTRA_COVER = "playback.cover"
    private const val EXTRA_SOURCE = "playback.source"
    private const val EXTRA_VOD_ID = "playback.vod_id"
    private const val EXTRA_EPISODES = "playback.episodes"
    private const val EXTRA_INDEX = "playback.index"

    fun encode(request: PlaybackRequest): Map<String, String> {
        require(request.episodes.isNotEmpty()) { "播放列表不能为空" }
        require(request.initialIndex in request.episodes.indices) { "播放索引无效" }
        return mapOf(
            EXTRA_TITLE to request.title,
            EXTRA_COVER to request.cover,
            EXTRA_SOURCE to sourceToJson(request.source).toString(),
            EXTRA_VOD_ID to request.vodId,
            EXTRA_EPISODES to JSONArray(request.episodes).toString(),
            EXTRA_INDEX to request.initialIndex.toString(),
        )
    }

    internal fun decodeFields(fields: Map<String, String>): PlaybackRequest {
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
        return PlaybackRequest(
            title = fields[EXTRA_TITLE].orEmpty(),
            cover = fields[EXTRA_COVER].orEmpty(),
            source = source,
            vodId = fields[EXTRA_VOD_ID].orEmpty(),
            episodes = episodes,
            initialIndex = index.coerceIn(0, episodes.lastIndex),
        )
    }

    fun decode(extras: Bundle): PlaybackRequest = decodeFields(
        mapOf(
            EXTRA_TITLE to extras.getString(EXTRA_TITLE).orEmpty(),
            EXTRA_COVER to extras.getString(EXTRA_COVER).orEmpty(),
            EXTRA_SOURCE to extras.getString(EXTRA_SOURCE).orEmpty(),
            EXTRA_VOD_ID to extras.getString(EXTRA_VOD_ID).orEmpty(),
            EXTRA_EPISODES to extras.getString(EXTRA_EPISODES).orEmpty(),
            EXTRA_INDEX to extras.getString(EXTRA_INDEX).orEmpty(),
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
}
