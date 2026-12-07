package com.cyj4215.libretvmobile.player

import com.cyj4215.libretvmobile.data.api.LiveChannel
import com.cyj4215.libretvmobile.data.api.SourceConfig
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Test

class WebFallbackContractTest {
    @Test
    fun webFallbackUrls_includeSourceUrlDetailIndexAndChannelParams() {
        val source = SourceConfig(
            id = "source-id",
            key = "source-key",
            name = "测试源",
            url = "https://source.example.com/api.php/provide/vod?token=a",
            detail = "https://source.example.com/detail",
        )
        val vod = PlaybackRequest.Vod(
            title = "繁花：测试",
            cover = "",
            source = source,
            vodId = "vod-1",
            episodes = listOf("https://cdn.example.com/1.m3u8"),
            initialIndex = 0,
        )

        val watch = WebFallbackContract.watchUrl("https://tv.example.com/base", vod, 0)
            .toHttpUrl()

        assertEquals("/base/watch", watch.encodedPath)
        assertEquals("source-key", watch.queryParameter("source"))
        assertEquals(source.url, watch.queryParameter("sourceUrl"))
        assertEquals(source.detail, watch.queryParameter("detail"))
        assertEquals("vod-1", watch.queryParameter("id"))
        assertEquals("0", watch.queryParameter("index"))
        assertEquals("繁花：测试", watch.queryParameter("title"))

        val live = PlaybackRequest.Live(
            title = "CCTV-1",
            channels = listOf(
                LiveChannel(
                    id = "cctv1",
                    name = "CCTV-1",
                    url = "https://live.example/cctv1.m3u8",
                    group = "央视",
                    tvgId = "cctv1",
                    epg = "https://live.example/epg.xml",
                ),
            ),
            initialIndex = 0,
        )
        val liveUrl = WebFallbackContract.liveUrl("https://tv.example.com/base", live)
            .toHttpUrl()
        assertEquals("/base/live", liveUrl.encodedPath)
        assertEquals("CCTV-1", liveUrl.queryParameter("name"))
        assertEquals("央视", liveUrl.queryParameter("group"))
        assertEquals("cctv1", liveUrl.queryParameter("tvgId"))
        assertEquals("https://live.example/epg.xml", liveUrl.queryParameter("epg"))
    }
}
