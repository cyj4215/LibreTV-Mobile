package com.cyj4215.libretvmobile.player

import com.cyj4215.libretvmobile.data.api.EpgProgram
import com.cyj4215.libretvmobile.data.api.LiveChannel
import com.cyj4215.libretvmobile.data.api.LiveEpg
import com.cyj4215.libretvmobile.data.api.SearchItem
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackContractTest {
    @Test
    fun playbackContract_roundTripsVodMode() {
        val request = request(title = "测试影片")

        val decoded = PlaybackContract.decodeFields(PlaybackContract.encode(request))

        assertEquals(request, decoded)
    }

    @Test
    fun playbackContract_preservesNonAsciiTitle() {
        val request = request(title = "流浪地球：测试版")

        val decoded = PlaybackContract.decodeFields(PlaybackContract.encode(request))

        assertEquals("流浪地球：测试版", decoded.title)
    }

    @Test
    fun playbackContract_roundTripsLiveChannelsAndEpg() {
        val channel = LiveChannel(
            id = "cctv1",
            name = "CCTV-1",
            url = "https://live.example/cctv1.m3u8",
            group = "央视",
            tvgId = "cctv1",
            epg = "https://live.example/epg.xml",
        )
        val program = EpgProgram(
            channelId = "cctv1",
            startMs = 1,
            stopMs = 2,
            title = "新闻联播",
        )
        val request = PlaybackRequest.Live(
            title = "CCTV-1",
            channels = listOf(channel),
            initialIndex = 0,
            epg = LiveEpg(
                channelId = "cctv1",
                current = program,
                programs = listOf(program),
            ),
        )

        val decoded = PlaybackContract.decodeFields(PlaybackContract.encode(request))

        assertEquals(request, decoded)
    }

    @Test
    fun vodRoundTrip_keepsAlternatives() {
        val alternative = SearchItem(
            sourceKey = "alternative-key",
            sourceName = "替代源",
            sourceUrl = "https://alternative.example.com/api.php/provide/vod",
            vodId = "alternative-vod",
            name = "测试",
            pic = "https://img.example.com/alternative.jpg",
            typeName = "剧情",
            year = "2026",
            area = "中国大陆",
            remarks = "高清",
        )
        val request = request().copy(alternatives = listOf(alternative))

        val decoded = PlaybackContract.decodeFields(PlaybackContract.encode(request))

        assertEquals(request, decoded)
    }

    @Test
    fun vodRoundTrip_keepsCurrentItemMetadata() {
        val current = SearchItem(
            sourceKey = "source-key",
            sourceName = "测试源",
            sourceUrl = "https://source.example.com/api.php/provide/vod",
            vodId = "vod-1",
            name = "测试",
            pic = "https://img.example.com/cover.jpg",
            typeName = "剧情",
            year = "2026",
            area = "中国大陆",
            remarks = "更新中",
        )
        val request = request().copy(currentItem = current)

        val decoded = PlaybackContract.decodeFields(PlaybackContract.encode(request))

        assertEquals(request, decoded)
    }

    @Test
    fun vodDecodeWithoutCurrentItem_keepsNull() {
        val encoded = PlaybackContract.encode(request()).toMutableMap()
        encoded.remove("playback.current_item")

        val decoded = PlaybackContract.decodeFields(encoded) as PlaybackRequest.Vod

        org.junit.Assert.assertNull(decoded.currentItem)
    }

    @Test
    fun vodDecodeInvalidCurrentItem_keepsNull() {
        val encoded = PlaybackContract.encode(request()).toMutableMap()
        encoded["playback.current_item"] = "{invalid-json"

        val decoded = PlaybackContract.decodeFields(encoded)

        org.junit.Assert.assertNull((decoded as PlaybackRequest.Vod).currentItem)
    }

    @Test
    fun vodDecodeWithoutAlternatives_defaultsToEmptyList() {
        val encoded = PlaybackContract.encode(request()).toMutableMap()
        encoded.remove("playback.alternatives")

        val decoded = PlaybackContract.decodeFields(encoded) as PlaybackRequest.Vod

        assertTrue(decoded.alternatives.isEmpty())
    }

    @Test
    fun vodDecodeInvalidAlternatives_defaultsToEmptyList() {
        val encoded = PlaybackContract.encode(request()).toMutableMap()
        encoded["playback.alternatives"] = "{invalid-json"

        val decoded = PlaybackContract.decodeFields(encoded) as PlaybackRequest.Vod

        assertTrue(decoded.alternatives.isEmpty())
        assertTrue(decoded.episodes.isNotEmpty())
    }

    @Test
    fun playbackContract_missingModeDefaultsToVod() {
        val encoded = PlaybackContract.encode(request()).toMutableMap()
        encoded.remove("playback.mode")

        val decoded = PlaybackContract.decodeFields(encoded)

        assertTrue(decoded is PlaybackRequest.Vod)
    }

    @Test
    fun playbackContract_rejectsEmptyEpisodes() {
        assertThrows(IllegalArgumentException::class.java) {
            PlaybackContract.encode(request(episodes = emptyList()))
        }
    }

    @Test
    fun playbackContract_rejectsEmptyLiveChannels() {
        assertThrows(IllegalArgumentException::class.java) {
            PlaybackContract.encode(
                PlaybackRequest.Live(
                    title = "空频道",
                    channels = emptyList(),
                    initialIndex = 0,
                ),
            )
        }
    }

    private fun request(
        title: String = "测试",
        episodes: List<String> = listOf(
            "https://cdn.example.com/1.m3u8",
            "https://cdn.example.com/2.m3u8",
        ),
    ): PlaybackRequest.Vod = PlaybackRequest.Vod(
        title = title,
        cover = "https://img.example.com/cover.jpg",
        source = SourceConfig(
            id = "source-id",
            key = "source-key",
            name = "测试源",
            url = "https://source.example.com/api.php/provide/vod",
            origins = setOf(SourceOrigin.SERVER_DEFAULT),
            sortOrder = 3,
        ),
        vodId = "vod-1",
        episodes = episodes,
        initialIndex = 1,
    )
}
