package com.cyj4215.libretvmobile.player

import androidx.media3.common.PlaybackException

data class PlaybackSequence(
    val episodeCount: Int,
    var currentIndex: Int = 0,
) {
    fun canGoNext(): Boolean = episodeCount > 0 && currentIndex < episodeCount - 1

    fun canGoPrevious(): Boolean = episodeCount > 0 && currentIndex > 0

    fun advance(): Int? {
        if (!canGoNext()) return null
        currentIndex += 1
        return currentIndex
    }

    fun previous(): Int? {
        if (!canGoPrevious()) return null
        currentIndex -= 1
        return currentIndex
    }
}

sealed interface RecoveryDecision {
    data object RetryProxy : RecoveryDecision
    data object WaitForUser : RecoveryDecision
    data object TryNextEpisode : RecoveryDecision
}

object PlayerErrorRecovery {
    fun decide(error: PlaybackException, alreadyProxied: Boolean): RecoveryDecision =
        decide(error.errorCode, alreadyProxied)

    fun decide(errorCode: Int, alreadyProxied: Boolean): RecoveryDecision {
        if (errorCode == PlaybackException.ERROR_CODE_END_OF_PLAYLIST) return RecoveryDecision.TryNextEpisode
        return if (ProxyFallbackPolicy.shouldProxyRetry(errorCode, alreadyProxied)) {
            RecoveryDecision.RetryProxy
        } else {
            RecoveryDecision.WaitForUser
        }
    }
}
