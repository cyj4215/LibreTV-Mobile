package com.cyj4215.libretvmobile.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import com.cyj4215.libretvmobile.data.local.ThemeMode
import com.cyj4215.libretvmobile.ui.LibreTvMobileTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PlayerGestureOverlayTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun doubleTapLeft_rewindsTenSeconds() {
        val recorder = setOverlay()

        composeRule.onNodeWithTag(OVERLAY_TAG).performTouchInput {
            doubleClick(Offset(width * 0.15f, height * 0.5f))
        }
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertEquals(listOf(20_000L), recorder.seekCalls)
            assertEquals(0, recorder.playPauseCalls)
            assertEquals(0, recorder.tapCalls)
        }
    }

    @Test
    fun doubleTapCenter_togglesPlayPause() {
        val recorder = setOverlay()

        composeRule.onNodeWithTag(OVERLAY_TAG).performTouchInput {
            doubleClick(Offset(width * 0.5f, height * 0.5f))
        }
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertEquals(1, recorder.playPauseCalls)
            assertTrue(recorder.seekCalls.isEmpty())
            assertEquals(0, recorder.tapCalls)
        }
    }

    @Test
    fun doubleTapRight_forwardsTenSeconds() {
        val recorder = setOverlay()

        composeRule.onNodeWithTag(OVERLAY_TAG).performTouchInput {
            doubleClick(Offset(width * 0.85f, height * 0.5f))
        }
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertEquals(listOf(40_000L), recorder.seekCalls)
            assertEquals(0, recorder.playPauseCalls)
            assertEquals(0, recorder.tapCalls)
        }
    }

    @Test
    fun doubleTapTopGuard_doesNothing() {
        val recorder = setOverlay()

        composeRule.onNodeWithTag(OVERLAY_TAG).performTouchInput {
            doubleClick(Offset(width * 0.5f, height * 0.02f))
        }
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertTrue(recorder.seekCalls.isEmpty())
            assertEquals(0, recorder.playPauseCalls)
            assertEquals(0, recorder.verticalTargets.size)
            assertEquals(0, recorder.tapCalls)
            assertEquals(0, recorder.longPressStarts)
        }
    }

    @Test
    fun verticalDragLeft_targetsBrightness() {
        val recorder = setOverlay()

        composeRule.onNodeWithTag(OVERLAY_TAG).performTouchInput {
            swipe(
                start = Offset(width * 0.15f, height * 0.75f),
                end = Offset(width * 0.15f, height * 0.25f),
                durationMillis = 250,
            )
        }
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertEquals(setOf(VerticalGestureTarget.BRIGHTNESS), recorder.verticalTargets.toSet())
            assertTrue(recorder.seekCalls.isEmpty())
            assertEquals(0, recorder.tapCalls)
        }
    }

    @Test
    fun verticalDragRight_targetsVolume() {
        val recorder = setOverlay()

        composeRule.onNodeWithTag(OVERLAY_TAG).performTouchInput {
            swipe(
                start = Offset(width * 0.85f, height * 0.75f),
                end = Offset(width * 0.85f, height * 0.25f),
                durationMillis = 250,
            )
        }
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertEquals(setOf(VerticalGestureTarget.VOLUME), recorder.verticalTargets.toSet())
            assertTrue(recorder.seekCalls.isEmpty())
            assertEquals(0, recorder.tapCalls)
        }
    }

    private fun setOverlay(): Recorder {
        val recorder = Recorder()
        composeRule.setContent {
            val density = LocalDensity.current
            val insets = with(density) {
                PlayerGestureInsets(
                    topPx = 16.dp.toPx(),
                    bottomPx = 16.dp.toPx(),
                    sidePx = 16.dp.toPx(),
                )
            }
            LibreTvMobileTheme(themeMode = ThemeMode.INK) {
                Box(
                    modifier = Modifier
                        .size(300.dp, 600.dp)
                        .testTag(OVERLAY_TAG),
                ) {
                    PlayerGestureOverlay(
                        state = testState(),
                        canSeek = true,
                        canChangeSpeed = true,
                        isLive = false,
                        insets = insets,
                        onTap = { recorder.tapCalls++ },
                        onSeek = recorder.seekCalls::add,
                        onPlayPause = { recorder.playPauseCalls++ },
                        onVerticalChange = { target, _ -> recorder.verticalTargets += target },
                        onLongPressStart = { recorder.longPressStarts++ },
                        onLongPressEnd = { recorder.longPressEnds++ },
                    )
                }
            }
        }
        return recorder
    }

    private fun testState(): PlayerUiState = PlayerUiState(
        title = "测试视频",
        episodeIndex = 0,
        episodeCount = 1,
        isPlaying = true,
        isBuffering = false,
        positionMs = 30_000,
        durationMs = 120_000,
        bufferedMs = 60_000,
        speed = 1f,
        aspectMode = AspectMode.FIT,
        controlsVisible = false,
        errorMessage = null,
    )

    private class Recorder {
        val seekCalls = mutableListOf<Long>()
        val verticalTargets = mutableListOf<VerticalGestureTarget>()
        var tapCalls = 0
        var playPauseCalls = 0
        var longPressStarts = 0
        var longPressEnds = 0
    }

    private companion object {
        const val OVERLAY_TAG = "playerGestureOverlay"
    }
}
