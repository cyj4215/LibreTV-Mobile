package com.cyj4215.libretvmobile.ui.screens.anime

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.cyj4215.libretvmobile.data.api.AnimeCalendarDay
import com.cyj4215.libretvmobile.data.api.AnimeSummary
import com.cyj4215.libretvmobile.ui.LibreTvMobileTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AnimeSeasonScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val items = listOf(
        AnimeSummary(
            id = "1",
            nameCn = "周四番",
            name = "木曜番",
            weekday = 4,
            score = "8.0",
            airDate = "2026-10-01",
        ),
    )

    private fun state(): AnimeZoneUiState = AnimeZoneUiState(
        days = listOf(
            AnimeCalendarDay(4, items),
            AnimeCalendarDay(1, listOf(AnimeSummary(id = "2", nameCn = "周一番", name = "月曜番", weekday = 1, score = "9.0"))),
        ),
        loading = false,
        selection = AnimeCalendarSelection.Today,
        todayWeekday = 4,
        seasonLabel = "2026 秋",
        visibleItems = items,
        sectionTitle = "今天更新 · 周四",
    )

    @Test
    fun todayView_showsModeTabsAndCardMetaAndAttribution() {
        composeRule.setContent {
            LibreTvMobileTheme { AnimeSeasonScreen(state = state()) }
        }

        composeRule.onNodeWithText("番剧").assertIsDisplayed()
        composeRule.onNodeWithText("2026 秋 · 当季放送").assertIsDisplayed()
        composeRule.onNodeWithText("分类").assertIsDisplayed()
        composeRule.onNodeWithText("当季放送").assertIsDisplayed()
        composeRule.onNodeWithText("今天更新 · 周四").assertIsDisplayed()
        composeRule.onNodeWithText("1 部").assertIsDisplayed()
        composeRule.onNodeWithText("周四番").assertIsDisplayed()
        composeRule.onNodeWithText("木曜番").assertIsDisplayed()
        composeRule.onNodeWithText("周四 · 2026-10-01").assertIsDisplayed()
        composeRule.onNodeWithText("番剧资料来自 Bangumi 番组计划，仅供检索参考，不代表片源可用。").assertIsDisplayed()
        composeRule.onAllNodesWithTag("anime-card").assertCountEquals(1)
    }

    @Test
    fun clickCatalogMode_invokesOpenMode() {
        var opened: AnimeZoneMode? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                AnimeSeasonScreen(state = state(), onOpenMode = { opened = it })
            }
        }

        composeRule.onNodeWithText("分类").performClick()

        assertEquals(AnimeZoneMode.CATALOG, opened)
    }

    @Test
    fun clickCard_invokesCallbackWithItem() {
        var opened: AnimeSummary? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                AnimeSeasonScreen(state = state(), onOpenAnime = { opened = it })
            }
        }

        composeRule.onNodeWithText("周四番").performClick()

        assertEquals("1", opened?.id)
    }

    @Test
    fun weekdayTab_invokesWeekdaySelection() {
        var selected: AnimeCalendarSelection? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                AnimeSeasonScreen(state = state(), onSelect = { selected = it })
            }
        }

        composeRule.onNodeWithText("周一").performClick()

        assertEquals(AnimeCalendarSelection.Weekday(1), selected)
    }

    @Test
    fun allTab_invokesAllSelection() {
        var selected: AnimeCalendarSelection? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                AnimeSeasonScreen(state = state(), onSelect = { selected = it })
            }
        }

        composeRule.onNodeWithText("全部").performScrollTo().performClick()

        assertEquals(AnimeCalendarSelection.All, selected)
    }

    @Test
    fun headerRefresh_invokesRefresh() {
        var refreshed = 0
        composeRule.setContent {
            LibreTvMobileTheme {
                AnimeSeasonScreen(state = state(), onRefresh = { refreshed++ })
            }
        }

        composeRule.onNodeWithText("刷新").performClick()

        assertEquals(1, refreshed)
    }

    @Test
    fun staleRefresh_showsBannerAndKeepsItems() {
        composeRule.setContent {
            LibreTvMobileTheme {
                AnimeSeasonScreen(
                    state = state().copy(error = "网络请求失败", stale = true),
                )
            }
        }

        composeRule.onNodeWithText("刷新失败：网络请求失败，当前显示上次结果").assertIsDisplayed()
        composeRule.onNodeWithText("周四番").assertIsDisplayed()
    }

    @Test
    fun loadingState_showsLoadingMessage() {
        composeRule.setContent {
            LibreTvMobileTheme {
                AnimeSeasonScreen(
                    state = state().copy(loading = true, days = emptyList(), visibleItems = emptyList()),
                )
            }
        }

        composeRule.onNodeWithText("正在加载当季放送…").assertIsDisplayed()
    }

    @Test
    fun initialError_showsErrorAndRetries() {
        var refreshed = 0
        composeRule.setContent {
            LibreTvMobileTheme {
                AnimeSeasonScreen(
                    state = state().copy(
                        error = "网络请求失败",
                        days = emptyList(),
                        visibleItems = emptyList(),
                        stale = false,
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
    fun emptyVisibleItems_showsEmptyState() {
        composeRule.setContent {
            LibreTvMobileTheme {
                AnimeSeasonScreen(
                    state = state().copy(
                        visibleItems = emptyList(),
                        sectionTitle = "今天更新 · 周四",
                    ),
                )
            }
        }

        composeRule.onNodeWithText("没有可显示的番剧").assertIsDisplayed()
        composeRule.onNodeWithText("0 部").assertIsDisplayed()
    }
}
