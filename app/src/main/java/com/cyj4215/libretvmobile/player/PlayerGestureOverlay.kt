package com.cyj4215.libretvmobile.player

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun PlayerGestureOverlay(
    state: PlayerUiState,
    isLive: Boolean,
    insets: PlayerGestureInsets,
    onTap: () -> Unit,
    onSeek: (Long) -> Unit,
    onPlayPause: () -> Unit,
    onVerticalChange: (VerticalGestureTarget, Float) -> Unit,
    onLongPressStart: () -> Unit,
    onLongPressEnd: () -> Unit,
    canSeek: Boolean = true,
    canChangeSpeed: Boolean = true,
) {
    var hint by remember { mutableStateOf<String?>(null) }
    var hintJob by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val latestState = rememberUpdatedState(state)
    val latestOnTap by rememberUpdatedState(onTap)
    val latestOnSeek by rememberUpdatedState(onSeek)
    val latestOnPlayPause by rememberUpdatedState(onPlayPause)
    val latestOnVerticalChange by rememberUpdatedState(onVerticalChange)
    val latestOnLongPressStart by rememberUpdatedState(onLongPressStart)
    val latestOnLongPressEnd by rememberUpdatedState(onLongPressEnd)
    val resolver = remember { GestureSeekResolver { latestState.value } }
    val hasKnownDuration = state.durationMs > 0

    fun canSeekNow(): Boolean = canSeek && latestState.value.durationMs > 0

    fun showHint(value: String?) {
        hintJob?.cancel()
        hintJob = null
        hint = value
    }

    fun showTransientHint(value: String) {
        showHint(value)
        hintJob = scope.launch {
            delay(700)
            if (hint == value) hint = null
            hintJob = null
        }
    }

    val gestureModifier = if (state.errorMessage == null) {
        Modifier.pointerInput(canSeek, canChangeSpeed, isLive, insets, hasKnownDuration) {
            coroutineScope {
                    var pendingTap: PendingTap? = null
                    var pendingTapJob: Job? = null

                    fun clearPendingTap() {
                        pendingTapJob?.cancel()
                        pendingTapJob = null
                        pendingTap = null
                    }

                    fun flushPendingTap() {
                        if (pendingTap == null) return
                        clearPendingTap()
                        latestOnTap()
                    }

                    fun dispatchDoubleTap(zone: GestureZone) {
                        when (PlayerGesturePolicy.doubleTapAction(zone, canSeekNow(), isLive)) {
                            DoubleTapAction.SEEK_BACK -> {
                                resolver.doubleTap(forward = false)?.let { position ->
                                    latestOnSeek(position)
                                    showTransientHint("快退 10 秒")
                                }
                            }

                            DoubleTapAction.SEEK_FORWARD -> {
                                resolver.doubleTap(forward = true)?.let { position ->
                                    latestOnSeek(position)
                                    showTransientHint("快进 10 秒")
                                }
                            }

                            DoubleTapAction.TOGGLE_PLAY_PAUSE -> latestOnPlayPause()
                            DoubleTapAction.NONE -> Unit
                        }
                    }

                    try {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            if (currentEvent.changes.size > 1) return@awaitEachGesture

                            val width = size.width.toFloat().coerceAtLeast(1f)
                            val height = size.height.toFloat().coerceAtLeast(1f)
                            val zone = PlayerGesturePolicy.zoneFor(
                                x = down.position.x,
                                y = down.position.y,
                                width = width,
                                height = height,
                                insets = insets,
                            )
                            if (zone == GestureZone.SYSTEM_GUARD) return@awaitEachGesture

                            val pending = pendingTap
                            val isSecondTap = pending != null &&
                                pending.zone == zone &&
                                down.uptimeMillis - pending.upTimeMillis in
                                0..viewConfiguration.doubleTapTimeoutMillis
                            if (isSecondTap) {
                                clearPendingTap()
                            } else if (pendingTap != null) {
                                flushPendingTap()
                            }

                            var totalDrag = Offset.Zero
                            var axis = DragAxis.NONE
                            var moved = false
                            var startPositionMs = 0L
                            var previewPositionMs: Long? = null
                            var dragHintActive = false
                            var longPressActive = false
                            var gestureActive = true
                            val verticalTarget = PlayerGesturePolicy.verticalTarget(zone)
                            var longPressJob: Job? = null

                            if (zone == GestureZone.CENTER && canChangeSpeed) {
                                longPressJob = launch {
                                    delay(viewConfiguration.longPressTimeoutMillis)
                                    if (gestureActive && !moved && axis == DragAxis.NONE) {
                                        longPressActive = true
                                        latestOnLongPressStart()
                                        showHint("2x 倍速")
                                    }
                                }
                            }

                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    if (event.changes.size > 1) return@awaitEachGesture

                                    val change = event.changes.firstOrNull { it.id == down.id } ?: continue
                                    if (change.changedToUpIgnoreConsumed()) {
                                        gestureActive = false
                                        longPressJob?.cancel()
                                        when {
                                            longPressActive -> change.consume()

                                            axis == DragAxis.HORIZONTAL && canSeekNow() -> {
                                                previewPositionMs?.let { position ->
                                                    latestOnSeek(position)
                                                    dragHintActive = false
                                                    showHint(null)
                                                    change.consume()
                                                }
                                            }

                                            axis == DragAxis.VERTICAL && verticalTarget != null -> {
                                                dragHintActive = false
                                                showHint(null)
                                                change.consume()
                                            }

                                            axis != DragAxis.NONE -> {
                                                dragHintActive = false
                                                showHint(null)
                                            }

                                            !moved -> {
                                                if (zone == GestureZone.CENTER || canSeekNow()) {
                                                    change.consume()
                                                }
                                                if (isSecondTap) {
                                                    dispatchDoubleTap(zone)
                                                } else {
                                                    val record = PendingTap(zone, change.uptimeMillis)
                                                    pendingTap = record
                                                    pendingTapJob = launch {
                                                        delay(viewConfiguration.doubleTapTimeoutMillis)
                                                        if (pendingTap == record) {
                                                            pendingTap = null
                                                            pendingTapJob = null
                                                            latestOnTap()
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        return@awaitEachGesture
                                    }

                                    if (change.isConsumed) return@awaitEachGesture

                                    val dragAmount = change.position - change.previousPosition
                                    totalDrag += dragAmount

                                    if (longPressActive) {
                                        change.consume()
                                        continue
                                    }

                                    if (axis == DragAxis.NONE) {
                                        val lockedAxis = PlayerGesturePolicy.dragAxis(
                                            deltaX = totalDrag.x,
                                            deltaY = totalDrag.y,
                                            thresholdPx = viewConfiguration.touchSlop,
                                        )
                                        if (lockedAxis != DragAxis.NONE) {
                                            moved = true
                                            longPressJob?.cancel()
                                            axis = lockedAxis
                                            if (lockedAxis == DragAxis.HORIZONTAL) {
                                                startPositionMs = resolver.currentPosition()
                                            }
                                        }
                                    }

                                    when (axis) {
                                        DragAxis.HORIZONTAL -> {
                                            if (canSeekNow()) {
                                                val result = resolver.dragSeek(
                                                    startMs = startPositionMs,
                                                    dragFraction = totalDrag.x / width,
                                                )
                                                if (result != null) {
                                                    previewPositionMs = result.finalPositionMs
                                                    dragHintActive = true
                                                    showHint("跳转 ${formatClock(result.finalPositionMs)}")
                                                    change.consume()
                                                }
                                            }
                                        }

                                        DragAxis.VERTICAL -> {
                                            val target = verticalTarget
                                            if (target != null) {
                                                val deltaFraction = -dragAmount.y / height
                                                if (abs(deltaFraction) > 0.0001f) {
                                                    latestOnVerticalChange(target, deltaFraction)
                                                    val direction = if (deltaFraction > 0) "+" else ""
                                                    dragHintActive = true
                                                    showHint(
                                                        if (target == VerticalGestureTarget.BRIGHTNESS) {
                                                            "亮度 ${direction}${(deltaFraction * 100).roundToInt()}%"
                                                        } else {
                                                            "音量 ${direction}${(deltaFraction * 100).roundToInt()}%"
                                                        },
                                                    )
                                                }
                                                change.consume()
                                            }
                                        }

                                        DragAxis.NONE -> Unit
                                    }
                                }
                            } finally {
                                gestureActive = false
                                longPressJob?.cancel()
                                if (longPressActive) {
                                    longPressActive = false
                                    latestOnLongPressEnd()
                                    showHint(null)
                                }
                                if (dragHintActive) {
                                    dragHintActive = false
                                    showHint(null)
                                }
                            }
                        }
                    } finally {
                        pendingTapJob?.cancel()
                    }
                }
        }
    } else {
        Modifier
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(gestureModifier),
    ) {
        hint?.let {
            Card(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(16.dp),
            ) {
                Text(
                    text = it,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

private data class PendingTap(
    val zone: GestureZone,
    val upTimeMillis: Long,
)
