package com.cyj4215.libretvmobile.ui.screens.anime

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.cyj4215.libretvmobile.data.api.AnimeSearchVariant
import com.cyj4215.libretvmobile.data.api.AnimeSummary
import com.cyj4215.libretvmobile.data.api.SearchFailure
import com.cyj4215.libretvmobile.data.api.SearchItem
import com.cyj4215.libretvmobile.ui.LibreTvMobileTheme
import com.cyj4215.libretvmobile.ui.screens.search.SearchGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AnimeFindScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val anime = AnimeSummary(id = "418229", nameCn = "中文名", name = "原名")
    private val chinese = AnimeSearchVariant("中文名", "中文名")
    private val original = AnimeSearchVariant("原名", "原名")
    private val alias = AnimeSearchVariant("别名", "别名")
    private val variants = listOf(chinese, original, alias)

    private val itemA = SearchItem(
        sourceKey = "source_a",
        sourceName = "源A",
        sourceUrl = "https://a.example.com/api.php/provide/vod",
        vodId = "1",
        name = "搜索结果片名",
        pic = "",
        typeName = "动画",
        year = "2026",
        area = "",
        remarks = "HD",
    )
    private val itemB = itemA.copy(sourceKey = "source_b", sourceName = "源B", vodId = "2")
    private val group = SearchGroup(
        title = "搜索结果片名",
        preferredItem = itemA,
        sources = listOf(itemA, itemB),
    )

    private fun baseState(): AnimeFindUiState = AnimeFindUiState(
        anime = anime,
        variants = variants,
        status = AnimeFindStatus.Loading,
    )

    @Test
    fun loading_showsCurrentQueryTriedAndPending() {
        var searched: String? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                AnimeFindScreen(
                    state = baseState().copy(
                        status = AnimeFindStatus.Loading,
                        currentQuery = "中文名",
                        tried = listOf(chinese),
                        pending = listOf(original, alias),
                    ),
                    onOpenSearch = { searched = it },
                )
            }
        }

        composeRule.onNodeWithText("找片源").assertIsDisplayed()
        composeRule.onNodeWithText("《中文名》").assertIsDisplayed()
        composeRule.onNodeWithText("正在用「中文名」搜索已启用的片源…").assertIsDisplayed()
        composeRule.onNodeWithText("已尝试：中文名「中文名」").assertIsDisplayed()
        composeRule.onNodeWithText("当前名字没有结果时，会继续用：原名、别名").assertIsDisplayed()
        composeRule.onNodeWithText("去搜索页").performClick()
        assertEquals("中文名", searched)
    }

    @Test
    fun success_showsGroupsMatchLabelFailuresAndActions() {
        var opened: SearchItem? = null
        var searchedVariant: AnimeSearchVariant? = null
        var retriedFailures = 0
        composeRule.setContent {
            LibreTvMobileTheme {
                AnimeFindScreen(
                    state = baseState().copy(
                        status = AnimeFindStatus.Success,
                        tried = listOf(chinese),
                        groups = listOf(AnimeFindGroup(group = group, matched = chinese)),
                        failures = listOf(SearchFailure(sourceKey = "source_b", sourceName = "源B", message = "超时")),
                    ),
                    onOpenItem = { opened = it },
                    onSearchWith = { searchedVariant = it },
                    onRetryFailedSources = { retriedFailures++ },
                )
            }
        }

        composeRule.onNodeWithText("找到 1 部影片 · 2 个来源").assertIsDisplayed()
        composeRule.onNodeWithText("已尝试：中文名「中文名」").assertIsDisplayed()
        composeRule.onNodeWithText("2 个来源 · 命中：中文名", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("有 1 个片源暂时不可用").assertIsDisplayed()
        composeRule.onNodeWithText("源B").assertIsDisplayed()
        composeRule.onNodeWithText("超时").assertIsDisplayed()

        composeRule.onNodeWithText("重试失败源").performClick()
        assertEquals(1, retriedFailures)
        composeRule.onNodeWithText("用原名再搜").performClick()
        assertEquals(original, searchedVariant)
        composeRule.onNodeWithText("搜索结果片名").performClick()
        assertEquals(itemA, opened)
    }

    @Test
    fun cleanEmpty_showsHintAndRetry() {
        var retried = 0
        composeRule.setContent {
            LibreTvMobileTheme {
                AnimeFindScreen(
                    state = baseState().copy(
                        status = AnimeFindStatus.Empty,
                        tried = variants,
                    ),
                    onRetry = { retried++ },
                )
            }
        }

        composeRule.onNodeWithText("暂时没搜到可播放的源").assertIsDisplayed()
        composeRule.onNodeWithText(
            "已尝试：中文名「中文名」、原名「原名」、别名「别名」。新番可能还没更新",
            substring = true,
        ).assertIsDisplayed()
        composeRule.onNodeWithText("用别名「别名」再搜").assertIsDisplayed()
        composeRule.onNodeWithText("重试").performClick()
        assertEquals(1, retried)
    }

    @Test
    fun emptyWithFailures_explainsFailureAndRetriesFailedSources() {
        var retried = 0
        var retriedFailures = 0
        composeRule.setContent {
            LibreTvMobileTheme {
                AnimeFindScreen(
                    state = baseState().copy(
                        status = AnimeFindStatus.Empty,
                        tried = listOf(chinese),
                        failures = listOf(SearchFailure(sourceKey = "source_a", sourceName = "源A", message = "超时")),
                    ),
                    onRetry = { retried++ },
                    onRetryFailedSources = { retriedFailures++ },
                )
            }
        }

        composeRule.onNodeWithText("有片源请求失败，可能并不是真的没有资源。可以先重试失败源，或换名字再搜。").assertIsDisplayed()
        composeRule.onNodeWithText("有 1 个片源暂时不可用").assertIsDisplayed()
        composeRule.onNodeWithText("重试失败源").performClick()
        assertEquals(1, retriedFailures)
        assertEquals(0, retried)
    }

    @Test
    fun error_showsMessageAndRetry() {
        var retried = 0
        composeRule.setContent {
            LibreTvMobileTheme {
                AnimeFindScreen(
                    state = baseState().copy(
                        status = AnimeFindStatus.Error,
                        error = "网络请求失败",
                        tried = listOf(chinese),
                    ),
                    onRetry = { retried++ },
                )
            }
        }

        composeRule.onNodeWithText("网络请求失败").assertIsDisplayed()
        composeRule.onNodeWithText("已尝试：中文名「中文名」").assertIsDisplayed()
        composeRule.onNodeWithText("重试").performClick()
        assertEquals(1, retried)
    }

    @Test
    fun noSources_guidesToConfigAndAllowsRetry() {
        var configured = 0
        var retried = 0
        composeRule.setContent {
            LibreTvMobileTheme {
                AnimeFindScreen(
                    state = baseState().copy(status = AnimeFindStatus.NoSources, variants = emptyList()),
                    onConfigureSources = { configured++ },
                    onRetry = { retried++ },
                )
            }
        }

        composeRule.onNodeWithText("没有可用片源").assertIsDisplayed()
        composeRule.onNodeWithText("去片源管理").performClick()
        assertEquals(1, configured)
        composeRule.onNodeWithText("重试").performClick()
        assertEquals(1, retried)
        assertTrue(retried == 1)
    }
}
