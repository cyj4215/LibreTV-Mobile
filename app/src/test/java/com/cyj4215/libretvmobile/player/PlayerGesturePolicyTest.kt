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

    @Test
    fun zoneFor_guardBoundaries_areExclusive() {
        val guard = insets(64f, 56f, 32f)
        val width = 1000f
        val height = 600f

        // Top: the guard ends exactly at topPx; the first pixel below belongs to a tap zone.
        assertEquals(GestureZone.SYSTEM_GUARD, PlayerGesturePolicy.zoneFor(100f, 64f, width, height, guard))
        assertEquals(GestureZone.LEFT, PlayerGesturePolicy.zoneFor(100f, 64.5f, width, height, guard))

        // Bottom: the guard starts exactly at height - bottomPx.
        assertEquals(
            GestureZone.SYSTEM_GUARD,
            PlayerGesturePolicy.zoneFor(100f, height - 56f, width, height, guard),
        )
        assertEquals(
            GestureZone.LEFT,
            PlayerGesturePolicy.zoneFor(100f, height - 56.5f, width, height, guard),
        )

        // Sides: both edges are guarded, the first pixel inside is playable.
        assertEquals(GestureZone.SYSTEM_GUARD, PlayerGesturePolicy.zoneFor(32f, 300f, width, height, guard))
        assertEquals(GestureZone.LEFT, PlayerGesturePolicy.zoneFor(32.5f, 300f, width, height, guard))
        assertEquals(
            GestureZone.SYSTEM_GUARD,
            PlayerGesturePolicy.zoneFor(width - 32f, 300f, width, height, guard),
        )
        assertEquals(
            GestureZone.RIGHT,
            PlayerGesturePolicy.zoneFor(width - 32.5f, 300f, width, height, guard),
        )
    }

    @Test
    fun zoneFor_usesExactThirtyFiveSixtyFiveSplit() {
        val guard = insets(64f, 56f, 32f)
        val width = 1000f
        val height = 600f

        assertEquals(GestureZone.LEFT, PlayerGesturePolicy.zoneFor(349.9f, 300f, width, height, guard))
        assertEquals(GestureZone.CENTER, PlayerGesturePolicy.zoneFor(350f, 300f, width, height, guard))
        assertEquals(GestureZone.CENTER, PlayerGesturePolicy.zoneFor(649.9f, 300f, width, height, guard))
        assertEquals(GestureZone.RIGHT, PlayerGesturePolicy.zoneFor(650f, 300f, width, height, guard))
    }

    @Test
    fun verticalTarget_systemGuardAndCenterAreInactive() {
        assertNull(PlayerGesturePolicy.verticalTarget(GestureZone.SYSTEM_GUARD))
        assertNull(PlayerGesturePolicy.verticalTarget(GestureZone.CENTER))
    }

    @Test
    fun dragAxis_equalDelta_prefersHorizontal() {
        // A perfectly diagonal drag locks to the horizontal axis to keep seeking predictable.
        assertEquals(DragAxis.HORIZONTAL, PlayerGesturePolicy.dragAxis(20f, 20f, 10f))
        assertEquals(DragAxis.HORIZONTAL, PlayerGesturePolicy.dragAxis(-20f, -20f, 10f))
    }

    @Test
    fun calculatePlayerGestureInsets_topFloorIsTwentyFourDpPlusEight() {
        val insets = calculatePlayerGestureInsets(
            topSystemBarsPx = 0f,
            bottomNavigationBarsPx = 0f,
            density = 2f,
        )

        assertEquals(64f, insets.topPx, 0.001f)
        assertEquals(32f, insets.sidePx, 0.001f)
    }

    @Test
    fun stableInsets_keepLastKnownNonZeroValues() {
        val captured = StableSystemBarInsets(statusBarTopPx = 30f, navigationBarBottomPx = 48f)

        assertEquals(captured, captured.mergeWith(StableSystemBarInsets()))
        assertEquals(
            StableSystemBarInsets(statusBarTopPx = 30f, navigationBarBottomPx = 24f),
            captured.mergeWith(StableSystemBarInsets(navigationBarBottomPx = 24f)),
        )
    }

    private fun insets(topPx: Float, bottomPx: Float, sidePx: Float): PlayerGestureInsets =
        PlayerGestureInsets(topPx = topPx, bottomPx = bottomPx, sidePx = sidePx)
}
