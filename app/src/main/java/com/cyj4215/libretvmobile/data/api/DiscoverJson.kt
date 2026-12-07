package com.cyj4215.libretvmobile.data.api

import org.json.JSONArray
import org.json.JSONObject

object DiscoverJson {
    fun parseItems(body: String): List<RecommendItem> {
        val root = JSONObject(body)
        return parseItems(root.optJSONArray("items") ?: JSONArray())
    }

    fun parseBangumi(body: String): List<BangumiCalendarDay> {
        val root = JSONObject(body)
        val days = root.optJSONArray("days") ?: JSONArray()
        return buildList {
            for (index in 0 until days.length()) {
                val day = days.optJSONObject(index) ?: continue
                val weekday = day.optInt("weekday", -1)
                if (weekday !in 1..7) continue
                add(
                    BangumiCalendarDay(
                        weekday = weekday,
                        items = parseItems(day.optJSONArray("items") ?: JSONArray()),
                    ),
                )
            }
        }
    }

    private fun parseItems(items: JSONArray): List<RecommendItem> = buildList {
        for (index in 0 until items.length()) {
            val item = items.optJSONObject(index) ?: continue
            val title = item.optString("title").trim()
            if (title.isEmpty()) continue
            add(
                RecommendItem(
                    id = item.optString("id").trim(),
                    title = title,
                    cover = item.optString("cover").trim(),
                    rating = item.optString("rating").trim().takeIf { it.isNotEmpty() && it != "0" },
                    isTv = item.optBoolean("isTv", false),
                ),
            )
        }
    }
}
