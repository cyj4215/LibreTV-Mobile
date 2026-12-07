package com.cyj4215.libretvmobile.data.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlNormalizerTest {
    @Test
    fun normalizeBaseUrl_addsHttpsAndRemovesTrailingSlash() {
        val result = UrlNormalizer.normalizeBaseUrl("tv.example.com/")

        assertEquals("https://tv.example.com", result.getOrThrow())
    }

    @Test
    fun normalizeBaseUrl_preservesReverseProxyPath() {
        val result = UrlNormalizer.normalizeBaseUrl("https://tv.example.com/libretv/")

        assertEquals("https://tv.example.com/libretv", result.getOrThrow())
        assertEquals(
            "https://tv.example.com/libretv/api/status",
            UrlNormalizer.apiUrl(result.getOrThrow(), "/api/status"),
        )
    }

    @Test
    fun normalizeBaseUrl_allowsHttpAndRejectsFtp() {
        assertEquals(
            "http://192.168.1.10:8080",
            UrlNormalizer.normalizeBaseUrl("http://192.168.1.10:8080/").getOrThrow(),
        )
        assertTrue(UrlNormalizer.normalizeBaseUrl("ftp://tv.example.com").isFailure)
    }

    @Test
    fun apiUrl_joinsBasePathAndApiPathWithoutDoubleSlash() {
        assertEquals(
            "https://tv.example.com/libretv/api/status",
            UrlNormalizer.apiUrl("https://tv.example.com/libretv/", "api/status"),
        )
    }

    @Test
    fun sourceId_isStableAcrossHostCaseAndTrailingSlash() {
        val first = UrlNormalizer.sourceId("HTTPS://TV.EXAMPLE.COM/api.php/provide/vod/")
        val second = UrlNormalizer.sourceId("https://tv.example.com/api.php/provide/vod")

        assertEquals(first, second)
    }

    @Test
    fun isSameOrigin_comparesSchemeHostAndPort() {
        assertTrue(
            UrlNormalizer.isSameOrigin(
                "https://TV.example.com/api/status",
                "https://tv.example.com/api/proxy?url=x",
            ),
        )
        assertFalse(
            UrlNormalizer.isSameOrigin(
                "https://tv.example.com/api/status",
                "https://cdn.example.net/video.m3u8",
            ),
        )
        assertFalse(
            UrlNormalizer.isSameOrigin(
                "https://tv.example.com/api/status",
                "http://tv.example.com/api/status",
            ),
        )
    }
}
