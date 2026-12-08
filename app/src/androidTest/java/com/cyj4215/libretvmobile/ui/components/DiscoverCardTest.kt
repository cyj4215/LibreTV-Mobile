package com.cyj4215.libretvmobile.ui.components

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.cyj4215.libretvmobile.data.api.RecommendItem
import com.cyj4215.libretvmobile.ui.LibreTvMobileTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class DiscoverCardTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun card_clickInvokesSearchWithTitle() {
        var searched: String? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                DiscoverCard(
                    item = item(title = "繁花", rating = "8.7"),
                    imageCandidates = emptyList(),
                    onSearch = { searched = it },
                )
            }
        }

        composeRule.onNodeWithText("繁花").performClick()

        assertEquals("繁花", searched)
    }

    @Test
    fun card_withRating_showsBadgeAndMeta() {
        composeRule.setContent {
            LibreTvMobileTheme {
                DiscoverCard(
                    item = item(title = "繁花", rating = "8.7"),
                    imageCandidates = emptyList(),
                    onSearch = {},
                )
            }
        }

        composeRule.onNodeWithText("8.7").assertExists()
        composeRule.onNodeWithText("剧集 · 豆瓣 8.7").assertExists()
    }

    @Test
    fun card_withoutRating_hidesRatingBadge() {
        composeRule.setContent {
            LibreTvMobileTheme {
                DiscoverCard(
                    item = item(title = "无评分", rating = null),
                    imageCandidates = emptyList(),
                    onSearch = {},
                )
            }
        }

        composeRule.onNodeWithText("剧集").assertExists()
        composeRule.onNodeWithText("豆瓣", substring = true).assertDoesNotExist()
    }

    @Test
    fun card_withoutCover_showsTitleInitial() {
        composeRule.setContent {
            LibreTvMobileTheme {
                DiscoverCard(
                    item = item(title = "繁花", rating = null),
                    imageCandidates = emptyList(),
                    onSearch = {},
                )
            }
        }

        composeRule.onNodeWithText("繁").assertExists()
    }

    private fun item(title: String, rating: String?) = RecommendItem(
        id = title,
        title = title,
        cover = "",
        rating = rating,
        isTv = true,
    )
}
