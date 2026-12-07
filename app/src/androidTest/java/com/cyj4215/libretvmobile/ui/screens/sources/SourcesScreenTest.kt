package com.cyj4215.libretvmobile.ui.screens.sources

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.data.local.SourceHealth
import com.cyj4215.libretvmobile.ui.LibreTvMobileTheme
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
