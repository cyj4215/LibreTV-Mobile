package com.cyj4215.libretvmobile.data.api

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BangumiApiTest {
    private lateinit var server: MockWebServer
    private val userAgent = "LibreTVMobile/test (Android; unofficial client)"

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun api(): BangumiApi = BangumiApi(
        client = OkHttpClient(),
        baseUrl = server.url("/").toString(),
        userAgent = userAgent,
    )

    @Test
    fun calendar_readsBangumiCalendarWithAppUserAgentAndNoCookie() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """[{"weekday":{"id":1},"items":[{"id":7,"name":"原名","name_cn":"中文名","rating":{"score":7.5}}]}]""",
            ),
        )
        val api = api()

        val result = api.calendar()

        assertTrue(result is ApiResult.Success)
        val item = (result as ApiResult.Success).value.single().items.single()
        assertEquals("中文名", item.displayTitle)
        assertEquals("原名", item.name)
        assertEquals("7.5", item.score)
        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/calendar", request.path)
        assertEquals(userAgent, request.getHeader("User-Agent"))
        assertNull(request.getHeader("Cookie"))
    }

    @Test
    fun subject_getsSubjectAndRejectsInvalidIdWithoutRequest() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"id":418229,"name":"原名","name_cn":"中文名","infobox":[{"key":"别名","value":[{"v":"别名一"}]}]}""",
            ),
        )
        val api = api()

        val result = api.subject("418229")

        assertTrue(result is ApiResult.Success)
        val detail = (result as ApiResult.Success).value
        assertEquals("418229", detail.id)
        assertEquals("中文名", detail.displayTitle)
        assertEquals(listOf("别名一"), detail.aliases)
        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/v0/subjects/418229", request.path)
        assertEquals(userAgent, request.getHeader("User-Agent"))
        assertNull(request.getHeader("Cookie"))

        val invalid = api.subject("../../evil")

        assertTrue(invalid is ApiResult.ParseFailure)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun subject_404_mapsToFriendlyNotFoundMessage() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(404).setBody(""))
        val api = api()

        val result = api.subject("999999999")

        assertTrue(result is ApiResult.HttpFailure)
        result as ApiResult.HttpFailure
        assertEquals(404, result.code)
        assertEquals("番剧资料不存在或已下架", result.message)
    }

    @Test
    fun searchSubjects_postsHeatSortedGenreFilter() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "data": [
                    {
                      "id": 55770,
                      "name": "進撃の巨人",
                      "name_cn": "进击的巨人",
                      "date": "2013-04-06",
                      "summary": "人类与巨人的战斗",
                      "rating": {"score": 8.2},
                      "tags": [{"name": "热血"}, {"name": "奇幻"}, {"name": "TV"}, {"name": "日本"}, {"name": "2013"}]
                    }
                  ],
                  "total": 2054,
                  "limit": 20,
                  "offset": 20
                }
                """.trimIndent(),
            ),
        )
        val api = api()

        val result = api.searchSubjects(tag = "热血", offset = 20, limit = 20)

        assertTrue(result is ApiResult.Success)
        val page = (result as ApiResult.Success).value
        assertEquals(2054, page.total)
        val item = page.items.single()
        assertEquals("进击的巨人", item.displayTitle)
        assertEquals("進撃の巨人", item.name)
        assertEquals("2013-04-06", item.airDate)
        assertNull(item.weekday)
        assertEquals("8.2", item.score)
        assertEquals("人类与巨人的战斗", item.summary)
        assertEquals(listOf("热血", "奇幻"), item.genres)

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/v0/search/subjects", request.requestUrl!!.encodedPath)
        assertEquals("20", request.requestUrl!!.queryParameter("limit"))
        assertEquals("20", request.requestUrl!!.queryParameter("offset"))
        assertEquals(userAgent, request.getHeader("User-Agent"))
        assertNull(request.getHeader("Cookie"))
        val body = JSONObject(request.body.readUtf8())
        assertEquals("", body.getString("keyword"))
        assertEquals("heat", body.getString("sort"))
        val filter = body.getJSONObject("filter")
        assertEquals(2, filter.getJSONArray("type").getInt(0))
        assertEquals("热血", filter.getJSONArray("tag").getString(0))
    }

    @Test
    fun searchSubjects_allOmitsTagFilterAndDefaultsToNoTag() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"data":[],"total":0,"limit":20,"offset":0}"""))
        val api = api()

        val result = api.searchSubjects(tag = null, offset = 0, limit = 20)

        assertTrue(result is ApiResult.Success)
        assertEquals(0, (result as ApiResult.Success).value.total)
        val body = JSONObject(server.takeRequest().body.readUtf8())
        val filter = body.getJSONObject("filter")
        assertTrue(!filter.has("tag"))
        assertEquals(2, filter.getJSONArray("type").getInt(0))
    }

    @Test
    fun searchSubjects_invalidOffset_returnsParseFailureWithoutRequest() = runBlocking {
        val api = api()

        val result = api.searchSubjects(tag = null, offset = -1, limit = 20)

        assertTrue(result is ApiResult.ParseFailure)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun errors_mapRateLimitServerAndNetworkFailures() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(429).setBody("{}"))
        server.enqueue(MockResponse().setResponseCode(503).setBody(""))
        val api = api()

        val rateLimited = api.searchSubjects(tag = "热血", offset = 0, limit = 20)
        val unavailable = api.searchSubjects(tag = "热血", offset = 0, limit = 20)

        assertTrue(rateLimited is ApiResult.HttpFailure)
        assertEquals("请求过于频繁，请稍后再试", (rateLimited as ApiResult.HttpFailure).message)
        assertTrue(unavailable is ApiResult.HttpFailure)
        assertEquals("Bangumi 服务暂时不可用（503）", (unavailable as ApiResult.HttpFailure).message)

        val closed = MockWebServer()
        closed.start()
        val closedUrl = closed.url("/").toString()
        closed.shutdown()
        val network = BangumiApi(
            client = OkHttpClient(),
            baseUrl = closedUrl,
            userAgent = userAgent,
        ).calendar()

        assertTrue(network is ApiResult.NetworkFailure)
        assertTrue((network as ApiResult.NetworkFailure).message.isNotBlank())
    }
}
