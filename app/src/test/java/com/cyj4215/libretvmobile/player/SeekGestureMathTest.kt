package com.cyj4215.libretvmobile.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    fun gestureResolver_usesUpdatedPositionAfterStateChange() {
        var current = baseState(positionMs = 0, durationMs = 0)
        val resolver = GestureSeekResolver { current }
        current = baseState(positionMs = 50_000, durationMs = 100_000)

        assertEquals(60_000, resolver.doubleTap(forward = true)!!)
        assertEquals(
            75_000,
            resolver.dragSeek(startMs = resolver.currentPosition(), dragFraction = 0.25f)!!.finalPositionMs,
        )
    }

    @Test
    fun gestureResolver_unknownDuration_returnsNoSeekTarget() {
        val resolver = GestureSeekResolver { baseState(positionMs = 30_000, durationMs = 0) }

        assertNull(resolver.doubleTap(forward = true))
        assertNull(resolver.dragSeek(startMs = 30_000, dragFraction = 0.25f))
    }

    private fun baseState(positionMs: Long, durationMs: Long): PlayerUiState = PlayerUiState(
        title = "测试",
        episodeIndex = 0,
        episodeCount = 1,
        isPlaying = true,
        isBuffering = false,
        positionMs = positionMs,
        durationMs = durationMs,
        bufferedMs = 0,
        speed = 1f,
        aspectMode = AspectMode.FIT,
        controlsVisible = true,
        errorMessage = null,
    )

    @Test
    fun speedOptions_containsSpecifiedValues() {
        assertEquals(
            listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f),
            PlayerControlOptions.speeds,
        )
    }
}
