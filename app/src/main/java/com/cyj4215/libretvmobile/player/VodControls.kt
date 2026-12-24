package com.cyj4215.libretvmobile.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
fun VodControls(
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
    PlayerControls(
        state = state,
        onBack = onBack,
        onTogglePlay = onTogglePlay,
        onSeek = onSeek,
        onPrevious = onPrevious,
        onNext = onNext,
        onOpenEpisodes = onOpenEpisodes,
        onSpeed = onSpeed,
        onAspect = onAspect,
        onRotate = onRotate,
        onPip = onPip,
        onWebFallback = onWebFallback,
        onMenuExpandedChange = onMenuExpandedChange,
        sourceName = sourceName,
        onOpenSources = onOpenSources,
        modifier = modifier,
    )
}
