package com.cyj4215.libretvmobile.ui.navigation

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.cyj4215.libretvmobile.ui.LibreTvMobileTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class MainAppShellTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun bottomBar_navigatesToLiveWhenEnabled() {
        var selected: AppDestination? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                MainAppShell(
                    currentRoute = "discover",
                    showLiveTab = true,
                    onNavigate = { selected = it },
                ) {
                    Text("内容")
                }
            }
        }

        composeRule.onNodeWithText("直播").performClick()

        assertEquals(AppDestination.LIVE, selected)
    }

    @Test
    fun bottomBar_hidesLiveByDefault() {
        composeRule.setContent {
            LibreTvMobileTheme {
                MainAppShell(
                    currentRoute = "discover",
                    onNavigate = {},
                ) {
                    Text("内容")
                }
            }
        }

        composeRule.onNodeWithText("直播").assertDoesNotExist()
        composeRule.onNodeWithText("发现").assertIsDisplayed()
        composeRule.onNodeWithText("搜索").assertIsDisplayed()
    }

    @Test
    fun bottomBar_navigatesToProfile() {
        var selected: AppDestination? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                MainAppShell(
                    currentRoute = "discover",
                    onNavigate = { selected = it },
                ) {
                    Text("内容")
                }
            }
        }

        composeRule.onNodeWithText("我的").performClick()

        assertEquals(AppDestination.PROFILE, selected)
    }

    @Test
    fun bottomBar_hiddenForDetail() {
        composeRule.setContent {
            LibreTvMobileTheme {
                MainAppShell(
                    currentRoute = "detail/encoded",
                    onNavigate = {},
                ) {
                    Text("详情")
                }
            }
        }

        composeRule.onNodeWithText("发现").assertDoesNotExist()
    }
}
