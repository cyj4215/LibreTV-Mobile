package com.cyj4215.libretvmobile.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.runtime.mutableStateOf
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
    fun doubleTapWithUnknownDuration_doesNotSeekOrConsume() {
        val recorder = setOverlay(durationMs = 0)

        composeRule.onNodeWithTag(OVERLAY_TAG).performTouchInput {
            doubleClick(Offset(width * 0.15f, height * 0.5f))
            doubleClick(Offset(width * 0.85f, height * 0.5f))
        }
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertTrue(recorder.seekCalls.isEmpty())
            assertTrue(recorder.consumedEvents.none { it })
            assertEquals(0, recorder.playPauseCalls)
            assertEquals(0, recorder.tapCalls)
        }
    }

    @Test
    fun doubleTapTopGuard_doesNothingAndDoesNotConsume() {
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
            assertTrue(recorder.consumedEvents.isNotEmpty())
            assertTrue(recorder.consumedEvents.none { it })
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

    @Test
    fun singleClick_togglesControlsAfterDoubleTapTimeout() {
        val recorder = setOverlay()

        composeRule.onNodeWithTag(OVERLAY_TAG).performTouchInput {
            click(center)
        }
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertEquals(1, recorder.tapCalls)
            assertTrue(recorder.seekCalls.isEmpty())
            assertEquals(0, recorder.playPauseCalls)
        }
    }

    @Test
    fun longPressCenter_callsStartAndEnd() {
        val recorder = setOverlay()

        composeRule.onNodeWithTag(OVERLAY_TAG).performTouchInput {
            down(center)
            advanceEventTime(600)
            composeRule.mainClock.advanceTimeBy(600)
            up()
        }
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertEquals(1, recorder.longPressStarts)
            assertEquals(1, recorder.longPressEnds)
            assertEquals(0, recorder.tapCalls)
        }
    }

    @Test
    fun horizontalDrag_seeks() {
        val recorder = setOverlay()

        composeRule.onNodeWithTag(OVERLAY_TAG).performTouchInput {
            swipe(
                start = Offset(width * 0.4f, height * 0.5f),
                end = Offset(width * 0.6f, height * 0.5f),
                durationMillis = 250,
            )
        }
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertEquals(1, recorder.seekCalls.size)
            assertTrue(recorder.seekCalls.single() in 53_000L..55_000L)
        }
    }

    @Test
    fun centerVerticalThenHorizontal_doesNotSeek() {
        val recorder = setOverlay()

        composeRule.onNodeWithTag(OVERLAY_TAG).performTouchInput {
            val start = center
            down(start)
            advanceEventTime(30)
            moveTo(start + Offset(0f, -80f))
            advanceEventTime(30)
            moveTo(start + Offset(100f, -80f))
            up()
        }
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertTrue(recorder.seekCalls.isEmpty())
            assertTrue(recorder.verticalTargets.isEmpty())
            assertTrue(recorder.consumedEvents.none { it })
        }
    }

    @Test
    fun verticalDragTarget_staysLockedAfterHorizontalMovement() {
        val recorder = setOverlay()

        composeRule.onNodeWithTag(OVERLAY_TAG).performTouchInput {
            val start = Offset(width * 0.15f, height * 0.75f)
            down(start)
            advanceEventTime(30)
            moveTo(start + Offset(0f, -80f))
            advanceEventTime(30)
            moveTo(start + Offset(220f, -160f))
            up()
        }
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertEquals(setOf(VerticalGestureTarget.BRIGHTNESS), recorder.verticalTargets.toSet())
            assertTrue(recorder.seekCalls.isEmpty())
        }
    }

    @Test
    fun horizontalDragWhenSeekDisabled_doesNotFallThroughToVertical() {
        val recorder = setOverlay(canSeek = false)

        composeRule.onNodeWithTag(OVERLAY_TAG).performTouchInput {
            val start = Offset(width * 0.15f, height * 0.5f)
            down(start)
            advanceEventTime(30)
            moveTo(start + Offset(80f, 0f))
            advanceEventTime(30)
            moveTo(start + Offset(80f, -120f))
            up()
        }
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertTrue(recorder.seekCalls.isEmpty())
            assertTrue(recorder.verticalTargets.isEmpty())
            assertTrue(recorder.consumedEvents.none { it })
        }
    }

    @Test
    fun horizontalDragWithUnknownDuration_doesNotSeekOrConsume() {
        val recorder = setOverlay(durationMs = 0)

        composeRule.onNodeWithTag(OVERLAY_TAG).performTouchInput {
            swipe(
                start = Offset(width * 0.4f, height * 0.5f),
                end = Offset(width * 0.6f, height * 0.5f),
                durationMillis = 250,
            )
        }
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertTrue(recorder.seekCalls.isEmpty())
            assertTrue(recorder.verticalTargets.isEmpty())
            assertTrue(recorder.consumedEvents.none { it })
        }
    }

    @Test
    fun liveDoubleTap_seeksNothingAndCenterTogglesPlayPause() {
        val recorder = setOverlay(isLive = true)

        composeRule.onNodeWithTag(OVERLAY_TAG).performTouchInput {
            doubleClick(Offset(width * 0.15f, height * 0.5f))
            doubleClick(Offset(width * 0.85f, height * 0.5f))
            doubleClick(center)
        }
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertTrue(recorder.seekCalls.isEmpty())
            assertEquals(1, recorder.playPauseCalls)
            assertEquals(0, recorder.tapCalls)
        }
    }

    @Test
    fun dragCancel_clearsHint() {
        val recorder = setOverlay()

        composeRule.onNodeWithTag(OVERLAY_TAG).performTouchInput {
            val start = Offset(width * 0.15f, height * 0.75f)
            down(start)
            advanceEventTime(30)
            moveTo(start + Offset(0f, -80f))
            advanceEventTime(30)
            cancel()
        }
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertTrue(recorder.verticalTargets.isNotEmpty())
        }
        composeRule.onNodeWithText("亮度", substring = true).assertDoesNotExist()
    }

    @Test
    fun multiTouch_doesNotConsumeOrTriggerCallbacks() {
        val recorder = setOverlay()

        composeRule.onNodeWithTag(OVERLAY_TAG).performTouchInput {
            down(0, center)
            advanceEventTime(30)
            down(1, center + Offset(20f, 0f))
            advanceEventTime(30)
            up(0)
            up(1)
        }
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertTrue(recorder.seekCalls.isEmpty())
            assertTrue(recorder.verticalTargets.isEmpty())
            assertEquals(0, recorder.playPauseCalls)
            assertEquals(0, recorder.tapCalls)
            assertEquals(0, recorder.longPressStarts)
            assertTrue(recorder.consumedEvents.isNotEmpty())
            assertTrue(recorder.consumedEvents.none { it })
        }
    }

    @Test
    fun multiTouchAfterDrag_clearsHint() {
        val recorder = setOverlay()

        composeRule.onNodeWithTag(OVERLAY_TAG).performTouchInput {
            val start = Offset(width * 0.15f, height * 0.75f)
            down(0, start)
            advanceEventTime(30)
            moveTo(0, start + Offset(0f, -80f))
            advanceEventTime(30)
            down(1, center)
            advanceEventTime(30)
            up(1)
            up(0)
        }
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertTrue(recorder.verticalTargets.isNotEmpty())
        }
        composeRule.onNodeWithText("亮度", substring = true).assertDoesNotExist()
    }

    @Test
    fun replacedPlayPauseCallback_isUsedWithoutRestartingRecognizer() {
        val recorder = Recorder()
        val callback = mutableStateOf<() -> Unit>({ recorder.playPauseCalls += 1 })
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
                Box(modifier = Modifier.size(300.dp, 600.dp).testTag(OVERLAY_TAG)) {
                    PlayerGestureOverlay(
                        state = testState(durationMs = 120_000),
                        isLive = false,
                        insets = insets,
                        onTap = { recorder.tapCalls++ },
                        onSeek = recorder.seekCalls::add,
                        onPlayPause = callback.value,
                        onVerticalChange = { target, _ -> recorder.verticalTargets += target },
                        onLongPressStart = { recorder.longPressStarts++ },
                        onLongPressEnd = { recorder.longPressEnds++ },
                    )
                }
            }
        }
        composeRule.runOnIdle { callback.value = { recorder.playPauseCalls += 100 } }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag(OVERLAY_TAG).performTouchInput {
            doubleClick(center)
        }
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertEquals(100, recorder.playPauseCalls)
        }
    }

    private fun setOverlay(
        canSeek: Boolean = true,
        canChangeSpeed: Boolean = true,
        isLive: Boolean = false,
        durationMs: Long = 120_000,
        errorMessage: String? = null,
    ): Recorder {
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
                        .testTag(OVERLAY_TAG)
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Main)
                                    recorder.consumedEvents += event.changes.any { it.isConsumed }
                                }
                            }
                        },
                ) {
                    PlayerGestureOverlay(
                        state = testState(durationMs = durationMs, errorMessage = errorMessage),
                        canSeek = canSeek,
                        canChangeSpeed = canChangeSpeed,
                        isLive = isLive,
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

    @Test
    fun errorState_gesturesDoNotTriggerCallbacksOrConsume() {
        val recorder = setOverlay(errorMessage = "播放失败")
        composeRule.onNodeWithTag(OVERLAY_TAG).performTouchInput {
            doubleClick(Offset(width * 0.15f, height * 0.5f))
            click(center)
        }
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertTrue(recorder.seekCalls.isEmpty())
            assertEquals(0, recorder.playPauseCalls)
            assertEquals(0, recorder.tapCalls)
            assertTrue(recorder.consumedEvents.none { it })
        }
    }

    private fun testState(durationMs: Long, errorMessage: String? = null): PlayerUiState = PlayerUiState(
        title = "测试视频",
        episodeIndex = 0,
        episodeCount = 1,
        isPlaying = true,
        isBuffering = false,
        positionMs = 30_000,
        durationMs = durationMs,
        bufferedMs = 60_000,
        speed = 1f,
        aspectMode = AspectMode.FIT,
        controlsVisible = false,
        errorMessage = errorMessage,
    )

    private class Recorder {
        val seekCalls = mutableListOf<Long>()
        val verticalTargets = mutableListOf<VerticalGestureTarget>()
        val consumedEvents = mutableListOf<Boolean>()
        var tapCalls = 0
        var playPauseCalls = 0
        var longPressStarts = 0
        var longPressEnds = 0
    }

    private companion object {
        const val OVERLAY_TAG = "playerGestureOverlay"
    }
}
