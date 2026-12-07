package com.cyj4215.libretvmobile.player

data class DragResult(
    val finalPositionMs: Long,
    val deltaMs: Long,
)

class GestureSeekResolver(
    private val stateProvider: () -> PlayerUiState,
) {
    fun currentPosition(): Long = stateProvider().positionMs

    fun doubleTap(forward: Boolean): Long? {
        val current = stateProvider()
        if (current.durationMs <= 0) return null
        val delta = if (forward) 10_000L else -10_000L
        return SeekGestureMath.doubleTapSeek(current.positionMs, delta, current.durationMs)
    }

    fun dragSeek(startMs: Long, dragFraction: Float): DragResult? {
        val current = stateProvider()
        if (current.durationMs <= 0) return null
        return SeekGestureMath.dragSeek(startMs, dragFraction, current.durationMs)
    }
}

object SeekGestureMath {
    fun dragSeek(startMs: Long, dragFraction: Float, durationMs: Long): DragResult {
        if (durationMs <= 0) return DragResult(0, 0)
        val deltaMs = (durationMs * dragFraction).toLong()
        val finalPosition = (startMs + deltaMs).coerceIn(0, durationMs)
        return DragResult(
            finalPositionMs = finalPosition,
            deltaMs = finalPosition - startMs.coerceIn(0, durationMs),
        )
    }

    fun doubleTapSeek(positionMs: Long, deltaMs: Long, durationMs: Long): Long {
        if (durationMs <= 0) return 0
        return (positionMs + deltaMs).coerceIn(0, durationMs)
    }
}

enum class VerticalGestureTarget {
    BRIGHTNESS,
    VOLUME,
}

fun verticalGestureTarget(x: Float, width: Float): VerticalGestureTarget =
    if (x < width / 2f) VerticalGestureTarget.BRIGHTNESS else VerticalGestureTarget.VOLUME

object PlayerControlOptions {
    val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
}
