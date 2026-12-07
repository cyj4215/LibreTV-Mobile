package com.cyj4215.libretvmobile.data.transfer

import com.cyj4215.libretvmobile.data.local.HistoryCodec
import com.cyj4215.libretvmobile.data.local.LiveSourceCodec
import com.cyj4215.libretvmobile.data.local.PlaybackSettings
import com.cyj4215.libretvmobile.data.local.SourceCodec
import com.cyj4215.libretvmobile.data.local.ThemeMode
import com.cyj4215.libretvmobile.data.local.WatchlistCodec
import org.json.JSONArray
import org.json.JSONObject

object LocalDataTransferCodec {
    const val CURRENT_VERSION = 1

    fun encode(snapshot: LocalDataSnapshot): String = encodeRaw(sanitizedForExport(snapshot))

    fun decode(raw: String): Result<LocalDataSnapshot> {
        if (raw.isBlank()) {
            return Result.failure(IllegalArgumentException("导入文件为空"))
        }
        return runCatching {
            val root = JSONObject(raw)
            val version = root.optInt("version", -1)
            require(version == CURRENT_VERSION) { "不支持的导入数据版本：$version" }
            LocalDataSnapshot(
                version = CURRENT_VERSION,
                sources = SourceCodec.decode(arrayText(root, "sources")),
                liveSources = LiveSourceCodec.decodeSources(arrayText(root, "liveSources")),
                history = HistoryCodec.decode(arrayText(root, "history")),
                watchlist = WatchlistCodec.decode(arrayText(root, "watchlist")),
                settings = decodeSettings(root.optJSONObject("settings")),
                themeMode = runCatching {
                    ThemeMode.valueOf(root.optString("themeMode"))
                }.getOrDefault(ThemeMode.PAPER),
            )
        }
    }

    fun sanitizedForExport(snapshot: LocalDataSnapshot): LocalDataSnapshot = snapshot.copy(
        version = CURRENT_VERSION,
    )

    private fun encodeRaw(snapshot: LocalDataSnapshot): String = JSONObject().apply {
        put("version", CURRENT_VERSION)
        put("sources", JSONArray(SourceCodec.encode(snapshot.sources)))
        put("liveSources", JSONArray(LiveSourceCodec.encodeSources(snapshot.liveSources)))
        put("history", JSONArray(HistoryCodec.encode(snapshot.history)))
        put("watchlist", JSONArray(WatchlistCodec.encode(snapshot.watchlist)))
        put(
            "settings",
            JSONObject().apply {
                put("autoplayNext", snapshot.settings.autoplayNext)
                put("resumeEnabled", snapshot.settings.resumeEnabled)
                put("resumeThresholdMs", snapshot.settings.resumeThresholdMs)
            },
        )
        put("themeMode", snapshot.themeMode.name)
    }.toString()

    private fun decodeSettings(raw: JSONObject?): PlaybackSettings {
        if (raw == null) return PlaybackSettings()
        return PlaybackSettings(
            autoplayNext = raw.optBoolean("autoplayNext", true),
            resumeEnabled = raw.optBoolean("resumeEnabled", true),
            resumeThresholdMs = raw.optLong("resumeThresholdMs", 5_000).coerceAtLeast(0),
        )
    }

    private fun arrayText(root: JSONObject, name: String): String =
        root.optJSONArray(name)?.toString().orEmpty()
}
