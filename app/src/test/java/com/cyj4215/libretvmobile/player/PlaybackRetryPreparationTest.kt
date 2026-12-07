package com.cyj4215.libretvmobile.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackRetryPreparationTest {
    @Test
    fun directRetry_preparesOriginalUrlAndResetsProxyState() {
        val preparation = preparePlaybackRetry(
            currentUrl = DIRECT_URL,
            forceProxy = false,
            proxyUrlBuilder = { PROXY_URL },
        )

        assertEquals(DIRECT_URL, preparation.url)
        assertFalse(preparation.proxyAttempted)
    }

    @Test
    fun forcedProxyRetry_preparesProxyUrlAndMarksProxyAttempted() {
        val preparation = preparePlaybackRetry(
            currentUrl = DIRECT_URL,
            forceProxy = true,
            proxyUrlBuilder = { original -> "$PROXY_URL?url=$original" },
        )

        assertEquals("$PROXY_URL?url=$DIRECT_URL", preparation.url)
        assertTrue(preparation.proxyAttempted)
    }

    private companion object {
        const val DIRECT_URL = "https://cdn.example.com/video.m3u8"
        const val PROXY_URL = "https://server.example.com/api/proxy"
    }
}
