package com.cyj4215.libretvmobile.ui.screens.sources

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.data.local.SourceHealth
import com.cyj4215.libretvmobile.ui.LibreTvMobileTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SourcesScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun sourceRow_showsHealthLabel() {
        val source = source("手动源", origins = setOf(SourceOrigin.MANUAL))
        composeRule.setContent {
            LibreTvMobileTheme {
                SourcesScreen(
                    state = SourcesUiState.Success(
                        sources = listOf(source),
                        healthBySourceId = mapOf(
                            source.id to SourceHealth(
                                lastCheckedAt = 2_000L,
                                lastSuccessAt = 2_000L,
                            ),
                        ),
                    ),
                )
            }
        }

        composeRule.onNodeWithText("可用").assertIsDisplayed()
    }

    @Test
    fun manualSource_showsEditAndDelete() {
        val source = source("手动源", origins = setOf(SourceOrigin.MANUAL))
        composeRule.setContent {
            LibreTvMobileTheme {
                SourcesScreen(state = SourcesUiState.Success(sources = listOf(source)))
            }
        }

        composeRule.onNodeWithText("编辑").assertIsDisplayed()
        composeRule.onNodeWithText("删除").assertIsDisplayed()
    }

    @Test
    fun serverSource_hidesDelete() {
        val source = source("服务端源", origins = setOf(SourceOrigin.SERVER_DEFAULT))
        composeRule.setContent {
            LibreTvMobileTheme {
                SourcesScreen(state = SourcesUiState.Success(sources = listOf(source)))
            }
        }

        composeRule.onNodeWithText("删除").assertDoesNotExist()
    }

    @Test
    fun testAll_buttonInvokesCallback() {
        val source = source("服务端源", origins = setOf(SourceOrigin.SERVER_DEFAULT))
        var clicks = 0
        composeRule.setContent {
            LibreTvMobileTheme {
                SourcesScreen(
                    state = SourcesUiState.Success(sources = listOf(source)),
                    onTestAll = { clicks += 1 },
                )
            }
        }

        composeRule.onNodeWithText("测试全部").assertIsDisplayed().performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun testAll_inProgress_showsTestingLabelAndDisablesButtons() {
        val pending = source("待测源", origins = setOf(SourceOrigin.SERVER_DEFAULT))
        val finished = source("已测源", origins = setOf(SourceOrigin.SERVER_DEFAULT))
        var testAllClicks = 0
        var singleTestClicks = 0
        composeRule.setContent {
            LibreTvMobileTheme {
                SourcesScreen(
                    state = SourcesUiState.Success(
                        sources = listOf(pending, finished),
                        testingIds = setOf(pending.id),
                        testingAll = true,
                    ),
                    onTest = { singleTestClicks += 1 },
                    onTestAll = { testAllClicks += 1 },
                )
            }
        }

        composeRule.onNodeWithText("正在测试…").assertIsDisplayed().assertIsNotEnabled()
        composeRule.onNodeWithText("测试中…").assertIsNotEnabled()
        composeRule.onNodeWithText("测试").assertIsNotEnabled()
        assertEquals(0, testAllClicks)
        assertEquals(0, singleTestClicks)
    }

    @Test
    fun singleTestInProgress_disablesTestAll() {
        val testing = source("测试中的源", origins = setOf(SourceOrigin.SERVER_DEFAULT))
        composeRule.setContent {
            LibreTvMobileTheme {
                SourcesScreen(
                    state = SourcesUiState.Success(
                        sources = listOf(testing),
                        testingIds = setOf(testing.id),
                    ),
                )
            }
        }

        composeRule.onNodeWithText("测试全部").assertIsNotEnabled()
        composeRule.onNodeWithText("测试中…").assertIsNotEnabled()
    }

    @Test
    fun emptySources_disablesTestAll() {
        composeRule.setContent {
            LibreTvMobileTheme {
                SourcesScreen(state = SourcesUiState.Success(sources = emptyList()))
            }
        }

        composeRule.onNodeWithText("测试全部").assertIsNotEnabled()
    }

    @Test
    fun emptySources_showsUserFriendlyEmptyCopyWithoutInternalConfig() {
        composeRule.setContent {
            LibreTvMobileTheme {
                SourcesScreen(state = SourcesUiState.Success(sources = emptyList()))
            }
        }

        composeRule.onNodeWithText("还没有可用的点播片源").assertIsDisplayed()
        composeRule.onNodeWithText(
            "可以点击右上角“添加”手动填写 CMS API 地址，或在服务端配置默认片源后刷新。",
        ).assertIsDisplayed()
    }

    private fun source(
        name: String,
        origins: Set<SourceOrigin>,
    ): SourceConfig = SourceConfig(
        id = "source-$name",
        key = "source-$name",
        name = name,
        url = "https://source.example.com/api.php/provide/vod",
        origins = origins,
    )
}
