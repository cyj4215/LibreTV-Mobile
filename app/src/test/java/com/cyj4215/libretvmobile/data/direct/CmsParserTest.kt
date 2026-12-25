package com.cyj4215.libretvmobile.data.direct

import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CmsParserTest {
    private val source = SourceConfig(
        id = "src-id",
        key = "src-id",
        name = "测试源",
        url = "https://cms.example.com/api.php/provide/vod",
        origins = setOf(SourceOrigin.DIRECT),
    )

    @Test
    fun parseJson_preservesLongVodId() {
        val data = CmsParser.parseJson(
            """{"code":1,"list":[{"vod_id":629547627293179909,"vod_name":"长ID影片"}]}""",
        )
        val items = CmsParser.parseSearchList(data, source)
        assertEquals("629547627293179909", items.single().vodId)
        assertEquals("src-id", items.single().sourceKey)
        assertEquals("测试源", items.single().sourceName)
    }

    @Test
    fun parseSearchList_handlesNullListAndInvalidList() {
        assertTrue(CmsParser.parseSearchList(CmsParser.parseJson("""{"list":null}"""), source).isEmpty())
        val error = runCatching {
            CmsParser.parseSearchList(CmsParser.parseJson("""{"list":{}}"""), source)
        }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertTrue(error!!.message!!.contains("格式无效"))
    }

    @Test
    fun parseDetail_prefersM3u8GroupAndFallsBackToContent() {
        val data = CmsParser.parseJson(
            """{"list":[{
                "vod_id":1,
                "vod_name":"详情片",
                "vod_pic":"https://img.example.com/a.jpg",
                "vod_content":"简介",
                "vod_play_url":"线路1${'$'}https://a.example.com/share/1#第2集${'$'}https://a.example.com/share/2${'$'}${'$'}${'$'}线路2${'$'}第1集${'$'}https://cdn.example.com/ep1.m3u8#第2集${'$'}https://cdn.example.com/ep2.m3u8"
            }]}""",
        )
        val detail = CmsParser.parseDetail(data, source)
        assertEquals(
            listOf("https://cdn.example.com/ep1.m3u8", "https://cdn.example.com/ep2.m3u8"),
            detail.episodes,
        )
        assertEquals("详情片", detail.info.title)
        assertEquals("https://img.example.com/a.jpg", detail.info.cover)
        assertEquals("简介", detail.info.description)

        val noPlayUrl = CmsParser.parseJson(
            """{"list":[{"vod_name":"内容兜底","vod_content":"第1集${'$'}https://cdn.example.com/x.m3u8#第2集${'$'}https://cdn.example.com/y.m3u8"}]}""",
        )
        assertEquals(
            listOf("https://cdn.example.com/x.m3u8", "https://cdn.example.com/y.m3u8"),
            CmsParser.parseDetail(noPlayUrl, source).episodes,
        )
    }

    @Test
    fun parseDetailPageHtml_extractsLinksTitleAndSketch() {
        val html = """
            <html><body>
              <h1>非凡影片</h1>
              <div class="sketch">这是<b>简介</b></div>
              <a href="">${'$'}https://cdn.example.com/20241225/1_abcdef/index.m3u8</a>
              <a href="">${'$'}https://cdn.example.com/20241225/2_abcdef/index.m3u8?token=abc</a>
            </body></html>
        """.trimIndent()
        val detail = CmsParser.parseDetailPageHtml(html, source)
        assertEquals(
            listOf(
                "https://cdn.example.com/20241225/1_abcdef/index.m3u8",
                "https://cdn.example.com/20241225/2_abcdef/index.m3u8?token=abc",
            ),
            detail.episodes,
        )
        assertEquals("非凡影片", detail.info.title)
        assertTrue(detail.info.description.contains("简介"))
    }

    @Test
    fun relevanceFilter_matchesLibreTvRules() {
        assertTrue(CmsParser.isRelevant("摔跤吧！爸爸", "摔跤吧!爸爸"))
        assertFalse(CmsParser.isRelevant("爸爸去哪儿", "摔跤吧爸爸"))
        assertTrue(CmsParser.isRelevant("庆余年 第二季", "庆余年2"))
        assertFalse(CmsParser.isRelevant("庆余年 第一季", "庆余年2"))
        assertFalse(CmsParser.isRelevant("电影12", "电影 2"))
        assertTrue(CmsParser.isRelevant("电影 2", "电影 2"))
        assertTrue(CmsParser.isRelevant("权力的游戏 第一季 粤语", "权力的游戏 第1季"))
    }

    @Test
    fun pageCount_parsesStringAndInvalid() {
        assertEquals(3, CmsParser.pageCount(CmsParser.parseJson("""{"pagecount":"3"}""")))
        assertEquals(1, CmsParser.pageCount(CmsParser.parseJson("""{"pagecount":"abc"}""")))
        assertEquals(1, CmsParser.pageCount(CmsParser.parseJson("""{}""")))
    }
}
