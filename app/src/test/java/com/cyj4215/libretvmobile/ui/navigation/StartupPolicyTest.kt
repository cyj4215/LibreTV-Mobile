package com.cyj4215.libretvmobile.ui.navigation

import com.cyj4215.libretvmobile.data.api.AppStatus
import com.cyj4215.libretvmobile.data.repository.ConnectResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class StartupPolicyTest {
    @Test
    fun noServer_opensSetupWithoutProbing() = runTest {
        var probes = 0

        val result = resolveStartup(
            serverUrl = "",
            hasSession = false,
            probe = { probes++; ConnectResult.Connected(status()) },
        )

        assertEquals(StartupResolution.Setup(), result)
        assertEquals(0, probes)
    }

    @Test
    fun savedServerWithoutSession_opensSetupWithoutProbing() = runTest {
        var probes = 0

        val result = resolveStartup(
            serverUrl = "https://tv.example.com",
            hasSession = false,
            probe = { probes++; ConnectResult.Connected(status()) },
        )

        assertEquals(StartupResolution.Setup(), result)
        assertEquals(0, probes)
    }

    @Test
    fun savedSessionConnected_opensMain() = runTest {
        var probes = 0

        val result = resolveStartup(
            serverUrl = "https://tv.example.com",
            hasSession = true,
            probe = { probes++; ConnectResult.Connected(status()) },
        )

        assertEquals(StartupResolution.Main, result)
        assertEquals(1, probes)
    }

    @Test
    fun savedSessionPasswordRequired_opensExpiredSetup() = runTest {
        val result = resolveStartup(
            serverUrl = "https://tv.example.com",
            hasSession = true,
            probe = { ConnectResult.PasswordRequired("https://tv.example.com") },
        )

        assertEquals(StartupResolution.Setup(sessionExpired = true), result)
    }

    @Test
    fun savedSessionUnauthorized_opensExpiredSetup() = runTest {
        val result = resolveStartup(
            serverUrl = "https://tv.example.com",
            hasSession = true,
            probe = {
                ConnectResult.Failure(
                    message = "登录已过期，请重新登录",
                    requiresLogin = true,
                    baseUrl = "https://tv.example.com",
                )
            },
        )

        assertEquals(StartupResolution.Setup(sessionExpired = true), result)
    }

    @Test
    fun savedSessionNetworkFailure_opensMain() = runTest {
        val result = resolveStartup(
            serverUrl = "https://tv.example.com",
            hasSession = true,
            probe = {
                ConnectResult.Failure(
                    message = "网络请求失败",
                    baseUrl = "https://tv.example.com",
                )
            },
        )

        assertEquals(StartupResolution.Main, result)
    }

    @Test
    fun probeNotConfigured_opensSetupWithoutExpiredNotice() = runTest {
        val result = resolveStartup(
            serverUrl = "https://tv.example.com",
            hasSession = true,
            probe = { ConnectResult.NotConfigured },
        )

        assertEquals(StartupResolution.Setup(sessionExpired = false), result)
    }

    @Test
    fun slowProbe_timesOutToMain() = runTest {
        val result = resolveStartup(
            serverUrl = "https://tv.example.com",
            hasSession = true,
            timeoutMs = 2_000,
            probe = {
                delay(10_000)
                ConnectResult.Connected(status())
            },
        )

        assertEquals(StartupResolution.Main, result)
    }

    private fun status(): AppStatus = AppStatus(
        passwordRequired = true,
        verified = true,
        version = "2.24.3",
        defaultSources = emptyList(),
        defaultSubscriptions = emptyList(),
    )
}
