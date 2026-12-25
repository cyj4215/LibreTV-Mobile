package com.cyj4215.libretvmobile.data.local

import com.cyj4215.libretvmobile.data.direct.DirectSubscription
import org.json.JSONArray
import org.json.JSONObject

internal object DirectSubscriptionCodec {
    fun encode(items: List<DirectSubscription>): String {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("url", item.url)
                    put("name", item.name)
                    put("lastSyncedAt", item.lastSyncedAt)
                },
            )
        }
        return array.toString()
    }

    fun decode(raw: String): List<DirectSubscription> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val url = item.optString("url").trim()
                    if (url.isEmpty()) continue
                    add(
                        DirectSubscription(
                            url = url,
                            name = item.optString("name").trim(),
                            lastSyncedAt = item.optLong("lastSyncedAt", 0L),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
