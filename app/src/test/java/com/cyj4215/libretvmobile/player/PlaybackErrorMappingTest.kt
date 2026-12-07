package com.cyj4215.libretvmobile.player

import androidx.media3.common.PlaybackException
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackErrorMappingTest {
    @Test
    fun http401_mapsToSession() {
        assertHttpStatusMapsTo(401, PlaybackErrorKind.SESSION)
    }

    @Test
    fun http403_mapsToHttp() {
        assertHttpStatusMapsTo(403, PlaybackErrorKind.HTTP)
    }

    @Test
    fun http404_mapsToHttp() {
        assertHttpStatusMapsTo(404, PlaybackErrorKind.HTTP)
    }

    @Test
    fun unlistedHttpStatus_fallsBackToHttp() {
        assertHttpStatusMapsTo(500, PlaybackErrorKind.HTTP)
    }

    @Test
    fun firstInCauseChain_findsNestedValue() {
        class HttpResponseCode(val code: Int) : IOException()

        val nested = IOException("outer", IOException("middle", HttpResponseCode(401)))

        assertEquals(401, nested.firstInCauseChain { (it as? HttpResponseCode)?.code })
        assertEquals(null, IOException("plain").firstInCauseChain { (it as? HttpResponseCode)?.code })
    }

    @Test
    fun networkError_mapsToNetwork() {
        assertEquals(
            PlaybackErrorKind.NETWORK,
            playbackErrorKind(
                errorCode = PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                httpResponseCode = null,
                mode = PlaybackMode.VOD,
            ),
        )
    }

    @Test
    fun endOfPlaylist_mapsToNetworkForVodAndLiveOfflineForLive() {
        assertEquals(
            PlaybackErrorKind.NETWORK,
            playbackErrorKind(
                errorCode = PlaybackException.ERROR_CODE_END_OF_PLAYLIST,
                httpResponseCode = null,
                mode = PlaybackMode.VOD,
            ),
        )
        assertEquals(
            PlaybackErrorKind.LIVE_OFFLINE,
            playbackErrorKind(
                errorCode = PlaybackException.ERROR_CODE_END_OF_PLAYLIST,
                httpResponseCode = null,
                mode = PlaybackMode.LIVE,
            ),
        )
    }

    @Test
    fun decoderError_mapsToCodec() {
        assertEquals(
            PlaybackErrorKind.CODEC,
            playbackErrorKind(
                errorCode = PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                httpResponseCode = null,
                mode = PlaybackMode.VOD,
            ),
        )
    }

    @Test
    fun parsingErrors_mapToContainerAndManifest() {
        assertEquals(
            PlaybackErrorKind.CONTAINER,
            playbackErrorKind(
                errorCode = PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
                httpResponseCode = null,
                mode = PlaybackMode.VOD,
            ),
        )
        assertEquals(
            PlaybackErrorKind.MANIFEST,
            playbackErrorKind(
                errorCode = PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
                httpResponseCode = null,
                mode = PlaybackMode.VOD,
            ),
        )
    }

    @Test
    fun badHttpStatusWithoutResponseCode_mapsToHttp() {
        assertEquals(
            PlaybackErrorKind.HTTP,
            playbackErrorKind(
                errorCode = PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                httpResponseCode = null,
                mode = PlaybackMode.VOD,
            ),
        )
    }

    @Test
    fun sessionError_usesReloginMessage() {
        assertEquals("登录已过期，请重新登录", playbackErrorMessage(PlaybackErrorKind.SESSION))
    }

    private fun assertHttpStatusMapsTo(responseCode: Int, expectedKind: PlaybackErrorKind) {
        assertEquals(
            expectedKind,
            playbackErrorKind(
                errorCode = PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                httpResponseCode = responseCode,
                mode = PlaybackMode.VOD,
            ),
        )
    }
}
