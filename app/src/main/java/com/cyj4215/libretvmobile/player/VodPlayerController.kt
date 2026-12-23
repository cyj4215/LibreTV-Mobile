package com.cyj4215.libretvmobile.player

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import com.cyj4215.libretvmobile.data.repository.PlaybackRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
class VodPlayerController(
    context: Context,
    private val request: PlaybackRequest.Vod,
    private val playbackRepository: PlaybackRepository,
    dataSourceFactory: DataSource.Factory,
    private val proxyUrlBuilder: (String) -> String,
    private val mediaProbe: HttpMediaProbe? = null,
) : PlaybackSession {
    override val mode: PlaybackMode = PlaybackMode.VOD
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val sequence = PlaybackSequence(
        episodeCount = request.episodes.size,
        currentIndex = request.initialIndex,
    )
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
    override val state: StateFlow<PlayerUiState> = _state.asStateFlow()
    override var currentUrl: String = request.episodes[request.initialIndex]
        private set
    override val episodes: List<String> get() = request.episodes

    override val player: ExoPlayer = createPlayer(
        context = context,
        dataSourceFactory = dataSourceFactory,
        loadControl = DefaultLoadControl(),
    )

    private var released = false
    private var selectedSpeed = 1f
    private var temporarySpeed = false
    private var proxyAttempted = false
    private var resumeApplied = false
    private var pendingResumeMs: Long? = null
    private var endedHandled = false
    private var lastSaveAt = 0L
    private var prepareJob: Job? = null
    private var currentRoute: MediaRoute? = null
    private var currentRouteWasUnknown = false
    private var progressiveFallbackTried = false

    init {
        PlaybackSessionContract.requirePlayable(request)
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
            playbackRepository.ensureHistoryEntry(request)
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
        prepareUrl(currentUrl)
    }

    override fun togglePlayPause() {
        if (player.playbackState == Player.STATE_ENDED) {
            // Replaying a finished item must arm completion handling again.
            endedHandled = false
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

    override fun pause() {
        player.pause()
        _state.update { it.copy(controlsVisible = true) }
    }

    override fun resume() {
        player.play()
    }

    override fun seekTo(positionMs: Long) {
        val duration = player.duration.takeIf { it > 0 && it != C.TIME_UNSET } ?: Long.MAX_VALUE
        player.seekTo(positionMs.coerceIn(0, duration))
        updateProgress()
    }

    override fun seekBy(deltaMs: Long) {
        seekTo((player.currentPosition + deltaMs).coerceAtLeast(0))
    }

    override fun setSpeed(speed: Float) {
        selectedSpeed = speed.coerceIn(0.5f, 2f)
        if (!temporarySpeed) {
            player.setPlaybackSpeed(selectedSpeed)
            _state.update { it.copy(speed = selectedSpeed) }
        }
    }

    override fun beginTemporarySpeed() {
        if (temporarySpeed) return
        temporarySpeed = true
        player.setPlaybackSpeed(2f)
        _state.update { it.copy(speed = 2f) }
    }

    override fun endTemporarySpeed() {
        if (!temporarySpeed) return
        temporarySpeed = false
        player.setPlaybackSpeed(selectedSpeed)
        _state.update { it.copy(speed = selectedSpeed) }
    }

    override fun setAspectMode(mode: AspectMode) {
        _state.update { it.copy(aspectMode = mode) }
    }

    override fun toggleControls() {
        _state.update { it.copy(controlsVisible = !it.controlsVisible) }
    }

    override fun setControlsVisible(visible: Boolean) {
        _state.update { it.copy(controlsVisible = visible) }
    }

    override fun setControlsInteraction(active: Boolean) {
        _state.update { it.copy(controlsInteractionHeld = active) }
    }

    override fun playIndex(index: Int) {
        switchTo(index, saveCurrent = true)
    }

    override fun retryCurrent() {
        retryCurrent(forceProxy = false)
    }

    override fun retryWithProxy() {
        retryCurrent(forceProxy = true)
    }

    private fun retryCurrent(forceProxy: Boolean) {
        val savedPosition = _state.value.positionMs
        val preparation = preparePlaybackRetry(currentUrl, forceProxy, proxyUrlBuilder)
        proxyAttempted = preparation.proxyAttempted
        resumeApplied = false
        pendingResumeMs = savedPosition
        endedHandled = false
        progressiveFallbackTried = false
        _state.update {
            it.copy(
                errorMessage = null,
                errorKind = null,
                webFallbackAvailable = false,
                isBuffering = true,
            )
        }
        if (forceProxy) showMessage("正在切换服务端代理")
        prepareUrl(preparation.url)
    }

    override fun release() {
        if (released) return
        released = true
        prepareJob?.cancel()
        scope.cancel()
        player.release()
    }

    private fun switchTo(index: Int, saveCurrent: Boolean) {
        if (index !in request.episodes.indices) return
        if (saveCurrent) saveCurrentProgressAsync()
        sequence.currentIndex = index
        currentUrl = request.episodes[index]
        proxyAttempted = false
        resumeApplied = false
        pendingResumeMs = null
        endedHandled = false
        progressiveFallbackTried = false
        scope.launch {
            playbackRepository.ensureHistoryEntry(request.copy(initialIndex = index))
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
                errorKind = null,
                webFallbackAvailable = false,
                message = null,
            )
        }
        prepareUrl(currentUrl)
    }

    private fun prepareUrl(
        url: String,
        forceProgressive: Boolean = false,
    ) {
        prepareJob?.cancel()
        prepareJob = scope.launch {
            val route = if (forceProgressive) {
                MediaRoute(url, MediaKind.PROGRESSIVE)
            } else {
                resolveRoute(url)
            }
            currentRoute = route
            currentRouteWasUnknown = MediaSourceRouter.route(url).mimeType == null
            player.setMediaItem(route.toMediaItem())
            player.prepare()
            player.playWhenReady = true
        }
    }

    private suspend fun resolveRoute(url: String): MediaRoute {
        val route = MediaSourceRouter.route(url)
        if (route.mimeType != null) return route
        return mediaProbe?.probe(url, MediaKind.HLS) ?: MediaRoute(url, MediaKind.HLS)
    }

    private fun applyResumeIfNeeded() {
        if (resumeApplied) return
        resumeApplied = true
        scope.launch {
            val explicit = pendingResumeMs
            pendingResumeMs = null
            val target = explicit ?: playbackRepository.restorePosition(currentUrl)
            val duration = player.duration.takeIf { it > 0 && it != C.TIME_UNSET } ?: 0
            if (target > 0 && duration > 0 && target < duration - 2_000) {
                player.seekTo(target)
                showMessage("已从 ${formatClock(target)} 继续播放")
            }
        }
    }

    private fun handleEnded() {
        if (endedHandled) return
        endedHandled = true
        scope.launch {
            playbackRepository.markCompleted(currentUrl)
            if (playbackRepository.autoplayNextEnabled()) {
                sequence.advance()?.let { next ->
                    switchTo(next, saveCurrent = false)
                }
            } else {
                _state.update { it.copy(isPlaying = false, controlsVisible = true) }
            }
        }
    }

    private fun handlePlaybackError(error: PlaybackException) {
        val errorKind = error.toPlaybackErrorKind(mode)
        if (PlayerFallbackPlanner.shouldFailFast(errorKind)) {
            showFailure(error, webFallbackAvailable = false)
            return
        }
        if (
            PlayerFallbackPlanner.shouldTryProgressiveFallback(
                errorKind = errorKind,
                isUnknownHlsRoute = currentRoute?.kind == MediaKind.HLS && currentRouteWasUnknown,
                alreadyTriedProgressive = progressiveFallbackTried,
                alreadyProxied = proxyAttempted,
            )
        ) {
            progressiveFallbackTried = true
            showMessage("清单解析失败，正在尝试视频直链")
            prepareUrl(currentUrl, forceProgressive = true)
            return
        }

        when (
            PlayerFallbackPlanner.decide(
                errorCode = error.errorCode,
                mode = mode,
                alreadyProxied = proxyAttempted,
                hasNext = sequence.canGoNext(),
            )
        ) {
            FallbackAction.RetryProxy -> {
                proxyAttempted = true
                pendingResumeMs = player.currentPosition.coerceAtLeast(0)
                resumeApplied = false
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = true,
                        errorMessage = null,
                        errorKind = null,
                        webFallbackAvailable = false,
                    )
                }
                showMessage("直连失败，正在切换服务端代理")
                prepareUrl(proxyUrlBuilder(currentUrl))
            }

            FallbackAction.NextItem -> {
                sequence.advance()?.let { next -> switchTo(next, saveCurrent = false) }
            }

            FallbackAction.WebFallback,
            FallbackAction.RetryLiveProxy,
            -> showFailure(error, webFallbackAvailable = true)

            FallbackAction.WaitForUser -> showFailure(error, webFallbackAvailable = false)
        }
    }

    private fun showFailure(error: PlaybackException, webFallbackAvailable: Boolean) {
        val kind = error.toPlaybackErrorKind(mode)
        _state.update {
            it.copy(
                isPlaying = false,
                isBuffering = false,
                controlsVisible = true,
                errorMessage = playbackErrorMessage(kind),
                errorKind = kind,
                webFallbackAvailable = webFallbackAvailable,
            )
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

    private companion object {
        const val SAVE_INTERVAL_MS = 5_000L
    }
}
