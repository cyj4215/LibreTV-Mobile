package com.cyj4215.libretvmobile.ui.screens.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.cyj4215.libretvmobile.data.local.PlaybackSettings
import com.cyj4215.libretvmobile.data.local.ThemeMode
import com.cyj4215.libretvmobile.ui.LibreTvMobileTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SettingsScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun settingsScreen_themeOptionsAreDisplayed() {
        composeRule.setContent {
            LibreTvMobileTheme {
                SettingsScreen(
                    state = SettingsUiState.Success(
                        serverUrl = "https://tv.example.com",
                        settings = PlaybackSettings(),
                        historyCount = 2,
                        themeMode = ThemeMode.PAPER,
                    ),
                )
            }
        }

        composeRule.onNodeWithText("纸上影单").assertIsDisplayed()
        composeRule.onNodeWithText("墨黑").assertIsDisplayed()
        composeRule.onNodeWithText("跟随系统").assertIsDisplayed()
    }

    @Test
    fun settingsScreen_selectingInkReportsThemeMode() {
        var selected: ThemeMode? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                SettingsScreen(
                    state = SettingsUiState.Success(
                        serverUrl = "https://tv.example.com",
                        settings = PlaybackSettings(),
                        historyCount = 0,
                        themeMode = ThemeMode.PAPER,
                    ),
                    onThemeModeChanged = { selected = it },
                )
            }
        }

        composeRule.onNodeWithText("墨黑").performClick()

        assertEquals(ThemeMode.INK, selected)
    }
}
