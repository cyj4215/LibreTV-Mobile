package com.cyj4215.libretvmobile.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayerGesturePolicyTest {
    @Test
    fun zoneFor_topAndBottomGuard_returnsSystemGuard() {
        assertEquals(
            GestureZone.SYSTEM_GUARD,
            PlayerGesturePolicy.zoneFor(100f, 10f, 1000f, 600f, insets(32f, 24f, 16f)),
        )
        assertEquals(
            GestureZone.SYSTEM_GUARD,
            PlayerGesturePolicy.zoneFor(100f, 590f, 1000f, 600f, insets(32f, 24f, 16f)),
        )
    }

    @Test
    fun zoneFor_leftCenterRight_uses35And30Percent() {
        assertEquals(
            GestureZone.LEFT,
            PlayerGesturePolicy.zoneFor(100f, 300f, 1000f, 600f, insets(32f, 24f, 16f)),
        )
        assertEquals(
            GestureZone.CENTER,
            PlayerGesturePolicy.zoneFor(500f, 300f, 1000f, 600f, insets(32f, 24f, 16f)),
        )
        assertEquals(
            GestureZone.RIGHT,
            PlayerGesturePolicy.zoneFor(900f, 300f, 1000f, 600f, insets(32f, 24f, 16f)),
        )
    }

    @Test
    fun doubleTapActions_coverVodAndLive() {
        assertEquals(
            DoubleTapAction.SEEK_BACK,
            PlayerGesturePolicy.doubleTapAction(GestureZone.LEFT, canSeek = true, isLive = false),
        )
        assertEquals(
            DoubleTapAction.TOGGLE_PLAY_PAUSE,
            PlayerGesturePolicy.doubleTapAction(GestureZone.CENTER, canSeek = true, isLive = false),
        )
        assertEquals(
            DoubleTapAction.SEEK_FORWARD,
            PlayerGesturePolicy.doubleTapAction(GestureZone.RIGHT, canSeek = true, isLive = false),
        )
        assertEquals(
            DoubleTapAction.NONE,
            PlayerGesturePolicy.doubleTapAction(GestureZone.LEFT, canSeek = true, isLive = true),
        )
        assertEquals(
            DoubleTapAction.NONE,
            PlayerGesturePolicy.doubleTapAction(GestureZone.RIGHT, canSeek = true, isLive = true),
        )
        assertEquals(
            DoubleTapAction.NONE,
            PlayerGesturePolicy.doubleTapAction(GestureZone.LEFT, canSeek = false, isLive = false),
        )
        assertEquals(
            DoubleTapAction.NONE,
            PlayerGesturePolicy.doubleTapAction(GestureZone.RIGHT, canSeek = false, isLive = false),
        )
    }

    @Test
    fun verticalTarget_onlyLeftBrightnessAndRightVolume() {
        assertEquals(VerticalGestureTarget.BRIGHTNESS, PlayerGesturePolicy.verticalTarget(GestureZone.LEFT))
        assertEquals(VerticalGestureTarget.VOLUME, PlayerGesturePolicy.verticalTarget(GestureZone.RIGHT))
        assertNull(PlayerGesturePolicy.verticalTarget(GestureZone.CENTER))
    }

    @Test
    fun dragAxis_locksAfterThreshold() {
        assertEquals(DragAxis.HORIZONTAL, PlayerGesturePolicy.dragAxis(20f, 5f, 10f))
        assertEquals(DragAxis.VERTICAL, PlayerGesturePolicy.dragAxis(5f, 20f, 10f))
        assertEquals(DragAxis.NONE, PlayerGesturePolicy.dragAxis(5f, 5f, 10f))
    }

    @Test
    fun calculatePlayerGestureInsets_addsBottomPaddingToNavigationInset() {
        val insets = calculatePlayerGestureInsets(
            topSystemBarsPx = 20f,
            bottomNavigationBarsPx = 30f,
            density = 2f,
        )

        assertEquals(64f, insets.topPx, 0.001f)
        assertEquals(62f, insets.bottomPx, 0.001f)
        assertEquals(32f, insets.sidePx, 0.001f)
    }

    @Test
    fun calculatePlayerGestureInsets_keepsSixteenDpBottomFloor() {
        val insets = calculatePlayerGestureInsets(
            topSystemBarsPx = 0f,
            bottomNavigationBarsPx = 0f,
            density = 2f,
        )

        assertEquals(32f, insets.bottomPx, 0.001f)
    }

    private fun insets(topPx: Float, bottomPx: Float, sidePx: Float): PlayerGestureInsets =
        PlayerGestureInsets(topPx = topPx, bottomPx = bottomPx, sidePx = sidePx)
}
