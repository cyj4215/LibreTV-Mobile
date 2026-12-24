package com.cyj4215.libretvmobile.data.api

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibreTvApiTest {
    private val server = MockWebServer()
    private val redirectServer = MockWebServer()

    @After
    fun tearDown() {
        server.shutdown()
        redirectServer.shutdown()
    }

    @Test
    fun login_postsJsonAndPersistsLtvSessionCookie() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Set-Cookie", "ltv_session=abc; Path=/; HttpOnly; SameSite=Lax")
                .setBody("""{"success":true}"""),
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(statusBody()),
        )
        var cookie: String? = null
        val api = api { cookie = it }

        val result = api.login("secret")

        assertTrue(result is ApiResult.Success<*>)
        assertEquals("ltv_session=abc", cookie)
        val loginRequest = server.takeRequest()
        assertEquals("/api/auth", loginRequest.path)
        assertEquals("POST", loginRequest.method)
        assertEquals("""{"password":"secret"}""", loginRequest.body.readUtf8())
    }

    @Test
    fun status_afterLogin_sendsCookieHeader() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(statusBody()),
        )
        val api = api { }

        val result = api.status()

        assertTrue(result is ApiResult.Success<*>)
        val request = server.takeRequest()
        assertEquals("/api/status", request.path)
        assertEquals("ltv_session=abc", request.getHeader("Cookie"))
    }

    @Test
    fun login_http401_mapsToAuthenticationFailure() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(401)
                .setBody("""{"error":"密码错误"}"""),
        )
        val api = api { }

        val result = api.login("wrong")

        assertTrue(result is ApiResult.HttpFailure)
        result as ApiResult.HttpFailure
        assertEquals(401, result.code)
        assertEquals("密码错误", result.message)
    }

    @Test
    fun login_http429_mapsToRateLimitMessage() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(429)
                .setBody("""{"error":"尝试次数过多，请 10 分钟后再试"}"""),
        )
        val api = api { }

        val result = api.login("secret")

        assertTrue(result is ApiResult.HttpFailure)
        result as ApiResult.HttpFailure
        assertEquals(429, result.code)
        assertTrue(result.message.contains("10 分钟"))
    }


    @Test
    fun search_sendsEnabledSourcesAndFilterAdultFalse() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(searchBody()),
        )
        val enabled = source("启用源", "https://enabled.example.com/api.php/provide/vod", enabled = true)
        val disabled = source("停用源", "https://disabled.example.com/api.php/provide/vod", enabled = false)
        val api = api { }

        val result = api.search("流浪地球", listOf(enabled, disabled))

        assertTrue(result is ApiResult.Success<*>)
        val request = server.takeRequest()
        assertEquals("/api/search", request.path)
        val body = JSONObject(request.body.readUtf8())
        assertEquals("流浪地球", body.getString("wd"))
        assertEquals(false, body.getBoolean("filterAdult"))
        assertEquals(1, body.getJSONArray("sources").length())
        assertEquals("启用源", body.getJSONArray("sources").getJSONObject(0).getString("name"))
    }

    @Test
    fun search_httpPartialFailure_returnsSuccessfulItems() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(searchBody()),
        )
        val api = api { }

        val result = api.search("流浪地球", listOf(source("启用源", "https://enabled.example.com/api.php/provide/vod")))

        assertTrue(result is ApiResult.Success)
        result as ApiResult.Success
        assertEquals(1, result.value.items.size)
        assertEquals(1, result.value.failedSources)
    }

    @Test
    fun search_withoutKey_sendsStableKeyAndMapsFailureBackToSourceName() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"list":[],"failures":[{"sourceKey":"source_manual","error":"超时"}]}""",
            ),
        )
        val manual = SourceConfig(
            id = "source_manual",
            key = "",
            name = "手动源",
            url = "https://manual.example.com/api.php/provide/vod",
        )
        val api = api { }

        val result = api.search("测试", listOf(manual))

        assertTrue(result is ApiResult.Success)
        result as ApiResult.Success
        assertEquals("手动源", result.value.failures.single().sourceName)
        assertEquals("", result.value.failures.single().sourceKey)
        assertEquals("超时", result.value.failures.single().message)
        val body = JSONObject(server.takeRequest().body.readUtf8())
        assertEquals("source_manual", body.getJSONArray("sources").getJSONObject(0).getString("key"))
    }

    @Test
    fun detail_encodesSourceJsonAndIdInQuery() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "episodes": ["https://cdn.example.com/01.m3u8"],
                      "videoInfo": {"title": "测试影片", "cover": "https://img.example.com/a.jpg"}
                    }
                    """.trimIndent(),
                ),
        )
        val api = api { }
        val source = source("启用源", "https://enabled.example.com/api.php/provide/vod", detail = "https://enabled.example.com")

        val result = api.detail("123", source)

        assertTrue(result is ApiResult.Success<*>)
        val request = server.takeRequest()
        assertEquals("/api/detail", request.requestUrl!!.encodedPath)
        assertEquals("123", request.requestUrl!!.queryParameter("id"))
        val sourceJson = JSONObject(request.requestUrl!!.queryParameter("source")!!)
        assertEquals("启用源", sourceJson.getString("name"))
        assertEquals("https://enabled.example.com/api.php/provide/vod", sourceJson.getString("url"))
        assertEquals("https://enabled.example.com", sourceJson.getString("detail"))
    }

    @Test
    fun douban_encodesTypeTagPagingAndReadsItems() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"items":[{"id":"1","title":"繁花","cover":"https://img/1.jpg","rating":"8.7","isTv":true}]}""",
            ),
        )
        val api = api { }

        val result = api.douban("tv", "热门", 25, 50)

        assertTrue(result is ApiResult.Success)
        val request = server.takeRequest()
        assertEquals("/api/douban", request.requestUrl!!.encodedPath)
        assertEquals("tv", request.requestUrl!!.queryParameter("type"))
        assertEquals("热门", request.requestUrl!!.queryParameter("tag"))
        assertEquals("25", request.requestUrl!!.queryParameter("pageStart"))
        assertEquals("50", request.requestUrl!!.queryParameter("pageSize"))
    }

    @Test
    fun hotList_encodesListId() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"items":[]}"""))
        val api = api { }

        val result = api.hotList("douban_movie_weekly")

        assertTrue(result is ApiResult.Success)
        assertEquals("douban_movie_weekly", server.takeRequest().requestUrl!!.queryParameter("id"))
    }

    @Test
    fun livePlaylist_encodesUrlAndForce() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"name":"IPTV","channels":[],"groups":[]}""",
            ),
        )
        val api = api { }
        val liveUrl = "https://live.example/list.m3u?token=abc"

        val result = api.livePlaylist(liveUrl, force = true)

        assertTrue(result is ApiResult.Success)
        val request = server.takeRequest()
        assertEquals("/api/live/playlist", request.requestUrl!!.encodedPath)
        assertEquals(liveUrl, request.requestUrl!!.queryParameter("url"))
        assertEquals("1", request.requestUrl!!.queryParameter("force"))
    }

    @Test
    fun liveEpg_encodesUrlChannelAndForce() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"channelId":"cctv1","programs":[]}"""))
        val api = api { }
        val epgUrl = "https://live.example/epg.xml"

        val result = api.liveEpg(epgUrl, "cctv1", force = false)

        assertTrue(result is ApiResult.Success)
        val request = server.takeRequest()
        assertEquals("/api/live/epg", request.requestUrl!!.encodedPath)
        assertEquals(epgUrl, request.requestUrl!!.queryParameter("url"))
        assertEquals("cctv1", request.requestUrl!!.queryParameter("channel"))
        assertEquals("0", request.requestUrl!!.queryParameter("force"))
    }

    @Test
    fun recommendation502_mapsToHttpFailure() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(502).setBody("""{"error":"榜单暂时不可用"}"""))
        val api = api { }

        val result = api.hotList("douban_movie_weekly")

        assertTrue(result is ApiResult.HttpFailure)
        result as ApiResult.HttpFailure
        assertEquals(502, result.code)
        assertEquals("榜单暂时不可用", result.message)
    }

    @Test
    fun subscriptionSourcePayload_encodesRemoteUrlAndReadsSources() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {"sources":[{"key":"sub","name":"订阅源","url":"https://sub-source.example.com/api.php/provide/vod"}]}
                    """.trimIndent(),
                ),
        )
        val api = api { }
        val remote = "https://subs.example.com/list.json?token=abc"

        val result = api.subscriptionSourcePayload(remote)

        assertTrue(result is ApiResult.Success)
        result as ApiResult.Success
        assertEquals(1, result.value.sources.size)
        val request = server.takeRequest()
        assertEquals(remote, request.requestUrl!!.queryParameter("url"))
    }

    @Test
    fun malformedJson_mapsToParseFailure() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("not-json"),
        )
        val api = api { }

        val result = api.status()

        assertTrue(result is ApiResult.ParseFailure)
    }


    @Test
    fun status_crossOriginRedirect_doesNotForwardCookie() = runBlocking {
        server.start()
        redirectServer.start()
        server.enqueue(
            MockResponse()
                .setResponseCode(302)
                .setHeader("Location", redirectServer.url("/capture").toString()),
        )
        redirectServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(statusBody()),
        )
        val api = LibreTvApi(
            baseUrl = UrlNormalizer.normalizeBaseUrl(server.url("/").toString()).getOrThrow(),
            client = OkHttpClient(),
            sessionCookieProvider = { "ltv_session=secret" },
            sessionCookieWriter = {},
        )

        val result = api.status()

        assertTrue(result is ApiResult.Success<*>)
        server.takeRequest()
        val redirected = redirectServer.takeRequest()
        assertEquals("/capture", redirected.path)
        assertEquals(null, redirected.getHeader("Cookie"))
    }

    @Test
    fun apiClient_disablesHttpsToHttpRedirects() {
        server.start()
        val api = LibreTvApi(
            baseUrl = UrlNormalizer.normalizeBaseUrl(server.url("/").toString()).getOrThrow(),
            client = OkHttpClient(),
            sessionCookieProvider = { null },
            sessionCookieWriter = {},
        )

        assertFalse(api.redirectSafeClient.followSslRedirects)
    }

    private fun api(cookieSink: (String?) -> Unit): LibreTvApi {
        server.start()
        return LibreTvApi(
            baseUrl = server.url("/").toString().trimEnd('/'),
            client = OkHttpClient(),
            sessionCookieProvider = { "ltv_session=abc" },
            sessionCookieWriter = cookieSink,
        )
    }

    private fun source(
        name: String,
        url: String,
        enabled: Boolean = true,
        detail: String = "",
    ): SourceConfig = SourceConfig(
        id = UrlNormalizer.sourceId(url),
        key = "source_$name",
        name = name,
        url = url,
        detail = detail,
        enabled = enabled,
    )

    private fun searchBody(): String = """
        {
          "list": [
            {
              "sourceKey": "source_启用源",
              "sourceName": "启用源",
              "sourceUrl": "https://enabled.example.com/api.php/provide/vod",
              "vodId": "123",
              "name": "流浪地球",
              "pic": "https://img.example.com/poster.jpg",
              "typeName": "科幻",
              "year": "2019",
              "area": "中国大陆",
              "remarks": "HD"
            }
          ],
          "failures": [{"sourceKey": "broken", "error": "timeout"}]
        }
    """.trimIndent()

    private fun statusBody(): String = """
        {
          "passwordRequired": true,
          "verified": true,
          "version": "2.24.3",
          "defaultSources": [],
          "defaultSubscriptions": []
        }
    """.trimIndent()
}
