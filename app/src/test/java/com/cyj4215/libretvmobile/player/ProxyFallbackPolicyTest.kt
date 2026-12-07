package com.cyj4215.libretvmobile.player

import androidx.media3.common.PlaybackException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProxyFallbackPolicyTest {
    @Test
    fun networkPlaybackError_retriesProxyOnce() {
        assertTrue(
            ProxyFallbackPolicy.shouldProxyRetry(
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                alreadyProxied = false,
            ),
        )
    }

    @Test
    fun alreadyProxiedError_doesNotLoop() {
        assertFalse(
            ProxyFallbackPolicy.shouldProxyRetry(
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                alreadyProxied = true,
            ),
        )
    }

    @Test
    fun decoderError_doesNotProxyRetry() {
        assertFalse(
            ProxyFallbackPolicy.shouldProxyRetry(
                PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                alreadyProxied = false,
            ),
        )
    }
}
