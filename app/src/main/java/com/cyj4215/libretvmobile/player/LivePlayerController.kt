package com.cyj4215.libretvmobile.player

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import com.cyj4215.libretvmobile.data.api.LiveChannel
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
class LivePlayerController(
    context: Context,
    private val request: PlaybackRequest.Live,
    dataSourceFactory: DataSource.Factory,
    private val proxyUrlBuilder: (String) -> String,
    private val mediaProbe: HttpMediaProbe? = null,
    private val onChannelSelected: (LiveChannel) -> Unit = {},
) : PlaybackSession {
    override val mode: PlaybackMode = PlaybackMode.LIVE
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val sequence = PlaybackSequence(
        episodeCount = request.channels.size,
        currentIndex = request.initialIndex,
    )
    private val initialChannel = request.channels[request.initialIndex]
    private val _state = MutableStateFlow(
        PlayerUiState(
            title = request.title.ifBlank { initialChannel.name },
            episodeIndex = request.initialIndex,
            episodeCount = request.channels.size,
            isPlaying = false,
            isBuffering = true,
            positionMs = 0,
            durationMs = 0,
            bufferedMs = 0,
            speed = 1f,
            aspectMode = AspectMode.FIT,
            controlsVisible = true,
            errorMessage = null,
            currentProgram = request.epg?.current?.title,
            nextProgram = request.epg?.next?.title,
        ),
    )
    override val state: StateFlow<PlayerUiState> = _state.asStateFlow()
    override var currentUrl: String = initialChannel.url
        private set
    override val episodes: List<String> get() = request.channels.map { it.url }

    override val player: ExoPlayer = createPlayer(
        context = context,
        dataSourceFactory = dataSourceFactory,
        loadControl = LiveLoadControlPolicy.create(),
    )

    private var released = false
    private var proxyAttempted = false
    private var endedHandled = false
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
                    Player.STATE_READY -> Unit
                    Player.STATE_ENDED -> handleEnded()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                handlePlaybackError(error)
            }
        })
        player.setHandleAudioBecomingNoisy(true)
        scope.launch {
            while (isActive) {
                updateProgress()
                delay(500)
            }
        }
        prepareUrl(currentUrl)
    }

    override fun togglePlayPause() {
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

    override fun seekTo(positionMs: Long) = Unit

    override fun seekBy(deltaMs: Long) = Unit

    override fun playIndex(index: Int) {
        switchTo(index)
    }

    override fun setSpeed(speed: Float) = Unit

    override fun beginTemporarySpeed() = Unit

    override fun endTemporarySpeed() = Unit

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

    override fun retryCurrent() {
        retryCurrent(forceProxy = false)
    }

    override fun retryWithProxy() {
        retryCurrent(forceProxy = true)
    }

    private fun retryCurrent(forceProxy: Boolean) {
        val preparation = preparePlaybackRetry(currentUrl, forceProxy, proxyUrlBuilder)
        proxyAttempted = preparation.proxyAttempted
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
        if (forceProxy) showMessage("正在切换直播代理")
        prepareUrl(preparation.url)
    }

    override fun release() {
        if (released) return
        released = true
        prepareJob?.cancel()
        scope.cancel()
        player.release()
    }

    private fun switchTo(index: Int) {
        if (index !in request.channels.indices) return
        sequence.currentIndex = index
        currentUrl = request.channels[index].url
        onChannelSelected(request.channels[index])
        proxyAttempted = false
        endedHandled = false
        progressiveFallbackTried = false
        _state.update {
            it.copy(
                title = request.channels[index].name,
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
                currentProgram = null,
                nextProgram = null,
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

    private fun handleEnded() {
        if (endedHandled) return
        endedHandled = true
        sequence.advance()?.let { next ->
            switchTo(next)
            return
        }
        _state.update {
            it.copy(
                isPlaying = false,
                isBuffering = false,
                controlsVisible = true,
                errorMessage = playbackErrorMessage(PlaybackErrorKind.LIVE_OFFLINE),
                errorKind = PlaybackErrorKind.LIVE_OFFLINE,
                webFallbackAvailable = false,
            )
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
            FallbackAction.RetryLiveProxy -> {
                proxyAttempted = true
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = true,
                        errorMessage = null,
                        errorKind = null,
                        webFallbackAvailable = false,
                    )
                }
                showMessage("直连失败，正在切换直播代理")
                prepareUrl(proxyUrlBuilder(currentUrl))
            }

            FallbackAction.NextItem -> {
                sequence.advance()?.let(::switchTo)
            }

            FallbackAction.WebFallback,
            FallbackAction.RetryProxy,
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

    private fun showMessage(value: String) {
        _state.update { it.copy(message = value) }
        scope.launch {
            delay(2_500)
            if (_state.value.message == value) _state.update { it.copy(message = null) }
        }
    }
}
