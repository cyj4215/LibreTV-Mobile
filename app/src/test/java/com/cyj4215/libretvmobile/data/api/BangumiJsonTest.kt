package com.cyj4215.libretvmobile.data.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BangumiJsonTest {
    @Test
    fun parseCalendar_readsDaysItemsAndToleratesMissingFields() {
        val days = BangumiJson.parseCalendar(
            """
            [
              {"weekday":{"id":1,"en":"Mon"},"items":[
                {"id":418229,"name":"魔法少女育成計画 restart","name_cn":"魔法少女育成计划 restart",
                 "summary":"简介","air_date":"2026-10-05","air_weekday":1,
                 "rating":{"score":6.0,"total":10},
                 "images":{"large":"http://lain.bgm.tv/pic/cover/l/52/fe/418229_gcFij.jpg","common":"https://lain.bgm.tv/c.jpg"}},
                {"id":498559,"name":"Electro Andes","name_cn":"","rating":{},"images":{}},
                {"id":511936,"name":"ロメリア戦記","name_cn":"罗梅莉亚战记","air_weekday":4,
                 "rating":{"score":6.5},"images":{"common":"https://lain.bgm.tv/c.jpg"}}
              ]},
              {"weekday":{"id":8},"items":[{"id":9,"name":"坏星期"}]},
              {"weekday":{"id":3},"items":[{"id":"bad","name":"坏编号"},{"id":2,"name":"","name_cn":"  "}]}
            ]
            """.trimIndent(),
        )

        assertEquals(listOf(1, 3), days.map { it.weekday })
        val first = days.first().items
        assertEquals(3, first.size)
        assertEquals("418229", first[0].id)
        assertEquals("魔法少女育成计划 restart", first[0].displayTitle)
        assertEquals("魔法少女育成計画 restart", first[0].name)
        assertEquals("简介", first[0].summary)
        assertEquals("2026-10-05", first[0].airDate)
        assertEquals(1, first[0].weekday)
        assertEquals("6.0", first[0].score)
        assertEquals("https://lain.bgm.tv/pic/cover/l/52/fe/418229_gcFij.jpg", first[0].cover)

        assertEquals("Electro Andes", first[1].displayTitle)
        assertEquals(1, first[1].weekday)
        assertNull(first[1].score)
        assertEquals("", first[1].cover)

        assertEquals("罗梅莉亚战记", first[2].displayTitle)
        assertEquals(4, first[2].weekday)
        assertEquals("6.5", first[2].score)
        assertEquals("https://lain.bgm.tv/c.jpg", first[2].cover)
        assertTrue(days[1].items.isEmpty())
    }

    @Test
    fun parseSearchSubjects_readsItemsTotalAndGenres() {
        val page = BangumiJson.parseSearchSubjects(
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
                },
                {"id": "bad", "name": "坏编号"}
              ],
              "total": 2054,
              "limit": 20,
              "offset": 0
            }
            """.trimIndent(),
        )

        assertEquals(2054, page.total)
        val item = page.items.single()
        assertEquals("55770", item.id)
        assertEquals("进击的巨人", item.displayTitle)
        assertEquals("2013-04-06", item.airDate)
        assertNull(item.weekday)
        assertEquals("8.2", item.score)
        assertEquals("人类与巨人的战斗", item.summary)
        assertEquals(listOf("热血", "奇幻"), item.genres)
    }

    @Test
    fun parseSearchSubjects_usesAtLeastItemCountAsTotalAndHandlesEmpty() {
        val page = BangumiJson.parseSearchSubjects("""{"data":[{"id":1,"name":"作品"}]}""")
        assertEquals(1, page.total)
        assertEquals(1, page.items.size)
        assertTrue(page.items.single().genres.isEmpty())

        val empty = BangumiJson.parseSearchSubjects("""{"data":[],"total":0}""")
        assertTrue(empty.items.isEmpty())
        assertEquals(0, empty.total)
    }

    @Test
    fun parseSearchSubjects_malformedOrMissingData_throws() {
        assertThrows(LibreTvParseException::class.java) {
            BangumiJson.parseSearchSubjects("not-json")
        }
        assertThrows(LibreTvParseException::class.java) {
            BangumiJson.parseSearchSubjects("""{"total":0}""")
        }
    }

    @Test
    fun parseCalendar_emptyArray_returnsEmpty() {
        assertTrue(BangumiJson.parseCalendar("[]").isEmpty())
    }

    @Test
    fun parseCalendar_nonArrayBody_throws() {
        assertThrows(LibreTvParseException::class.java) {
            BangumiJson.parseCalendar("""{"days":[]}""")
        }
    }

    @Test
    fun parseSubject_readsInfoboxAliasesWeekdayEpisodesAndTags() {
        val detail = BangumiJson.parseSubject(
            "418229",
            """
            {
              "id":418229,
              "name":"魔法少女育成計画 restart",
              "name_cn":"魔法少女育成计划 restart",
              "summary":"简介\r\n第二行",
              "date":"2026-10-05",
              "images":{"large":"http://lain.bgm.tv/pic/cover/l/x.jpg"},
              "rating":{"score":6,"rank":1234,"total":10},
              "tags":[{"name":"奇幻"},{"name":"2026"},{"name":"奇幻"},{"name":""},{"name":"战斗"}],
              "infobox":[
                {"key":"中文名","value":"魔法少女育成计划 restart"},
                {"key":"别名","value":[
                  {"v":"Magical Girl Raising Project Restart"},
                  {"v":"魔法少女育成计划 第二季"},
                  {"v":"魔法少女育成计划 restart"},
                  {"v":"https://x.example"}
                ]},
                {"key":"话数","value":"12"},
                {"key":"放送开始","value":"2026年10月5日"},
                {"key":"放送星期","value":"星期一"}
              ]
            }
            """.trimIndent(),
        )

        assertEquals("418229", detail.id)
        assertEquals("魔法少女育成计划 restart", detail.displayTitle)
        assertEquals("魔法少女育成計画 restart", detail.name)
        assertEquals("https://lain.bgm.tv/pic/cover/l/x.jpg", detail.cover)
        assertEquals("简介\r\n第二行", detail.summary)
        assertEquals("2026-10-05", detail.airDate)
        assertEquals(1, detail.weekday)
        assertEquals("星期一", detail.weekdayText)
        assertEquals("6.0", detail.score)
        assertEquals(1234, detail.rank)
        assertEquals("12", detail.episodes)
        assertEquals(
            listOf("Magical Girl Raising Project Restart", "魔法少女育成计划 第二季"),
            detail.aliases,
        )
        assertEquals(listOf("奇幻", "2026", "战斗"), detail.tags)
    }

    @Test
    fun parseSubject_missingOptionalFields_fallBackTolerantly() {
        val detail = BangumiJson.parseSubject(
            "1",
            """
            {
              "id":1,
              "name":"作品",
              "infobox":[
                {"key":"别名","value":"单个别名"},
                {"key":"放送开始","value":"2025年1月"},
                {"key":"话数","value":"*"}
              ]
            }
            """.trimIndent(),
        )

        assertEquals("作品", detail.displayTitle)
        assertFalse(detail.showOriginalTitle)
        assertEquals("", detail.nameCn)
        assertEquals("", detail.cover)
        assertEquals("", detail.summary)
        assertEquals("2025年1月", detail.airDate)
        assertNull(detail.weekday)
        assertNull(detail.score)
        assertNull(detail.rank)
        assertEquals("", detail.episodes)
        assertEquals(listOf("单个别名"), detail.aliases)
        assertTrue(detail.tags.isEmpty())
    }

    @Test
    fun parseSubject_episodesFallBackToTotalEpisodes() {
        val detail = BangumiJson.parseSubject(
            "2",
            """{"id":2,"name_cn":"作品","total_episodes":24,"infobox":[{"key":"话数","value":"*"}]}""",
        )

        assertEquals("24", detail.episodes)
    }

    @Test
    fun parseSubject_multiDayInfobox_keepsRawWeekdayTextWithoutGuessingWeekday() {
        val detail = BangumiJson.parseSubject(
            "3",
            """{"id":3,"name_cn":"长篇","infobox":[{"key":"放送星期","value":"星期三→星期日（64话起）"}]}""",
        )

        assertNull(detail.weekday)
        assertEquals("星期三→星期日（64话起）", detail.weekdayText)
    }

    @Test
    fun parseSubject_invalidOrMissingTitle_throws() {
        assertThrows(LibreTvParseException::class.java) {
            BangumiJson.parseSubject("1", """{"id":1}""")
        }
        assertThrows(LibreTvParseException::class.java) {
            BangumiJson.parseSubject("1", "not-json")
        }
    }

    @Test
    fun weekdayNumber_mapsChineseLabels() {
        assertEquals(1, BangumiJson.weekdayNumber("星期一"))
        assertEquals(4, BangumiJson.weekdayNumber("周四"))
        assertEquals(7, BangumiJson.weekdayNumber("星期天"))
        assertEquals(7, BangumiJson.weekdayNumber("星期日"))
        assertNull(BangumiJson.weekdayNumber(""))
        assertNull(BangumiJson.weekdayNumber("星期八"))
    }

    @Test
    fun normalizeImageUrl_upgradesOnlyBangumiHostsToHttps() {
        assertEquals(
            "https://lain.bgm.tv/pic/cover/l/x.jpg",
            BangumiJson.normalizeImageUrl("http://lain.bgm.tv/pic/cover/l/x.jpg"),
        )
        assertEquals(
            "http://example.com/a.jpg",
            BangumiJson.normalizeImageUrl("http://example.com/a.jpg"),
        )
        assertEquals(
            "https://lain.bgm.tv/pic/cover/l/x.jpg",
            BangumiJson.normalizeImageUrl("https://lain.bgm.tv/pic/cover/l/x.jpg"),
        )
    }
}
