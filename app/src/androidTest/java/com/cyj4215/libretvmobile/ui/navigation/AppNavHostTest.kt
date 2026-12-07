package com.cyj4215.libretvmobile.ui.navigation

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.test.core.app.ApplicationProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.cyj4215.libretvmobile.LibreTvApplication
import com.cyj4215.libretvmobile.data.api.AppStatus
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.data.repository.ConnectResult
import com.cyj4215.libretvmobile.data.repository.ConnectionRepository
import com.cyj4215.libretvmobile.player.PlaybackRequest
import com.cyj4215.libretvmobile.ui.LibreTvMobileTheme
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
    fun clearPendingPlayback() {
        container.playbackRecoveryStore.clear()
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
}
