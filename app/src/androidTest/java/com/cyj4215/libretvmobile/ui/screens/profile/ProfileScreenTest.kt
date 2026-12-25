package com.cyj4215.libretvmobile.ui.screens.profile

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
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
    fun historySheet_titleIsHeadingAndSheetHasNoDuplicateCopy() {
        composeRule.setContent {
            LibreTvMobileTheme {
                ProfileScreen(state = state(history = listOf(entry())))
            }
        }

        composeRule.onNodeWithText("查看全部").performClick()
        composeRule.onNodeWithTag("history-sheet-title").assert(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading),
        )
        composeRule.onAllNodesWithText("播放历史").assertCountEquals(2)
    }

    @Test
    fun topBar_showsOnlyTitleAndSettingsEntry() {
        var settingsClicks = 0
        composeRule.setContent {
            LibreTvMobileTheme {
                ProfileScreen(state = state(), onSettings = { settingsClicks++ })
            }
        }

        composeRule.onNodeWithText("我的").assertIsDisplayed()
        composeRule.onNodeWithText("设置").performClick()
        assertEquals(1, settingsClicks)

        composeRule.onNodeWithText("片源管理").assertDoesNotExist()
        composeRule.onNodeWithText("直播源").assertDoesNotExist()
        composeRule.onNodeWithText("显示直播入口").assertDoesNotExist()
        composeRule.onNodeWithText("底边栏").assertDoesNotExist()
        composeRule.onNodeWithText("tv.example.com", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("LibreTV 3.1.0", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("App ", substring = true).assertDoesNotExist()
    }

    @Test
    fun watchlist_isFirstContentSection() {
        composeRule.setContent {
            LibreTvMobileTheme {
                ProfileScreen(
                    state = state(
                        history = listOf(entry()),
                        continueWatching = listOf(entry()),
                        watchlist = listOf(watchlistEntry()),
                    ),
                )
            }
        }

        val watchlistBounds = composeRule.onNodeWithText("我的片单").getUnclippedBoundsInRoot()
        val continueBounds = composeRule.onNodeWithText("继续观看").getUnclippedBoundsInRoot()
        assertTrue(watchlistBounds.top < continueBounds.top)
        // Long profile content scrolls: the history entry sits below the visible fold.
        composeRule.onNodeWithTag("profile-list").performScrollToNode(hasText("播放历史"))
        composeRule.onNodeWithText("播放历史").assertIsDisplayed()
    }

    @Test
    fun watchlistRail_showsStatusLabelAndManagesEntries() {
        composeRule.setContent {
            LibreTvMobileTheme {
                ProfileScreen(state = state(watchlist = listOf(watchlistEntry())))
            }
        }

        composeRule.onNodeWithText("我的片单").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("片单状态：想看").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("筛选想看片单，共 1 部").assertIsDisplayed()
        composeRule.onNodeWithText("管理").assertIsDisplayed()
    }

    @Test
    fun watchlistFilter_filtersCardsAndHighlightsSelection() {
        val want = watchlistEntry()
        val watching = watchlistEntry(title = "在看剧", status = WatchlistStatus.WATCHING)
        composeRule.setContent {
            LibreTvMobileTheme {
                ProfileScreen(state = state(watchlist = listOf(want, watching)))
            }
        }

        composeRule.onNodeWithText("片单剧集").assertIsDisplayed()
        composeRule.onNodeWithText("在看剧").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("筛选在看片单，共 1 部")
            .performClick()
            .assertIsSelected()
        composeRule.onNodeWithText("片单剧集").assertDoesNotExist()
        composeRule.onNodeWithText("在看剧").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("筛选全部片单，共 2 部").performClick()
        composeRule.onNodeWithText("片单剧集").assertIsDisplayed()
    }

    @Test
    fun watchingCard_showsHistoryProgress() {
        composeRule.setContent {
            LibreTvMobileTheme {
                ProfileScreen(
                    state = state(
                        history = listOf(entry(title = "在看剧")),
                        watchlist = listOf(
                            watchlistEntry(title = "在看剧", status = WatchlistStatus.WATCHING),
                        ),
                    ),
                )
            }
        }

        composeRule.onNodeWithText("2026 · 第 1 集 · 已看 40%").assertIsDisplayed()
    }

    @Test
    fun emptyWatchlist_showsSectionAndHintWithoutManage() {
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
    fun watchlistManager_opensAsBottomSheetWithStatusSummary() {
        composeRule.setContent {
            LibreTvMobileTheme {
                ProfileScreen(state = state(watchlist = listOf(watchlistEntry())))
            }
        }

        composeRule.onNodeWithText("管理").performClick()
        composeRule.onNodeWithTag("watchlist-sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("watchlist-sheet-summary")
            .assertTextEquals("共 1 部 · 想看 1 · 在看 0 · 看完 0")
        composeRule.onNodeWithContentDescription("将 片单剧集 设为 在看").assertIsDisplayed()
        composeRule.onNodeWithText("关闭").performClick()
        composeRule.onNodeWithTag("watchlist-sheet").assertDoesNotExist()
    }

    @Test
    fun continueWatching_shownOnlyWhenPresent() {
        composeRule.setContent {
            LibreTvMobileTheme {
                ProfileScreen(state = state(continueWatching = listOf(entry())))
            }
        }

        composeRule.onNodeWithText("继续观看").assertIsDisplayed()
        composeRule.onNodeWithText("第 1 集 · 剩余 6 分钟").assertIsDisplayed()
        composeRule.onAllNodesWithText("测").onFirst().assertIsDisplayed()
    }

    @Test
    fun history_isNotInlineOnProfile() {
        composeRule.setContent {
            LibreTvMobileTheme {
                ProfileScreen(state = state(history = listOf(entry())))
            }
        }

        // The single-row entry summarizes the history instead of listing it inline.
        composeRule.onNodeWithText("播放历史").assertIsDisplayed()
        composeRule.onNodeWithText("查看全部").assertIsDisplayed()
        composeRule.onNodeWithText("最近：测试历史", substring = true).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("删除 测试历史").assertDoesNotExist()
        composeRule.onNodeWithText("清空").assertDoesNotExist()
        composeRule.onNodeWithText("还没有观看记录").assertDoesNotExist()
    }

    @Test
    fun historyEntry_showsRecordCountAndLatestSummary() {
        composeRule.setContent {
            LibreTvMobileTheme {
                ProfileScreen(state = state(history = listOf(entry(title = "测试历史", vodId = "vod-1"))))
            }
        }

        composeRule.onNodeWithText("1 条记录 · 最近：测试历史").assertIsDisplayed()
    }

    @Test
    fun historyEntry_showsLoadingState() {
        composeRule.setContent {
            LibreTvMobileTheme {
                ProfileScreen(state = ProfileUiState(loading = true))
            }
        }

        composeRule.onNodeWithText("正在读取播放记录…").assertIsDisplayed()
    }

    @Test
    fun historyEntry_showsEmptyState() {
        composeRule.setContent {
            LibreTvMobileTheme {
                ProfileScreen(state = state())
            }
        }

        composeRule.onNodeWithText("还没有观看记录").assertIsDisplayed()
    }

    @Test
    fun openingHistorySheet_showsSheetWithListAndCloses() {
        composeRule.setContent {
            LibreTvMobileTheme {
                ProfileScreen(state = state(history = listOf(entry(title = "测试历史", vodId = "vod-1"))))
            }
        }

        composeRule.onNodeWithText("查看全部").performClick()
        composeRule.onNodeWithTag("history-sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("history-sheet-title").assertIsDisplayed()
            .assertTextEquals("播放历史")
        composeRule.onNodeWithText("1 条记录").assertIsDisplayed()
        // The title also appears on the profile row behind the sheet; scope to the sheet body.
        composeRule.onAllNodesWithText("测试历史").onLast().assertIsDisplayed()
        composeRule.onNodeWithText("第 1 集 · 剩余 6 分钟").assertIsDisplayed()

        composeRule.onNodeWithText("关闭").performClick()
        composeRule.onNodeWithTag("history-sheet").assertDoesNotExist()
    }

    @Test
    fun historySheet_showsLoadingState() {
        composeRule.setContent {
            LibreTvMobileTheme {
                ProfileScreen(state = state(loading = true))
            }
        }

        composeRule.onNodeWithText("查看全部").performClick()
        composeRule.onNodeWithTag("history-sheet").assertIsDisplayed()
        composeRule.onNodeWithText("正在读取…").assertIsDisplayed()
        composeRule.onNodeWithText("正在读取观看记录…").assertIsDisplayed()
        composeRule.onNodeWithText("清空").assertIsNotEnabled()
    }

    @Test
    fun historySheet_showsEmptyStateAndDisablesClear() {
        composeRule.setContent {
            LibreTvMobileTheme {
                ProfileScreen(state = state())
            }
        }

        composeRule.onNodeWithText("查看全部").performClick()
        composeRule.onNodeWithTag("history-sheet").assertIsDisplayed()
        composeRule.onNodeWithText("还没有播放记录").assertIsDisplayed()
        composeRule.onNodeWithText("去影视页找一部，播放后会自动记录在这里。").assertIsDisplayed()
        composeRule.onNodeWithText("清空").assertIsNotEnabled()
    }

    @Test
    fun historySheet_clickResumesEntryAndRemovalRequiresConfirmation() {
        var resumed: HistoryEntry? = null
        var removed: HistoryEntry? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                ProfileScreen(
                    state = state(history = listOf(entry(title = "测试历史", vodId = "vod-1"))),
                    onResume = { resumed = it },
                    onRemoveHistory = { removed = it },
                )
            }
        }

        composeRule.onNodeWithText("查看全部").performClick()
        composeRule.onNodeWithTag("history-sheet").assertIsDisplayed()
        composeRule.onAllNodesWithText("测试历史").onLast().performClick()
        assertEquals("vod-1", resumed?.vodId)

        composeRule.onNodeWithContentDescription("删除 测试历史").performClick()
        composeRule.onNodeWithText("删除播放记录").assertIsDisplayed()
        assertEquals(null, removed)

        composeRule.onNodeWithText("删除").performClick()
        assertEquals("vod-1", removed?.vodId)
    }

    @Test
    fun historySheet_clearRequiresConfirmation() {
        var cleared = false
        composeRule.setContent {
            LibreTvMobileTheme {
                ProfileScreen(
                    state = state(history = listOf(entry(title = "测试历史", vodId = "vod-1"))),
                    onClearHistory = { cleared = true },
                )
            }
        }

        composeRule.onNodeWithText("查看全部").performClick()
        composeRule.onNodeWithText("清空").performClick()
        assertFalse(cleared)
        composeRule.onNodeWithText("清空播放记录").assertIsDisplayed()

        composeRule.onNodeWithText("清空记录").performClick()
        assertTrue(cleared)
    }

    @Test
    fun historySheet_withoutDuration_showsUnknownRemaining() {
        composeRule.setContent {
            LibreTvMobileTheme {
                ProfileScreen(
                    state = state(history = listOf(entry(title = "测试历史", durationMs = 0))),
                )
            }
        }

        composeRule.onNodeWithText("查看全部").performClick()
        composeRule.onNodeWithText("第 1 集 · 剩余时间未知").assertIsDisplayed()
    }

    @Test
    fun historySheet_longList_showsAllEntriesInScrollableBody() {
        val entries = (1..8).map { index ->
            entry(title = "历史第${index}条", vodId = "vod-${index}")
        }
        composeRule.setContent {
            LibreTvMobileTheme {
                ProfileScreen(state = state(history = entries))
            }
        }

        composeRule.onNodeWithText("查看全部").performClick()
        composeRule.onNodeWithTag("history-sheet").assertIsDisplayed()
        composeRule.onNodeWithText("8 条记录").assertIsDisplayed()
        composeRule.onNodeWithText("历史第1条").assertIsDisplayed()
    }

    @Test
    fun historySheet_withoutCover_showsTitleInitialPlaceholder() {
        composeRule.setContent {
            LibreTvMobileTheme {
                ProfileScreen(state = state(history = listOf(entry())))
            }
        }

        composeRule.onNodeWithText("查看全部").performClick()
        composeRule.onNodeWithTag("history-sheet").assertIsDisplayed()
        composeRule.onAllNodesWithText("测").onLast().assertIsDisplayed()
    }

    private fun state(
        history: List<HistoryEntry> = emptyList(),
        continueWatching: List<HistoryEntry> = emptyList(),
        watchlist: List<WatchlistEntry> = emptyList(),
        loading: Boolean = false,
    ) = ProfileUiState(
        history = history,
        continueWatching = continueWatching,
        watchlist = watchlist,
        loading = loading,
    )

    private fun entry(
        title: String = "测试历史",
        vodId: String = "vod-1",
        durationMs: Long = 600_000,
    ): HistoryEntry = HistoryEntry(
        title = title,
        cover = "",
        source = SourceConfig(
            id = "source",
            name = "测试源",
            url = "https://source.example.com/api.php/provide/vod",
        ),
        vodId = vodId,
        episodes = listOf("https://cdn.example.com/1.m3u8"),
        episodeIndex = 0,
        positionMs = 240_000,
        durationMs = durationMs,
        updatedAt = 1,
    )

    private fun watchlistEntry(
        title: String = "片单剧集",
        status: WatchlistStatus = WatchlistStatus.WANT_TO_WATCH,
    ): WatchlistEntry = WatchlistEntry(
        id = watchlistCanonicalId(title),
        title = title,
        cover = "",
        year = "2026",
        sourceId = "source",
        vodId = "vod-1",
        status = status,
        addedAt = 1,
        updatedAt = 1,
    )
}
