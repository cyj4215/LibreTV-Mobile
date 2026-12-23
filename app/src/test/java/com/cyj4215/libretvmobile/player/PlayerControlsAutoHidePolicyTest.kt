package com.cyj4215.libretvmobile.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerControlsAutoHidePolicyTest {
    @Test
    fun playingVisibleIdleControls_shouldAutoHide() {
        assertTrue(shouldAutoHideControls(state()))
    }

    @Test
    fun pausedControls_shouldStayVisible() {
        assertFalse(shouldAutoHideControls(state(isPlaying = false)))
    }

    @Test
    fun hiddenControls_shouldNotScheduleHide() {
        assertFalse(shouldAutoHideControls(state(controlsVisible = false)))
    }

    @Test
    fun errorState_shouldNotAutoHideControls() {
        assertFalse(shouldAutoHideControls(state(errorMessage = "播放失败")))
    }

    @Test
    fun openControlMenu_holdsControlsVisible() {
        assertFalse(shouldAutoHideControls(state(controlsInteractionHeld = true)))
    }

    private fun state(
        isPlaying: Boolean = true,
        controlsVisible: Boolean = true,
        errorMessage: String? = null,
        controlsInteractionHeld: Boolean = false,
    ): PlayerUiState = PlayerUiState(
        title = "测试视频",
        episodeIndex = 0,
        episodeCount = 1,
        isPlaying = isPlaying,
        isBuffering = false,
        positionMs = 30_000,
        durationMs = 120_000,
        bufferedMs = 60_000,
        speed = 1f,
        aspectMode = AspectMode.FIT,
        controlsVisible = controlsVisible,
        errorMessage = errorMessage,
        controlsInteractionHeld = controlsInteractionHeld,
    )
}
