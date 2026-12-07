package com.cyj4215.libretvmobile.player

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.cyj4215.libretvmobile.data.local.ThemeMode
import com.cyj4215.libretvmobile.ui.LibreTvMobileTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class PlayerErrorCardTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun networkError_showsRetryAndProxy() {
        showCard(
            PlayerRecoveryActionPolicy.actions(
                errorKind = PlaybackErrorKind.NETWORK,
                isLive = false,
                hasNextEpisode = true,
                hasSourceAlternative = true,
                hasLiveChannel = false,
                webFallbackAvailable = false,
                reloginAvailable = true,
            ),
        )

        composeRule.onNodeWithText("重试").assertIsDisplayed()
        composeRule.onNodeWithText("代理重试").assertIsDisplayed()
        composeRule.onNodeWithText("换源").assertDoesNotExist()
    }

    @Test
    fun sessionError_showsReloginAndBack() {
        showCard(
            PlayerRecoveryActionPolicy.actions(
                errorKind = PlaybackErrorKind.SESSION,
                isLive = false,
                hasNextEpisode = false,
                hasSourceAlternative = false,
                hasLiveChannel = false,
                webFallbackAvailable = false,
                reloginAvailable = true,
            ),
        )

        composeRule.onNodeWithText("重新登录").assertIsDisplayed()
        composeRule.onNodeWithText("返回").assertIsDisplayed()
    }

    @Test
    fun codecError_showsWebFallback() {
        showCard(
            PlayerRecoveryActionPolicy.actions(
                errorKind = PlaybackErrorKind.CODEC,
                isLive = false,
                hasNextEpisode = true,
                hasSourceAlternative = true,
                hasLiveChannel = false,
                webFallbackAvailable = true,
                reloginAvailable = true,
            ),
        )

        composeRule.onNodeWithText("网页兼容播放").assertIsDisplayed()
        composeRule.onNodeWithText("换源").assertIsDisplayed()
        composeRule.onNodeWithText("换集").assertDoesNotExist()
    }

    @Test
    fun liveError_showsSwitchChannel() {
        showCard(
            PlayerRecoveryActionPolicy.actions(
                errorKind = PlaybackErrorKind.LIVE_OFFLINE,
                isLive = true,
                hasNextEpisode = false,
                hasSourceAlternative = false,
                hasLiveChannel = true,
                webFallbackAvailable = false,
                reloginAvailable = true,
            ),
        )

        composeRule.onNodeWithText("换台").assertIsDisplayed()
        composeRule.onNodeWithText("重试").assertIsDisplayed()
    }

    @Test
    fun unavailableActions_areHiddenFromMoreMenu() {
        showCard(
            actions = PlayerRecoveryActionPolicy.actions(
                errorKind = PlaybackErrorKind.NETWORK,
                isLive = false,
                hasNextEpisode = true,
                hasSourceAlternative = false,
                hasLiveChannel = false,
                webFallbackAvailable = false,
                reloginAvailable = true,
            ),
        )

        composeRule.onNodeWithText("更多").performClick()
        composeRule.onNodeWithText("换源").assertDoesNotExist()
        composeRule.onNodeWithText("返回").assertIsDisplayed()
    }

    @Test
    fun moreMenu_exposesSecondaryActions() {
        var selectedAction: PlaybackRecoveryAction? = null
        showCard(
            actions = PlayerRecoveryActionPolicy.actions(
                errorKind = PlaybackErrorKind.NETWORK,
                isLive = false,
                hasNextEpisode = true,
                hasSourceAlternative = true,
                hasLiveChannel = false,
                webFallbackAvailable = false,
                reloginAvailable = true,
            ),
            onAction = { selectedAction = it },
        )

        composeRule.onNodeWithText("更多").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("换源").assertIsDisplayed().performClick()

        assertEquals(PlaybackRecoveryAction.SWITCH_SOURCE, selectedAction)
    }

    @Test
    fun primaryAction_isWired() {
        var selectedAction: PlaybackRecoveryAction? = null
        showCard(
            actions = PlayerRecoveryActionPolicy.actions(
                errorKind = PlaybackErrorKind.NETWORK,
                isLive = false,
                hasNextEpisode = true,
                hasSourceAlternative = true,
                hasLiveChannel = false,
                webFallbackAvailable = false,
                reloginAvailable = true,
            ),
            onAction = { selectedAction = it },
        )

        composeRule.onNodeWithText("重试").performClick()

        assertEquals(PlaybackRecoveryAction.RETRY, selectedAction)
    }

    @Test
    fun secondaryAction_isWired() {
        var selectedAction: PlaybackRecoveryAction? = null
        showCard(
            actions = PlayerRecoveryActionPolicy.actions(
                errorKind = PlaybackErrorKind.NETWORK,
                isLive = false,
                hasNextEpisode = true,
                hasSourceAlternative = true,
                hasLiveChannel = false,
                webFallbackAvailable = false,
                reloginAvailable = true,
            ),
            onAction = { selectedAction = it },
        )

        composeRule.onNodeWithText("代理重试").performClick()

        assertEquals(PlaybackRecoveryAction.RETRY_PROXY, selectedAction)
    }

    @Test
    fun backOnlyInMoreMenu_staysReachable() {
        showCard(
            PlayerRecoveryActionPolicy.actions(
                errorKind = PlaybackErrorKind.HTTP,
                isLive = false,
                hasNextEpisode = true,
                hasSourceAlternative = true,
                hasLiveChannel = false,
                webFallbackAvailable = false,
                reloginAvailable = true,
            ),
        )

        composeRule.onNodeWithText("更多").performClick()
        composeRule.onNodeWithText("返回").assertIsDisplayed()
    }

    @Test
    fun backAsSecondary_isVisibleWithoutMoreMenu() {
        showCard(
            PlayerRecoveryActionPolicy.actions(
                errorKind = PlaybackErrorKind.HTTP,
                isLive = false,
                hasNextEpisode = false,
                hasSourceAlternative = true,
                hasLiveChannel = false,
                webFallbackAvailable = false,
                reloginAvailable = true,
            ),
        )

        composeRule.onNodeWithText("返回").assertIsDisplayed()
    }

    private fun showCard(
        actions: PlayerRecoveryActions,
        onAction: (PlaybackRecoveryAction) -> Unit = {},
    ) {
        composeRule.setContent {
            LibreTvMobileTheme(themeMode = ThemeMode.INK) {
                PlayerErrorCard(
                    message = "播放失败",
                    actions = actions,
                    onAction = onAction,
                )
            }
        }
    }
}
