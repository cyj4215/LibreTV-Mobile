package com.cyj4215.libretvmobile.ui.navigation

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.test.core.app.ApplicationProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.cyj4215.libretvmobile.LibreTvApplication
import com.cyj4215.libretvmobile.data.api.AppStatus
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.data.repository.ConnectResult
import com.cyj4215.libretvmobile.data.repository.ConnectionRepository
import com.cyj4215.libretvmobile.player.PlaybackRequest
import com.cyj4215.libretvmobile.ui.LibreTvMobileTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class AppNavHostTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val container = ApplicationProvider
        .getApplicationContext<LibreTvApplication>()
        .container

    @After
    fun clearStartupAndPendingState() {
        runBlocking {
            container.preferences.clearServerConfig()
            container.sessionStore.clear()
        }
        container.playbackRecoveryStore.clear()
    }

    @Test
    fun savedSession_opensDiscoverWithoutShowingSetup() {
        seedSavedSession()
        var launchCount = 0

        composeRule.setContent {
            LibreTvMobileTheme {
                AppNavHost(
                    container = container,
                    setupRepository = ConnectedRepository,
                    launchPlayback = { launchCount++ },
                    discoverContent = { Text("Discover stub") },
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Discover stub").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("Discover stub").assertIsDisplayed()
        composeRule.onNodeWithText("连接 LibreTV").assertDoesNotExist()
        composeRule.onNodeWithText("正在进入…").assertDoesNotExist()
        assertEquals(0, launchCount)
    }

    @Test
    fun bottomBar_returnsToDiscoverFromSearch() {
        seedSavedSession()

        composeRule.setContent {
            LibreTvMobileTheme {
                AppNavHost(
                    container = container,
                    setupRepository = ConnectedRepository,
                    launchPlayback = {},
                    discoverContent = { Text("Discover stub") },
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Discover stub").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("搜索").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("搜索片名").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("影视").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Discover stub").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("Discover stub").assertIsDisplayed()
        composeRule.onNodeWithText("搜索片名").assertDoesNotExist()
    }

    @Test
    fun savedSession_launchesPendingPlaybackWithoutShowingSetup() {
        val request = playbackRequest()
        seedSavedSession()
        container.playbackRecoveryStore.set(request)
        var launched: PlaybackRequest? = null
        var launchCount = 0

        composeRule.setContent {
            LibreTvMobileTheme {
                AppNavHost(
                    container = container,
                    setupRepository = ConnectedRepository,
                    launchPlayback = {
                        launched = it
                        launchCount++
                    },
                    discoverContent = { Text("Discover stub") },
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) { launchCount == 1 }
        composeRule.waitForIdle()

        assertEquals(request, launched)
        assertEquals(1, launchCount)
        assertNull(container.playbackRecoveryStore.consume())
        composeRule.onNodeWithText("Discover stub").assertIsDisplayed()
        composeRule.onNodeWithText("连接 LibreTV").assertDoesNotExist()
    }

    @Test
    fun savedSessionNetworkFailure_opensDiscoverInsteadOfSetup() {
        seedSavedSession()
        var launchCount = 0

        composeRule.setContent {
            LibreTvMobileTheme {
                AppNavHost(
                    container = container,
                    setupRepository = OfflineRepository,
                    launchPlayback = { launchCount++ },
                    discoverContent = { Text("Discover stub") },
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Discover stub").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("Discover stub").assertIsDisplayed()
        composeRule.onNodeWithText("连接 LibreTV").assertDoesNotExist()
        assertEquals(0, launchCount)
    }

    @Test
    fun expiredSavedSession_opensPasswordSetupWithNotice() {
        seedSavedSession()

        composeRule.setContent {
            LibreTvMobileTheme {
                AppNavHost(
                    container = container,
                    setupRepository = PasswordRequiredRepository,
                    launchPlayback = {},
                    discoverContent = { Text("Discover stub") },
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("访问密码").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("访问密码").assertIsDisplayed()
        composeRule.onNodeWithText("登录已过期", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Discover stub").assertDoesNotExist()
    }

    @Test
    fun onConnected_consumesPendingPlaybackAndLaunchesIt() {
        val request = playbackRequest()
        container.playbackRecoveryStore.set(request)
        var launched: PlaybackRequest? = null
        var launchCount = 0

        composeRule.setContent {
            LibreTvMobileTheme {
                AppNavHost(
                    container = container,
                    setupRepository = ConnectedRepository,
                    launchPlayback = {
                        launched = it
                        launchCount++
                    },
                    discoverContent = { Text("Discover stub") },
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) { launchCount == 1 }

        assertEquals(request, launched)
        assertEquals(1, launchCount)
        assertNull(container.playbackRecoveryStore.consume())
        composeRule.onNodeWithText("Discover stub").assertIsDisplayed()
    }

    @Test
    fun noPendingPlayback_opensDiscoverWithoutLaunching() {
        var launchCount = 0

        composeRule.setContent {
            LibreTvMobileTheme {
                AppNavHost(
                    container = container,
                    setupRepository = ConnectedRepository,
                    launchPlayback = { launchCount++ },
                    discoverContent = { Text("Discover stub") },
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Discover stub").assertIsDisplayed()
        assertEquals(0, launchCount)
    }

    @Test
    fun pendingPlayback_isConsumedExactlyOnce() {
        val request = playbackRequest()
        container.playbackRecoveryStore.set(request)
        var launchCount = 0

        composeRule.setContent {
            LibreTvMobileTheme {
                AppNavHost(
                    container = container,
                    setupRepository = ConnectedRepository,
                    launchPlayback = { launchCount++ },
                    discoverContent = { Text("Discover stub") },
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) { launchCount == 1 }
        composeRule.waitForIdle()

        assertEquals(1, launchCount)
        assertNull(container.playbackRecoveryStore.consume())
    }

    private fun playbackRequest(): PlaybackRequest.Vod = PlaybackRequest.Vod(
        title = "恢复播放",
        cover = "",
        source = SourceConfig(
            id = "source-id",
            key = "source-key",
            name = "测试源",
            url = "https://source.example.com/api.php/provide/vod",
            origins = setOf(SourceOrigin.SERVER_DEFAULT),
        ),
        vodId = "vod-1",
        episodes = listOf("https://cdn.example.com/1.m3u8"),
        initialIndex = 0,
    )

    private fun seedSavedSession() {
        runBlocking {
            container.preferences.setServerUrl("https://tv.example.com")
            container.sessionStore.saveCookie("test-session")
        }
    }

    private object ConnectedRepository : ConnectionRepository {
        private val status = AppStatus(
            passwordRequired = true,
            verified = true,
            version = "3.0.0",
            defaultSources = emptyList(),
            defaultSubscriptions = emptyList(),
        )

        override suspend fun loadSavedSession(): ConnectResult = ConnectResult.Connected(status)

        override suspend fun connect(baseUrl: String, password: String?): ConnectResult =
            ConnectResult.Connected(status)
    }

    private object OfflineRepository : ConnectionRepository {
        override suspend fun loadSavedSession(): ConnectResult = ConnectResult.Failure(
            message = "网络请求失败",
            baseUrl = "https://tv.example.com",
        )

        override suspend fun connect(baseUrl: String, password: String?): ConnectResult =
            ConnectResult.Failure("网络请求失败", baseUrl = baseUrl)
    }

    private object PasswordRequiredRepository : ConnectionRepository {
        override suspend fun loadSavedSession(): ConnectResult =
            ConnectResult.PasswordRequired("https://tv.example.com")

        override suspend fun connect(baseUrl: String, password: String?): ConnectResult =
            ConnectResult.PasswordRequired(baseUrl)
    }
}
