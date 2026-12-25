package com.cyj4215.libretvmobile.ui.navigation

import androidx.compose.material3.Text
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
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
        composeRule.onNodeWithText("影视").assertIsDisplayed()
        composeRule.onNodeWithText("番剧").assertIsDisplayed()
        composeRule.onNodeWithText("搜索").assertIsDisplayed()
        composeRule.onNodeWithText("我的").assertIsDisplayed()
    }

    @Test
    fun bottomBar_navigatesToAnime() {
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

        composeRule.onNodeWithText("番剧").performClick()

        assertEquals(AppDestination.ANIME, selected)
    }

    @Test
    fun bottomBar_showsFiveItemsWhenLiveEnabled() {
        composeRule.setContent {
            LibreTvMobileTheme {
                MainAppShell(
                    currentRoute = "anime",
                    showLiveTab = true,
                    onNavigate = {},
                ) {
                    Text("内容")
                }
            }
        }

        composeRule.onNodeWithText("影视").assertIsDisplayed()
        composeRule.onNodeWithText("番剧").assertIsDisplayed()
        composeRule.onNodeWithText("搜索").assertIsDisplayed()
        composeRule.onNodeWithText("直播").assertIsDisplayed()
        composeRule.onNodeWithText("我的").assertIsDisplayed()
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

        composeRule.onNodeWithText("影视").assertDoesNotExist()
    }

    @Test
    fun expandedWidth_usesNavigationRailInsteadOfBottomBar() {
        var selected: AppDestination? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                DeviceConfigurationOverride(
                    DeviceConfigurationOverride.ForcedSize(DpSize(800.dp, 600.dp)),
                ) {
                    MainAppShell(
                        currentRoute = "discover",
                        showLiveTab = true,
                        onNavigate = { selected = it },
                    ) {
                        Text("内容")
                    }
                }
            }
        }

        composeRule.onNodeWithTag("shell-rail").assertIsDisplayed()
        composeRule.onNodeWithTag("shell-bottom-bar").assertDoesNotExist()
        composeRule.onNodeWithText("直播").performClick()

        assertEquals(AppDestination.LIVE, selected)
    }

    @Test
    fun compactWidth_keepsBottomBar() {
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

        composeRule.onNodeWithTag("shell-bottom-bar").assertIsDisplayed()
        composeRule.onNodeWithTag("shell-rail").assertDoesNotExist()
    }
}
