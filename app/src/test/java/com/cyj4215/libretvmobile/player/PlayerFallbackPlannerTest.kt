package com.cyj4215.libretvmobile.player

import androidx.media3.common.PlaybackException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

    @Test
    fun unknownHls_manifestOrNetworkError_triesProgressiveFallback() {
        assertTrue(
            PlayerFallbackPlanner.shouldTryProgressiveFallback(
                errorKind = PlaybackErrorKind.MANIFEST,
                isUnknownHlsRoute = true,
                alreadyTriedProgressive = false,
                alreadyProxied = false,
            ),
        )
        assertTrue(
            PlayerFallbackPlanner.shouldTryProgressiveFallback(
                errorKind = PlaybackErrorKind.NETWORK,
                isUnknownHlsRoute = true,
                alreadyTriedProgressive = false,
                alreadyProxied = false,
            ),
        )
    }

    @Test
    fun unknownHls_authOrHttpError_skipsProgressiveFallback() {
        assertFalse(
            PlayerFallbackPlanner.shouldTryProgressiveFallback(
                errorKind = PlaybackErrorKind.SESSION,
                isUnknownHlsRoute = true,
                alreadyTriedProgressive = false,
                alreadyProxied = false,
            ),
        )
        assertFalse(
            PlayerFallbackPlanner.shouldTryProgressiveFallback(
                errorKind = PlaybackErrorKind.HTTP,
                isUnknownHlsRoute = true,
                alreadyTriedProgressive = false,
                alreadyProxied = false,
            ),
        )
    }

    @Test
    fun progressiveFallback_requiresUnknownRouteAndNoEarlierAttempt() {
        assertFalse(
            PlayerFallbackPlanner.shouldTryProgressiveFallback(
                errorKind = PlaybackErrorKind.MANIFEST,
                isUnknownHlsRoute = false,
                alreadyTriedProgressive = false,
                alreadyProxied = false,
            ),
        )
        assertFalse(
            PlayerFallbackPlanner.shouldTryProgressiveFallback(
                errorKind = PlaybackErrorKind.MANIFEST,
                isUnknownHlsRoute = true,
                alreadyTriedProgressive = true,
                alreadyProxied = false,
            ),
        )
        assertFalse(
            PlayerFallbackPlanner.shouldTryProgressiveFallback(
                errorKind = PlaybackErrorKind.MANIFEST,
                isUnknownHlsRoute = true,
                alreadyTriedProgressive = false,
                alreadyProxied = true,
            ),
        )
    }

    @Test
    fun sessionExpiry_failsFastWithoutProxyOrProgressiveRetry() {
        assertTrue(PlayerFallbackPlanner.shouldFailFast(PlaybackErrorKind.SESSION))
        assertFalse(PlayerFallbackPlanner.shouldFailFast(PlaybackErrorKind.HTTP))
        assertFalse(PlayerFallbackPlanner.shouldFailFast(PlaybackErrorKind.MANIFEST))
        assertFalse(PlayerFallbackPlanner.shouldFailFast(PlaybackErrorKind.NETWORK))
    }
}
