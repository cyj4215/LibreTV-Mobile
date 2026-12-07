package com.cyj4215.libretvmobile.player

import androidx.media3.common.PlaybackException

object ProxyFallbackPolicy {
    private val retryableErrors = setOf(
        PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE,
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
        PlaybackException.ERROR_CODE_TIMEOUT,
    )

    fun shouldProxyRetry(error: PlaybackException, alreadyProxied: Boolean): Boolean =
        shouldProxyRetry(error.errorCode, alreadyProxied)

    internal fun shouldProxyRetry(errorCode: Int, alreadyProxied: Boolean): Boolean =
        !alreadyProxied && errorCode in retryableErrors
}
