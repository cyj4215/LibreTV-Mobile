package com.cyj4215.libretvmobile.player

import com.cyj4215.libretvmobile.data.api.UrlNormalizer
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackHttpTest {
    private val server = MockWebServer()
    private val cdn = MockWebServer()

    @After
    fun tearDown() {
        server.shutdown()
        cdn.shutdown()
    }

    @Test
    fun cookieInterceptor_addsCookieOnlyToServerOrigin() {
        server.enqueue(MockResponse().setResponseCode(200).setBody("ok"))
        cdn.enqueue(MockResponse().setResponseCode(200).setBody("ok"))
        server.start()
        cdn.start()
        val client = PlaybackHttp.createClient(serverBase()) { "ltv_session=abc" }

        client.newCall(Request.Builder().url(server.url("/api/proxy?url=x")).build()).execute().close()
        client.newCall(Request.Builder().url(cdn.url("/video.m3u8")).build()).execute().close()

        assertEquals("ltv_session=abc", server.takeRequest().getHeader("Cookie"))
        assertNull(cdn.takeRequest().getHeader("Cookie"))
    }

    @Test
    fun cookieInterceptor_doesNotAddCookieToThirdPartyCdn() {
        cdn.enqueue(MockResponse().setResponseCode(200).setBody("ok"))
        cdn.start()
        val client = PlaybackHttp.createClient(serverBase()) { "ltv_session=abc" }

        client.newCall(Request.Builder().url(cdn.url("/segment.ts")).build()).execute().close()

        assertNull(cdn.takeRequest().getHeader("Cookie"))
    }

    @Test
    fun cookieInterceptor_addsCookieToServerApiProxyPath() {
        server.enqueue(MockResponse().setResponseCode(200).setBody("ok"))
        server.start()
        val client = PlaybackHttp.createClient(serverBase()) { "ltv_session=abc" }

        client.newCall(Request.Builder().url(server.url("/api/proxy?url=https%3A%2F%2Fcdn.example.com%2Fa.m3u8")).build())
            .execute()
            .close()

        assertEquals("ltv_session=abc", server.takeRequest().getHeader("Cookie"))
    }


    @Test
    fun cookieInterceptor_doesNotForwardCookieAcrossRedirect() {
        server.enqueue(
            MockResponse()
                .setResponseCode(302)
                .setHeader("Location", cdn.url("/redirected").toString()),
        )
        cdn.enqueue(MockResponse().setResponseCode(200).setBody("ok"))
        server.start()
        cdn.start()
        val client = PlaybackHttp.createClient(serverBase()) { "ltv_session=secret" }

        client.newCall(Request.Builder().url(server.url("/api/proxy?url=x")).build()).execute().close()

        server.takeRequest()
        assertNull(cdn.takeRequest().getHeader("Cookie"))
    }

    @Test
    fun playbackClient_hasNoOverallCallTimeout() {
        val client = PlaybackHttp.createClient("https://tv.example.com") { "ltv_session=abc" }

        assertEquals(0, client.callTimeoutMillis)
        assertFalse(client.followSslRedirects)
    }

    @Test
    fun liveClient_hasNoCallTimeoutAndLongReadTimeout() {
        val client = PlaybackHttp.createLiveClient("https://tv.example.com") { "ltv_session=abc" }

        assertEquals(0, client.callTimeoutMillis)
        assertTrue(client.readTimeoutMillis >= 60_000)
    }

    @Test
    fun liveProxyUrl_usesLiveStreamEndpoint() {
        val url = PlaybackHttp.liveProxyUrl(
            "https://tv.example.com/base",
            "https://cdn.example.com/live.m3u8?token=a",
        )

        assertTrue(url.startsWith("https://tv.example.com/base/api/live/stream?url="))
    }

    private fun serverBase(): String = UrlNormalizer.normalizeBaseUrl(server.url("/").toString()).getOrThrow()
}
