package com.cyj4215.libretvmobile.ui.screens.setup

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.cyj4215.libretvmobile.ui.LibreTvMobileTheme
import org.junit.Rule
import org.junit.Test

class SetupScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun setupScreen_serverFieldAndConnectButtonAreDisplayed() {
        composeRule.setContent {
            LibreTvMobileTheme {
                SetupScreen(
                    state = SetupUiState.Idle,
                    serverUrl = "",
                    password = "",
                    passwordRequired = false,
                )
            }
        }

        composeRule.onNodeWithText("服务器地址").assertIsDisplayed()
        composeRule.onNodeWithText("连接服务器").assertIsDisplayed()
    }

    @Test
    fun setupScreen_passwordFieldAppearsAfterPasswordRequired() {
        composeRule.setContent {
            LibreTvMobileTheme {
                SetupScreen(
                    state = SetupUiState.NeedsPassword("https://tv.example.com"),
                    serverUrl = "https://tv.example.com",
                    password = "",
                    passwordRequired = true,
                )
            }
        }

        composeRule.onNodeWithText("访问密码").assertIsDisplayed()
        composeRule.onNodeWithText("登录").assertIsDisplayed()
    }
}
