package com.cyj4215.libretvmobile.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.cyj4215.libretvmobile.ui.CinemaPalette
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.SearchItem
import com.cyj4215.libretvmobile.ui.components.SourcePickerSheet
import com.cyj4215.libretvmobile.ui.components.sourceMetaLine
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@UnstableApi
@Composable
fun PlayerScreen(
    session: PlaybackSession,
    request: PlaybackRequest,
    stableInsets: StableSystemBarInsets,
    onBack: () -> Unit,
    onRotate: () -> Unit,
    onPip: () -> Unit,
    onBrightnessDelta: (Float) -> Unit,
    onVolumeDelta: (Float) -> Unit,
    onWebFallback: () -> Unit,
    onSwitchSource: suspend (SearchItem, List<SearchItem>) -> String?,
    onLoadSourceAlternatives: suspend () -> ApiResult<List<SearchItem>>,
    onSwitchEpisode: (Int) -> Unit,
    onRelogin: () -> Unit,
) {
    val state by session.state.collectAsStateWithLifecycle()
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val gestureInsets = calculatePlayerGestureInsets(
        topSystemBarsPx = stableInsets.statusBarTopPx,
        bottomNavigationBarsPx = stableInsets.navigationBarBottomPx,
        density = density.density,
    )
    val liveChannels = (request as? PlaybackRequest.Live)?.channels.orEmpty()
    val vodRequest = request as? PlaybackRequest.Vod
    val initialAlternatives = vodRequest?.alternatives.orEmpty()
    var episodeSheetVisible by remember { mutableStateOf(false) }
    var channelSheetVisible by remember { mutableStateOf(false) }
    var sourceSheetVisible by remember { mutableStateOf(false) }
    var sourceAlternatives by remember(vodRequest) { mutableStateOf(initialAlternatives) }
    var alternativesLoaded by remember(vodRequest) { mutableStateOf(initialAlternatives.isNotEmpty()) }
    var alternativesLoading by remember(vodRequest) { mutableStateOf(false) }
    var alternativesError by remember(vodRequest) { mutableStateOf<String?>(null) }
    var alternativesJob by remember(vodRequest) { mutableStateOf<Job?>(null) }
    var sourceSwitchJob by remember { mutableStateOf<Job?>(null) }
    var pendingSourceKey by remember { mutableStateOf<String?>(null) }
    var pendingSourceVodId by remember { mutableStateOf<String?>(null) }
    var sourceSwitchError by remember { mutableStateOf<String?>(null) }
    BackHandler(onBack = onBack)

    val currentSourceName = vodRequest?.source?.name?.takeIf { it.isNotBlank() }
        ?: vodRequest?.currentItem?.sourceName.orEmpty()
    val currentSourceKey = vodRequest?.currentItem?.sourceKey?.takeIf { it.isNotBlank() }
        ?: vodRequest?.source?.key?.takeIf { it.isNotBlank() }
        ?: vodRequest?.source?.id.orEmpty()
    val currentSourceMeta = vodRequest?.currentItem?.let(::sourceMetaLine).orEmpty()
    val loadSourceAlternatives: () -> Unit = {
        if (alternativesJob?.isActive != true) {
            alternativesError = null
            alternativesLoading = true
            alternativesJob = scope.launch {
                when (val result = onLoadSourceAlternatives()) {
                    is ApiResult.Success -> {
                        sourceAlternatives = result.value
                        alternativesLoaded = true
                        alternativesLoading = false
                    }
                    is ApiResult.HttpFailure -> {
                        alternativesError = result.message.ifBlank { "查找其他来源失败" }
                        alternativesLoading = false
                    }
                    is ApiResult.NetworkFailure -> {
                        alternativesError = result.message.ifBlank { "网络不可用，无法查找其他来源" }
                        alternativesLoading = false
                    }
                    is ApiResult.ParseFailure -> {
                        alternativesError = result.message.ifBlank { "查找其他来源失败" }
                        alternativesLoading = false
                    }
                }
            }
        }
    }
    val openSourceSheet: () -> Unit = {
        sourceSwitchError = null
        session.setControlsVisible(true)
        sourceSheetVisible = true
        if (!alternativesLoaded && !alternativesLoading) {
            loadSourceAlternatives()
        }
    }
    val dismissSourceSheet: () -> Unit = {
        sourceSwitchJob?.cancel()
        sourceSwitchJob = null
        alternativesJob?.cancel()
        alternativesJob = null
        alternativesLoading = false
        alternativesError = null
        pendingSourceKey = null
        pendingSourceVodId = null
        sourceSwitchError = null
        sourceSheetVisible = false
    }
    val selectSource: (SearchItem) -> Unit = { item ->
        sourceSwitchError = null
        pendingSourceKey = item.sourceKey
        pendingSourceVodId = item.vodId
        sourceSwitchJob?.cancel()
        sourceSwitchJob = scope.launch {
            val message = onSwitchSource(item, sourceAlternatives)
            if (message != null) {
                pendingSourceKey = null
                pendingSourceVodId = null
                sourceSwitchError = message
            }
        }
    }
    val onSwitchChannel = {
        if (liveChannels.isNotEmpty()) channelSheetVisible = true
    }

    LaunchedEffect(
        state.isPlaying,
        state.controlsVisible,
        state.errorMessage,
        state.controlsInteractionHeld,
    ) {
        if (shouldAutoHideControls(state)) {
            delay(3_000)
            session.setControlsVisible(false)
        }
    }
    LaunchedEffect(sourceSheetVisible) {
        session.setControlsInteraction(sourceSheetVisible)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(CinemaPalette.Scrim),
    ) {
        val fixedRatio = state.aspectMode.viewportRatio()
        val viewportModifier = if (fixedRatio == null) {
            Modifier.fillMaxSize()
        } else {
            val viewportWidth = minOf(maxWidth.value, maxHeight.value * fixedRatio)
            val viewportHeight = viewportWidth / fixedRatio
            Modifier.size(viewportWidth.dp, viewportHeight.dp)
        }

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            AndroidView(
                modifier = viewportModifier,
                factory = { context ->
                    PlayerView(context).apply {
                        player = session.player
                        useController = false
                        setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                        keepScreenOn = true
                        setBackgroundColor(android.graphics.Color.BLACK)
                    }
                },
                update = { view ->
                    view.player = session.player
                    view.resizeMode = when (state.aspectMode) {
                        AspectMode.FIT,
                        AspectMode.ORIGINAL,
                        AspectMode.RATIO_16_9,
                        AspectMode.RATIO_4_3,
                        AspectMode.RATIO_21_9,
                        -> AspectRatioFrameLayout.RESIZE_MODE_FIT

                        AspectMode.CROP -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        AspectMode.STRETCH -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                    }
                },
            )
        }

        PlayerGestureOverlay(
            state = state,
            isLive = session.isLive,
            insets = gestureInsets,
            canSeek = session.canSeek && state.durationMs > 0,
            canChangeSpeed = session.canChangeSpeed,
            onTap = session::toggleControls,
            onSeek = { position -> if (state.durationMs > 0) session.seekTo(position) },
            onPlayPause = session::togglePlayPause,
            onVerticalChange = { target, delta ->
                when (target) {
                    VerticalGestureTarget.BRIGHTNESS -> onBrightnessDelta(delta)
                    VerticalGestureTarget.VOLUME -> onVolumeDelta(delta)
                }
            },
            onLongPressStart = session::beginTemporarySpeed,
            onLongPressEnd = session::endTemporarySpeed,
        )

        if (state.isBuffering && state.errorMessage == null) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = CinemaPalette.OnScrim,
            )
        }

        AnimatedVisibility(
            visible = state.controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            if (session.isLive) {
                LiveControls(
                    state = state,
                    onBack = onBack,
                    onTogglePlay = session::togglePlayPause,
                    onOpenChannels = {
                        if (liveChannels.isNotEmpty()) channelSheetVisible = true
                    },
                    onAspect = session::setAspectMode,
                    onRotate = onRotate,
                    onPip = onPip,
                    onWebFallback = onWebFallback,
                    onMenuExpandedChange = session::setControlsInteraction,
                )
            } else {
                VodControls(
                    state = state,
                    onBack = onBack,
                    onTogglePlay = session::togglePlayPause,
                    onSeek = session::seekTo,
                    onPrevious = { session.playIndex(state.episodeIndex - 1) },
                    onNext = { session.playIndex(state.episodeIndex + 1) },
                    onOpenEpisodes = { episodeSheetVisible = true },
                    onSpeed = session::setSpeed,
                    onAspect = session::setAspectMode,
                    onRotate = onRotate,
                    onPip = onPip,
                    onWebFallback = onWebFallback,
                    onMenuExpandedChange = session::setControlsInteraction,
                    sourceName = currentSourceName,
                    onOpenSources = if (vodRequest != null) openSourceSheet else null,
                )
            }
        }

        if (episodeSheetVisible) {
            EpisodeSheet(
                episodeCount = session.episodes.size,
                currentIndex = state.episodeIndex,
                onSelect = { index ->
                    episodeSheetVisible = false
                    session.playIndex(index)
                },
                onDismiss = { episodeSheetVisible = false },
            )
        }

        if (channelSheetVisible && liveChannels.isNotEmpty()) {
            LiveChannelSheet(
                channels = liveChannels,
                currentIndex = state.episodeIndex,
                onSelect = { index ->
                    channelSheetVisible = false
                    session.playIndex(index)
                },
                onDismiss = { channelSheetVisible = false },
            )
        }

        if (sourceSheetVisible && vodRequest != null) {
            SourcePickerSheet(
                filmTitle = vodRequest.title.ifBlank { vodRequest.currentItem?.name.orEmpty() },
                currentSourceName = currentSourceName,
                currentSourceMeta = currentSourceMeta,
                currentSourceKey = currentSourceKey,
                currentVodId = vodRequest.vodId,
                currentEpisodeLabel = "第 ${state.episodeIndex + 1}/${state.episodeCount} 集",
                alternatives = sourceAlternatives,
                alternativesLoading = alternativesLoading,
                alternativesError = alternativesError,
                onRetryAlternatives = loadSourceAlternatives,
                pendingSourceKey = pendingSourceKey,
                pendingSourceVodId = pendingSourceVodId,
                errorMessage = sourceSwitchError,
                note = "换源后保持当前选集，从本集开头播放；新来源集数不足时回到第 1 集。",
                onSelect = selectSource,
                onDismiss = dismissSourceSheet,
            )
        }

        state.message?.let { message ->
            Card(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 72.dp, start = 24.dp, end = 24.dp),
            ) {
                Text(
                    text = message,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        state.errorMessage?.let { message ->
            val recoveryActions = PlayerRecoveryActionPolicy.actions(
                errorKind = state.errorKind,
                isLive = session.isLive,
                hasNextEpisode = !state.nextEpisodeDisabled,
                hasSourceAlternative = !session.isLive,
                hasLiveChannel = session.isLive && liveChannels.isNotEmpty(),
                webFallbackAvailable = state.webFallbackAvailable,
                reloginAvailable = true,
            )
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
            ) {
                PlayerErrorCard(
                    message = message,
                    actions = recoveryActions,
                    onAction = { action ->
                        when (action) {
                            PlaybackRecoveryAction.RETRY -> session.retryCurrent()
                            PlaybackRecoveryAction.RETRY_PROXY -> session.retryWithProxy()

                            PlaybackRecoveryAction.SWITCH_SOURCE -> {
                                if (!session.isLive) {
                                    openSourceSheet()
                                }
                            }

                            PlaybackRecoveryAction.SWITCH_EPISODE -> {
                                if (!state.nextEpisodeDisabled) {
                                    onSwitchEpisode(state.episodeIndex + 1)
                                }
                            }

                            PlaybackRecoveryAction.SWITCH_CHANNEL -> {
                                if (session.isLive) onSwitchChannel()
                            }

                            PlaybackRecoveryAction.RELOGIN -> onRelogin()
                            PlaybackRecoveryAction.WEB_FALLBACK -> onWebFallback()
                            PlaybackRecoveryAction.BACK -> onBack()
                        }
                    },
                )
            }
        }
    }
}
