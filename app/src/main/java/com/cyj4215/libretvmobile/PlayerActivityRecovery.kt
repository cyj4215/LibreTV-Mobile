package com.cyj4215.libretvmobile

import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.player.PlaybackRequest

internal fun isSessionExpiredFailure(result: ApiResult<*>): Boolean =
    result is ApiResult.HttpFailure && result.code == 401

internal fun PlaybackRequest.withCurrentPlaybackIndex(currentIndex: Int): PlaybackRequest = when (this) {
    is PlaybackRequest.Vod -> copy(
        initialIndex = currentIndex.coerceIn(episodes.indices),
    )

    is PlaybackRequest.Live -> copy(
        initialIndex = currentIndex.coerceIn(channels.indices),
    )
}
