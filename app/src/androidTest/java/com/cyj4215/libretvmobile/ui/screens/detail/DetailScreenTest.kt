package com.cyj4215.libretvmobile.ui.screens.detail

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.cyj4215.libretvmobile.data.api.SearchItem
import com.cyj4215.libretvmobile.data.api.VideoDetail
import com.cyj4215.libretvmobile.data.api.VideoInfo
import com.cyj4215.libretvmobile.ui.LibreTvMobileTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class DetailScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun sourceError_keepsEpisodesVisible() {
        composeRule.setContent {
            LibreTvMobileTheme {
                DetailScreen(
                    state = successState(sourceError = "该来源暂不可用"),
                )
            }
        }

        composeRule.onNodeWithText("该来源暂不可用").assertIsDisplayed()
        composeRule.onNodeWithText("剧集（2）").assertIsDisplayed()
    }

    @Test
    fun alternativesLoading_doesNotShowFullPageLoading() {
        composeRule.setContent {
            LibreTvMobileTheme {
                DetailScreen(
                    state = successState(alternativesLoading = true),
                )
            }
        }

        composeRule.onNodeWithText("正在获取剧集信息…").assertDoesNotExist()
        composeRule.onNodeWithText("正在加载其他来源…").assertIsDisplayed()
        composeRule.onNodeWithText("剧集（2）").assertIsDisplayed()
    }

    @Test
    fun alternativesLoading_keepsExistingAlternativesVisible() {
        composeRule.setContent {
            LibreTvMobileTheme {
                DetailScreen(
                    state = successState(
                        alternatives = listOf(alternativeItem()),
                        alternativesLoading = true,
                    ),
                )
            }
        }

        composeRule.onNodeWithText("其他来源（1）").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("源 B").assertIsDisplayed()
    }

    @Test
    fun alternativesError_keepsExistingAlternativesVisible() {
        composeRule.setContent {
            LibreTvMobileTheme {
                DetailScreen(
                    state = successState(
                        alternatives = listOf(alternativeItem()),
                        alternativesError = "搜索失败",
                    ),
                )
            }
        }

        composeRule.onNodeWithText("其他来源（1）").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("源 B").assertIsDisplayed()
        composeRule.onNodeWithText("其他来源加载失败：搜索失败").assertIsDisplayed()
    }

    @Test
    fun sourceError_retryAndDismissAreWired() {
        var retried = 0
        var dismissed = 0
        composeRule.setContent {
            LibreTvMobileTheme {
                DetailScreen(
                    state = successState(sourceError = "该来源暂不可用"),
                    onRetrySource = { retried++ },
                    onDismissSourceError = { dismissed++ },
                )
            }
        }

        composeRule.onNodeWithText("重试").performClick()
        composeRule.onNodeWithText("关闭").performClick()

        assertEquals(1, retried)
        assertEquals(1, dismissed)
    }

    @Test
    fun alternativesError_retryActionIsWired() {
        var retries = 0
        composeRule.setContent {
            LibreTvMobileTheme {
                DetailScreen(
                    state = successState(alternativesError = "搜索失败"),
                    onRetryAlternatives = { retries++ },
                )
            }
        }

        composeRule.onNodeWithText("重试").performClick()

        assertEquals(1, retries)
    }

    private fun successState(
        sourceError: String? = null,
        alternativesLoading: Boolean = false,
        alternatives: List<SearchItem> = emptyList(),
        alternativesError: String? = null,
    ): DetailUiState.Success = DetailUiState.Success(
        detail = VideoDetail(
            episodes = listOf(
                "https://cdn.example.com/1.m3u8",
                "https://cdn.example.com/2.m3u8",
            ),
            info = VideoInfo(
                title = "测试剧集",
                cover = "",
                description = "",
                remarks = "更新中",
                year = "2026",
                area = "中国大陆",
                actor = "演员",
            ),
        ),
        currentItem = SearchItem(
            sourceKey = "a",
            sourceName = "源 A",
            sourceUrl = "https://a.example.com/api.php/provide/vod",
            vodId = "1",
            name = "测试剧集",
            pic = "",
            typeName = "剧情",
            year = "2026",
            area = "中国大陆",
            remarks = "更新中",
        ),
        alternatives = alternatives,
        sourceError = sourceError,
        alternativesLoading = alternativesLoading,
        alternativesError = alternativesError,
    )

    private fun alternativeItem(): SearchItem = SearchItem(
        sourceKey = "b",
        sourceName = "源 B",
        sourceUrl = "https://b.example.com/api.php/provide/vod",
        vodId = "2",
        name = "测试剧集",
        pic = "",
        typeName = "剧情",
        year = "2026",
        area = "中国大陆",
        remarks = "更新中",
    )
}
