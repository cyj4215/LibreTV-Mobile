package com.cyj4215.libretvmobile.ui.screens.search

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.cyj4215.libretvmobile.ui.LibreTvMobileTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SearchScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun noSources_showsConfigurationAction() {
        var configureTapped = false
        composeRule.setContent {
            LibreTvMobileTheme {
                SearchScreen(
                    query = "繁花",
                    state = SearchUiState.NoSources,
                    onConfigureSources = { configureTapped = true },
                )
            }
        }

        composeRule.onNodeWithText("服务器没有可用片源").assertIsDisplayed()
        composeRule.onNodeWithText("去配置片源").performClick()
        assertTrue(configureTapped)
    }
}
