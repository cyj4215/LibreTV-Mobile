package com.cyj4215.libretvmobile.ui.navigation

import com.cyj4215.libretvmobile.data.api.AnimeSummary
import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64

object AnimeSummaryRouteCodec {
    fun encode(item: AnimeSummary): String {
        val json = JSONObject().apply {
            put("id", item.id)
            put("nameCn", item.nameCn)
            put("name", item.name)
            put("cover", item.cover)
            put("summary", item.summary)
            put("airDate", item.airDate)
            item.weekday?.let { put("weekday", it) }
            item.score?.let { put("score", it) }
            if (item.genres.isNotEmpty()) {
                put("genres", JSONArray().apply { item.genres.forEach { put(it) } })
            }
        }
        return Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString(json.toString().toByteArray(Charsets.UTF_8))
    }

    fun decode(value: String): AnimeSummary? = runCatching {
        val json = JSONObject(
            String(Base64.getUrlDecoder().decode(value), Charsets.UTF_8),
        )
        val id = json.optString("id").trim()
        if (id.isEmpty()) return@runCatching null
        val genres = json.optJSONArray("genres")?.let { array ->
            buildList {
                for (index in 0 until array.length()) {
                    val genre = array.optString(index).trim()
                    if (genre.isNotEmpty()) add(genre)
                }
            }
        }.orEmpty()
        AnimeSummary(
            id = id,
            nameCn = json.optString("nameCn"),
            name = json.optString("name"),
            cover = json.optString("cover"),
            summary = json.optString("summary"),
            airDate = json.optString("airDate"),
            weekday = json.optInt("weekday", -1).takeIf { it in 1..7 },
            score = json.optString("score").trim().takeIf { it.isNotEmpty() },
            genres = genres,
        )
    }.getOrNull()
}
