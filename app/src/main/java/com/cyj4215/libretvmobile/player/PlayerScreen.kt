package com.cyj4215.libretvmobile.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay

@UnstableApi
@Composable
fun PlayerScreen(
    controller: PlayerController,
    onBack: () -> Unit,
    onRotate: () -> Unit,
    onPip: () -> Unit,
    onBrightnessDelta: (Float) -> Unit,
    onVolumeDelta: (Float) -> Unit,
) {
    val state by controller.state.collectAsStateWithLifecycle()
    var episodeSheetVisible by remember { mutableStateOf(false) }
    BackHandler(onBack = onBack)

    LaunchedEffect(state.isPlaying, state.controlsVisible, state.errorMessage) {
        if (state.isPlaying && state.controlsVisible && state.errorMessage == null) {
            delay(3_000)
            controller.setControlsVisible(false)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                PlayerView(context).apply {
                    player = controller.player
                    useController = false
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    keepScreenOn = true
                    setBackgroundColor(android.graphics.Color.BLACK)
                }
            },
            update = { view ->
                view.player = controller.player
                view.resizeMode = when (state.aspectMode) {
                    AspectMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                    AspectMode.CROP -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    AspectMode.STRETCH -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                }
            },
        )

        PlayerGestureOverlay(
            state = state,
            onTap = controller::toggleControls,
            onSeek = controller::seekTo,
            onVerticalChange = { target, delta ->
                when (target) {
                    VerticalGestureTarget.BRIGHTNESS -> onBrightnessDelta(delta)
                    VerticalGestureTarget.VOLUME -> onVolumeDelta(delta)
                }
            },
            onLongPressStart = controller::beginTemporarySpeed,
            onLongPressEnd = controller::endTemporarySpeed,
        )

        if (state.isBuffering && state.errorMessage == null) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = Color.White,
            )
        }

        if (state.controlsVisible) {
            PlayerControls(
                state = state,
                onBack = onBack,
                onTogglePlay = controller::togglePlayPause,
                onSeek = controller::seekTo,
                onPrevious = { controller.playIndex(state.episodeIndex - 1) },
                onNext = { controller.playIndex(state.episodeIndex + 1) },
                onOpenEpisodes = { episodeSheetVisible = true },
                onSpeed = controller::setSpeed,
                onAspect = controller::setAspectMode,
                onRotate = onRotate,
                onPip = onPip,
            )
        }

        if (episodeSheetVisible) {
            EpisodeSheet(
                episodeCount = controller.episodes.size,
                currentIndex = state.episodeIndex,
                onSelect = { index ->
                    episodeSheetVisible = false
                    controller.playIndex(index)
                },
                onDismiss = { episodeSheetVisible = false },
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
                        TextButton(onClick = controller::retryCurrent) { Text("重试") }
                        TextButton(
                            onClick = { controller.playIndex(state.episodeIndex + 1) },
                            enabled = !state.nextEpisodeDisabled,
                        ) { Text("下一集") }
                        TextButton(onClick = onBack) { Text("返回详情") }
                    }
                }
            }
        }
    }
}
