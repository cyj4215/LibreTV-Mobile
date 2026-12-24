package com.cyj4215.libretvmobile.ui.screens.live

import androidx.compose.ui.test.assertIsDisplayed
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

    @Test
    fun visibleChannel_requestsEpg() {
        val channel = channel("CCTV-1")
        val requested = mutableListOf<LiveChannel>()
        composeRule.setContent {
            LibreTvMobileTheme {
                LiveScreen(
                    state = LiveUiState.Content(
                        channels = listOf(channel),
                        groups = emptyList(),
                        sources = emptyList(),
                        failedSources = 0,
                    ),
                    visibleChannels = listOf(channel),
                    onLoadEpg = { requested += it },
                )
            }
        }

        composeRule.waitForIdle()

        assertEquals(listOf(channel), requested)
    }

    @Test
    fun offscreenChannel_doesNotRequestEpg() {
        val visible = channel("CCTV-1")
        val offscreen = (2..30).map { index -> channel("CCTV-$index") }
        val requested = mutableListOf<LiveChannel>()
        composeRule.setContent {
            LibreTvMobileTheme {
                LiveScreen(
                    state = LiveUiState.Content(
                        channels = listOf(visible) + offscreen,
                        groups = emptyList(),
                        sources = emptyList(),
                        failedSources = 0,
                    ),
                    visibleChannels = listOf(visible),
                    onLoadEpg = { requested += it },
                )
            }
        }

        composeRule.waitForIdle()

        assertEquals(listOf(visible), requested)
    }

    @Test
    fun epgFailure_doesNotBlockChannelClick() {
        val channel = channel("CCTV-1")
        var opened: LiveChannel? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                LiveScreen(
                    state = LiveUiState.Content(
                        channels = listOf(channel),
                        groups = emptyList(),
                        sources = emptyList(),
                        failedSources = 0,
                        epgErrors = setOf(channel.url),
                    ),
                    visibleChannels = listOf(channel),
                    onOpenChannel = { opened = it },
                )
            }
        }

        composeRule.onNodeWithText("CCTV-1").performClick()

        assertEquals(channel, opened)
    }

    @Test
    fun epgFailure_showsRetryAction() {
        val channel = channel("CCTV-1")
        var retried: LiveChannel? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                LiveScreen(
                    state = LiveUiState.Content(
                        channels = listOf(channel),
                        groups = emptyList(),
                        sources = emptyList(),
                        failedSources = 0,
                        epgErrors = setOf(channel.url),
                    ),
                    visibleChannels = listOf(channel),
                    onRetryEpg = { retried = it },
                )
            }
        }

        composeRule.onNodeWithText("重试节目单").performClick()

        assertEquals(channel, retried)
    }

    @Test
    fun searchFieldAndEmptyState_explainProgramSearchNeedsLoadedEpg() {
        val channel = channel("CCTV-1")
        composeRule.setContent {
            LibreTvMobileTheme {
                LiveScreen(
                    state = LiveUiState.Content(
                        channels = listOf(channel),
                        groups = listOf("央视"),
                        sources = emptyList(),
                        failedSources = 0,
                        query = "新闻",
                    ),
                    visibleChannels = emptyList(),
                )
            }
        }

        composeRule.onNodeWithText("搜索频道").assertIsDisplayed()
        composeRule.onNodeWithText("没有匹配频道").assertIsDisplayed()
        composeRule
            .onNodeWithText("换一个分组或关键词。按节目名称搜索前，需先浏览频道加载节目单。")
            .assertIsDisplayed()
    }

    @Test
    fun emptyState_showsFriendlyCopyWithoutInternalConfig() {
        composeRule.setContent {
            LibreTvMobileTheme {
                LiveScreen(
                    state = LiveUiState.Empty,
                    visibleChannels = emptyList(),
                )
            }
        }

        composeRule.onNodeWithText("没有可用直播频道").assertIsDisplayed()
        composeRule.onNodeWithText(
            "可以到“设置 → 数据源 → 直播源”添加 M3U 订阅，或在服务端配置默认直播源后刷新。",
        ).assertIsDisplayed()
    }

    private fun channel(name: String): LiveChannel = LiveChannel(
        id = name,
        name = name,
        url = "https://stream.example/${name}.m3u8",
        group = "央视",
    )
}
