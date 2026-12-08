package com.cyj4215.libretvmobile.ui.components

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.cyj4215.libretvmobile.data.api.RecommendItem
import com.cyj4215.libretvmobile.ui.LibreTvMobileTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class DiscoverBannerTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun banner_showsTitleAndSearchAction() {
        composeRule.setContent {
            LibreTvMobileTheme {
                DiscoverBanner(
                    items = listOf(item("繁花"), item("沙丘 2")),
                    imageCandidates = { emptyList() },
                    onSearch = {},
                    autoAdvanceMillis = 0L,
                )
            }
        }

        composeRule.onNodeWithText("繁花").assertExists()
        composeRule.onNodeWithText("搜索片源 ›").assertExists()
    }

    @Test
    fun banner_searchActionInvokesCallback() {
        var searched: String? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                DiscoverBanner(
                    items = listOf(item("繁花"), item("沙丘 2")),
                    imageCandidates = { emptyList() },
                    onSearch = { searched = it },
                    autoAdvanceMillis = 0L,
                )
            }
        }

        composeRule.onNodeWithText("搜索片源 ›").performClick()

        assertEquals("繁花", searched)
    }

    @Test
    fun banner_tappingPosterInvokesSearch() {
        var searched: String? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                DiscoverBanner(
                    items = listOf(item("繁花"), item("沙丘 2")),
                    imageCandidates = { emptyList() },
                    onSearch = { searched = it },
                    autoAdvanceMillis = 0L,
                )
            }
        }

        composeRule.onNodeWithText("繁花").performClick()

        assertEquals("繁花", searched)
    }

    @Test
    fun banner_withoutCover_keepsTitleAndAction() {
        composeRule.setContent {
            LibreTvMobileTheme {
                DiscoverBanner(
                    items = listOf(item("无封面").copy(cover = ""), item("沙丘 2")),
                    imageCandidates = { emptyList() },
                    onSearch = {},
                    autoAdvanceMillis = 0L,
                )
            }
        }

        composeRule.onNodeWithText("无封面").assertExists()
        composeRule.onNodeWithText("搜索片源 ›").assertExists()
    }

    @Test
    fun banner_singleItem_doesNotAutoAdvance() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            LibreTvMobileTheme {
                DiscoverBanner(
                    items = listOf(item("繁花")),
                    imageCandidates = { emptyList() },
                    onSearch = {},
                    autoAdvanceMillis = 5_000L,
                )
            }
        }

        composeRule.mainClock.advanceTimeBy(6_000L)

        composeRule.onNodeWithText("繁花").assertExists()
        composeRule.onAllNodesWithText("搜索片源 ›").assertCountEquals(1)
    }

    @Test
    fun banner_emptyList_rendersNothing() {
        composeRule.setContent {
            LibreTvMobileTheme {
                DiscoverBanner(
                    items = emptyList(),
                    imageCandidates = { emptyList() },
                    onSearch = {},
                    autoAdvanceMillis = 0L,
                )
            }
        }

        composeRule.onNodeWithText("搜索片源 ›").assertDoesNotExist()
    }

    @Test
    fun banner_singleItem_showsSinglePage() {
        composeRule.setContent {
            LibreTvMobileTheme {
                DiscoverBanner(
                    items = listOf(item("繁花")),
                    imageCandidates = { emptyList() },
                    onSearch = {},
                    autoAdvanceMillis = 5_000L,
                )
            }
        }

        composeRule.onAllNodesWithText("搜索片源 ›").assertCountEquals(1)
    }

    private fun item(title: String) = RecommendItem(
        id = title,
        title = title,
        cover = "",
        rating = "8.7",
        isTv = true,
    )
}
