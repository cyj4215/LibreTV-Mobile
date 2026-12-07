package com.cyj4215.libretvmobile.player

import androidx.media3.common.PlaybackException
import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerErrorRecoveryTest {
    @Test
    fun networkError_firstAttemptReturnsRetryProxy() {
        val decision = PlayerErrorRecovery.decide(
            errorCode = PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            alreadyProxied = false,
        )

        assertEquals(RecoveryDecision.RetryProxy, decision)
    }

    @Test
    fun networkError_afterProxyReturnsWaitForUser() {
        val decision = PlayerErrorRecovery.decide(
            errorCode = PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            alreadyProxied = true,
        )

        assertEquals(RecoveryDecision.WaitForUser, decision)
    }

    @Test
    fun decoderError_returnsWaitForUser() {
        val decision = PlayerErrorRecovery.decide(
            errorCode = PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            alreadyProxied = false,
        )

        assertEquals(RecoveryDecision.WaitForUser, decision)
    }
}
