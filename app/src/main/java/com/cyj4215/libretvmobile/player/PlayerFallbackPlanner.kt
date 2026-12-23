package com.cyj4215.libretvmobile.player

import androidx.media3.common.PlaybackException

enum class PlaybackMode {
    VOD,
    LIVE,
}

enum class FallbackAction {
    RetryProxy,
    RetryLiveProxy,
    WaitForUser,
    NextItem,
    WebFallback,
}

object PlayerFallbackPlanner {
    private val retryableNetworkErrors = setOf(
        PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
        PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
        PlaybackException.ERROR_CODE_TIMEOUT,
    )

    private val unsupportedErrors = setOf(
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
    )

    fun decide(
        errorCode: Int,
        mode: PlaybackMode,
        alreadyProxied: Boolean,
        hasNext: Boolean,
    ): FallbackAction {
        if (errorCode == PlaybackException.ERROR_CODE_END_OF_PLAYLIST) {
            return if (hasNext) FallbackAction.NextItem else FallbackAction.WaitForUser
        }
        if (errorCode in unsupportedErrors) return FallbackAction.WebFallback
        if (errorCode in retryableNetworkErrors) {
            if (alreadyProxied) return FallbackAction.WebFallback
            return when (mode) {
                PlaybackMode.VOD -> FallbackAction.RetryProxy
                PlaybackMode.LIVE -> FallbackAction.RetryLiveProxy
            }
        }
        return FallbackAction.WaitForUser
    }

    /**
     * Unknown-extension HLS URLs may actually be progressive media. Only fall back to the
     * progressive route for manifest/network failures; auth and HTTP status failures must go
     * straight to the matching recovery card instead of issuing another media request.
     */
    fun shouldTryProgressiveFallback(
        errorKind: PlaybackErrorKind,
        isUnknownHlsRoute: Boolean,
        alreadyTriedProgressive: Boolean,
        alreadyProxied: Boolean,
    ): Boolean = isUnknownHlsRoute &&
        !alreadyTriedProgressive &&
        !alreadyProxied &&
        (errorKind == PlaybackErrorKind.MANIFEST || errorKind == PlaybackErrorKind.NETWORK)

    /** Session expiry must show the re-login recovery card without proxy/progressive retries. */
    fun shouldFailFast(errorKind: PlaybackErrorKind): Boolean =
        errorKind == PlaybackErrorKind.SESSION
}
