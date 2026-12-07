package com.cyj4215.libretvmobile.player

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaSourceRouterTest {
    @Test
    fun m3u8WithQuery_isHls() {
        val url = "https://cdn.example.com/live/index.m3u8?token=abc"
        assertEquals(MediaKind.HLS, MediaSourceRouter.route(url).kind)
    }

    @Test
    fun mp4_isProgressive() {
        assertEquals(
            MediaKind.PROGRESSIVE,
            MediaSourceRouter.route("https://cdn.example.com/video.mp4?token=1").kind,
        )
    }

    @Test
    fun flv_isProgressive() {
        assertEquals(
            MediaKind.PROGRESSIVE,
            MediaSourceRouter.route("https://cdn.example.com/live.flv").kind,
        )
    }

    @Test
    fun proxyUrl_usesEncodedOriginalExtension() {
        val proxy = "https://tv.example.com/api/proxy?url=https%3A%2F%2Fcdn.example.com%2Fa.m3u8%3Ftoken%3D1"
        val route = MediaSourceRouter.route(proxy)
        assertEquals(MediaKind.HLS, route.kind)
        assertEquals(proxy, route.uri)
    }

    @Test
    fun unknownWithMpegUrlContentType_isHls() {
        assertEquals(
            MediaKind.HLS,
            MediaSourceRouter.route("https://cdn.example.com/channel/1", "application/vnd.apple.mpegurl").kind,
        )
    }

    @Test
    fun unknownVideoContentType_isProgressive() {
        assertEquals(
            MediaKind.PROGRESSIVE,
            MediaSourceRouter.route("https://cdn.example.com/channel/1", "video/mp4").kind,
        )
    }
}
