package com.cyj4215.libretvmobile.player

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.cyj4215.libretvmobile.data.repository.PlaybackRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class PlayerController(
    context: Context,
    private val request: PlaybackRequest,
    private val playbackRepository: PlaybackRepository,
    dataSourceFactory: DataSource.Factory,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val appContext = context.applicationContext
    private val _state = MutableStateFlow(
        PlayerUiState(
            title = request.title,
            episodeIndex = request.initialIndex,
            episodeCount = request.episodes.size,
            isPlaying = false,
            isBuffering = true,
            positionMs = 0,
            durationMs = 0,
            bufferedMs = 0,
            speed = 1f,
            aspectMode = AspectMode.FIT,
            controlsVisible = true,
            errorMessage = null,
        ),
    )
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    var currentUrl: String = request.episodes[request.initialIndex]
        private set

    val episodes: List<String> get() = request.episodes

    val player: ExoPlayer = ExoPlayer.Builder(appContext)
        .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
        .setLoadControl(DefaultLoadControl())
        .build()

    private var released = false
    private var selectedSpeed = 1f
    private var temporarySpeed = false

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.update { it.copy(isPlaying = isPlaying) }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                _state.update {
                    it.copy(
                        isBuffering = playbackState == Player.STATE_BUFFERING,
                        isPlaying = player.isPlaying,
                    )
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        controlsVisible = true,
                        errorMessage = playbackErrorMessage(error),
                    )
                }
            }
        })
        player.setHandleAudioBecomingNoisy(true)
        load(request.initialIndex)
        scope.launch {
            while (isActive) {
                updateProgress()
                delay(500)
            }
        }
    }

    fun togglePlayPause() {
        if (player.isPlaying) {
            player.pause()
            _state.update { it.copy(controlsVisible = true) }
        } else {
            player.play()
        }
    }

    fun pause() {
        player.pause()
        _state.update { it.copy(controlsVisible = true) }
    }

    fun seekTo(positionMs: Long) {
        val duration = player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        player.seekTo(positionMs.coerceIn(0, duration))
        updateProgress()
    }

    fun seekBy(deltaMs: Long) {
        seekTo((player.currentPosition + deltaMs).coerceAtLeast(0))
    }

    fun setSpeed(speed: Float) {
        selectedSpeed = speed.coerceIn(0.5f, 2f)
        if (!temporarySpeed) {
            player.setPlaybackSpeed(selectedSpeed)
            _state.update { it.copy(speed = selectedSpeed) }
        }
    }

    fun beginTemporarySpeed() {
        if (temporarySpeed) return
        temporarySpeed = true
        player.setPlaybackSpeed(2f)
        _state.update { it.copy(speed = 2f) }
    }

    fun endTemporarySpeed() {
        if (!temporarySpeed) return
        temporarySpeed = false
        player.setPlaybackSpeed(selectedSpeed)
        _state.update { it.copy(speed = selectedSpeed) }
    }

    fun setAspectMode(mode: AspectMode) {
        _state.update { it.copy(aspectMode = mode) }
    }

    fun toggleControls() {
        _state.update { it.copy(controlsVisible = !it.controlsVisible) }
    }

    fun setControlsVisible(visible: Boolean) {
        _state.update { it.copy(controlsVisible = visible) }
    }

    fun playIndex(index: Int) {
        if (index !in request.episodes.indices) return
        currentUrl = request.episodes[index]
        _state.update {
            it.copy(
                episodeIndex = index,
                positionMs = 0,
                durationMs = 0,
                bufferedMs = 0,
                isBuffering = true,
                controlsVisible = false,
                errorMessage = null,
            )
        }
        player.setMediaItem(MediaItem.fromUri(currentUrl))
        player.prepare()
        player.playWhenReady = true
    }

    fun release() {
        if (released) return
        released = true
        scope.cancel()
        player.release()
    }

    private fun load(index: Int) {
        currentUrl = request.episodes[index]
        player.setMediaItem(MediaItem.fromUri(currentUrl))
        player.prepare()
        player.playWhenReady = true
    }

    private fun updateProgress() {
        val duration = player.duration.takeIf { it > 0 && it != C.TIME_UNSET } ?: 0
        val position = player.currentPosition.coerceAtLeast(0)
        val buffered = player.bufferedPosition.coerceAtLeast(0)
        _state.update {
            it.copy(
                isPlaying = player.isPlaying,
                isBuffering = player.playbackState == Player.STATE_BUFFERING,
                positionMs = position,
                durationMs = duration,
                bufferedMs = buffered,
            )
        }
    }

    private fun playbackErrorMessage(error: PlaybackException): String = when (error.errorCode) {
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
        -> "解码失败，当前设备可能不支持这个视频编码"
        else -> "播放失败：${error.errorCodeName}"
    }
}
