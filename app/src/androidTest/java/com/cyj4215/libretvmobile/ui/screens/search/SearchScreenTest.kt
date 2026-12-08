package com.cyj4215.libretvmobile.ui.screens.search

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.cyj4215.libretvmobile.data.api.SearchFailure
import com.cyj4215.libretvmobile.ui.LibreTvMobileTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SearchScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun searchButton_triggersSearch() {
        var searched = false
        composeRule.setContent {
            LibreTvMobileTheme {
                SearchScreen(
                    query = "繁花",
                    state = SearchUiState.Idle(emptyList()),
                    onSearch = { searched = true },
                )
            }
        }

        composeRule.onNodeWithText("搜索").performClick()

        assertTrue(searched)
    }

    @Test
    fun searchPage_hasNoBackButton() {
        composeRule.setContent {
            LibreTvMobileTheme {
                SearchScreen(
                    query = "繁花",
                    state = SearchUiState.Idle(emptyList()),
                )
            }
        }

        composeRule.onNodeWithText("返回").assertDoesNotExist()
    }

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

    @Test
    fun failureDetails_showSourceNames() {
        composeRule.setContent {
            LibreTvMobileTheme {
                SearchScreen(
                    query = "繁花",
                    state = SearchUiState.Success(
                        groups = emptyList(),
                        failedSources = 1,
                        failures = listOf(SearchFailure("broken", "坏源", "timeout")),
                    ),
                )
            }
        }

        composeRule.onNodeWithText("坏源").assertIsDisplayed()
        composeRule.onNodeWithText("timeout").assertIsDisplayed()
    }

    @Test
    fun retryFailedButton_visibleWhenFailuresExist() {
        composeRule.setContent {
            LibreTvMobileTheme {
                SearchScreen(
                    query = "繁花",
                    state = SearchUiState.Success(
                        groups = emptyList(),
                        failedSources = 1,
                        failures = listOf(SearchFailure("broken", "坏源", "timeout")),
                    ),
                )
            }
        }

        composeRule.onNodeWithText("重试失败源").assertIsDisplayed()
    }

    @Test
    fun recentQueries_visibleInIdleState() {
        composeRule.setContent {
            LibreTvMobileTheme {
                SearchScreen(
                    query = "",
                    state = SearchUiState.Idle(listOf("繁花", "三体")),
                )
            }
        }

        composeRule.onNodeWithText("繁花").assertIsDisplayed()
        composeRule.onNodeWithText("三体").assertIsDisplayed()
    }
}
