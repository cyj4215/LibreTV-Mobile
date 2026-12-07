package com.cyj4215.libretvmobile.ui.screens.home

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.cyj4215.libretvmobile.data.api.ImageMode
import com.cyj4215.libretvmobile.data.api.RecommendItem
import com.cyj4215.libretvmobile.ui.LibreTvMobileTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class HomeScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun discoverCard_clickInvokesSearchWithTitle() {
        var searched: String? = null
        composeRule.setContent {
            LibreTvMobileTheme {
                HomeScreen(
                    state = HomeUiState(
                        items = listOf(
                            RecommendItem(
                                id = "1",
                                title = "繁花",
                                rating = "8.7",
                                isTv = true,
                            ),
                        ),
                        loading = false,
                        imageMode = ImageMode.DIRECT,
                    ),
                    onSearch = { searched = it },
                )
            }
        }

        composeRule.onNodeWithText("繁花").performClick()

        assertEquals("繁花", searched)
    }
}
