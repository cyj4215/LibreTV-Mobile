package com.cyj4215.libretvmobile.ui.navigation

import com.cyj4215.libretvmobile.data.api.SearchItem
import org.json.JSONObject
import java.util.Base64

object SearchItemRouteCodec {
    fun encode(item: SearchItem): String {
        val json = JSONObject().apply {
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
        return Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString(json.toString().toByteArray(Charsets.UTF_8))
    }

    fun decode(value: String): SearchItem? = runCatching {
        val json = JSONObject(
            String(Base64.getUrlDecoder().decode(value), Charsets.UTF_8),
        )
        SearchItem(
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
    }.getOrNull()
}
