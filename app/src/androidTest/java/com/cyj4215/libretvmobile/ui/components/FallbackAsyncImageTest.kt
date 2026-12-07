package com.cyj4215.libretvmobile.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.cyj4215.libretvmobile.ui.LibreTvMobileTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class FallbackAsyncImageTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun fallbackImage_advancesWhenFirstCandidateFails() {
        composeRule.setContent {
            LibreTvMobileTheme {
                FallbackAsyncImage(
                    candidates = emptyList(),
                    contentDescription = "封面",
                )
            }
        }

        composeRule.onNodeWithText("封").assertIsDisplayed()
        assertEquals(1, nextFallbackIndex(0, 2))
        assertEquals(1, nextFallbackIndex(1, 2))
        assertEquals(true, hasMoreFallbackCandidates(0, 2))
        assertEquals(false, hasMoreFallbackCandidates(1, 2))
    }
}
