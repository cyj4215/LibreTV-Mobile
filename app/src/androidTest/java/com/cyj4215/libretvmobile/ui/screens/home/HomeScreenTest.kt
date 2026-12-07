package com.cyj4215.libretvmobile.ui.screens.home

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.cyj4215.libretvmobile.data.api.ImageMode
import com.cyj4215.libretvmobile.data.api.RecommendItem
import com.cyj4215.libretvmobile.data.api.RecommendPreference
import com.cyj4215.libretvmobile.data.api.RecommendSource
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.local.HistoryEntry
import com.cyj4215.libretvmobile.data.local.WatchlistEntry
import com.cyj4215.libretvmobile.data.local.WatchlistStatus
import com.cyj4215.libretvmobile.ui.LibreTvMobileTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class HomeScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun discoverCard_clickInvokesSearchWithTitle() {
        var searched: String? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                HomeScreen(
                    state = HomeUiState(
                        preference = RecommendPreference(RecommendSource.DOUBAN),
                        items = listOf(item("繁花")),
                        loading = false,
                        imageMode = ImageMode.DIRECT,
                    ),
                    onSearch = { searched = it },
                )
            }
        }

        composeRule.onNodeWithText("繁花").performClick()

        assertEquals("繁花", searched)
    }

    @Test
    fun tvMode_showsRegionalHotTagsAndSelectsJapaneseDrama() {
        var selected: RecommendPreference? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                HomeScreen(
                    state = HomeUiState(
                        preference = RecommendPreference(
                            source = RecommendSource.DOUBAN,
                            doubanType = "tv",
                            doubanTag = "热门",
                        ),
                        items = listOf(item("测试剧集")),
                        loading = false,
                    ),
                    onPreferenceChange = { selected = it },
                )
            }
        }

        composeRule.onNodeWithText("日剧").performClick()

        assertEquals("tv", selected?.doubanType)
        assertEquals("日剧", selected?.doubanTag)
    }

    @Test
    fun doubanCharts_showFiveDoubanLists() {
        composeRule.setContent {
            LibreTvMobileTheme {
                HomeScreen(
                    state = HomeUiState(
                        preference = RecommendPreference(
                            source = RecommendSource.HOT_LIST,
                            hotListId = "douban_movie_weekly",
                        ),
                        loading = false,
                    ),
                )
            }
        }

        listOf("电影周榜", "国产剧周榜", "海外剧周榜", "国内综艺", "海外综艺").forEach { label ->
            composeRule.onNodeWithText(label).assertExists()
        }
        composeRule.onNodeWithText("百度热播剧").assertDoesNotExist()
    }

    @Test
    fun loadMoreButton_invokesCallback() {
        var called = false
        composeRule.setContent {
            LibreTvMobileTheme {
                HomeScreen(
                    state = HomeUiState(
                        preference = RecommendPreference(RecommendSource.DOUBAN),
                        items = listOf(item("测试电影")),
                        loading = false,
                        hasMore = true,
                    ),
                    onLoadMore = { called = true },
                )
            }
        }

        composeRule.onNodeWithText("加载更多").performClick()

        assertTrue(called)
    }

    @Test
    fun loadMoreError_showsRetry() {
        var retried = false
        composeRule.setContent {
            LibreTvMobileTheme {
                HomeScreen(
                    state = HomeUiState(
                        preference = RecommendPreference(RecommendSource.DOUBAN),
                        items = listOf(item("测试电影")),
                        loading = false,
                        hasMore = true,
                        loadMoreError = "网络失败",
                    ),
                    onRetryLoadMore = { retried = true },
                )
            }
        }

        composeRule.onNodeWithText("重试").performClick()

        assertTrue(retried)
    }

    @Test
    fun autoLoad_doesNotRunOnInitialComposition() {
        var called = false
        composeRule.setContent {
            LibreTvMobileTheme {
                HomeScreen(
                    state = HomeUiState(
                        preference = RecommendPreference(RecommendSource.DOUBAN),
                        items = listOf(item("测试电影")),
                        loading = false,
                        hasMore = true,
                    ),
                    onLoadMore = { called = true },
                )
            }
        }

        composeRule.waitForIdle()

        assertFalse(called)
    }

    @Test
    fun continueWatchingSection_visibleWhenProgressExists() {
        composeRule.setContent {
            LibreTvMobileTheme {
                HomeScreen(
                    state = HomeUiState(
                        preference = RecommendPreference(RecommendSource.DOUBAN),
                        continueWatching = listOf(historyEntry()),
                        loading = false,
                    ),
                )
            }
        }

        composeRule.onNodeWithText("继续观看").assertIsDisplayed()
        composeRule.onNodeWithText("剩余 6 分钟").assertIsDisplayed()
    }

    @Test
    fun watchlistSection_visibleWhenEntriesExist() {
        composeRule.setContent {
            LibreTvMobileTheme {
                HomeScreen(
                    state = HomeUiState(
                        preference = RecommendPreference(RecommendSource.DOUBAN),
                        watchlist = listOf(watchlistEntry()),
                        loading = false,
                    ),
                )
            }
        }

        composeRule.onNodeWithText("片单").assertIsDisplayed()
    }

    @Test
    fun historyCard_showsProgressInsteadOfOnlyEpisode() {
        composeRule.setContent {
            LibreTvMobileTheme {
                HomeScreen(
                    state = HomeUiState(
                        preference = RecommendPreference(RecommendSource.DOUBAN),
                        recentHistory = listOf(historyEntry()),
                        loading = false,
                    ),
                )
            }
        }

        composeRule.onNodeWithText("剩余 6 分钟", substring = true).assertIsDisplayed()
    }

    private fun historyEntry(): HistoryEntry = HistoryEntry(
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
        durationMs = 600_000,
        updatedAt = 1,
    )

    private fun watchlistEntry(): WatchlistEntry = WatchlistEntry(
        id = "source|vod-1",
        title = "片单剧集",
        cover = "",
        year = "2026",
        sourceId = "source",
        vodId = "vod-1",
        status = WatchlistStatus.WANT_TO_WATCH,
        addedAt = 1,
        updatedAt = 1,
    )

    private fun item(title: String): RecommendItem = RecommendItem(
        id = title,
        title = title,
        rating = "8.7",
        isTv = true,
    )
}
