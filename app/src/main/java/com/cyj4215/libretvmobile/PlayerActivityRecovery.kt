package com.cyj4215.libretvmobile

import androidx.core.view.WindowInsetsCompat
import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.player.PlaybackRequest
import com.cyj4215.libretvmobile.player.StableSystemBarInsets

internal fun isSessionExpiredFailure(result: ApiResult<*>): Boolean =
    result is ApiResult.HttpFailure && result.code == 401

internal fun stableSystemBarInsets(insets: WindowInsetsCompat): StableSystemBarInsets =
    StableSystemBarInsets(
        statusBarTopPx = insets
            .getInsetsIgnoringVisibility(WindowInsetsCompat.Type.statusBars())
            .top
            .toFloat(),
        navigationBarBottomPx = insets
            .getInsetsIgnoringVisibility(WindowInsetsCompat.Type.navigationBars())
            .bottom
            .toFloat(),
    )

internal fun PlaybackRequest.withCurrentPlaybackIndex(currentIndex: Int): PlaybackRequest = when (this) {
    is PlaybackRequest.Vod -> copy(
        initialIndex = if (episodes.isEmpty()) 0 else currentIndex.coerceIn(episodes.indices),
    )

    is PlaybackRequest.Live -> copy(
        initialIndex = if (channels.isEmpty()) 0 else currentIndex.coerceIn(channels.indices),
    )
}
