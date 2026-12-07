package com.cyj4215.libretvmobile.ui.screens.live

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.cyj4215.libretvmobile.data.api.LiveChannel
import com.cyj4215.libretvmobile.ui.LibreTvMobileTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class LiveScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun liveChannelRow_clickInvokesOpenChannel() {
        val channel = LiveChannel(
            id = "cctv1",
            name = "CCTV-1",
            url = "https://stream.example/cctv1.m3u8",
            group = "央视",
        )
        var opened: LiveChannel? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                LiveScreen(
                    state = LiveUiState.Content(
                        channels = listOf(channel),
                        groups = listOf("央视"),
                        sources = emptyList(),
                        failedSources = 0,
                    ),
                    visibleChannels = listOf(channel),
                    onOpenChannel = { opened = it },
                )
            }
        }

        composeRule.onNodeWithText("CCTV-1").performClick()

        assertEquals(channel, opened)
    }
}
