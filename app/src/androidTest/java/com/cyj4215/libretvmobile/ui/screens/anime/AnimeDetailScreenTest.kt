package com.cyj4215.libretvmobile.ui.screens.anime

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.cyj4215.libretvmobile.data.api.AnimeDetail
import com.cyj4215.libretvmobile.data.api.AnimeSummary
import com.cyj4215.libretvmobile.ui.LibreTvMobileTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AnimeDetailScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val summary = AnimeSummary(id = "418229", nameCn = "中文名", name = "原名", weekday = 1)

    private val detail = AnimeDetail(
        id = "418229",
        nameCn = "中文名",
        name = "原名",
        cover = "https://lain.bgm.tv/x.jpg",
        summary = "简介正文",
        airDate = "2026-10-05",
        weekday = 1,
        weekdayText = "星期一",
        score = "6.0",
        rank = 123,
        episodes = "12",
        aliases = listOf("别名一", "别名二"),
        tags = listOf("奇幻", "2026"),
    )

    @Test
    fun detail_showsMetadataSectionsAndActions() {
        var findClicked = 0
        var searchClicked = 0
        var backClicked = 0
        composeRule.setContent {
            LibreTvMobileTheme {
                AnimeDetailScreen(
                    state = AnimeDetailUiState(summary = summary, detail = detail, loading = false),
                    onBack = { backClicked++ },
                    onFindSources = { findClicked++ },
                    onOpenSearch = { searchClicked++ },
                )
            }
        }

        composeRule.onNodeWithText("番剧详情").assertIsDisplayed()
        composeRule.onNodeWithText("中文名").assertIsDisplayed()
        composeRule.onNodeWithText("原名").assertIsDisplayed()
        composeRule.onNodeWithText("评分 6.0", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("排名 #123", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("2026-10-05 开播", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("放送 星期一", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("全 12 话", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("简介正文").assertIsDisplayed()
        composeRule.onNodeWithText("别名一 / 别名二").assertIsDisplayed()
        composeRule.onNodeWithText("奇幻 · 2026").assertIsDisplayed()
        composeRule.onNodeWithText("资料来自 Bangumi 番组计划，仅供检索参考，不代表片源可用。").assertIsDisplayed()
        composeRule.onNodeWithText("找片源会用中文名、原名或别名搜索你已启用的片源，看看有没有可播放资源。").assertIsDisplayed()

        composeRule.onNodeWithText("找片源").performClick()
        assertEquals(1, findClicked)
        composeRule.onNodeWithText("去搜索页").performClick()
        assertEquals(1, searchClicked)
        composeRule.onNodeWithText("返回").performClick()
        assertEquals(1, backClicked)
    }

    @Test
    fun multiDayWeekdayText_isShownInsteadOfGuessing() {
        val multiDay = detail.copy(
            weekday = null,
            weekdayText = "星期三→星期日（64话起）",
        )
        composeRule.setContent {
            LibreTvMobileTheme {
                AnimeDetailScreen(
                    state = AnimeDetailUiState(summary = summary, detail = multiDay, loading = false),
                )
            }
        }

        composeRule.onNodeWithText("放送 星期三→星期日（64话起）", substring = true).assertIsDisplayed()
    }

    @Test
    fun loading_keepsSummaryAndFindActionAvailable() {
        var findClicked = 0
        composeRule.setContent {
            LibreTvMobileTheme {
                AnimeDetailScreen(
                    state = AnimeDetailUiState(summary = summary, detail = null, loading = true),
                    onFindSources = { findClicked++ },
                )
            }
        }

        composeRule.onNodeWithText("中文名").assertIsDisplayed()
        composeRule.onNodeWithText("原名").assertIsDisplayed()
        composeRule.onNodeWithText("正在获取番剧资料…").assertIsDisplayed()
        composeRule.onNodeWithText("找片源").performClick()
        assertEquals(1, findClicked)
    }

    @Test
    fun error_showsMessageAndRetry() {
        var retried = 0
        composeRule.setContent {
            LibreTvMobileTheme {
                AnimeDetailScreen(
                    state = AnimeDetailUiState(
                        summary = summary,
                        detail = null,
                        loading = false,
                        error = "网络请求失败",
                    ),
                    onRetry = { retried++ },
                )
            }
        }

        composeRule.onNodeWithText("网络请求失败").assertIsDisplayed()
        composeRule.onNodeWithText("摘要文本", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("重试").performClick()
        assertEquals(1, retried)
    }
}
