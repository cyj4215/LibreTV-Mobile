package com.cyj4215.libretvmobile.data.direct

import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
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

    private fun source(path: String = "/api.php/provide/vod", detail: String = ""): SourceConfig {
        val url = server.url(path).toString().trimEnd('/')
        return SourceConfig(
            id = "direct-id",
            key = "direct-id",
            name = "直连测试源",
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
        assertNull(server.takeRequest(1, TimeUnit.SECONDS)?.getHeader("Cookie"))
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
}
