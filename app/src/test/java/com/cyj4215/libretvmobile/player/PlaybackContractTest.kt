package com.cyj4215.libretvmobile.player

import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PlaybackContractTest {
    @Test
    fun playbackContract_roundTripsAllFields() {
        val request = request(title = "测试影片")

        val encoded = PlaybackContract.encode(request)
        val decoded = PlaybackContract.decodeFields(encoded)

        assertEquals(request, decoded)
    }

    @Test
    fun playbackContract_preservesNonAsciiTitle() {
        val request = request(title = "流浪地球：测试版")

        val decoded = PlaybackContract.decodeFields(PlaybackContract.encode(request))

        assertEquals("流浪地球：测试版", decoded.title)
    }

    @Test
    fun playbackContract_rejectsEmptyEpisodes() {
        assertThrows(IllegalArgumentException::class.java) {
            PlaybackContract.encode(request(episodes = emptyList()))
        }
    }

    private fun request(
        title: String = "测试",
        episodes: List<String> = listOf(
            "https://cdn.example.com/1.m3u8",
            "https://cdn.example.com/2.m3u8",
        ),
    ): PlaybackRequest = PlaybackRequest(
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
