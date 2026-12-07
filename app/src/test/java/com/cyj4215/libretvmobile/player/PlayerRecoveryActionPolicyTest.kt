package com.cyj4215.libretvmobile.player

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
