package com.cyj4215.libretvmobile.player

enum class PlaybackRecoveryAction {
    RETRY,
    RETRY_PROXY,
    SWITCH_SOURCE,
    SWITCH_EPISODE,
    SWITCH_CHANNEL,
    RELOGIN,
    WEB_FALLBACK,
    BACK,
}

data class PlayerRecoveryActions(
    val primary: PlaybackRecoveryAction,
    val secondary: PlaybackRecoveryAction? = null,
    val more: List<PlaybackRecoveryAction> = emptyList(),
)

object PlayerRecoveryActionPolicy {
    fun actions(
        errorKind: PlaybackErrorKind?,
        isLive: Boolean,
        hasNext: Boolean,
        webFallbackAvailable: Boolean,
    ): PlayerRecoveryActions = when (errorKind) {
        null -> PlayerRecoveryActions(primary = PlaybackRecoveryAction.BACK)
        PlaybackErrorKind.SESSION -> PlayerRecoveryActions(
            primary = PlaybackRecoveryAction.RELOGIN,
            secondary = PlaybackRecoveryAction.BACK,
        )

        PlaybackErrorKind.NETWORK -> {
            if (isLive) {
                PlayerRecoveryActions(
                    primary = PlaybackRecoveryAction.RETRY,
                    secondary = PlaybackRecoveryAction.SWITCH_CHANNEL,
                    more = listOf(PlaybackRecoveryAction.BACK),
                )
            } else {
                PlayerRecoveryActions(
                    primary = PlaybackRecoveryAction.RETRY,
                    secondary = PlaybackRecoveryAction.RETRY_PROXY,
                    more = listOf(PlaybackRecoveryAction.SWITCH_SOURCE, PlaybackRecoveryAction.BACK),
                )
            }
        }

        PlaybackErrorKind.HTTP -> {
            if (isLive) {
                PlayerRecoveryActions(
                    primary = PlaybackRecoveryAction.SWITCH_CHANNEL,
                    secondary = PlaybackRecoveryAction.RETRY,
                    more = listOf(PlaybackRecoveryAction.BACK),
                )
            } else {
                PlayerRecoveryActions(
                    primary = PlaybackRecoveryAction.SWITCH_SOURCE,
                    secondary = if (hasNext) {
                        PlaybackRecoveryAction.SWITCH_EPISODE
                    } else {
                        PlaybackRecoveryAction.BACK
                    },
                    more = if (hasNext) listOf(PlaybackRecoveryAction.BACK) else emptyList(),
                )
            }
        }

        PlaybackErrorKind.MANIFEST -> {
            if (isLive) {
                PlayerRecoveryActions(
                    primary = PlaybackRecoveryAction.RETRY_PROXY,
                    secondary = PlaybackRecoveryAction.SWITCH_CHANNEL,
                    more = listOf(PlaybackRecoveryAction.BACK),
                )
            } else if (webFallbackAvailable) {
                PlayerRecoveryActions(
                    primary = PlaybackRecoveryAction.RETRY_PROXY,
                    secondary = PlaybackRecoveryAction.WEB_FALLBACK,
                    more = listOf(PlaybackRecoveryAction.SWITCH_SOURCE, PlaybackRecoveryAction.BACK),
                )
            } else {
                PlayerRecoveryActions(
                    primary = PlaybackRecoveryAction.RETRY_PROXY,
                    secondary = PlaybackRecoveryAction.SWITCH_SOURCE,
                    more = listOf(PlaybackRecoveryAction.BACK),
                )
            }
        }

        PlaybackErrorKind.CONTAINER,
        PlaybackErrorKind.CODEC,
        -> when {
            isLive && webFallbackAvailable -> PlayerRecoveryActions(
                primary = PlaybackRecoveryAction.WEB_FALLBACK,
                secondary = PlaybackRecoveryAction.SWITCH_CHANNEL,
                more = listOf(PlaybackRecoveryAction.BACK),
            )

            isLive -> PlayerRecoveryActions(
                primary = PlaybackRecoveryAction.SWITCH_CHANNEL,
                secondary = PlaybackRecoveryAction.RETRY,
                more = listOf(PlaybackRecoveryAction.BACK),
            )

            webFallbackAvailable -> PlayerRecoveryActions(
                primary = PlaybackRecoveryAction.WEB_FALLBACK,
                secondary = PlaybackRecoveryAction.SWITCH_SOURCE,
                more = if (hasNext) {
                    listOf(PlaybackRecoveryAction.SWITCH_EPISODE, PlaybackRecoveryAction.BACK)
                } else {
                    listOf(PlaybackRecoveryAction.BACK)
                },
            )

            else -> PlayerRecoveryActions(
                primary = PlaybackRecoveryAction.SWITCH_SOURCE,
                secondary = if (hasNext) {
                    PlaybackRecoveryAction.SWITCH_EPISODE
                } else {
                    PlaybackRecoveryAction.BACK
                },
                more = if (hasNext) listOf(PlaybackRecoveryAction.BACK) else emptyList(),
            )
        }

        PlaybackErrorKind.LIVE_OFFLINE -> PlayerRecoveryActions(
            primary = PlaybackRecoveryAction.RETRY,
            secondary = PlaybackRecoveryAction.SWITCH_CHANNEL,
            more = listOf(PlaybackRecoveryAction.BACK),
        )
    }
}
