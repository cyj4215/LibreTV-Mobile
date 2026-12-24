package com.cyj4215.libretvmobile.ui.navigation

import com.cyj4215.libretvmobile.data.repository.ConnectResult
import kotlinx.coroutines.withTimeoutOrNull

/** How long launch waits for a saved-session probe before entering the app optimistically. */
internal const val STARTUP_PROBE_TIMEOUT_MS = 2_000L

internal sealed interface StartupResolution {
    data class Setup(val sessionExpired: Boolean = false) : StartupResolution
    data object Main : StartupResolution
}

/**
 * Decides the first screen for an app launch.
 *
 * A saved server + session is enough to skip the connection form: validate in the background
 * of the launch screen for at most [timeoutMs], then open Discover. Expired or rejected
 * credentials route to the password form; network failures and slow probes enter Discover
 * with cached data so the user never gets stuck on the connection screen.
 */
internal suspend fun resolveStartup(
    serverUrl: String,
    hasSession: Boolean,
    probe: suspend () -> ConnectResult,
    timeoutMs: Long = STARTUP_PROBE_TIMEOUT_MS,
): StartupResolution {
    if (serverUrl.isBlank() || !hasSession) return StartupResolution.Setup()
    val result = withTimeoutOrNull(timeoutMs) { probe() }
    return when (result) {
        null -> StartupResolution.Main
        is ConnectResult.Connected -> StartupResolution.Main
        is ConnectResult.NotConfigured -> StartupResolution.Setup()
        is ConnectResult.PasswordRequired -> StartupResolution.Setup(sessionExpired = true)
        is ConnectResult.Failure -> if (result.requiresLogin) {
            StartupResolution.Setup(sessionExpired = true)
        } else {
            StartupResolution.Main
        }
    }
}
