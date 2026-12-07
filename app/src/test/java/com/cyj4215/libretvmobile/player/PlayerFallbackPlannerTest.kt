package com.cyj4215.libretvmobile.player

import androidx.media3.common.PlaybackException
import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerFallbackPlannerTest {
    @Test
    fun vodNetworkError_retriesProxyOnce() {
        assertEquals(
            FallbackAction.RetryProxy,
            PlayerFallbackPlanner.decide(
                errorCode = PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                mode = PlaybackMode.VOD,
                alreadyProxied = false,
                hasNext = true,
            ),
        )
    }

    @Test
    fun liveNetworkError_retriesLiveProxyOnce() {
        assertEquals(
            FallbackAction.RetryLiveProxy,
            PlayerFallbackPlanner.decide(
                errorCode = PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                mode = PlaybackMode.LIVE,
                alreadyProxied = false,
                hasNext = true,
            ),
        )
    }

    @Test
    fun secondProxyFailure_requestsWebFallback() {
        assertEquals(
            FallbackAction.WebFallback,
            PlayerFallbackPlanner.decide(
                errorCode = PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                mode = PlaybackMode.VOD,
                alreadyProxied = true,
                hasNext = true,
            ),
        )
    }

    @Test
    fun decoderFailure_requestsWebFallbackWithoutProxy() {
        assertEquals(
            FallbackAction.WebFallback,
            PlayerFallbackPlanner.decide(
                errorCode = PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                mode = PlaybackMode.LIVE,
                alreadyProxied = false,
                hasNext = true,
            ),
        )
    }

    @Test
    fun eof_advancesOnlyWhenAnotherItemExists() {
        assertEquals(
            FallbackAction.NextItem,
            PlayerFallbackPlanner.decide(
                errorCode = PlaybackException.ERROR_CODE_END_OF_PLAYLIST,
                mode = PlaybackMode.LIVE,
                alreadyProxied = true,
                hasNext = true,
            ),
        )
        assertEquals(
            FallbackAction.WaitForUser,
            PlayerFallbackPlanner.decide(
                errorCode = PlaybackException.ERROR_CODE_END_OF_PLAYLIST,
                mode = PlaybackMode.VOD,
                alreadyProxied = false,
                hasNext = false,
            ),
        )
    }

    @Test
    fun liveLoadControl_returnsControl() {
        assertEquals("DefaultLoadControl", LiveLoadControlPolicy.create().javaClass.simpleName)
    }
}
