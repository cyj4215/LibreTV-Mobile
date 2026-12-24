package com.cyj4215.libretvmobile.data.api

import org.json.JSONArray
import org.json.JSONObject

object DiscoverJson {
    fun parseItems(body: String): List<RecommendItem> {
        val root = JSONObject(body)
        return parseItems(root.optJSONArray("items") ?: JSONArray())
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
