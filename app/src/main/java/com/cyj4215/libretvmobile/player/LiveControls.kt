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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun LiveControls(
    state: PlayerUiState,
    onBack: () -> Unit,
    onTogglePlay: () -> Unit,
    onOpenChannels: () -> Unit,
    onAspect: (AspectMode) -> Unit,
    onRotate: () -> Unit,
    onPip: () -> Unit,
    onWebFallback: () -> Unit,
    onMenuExpandedChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var aspectMenuVisible by remember { mutableStateOf(false) }
    var moreMenuVisible by remember { mutableStateOf(false) }
    val anyMenuOpen = aspectMenuVisible || moreMenuVisible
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
            Text(
                text = state.title,
                modifier = Modifier.weight(1f),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium,
            )
            state.qualityLabel?.let { quality ->
                Text(
                    text = quality,
                    color = Color(0xCCFFFFFF),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xAA000000), MaterialTheme.shapes.medium)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                IconButton(onClick = onTogglePlay) {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (state.isPlaying) "暂停" else "播放",
                        tint = Color.White,
                    )
                }
                Text(
                    text = "直播",
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            state.currentProgram?.let { program ->
                Text(
                    text = "正在播出 · $program",
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            state.nextProgram?.let { program ->
                Text(
                    text = "接下来 · $program",
                    color = Color(0xCCFFFFFF),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                TextButton(onClick = onOpenChannels) { Text("换台") }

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
