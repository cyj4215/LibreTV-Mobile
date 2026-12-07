package com.cyj4215.libretvmobile.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerUiStateTest {
    @Test
    fun formatClock_handlesMinutesAndHours() {
        assertEquals("00:00", formatClock(0))
        assertEquals("01:05", formatClock(65_000))
        assertEquals("1:01:01", formatClock(3_661_000))
    }

    @Test
    fun playerUiState_progressFractionClampsToZeroAndOne() {
        assertEquals(0f, state(positionMs = -100, durationMs = 0).progressFraction)
        assertEquals(0.5f, state(positionMs = 50, durationMs = 100).progressFraction)
        assertEquals(1f, state(positionMs = 150, durationMs = 100).progressFraction)
    }

    @Test
    fun nextEpisodeDisabledAtLastIndex() {
        assertFalse(state(episodeIndex = 0, episodeCount = 2).nextEpisodeDisabled)
        assertTrue(state(episodeIndex = 1, episodeCount = 2).nextEpisodeDisabled)
        assertTrue(state(episodeIndex = 0, episodeCount = 0).nextEpisodeDisabled)
    }

    private fun state(
        positionMs: Long = 0,
        durationMs: Long = 0,
        episodeIndex: Int = 0,
        episodeCount: Int = 1,
    ): PlayerUiState = PlayerUiState(
        title = "测试",
        episodeIndex = episodeIndex,
        episodeCount = episodeCount,
        isPlaying = false,
        isBuffering = false,
        positionMs = positionMs,
        durationMs = durationMs,
        bufferedMs = 0,
        speed = 1f,
        aspectMode = AspectMode.FIT,
        controlsVisible = true,
        errorMessage = null,
    )
}
