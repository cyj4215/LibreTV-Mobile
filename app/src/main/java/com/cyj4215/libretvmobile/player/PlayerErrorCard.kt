package com.cyj4215.libretvmobile.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun PlayerErrorCard(
    message: String,
    actions: PlayerRecoveryActions,
    onAction: (PlaybackRecoveryAction) -> Unit,
) {
    var moreExpanded by remember { mutableStateOf(false) }

    Card {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(text = message, color = MaterialTheme.colorScheme.error)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { onAction(actions.primary) }) {
                    Text(actions.primary.label)
                }
                actions.secondary?.let { action ->
                    TextButton(onClick = { onAction(action) }) {
                        Text(action.label)
                    }
                }
                if (actions.more.isNotEmpty()) {
                    Box {
                        TextButton(onClick = { moreExpanded = true }) {
                            Text("更多")
                        }
                        DropdownMenu(
                            expanded = moreExpanded,
                            onDismissRequest = { moreExpanded = false },
                        ) {
                            actions.more.forEach { action ->
                                DropdownMenuItem(
                                    text = { Text(action.label) },
                                    onClick = {
                                        moreExpanded = false
                                        onAction(action)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun PlayerRecoveryActions.withAvailableActions(
    canSwitchSource: Boolean = true,
    canSwitchEpisode: Boolean = true,
    canSwitchChannel: Boolean = true,
    canWebFallback: Boolean = true,
): PlayerRecoveryActions {
    val available = (listOf(primary) + listOfNotNull(secondary) + more)
        .filter { action ->
            when (action) {
                PlaybackRecoveryAction.SWITCH_SOURCE -> canSwitchSource
                PlaybackRecoveryAction.SWITCH_EPISODE -> canSwitchEpisode
                PlaybackRecoveryAction.SWITCH_CHANNEL -> canSwitchChannel
                PlaybackRecoveryAction.WEB_FALLBACK -> canWebFallback
                PlaybackRecoveryAction.RETRY,
                PlaybackRecoveryAction.RETRY_PROXY,
                PlaybackRecoveryAction.RELOGIN,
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

private val PlaybackRecoveryAction.label: String
    get() = when (this) {
        PlaybackRecoveryAction.RETRY -> "重试"
        PlaybackRecoveryAction.RETRY_PROXY -> "代理重试"
        PlaybackRecoveryAction.SWITCH_SOURCE -> "换源"
        PlaybackRecoveryAction.SWITCH_EPISODE -> "换集"
        PlaybackRecoveryAction.SWITCH_CHANNEL -> "换台"
        PlaybackRecoveryAction.RELOGIN -> "重新登录"
        PlaybackRecoveryAction.WEB_FALLBACK -> "网页兼容播放"
        PlaybackRecoveryAction.BACK -> "返回"
    }
