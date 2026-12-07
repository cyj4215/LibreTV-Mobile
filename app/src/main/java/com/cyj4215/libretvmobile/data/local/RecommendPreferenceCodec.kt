package com.cyj4215.libretvmobile.data.local

import com.cyj4215.libretvmobile.data.api.ImageMode
import com.cyj4215.libretvmobile.data.api.RecommendPreference
import com.cyj4215.libretvmobile.data.api.RecommendSource
import org.json.JSONObject

data class ServerDiscoveryDefaults(
    val recommendSource: RecommendSource? = null,
    val imageMode: ImageMode? = null,
)

object RecommendPreferenceCodec {
    fun encode(value: RecommendPreference): String = JSONObject().apply {
        put("source", value.source.name)
        put("doubanType", value.doubanType)
        put("doubanTag", value.doubanTag)
        value.bangumiWeekday?.let { put("bangumiWeekday", it) }
        put("hotListId", value.hotListId)
    }.toString()

    fun decode(raw: String): RecommendPreference? {
        if (raw.isBlank()) return null
        return runCatching {
            val item = JSONObject(raw)
            val source = runCatching {
                RecommendSource.valueOf(item.optString("source"))
            }.getOrNull() ?: return@runCatching null
            RecommendPreference(
                source = source,
                doubanType = item.optString("doubanType", "movie"),
                doubanTag = item.optString("doubanTag", "热门"),
                bangumiWeekday = item.optInt("bangumiWeekday", -1).takeIf { it in 1..7 },
                hotListId = item.optString("hotListId", "douban_movie_weekly"),
            )
        }.getOrNull()
    }

    fun encodeServerDefaults(value: ServerDiscoveryDefaults): String = JSONObject().apply {
        value.recommendSource?.let { put("recommendSource", it.name) }
        value.imageMode?.let { put("imageMode", it.name) }
    }.toString()

    fun decodeServerDefaults(raw: String): ServerDiscoveryDefaults? {
        if (raw.isBlank()) return null
        return runCatching {
            val item = JSONObject(raw)
            ServerDiscoveryDefaults(
                recommendSource = runCatching {
                    RecommendSource.valueOf(item.optString("recommendSource"))
                }.getOrNull(),
                imageMode = runCatching {
                    ImageMode.valueOf(item.optString("imageMode"))
                }.getOrNull(),
            )
        }.getOrNull()
    }
}
