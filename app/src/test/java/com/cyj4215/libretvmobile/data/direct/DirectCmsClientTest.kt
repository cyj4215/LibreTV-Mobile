package com.cyj4215.libretvmobile.data.direct

import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import kotlinx.coroutines.runBlocking
import okhttp3.Dispatcher as OkHttpDispatcher
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

class DirectCmsClientTest {
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun client(timeoutMs: Long = 2_000L): DirectCmsClient =
        DirectCmsClient(
            baseClient = OkHttpClient(),
            requestTimeoutMs = timeoutMs,
            sourceDeadlineMs = 3_000L,
        )

    private fun source(
        path: String = "/api.php/provide/vod",
        detail: String = "",
        id: String = "direct-id",
        name: String = "直连测试源",
    ): SourceConfig {
        val url = server.url(path).toString().trimEnd('/')
        return SourceConfig(
            id = id,
            key = id,
            name = name,
            url = url,
            detail = detail,
            origins = setOf(SourceOrigin.DIRECT),
        )
    }

    @Test
    fun search_sendsCmsQueryPreservesLongIdAndSendsNoCookie() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """{"code":1,"pagecount":"1","list":[{"vod_id":629547627293179909,"vod_name":"测试影片","vod_pic":"https://img.example.com/a.jpg","type_name":"动作","vod_year":"2024"}]}""",
            ),
        )

        val result = client().search("测试", listOf(source()))

        assertTrue(result is ApiResult.Success)
        val search = (result as ApiResult.Success).value
        assertEquals(1, search.items.size)
        assertEquals("629547627293179909", search.items.single().vodId)
        assertEquals("测试影片", search.items.single().name)
        assertEquals("direct-id", search.items.single().sourceKey)
        val request = server.takeRequest()
        assertEquals("/api.php/provide/vod", request.requestUrl?.encodedPath)
        assertEquals("videolist", request.requestUrl?.queryParameter("ac"))
        assertEquals("测试", request.requestUrl?.queryParameter("wd"))
        assertEquals("1", request.requestUrl?.queryParameter("pg"))
        assertTrue(request.getHeader("User-Agent")!!.contains("Chrome/122"))
        assertEquals("application/json", request.getHeader("Accept"))
        assertNull(request.getHeader("Cookie"))
    }

    @Test
    fun search_fetchesExtraPagesUpToPagecount() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """{"pagecount":"3","list":[{"vod_id":1,"vod_name":"影片1"}]}""",
            ),
        )
        server.enqueue(MockResponse().setBody("""{"list":[{"vod_id":2,"vod_name":"影片2"}]}"""))
        server.enqueue(MockResponse().setBody("""{"list":[{"vod_id":3,"vod_name":"影片3"}]}"""))

        val result = client().search("影片", listOf(source())) as ApiResult.Success
        assertEquals(setOf("1", "2", "3"), result.value.items.map { it.vodId }.toSet())
        assertEquals(3, server.requestCount)
        val first = server.takeRequest(1, TimeUnit.SECONDS)
        assertNotNull(first)
        assertEquals("1", first!!.requestUrl?.queryParameter("pg"))
        // 额外页并发请求，到达顺序不固定；按请求逐页校验 pg，不依赖到达顺序。
        val extraPages = (1..2).map {
            val request = server.takeRequest(1, TimeUnit.SECONDS)
            assertNotNull(request)
            request!!.requestUrl?.queryParameter("pg")
        }
        assertEquals(setOf("2", "3"), extraPages.toSet())
    }

    @Test
    fun search_pagecountCapsAtFivePages() = runBlocking {
        repeat(5) { index ->
            server.enqueue(
                MockResponse().setBody(
                    """{"pagecount":"9","list":[{"vod_id":${index + 1},"vod_name":"影片${index + 1}"}]}""",
                ),
            )
        }
        // 额外响应防止实现越界请求时被 MockWebServer 阻塞。
        server.enqueue(MockResponse().setBody("""{"pagecount":"9","list":[{"vod_id":99,"vod_name":"影片99"}]}"""))

        val result = client().search("影片", listOf(source())) as ApiResult.Success

        assertEquals(5, server.requestCount)
        assertEquals(setOf("1", "2", "3", "4", "5"), result.value.items.map { it.vodId }.toSet())
        assertTrue(result.value.failures.isEmpty())
        val pages = (1..5).map {
            val request = server.takeRequest(1, TimeUnit.SECONDS)
            assertNotNull(request)
            request!!.requestUrl?.queryParameter("pg")
        }
        assertEquals("1", pages.first())
        assertEquals(setOf("1", "2", "3", "4", "5"), pages.toSet())
    }

    @Test
    fun search_extraPageFailureIsDropped() = runBlocking {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                when (request.requestUrl?.queryParameter("pg")) {
                    "1" -> MockResponse().setBody(
                        """{"pagecount":"3","list":[{"vod_id":1,"vod_name":"影片1"}]}""",
                    )
                    "2" -> MockResponse().setResponseCode(500).setBody("server error")
                    else -> MockResponse().setBody("""{"list":[{"vod_id":3,"vod_name":"影片3"}]}""")
                }
        }

        val result = client().search("影片", listOf(source())) as ApiResult.Success

        assertEquals(setOf("1", "3"), result.value.items.map { it.vodId }.toSet())
        assertTrue(result.value.failures.isEmpty())
        assertEquals(0, result.value.failedSources)
        assertEquals(3, server.requestCount)
    }

    @Test
    fun search_httpErrorAndParseErrorBecomeSourceFailure() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(500).setBody("server error"))
        val httpResult = client().search("影片", listOf(source()))
        assertTrue(httpResult is ApiResult.Success)
        val httpSearch = (httpResult as ApiResult.Success).value
        assertTrue(httpSearch.items.isEmpty())
        assertEquals(1, httpSearch.failedSources)
        assertEquals(1, httpSearch.failures.size)
        assertEquals("direct-id", httpSearch.failures.single().sourceKey)
        assertTrue(httpSearch.failures.single().message.contains("HTTP 500"))

        server.enqueue(MockResponse().setBody("not-json"))
        val parseResult = client().search("影片", listOf(source()))
        assertTrue(parseResult is ApiResult.Success)
        val parseSearch = (parseResult as ApiResult.Success).value
        assertTrue(parseSearch.items.isEmpty())
        assertEquals(1, parseSearch.failedSources)
        assertEquals(1, parseSearch.failures.size)
        assertEquals("direct-id", parseSearch.failures.single().sourceKey)
        assertTrue(parseSearch.failures.single().message.contains("格式无效"))
    }

    @Test
    fun search_preservesExistingBaseQueryParams() = runBlocking {
        server.enqueue(
            MockResponse().setBody("""{"pagecount":"1","list":[{"vod_id":1,"vod_name":"影片1"}]}"""),
        )

        val result = client().search("影片", listOf(source(path = "/api.php/provide/vod?token=abc")))

        assertTrue(result is ApiResult.Success)
        val request = server.takeRequest(1, TimeUnit.SECONDS)
        assertNotNull(request)
        assertEquals("abc", request!!.requestUrl?.queryParameter("token"))
        assertEquals("videolist", request.requestUrl?.queryParameter("ac"))
        assertEquals("影片", request.requestUrl?.queryParameter("wd"))
        assertEquals("1", request.requestUrl?.queryParameter("pg"))
    }

    @Test
    fun search_throwingInterceptorBecomesSourceFailure() = runBlocking {
        val throwingClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { throw IllegalStateException("boom") })
            .build()

        val result = DirectCmsClient(
            baseClient = throwingClient,
            requestTimeoutMs = 2_000L,
            sourceDeadlineMs = 3_000L,
        ).search("x", listOf(source()))

        assertTrue(result is ApiResult.Success)
        val search = (result as ApiResult.Success).value
        assertTrue(search.items.isEmpty())
        assertEquals(1, search.failures.size)
        val failure = search.failures.single()
        assertEquals("direct-id", failure.sourceKey)
        assertTrue(failure.message.contains("boom") || failure.message.contains("请求失败"))
    }

    @Test
    fun search_oneSourceThrowingDoesNotCancelOtherSources() = runBlocking {
        server.enqueue(
            MockResponse().setBody("""{"pagecount":"1","list":[{"vod_id":5,"vod_name":"正常影片"}]}"""),
        )
        val partiallyBrokenClient = OkHttpClient.Builder()
            .addInterceptor(
                Interceptor { chain ->
                    if (chain.request().url.encodedPath.startsWith("/broken")) {
                        throw IllegalStateException("boom")
                    }
                    chain.proceed(chain.request())
                },
            )
            .build()

        val result = DirectCmsClient(
            baseClient = partiallyBrokenClient,
            requestTimeoutMs = 2_000L,
            sourceDeadlineMs = 3_000L,
        ).search(
            "影片",
            listOf(
                source(path = "/broken/vod", id = "broken-id", name = "坏源"),
                source(id = "good-id", name = "好源"),
            ),
        )

        assertTrue(result is ApiResult.Success)
        val search = (result as ApiResult.Success).value
        assertEquals(listOf("5"), search.items.map { it.vodId })
        assertEquals(1, search.failedSources)
        val failure = search.failures.single()
        assertEquals("broken-id", failure.sourceKey)
        assertTrue(failure.message.contains("boom") || failure.message.contains("请求失败"))
    }

    @Test
    fun search_unexpectedRuntimeExceptionIsIsolatedAsFailure() = runBlocking {
        val closedDispatcher = OkHttpDispatcher().apply { executorService.shutdown() }
        val brokenClient = OkHttpClient.Builder().dispatcher(closedDispatcher).build()

        val result = DirectCmsClient(
            baseClient = brokenClient,
            requestTimeoutMs = 2_000L,
            sourceDeadlineMs = 3_000L,
        ).search("x", listOf(source()))

        assertTrue(result is ApiResult.Success)
        val search = (result as ApiResult.Success).value
        assertTrue(search.items.isEmpty())
        assertEquals(1, search.failedSources)
        val failure = search.failures.single()
        assertEquals("direct-id", failure.sourceKey)
        assertFalse(failure.message.isBlank())
    }

    @Test
    fun search_requestTimeoutRecorducesTimedOutFailure() = runBlocking {
        server.enqueue(MockResponse().setSocketPolicy(okhttp3.mockwebserver.SocketPolicy.NO_RESPONSE))

        val result = client(timeoutMs = 300L).search("慢片", listOf(source())) as ApiResult.Success

        assertEquals(1, result.value.failures.size)
        val failure = result.value.failures.single()
        assertEquals("direct-id", failure.sourceKey)
        assertEquals("直连测试源", failure.sourceName)
        assertTrue(failure.timedOut)
        assertTrue(failure.message.contains("超时"))
        val request = server.takeRequest(1, TimeUnit.SECONDS)
        assertNotNull(request)
        assertNull(request!!.getHeader("Cookie"))
    }

    @Test
    fun detail_fallsBackToDetailPageHtmlWhenApiHasNoEpisodes() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"list":[{"vod_id":42,"vod_name":"空剧集","vod_play_url":""}]}"""))
        server.enqueue(
            MockResponse().setBody(
                """<h1>网页详情</h1><div class="sketch">网页简介</div><a>${'$'}https://cdn.example.com/20241225/1_abcdef/index.m3u8</a>""",
            ),
        )

        val result = client().detail("42", source())

        assertTrue(result is ApiResult.Success)
        val detail = (result as ApiResult.Success).value
        assertEquals(listOf("https://cdn.example.com/20241225/1_abcdef/index.m3u8"), detail.episodes)
        assertEquals("网页详情", detail.info.title)
        val first = server.takeRequest()
        assertEquals("videolist", first.requestUrl?.queryParameter("ac"))
        assertEquals("42", first.requestUrl?.queryParameter("ids"))
        val second = server.takeRequest()
        assertEquals("/index.php/vod/detail/id/42.html", second.requestUrl?.encodedPath)
    }

    @Test
    fun detail_apiEpisodes_returnsWithoutHtmlFallback() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """{"list":[{"vod_id":7,"vod_name":"直连片","vod_pic":"https://img.example.com/p.jpg","vod_play_url":"第1集${'$'}https://cdn.example.com/1.m3u8#第2集${'$'}https://cdn.example.com/2.m3u8"}]}""",
            ),
        )

        val result = client().detail("7", source())

        assertTrue(result is ApiResult.Success)
        assertEquals(
            listOf("https://cdn.example.com/1.m3u8", "https://cdn.example.com/2.m3u8"),
            (result as ApiResult.Success).value.episodes,
        )
        assertEquals(1, server.requestCount)
    }

    @Test
    fun detail_invalidIdReturnsParseFailure() = runBlocking {
        val result = client().detail("bad id!", source())

        assertTrue(result is ApiResult.ParseFailure)
        assertEquals("无效的视频ID", (result as ApiResult.ParseFailure).message)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun detail_apiParseFailureAndHtmlWithoutEpisodesReturnsNotFound() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"list":[]}"""))
        server.enqueue(MockResponse().setBody("<html><body><h1>无资源</h1><p>没有播放链接</p></body></html>"))
        val emptyListResult = client().detail("42", source())
        assertTrue(emptyListResult is ApiResult.ParseFailure)
        assertEquals("未找到播放资源", (emptyListResult as ApiResult.ParseFailure).message)

        server.enqueue(MockResponse().setBody("not-json"))
        server.enqueue(MockResponse().setBody("<html><body><h1>无资源</h1><p>仍无播放链接</p></body></html>"))
        val badJsonResult = client().detail("42", source())
        assertTrue(badJsonResult is ApiResult.ParseFailure)
        assertEquals("未找到播放资源", (badJsonResult as ApiResult.ParseFailure).message)
        assertEquals(4, server.requestCount)
    }

    @Test
    fun test_usesWdTestAndFetchSourceList_parsesObject() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"list":[]}"""))
        assertTrue(client().test(source()) is ApiResult.Success)
        assertEquals("test", server.takeRequest().requestUrl?.queryParameter("wd"))

        val listUrl = server.url("/subs/list.json").toString()
        server.enqueue(
            MockResponse().setBody(
                """{"name":"订阅列表","sources":[{"name":"源1","url":"https://a.example.com/api.php/provide/vod"}]}""",
            ),
        )
        val listResult = client().fetchSourceList(listUrl)
        assertTrue(listResult is ApiResult.Success)
        val payload = (listResult as ApiResult.Success).value
        assertEquals("订阅列表", payload.name)
        assertEquals("https://a.example.com/api.php/provide/vod", payload.sources.single().url)
        val listRequest = server.takeRequest()
        assertNull(listRequest.getHeader("Cookie"))
        assertNotNull(listRequest.getHeader("User-Agent"))
    }

    @Test
    fun fetchSourceList_parseErrorDoesNotEchoRawBody() = runBlocking {
        val listUrl = server.url("/subs/broken.json").toString()
        server.enqueue(MockResponse().setBody("{\"oops\": \"secret-token\""))

        val result = client().fetchSourceList(listUrl)

        assertTrue(result is ApiResult.ParseFailure)
        val message = (result as ApiResult.ParseFailure).message
        assertFalse(message.contains("secret-token"))
        assertEquals("配置不是有效的 JSON（格式错误）", message)
    }
}
