package com.cyj4215.libretvmobile.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cyj4215.libretvmobile.ui.CinemaPalette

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
    val playLabel = if (state.isPlaying) "暂停" else "播放"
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
                .padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = onBack,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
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
                state.qualityLabel?.let { quality ->
                    Text(
                        text = quality,
                        color = CinemaPalette.OnScrimSecondary,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
            Text(
                text = "直播",
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(CinemaPalette.OnScrimControl)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                color = CinemaPalette.OnScrim,
                style = MaterialTheme.typography.labelSmall,
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.Center)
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
                .padding(top = 28.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            state.currentProgram?.let { program ->
                Text(
                    text = "正在播出 · $program",
                    modifier = Modifier.padding(horizontal = 10.dp),
                    color = CinemaPalette.OnScrim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            state.nextProgram?.let { program ->
                Text(
                    text = "接下来 · $program",
                    modifier = Modifier.padding(horizontal = 10.dp),
                    color = CinemaPalette.OnScrimSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                TextButton(
                    onClick = onOpenChannels,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                ) { Text("换台", color = CinemaPalette.OnScrim) }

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
