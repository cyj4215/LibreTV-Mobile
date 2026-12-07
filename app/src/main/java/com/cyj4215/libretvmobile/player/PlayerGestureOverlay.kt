package com.cyj4215.libretvmobile.player

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun PlayerGestureOverlay(
    state: PlayerUiState,
    canSeek: Boolean = true,
    canChangeSpeed: Boolean = true,
    onTap: () -> Unit,
    onSeek: (Long) -> Unit,
    onVerticalChange: (VerticalGestureTarget, Float) -> Unit,
    onLongPressStart: () -> Unit,
    onLongPressEnd: () -> Unit,
) {
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var hint by remember { mutableStateOf<String?>(null) }
    var longPressActive by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val latestState = rememberUpdatedState(state)
    val resolver = remember { GestureSeekResolver { latestState.value } }

    fun showTransientHint(value: String) {
        hint = value
        scope.launch {
            delay(700)
            if (hint == value) hint = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { boxSize = it }
            .pointerInput(canSeek, canChangeSpeed) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { offset ->
                        if (canSeek) {
                            val forward = offset.x >= boxSize.width / 2f
                            onSeek(resolver.doubleTap(forward))
                            showTransientHint(if (forward) "快进 10 秒" else "快退 10 秒")
                        }
                    },
                    onLongPress = {
                        if (canChangeSpeed) {
                            longPressActive = true
                            onLongPressStart()
                            hint = "2x 倍速"
                        }
                    },
                    onPress = {
                        tryAwaitRelease()
                        if (longPressActive) {
                            longPressActive = false
                            onLongPressEnd()
                            hint = null
                        }
                    },
                )
            }
            .pointerInput(canSeek) {
                var totalDrag = Offset.Zero
                var startPositionMs = 0L
                var horizontal: Boolean? = null
                var previewPositionMs: Long? = null

                detectDragGestures(
                    onDragStart = {
                        totalDrag = Offset.Zero
                        startPositionMs = resolver.currentPosition()
                        horizontal = null
                        previewPositionMs = null
                    },
                    onDrag = { change, dragAmount ->
                        totalDrag += dragAmount
                        if (horizontal == null && abs(totalDrag.x) + abs(totalDrag.y) > 8f) {
                            horizontal = abs(totalDrag.x) > abs(totalDrag.y)
                        }
                        if (horizontal == true) {
                            if (canSeek) {
                                val width = boxSize.width.coerceAtLeast(1).toFloat()
                                val result = resolver.dragSeek(
                                    startMs = startPositionMs,
                                    dragFraction = totalDrag.x / width,
                                )
                                previewPositionMs = result.finalPositionMs
                                hint = "跳转 ${formatClock(result.finalPositionMs)}"
                            }
                        } else if (horizontal == false) {
                            val target = verticalGestureTarget(
                                x = change.position.x,
                                width = boxSize.width.coerceAtLeast(1).toFloat(),
                            )
                            val height = boxSize.height.coerceAtLeast(1).toFloat()
                            val deltaFraction = -dragAmount.y / height
                            if (abs(deltaFraction) > 0.0001f) {
                                onVerticalChange(target, deltaFraction)
                                val direction = if (deltaFraction > 0) "+" else ""
                                hint = if (target == VerticalGestureTarget.BRIGHTNESS) {
                                    "亮度 ${direction}${(deltaFraction * 100).roundToInt()}%"
                                } else {
                                    "音量 ${direction}${(deltaFraction * 100).roundToInt()}%"
                                }
                            }
                        }
                        change.consume()
                    },
                    onDragEnd = {
                        previewPositionMs?.let(onSeek)
                        previewPositionMs = null
                        hint = null
                    },
                    onDragCancel = {
                        previewPositionMs = null
                        hint = null
                    },
                )
            },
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
