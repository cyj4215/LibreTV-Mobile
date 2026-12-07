package com.cyj4215.libretvmobile.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.cyj4215.libretvmobile.data.api.SearchItem
import kotlinx.coroutines.delay

@UnstableApi
@Composable
fun PlayerScreen(
    session: PlaybackSession,
    request: PlaybackRequest,
    onBack: () -> Unit,
    onRotate: () -> Unit,
    onPip: () -> Unit,
    onBrightnessDelta: (Float) -> Unit,
    onVolumeDelta: (Float) -> Unit,
    onWebFallback: () -> Unit,
    onSwitchSource: (SearchItem) -> Unit,
    onRelogin: () -> Unit,
) {
    val state by session.state.collectAsStateWithLifecycle()
    val density = LocalDensity.current
    val systemBars = WindowInsets.systemBars
    val gestureInsets = with(density) {
        PlayerGestureInsets(
            topPx = maxOf(systemBars.getTop(this), 24.dp.roundToPx()).toFloat() + 8.dp.toPx(),
            bottomPx = maxOf(systemBars.getBottom(this), 16.dp.roundToPx()).toFloat(),
            sidePx = 16.dp.toPx(),
        )
    }
    var episodeSheetVisible by remember { mutableStateOf(false) }
    var channelSheetVisible by remember { mutableStateOf(false) }
    var sourceSheetVisible by remember { mutableStateOf(false) }
    BackHandler(onBack = onBack)

    val liveChannels = (request as? PlaybackRequest.Live)?.channels.orEmpty()
    val vodRequest = request as? PlaybackRequest.Vod
    val alternatives = vodRequest?.alternatives.orEmpty()

    LaunchedEffect(state.isPlaying, state.controlsVisible, state.errorMessage) {
        if (state.isPlaying && state.controlsVisible && state.errorMessage == null) {
            delay(3_000)
            session.setControlsVisible(false)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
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
            canSeek = session.canSeek,
            canChangeSpeed = session.canChangeSpeed,
            onTap = session::toggleControls,
            onSeek = session::seekTo,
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
                color = Color.White,
            )
        }

        if (state.controlsVisible) {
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
            PlayerSourceSheet(
                alternatives = alternatives,
                currentSourceName = vodRequest.source.name,
                currentSourceKey = vodRequest.source.key.ifBlank { vodRequest.source.id },
                currentVodId = vodRequest.vodId,
                onSelect = { item ->
                    sourceSheetVisible = false
                    onSwitchSource(item)
                },
                onDismiss = { sourceSheetVisible = false },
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
                hasNext = !state.nextEpisodeDisabled,
                webFallbackAvailable = state.webFallbackAvailable,
            )
            val offersSourceSwitch = !session.isLive &&
                PlaybackRecoveryAction.SWITCH_SOURCE in recoveryActions.all
            Card(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(text = message, color = MaterialTheme.colorScheme.error)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (state.errorKind == PlaybackErrorKind.SESSION) {
                            TextButton(onClick = onRelogin) { Text("重新登录") }
                        } else {
                            TextButton(onClick = session::retryCurrent) { Text("重试") }
                            if (session.isLive) {
                                TextButton(
                                    onClick = { channelSheetVisible = liveChannels.isNotEmpty() },
                                    enabled = liveChannels.isNotEmpty(),
                                ) { Text("换台") }
                            } else {
                                TextButton(
                                    onClick = { session.playIndex(state.episodeIndex + 1) },
                                    enabled = !state.nextEpisodeDisabled,
                                ) { Text("下一集") }
                            }
                        }
                        TextButton(onClick = onBack) {
                            Text(if (session.isLive) "返回直播" else "返回详情")
                        }
                    }
                    if (offersSourceSwitch) {
                        if (alternatives.isNotEmpty()) {
                            TextButton(onClick = { sourceSheetVisible = true }) { Text("换源") }
                        } else {
                            Text(
                                text = "暂无其他来源",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
        }
    }
}

private val PlayerRecoveryActions.all: List<PlaybackRecoveryAction>
    get() = listOfNotNull(primary, secondary) + more
