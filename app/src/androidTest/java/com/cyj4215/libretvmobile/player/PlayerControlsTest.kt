package com.cyj4215.libretvmobile.player

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.cyj4215.libretvmobile.data.local.ThemeMode
import com.cyj4215.libretvmobile.ui.LibreTvMobileTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class PlayerControlsTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun controls_showPlayWhenPaused() {
        composeRule.setContent {
            LibreTvMobileTheme(themeMode = ThemeMode.INK) {
                VodControls(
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
                    onWebFallback = {},
                )
            }
        }

        composeRule.onNodeWithContentDescription("播放").assertIsDisplayed()
    }

    @Test
    fun vodControls_showProgressAndHideChannelSwitcher() {
        composeRule.setContent {
            LibreTvMobileTheme(themeMode = ThemeMode.INK) {
                VodControls(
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
                    onWebFallback = {},
                )
            }
        }

        composeRule.onNodeWithContentDescription("播放进度").assertIsDisplayed()
        composeRule.onNodeWithText("换台").assertDoesNotExist()
        composeRule.onNodeWithText("换源").assertDoesNotExist()
    }

    @Test
    fun vodControls_showSourceLineAndOpenSourceEntry() {
        var opened = 0
        composeRule.setContent {
            LibreTvMobileTheme(themeMode = ThemeMode.INK) {
                VodControls(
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
                    onWebFallback = {},
                    sourceName = "源 A",
                    onOpenSources = { opened++ },
                )
            }
        }

        composeRule.onNodeWithText("源 A").assertIsDisplayed()
        composeRule.onNodeWithText("换源").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("切换播放来源").performClick()

        assertEquals(1, opened)
    }

    @Test
    fun liveControls_hideProgressAndShowEpg() {
        composeRule.setContent {
            LibreTvMobileTheme(themeMode = ThemeMode.INK) {
                LiveControls(
                    state = liveState(),
                    onBack = {},
                    onTogglePlay = {},
                    onOpenChannels = {},
                    onAspect = {},
                    onRotate = {},
                    onPip = {},
                    onWebFallback = {},
                )
            }
        }

        composeRule.onNodeWithText("直播").assertIsDisplayed()
        composeRule.onNodeWithText("正在播出 · 新闻联播").assertIsDisplayed()
        composeRule.onNodeWithText("接下来 · 焦点访谈").assertIsDisplayed()
        composeRule.onNodeWithText("换台").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("播放进度").assertDoesNotExist()
        composeRule.onNodeWithText("倍速").assertDoesNotExist()
    }

    @Test
    fun webFallbackButton_appearsOnlyWithCompatibilityFailure() {
        composeRule.setContent {
            LibreTvMobileTheme(themeMode = ThemeMode.INK) {
                VodControls(
                    state = pauseState(webFallbackAvailable = true),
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
                    onWebFallback = {},
                )
            }
        }

        composeRule.onNodeWithText("旋转").assertDoesNotExist()
        composeRule.onNodeWithText("更多").performClick()
        composeRule.onNodeWithText("旋转").assertIsDisplayed()
        composeRule.onNodeWithText("网页兼容播放").assertIsDisplayed()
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

    private fun pauseState(
        webFallbackAvailable: Boolean = false,
    ): PlayerUiState = PlayerUiState(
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
        webFallbackAvailable = webFallbackAvailable,
    )

    private fun liveState(): PlayerUiState = PlayerUiState(
        title = "CCTV-1",
        episodeIndex = 0,
        episodeCount = 3,
        isPlaying = true,
        isBuffering = false,
        positionMs = 0,
        durationMs = 0,
        bufferedMs = 0,
        speed = 1f,
        aspectMode = AspectMode.FIT,
        controlsVisible = true,
        errorMessage = null,
        currentProgram = "新闻联播",
        nextProgram = "焦点访谈",
    )
}
