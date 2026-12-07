package com.cyj4215.libretvmobile.player

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.cyj4215.libretvmobile.data.api.SearchItem
import com.cyj4215.libretvmobile.data.local.ThemeMode
import com.cyj4215.libretvmobile.ui.LibreTvMobileTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class PlayerSourceSheetTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun sourceSheet_showsSourceNames() {
        val current = source("源 A", "a", "1", remarks = "当前线路")
        val alternative = source("源 B", "b", "2", remarks = "高清")

        composeRule.setContent {
            LibreTvMobileTheme(themeMode = ThemeMode.INK) {
                PlayerSourceSheet(
                    alternatives = listOf(current, alternative),
                    currentSourceName = current.sourceName,
                    currentSourceKey = current.sourceKey,
                    currentVodId = current.vodId,
                    onSelect = {},
                    onDismiss = {},
                )
            }
        }

        composeRule.onNodeWithText("源 A").assertIsDisplayed()
        composeRule.onNodeWithText("源 B").assertIsDisplayed()
        composeRule.onNodeWithText("当前来源：源 A").assertIsDisplayed()
        composeRule.onAllNodesWithText("2026").assertCountEquals(2)
        composeRule.onNodeWithText("高清").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("来源 源 A，当前来源").assertIsDisplayed()
    }

    @Test
    fun sourceSheet_selectionInvokesCallback() {
        val alternative = source("源 B", "b", "2")
        var selected: SearchItem? = null

        composeRule.setContent {
            LibreTvMobileTheme(themeMode = ThemeMode.INK) {
                PlayerSourceSheet(
                    alternatives = listOf(alternative),
                    currentSourceName = "源 A",
                    currentSourceKey = "a",
                    currentVodId = "1",
                    onSelect = { selected = it },
                    onDismiss = {},
                )
            }
        }

        composeRule.onNodeWithContentDescription("来源 源 B").performClick()

        assertEquals(alternative, selected)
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
