package com.cyj4215.libretvmobile.player

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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

    LaunchedEffect(state.progressFraction, scrubbing) {
        if (!scrubbing) scrubValue = state.progressFraction
    }
    LaunchedEffect(anyMenuOpen) {
        onMenuExpandedChange(anyMenuOpen)
    }
    DisposableEffect(Unit) {
        onDispose { onMenuExpandedChange(false) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .padding(12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xA6000000), MaterialTheme.shapes.medium)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack) { Text("返回", color = Color.White) }
            Column(
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = state.title,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium,
                )
                if (topBarSubtitle.isNotBlank()) {
                    Text(
                        text = topBarSubtitle,
                        color = Color(0xCCFFFFFF),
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
                ) {
                    Text("换源", color = Color.White)
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xAA000000), MaterialTheme.shapes.medium)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            LinearProgressIndicator(
                progress = { state.bufferedFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = Color(0x66FFFFFF),
                trackColor = Color(0x22FFFFFF),
            )
            Slider(
                value = if (scrubbing) scrubValue else state.progressFraction,
                modifier = Modifier.semantics { contentDescription = "播放进度" },
                onValueChange = {
                    scrubbing = true
                    scrubValue = it
                },
                onValueChangeFinished = {
                    if (state.durationMs > 0) onSeek((scrubValue * state.durationMs).toLong())
                    scrubbing = false
                },
                enabled = state.durationMs > 0,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val shownPosition = if (scrubbing) (scrubValue * state.durationMs).toLong() else state.positionMs
                Text(text = formatClock(shownPosition), color = Color.White, style = MaterialTheme.typography.bodySmall)
                Text(text = formatClock(state.durationMs), color = Color.White, style = MaterialTheme.typography.bodySmall)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                IconButton(onClick = onTogglePlay) {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (state.isPlaying) "暂停" else "播放",
                        tint = Color.White,
                    )
                }
                TextButton(onClick = onPrevious, enabled = state.episodeIndex > 0) { Text("上集") }
                TextButton(onClick = onNext, enabled = !state.nextEpisodeDisabled) { Text("下集") }
                TextButton(onClick = onOpenEpisodes) {
                    Text("选集 ${state.episodeIndex + 1}/${state.episodeCount}")
                }

                Box {
                    TextButton(onClick = { speedMenuVisible = true }) {
                        Text(formatSpeed(state.speed))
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
                    TextButton(onClick = { aspectMenuVisible = true }) {
                        Text(aspectLabel(state.aspectMode))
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
                    TextButton(onClick = { moreMenuVisible = true }) { Text("更多") }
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
