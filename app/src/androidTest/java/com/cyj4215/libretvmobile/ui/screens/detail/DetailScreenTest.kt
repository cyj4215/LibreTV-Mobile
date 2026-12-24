package com.cyj4215.libretvmobile.ui.screens.detail

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.cyj4215.libretvmobile.data.api.SearchItem
import com.cyj4215.libretvmobile.data.api.VideoDetail
import com.cyj4215.libretvmobile.data.api.VideoInfo
import com.cyj4215.libretvmobile.data.local.WatchlistStatus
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

        composeRule.onNodeWithText("换源（1）").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("选择播放来源").assertIsDisplayed()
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

        composeRule.onNodeWithText("其他来源加载失败：搜索失败").assertIsDisplayed()
        composeRule.onNodeWithText("换源（1）").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("源 B").assertIsDisplayed()
    }

    @Test
    fun alternatives_sheetSelectionSwitchesSource() {
        val alternative = alternativeItem()
        var switched: SearchItem? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                DetailScreen(
                    state = successState(alternatives = listOf(alternative)),
                    onSwitchSource = { switched = it },
                )
            }
        }

        composeRule.onNodeWithText("换源（1）").performClick()
        composeRule.onNodeWithText("源 B").performClick()

        assertEquals(alternative, switched)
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

    @Test
    fun alternativesEmpty_showsNoAlternativesHint() {
        composeRule.setContent {
            LibreTvMobileTheme {
                DetailScreen(state = successState())
            }
        }

        composeRule.onNodeWithText("播放来源").assertIsDisplayed()
        composeRule.onNodeWithText("暂无可换来源").assertIsDisplayed()
        composeRule.onNodeWithText("换源（0）").assertDoesNotExist()
    }

    @Test
    fun watchlistStatus_showsCurrentStateAndRemoveAction() {
        var removed = 0
        composeRule.setContent {
            LibreTvMobileTheme {
                DetailScreen(
                    state = successState(
                        watchlistStatus = WatchlistStatus.WATCHING,
                        watchlistMessage = "已更新片单：在看",
                    ),
                    onRemoveFromWatchlist = { removed++ },
                )
            }
        }

        composeRule.onNodeWithText("已在片单：在看").assertIsDisplayed()
        composeRule.onNodeWithText("已更新片单：在看").assertIsDisplayed()
        composeRule.onNodeWithText("移出片单").assertIsDisplayed().performClick()

        assertEquals(1, removed)
    }

    @Test
    fun watchlistStatus_withoutEntry_hidesRemoveAction() {
        composeRule.setContent {
            LibreTvMobileTheme {
                DetailScreen(state = successState())
            }
        }

        composeRule.onNodeWithText("移出片单").assertDoesNotExist()
        composeRule.onNodeWithText("想看").assertIsDisplayed()
        composeRule.onNodeWithText("在看").assertIsDisplayed()
        composeRule.onNodeWithText("看完").assertIsDisplayed()
    }

    @Test
    fun watchlistStatus_clickStatusInvokesCallback() {
        val selected = mutableListOf<WatchlistStatus>()
        composeRule.setContent {
            LibreTvMobileTheme {
                DetailScreen(
                    state = successState(watchlistStatus = WatchlistStatus.WATCHING),
                    onAddToWatchlist = { selected += it },
                )
            }
        }

        composeRule.onNodeWithText("想看").performClick()
        composeRule.onNodeWithText("在看").performClick()

        assertEquals(
            listOf(WatchlistStatus.WANT_TO_WATCH, WatchlistStatus.WATCHING),
            selected,
        )
    }

    @Test
    fun errorState_keepsBackAndRetryActions() {
        var backs = 0
        var retries = 0
        composeRule.setContent {
            LibreTvMobileTheme {
                DetailScreen(
                    state = errorState(message = "来源不可用"),
                    onBack = { backs++ },
                    onRetry = { retries++ },
                )
            }
        }

        composeRule.onNodeWithText("来源不可用").assertIsDisplayed()
        composeRule.onNodeWithText("返回").performClick()
        composeRule.onNodeWithText("重试").performClick()

        assertEquals(1, backs)
        assertEquals(1, retries)
    }

    @Test
    fun errorState_listsAlternativesAndSwitchesSource() {
        val alternative = alternativeItem()
        var switched: SearchItem? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                DetailScreen(
                    state = errorState(
                        message = "来源不可用",
                        alternatives = listOf(alternative),
                    ),
                    onSwitchSource = { switched = it },
                )
            }
        }

        composeRule.onNodeWithText("其他来源").assertIsDisplayed()
        composeRule.onNodeWithText("源 B").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("换源到 源 B").performClick()

        assertEquals(alternative, switched)
    }

    @Test
    fun errorState_showsAlternativesLoading() {
        composeRule.setContent {
            LibreTvMobileTheme {
                DetailScreen(
                    state = errorState(message = "来源不可用", alternativesLoading = true),
                )
            }
        }

        composeRule.onNodeWithText("正在查找其他来源…").assertIsDisplayed()
        composeRule.onNodeWithText("查找其他来源").assertDoesNotExist()
    }

    @Test
    fun errorState_alternativeLookupError_retries() {
        var retries = 0
        composeRule.setContent {
            LibreTvMobileTheme {
                DetailScreen(
                    state = errorState(
                        message = "来源不可用",
                        alternativesError = "搜索失败",
                    ),
                    onRetryAlternatives = { retries++ },
                )
            }
        }

        composeRule.onNodeWithText("其他来源查找失败：搜索失败").assertIsDisplayed()
        composeRule.onNodeWithText("重试查找").performClick()

        assertEquals(1, retries)
    }

    @Test
    fun errorState_emptyAfterLookup_showsNoAlternatives() {
        composeRule.setContent {
            LibreTvMobileTheme {
                DetailScreen(
                    state = errorState(message = "来源不可用", alternativesLoaded = true),
                )
            }
        }

        composeRule.onNodeWithText("暂无其他来源").assertIsDisplayed()
        composeRule.onNodeWithText("查找其他来源").assertDoesNotExist()
    }

    @Test
    fun errorState_notSearched_offersManualLookup() {
        var retries = 0
        composeRule.setContent {
            LibreTvMobileTheme {
                DetailScreen(
                    state = errorState(message = "网络不可用"),
                    onRetryAlternatives = { retries++ },
                )
            }
        }

        composeRule.onNodeWithText("查找其他来源").assertIsDisplayed().performClick()

        assertEquals(1, retries)
    }

    private fun errorState(
        message: String,
        alternatives: List<SearchItem> = emptyList(),
        alternativesLoading: Boolean = false,
        alternativesError: String? = null,
        alternativesLoaded: Boolean = false,
    ): DetailUiState.Error = DetailUiState.Error(
        message = message,
        alternatives = alternatives,
        alternativesLoading = alternativesLoading,
        alternativesError = alternativesError,
        alternativesLoaded = alternativesLoaded,
    )

    private fun successState(
        sourceError: String? = null,
        alternativesLoading: Boolean = false,
        alternatives: List<SearchItem> = emptyList(),
        alternativesError: String? = null,
        watchlistStatus: WatchlistStatus? = null,
        watchlistMessage: String? = null,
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
        watchlistStatus = watchlistStatus,
        watchlistMessage = watchlistMessage,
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
