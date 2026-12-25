package com.cyj4215.libretvmobile.ui.screens.anime

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.cyj4215.libretvmobile.data.api.AnimeSummary
import com.cyj4215.libretvmobile.ui.LibreTvMobileTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AnimeCatalogScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val items = listOf(
        AnimeSummary(
            id = "1",
            nameCn = "治愈番",
            name = "癒し番",
            score = "8.4",
            airDate = "2023-09-29",
            genres = listOf("治愈", "日常", "奇幻"),
        ),
        AnimeSummary(
            id = "2",
            nameCn = "热血番",
            name = "熱血番",
            score = "8.2",
            airDate = "2013-04-06",
            genres = listOf("热血", "奇幻"),
        ),
    )

    private fun state(): AnimeCatalogUiState = AnimeCatalogUiState(
        items = items,
        selectedGenre = "全部",
        loading = false,
        total = 30,
        sectionTitle = "全部番剧 · 按热门",
    )

    @Test
    fun catalogView_showsModeGenreTabsAndCards() {
        composeRule.setContent {
            LibreTvMobileTheme { AnimeCatalogScreen(state = state()) }
        }

        composeRule.onNodeWithText("番剧").assertIsDisplayed()
        composeRule.onNodeWithText("类型浏览 · 资料来自 Bangumi").assertIsDisplayed()
        composeRule.onNodeWithText("分类").assertIsDisplayed()
        composeRule.onNodeWithText("当季放送").assertIsDisplayed()
        composeRule.onNodeWithText("全部番剧 · 按热门").assertIsDisplayed()
        composeRule.onNodeWithText("共 30 部").assertIsDisplayed()
        composeRule.onNodeWithText("治愈番").assertIsDisplayed()
        composeRule.onNodeWithText("癒し番").assertIsDisplayed()
        composeRule.onNodeWithText("治愈 · 日常 · 2023-09-29").assertIsDisplayed()
        composeRule.onNodeWithText("热血番").assertIsDisplayed()
        composeRule.onNodeWithText("热血 · 奇幻 · 2013-04-06").assertIsDisplayed()
        composeRule.onAllNodesWithTag("anime-card").assertCountEquals(2)
    }

    @Test
    fun clickGenre_invokesSelectGenre() {
        var selected: String? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                AnimeCatalogScreen(state = state(), onSelectGenre = { selected = it })
            }
        }

        composeRule.onNodeWithText("热血").performClick()

        assertEquals("热血", selected)
    }

    @Test
    fun clickSeasonMode_invokesOpenMode() {
        var opened: AnimeZoneMode? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                AnimeCatalogScreen(state = state(), onOpenMode = { opened = it })
            }
        }

        composeRule.onNodeWithText("当季放送").performClick()

        assertEquals(AnimeZoneMode.SEASON, opened)
    }

    @Test
    fun clickCard_invokesOpenAnime() {
        var opened: AnimeSummary? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                AnimeCatalogScreen(state = state(), onOpenAnime = { opened = it })
            }
        }

        composeRule.onNodeWithText("治愈番").performClick()

        assertEquals("1", opened?.id)
    }

    @Test
    fun headerRefresh_invokesRefresh() {
        var refreshed = 0
        composeRule.setContent {
            LibreTvMobileTheme {
                AnimeCatalogScreen(
                    state = state().copy(items = items.take(1), total = 1),
                    onRefresh = { refreshed++ },
                )
            }
        }

        composeRule.onNodeWithText("刷新").performClick()

        assertEquals(1, refreshed)
    }

    @Test
    fun footer_endReachedShowsAllShown() {
        composeRule.setContent {
            LibreTvMobileTheme {
                AnimeCatalogScreen(
                    state = state().copy(items = items.take(1), total = 1, endReached = true),
                )
            }
        }

        composeRule.onNodeWithText("已显示全部 1 部").assertIsDisplayed()
    }

    @Test
    fun footer_loadingMoreShowsProgress() {
        composeRule.setContent {
            LibreTvMobileTheme {
                AnimeCatalogScreen(
                    state = state().copy(items = items.take(1), loadingMore = true),
                )
            }
        }

        composeRule.onNodeWithText("正在加载更多…").assertIsDisplayed()
    }

    @Test
    fun footer_loadMoreErrorShowsRetry() {
        var loadMore = 0
        composeRule.setContent {
            LibreTvMobileTheme {
                AnimeCatalogScreen(
                    state = state().copy(items = items.take(1), loadMoreError = "加载更多失败"),
                    onLoadMore = { loadMore++ },
                )
            }
        }

        composeRule.onNodeWithText("加载更多失败").assertIsDisplayed()
        composeRule.onNodeWithText("重试").performClick()
        assertEquals(1, loadMore)
    }

    @Test
    fun footer_loadMoreButtonInvokesLoadMore() {
        var loadMore = 0
        composeRule.setContent {
            LibreTvMobileTheme {
                AnimeCatalogScreen(
                    state = state().copy(items = items.take(1)),
                    onLoadMore = { loadMore++ },
                )
            }
        }

        composeRule.onNodeWithText("加载更多").performClick()
        assertEquals(1, loadMore)
    }

    @Test
    fun staleRefresh_showsBannerAndKeepsItems() {
        var refreshed = 0
        composeRule.setContent {
            LibreTvMobileTheme {
                AnimeCatalogScreen(
                    state = state().copy(
                        items = items.take(1),
                        error = "网络请求失败",
                        stale = true,
                    ),
                    onRefresh = { refreshed++ },
                )
            }
        }

        composeRule.onNodeWithText("刷新失败：网络请求失败，当前显示上次结果").assertIsDisplayed()
        composeRule.onNodeWithText("治愈番").assertIsDisplayed()
        composeRule.onNodeWithText("重试").performClick()
        assertEquals(1, refreshed)
    }

    @Test
    fun loadingState_showsLoadingMessage() {
        composeRule.setContent {
            LibreTvMobileTheme {
                AnimeCatalogScreen(
                    state = AnimeCatalogUiState(loading = true),
                )
            }
        }

        composeRule.onNodeWithText("正在加载番剧…").assertIsDisplayed()
        composeRule.onNodeWithText("类型浏览 · 资料来自 Bangumi").assertIsDisplayed()
    }

    @Test
    fun initialError_showsErrorAndRetries() {
        var refreshed = 0
        composeRule.setContent {
            LibreTvMobileTheme {
                AnimeCatalogScreen(
                    state = AnimeCatalogUiState(
                        loading = false,
                        error = "网络请求失败",
                    ),
                    onRefresh = { refreshed++ },
                )
            }
        }

        composeRule.onNodeWithText("网络请求失败").assertIsDisplayed()
        composeRule.onNodeWithText("重试").performClick()
        assertEquals(1, refreshed)
    }

    @Test
    fun empty_showsEmptyState() {
        composeRule.setContent {
            LibreTvMobileTheme {
                AnimeCatalogScreen(
                    state = AnimeCatalogUiState(
                        loading = false,
                        items = emptyList(),
                        total = 0,
                    ),
                )
            }
        }

        composeRule.onNodeWithText("没有找到这类番剧").assertIsDisplayed()
        composeRule.onNodeWithText("0 部").assertIsDisplayed()
        composeRule.onNodeWithText("全部番剧 · 按热门").assertIsDisplayed()
    }
}
