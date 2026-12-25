package com.cyj4215.libretvmobile.ui.screens.home

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.cyj4215.libretvmobile.data.api.ImageMode
import com.cyj4215.libretvmobile.data.api.RecommendItem
import com.cyj4215.libretvmobile.data.api.RecommendPreference
import com.cyj4215.libretvmobile.data.api.RecommendSource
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
                    bannerAutoAdvanceMillis = 0L,
                )
            }
        }

        composeRule.onNodeWithTag("discover-card").performClick()

        assertEquals("繁花", searched)
    }

    @Test
    fun homeScreen_showsCinemaTitleAndDateOnlySubtitle() {
        composeRule.setContent {
            LibreTvMobileTheme {
                HomeScreen(
                    state = HomeUiState(
                        preference = RecommendPreference(RecommendSource.DOUBAN),
                        items = listOf(item("繁花")),
                        loading = false,
                        serverBaseUrl = "https://tv.example.com",
                    ),
                    bannerAutoAdvanceMillis = 0L,
                )
            }
        }

        composeRule.onNodeWithText("影视").assertIsDisplayed()
        composeRule.onNodeWithText("发现").assertDoesNotExist()
        composeRule.onAllNodesWithText("tv.example.com", substring = true).assertCountEquals(0)
        composeRule.onNodeWithText("未连接").assertDoesNotExist()
    }

    @Test
    fun singleRecommendation_rendersGridWithoutBanner() {
        composeRule.setContent {
            LibreTvMobileTheme {
                HomeScreen(
                    state = HomeUiState(
                        preference = RecommendPreference(RecommendSource.DOUBAN),
                        items = listOf(item("繁花")),
                        loading = false,
                    ),
                    bannerAutoAdvanceMillis = 0L,
                )
            }
        }

        composeRule.onNodeWithText("搜索片源 ›").assertDoesNotExist()
        composeRule.onNodeWithText("繁花").assertExists()
    }

    @Test
    fun errorState_hidesSectionHeader() {
        composeRule.setContent {
            LibreTvMobileTheme {
                HomeScreen(
                    state = HomeUiState(
                        preference = RecommendPreference(RecommendSource.DOUBAN),
                        items = emptyList(),
                        loading = false,
                        error = "网络失败",
                        empty = true,
                    ),
                    bannerAutoAdvanceMillis = 0L,
                )
            }
        }

        composeRule.onNodeWithText("网络失败").assertIsDisplayed()
        composeRule.onNodeWithText("影单").assertDoesNotExist()
    }

    @Test
    fun emptyRecommendations_showEmptyStateWithoutBanner() {
        composeRule.setContent {
            LibreTvMobileTheme {
                HomeScreen(
                    state = HomeUiState(
                        preference = RecommendPreference(RecommendSource.DOUBAN),
                        items = emptyList(),
                        loading = false,
                        empty = true,
                    ),
                    bannerAutoAdvanceMillis = 0L,
                )
            }
        }

        composeRule.onNodeWithText("暂时没有推荐内容").assertIsDisplayed()
        composeRule.onNodeWithText("搜索片源 ›").assertDoesNotExist()
    }

    @Test
    fun discoverPage_hasNoSearchField() {
        composeRule.setContent {
            LibreTvMobileTheme {
                HomeScreen(
                    state = HomeUiState(
                        preference = RecommendPreference(RecommendSource.DOUBAN),
                        items = listOf(item("繁花")),
                        loading = false,
                    ),
                    bannerAutoAdvanceMillis = 0L,
                )
            }
        }

        composeRule.onNodeWithText("搜索片名").assertDoesNotExist()
    }

    @Test
    fun discoverPage_hasNoHistoryOrWatchlistSections() {
        composeRule.setContent {
            LibreTvMobileTheme {
                HomeScreen(
                    state = HomeUiState(
                        preference = RecommendPreference(RecommendSource.DOUBAN),
                        items = listOf(item("繁花")),
                        loading = false,
                    ),
                    bannerAutoAdvanceMillis = 0L,
                )
            }
        }

        composeRule.onNodeWithText("最近观看").assertDoesNotExist()
        composeRule.onNodeWithText("继续观看").assertDoesNotExist()
        composeRule.onNodeWithText("片单").assertDoesNotExist()
    }

    @Test
    fun banner_showsSearchAction() {
        composeRule.setContent {
            LibreTvMobileTheme {
                HomeScreen(
                    state = HomeUiState(
                        preference = RecommendPreference(RecommendSource.DOUBAN),
                        items = listOf(item("繁花"), item("沙丘 2")),
                        loading = false,
                    ),
                    bannerAutoAdvanceMillis = 0L,
                )
            }
        }

        composeRule.onNodeWithText("搜索片源 ›").assertIsDisplayed()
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
                    bannerAutoAdvanceMillis = 0L,
                )
            }
        }

        composeRule.onNodeWithText("筛选").performClick()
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
                    bannerAutoAdvanceMillis = 0L,
                )
            }
        }

        composeRule.onNodeWithText("筛选").performClick()
        listOf("电影周榜", "国产剧周榜", "海外剧周榜", "国内综艺", "海外综艺").forEach { label ->
            composeRule.onAllNodesWithText(label).onFirst().assertExists()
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
                    bannerAutoAdvanceMillis = 0L,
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
                    bannerAutoAdvanceMillis = 0L,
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
                    bannerAutoAdvanceMillis = 0L,
                )
            }
        }

        composeRule.waitForIdle()

        assertFalse(called)
    }

    private fun item(title: String): RecommendItem = RecommendItem(
        id = title,
        title = title,
        rating = "8.7",
        isTv = true,
    )
}
