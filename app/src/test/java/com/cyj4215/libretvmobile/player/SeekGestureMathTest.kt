package com.cyj4215.libretvmobile.player

import org.junit.Assert.assertEquals
import org.junit.Test

class SeekGestureMathTest {
    @Test
    fun dragSeek_mapsHalfWidthToHalfDuration() {
        val result = SeekGestureMath.dragSeek(
            startMs = 50_000,
            dragFraction = 0.5f,
            durationMs = 100_000,
        )

        assertEquals(100_000, result.finalPositionMs)
        assertEquals(50_000, result.deltaMs)
    }

    @Test
    fun dragSeek_clampsBeforeZeroAndAfterDuration() {
        assertEquals(
            0,
            SeekGestureMath.dragSeek(0, -0.5f, 100_000).finalPositionMs,
        )
        assertEquals(
            100_000,
            SeekGestureMath.dragSeek(90_000, 0.5f, 100_000).finalPositionMs,
        )
    }

    @Test
    fun doubleTapSeek_clampsAtEndAndStart() {
        assertEquals(100_000, SeekGestureMath.doubleTapSeek(95_000, 10_000, 100_000))
        assertEquals(0, SeekGestureMath.doubleTapSeek(2_000, -10_000, 100_000))
    }

    @Test
    fun verticalGestureTarget_usesLeftForBrightnessAndRightForVolume() {
        assertEquals(VerticalGestureTarget.BRIGHTNESS, verticalGestureTarget(100f, 1000f))
        assertEquals(VerticalGestureTarget.VOLUME, verticalGestureTarget(900f, 1000f))
    }

    @Test
    fun speedOptions_containsSpecifiedValues() {
        assertEquals(
            listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f),
            PlayerControlOptions.speeds,
        )
    }
}
