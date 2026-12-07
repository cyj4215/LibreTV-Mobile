package com.cyj4215.libretvmobile.player

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class HttpMediaProbeTest {
    private val server = MockWebServer()

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun probeExtM3uBodyWithoutExtension_isHls() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/octet-stream")
                .setBody("#EXTM3U\n#EXT-X-VERSION:3\n"),
        )
        server.start()
        val probe = HttpMediaProbe(OkHttpClient())

        val route = probe.probe(server.url("/channel/1").toString(), MediaKind.PROGRESSIVE)

        assertEquals(MediaKind.HLS, route.kind)
    }

    @Test
    fun probeVideoContentType_isProgressive() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "video/mp4")
                .setBody("fake-mp4"),
        )
        server.start()
        val probe = HttpMediaProbe(OkHttpClient())

        val route = probe.probe(server.url("/channel/1").toString(), MediaKind.HLS)

        assertEquals(MediaKind.PROGRESSIVE, route.kind)
    }
}
