package com.cyj4215.libretvmobile.ui.components

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.cyj4215.libretvmobile.data.api.SearchItem
import com.cyj4215.libretvmobile.data.local.ThemeMode
import com.cyj4215.libretvmobile.ui.LibreTvMobileTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SourcePickerSheetTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun sourceSheet_showsCurrentAndAlternativeSources() {
        val current = source("源 A", "a", "1", remarks = "当前线路")
        val alternative = source("源 B", "b", "2", remarks = "高清")

        composeRule.setContent {
            LibreTvMobileTheme(themeMode = ThemeMode.INK) {
                SourcePickerSheet(
                    filmTitle = "测试剧集",
                    currentSourceName = current.sourceName,
                    currentSourceMeta = "当前线路",
                    currentSourceKey = current.sourceKey,
                    currentVodId = current.vodId,
                    currentEpisodeLabel = "第 1/2 集",
                    alternatives = listOf(current, alternative),
                    onSelect = {},
                    onDismiss = {},
                    note = "换源后保持当前选集，从本集开头播放。",
                )
            }
        }

        composeRule.onNodeWithText("选择播放来源").assertIsDisplayed()
        composeRule.onNodeWithText("测试剧集").assertIsDisplayed()
        composeRule.onNodeWithText("当前来源").assertIsDisplayed()
        composeRule.onNodeWithText("源 A").assertIsDisplayed()
        composeRule.onNodeWithText("当前线路 · 第 1/2 集").assertIsDisplayed()
        // The current source is pinned above and must not be repeated as a switch target.
        composeRule.onNodeWithText("其他来源（1）").assertIsDisplayed()
        composeRule.onNodeWithText("源 B").assertIsDisplayed()
        composeRule.onNodeWithText("2026 · 高清").assertIsDisplayed()
        composeRule.onNodeWithText("源 B").assertIsEnabled()
        composeRule.onNodeWithText("换源后保持当前选集，从本集开头播放。").assertIsDisplayed()
    }

    @Test
    fun sourceSheet_selectionInvokesCallback() {
        val alternative = source("源 B", "b", "2")
        var selected: SearchItem? = null

        composeRule.setContent {
            LibreTvMobileTheme {
                SourcePickerSheet(
                    filmTitle = "测试剧集",
                    currentSourceName = "源 A",
                    currentSourceKey = "a",
                    currentVodId = "1",
                    alternatives = listOf(alternative),
                    onSelect = { selected = it },
                    onDismiss = {},
                )
            }
        }

        composeRule.onNodeWithText("源 B").performClick()

        assertEquals(alternative, selected)
    }

    @Test
    fun sourceSheet_pendingSwitchShowsProgressAndDisablesRows() {
        val pending = source("源 B", "b", "2")
        val other = source("源 C", "c", "3")

        composeRule.setContent {
            LibreTvMobileTheme(themeMode = ThemeMode.INK) {
                SourcePickerSheet(
                    filmTitle = "测试剧集",
                    currentSourceName = "源 A",
                    currentSourceKey = "a",
                    currentVodId = "1",
                    alternatives = listOf(pending, other),
                    pendingSourceKey = pending.sourceKey,
                    pendingSourceVodId = pending.vodId,
                    onSelect = {},
                    onDismiss = {},
                )
            }
        }

        composeRule.onNodeWithText("切换中").assertIsDisplayed()
        composeRule.onNodeWithText("源 B").assertIsNotEnabled()
        composeRule.onNodeWithText("源 C").assertIsNotEnabled()
    }

    @Test
    fun sourceSheet_switchErrorKeepsRowsRetryable() {
        val alternative = source("源 B", "b", "2")

        composeRule.setContent {
            LibreTvMobileTheme {
                SourcePickerSheet(
                    filmTitle = "测试剧集",
                    currentSourceName = "源 A",
                    currentSourceKey = "a",
                    currentVodId = "1",
                    alternatives = listOf(alternative),
                    errorMessage = "该来源暂不可用，请重试或选择其他来源。",
                    onSelect = {},
                    onDismiss = {},
                )
            }
        }

        composeRule.onNodeWithText("该来源暂不可用，请重试或选择其他来源。").assertIsDisplayed()
        composeRule.onNodeWithText("源 B").assertIsEnabled()
    }

    @Test
    fun sourceSheet_lookupLoading_showsProgress() {
        composeRule.setContent {
            LibreTvMobileTheme {
                SourcePickerSheet(
                    filmTitle = "测试剧集",
                    currentSourceName = "源 A",
                    currentSourceKey = "a",
                    currentVodId = "1",
                    alternatives = emptyList(),
                    alternativesLoading = true,
                    onRetryAlternatives = {},
                    onSelect = {},
                    onDismiss = {},
                )
            }
        }

        composeRule.onNodeWithText("其他来源").assertIsDisplayed()
        composeRule.onNodeWithText("正在查找其他来源…").assertIsDisplayed()
        composeRule.onNodeWithText("暂无可换来源").assertDoesNotExist()
    }

    @Test
    fun sourceSheet_lookupError_retryInvokesCallback() {
        var retries = 0

        composeRule.setContent {
            LibreTvMobileTheme {
                SourcePickerSheet(
                    filmTitle = "测试剧集",
                    currentSourceName = "源 A",
                    currentSourceKey = "a",
                    currentVodId = "1",
                    alternatives = emptyList(),
                    alternativesError = "网络不可用",
                    onRetryAlternatives = { retries++ },
                    onSelect = {},
                    onDismiss = {},
                )
            }
        }

        composeRule.onNodeWithText("其他来源加载失败：网络不可用").assertIsDisplayed()
        composeRule.onNodeWithText("重试").assertIsDisplayed().performClick()

        assertEquals(1, retries)
    }

    @Test
    fun sourceSheet_emptyStateOffersRetry() {
        var retries = 0

        composeRule.setContent {
            LibreTvMobileTheme {
                SourcePickerSheet(
                    filmTitle = "测试剧集",
                    currentSourceName = "源 A",
                    currentSourceKey = "a",
                    currentVodId = "1",
                    alternatives = emptyList(),
                    onRetryAlternatives = { retries++ },
                    onSelect = {},
                    onDismiss = {},
                )
            }
        }

        composeRule.onNodeWithText("暂无可换来源").assertIsDisplayed()
        composeRule.onNodeWithText("当前只找到这一条播放来源。可以重新查找，或到片源管理中添加更多片源。").assertIsDisplayed()
        composeRule.onNodeWithText("重新查找来源").assertIsDisplayed().performClick()
        composeRule.onAllNodesWithText("源 A").assertCountEquals(1)

        assertEquals(1, retries)
    }

    @Test
    fun sourceSheet_closeInvokesDismiss() {
        var dismissed = 0

        composeRule.setContent {
            LibreTvMobileTheme {
                SourcePickerSheet(
                    filmTitle = "测试剧集",
                    currentSourceName = "源 A",
                    currentSourceKey = "a",
                    currentVodId = "1",
                    alternatives = listOf(source("源 B", "b", "2")),
                    onSelect = {},
                    onDismiss = { dismissed++ },
                )
            }
        }

        composeRule.onNodeWithText("关闭").performClick()

        assertEquals(1, dismissed)
    }

    private fun source(
        sourceName: String,
        sourceKey: String,
        vodId: String,
        remarks: String = "更新中",
    ): SearchItem = SearchItem(
        sourceKey = sourceKey,
        sourceName = sourceName,
        sourceUrl = "https://$sourceKey.example.com/api.php/provide/vod",
        vodId = vodId,
        name = "测试剧集",
        pic = "https://img.example.com/post.jpg",
        typeName = "剧情",
        year = "2026",
        area = "中国大陆",
        remarks = remarks,
    )
}
