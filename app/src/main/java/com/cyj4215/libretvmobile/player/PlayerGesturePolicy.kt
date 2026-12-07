package com.cyj4215.libretvmobile.player

import kotlin.math.abs
import kotlin.math.hypot

data class PlayerGestureInsets(
    val topPx: Float,
    val bottomPx: Float,
    val sidePx: Float,
)

/**
 * Insets that stay valid while the system bars are hidden. [PlayerActivity] captures these with
 * [androidx.core.view.WindowInsetsCompat.getInsetsIgnoringVisibility] because player content
 * relies on the guard areas even though the bars are not visible.
 */
data class StableSystemBarInsets(
    val statusBarTopPx: Float = 0f,
    val navigationBarBottomPx: Float = 0f,
) {
    /**
     * Keeps the last known non-zero size so that a later dispatch reporting hidden bars as zero
     * cannot shrink the guard areas below the real system bar height.
     */
    fun mergeWith(latest: StableSystemBarInsets): StableSystemBarInsets = StableSystemBarInsets(
        statusBarTopPx = latest.statusBarTopPx.takeIf { it > 0f } ?: statusBarTopPx,
        navigationBarBottomPx = latest.navigationBarBottomPx.takeIf { it > 0f }
            ?: navigationBarBottomPx,
    )
}

internal fun calculatePlayerGestureInsets(
    topSystemBarsPx: Float,
    bottomNavigationBarsPx: Float,
    density: Float,
): PlayerGestureInsets {
    val dp = { value: Float -> value * density }
    return PlayerGestureInsets(
        topPx = maxOf(topSystemBarsPx, dp(24f)) + dp(8f),
        bottomPx = maxOf(bottomNavigationBarsPx, 0f) + dp(16f),
        sidePx = dp(16f),
    )
}

enum class GestureZone {
    SYSTEM_GUARD,
    LEFT,
    CENTER,
    RIGHT,
}

enum class DoubleTapAction {
    SEEK_BACK,
    SEEK_FORWARD,
    TOGGLE_PLAY_PAUSE,
    NONE,
}

enum class DragAxis {
    NONE,
    HORIZONTAL,
    VERTICAL,
}

object PlayerGesturePolicy {
    fun zoneFor(
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        insets: PlayerGestureInsets,
    ): GestureZone {
        if (
            y <= insets.topPx ||
            y >= height - insets.bottomPx ||
            x <= insets.sidePx ||
            x >= width - insets.sidePx
        ) {
            return GestureZone.SYSTEM_GUARD
        }

        return when {
            x < width * 0.35f -> GestureZone.LEFT
            x >= width * 0.65f -> GestureZone.RIGHT
            else -> GestureZone.CENTER
        }
    }

    fun doubleTapAction(
        zone: GestureZone,
        canSeek: Boolean,
        isLive: Boolean,
    ): DoubleTapAction = when (zone) {
        GestureZone.CENTER -> DoubleTapAction.TOGGLE_PLAY_PAUSE
        GestureZone.LEFT -> {
            if (canSeek && !isLive) DoubleTapAction.SEEK_BACK else DoubleTapAction.NONE
        }
        GestureZone.RIGHT -> {
            if (canSeek && !isLive) DoubleTapAction.SEEK_FORWARD else DoubleTapAction.NONE
        }
        GestureZone.SYSTEM_GUARD -> DoubleTapAction.NONE
    }

    fun verticalTarget(zone: GestureZone): VerticalGestureTarget? = when (zone) {
        GestureZone.LEFT -> VerticalGestureTarget.BRIGHTNESS
        GestureZone.RIGHT -> VerticalGestureTarget.VOLUME
        GestureZone.CENTER,
        GestureZone.SYSTEM_GUARD,
        -> null
    }

    fun dragAxis(deltaX: Float, deltaY: Float, thresholdPx: Float): DragAxis {
        if (hypot(deltaX, deltaY) < thresholdPx) return DragAxis.NONE

        return if (abs(deltaX) >= abs(deltaY)) DragAxis.HORIZONTAL else DragAxis.VERTICAL
    }
}
