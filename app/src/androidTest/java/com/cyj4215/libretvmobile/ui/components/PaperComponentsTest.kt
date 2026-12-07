package com.cyj4215.libretvmobile.ui.components

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.cyj4215.libretvmobile.ui.LibreTvMobileTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class PaperComponentsTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun paperScaffold_rendersTitleAndAction() {
        composeRule.setContent {
            LibreTvMobileTheme {
                PaperScaffold(
                    title = "纸上影单",
                    subtitle = "今晚看什么",
                    action = {
                        TextButton(onClick = {}) { Text("刷新") }
                    },
                ) {
                    Text("内容")
                }
            }
        }

        composeRule.onNodeWithText("纸上影单").assertIsDisplayed()
        composeRule.onNodeWithText("刷新").assertIsDisplayed()
    }

    @Test
    fun paperListRow_clickInvokesCallback() {
        var clicks = 0
        composeRule.setContent {
            LibreTvMobileTheme {
                PaperListRow(
                    index = "01",
                    title = "繁花",
                    metadata = "剧集 · 豆瓣 8.7",
                    trailing = "搜索片源",
                    onClick = { clicks++ },
                )
            }
        }

        composeRule.onNodeWithText("繁花").assertHasClickAction().performClick()
        assertEquals(1, clicks)
    }
}
