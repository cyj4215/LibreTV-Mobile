package com.cyj4215.libretvmobile.player

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import com.cyj4215.libretvmobile.data.local.ThemeMode
import com.cyj4215.libretvmobile.ui.LibreTvMobileTheme
import org.junit.Rule
import org.junit.Test

class PlayerControlsTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun controls_showPlayWhenPaused() {
        composeRule.setContent {
            LibreTvMobileTheme(themeMode = ThemeMode.INK) {
                PlayerControls(
                    state = pauseState(),
                    onBack = {},
                    onTogglePlay = {},
                    onSeek = {},
                    onPrevious = {},
                    onNext = {},
                    onOpenEpisodes = {},
                    onSpeed = {},
                    onAspect = {},
                    onRotate = {},
                    onPip = {},
                )
            }
        }

        composeRule.onNodeWithContentDescription("播放").assertIsDisplayed()
    }

    @Test
    fun episodeSheet_highlightsCurrentEpisode() {
        composeRule.setContent {
            LibreTvMobileTheme(themeMode = ThemeMode.INK) {
                EpisodeSheet(
                    episodeCount = 3,
                    currentIndex = 1,
                    onSelect = {},
                    onDismiss = {},
                )
            }
        }

        composeRule.onNodeWithContentDescription("第 2 集，当前播放").assertIsDisplayed()
    }

    private fun pauseState(): PlayerUiState = PlayerUiState(
        title = "测试视频",
        episodeIndex = 0,
        episodeCount = 3,
        isPlaying = false,
        isBuffering = false,
        positionMs = 30_000,
        durationMs = 120_000,
        bufferedMs = 60_000,
        speed = 1f,
        aspectMode = AspectMode.FIT,
        controlsVisible = true,
        errorMessage = null,
    )
}
