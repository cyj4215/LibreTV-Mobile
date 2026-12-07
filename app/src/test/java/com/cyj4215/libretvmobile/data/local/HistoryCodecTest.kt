package com.cyj4215.libretvmobile.data.local

import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class HistoryCodecTest {
    @Test
    fun historyCodec_roundTripsEpisodesAndProgress() {
        val entry = HistoryEntry(
            title = "测试剧集",
            cover = "https://img.example.com/cover.jpg",
            source = source(),
            vodId = "vod-123",
            episodes = listOf(
                "https://cdn.example.com/01.m3u8",
                "https://cdn.example.com/02.m3u8",
            ),
            episodeIndex = 1,
            positionMs = 65_000,
            durationMs = 2_700_000,
            updatedAt = 1_765_000_000_000,
        )

        val encoded = HistoryCodec.encode(listOf(entry))
        val decoded = HistoryCodec.decode(encoded)

        assertEquals(listOf(entry), decoded)
        assertEquals(2, decoded.single().episodes.size)
        assertEquals(65_000, decoded.single().positionMs)
    }

    @Test
    fun historyCodec_dropsMalformedEntriesAndKeepsOthers() {
        val valid = HistoryEntry(
            title = "合法条目",
            cover = "",
            source = source(),
            vodId = "vod-1",
            episodes = listOf("https://cdn.example.com/1.m3u8"),
            episodeIndex = 0,
            positionMs = 10_000,
            durationMs = 100_000,
            updatedAt = 10,
        )
        val encodedValid = HistoryCodec.encode(listOf(valid))
        val first = JSONArray(encodedValid).getJSONObject(0)
        val second = JSONObject(first.toString()).put("vodId", "vod-2")
        val mixed = JSONArray().put(first).put("not-an-object").put(second)

        val decoded = HistoryCodec.decode(mixed.toString())

        assertEquals(2, decoded.size)
        assertEquals(setOf("vod-1", "vod-2"), decoded.map { it.vodId }.toSet())
    }

    private fun source(): SourceConfig = SourceConfig(
        id = "source-id",
        key = "custom_1",
        name = "测试源",
        url = "https://source.example.com/api.php/provide/vod",
        detail = "https://source.example.com",
        enabled = false,
        origins = setOf(SourceOrigin.SERVER_DEFAULT, SourceOrigin.MANUAL),
        sortOrder = 7,
    )
}
