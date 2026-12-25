package com.cyj4215.libretvmobile.data.transfer

import com.cyj4215.libretvmobile.data.local.DirectSubscriptionCodec
import com.cyj4215.libretvmobile.data.local.HistoryCodec
import com.cyj4215.libretvmobile.data.local.LiveSourceCodec
import com.cyj4215.libretvmobile.data.local.PlaybackSettings
import com.cyj4215.libretvmobile.data.local.RecommendPreferenceCodec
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
            require(
                root.has("sources") &&
                    root.has("liveSources") &&
                    root.has("history") &&
                    root.has("watchlist") &&
                    root.has("settings") &&
                    root.has("themeMode"),
            ) { "导入数据缺少必要字段" }
            LocalDataSnapshot(
                version = CURRENT_VERSION,
                sources = SourceCodec.decode(arrayText(root, "sources")).distinctBy { it.id },
                liveSources = LiveSourceCodec.decodeSources(arrayText(root, "liveSources"))
                    .distinctBy { it.id },
                history = HistoryCodec.decode(arrayText(root, "history"))
                    .distinctBy { "${it.source.id}|${it.vodId}" },
                watchlist = WatchlistCodec.decode(arrayText(root, "watchlist"))
                    .distinctBy { it.id },
                settings = decodeSettings(root.optJSONObject("settings")),
                themeMode = runCatching {
                    ThemeMode.valueOf(root.optString("themeMode"))
                }.getOrDefault(ThemeMode.PAPER),
                showLiveTab = root.optBoolean("showLiveTab", false),
                progress = decodeProgress(root.optJSONObject("progress")),
                recommendPreference = decodeRecommendPreference(root.opt("recommendPreference")),
                directSubscriptions = DirectSubscriptionCodec.decode(
                    arrayText(root, "directSubscriptions"),
                ),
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
        put("showLiveTab", snapshot.showLiveTab)
        snapshot.recommendPreference?.let { preference ->
            put("recommendPreference", JSONObject(RecommendPreferenceCodec.encode(preference)))
        }
        put(
            "progress",
            JSONObject().apply {
                snapshot.progress.forEach { (key, value) -> put(key, value) }
            },
        )
        put(
            "directSubscriptions",
            JSONArray(DirectSubscriptionCodec.encode(snapshot.directSubscriptions)),
        )
    }.toString()

    private fun decodeSettings(raw: JSONObject?): PlaybackSettings {
        if (raw == null) return PlaybackSettings()
        return PlaybackSettings(
            autoplayNext = raw.optBoolean("autoplayNext", true),
            resumeEnabled = raw.optBoolean("resumeEnabled", true),
            resumeThresholdMs = raw.optLong("resumeThresholdMs", 5_000).coerceAtLeast(0),
        )
    }

    private fun decodeRecommendPreference(raw: Any?): com.cyj4215.libretvmobile.data.api.RecommendPreference? =
        when (raw) {
            is JSONObject -> RecommendPreferenceCodec.decode(raw.toString())
            is String -> RecommendPreferenceCodec.decode(raw)
            else -> null
        }

    private fun arrayText(root: JSONObject, name: String): String =
        root.optJSONArray(name)?.toString().orEmpty()

    private fun decodeProgress(raw: JSONObject?): Map<String, Long> {
        if (raw == null) return emptyMap()
        return buildMap {
            raw.keys().forEach { key ->
                if (key.startsWith("progress:")) {
                    val value = raw.optLong(key, 0)
                    if (value > 0) put(key, value)
                }
            }
        }
    }
}
