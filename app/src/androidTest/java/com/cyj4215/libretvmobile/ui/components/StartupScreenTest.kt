package com.cyj4215.libretvmobile.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.cyj4215.libretvmobile.data.local.ThemeMode
import com.cyj4215.libretvmobile.ui.LibreTvMobileTheme
import org.junit.Rule
import org.junit.Test

class StartupScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun startupScreen_showsBrandInsteadOfConnectionForm() {
        composeRule.setContent {
            LibreTvMobileTheme(themeMode = ThemeMode.PAPER) {
                StartupScreen()
            }
        }

        composeRule.onNodeWithText("LibreTV Mobile").assertIsDisplayed()
        composeRule.onNodeWithText("素纸放映室").assertIsDisplayed()
        composeRule.onNodeWithText("正在进入…").assertIsDisplayed()
        composeRule.onNodeWithText("连接 LibreTV").assertDoesNotExist()
        composeRule.onNodeWithText("服务器地址").assertDoesNotExist()
    }

    @Test
    fun startupScreen_worksInInkTheme() {
        composeRule.setContent {
            LibreTvMobileTheme(themeMode = ThemeMode.INK) {
                StartupScreen()
            }
        }

        composeRule.onNodeWithText("LibreTV Mobile").assertIsDisplayed()
        composeRule.onNodeWithText("正在进入…").assertIsDisplayed()
    }
}
