package com.cyj4215.libretvmobile.data.update

import com.cyj4215.libretvmobile.data.api.ApiResult
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class UpdateCheckerTest {
    private val server = MockWebServer()
    private val client = OkHttpClient()

    @Before
    fun setUp() {
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun latestRelease_parsesTagAndHtmlUrl() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody(
                    """
                    {
                      "tag_name": "v3.1.0",
                      "html_url": "https://github.com/cyj4215/LibreTV-Mobile/releases/tag/v3.1.0"
                    }
                    """.trimIndent(),
                ),
        )
        val checker = checker()

        val result = checker.latest()

        assertTrue(result is ApiResult.Success)
        val info = (result as ApiResult.Success).value
        assertEquals("v3.1.0", info.latestVersion)
        assertEquals("https://github.com/cyj4215/LibreTV-Mobile/releases/tag/v3.1.0", info.releaseUrl)
        assertEquals("/repos/cyj4215/LibreTV-Mobile/releases/latest", server.takeRequest().path)
    }

    @Test
    fun latestRelease_setsGitHubAcceptHeader() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"tag_name":"v3.1.0","html_url":"https://github.com/x/y/releases/tag/v3.1.0"}"""),
        )

        checker().latest()

        assertEquals(
            "application/vnd.github+json",
            server.takeRequest().getHeader("Accept"),
        )
    }

    @Test
    fun latestRelease_httpFailure_returnsHttpFailure() = runTest {
        server.enqueue(MockResponse().setResponseCode(500).setBody("{}"))

        val result = checker().latest()

        assertTrue(result is ApiResult.HttpFailure)
        assertEquals(500, (result as ApiResult.HttpFailure).code)
    }

    @Test
    fun latestRelease_malformedJson_returnsParseFailure() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("{not-json"))

        val result = checker().latest()

        assertTrue(result is ApiResult.ParseFailure)
    }

    @Test
    fun latestRelease_disconnect_returnsNetworkFailure() = runTest {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))

        val result = checker().latest()

        assertTrue(result is ApiResult.NetworkFailure)
    }

    @Test
    fun versionComparator_handlesVPrefixAndNumericSegments() {
        assertTrue(VersionComparator.isNewer("v3.1.0", "3.0C"))
        assertTrue(VersionComparator.isNewer("3.10.0", "3.9.9"))
        assertTrue(VersionComparator.isNewer("v3.0.1", "3.0"))
        assertTrue(VersionComparator.isNewer("v3.0D", "3.0C"))
        assertTrue(VersionComparator.isNewer("v3.0", "2.9Z"))
        assertFalse(VersionComparator.isNewer("3.0", "3.0C"))
        assertFalse(VersionComparator.isNewer("v3.0.0", "3.0C"))
        assertFalse(VersionComparator.isNewer("v3.0B", "3.0C"))
        assertFalse(VersionComparator.isNewer("3.1.0-beta", "3.0C"))
        assertFalse(VersionComparator.isNewer("garbage", "3.0"))
    }

    private fun checker(): GitHubUpdateChecker = GitHubUpdateChecker(
        client = client,
        repository = "cyj4215/LibreTV-Mobile",
        apiBaseUrl = server.url("/").toString().trimEnd('/'),
    )
}
