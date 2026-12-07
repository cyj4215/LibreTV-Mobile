package com.cyj4215.libretvmobile.data.local

import com.cyj4215.libretvmobile.data.api.SourceConfig
import org.junit.Assert.assertEquals
import org.junit.Test

class HistoryProgressTest {
    @Test
    fun progressFraction_handlesUnknownDuration() {
        val entry = entry(positionMs = 10_000, durationMs = 0)

        assertEquals(0f, entry.progressFraction())
    }

    @Test
    fun progressFraction_clampsToZeroAndOne() {
        assertEquals(0f, entry(positionMs = -5_000, durationMs = 100_000).progressFraction())
        assertEquals(1f, entry(positionMs = 200_000, durationMs = 100_000).progressFraction())
        assertEquals(0.25f, entry(positionMs = 25_000, durationMs = 100_000).progressFraction())
    }

    @Test
    fun remainingLabel_formatsMinutes() {
        val entry = entry(positionMs = 240_000, durationMs = 600_000)

        assertEquals("剩余 6 分钟", entry.remainingLabel())
    }

    @Test
    fun remainingLabel_handlesUnknownDuration() {
        val entry = entry(positionMs = 30_000, durationMs = 0)

        assertEquals("剩余时间未知", entry.remainingLabel())
    }

    @Test
    fun remainingLabel_whenFinished() {
        val entry = entry(positionMs = 100_000, durationMs = 100_000)

        assertEquals("已看完", entry.remainingLabel())
    }

    private fun entry(positionMs: Long, durationMs: Long): HistoryEntry = HistoryEntry(
        title = "测试剧集",
        cover = "",
        source = SourceConfig(
            id = "source",
            name = "测试源",
            url = "https://source.example.com/api.php/provide/vod",
        ),
        vodId = "vod-1",
        episodes = listOf("https://cdn.example.com/1.m3u8"),
        episodeIndex = 0,
        positionMs = positionMs,
        durationMs = durationMs,
        updatedAt = 1,
    )
}
