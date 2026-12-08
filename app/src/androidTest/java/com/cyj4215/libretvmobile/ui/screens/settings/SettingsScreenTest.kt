package com.cyj4215.libretvmobile.ui.screens.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.cyj4215.libretvmobile.data.local.PlaybackSettings
import com.cyj4215.libretvmobile.data.local.ServerCapabilities
import com.cyj4215.libretvmobile.data.local.ServerProfile
import com.cyj4215.libretvmobile.data.local.ThemeMode
import com.cyj4215.libretvmobile.ui.LibreTvMobileTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SettingsScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun settings_hasNoClearHistoryButton() {
        composeRule.setContent {
            LibreTvMobileTheme {
                SettingsScreen(state = successState())
            }
        }

        composeRule.onNodeWithText("清空观看记录").assertDoesNotExist()
    }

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

    @Test
    fun settings_showActualServerVersion() {
        composeRule.setContent {
            LibreTvMobileTheme {
                SettingsScreen(state = successState())
            }
        }

        composeRule.onNodeWithText("2.25.0", substring = true).assertIsDisplayed()
    }

    @Test
    fun settings_showCapabilities() {
        composeRule.setContent {
            LibreTvMobileTheme {
                SettingsScreen(state = successState())
            }
        }

        composeRule.onNodeWithText("API 能力", substring = true).assertIsDisplayed()
    }

    @Test
    fun settings_showCheckUpdateButton() {
        composeRule.setContent {
            LibreTvMobileTheme {
                SettingsScreen(state = successState())
            }
        }

        composeRule.onNodeWithText("检查更新").assertIsDisplayed()
    }

    @Test
    fun settings_showShareDiagnosticsButton() {
        composeRule.setContent {
            LibreTvMobileTheme {
                SettingsScreen(state = successState())
            }
        }

        composeRule.onNodeWithText("复制诊断信息").assertIsDisplayed()
    }

    @Test
    fun settings_showExportAndImportButtons() {
        composeRule.setContent {
            LibreTvMobileTheme {
                SettingsScreen(state = successState())
            }
        }

        composeRule.onNodeWithText("导出数据").assertIsDisplayed()
        composeRule.onNodeWithText("导入数据").assertIsDisplayed()
    }

    @Test
    fun importFailure_showsErrorAndKeepsExistingData() {
        composeRule.setContent {
            LibreTvMobileTheme {
                SettingsScreen(
                    state = successState().copy(
                        localDataMessage = "导入失败：导入文件为空",
                        localDataError = true,
                    ),
                )
            }
        }

        composeRule.onNodeWithText("导入失败：导入文件为空").assertIsDisplayed()
        composeRule.onNodeWithText("https://tv.example.com").assertIsDisplayed()
    }

    private fun successState(): SettingsUiState.Success = SettingsUiState.Success(
        serverUrl = "https://tv.example.com",
        settings = PlaybackSettings(),
        historyCount = 2,
        themeMode = ThemeMode.PAPER,
        serverProfile = ServerProfile(
            version = "2.25.0",
            capabilities = ServerCapabilities(true, true, false),
            lastCheckedAt = 1_000L,
        ),
        sourceCount = 3,
        liveSourceCount = 1,
    )
}
