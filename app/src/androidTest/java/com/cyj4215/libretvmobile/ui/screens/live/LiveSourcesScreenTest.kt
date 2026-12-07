package com.cyj4215.libretvmobile.ui.screens.live

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.cyj4215.libretvmobile.ui.LibreTvMobileTheme
import org.junit.Rule
import org.junit.Test

class LiveSourcesScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun emptyLiveSources_showAddEntryAndDialog() {
        composeRule.setContent {
            LibreTvMobileTheme {
                LiveSourcesScreen(
                    state = LiveSourcesUiState.Success(emptyList()),
                )
            }
        }

        composeRule.onNodeWithText("还没有直播源").assertIsDisplayed()
        composeRule.onNodeWithText("添加直播源").performClick()
        composeRule.onNodeWithText("M3U 地址").assertIsDisplayed()
        composeRule.onNodeWithText("EPG 地址（可选）").assertIsDisplayed()
    }
}
