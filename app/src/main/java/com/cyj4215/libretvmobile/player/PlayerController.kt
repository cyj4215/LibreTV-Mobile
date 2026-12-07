package com.cyj4215.libretvmobile.player

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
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

@UnstableApi
class PlayerController(
    context: Context,
    private val request: PlaybackRequest,
    private val playbackRepository: PlaybackRepository,
    dataSourceFactory: DataSource.Factory,
    private val proxyUrlBuilder: (String) -> String,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val appContext = context.applicationContext
    private val vodRequest = request as? PlaybackRequest.Vod
    private val requestEpisodes = when (request) {
        is PlaybackRequest.Vod -> request.episodes
        is PlaybackRequest.Live -> request.channels.map { it.url }
    }
    private val sequence = PlaybackSequence(
        episodeCount = requestEpisodes.size,
        currentIndex = request.initialIndex,
    )
    private val _state = MutableStateFlow(
        PlayerUiState(
            title = request.title,
            episodeIndex = request.initialIndex,
            episodeCount = requestEpisodes.size,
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

    var currentUrl: String = requestEpisodes[request.initialIndex]
        private set

    val episodes: List<String> get() = requestEpisodes

    val player: ExoPlayer = ExoPlayer.Builder(appContext)
        .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
        .setLoadControl(DefaultLoadControl())
        .build()

    private var released = false
    private var selectedSpeed = 1f
    private var temporarySpeed = false
    private var proxyAttempted = false
    private var resumeApplied = false
    private var pendingResumeMs: Long? = null
    private var endedHandled = false
    private var lastSaveAt = 0L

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
                when (playbackState) {
                    Player.STATE_IDLE, Player.STATE_BUFFERING -> Unit
                    Player.STATE_READY -> applyResumeIfNeeded()
                    Player.STATE_ENDED -> handleEnded()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                handlePlaybackError(error)
            }
        })
        player.setHandleAudioBecomingNoisy(true)
        scope.launch {
            vodRequest?.let { playbackRepository.ensureHistoryEntry(it) }
            while (isActive) {
                updateProgress()
                val now = System.currentTimeMillis()
                if (now - lastSaveAt >= SAVE_INTERVAL_MS) {
                    saveCurrentProgress()
                    lastSaveAt = now
                }
                delay(500)
            }
        }
        loadIndex(request.initialIndex)
    }

    fun togglePlayPause() {
        if (player.playbackState == Player.STATE_ENDED) {
            player.seekToDefaultPosition()
            player.play()
            return
        }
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

    fun resume() {
        player.play()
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

    fun playIndex(index: Int, saveCurrent: Boolean = true) {
        if (index !in requestEpisodes.indices) return
        if (saveCurrent) saveCurrentProgressAsync()
        val sequenceIndex = sequence.currentIndex
        if (sequenceIndex != index) {
            sequence.currentIndex = index
        }
        currentUrl = requestEpisodes[index]
        proxyAttempted = false
        resumeApplied = false
        pendingResumeMs = null
        endedHandled = false
        if (vodRequest != null) {
            scope.launch {
                playbackRepository.ensureHistoryEntry(vodRequest.copy(initialIndex = index))
            }
        }
        _state.update {
            it.copy(
                episodeIndex = index,
                positionMs = 0,
                durationMs = 0,
                bufferedMs = 0,
                isBuffering = true,
                controlsVisible = false,
                errorMessage = null,
                message = null,
            )
        }
        prepareUrl(currentUrl)
    }

    fun retryCurrent() {
        val savedPosition = _state.value.positionMs
        proxyAttempted = false
        resumeApplied = false
        pendingResumeMs = savedPosition
        endedHandled = false
        _state.update { it.copy(errorMessage = null, isBuffering = true) }
        prepareUrl(currentUrl)
    }

    fun release() {
        if (released) return
        released = true
        scope.cancel()
        player.release()
    }

    private fun loadIndex(index: Int) {
        currentUrl = requestEpisodes[index]
        prepareUrl(currentUrl)
    }

    private fun prepareUrl(url: String, proxied: Boolean = false) {
        val mediaItem = if (proxied && currentUrl.substringBefore('?').endsWith(".m3u8", true)) {
            MediaItem.Builder()
                .setUri(url)
                .setMimeType(MimeTypes.APPLICATION_M3U8)
                .build()
        } else {
            MediaItem.fromUri(url)
        }
        player.setMediaItem(mediaItem)
        player.prepare()
        player.playWhenReady = true
    }

    private fun applyResumeIfNeeded() {
        if (resumeApplied) return
        resumeApplied = true
        if (vodRequest == null) return
        scope.launch {
            val explicit = pendingResumeMs
            pendingResumeMs = null
            val target = explicit ?: playbackRepository.restorePosition(currentUrl)
            if (target > 0 && target < player.duration - 2_000) {
                player.seekTo(target)
                showMessage("已从 ${formatClock(target)} 继续播放")
            }
        }
    }

    private fun handleEnded() {
        if (endedHandled) return
        endedHandled = true
        scope.launch {
            if (vodRequest != null) playbackRepository.markCompleted(currentUrl)
            val shouldAdvance = when (request) {
                is PlaybackRequest.Vod -> playbackRepository.autoplayNextEnabled()
                is PlaybackRequest.Live -> true
            }
            val next = if (shouldAdvance) sequence.advance() else null
            if (next != null) {
                playIndex(next, saveCurrent = false)
            } else {
                _state.update { it.copy(isPlaying = false, controlsVisible = true) }
            }
        }
    }

    private fun handlePlaybackError(error: PlaybackException) {
        when (PlayerErrorRecovery.decide(error, proxyAttempted)) {
            RecoveryDecision.RetryProxy -> {
                proxyAttempted = true
                val savedPosition = player.currentPosition.coerceAtLeast(0)
                pendingResumeMs = savedPosition
                resumeApplied = false
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = true,
                        errorMessage = null,
                    )
                }
                showMessage("直连失败，正在切换服务端代理")
                prepareUrl(proxyUrlBuilder(currentUrl), proxied = true)
            }
            RecoveryDecision.TryNextEpisode -> {
                val next = sequence.advance()
                if (next != null) playIndex(next)
            }
            RecoveryDecision.WaitForUser -> {
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        controlsVisible = true,
                        errorMessage = playbackErrorMessage(error),
                    )
                }
            }
        }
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

    private suspend fun saveCurrentProgress() {
        if (vodRequest == null) return
        val current = _state.value
        if (current.durationMs > 0) {
            playbackRepository.savePosition(
                url = currentUrl,
                positionMs = current.positionMs,
                durationMs = current.durationMs,
            )
        }
    }

    private fun saveCurrentProgressAsync() {
        if (vodRequest == null) return
        val position = _state.value.positionMs
        val duration = _state.value.durationMs
        val url = currentUrl
        if (position > 0 && duration > 0) {
            scope.launch {
                playbackRepository.savePosition(url, position, duration)
            }
        }
    }

    private fun showMessage(value: String) {
        _state.update { it.copy(message = value) }
        scope.launch {
            delay(2_500)
            if (_state.value.message == value) _state.update { it.copy(message = null) }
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

    private companion object {
        const val SAVE_INTERVAL_MS = 5_000L
    }
}
