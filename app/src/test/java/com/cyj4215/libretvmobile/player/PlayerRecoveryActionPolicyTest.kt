package com.cyj4215.libretvmobile.player

import com.cyj4215.libretvmobile.player.PlaybackErrorKind.CODEC
import com.cyj4215.libretvmobile.player.PlaybackErrorKind.CONTAINER
import com.cyj4215.libretvmobile.player.PlaybackErrorKind.HTTP
import com.cyj4215.libretvmobile.player.PlaybackErrorKind.LIVE_OFFLINE
import com.cyj4215.libretvmobile.player.PlaybackErrorKind.MANIFEST
import com.cyj4215.libretvmobile.player.PlaybackErrorKind.NETWORK
import com.cyj4215.libretvmobile.player.PlaybackErrorKind.SESSION
import com.cyj4215.libretvmobile.player.PlaybackRecoveryAction.BACK
import com.cyj4215.libretvmobile.player.PlaybackRecoveryAction.RELOGIN
import com.cyj4215.libretvmobile.player.PlaybackRecoveryAction.RETRY
import com.cyj4215.libretvmobile.player.PlaybackRecoveryAction.RETRY_PROXY
import com.cyj4215.libretvmobile.player.PlaybackRecoveryAction.SWITCH_CHANNEL
import com.cyj4215.libretvmobile.player.PlaybackRecoveryAction.SWITCH_EPISODE
import com.cyj4215.libretvmobile.player.PlaybackRecoveryAction.SWITCH_SOURCE
import com.cyj4215.libretvmobile.player.PlaybackRecoveryAction.WEB_FALLBACK

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerRecoveryActionPolicyTest {
    @Test
    fun networkError_retriesThenUsesProxy() {
        val actions = policyActions(PlaybackErrorKind.NETWORK)

        assertEquals(PlaybackRecoveryAction.RETRY, actions.primary)
        assertEquals(PlaybackRecoveryAction.RETRY_PROXY, actions.secondary)
        assertTrue(PlaybackRecoveryAction.SWITCH_SOURCE in actions.all)
        assertTrue(PlaybackRecoveryAction.BACK in actions.all)
    }

    @Test
    fun sessionError_reloginThenBack() {
        val actions = policyActions(PlaybackErrorKind.SESSION)

        assertEquals(PlaybackRecoveryAction.RELOGIN, actions.primary)
        assertEquals(PlaybackRecoveryAction.BACK, actions.secondary)
    }

    @Test
    fun httpError_switchesSourceThenEpisode() {
        val actions = policyActions(PlaybackErrorKind.HTTP, hasNextEpisode = true)

        assertEquals(PlaybackRecoveryAction.SWITCH_SOURCE, actions.primary)
        assertEquals(PlaybackRecoveryAction.SWITCH_EPISODE, actions.secondary)
        assertTrue(PlaybackRecoveryAction.BACK in actions.all)
    }

    @Test
    fun containerError_prefersWebFallback() {
        val actions = policyActions(
            PlaybackErrorKind.CONTAINER,
            hasNextEpisode = true,
            webFallbackAvailable = true,
        )

        assertEquals(PlaybackRecoveryAction.WEB_FALLBACK, actions.primary)
        assertEquals(PlaybackRecoveryAction.SWITCH_SOURCE, actions.secondary)
        assertTrue(PlaybackRecoveryAction.SWITCH_EPISODE in actions.all)
    }

    @Test
    fun codecError_prefersWebFallback() {
        val actions = policyActions(
            PlaybackErrorKind.CODEC,
            hasNextEpisode = true,
            webFallbackAvailable = true,
        )

        assertEquals(PlaybackRecoveryAction.WEB_FALLBACK, actions.primary)
        assertEquals(PlaybackRecoveryAction.SWITCH_SOURCE, actions.secondary)
        assertTrue(PlaybackRecoveryAction.SWITCH_EPISODE in actions.all)
    }

    @Test
    fun manifestError_retriesProxyThenUsesWebFallback() {
        val actions = policyActions(
            PlaybackErrorKind.MANIFEST,
            hasNextEpisode = true,
            webFallbackAvailable = true,
        )

        assertEquals(PlaybackRecoveryAction.RETRY_PROXY, actions.primary)
        assertEquals(PlaybackRecoveryAction.WEB_FALLBACK, actions.secondary)
        assertTrue(PlaybackRecoveryAction.SWITCH_SOURCE in actions.all)
        assertTrue(PlaybackRecoveryAction.BACK in actions.all)
    }

    @Test
    fun liveOffline_switchesChannelThenRetries() {
        val actions = policyActions(PlaybackErrorKind.LIVE_OFFLINE, isLive = true)

        assertEquals(PlaybackRecoveryAction.SWITCH_CHANNEL, actions.primary)
        assertEquals(PlaybackRecoveryAction.RETRY, actions.secondary)
    }

    @Test
    fun liveNetwork_retriesThenSwitchesChannel() {
        val actions = policyActions(PlaybackErrorKind.NETWORK, isLive = true)

        assertEquals(PlaybackRecoveryAction.RETRY, actions.primary)
        assertEquals(PlaybackRecoveryAction.SWITCH_CHANNEL, actions.secondary)
    }

    @Test
    fun liveHttpError_switchesChannelThenRetries() {
        val actions = policyActions(
            PlaybackErrorKind.HTTP,
            isLive = true,
            hasNextEpisode = true,
        )

        assertEquals(PlaybackRecoveryAction.SWITCH_CHANNEL, actions.primary)
        assertEquals(PlaybackRecoveryAction.RETRY, actions.secondary)
        assertFalse(PlaybackRecoveryAction.SWITCH_SOURCE in actions.all)
        assertFalse(PlaybackRecoveryAction.SWITCH_EPISODE in actions.all)
    }

    @Test
    fun noSourceAlternative_neverOffersSwitchSource() {
        listOf(
            PlaybackErrorKind.NETWORK,
            PlaybackErrorKind.HTTP,
            PlaybackErrorKind.MANIFEST,
            PlaybackErrorKind.CONTAINER,
            PlaybackErrorKind.CODEC,
        ).forEach { kind ->
            val actions = policyActions(
                errorKind = kind,
                hasSourceAlternative = false,
                webFallbackAvailable = true,
            )

            assertFalse("$kind should not offer SWITCH_SOURCE", PlaybackRecoveryAction.SWITCH_SOURCE in actions.all)
            assertTrue("$kind should retain BACK", PlaybackRecoveryAction.BACK in actions.all)
        }
    }

    @Test
    fun noLiveChannel_neverOffersSwitchChannel() {
        listOf(
            PlaybackErrorKind.NETWORK,
            PlaybackErrorKind.HTTP,
            PlaybackErrorKind.MANIFEST,
            PlaybackErrorKind.CONTAINER,
            PlaybackErrorKind.CODEC,
            PlaybackErrorKind.LIVE_OFFLINE,
        ).forEach { kind ->
            val actions = policyActions(
                errorKind = kind,
                isLive = true,
                hasLiveChannel = false,
            )

            assertFalse("$kind should not offer SWITCH_CHANNEL", PlaybackRecoveryAction.SWITCH_CHANNEL in actions.all)
            assertTrue("$kind should retain BACK", PlaybackRecoveryAction.BACK in actions.all)
        }
    }

    @Test
    fun noNextEpisode_neverOffersSwitchEpisode() {
        listOf(PlaybackErrorKind.HTTP, PlaybackErrorKind.CONTAINER, PlaybackErrorKind.CODEC).forEach { kind ->
            val actions = policyActions(
                errorKind = kind,
                hasNextEpisode = false,
                webFallbackAvailable = true,
            )

            assertFalse("$kind should not offer SWITCH_EPISODE", PlaybackRecoveryAction.SWITCH_EPISODE in actions.all)
            assertTrue("$kind should retain BACK", PlaybackRecoveryAction.BACK in actions.all)
        }
    }

    @Test
    fun unavailableWebFallback_isNeverOffered() {
        listOf(PlaybackErrorKind.MANIFEST, PlaybackErrorKind.CONTAINER, PlaybackErrorKind.CODEC).forEach { kind ->
            val actions = policyActions(
                errorKind = kind,
                hasNextEpisode = true,
                webFallbackAvailable = false,
            )

            assertFalse("$kind should not offer WEB_FALLBACK", PlaybackRecoveryAction.WEB_FALLBACK in actions.all)
            assertTrue("$kind should retain BACK", PlaybackRecoveryAction.BACK in actions.all)
        }
    }

    @Test
    fun reloginUnavailable_fallsBackToBack() {
        val actions = policyActions(
            errorKind = PlaybackErrorKind.SESSION,
            reloginAvailable = false,
        )

        assertEquals(PlaybackRecoveryAction.BACK, actions.primary)
        assertNull(actions.secondary)
    }

    @Test
    fun unavailablePrimary_promotesNextAvailableAction() {
        val actions = policyActions(
            errorKind = PlaybackErrorKind.HTTP,
            hasSourceAlternative = false,
            hasNextEpisode = true,
        )

        assertEquals(PlaybackRecoveryAction.SWITCH_EPISODE, actions.primary)
        assertEquals(PlaybackRecoveryAction.BACK, actions.secondary)
    }

    @Test
    fun matrix_pinsPrimarySecondaryAndMoreForEveryBranch() {
        data class Case(
            val name: String,
            val kind: PlaybackErrorKind?,
            val isLive: Boolean = false,
            val hasNextEpisode: Boolean = true,
            val hasSourceAlternative: Boolean = true,
            val hasLiveChannel: Boolean = true,
            val webFallbackAvailable: Boolean = false,
            val primary: PlaybackRecoveryAction,
            val secondary: PlaybackRecoveryAction?,
            val more: List<PlaybackRecoveryAction> = emptyList(),
        )

        val cases = listOf(
            Case("unknown", null, primary = BACK, secondary = null),
            Case("session", SESSION, primary = RELOGIN, secondary = BACK),
            Case(
                "network vod",
                NETWORK,
                primary = RETRY,
                secondary = RETRY_PROXY,
                more = listOf(SWITCH_SOURCE, BACK),
            ),
            Case(
                "network live",
                NETWORK,
                isLive = true,
                primary = RETRY,
                secondary = SWITCH_CHANNEL,
                more = listOf(BACK),
            ),
            Case(
                "http vod next",
                HTTP,
                primary = SWITCH_SOURCE,
                secondary = SWITCH_EPISODE,
                more = listOf(BACK),
            ),
            Case(
                "http vod no next",
                HTTP,
                hasNextEpisode = false,
                primary = SWITCH_SOURCE,
                secondary = BACK,
            ),
            Case(
                "http live",
                HTTP,
                isLive = true,
                primary = SWITCH_CHANNEL,
                secondary = RETRY,
                more = listOf(BACK),
            ),
            Case(
                "manifest vod web",
                MANIFEST,
                webFallbackAvailable = true,
                primary = RETRY_PROXY,
                secondary = WEB_FALLBACK,
                more = listOf(SWITCH_SOURCE, BACK),
            ),
            Case(
                "manifest vod no web",
                MANIFEST,
                primary = RETRY_PROXY,
                secondary = SWITCH_SOURCE,
                more = listOf(BACK),
            ),
            Case(
                "manifest live",
                MANIFEST,
                isLive = true,
                primary = RETRY_PROXY,
                secondary = SWITCH_CHANNEL,
                more = listOf(BACK),
            ),
            Case(
                "container vod web next",
                CONTAINER,
                webFallbackAvailable = true,
                primary = WEB_FALLBACK,
                secondary = SWITCH_SOURCE,
                more = listOf(SWITCH_EPISODE, BACK),
            ),
            Case(
                "container vod web no next",
                CONTAINER,
                hasNextEpisode = false,
                webFallbackAvailable = true,
                primary = WEB_FALLBACK,
                secondary = SWITCH_SOURCE,
                more = listOf(BACK),
            ),
            Case(
                "container vod no web next",
                CONTAINER,
                primary = SWITCH_SOURCE,
                secondary = SWITCH_EPISODE,
                more = listOf(BACK),
            ),
            Case(
                "container vod no web no next",
                CONTAINER,
                hasNextEpisode = false,
                primary = SWITCH_SOURCE,
                secondary = BACK,
            ),
            Case(
                "container live web",
                CONTAINER,
                isLive = true,
                webFallbackAvailable = true,
                primary = WEB_FALLBACK,
                secondary = SWITCH_CHANNEL,
                more = listOf(BACK),
            ),
            Case(
                "container live no web",
                CONTAINER,
                isLive = true,
                primary = SWITCH_CHANNEL,
                secondary = RETRY,
                more = listOf(BACK),
            ),
            Case(
                "codec live no web",
                CODEC,
                isLive = true,
                primary = SWITCH_CHANNEL,
                secondary = RETRY,
                more = listOf(BACK),
            ),
            Case(
                "live offline",
                LIVE_OFFLINE,
                isLive = true,
                primary = SWITCH_CHANNEL,
                secondary = RETRY,
                more = listOf(BACK),
            ),
        )

        cases.forEach { case ->
            val actions = PlayerRecoveryActionPolicy.actions(
                errorKind = case.kind,
                isLive = case.isLive,
                hasNextEpisode = case.hasNextEpisode,
                hasSourceAlternative = case.hasSourceAlternative,
                hasLiveChannel = case.hasLiveChannel,
                webFallbackAvailable = case.webFallbackAvailable,
                reloginAvailable = true,
            )

            assertEquals("${case.name}: primary", case.primary, actions.primary)
            assertEquals("${case.name}: secondary", case.secondary, actions.secondary)
            assertEquals("${case.name}: more", case.more, actions.more)
        }
    }

    private fun policyActions(
        errorKind: PlaybackErrorKind?,
        isLive: Boolean = false,
        hasNextEpisode: Boolean = true,
        hasSourceAlternative: Boolean = true,
        hasLiveChannel: Boolean = true,
        webFallbackAvailable: Boolean = false,
        reloginAvailable: Boolean = true,
    ): PlayerRecoveryActions = PlayerRecoveryActionPolicy.actions(
        errorKind = errorKind,
        isLive = isLive,
        hasNextEpisode = hasNextEpisode,
        hasSourceAlternative = hasSourceAlternative,
        hasLiveChannel = hasLiveChannel,
        webFallbackAvailable = webFallbackAvailable,
        reloginAvailable = reloginAvailable,
    )

}
