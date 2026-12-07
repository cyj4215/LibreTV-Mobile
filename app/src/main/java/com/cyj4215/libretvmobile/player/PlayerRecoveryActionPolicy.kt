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
) {
    val all: List<PlaybackRecoveryAction>
        get() = listOfNotNull(primary, secondary) + more

    init {
        require(PlaybackRecoveryAction.BACK in all) {
            "Recovery actions must always retain BACK"
        }
    }
}

object PlayerRecoveryActionPolicy {
    fun actions(
        errorKind: PlaybackErrorKind?,
        isLive: Boolean,
        hasNextEpisode: Boolean,
        hasSourceAlternative: Boolean,
        hasLiveChannel: Boolean,
        webFallbackAvailable: Boolean,
        reloginAvailable: Boolean,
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
                    secondary = if (hasNextEpisode) {
                        PlaybackRecoveryAction.SWITCH_EPISODE
                    } else {
                        PlaybackRecoveryAction.BACK
                    },
                    more = if (hasNextEpisode) listOf(PlaybackRecoveryAction.BACK) else emptyList(),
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
                more = if (hasNextEpisode) {
                    listOf(PlaybackRecoveryAction.SWITCH_EPISODE, PlaybackRecoveryAction.BACK)
                } else {
                    listOf(PlaybackRecoveryAction.BACK)
                },
            )

            else -> PlayerRecoveryActions(
                primary = PlaybackRecoveryAction.SWITCH_SOURCE,
                secondary = if (hasNextEpisode) {
                    PlaybackRecoveryAction.SWITCH_EPISODE
                } else {
                    PlaybackRecoveryAction.BACK
                },
                more = if (hasNextEpisode) listOf(PlaybackRecoveryAction.BACK) else emptyList(),
            )
        }

        PlaybackErrorKind.LIVE_OFFLINE -> PlayerRecoveryActions(
            primary = PlaybackRecoveryAction.SWITCH_CHANNEL,
            secondary = PlaybackRecoveryAction.RETRY,
            more = listOf(PlaybackRecoveryAction.BACK),
        )
    }.withAvailableActions(
        hasSourceAlternative = hasSourceAlternative,
        hasNextEpisode = hasNextEpisode,
        hasLiveChannel = hasLiveChannel,
        webFallbackAvailable = webFallbackAvailable,
        reloginAvailable = reloginAvailable,
    )

    private fun PlayerRecoveryActions.withAvailableActions(
        hasSourceAlternative: Boolean,
        hasNextEpisode: Boolean,
        hasLiveChannel: Boolean,
        webFallbackAvailable: Boolean,
        reloginAvailable: Boolean,
    ): PlayerRecoveryActions {
        val available = all
            .filter { action ->
                when (action) {
                    PlaybackRecoveryAction.SWITCH_SOURCE -> hasSourceAlternative
                    PlaybackRecoveryAction.SWITCH_EPISODE -> hasNextEpisode
                    PlaybackRecoveryAction.SWITCH_CHANNEL -> hasLiveChannel
                    PlaybackRecoveryAction.WEB_FALLBACK -> webFallbackAvailable
                    PlaybackRecoveryAction.RELOGIN -> reloginAvailable
                    PlaybackRecoveryAction.RETRY,
                    PlaybackRecoveryAction.RETRY_PROXY,
                    PlaybackRecoveryAction.BACK,
                    -> true
                }
            }
            .distinct()
            .toMutableList()
        if (PlaybackRecoveryAction.BACK !in available) {
            available += PlaybackRecoveryAction.BACK
        }
        return PlayerRecoveryActions(
            primary = available.first(),
            secondary = available.getOrNull(1),
            more = available.drop(2),
        )
    }
}
