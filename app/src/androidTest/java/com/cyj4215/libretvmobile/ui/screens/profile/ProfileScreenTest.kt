package com.cyj4215.libretvmobile.ui.screens.profile

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.local.HistoryEntry
import com.cyj4215.libretvmobile.data.local.WatchlistEntry
import com.cyj4215.libretvmobile.data.local.WatchlistStatus
import com.cyj4215.libretvmobile.data.local.watchlistCanonicalId
import com.cyj4215.libretvmobile.ui.LibreTvMobileTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ProfileScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun historyList_showsEpisodeAndRemainingTime() {
        composeRule.setContent {
            LibreTvMobileTheme {
                ProfileScreen(state = state(history = listOf(entry())))
            }
        }

        composeRule.onNodeWithText("测试历史").assertIsDisplayed()
        composeRule.onNodeWithText("第 1 集 · 剩余 6 分钟").assertIsDisplayed()
    }

    @Test
    fun historyWithoutDuration_showsUnknownRemaining() {
        composeRule.setContent {
            LibreTvMobileTheme {
                ProfileScreen(state = state(history = listOf(entry(durationMs = 0))))
            }
        }

        composeRule.onNodeWithText("第 1 集 · 剩余时间未知").assertIsDisplayed()
    }

    @Test
    fun loadingState_showsNoEmptyHint() {
        composeRule.setContent {
            LibreTvMobileTheme {
                ProfileScreen(state = ProfileUiState(loading = true))
            }
        }

        composeRule.onNodeWithText("还没有播放记录").assertDoesNotExist()
        composeRule.onNodeWithText("正在读取观看记录…").assertIsDisplayed()
    }

    @Test
    fun emptyHistory_showsEmptyHint() {
        composeRule.setContent {
            LibreTvMobileTheme {
                ProfileScreen(state = state())
            }
        }

        composeRule.onNodeWithText("还没有播放记录").assertIsDisplayed()
    }

    @Test
    fun removeButton_invokesRemoveCallback() {
        var removed: HistoryEntry? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                ProfileScreen(
                    state = state(history = listOf(entry())),
                    onRemoveHistory = { removed = it },
                )
            }
        }

        composeRule.onNodeWithContentDescription("删除 测试历史").performClick()
        composeRule.onNodeWithText("删除播放记录").assertIsDisplayed()
        composeRule.onNodeWithText("删除").performClick()

        assertEquals("vod-1", removed?.vodId)
    }

    @Test
    fun clearButton_requiresConfirmation() {
        var cleared = false
        composeRule.setContent {
            LibreTvMobileTheme {
                ProfileScreen(
                    state = state(history = listOf(entry())),
                    onClearHistory = { cleared = true },
                )
            }
        }

        composeRule.onNodeWithText("清空").performClick()
        assertFalse(cleared)

        composeRule.onNodeWithText("清空记录").performClick()
        assertTrue(cleared)
    }

    @Test
    fun continueWatching_shownWhenPresent() {
        composeRule.setContent {
            LibreTvMobileTheme {
                ProfileScreen(state = state(continueWatching = listOf(entry())))
            }
        }

        composeRule.onNodeWithText("继续观看").assertIsDisplayed()
        composeRule.onNodeWithText("第 1 集 · 剩余 6 分钟").assertIsDisplayed()
    }

    @Test
    fun watchlistRail_showsStatusLabel() {
        composeRule.setContent {
            LibreTvMobileTheme {
                ProfileScreen(state = state(watchlist = listOf(watchlistEntry())))
            }
        }

        composeRule.onNodeWithText("我的片单").assertIsDisplayed()
        composeRule.onNodeWithText("想看").assertIsDisplayed()
    }

    @Test
    fun emptyWatchlist_alwaysShowsSectionAndHint() {
        composeRule.setContent {
            LibreTvMobileTheme {
                ProfileScreen(state = state())
            }
        }

        composeRule.onNodeWithText("我的片单").assertIsDisplayed()
        composeRule
            .onNodeWithText("还没有片单条目，可在影片详情页选择「想看」「在看」或「看完」加入。")
            .assertIsDisplayed()
        composeRule.onNodeWithText("管理").assertDoesNotExist()
    }

    @Test
    fun watchlistCard_clickSearchesByTitle() {
        var query: String? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                ProfileScreen(
                    state = state(watchlist = listOf(watchlistEntry())),
                    onSearch = { query = it },
                )
            }
        }

        composeRule.onNodeWithText("片单剧集").performClick()

        assertEquals("片单剧集", query)
    }

    @Test
    fun watchlistManager_changesStatusAndRemovesEntry() {
        val entry = watchlistEntry()
        var statusChange: Pair<String, WatchlistStatus>? = null
        var removedId: String? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                ProfileScreen(
                    state = state(watchlist = listOf(entry)),
                    onSetWatchlistStatus = { id, status -> statusChange = id to status },
                    onRemoveWatchlist = { removedId = it },
                )
            }
        }

        composeRule.onNodeWithText("管理").performClick()
        composeRule.onNodeWithText("管理片单").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("将 片单剧集 设为 在看").performClick()
        assertEquals(entry.id to WatchlistStatus.WATCHING, statusChange)
        composeRule.onNodeWithContentDescription("移除 片单剧集").performClick()
        assertEquals(entry.id, removedId)
        composeRule.onNodeWithText("关闭").performClick()
        composeRule.onNodeWithText("管理片单").assertDoesNotExist()
    }

    @Test
    fun entries_openTargetScreens() {
        var sources = 0
        var liveSources = 0
        var settings = 0
        composeRule.setContent {
            LibreTvMobileTheme {
                ProfileScreen(
                    state = state(),
                    onSources = { sources++ },
                    onLiveSources = { liveSources++ },
                    onSettings = { settings++ },
                )
            }
        }

        composeRule.onNodeWithText("片源管理").performClick()
        composeRule.onNodeWithText("直播源").performClick()
        composeRule.onNodeWithText("设置").performClick()

        assertEquals(1, sources)
        assertEquals(1, liveSources)
        assertEquals(1, settings)
    }

    @Test
    fun showLiveTabSwitch_isOffByDefaultAndReportsChange() {
        var enabled: Boolean? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                ProfileScreen(
                    state = state(),
                    onShowLiveTabChanged = { enabled = it },
                )
            }
        }

        composeRule.onNodeWithText("显示直播入口").assertIsDisplayed().assertIsOff().performClick()

        assertEquals(true, enabled)
    }

    @Test
    fun showLiveTabSwitch_showsEnabledState() {
        composeRule.setContent {
            LibreTvMobileTheme {
                ProfileScreen(state = state(showLiveTab = true))
            }
        }

        composeRule.onNodeWithText("显示直播入口").assertIsOn()
    }

    @Test
    fun historyRow_withoutCover_showsTitleInitialPlaceholder() {
        composeRule.setContent {
            LibreTvMobileTheme {
                ProfileScreen(state = state(history = listOf(entry())))
            }
        }

        composeRule.onNodeWithText("测").assertIsDisplayed()
    }

    @Test
    fun continueWatchingCard_withoutCover_showsTitleInitialPlaceholder() {
        composeRule.setContent {
            LibreTvMobileTheme {
                ProfileScreen(state = state(continueWatching = listOf(entry())))
            }
        }

        composeRule.onNodeWithText("测").assertIsDisplayed()
    }

    private fun state(
        history: List<HistoryEntry> = emptyList(),
        continueWatching: List<HistoryEntry> = emptyList(),
        watchlist: List<WatchlistEntry> = emptyList(),
        showLiveTab: Boolean = false,
    ) = ProfileUiState(
        serverUrl = "https://tv.example.com",
        serverVersion = "3.1.0",
        history = history,
        continueWatching = continueWatching,
        watchlist = watchlist,
        showLiveTab = showLiveTab,
        loading = false,
    )

    private fun entry(
        durationMs: Long = 600_000,
    ): HistoryEntry = HistoryEntry(
        title = "测试历史",
        cover = "",
        source = SourceConfig(
            id = "source",
            name = "测试源",
            url = "https://source.example.com/api.php/provide/vod",
        ),
        vodId = "vod-1",
        episodes = listOf("https://cdn.example.com/1.m3u8"),
        episodeIndex = 0,
        positionMs = 240_000,
        durationMs = durationMs,
        updatedAt = 1,
    )

    private fun watchlistEntry(): WatchlistEntry = WatchlistEntry(
        id = watchlistCanonicalId("片单剧集"),
        title = "片单剧集",
        cover = "",
        year = "2026",
        sourceId = "source",
        vodId = "vod-1",
        status = WatchlistStatus.WANT_TO_WATCH,
        addedAt = 1,
        updatedAt = 1,
    )
}
