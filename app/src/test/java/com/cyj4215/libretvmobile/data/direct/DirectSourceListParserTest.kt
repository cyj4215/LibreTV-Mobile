package com.cyj4215.libretvmobile.data.direct

import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.data.api.UrlNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DirectSourceListParserTest {
    @Test
    fun parseSourceListObject_importsVodAndCountsSkippedLive() {
        val json = """
            {
              "name": "我的列表",
              "sources": [
                {"name": "源 A", "url": "https://a.example.com/api.php/provide/vod/", "detail": "https://a.example.com"},
                {"name": "重复 A", "url": "https://A.example.com/api.php/provide/vod"},
                {"name": "坏地址", "url": "ftp://bad.example.com/vod"},
                {"name": "源 B", "url": "http://b.example.com/api.php/provide/vod", "isAdult": true}
              ],
              "liveSources": [
                {"name": "直播 1", "url": "https://live1.example.com/list.m3u"},
                {"name": "直播 2", "url": "https://live2.example.com/list.m3u"}
              ]
            }
        """.trimIndent()

        val result = DirectSourceListParser.parse(json, "https://subs.example.com/list.json")

        assertEquals("我的列表", result.name)
        assertEquals(2, result.sources.size)
        assertEquals(1, result.duplicates)
        assertEquals(1, result.invalid)
        assertEquals(2, result.liveIgnored)
        val first = result.sources.first()
        assertEquals("源 A", first.name)
        assertEquals("https://a.example.com/api.php/provide/vod", first.url)
        assertEquals("https://a.example.com", first.detail)
        assertEquals(setOf(SourceOrigin.DIRECT), first.origins)
        assertEquals(first.id, first.key)
        assertEquals("https://subs.example.com/list.json", first.subscriptionUrl)
        assertTrue(result.sources.any { it.isAdult })
    }

    @Test
    fun parseBareArrayAndLegacyApiSite() {
        val bare = DirectSourceListParser.parse(
            """[{"name":"裸数组源","url":"https://bare.example.com/api.php/provide/vod"}]""",
        )
        assertEquals("裸数组源", bare.sources.single().name)

        val legacy = DirectSourceListParser.parse(
            """{
              "dyttzy": {"api": "https://dytt.example.com/api.php/provide/vod/", "name": "电影天堂", "detail": "https://dytt.example.com"},
              "noName": {"url": "http://noname.example.com/api.php/provide/vod"}
            }""",
        )
        assertEquals(2, legacy.sources.size)
        assertEquals("电影天堂", legacy.sources.first { it.name == "电影天堂" }.name)
        assertEquals("noname.example.com", legacy.sources.first { it.url.contains("noname") }.name)
        assertEquals("dytt.example.com", legacy.sources.first { it.name == "电影天堂" }.url.substringAfter("//").substringBefore("/"))
    }

    @Test
    fun parseLenientJson_keepsHttpsUrlsIntact() {
        val json = """
            {
              // 行注释
              "sources": [
                /* 块注释 */
                {"name": "带注释", "url": "https://c.example.com/api.php/provide/vod",},
              ],
            }
        """.trimIndent()

        val result = DirectSourceListParser.parse(json)

        assertEquals("https://c.example.com/api.php/provide/vod", result.sources.single().url)
    }

    @Test
    fun parse_onlyLiveSources_throwsClearMessage() {
        val error = runCatching {
            DirectSourceListParser.parse("""{"liveSources":[{"name":"L","url":"https://l.example.com/a.m3u"}]}""")
        }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertTrue(error!!.message!!.contains("只有直播源"))
    }

    @Test
    fun parseLenientJson_removesTrailingCommaFollowedByComment() {
        val json = """
            {
              // 行注释
              "sources": [
                /* 块注释 */
                {"name": "带注释", "url": "https://d.example.com/api.php/provide/vod"}, // 尾随行注释
              ],
              "liveSources": [{"name": "直播", "url": "https://l.example.com/a.m3u"}, /* 尾随块注释 */ ]
            }
        """.trimIndent()

        val result = DirectSourceListParser.parse(json)

        assertEquals(1, result.sources.size)
        assertEquals("https://d.example.com/api.php/provide/vod", result.sources.single().url)
        assertEquals(1, result.liveIgnored)
    }

    @Test
    fun parse_invalidStructure_throwsFormatMessage() {
        val error = runCatching { DirectSourceListParser.parse("""{"foo":"bar"}""") }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertTrue(error!!.message!!.contains("缺少 sources 数组"))
    }

    @Test
    fun parse_topLevelScalar_throwsStructureMessage() {
        for (input in listOf("123", "\"x\"", "null", "true")) {
            val error = runCatching { DirectSourceListParser.parse(input) }.exceptionOrNull()
            assertTrue(input, error is IllegalArgumentException)
            assertTrue(input, error!!.message!!.contains("订阅内容格式不正确（缺少 sources 数组）"))
        }
    }

    @Test
    fun parse_malformedJson_throwsInvalidJsonMessage() {
        val error = runCatching { DirectSourceListParser.parse("{not json") }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertTrue(error!!.message!!.contains("配置不是有效的 JSON"))
    }

    @Test
    fun parse_moreThanMaxSources_capsAtLimit() {
        val entries = (1..101).joinToString(",") { i ->
            """{"name":"源 $i","url":"https://s$i.example.com/api.php/provide/vod"}"""
        }
        val result = DirectSourceListParser.parse("""{"sources":[$entries]}""")
        assertEquals(100, result.sources.size)
        assertEquals(DirectSourceListParser.MAX_VOD_SOURCES, result.sources.size)
    }

    @Test
    fun parse_arrayNonObjectEntries_countAsInvalid() {
        val json = """{"sources":["x", {"name":"有效","url":"https://ok.example.com/api.php/provide/vod"}]}"""
        val result = DirectSourceListParser.parse(json)
        assertEquals(1, result.sources.size)
        assertEquals(1, result.invalid)
        assertEquals("有效", result.sources.single().name)
    }

    @Test
    fun parseSourceEntry_normalizesTrailingQueryFragmentAndDefaults() {
        val json = """
            {
              "name": null,
              "sources": [
                {"name": "尾缀", "url": "https://a.example.com/api.php/provide/vod?#"},
                {"name": "字符串布尔", "url": "https://b.example.com/api.php/provide/vod", "isAdult": "true"}
              ]
            }
        """.trimIndent()

        val result = DirectSourceListParser.parse(json)
        assertNull(result.name)
        val canonical = "https://a.example.com/api.php/provide/vod"
        val entry = result.sources.first { it.url.contains("a.example.com") }
        assertEquals(canonical, entry.url)
        assertEquals(UrlNormalizer.sourceId(canonical), entry.id)
        assertEquals(entry.id, entry.key)
        assertTrue(entry.enabled)
        assertEquals(0, entry.sortOrder)
        assertFalse(entry.isAdult)

        val stringAdult = result.sources.first { it.url.contains("b.example.com") }
        assertFalse(stringAdult.isAdult)
    }
}
