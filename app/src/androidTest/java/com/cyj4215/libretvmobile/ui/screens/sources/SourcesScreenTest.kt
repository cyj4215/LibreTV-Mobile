package com.cyj4215.libretvmobile.ui.screens.sources

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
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
            "可以在上方导入直连片源，点击右上角“添加”手动填写 CMS API 地址，或在服务端配置默认片源后刷新。",
        ).assertIsDisplayed()
    }

    @Test
    fun directSection_empty_showsImportGuideAndButton() {
        composeRule.setContent {
            LibreTvMobileTheme {
                SourcesScreen(state = SourcesUiState.Success(sources = emptyList()))
            }
        }
        composeRule.onNodeWithText("直连片源").assertIsDisplayed()
        composeRule.onNodeWithText("还没有直连片源。粘贴 LibreTV 源配置 JSON，或添加订阅链接导入。").assertIsDisplayed()
        composeRule.onNodeWithText("导入配置").assertIsDisplayed()
    }

    @Test
    fun directSource_showsDirectBadgeHttpWarningAndDeletes() {
        val direct = SourceConfig(
            id = "direct-1",
            key = "direct-1",
            name = "直连源",
            url = "http://direct.example.com/api.php/provide/vod",
            origins = setOf(SourceOrigin.DIRECT),
        )
        var deletedId: String? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                SourcesScreen(
                    state = SourcesUiState.Success(sources = listOf(direct)),
                    onDeleteDirectSource = { deletedId = it },
                )
            }
        }
        composeRule.onNodeWithText("直连").assertIsDisplayed()
        composeRule.onNodeWithText("HTTP 地址不加密").assertIsDisplayed()
        composeRule.onAllNodesWithText("删除")[0].performClick()
        composeRule.onNodeWithText("删除片源").assertIsDisplayed()
        composeRule.onAllNodesWithText("删除")
            .fetchSemanticsNodes()
            .lastIndex
            .let { last -> composeRule.onAllNodesWithText("删除")[last].performClick() }
        assertEquals("direct-1", deletedId)
    }

    @Test
    fun importDialog_validatesAndShowsInlineError() {
        var capturedText: String? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                SourcesScreen(
                    state = SourcesUiState.Success(sources = emptyList()),
                    onImportDirectJson = { text, onResult ->
                        capturedText = text
                        onResult("订阅内容格式不正确（缺少 sources 数组）")
                    },
                )
            }
        }
        composeRule.onNodeWithText("导入配置").performClick()
        composeRule.onNodeWithText("导入直连片源").assertIsDisplayed()
        composeRule.onNodeWithText("导入").performClick()
        composeRule.onNodeWithText("请粘贴 LibreTV 源配置 JSON").assertIsDisplayed()
        composeRule.onNodeWithTag("direct-json-input").performTextInput("{\"sources\":[]}")
        composeRule.onNodeWithText("导入").performClick()
        composeRule.onNodeWithText("订阅内容格式不正确（缺少 sources 数组）").assertIsDisplayed()
        assertEquals("{\"sources\":[]}", capturedText)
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
