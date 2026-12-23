package com.cyj4215.libretvmobile.player

import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.flow.StateFlow

@UnstableApi
interface PlaybackSession {
    val mode: PlaybackMode
    val player: ExoPlayer
    val state: StateFlow<PlayerUiState>
    val currentUrl: String
    val episodes: List<String>

    val isLive: Boolean
        get() = mode == PlaybackMode.LIVE

    val canSeek: Boolean
        get() = mode.supportsSeeking()

    val canChangeSpeed: Boolean
        get() = mode.supportsPlaybackSpeed()

    fun togglePlayPause()

    fun pause()

    fun resume()

    fun seekTo(positionMs: Long)

    fun seekBy(deltaMs: Long)

    fun playIndex(index: Int)

    fun setSpeed(speed: Float)

    fun beginTemporarySpeed()

    fun endTemporarySpeed()

    fun setAspectMode(mode: AspectMode)

    fun setControlsVisible(visible: Boolean)

    fun setControlsInteraction(active: Boolean)

    fun toggleControls()

    fun retryCurrent()

    fun retryWithProxy()

    fun release()
}

internal data class PlaybackRetryPreparation(
    val url: String,
    val proxyAttempted: Boolean,
)

internal fun preparePlaybackRetry(
    currentUrl: String,
    forceProxy: Boolean,
    proxyUrlBuilder: (String) -> String,
): PlaybackRetryPreparation = PlaybackRetryPreparation(
    url = if (forceProxy) proxyUrlBuilder(currentUrl) else currentUrl,
    proxyAttempted = forceProxy,
)

fun PlaybackMode.supportsSeeking(): Boolean = this == PlaybackMode.VOD

fun PlaybackMode.supportsPlaybackSpeed(): Boolean = this == PlaybackMode.VOD

fun PlaybackMode.persistsResumeProgress(): Boolean = this == PlaybackMode.VOD

object PlaybackSessionContract {
    fun requirePlayable(request: PlaybackRequest) {
        when (request) {
            is PlaybackRequest.Vod -> {
                require(request.episodes.isNotEmpty()) { "播放列表不能为空" }
                require(request.initialIndex in request.episodes.indices) { "播放索引无效" }
            }

            is PlaybackRequest.Live -> {
                require(request.channels.isNotEmpty()) { "直播频道列表不能为空" }
                require(request.initialIndex in request.channels.indices) { "直播频道索引无效" }
            }
        }
    }
}

@UnstableApi
internal fun PlaybackException.toPlaybackErrorKind(mode: PlaybackMode): PlaybackErrorKind =
    playbackErrorKind(
        errorCode = errorCode,
        httpResponseCode = firstInCauseChain {
            (it as? HttpDataSource.InvalidResponseCodeException)
                ?.responseCode
                ?.takeIf { code -> httpStatusErrorKind(code) != null }
        },
        mode = mode,
    )

/** Walks a cause chain and returns the first non-null transformation result. */
internal fun <T : Any> Throwable.firstInCauseChain(transform: (Throwable) -> T?): T? {
    var current: Throwable? = this
    while (current != null) {
        transform(current)?.let { return it }
        current = current.cause
    }
    return null
}

private fun httpStatusErrorKind(responseCode: Int?): PlaybackErrorKind? = when (responseCode) {
    401 -> PlaybackErrorKind.SESSION
    403, 404 -> PlaybackErrorKind.HTTP
    else -> null
}

/**
 * Pure mapping seam so the whole mapping matrix can be tested without allocating a Media3
 * [PlaybackException], whose constructor touches Android's SystemClock.
 */
internal fun playbackErrorKind(
    errorCode: Int,
    httpResponseCode: Int?,
    mode: PlaybackMode,
): PlaybackErrorKind {
    httpStatusErrorKind(httpResponseCode)?.let { return it }

    if (errorCode == PlaybackException.ERROR_CODE_END_OF_PLAYLIST) {
        return if (mode == PlaybackMode.LIVE) PlaybackErrorKind.LIVE_OFFLINE else PlaybackErrorKind.NETWORK
    }
    return when (errorCode) {
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
        -> PlaybackErrorKind.CODEC

        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        -> PlaybackErrorKind.CONTAINER

        PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
        PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE,
        -> PlaybackErrorKind.MANIFEST

        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
        -> PlaybackErrorKind.HTTP

        else -> PlaybackErrorKind.NETWORK
    }
}

internal fun playbackErrorMessage(errorKind: PlaybackErrorKind): String = when (errorKind) {
    PlaybackErrorKind.CODEC -> "解码失败，当前设备可能不支持这个视频编码"
    PlaybackErrorKind.CONTAINER -> "媒体容器不受支持，可尝试网页兼容播放"
    PlaybackErrorKind.MANIFEST -> "播放清单解析失败，可尝试网页兼容播放"
    PlaybackErrorKind.HTTP -> "播放请求被服务器拒绝，请检查会话或片源"
    PlaybackErrorKind.LIVE_OFFLINE -> "直播频道可能已失效，请重试或换台"
    PlaybackErrorKind.SESSION -> "登录已过期，请重新登录"
    PlaybackErrorKind.NETWORK -> "网络连接失败，已尝试服务端代理"
}

@UnstableApi
internal fun createPlayer(
    context: android.content.Context,
    dataSourceFactory: androidx.media3.datasource.DataSource.Factory,
    loadControl: androidx.media3.exoplayer.LoadControl,
): ExoPlayer = ExoPlayer.Builder(context.applicationContext)
    .setMediaSourceFactory(
        androidx.media3.exoplayer.source.DefaultMediaSourceFactory(dataSourceFactory),
    )
    .setLoadControl(loadControl)
    .build()

internal fun MediaRoute.toMediaItem(): androidx.media3.common.MediaItem =
    androidx.media3.common.MediaItem.Builder()
        .setUri(uri)
        .apply {
            if (kind == MediaKind.HLS) {
                setMimeType(androidx.media3.common.MimeTypes.APPLICATION_M3U8)
            } else {
                mimeType?.takeIf(String::isNotBlank)?.let(::setMimeType)
            }
        }
        .build()
