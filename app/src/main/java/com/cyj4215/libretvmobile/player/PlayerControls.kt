package com.cyj4215.libretvmobile.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cyj4215.libretvmobile.ui.CinemaPalette
import java.util.Locale

@Composable
fun PlayerControls(
    state: PlayerUiState,
    onBack: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onOpenEpisodes: () -> Unit,
    onSpeed: (Float) -> Unit,
    onAspect: (AspectMode) -> Unit,
    onRotate: () -> Unit,
    onPip: () -> Unit,
    onWebFallback: () -> Unit,
    modifier: Modifier = Modifier,
    onMenuExpandedChange: (Boolean) -> Unit = {},
    sourceName: String? = null,
    onOpenSources: (() -> Unit)? = null,
) {
    var speedMenuVisible by remember { mutableStateOf(false) }
    var aspectMenuVisible by remember { mutableStateOf(false) }
    var moreMenuVisible by remember { mutableStateOf(false) }
    var scrubbing by remember { mutableStateOf(false) }
    var scrubValue by remember { mutableFloatStateOf(state.progressFraction) }
    val anyMenuOpen = speedMenuVisible || aspectMenuVisible || moreMenuVisible
    val topBarSubtitle = listOfNotNull(
        sourceName?.trim()?.takeIf(String::isNotEmpty),
        state.qualityLabel?.trim()?.takeIf(String::isNotEmpty),
    ).joinToString(" · ")
    val playLabel = if (state.isPlaying) "暂停" else "播放"

    LaunchedEffect(state.progressFraction, scrubbing) {
        if (!scrubbing) scrubValue = state.progressFraction
    }
    LaunchedEffect(anyMenuOpen) {
        onMenuExpandedChange(anyMenuOpen)
    }
    DisposableEffect(Unit) {
        onDispose { onMenuExpandedChange(false) }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Transparent),
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        0.0f to CinemaPalette.PlayerScrimTop,
                        0.55f to CinemaPalette.PlayerScrimMid,
                        1.0f to Color.Transparent,
                    ),
                )
                .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = onBack,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            ) { Text("返回", color = CinemaPalette.OnScrim) }
            Column(
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = state.title,
                    color = CinemaPalette.OnScrim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium,
                )
                if (topBarSubtitle.isNotBlank()) {
                    Text(
                        text = topBarSubtitle,
                        color = CinemaPalette.OnScrimSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
            if (onOpenSources != null) {
                TextButton(
                    onClick = onOpenSources,
                    modifier = Modifier.semantics { contentDescription = "切换播放来源" },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text("换源", color = CinemaPalette.OnScrim)
                }
            }
        }

        Row(
            modifier = Modifier.align(Alignment.Center),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            IconButton(
                onClick = onPrevious,
                enabled = state.episodeIndex > 0,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.SkipPrevious,
                    contentDescription = "上一集",
                    tint = if (state.episodeIndex > 0) CinemaPalette.OnScrim else CinemaPalette.OnScrimDisabled,
                    modifier = Modifier.size(32.dp),
                )
            }
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(CinemaPalette.OnScrimControl)
                    .border(1.dp, CinemaPalette.OnScrimControlOutline, CircleShape)
                    .clickable(
                        onClickLabel = playLabel,
                        role = Role.Button,
                        onClick = onTogglePlay,
                    )
                    .semantics { contentDescription = playLabel },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = CinemaPalette.OnScrim,
                    modifier = Modifier.size(34.dp),
                )
            }
            IconButton(
                onClick = onNext,
                enabled = !state.nextEpisodeDisabled,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.SkipNext,
                    contentDescription = "下一集",
                    tint = if (!state.nextEpisodeDisabled) {
                        CinemaPalette.OnScrim
                    } else {
                        CinemaPalette.OnScrimDisabled
                    },
                    modifier = Modifier.size(32.dp),
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.28f to CinemaPalette.PlayerScrimSoft,
                        1.0f to CinemaPalette.ScrimBottom,
                    ),
                )
                .padding(horizontal = 12.dp)
                .padding(top = 24.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            PlayerSeekBar(
                progress = if (scrubbing) scrubValue else state.progressFraction,
                buffered = state.bufferedFraction,
                enabled = state.durationMs > 0,
                onScrubStart = { scrubbing = true },
                onScrub = {
                    scrubbing = true
                    scrubValue = it
                },
                onScrubFinished = { value ->
                    if (state.durationMs > 0) onSeek((value * state.durationMs).toLong())
                    scrubbing = false
                },
                onScrubCanceled = { scrubbing = false },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val shownPosition = if (scrubbing) (scrubValue * state.durationMs).toLong() else state.positionMs
                Text(
                    text = formatClock(shownPosition),
                    color = CinemaPalette.OnScrim,
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                )
                Text(
                    text = formatClock(state.durationMs),
                    color = CinemaPalette.OnScrim,
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                TextButton(
                    onClick = onOpenEpisodes,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    Text("选集 ${state.episodeIndex + 1}/${state.episodeCount}", color = CinemaPalette.OnScrim)
                }
                Spacer(modifier = Modifier.weight(1f))

                Box {
                    TextButton(
                        onClick = { speedMenuVisible = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Text(formatSpeed(state.speed), color = CinemaPalette.OnScrim)
                    }
                    DropdownMenu(
                        expanded = speedMenuVisible,
                        onDismissRequest = { speedMenuVisible = false },
                    ) {
                        PlayerControlOptions.speeds.forEach { speed ->
                            DropdownMenuItem(
                                text = { Text(formatSpeed(speed)) },
                                onClick = {
                                    speedMenuVisible = false
                                    onSpeed(speed)
                                },
                            )
                        }
                    }
                }

                Box {
                    TextButton(
                        onClick = { aspectMenuVisible = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Text(aspectLabel(state.aspectMode), color = CinemaPalette.OnScrim)
                    }
                    DropdownMenu(
                        expanded = aspectMenuVisible,
                        onDismissRequest = { aspectMenuVisible = false },
                    ) {
                        AspectMode.entries.forEach { mode ->
                            DropdownMenuItem(
                                text = { Text(aspectLabel(mode)) },
                                onClick = {
                                    aspectMenuVisible = false
                                    onAspect(mode)
                                },
                            )
                        }
                    }
                }

                Box {
                    TextButton(
                        onClick = { moreMenuVisible = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Text("更多", color = CinemaPalette.OnScrim)
                    }
                    DropdownMenu(
                        expanded = moreMenuVisible,
                        onDismissRequest = { moreMenuVisible = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("旋转") },
                            onClick = {
                                moreMenuVisible = false
                                onRotate()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("小窗") },
                            onClick = {
                                moreMenuVisible = false
                                onPip()
                            },
                        )
                        if (state.webFallbackAvailable) {
                            DropdownMenuItem(
                                text = { Text("网页兼容播放") },
                                onClick = {
                                    moreMenuVisible = false
                                    onWebFallback()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Continuous seek track with buffered, played and thumb layers. Uses a 48dp touch band so
 * the thin visual track stays easy to scrub on a phone while keeping Material semantics.
 */
@Composable
private fun PlayerSeekBar(
    progress: Float,
    buffered: Float,
    enabled: Boolean,
    onScrubStart: () -> Unit,
    onScrub: (Float) -> Unit,
    onScrubFinished: (Float) -> Unit,
    onScrubCanceled: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val edgePaddingPx = with(density) { 10.dp.toPx() }
    val trackHeightPx = with(density) { 4.dp.toPx() }
    val thumbRadiusPx = with(density) { 7.dp.toPx() }
    var widthPx by remember { mutableFloatStateOf(0f) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val currentOnScrubStart by rememberUpdatedState(onScrubStart)
    val currentOnScrub by rememberUpdatedState(onScrub)
    val currentOnScrubFinished by rememberUpdatedState(onScrubFinished)
    val currentOnScrubCanceled by rememberUpdatedState(onScrubCanceled)
    val shownProgress = (dragFraction ?: progress).coerceIn(0f, 1f)
    val shownBuffered = buffered.coerceIn(0f, 1f).coerceAtLeast(shownProgress)
    val usableWidth = (widthPx - edgePaddingPx * 2f).coerceAtLeast(1f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .onSizeChanged { widthPx = it.width.toFloat() }
            .semantics {
                contentDescription = "播放进度"
                if (enabled) {
                    progressBarRangeInfo = ProgressBarRangeInfo(shownProgress, 0f..1f)
                    setProgress { target ->
                        currentOnScrubFinished(target.coerceIn(0f, 1f))
                        true
                    }
                } else {
                    disabled()
                }
            }
            .pointerInput(enabled, widthPx) {
                if (!enabled) return@pointerInput
                val fractionAt: (Float) -> Float = { x ->
                    ((x - edgePaddingPx) / usableWidth).coerceIn(0f, 1f)
                }
                detectTapGestures { offset ->
                    val fraction = fractionAt(offset.x)
                    currentOnScrub(fraction)
                    currentOnScrubFinished(fraction)
                }
            }
            .pointerInput(enabled, widthPx) {
                if (!enabled) return@pointerInput
                val fractionAt: (Float) -> Float = { x ->
                    ((x - edgePaddingPx) / usableWidth).coerceIn(0f, 1f)
                }
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        val fraction = fractionAt(offset.x)
                        dragFraction = fraction
                        currentOnScrubStart()
                        currentOnScrub(fraction)
                    },
                    onDragEnd = {
                        val fraction = dragFraction ?: shownProgress
                        dragFraction = null
                        currentOnScrubFinished(fraction)
                    },
                    onDragCancel = {
                        dragFraction = null
                        currentOnScrubCanceled()
                    },
                    onHorizontalDrag = { change, _ ->
                        val fraction = fractionAt(change.position.x)
                        dragFraction = fraction
                        currentOnScrub(fraction)
                    },
                )
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val centerY = size.height / 2f
            val trackTop = centerY - trackHeightPx / 2f
            val corner = CornerRadius(trackHeightPx / 2f, trackHeightPx / 2f)
            val usable = (size.width - edgePaddingPx * 2f).coerceAtLeast(1f)
            drawRoundRect(
                color = CinemaPalette.TrackBase,
                topLeft = Offset(edgePaddingPx, trackTop),
                size = Size(usable, trackHeightPx),
                cornerRadius = corner,
            )
            val bufferedWidth = usable * shownBuffered
            if (bufferedWidth > 0f) {
                drawRoundRect(
                    color = CinemaPalette.TrackBuffered,
                    topLeft = Offset(edgePaddingPx, trackTop),
                    size = Size(bufferedWidth, trackHeightPx),
                    cornerRadius = corner,
                )
            }
            val activeWidth = usable * shownProgress
            if (activeWidth > 0f) {
                drawRoundRect(
                    color = CinemaPalette.OnScrim,
                    topLeft = Offset(edgePaddingPx, trackTop),
                    size = Size(activeWidth, trackHeightPx),
                    cornerRadius = corner,
                )
            }
            drawCircle(
                color = CinemaPalette.OnScrim,
                radius = thumbRadiusPx,
                center = Offset(edgePaddingPx + activeWidth, centerY),
            )
        }
    }
}

private fun formatSpeed(speed: Float): String = String.format(Locale.ROOT, "%.2fx", speed)
    .trimEnd('0')
    .trimEnd('.')

internal fun aspectLabel(mode: AspectMode): String = when (mode) {
    AspectMode.FIT -> "适应"
    AspectMode.CROP -> "裁切"
    AspectMode.STRETCH -> "拉伸"
    AspectMode.RATIO_16_9 -> "16:9"
    AspectMode.RATIO_4_3 -> "4:3"
    AspectMode.RATIO_21_9 -> "21:9"
    AspectMode.ORIGINAL -> "原始比例"
}
