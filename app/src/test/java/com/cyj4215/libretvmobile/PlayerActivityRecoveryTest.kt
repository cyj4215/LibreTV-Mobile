package com.cyj4215.libretvmobile

import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.player.PlaybackRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerActivityRecoveryTest {
    @Test
    fun sessionExpiredFailure_detectsOnlyHttp401() {
        assertTrue(isSessionExpiredFailure(ApiResult.HttpFailure(401, "登录已过期")))
        assertFalse(isSessionExpiredFailure(ApiResult.HttpFailure(403, "禁止访问")))
        assertFalse(isSessionExpiredFailure(ApiResult.NetworkFailure("网络失败")))
    }

    @Test
    fun vodRecoveryRequest_preservesCurrentPlaybackIndex() {
        val request = PlaybackRequest.Vod(
            title = "测试剧集",
            cover = "",
            source = source(),
            vodId = "vod-1",
            episodes = listOf("https://cdn.example.com/1.m3u8", "https://cdn.example.com/2.m3u8"),
            initialIndex = 0,
        )

        val recovery = request.withCurrentPlaybackIndex(1) as PlaybackRequest.Vod

        assertEquals(1, recovery.initialIndex)
        assertEquals(request.episodes, recovery.episodes)
        assertEquals(request.vodId, recovery.vodId)
    }

    @Test
    fun liveRecoveryRequest_preservesCurrentPlaybackIndex() {
        val request = PlaybackRequest.Live(
            title = "直播",
            channels = listOf(
                com.cyj4215.libretvmobile.data.api.LiveChannel(
                    id = "channel-1",
                    name = "频道 1",
                    url = "https://cdn.example.com/live1.m3u8",
                ),
                com.cyj4215.libretvmobile.data.api.LiveChannel(
                    id = "channel-2",
                    name = "频道 2",
                    url = "https://cdn.example.com/live2.m3u8",
                ),
            ),
            initialIndex = 0,
        )

        val recovery = request.withCurrentPlaybackIndex(1) as PlaybackRequest.Live

        assertEquals(1, recovery.initialIndex)
        assertEquals(request.channels, recovery.channels)
    }

    @Test
    fun vodRecoveryRequest_clampsOutOfRangeIndex() {
        val request = PlaybackRequest.Vod(
            title = "测试剧集",
            cover = "",
            source = source(),
            vodId = "vod-1",
            episodes = listOf("https://cdn.example.com/1.m3u8", "https://cdn.example.com/2.m3u8"),
            initialIndex = 0,
        )

        assertEquals(1, (request.withCurrentPlaybackIndex(9) as PlaybackRequest.Vod).initialIndex)
        assertEquals(0, (request.withCurrentPlaybackIndex(-3) as PlaybackRequest.Vod).initialIndex)
    }

    @Test
    fun liveRecoveryRequest_clampsOutOfRangeIndex() {
        val request = PlaybackRequest.Live(
            title = "直播",
            channels = listOf(
                com.cyj4215.libretvmobile.data.api.LiveChannel(
                    id = "channel-1",
                    name = "频道 1",
                    url = "https://cdn.example.com/live1.m3u8",
                ),
                com.cyj4215.libretvmobile.data.api.LiveChannel(
                    id = "channel-2",
                    name = "频道 2",
                    url = "https://cdn.example.com/live2.m3u8",
                ),
            ),
            initialIndex = 0,
        )

        assertEquals(1, (request.withCurrentPlaybackIndex(9) as PlaybackRequest.Live).initialIndex)
        assertEquals(0, (request.withCurrentPlaybackIndex(-3) as PlaybackRequest.Live).initialIndex)
    }

    @Test
    fun vodRecoveryRequest_emptyEpisodesUsesZeroIndex() {
        val request = PlaybackRequest.Vod(
            title = "测试剧集",
            cover = "",
            source = source(),
            vodId = "vod-1",
            episodes = emptyList(),
            initialIndex = 0,
        )

        assertEquals(0, (request.withCurrentPlaybackIndex(3) as PlaybackRequest.Vod).initialIndex)
    }

    @Test
    fun liveRecoveryRequest_emptyChannelsUsesZeroIndex() {
        val request = PlaybackRequest.Live(
            title = "直播",
            channels = emptyList(),
            initialIndex = 0,
        )

        assertEquals(0, (request.withCurrentPlaybackIndex(3) as PlaybackRequest.Live).initialIndex)
    }

    private fun source(): SourceConfig = SourceConfig(
        id = "source-a",
        key = "a",
        name = "源 A",
        url = "https://a.example.com/api.php/provide/vod",
        origins = setOf(SourceOrigin.SERVER_DEFAULT),
    )
}
