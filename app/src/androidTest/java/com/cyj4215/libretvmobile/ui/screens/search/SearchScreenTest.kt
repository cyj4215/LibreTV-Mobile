package com.cyj4215.libretvmobile.ui.screens.search

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.cyj4215.libretvmobile.data.api.SearchFailure
import com.cyj4215.libretvmobile.data.api.SearchItem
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
    fun noSources_showsCinemaSourcesManagementAction() {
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

        composeRule.onNodeWithText("还没有可用的点播片源").assertIsDisplayed()
        composeRule.onNodeWithText("去片源管理").performClick()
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

    @Test
    fun clearButton_invokesClearCallback() {
        var cleared = 0
        composeRule.setContent {
            LibreTvMobileTheme {
                SearchScreen(
                    query = "繁花",
                    state = SearchUiState.Idle(emptyList()),
                    onClearQuery = { cleared++ },
                )
            }
        }

        composeRule.onNodeWithContentDescription("清除搜索词").assertIsDisplayed().performClick()

        assertTrue(cleared == 1)
    }

    @Test
    fun clearButton_hiddenWhenQueryBlank() {
        composeRule.setContent {
            LibreTvMobileTheme {
                SearchScreen(
                    query = "",
                    state = SearchUiState.Idle(listOf("繁花")),
                )
            }
        }

        composeRule.onNodeWithContentDescription("清除搜索词").assertDoesNotExist()
        composeRule.onNodeWithText("搜索").assertIsDisplayed()
    }

    @Test
    fun emptyResults_showEmptyStateAndConfigureAction() {
        var configured = false
        composeRule.setContent {
            LibreTvMobileTheme {
                SearchScreen(
                    query = "繁花",
                    state = SearchUiState.Success(groups = emptyList(), failedSources = 0),
                    onConfigureSources = { configured = true },
                )
            }
        }

        composeRule.onNodeWithText("没有找到相关影片").assertIsDisplayed()
        composeRule.onNodeWithText("去片源管理").assertIsDisplayed().performClick()

        assertTrue(configured)
    }

    @Test
    fun results_showMovieAndSourceSummary() {
        val groups = listOf(
            SearchGroup(
                title = "影片一",
                preferredItem = item("影片一", "源 A", "a", "1"),
                sources = listOf(
                    item("影片一", "源 A", "a", "1"),
                    item("影片一", "源 B", "b", "2"),
                ),
            ),
            SearchGroup(
                title = "影片二",
                preferredItem = item("影片二", "源 A", "a", "3"),
                sources = listOf(item("影片二", "源 A", "a", "3")),
            ),
        )
        composeRule.setContent {
            LibreTvMobileTheme {
                SearchScreen(
                    query = "影片",
                    state = SearchUiState.Success(groups = groups, failedSources = 0),
                )
            }
        }

        composeRule.onNodeWithText("找到 2 部影片 · 2 个来源").assertIsDisplayed()
    }

    private fun item(
        title: String,
        sourceName: String,
        sourceKey: String,
        vodId: String,
    ): SearchItem = SearchItem(
        sourceKey = sourceKey,
        sourceName = sourceName,
        sourceUrl = "",
        vodId = vodId,
        name = title,
        pic = "",
        typeName = "",
        year = "",
        area = "",
        remarks = "",
    )
}
