package com.cyj4215.libretvmobile.data.direct

import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.data.api.UrlNormalizer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DirectSourceListParserTest {
    @Test
    fun parseSourceListObject_importsVodAndLiveSources() {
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
        assertEquals(DirectImportFormat.LIBRETV, result.format)
        assertEquals(2, result.sources.size)
        assertEquals(2, result.liveSources.size)
        assertEquals(1, result.duplicates)
        assertEquals(1, result.invalid)
        assertEquals("https://live1.example.com/list.m3u", result.liveSources.first().url)
        assertEquals("直播 2", result.liveSources[1].name)
        assertEquals(setOf(SourceOrigin.DIRECT), result.liveSources.first().origins)
        assertEquals("https://subs.example.com/list.json", result.liveSources.first().subscriptionUrl)
        assertEquals("https://subs.example.com/list.json", result.liveSources[1].subscriptionUrl)
        assertTrue(result.liveSources.all { it.enabled })
        assertEquals(UrlNormalizer.sourceId("https://live1.example.com/list.m3u"), result.liveSources.first().id)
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
        assertEquals(DirectImportFormat.LIBRETV, bare.format)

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
    fun parse_onlyLiveSources_importsLiveSources() {
        val result = DirectSourceListParser.parse(
            """{"liveSources":[{"name":"L","url":"https://l.example.com/a.m3u"}]}""",
        )
        assertTrue(result.sources.isEmpty())
        assertEquals(1, result.liveSources.size)
        assertEquals("L", result.liveSources.single().name)
        assertEquals("https://l.example.com/a.m3u", result.liveSources.single().url)
        assertEquals(DirectImportFormat.LIBRETV, result.format)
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
        assertEquals(1, result.liveSources.size)
        assertEquals("https://l.example.com/a.m3u", result.liveSources.single().url)
    }

    @Test
    fun parse_invalidStructure_throwsFormatMessage() {
        val error = runCatching { DirectSourceListParser.parse("""{"foo":"bar"}""") }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertEquals("订阅内容格式不正确（缺少 sources / liveSources 数组）", error!!.message)
    }

    @Test
    fun parse_topLevelScalar_throwsStructureMessage() {
        for (input in listOf("123", "\"x\"", "null", "true")) {
            val error = runCatching { DirectSourceListParser.parse(input) }.exceptionOrNull()
            assertTrue(input, error is IllegalArgumentException)
            assertEquals(input, "订阅内容格式不正确（缺少 sources / liveSources 数组）", error!!.message)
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
        assertEquals(1, result.truncated)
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
        assertEquals(entry.key, entry.id)
        assertTrue(entry.enabled)
        assertEquals(0, entry.sortOrder)
        assertFalse(entry.isAdult)

        val stringAdult = result.sources.first { it.url.contains("b.example.com") }
        assertFalse(stringAdult.isAdult)
    }

    // ---------------------------------------------------------------- LibreTV-SourceList 报错文案

    @Test
    fun parse_emptyLibreTv_throwsEmptyMessage() {
        for (input in listOf("""{"sources":[]}""", """{"liveSources":[]}""", """{"sources":[],"liveSources":[]}""", "[]")) {
            val error = runCatching { DirectSourceListParser.parse(input) }.exceptionOrNull()
            assertTrue(input, error is IllegalArgumentException)
            assertEquals(input, "订阅内容为空（没有点播源或直播源）", error!!.message)
        }
    }

    @Test
    fun parse_liveSourcesOnly_keepsSubscriptionUrl() {
        val result = DirectSourceListParser.parse(
            """{"liveSources":[{"name":"L","url":"https://l.example.com/a.m3u"}]}""",
            "https://subs.example.com/libretv.json",
        )
        assertEquals("https://subs.example.com/libretv.json", result.liveSources.single().subscriptionUrl)
        assertEquals(setOf(SourceOrigin.DIRECT), result.liveSources.single().origins)
        assertEquals(UrlNormalizer.sourceId("https://l.example.com/a.m3u"), result.liveSources.single().id)
        assertTrue(result.liveSources.single().enabled)
        assertEquals(0, result.liveSources.single().sortOrder)
    }

    @Test
    fun parse_allInvalidLibreTv_throwsNoUsableMessage() {
        val error = runCatching {
            DirectSourceListParser.parse(
                """{"sources":[{"url":"ftp://a.example.com/x"},{"url":"not-a-url"}]}""",
            )
        }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertEquals("没有可用的点播源或直播源（无效 2 个，重复 0 个）", error!!.message)
    }

    @Test
    fun parse_allInvalidLiveSources_throwsNoUsableMessage() {
        val error = runCatching {
            DirectSourceListParser.parse("""{"liveSources":[{"name":"坏直播","url":"ftp://l.example.com/a.m3u"}]}""")
        }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertEquals("没有可用的点播源或直播源（无效 1 个，重复 0 个）", error!!.message)

        // 数组里有条目（非对象）但全部无效：不是「订阅内容为空」，按无效计数
        val nonObject = runCatching {
            DirectSourceListParser.parse("""{"liveSources":["x"]}""")
        }.exceptionOrNull()
        assertTrue(nonObject is IllegalArgumentException)
        assertEquals("没有可用的点播源或直播源（无效 1 个，重复 0 个）", nonObject!!.message)

        val nonObjectSources = runCatching {
            DirectSourceListParser.parse("""{"sources":["x","y"]}""")
        }.exceptionOrNull()
        assertEquals("没有可用的点播源或直播源（无效 2 个，重复 0 个）", nonObjectSources!!.message)

        val bareNonObject = runCatching {
            DirectSourceListParser.parse("""["x"]""")
        }.exceptionOrNull()
        assertEquals("没有可用的点播源或直播源（无效 1 个，重复 0 个）", bareNonObject!!.message)
    }

    // ---------------------------------------------------------------- LibreTV liveSources 直播条目

    @Test
    fun parse_liveSources_dedupsCapsAndKeepsTrailingSlash() {
        val entries = (1..51).joinToString(",") { i ->
            """{"name":"L$i","url":"https://l$i.example.com/list.m3u8"}"""
        }
        val json = """{"liveSources":[$entries, {"name":"重复","url":"https://l1.example.com/list.m3u8/"}]}"""
        val result = DirectSourceListParser.parse(json, "https://subs.example.com/live.json")
        assertEquals(DirectSourceListParser.MAX_LIVE_SOURCES, result.liveSources.size)
        assertEquals(50, result.liveSources.size)
        assertEquals(1, result.duplicates)
        assertEquals(1, result.truncated)
        assertTrue(result.liveSources.all { it.subscriptionUrl == "https://subs.example.com/live.json" })
        // 直播地址保留尾部斜杠
        val withSlash = DirectSourceListParser.parse(
            """{"liveSources":[{"name":"斜杠","url":"https://live.example.com/list.m3u8/"}]}""",
        ).liveSources.single()
        assertEquals("https://live.example.com/list.m3u8/", withSlash.url)
        assertEquals(UrlNormalizer.sourceId("https://live.example.com/list.m3u8"), withSlash.id)
        assertEquals("live2.example.com", DirectSourceListParser.parse(
            """{"liveSources":[{"url":"https://live2.example.com/list.m3u"}]}""",
        ).liveSources.single().name)
    }

    @Test
    fun parse_liveSources_epgOptionalAndInvalidDropped() {
        val result = DirectSourceListParser.parse(
            """{"liveSources":[
                {"name":"有EPG","url":"https://l1.example.com/a.m3u","epg":"https://epg.example.com/e.xml"},
                {"name":"坏EPG","url":"https://l2.example.com/a.m3u","epg":"not a url"}
            ]}""",
        )
        assertEquals(2, result.liveSources.size)
        assertEquals("https://epg.example.com/e.xml", result.liveSources[0].epg)
        assertNull(result.liveSources[1].epg)
    }

    // ---------------------------------------------------------------- 控制字符宽容

    @Test
    fun parseLenientJson_escapesRawControlCharsInStrings() {
        // 字符串字面量内的裸换行/制表符不应破坏解析
        val json = "{\"sources\":[{\"name\":\"换行\n名字\",\"url\":\"https://ctl.example.com/api.php/provide/vod\"}]}"
        val result = DirectSourceListParser.parse(json)
        assertEquals(1, result.sources.size)
        assertEquals("换行\n名字", result.sources.single().name)
        assertEquals("https://ctl.example.com/api.php/provide/vod", result.sources.single().url)
    }

    // ---------------------------------------------------------------- TVBOX

    @Test
    fun parseTvbox_sites_typeAndCmsRules() {
        val json = """
            {
              "sites": [
                {"key":"ok-type0","name":"CMS type0","type":0,"api":"https://t0.example.com/api.php/provide/vod/"},
                {"key":"ok-type1","name":"任意 type1","type":1,"api":"https://t1.example.com/vod"},
                {"key":"ok-type1-str","name":"字符串 type1","type":"1","api":"https://t1s.example.com/vod"},
                {"key":"ok-type4","name":"CMS type4","type":4,"api":"https://t4.example.com/api.php/provide/vod?ac=test"},
                {"key":"cms-quarter","name":"CMS ? 结尾","api":"https://q.example.com/api.php/provide/vod?ac=list"},
                {"key":"spider-type3","name":"type3","type":3,"api":"https://s3.example.com/api.php/provide/vod"},
                {"key":"spider-csp","name":"csp","api":"csp_DemoSpider"},
                {"key":"spider-jar","name":"jar","api":"https://s.example.com/Demo.jar"},
                {"key":"spider-js","name":"js","api":"https://s.example.com/demo.JS?x=1"},
                {"key":"spider-py","name":"py","api":"https://s.example.com/demo.py"},
                {"key":"spider-local","name":"本地路径","api":"./demo.jar"},
                {"key":"spider-local2","name":"上一级","api":"../demo"},
                {"key":"unsearchable","name":"不搜索","api":"https://u1.example.com/api.php/provide/vod","searchable":0},
                {"key":"unsearchable-str","name":"不搜索2","api":"https://u2.example.com/api.php/provide/vod","searchable":"0"},
                {"key":"xml-at","name":"at/xml","type":4,"api":"https://x.example.com/api.php/provide/vod/at/xml/"},
                {"key":"xml-http","name":"非CMS","type":0,"api":"https://plain.example.com/vod"},
                {"key":"type2","name":"type2","type":2,"api":"https://s2.example.com/api.php/provide/vod"},
                {"key":"no-api","name":"缺 api"},
                {"key":"non-http","name":"ftp","type":1,"api":"ftp://ftp.example.com/vod"}
              ],
              "lives": []
            }
        """.trimIndent()

        val result = DirectSourceListParser.parse(json, "https://subs.example.com/tvbox.json")

        assertEquals(DirectImportFormat.TVBOX, result.format)
        assertEquals(
            listOf("CMS type0", "任意 type1", "字符串 type1", "CMS type4", "CMS ? 结尾"),
            result.sources.map { it.name },
        )
        assertEquals("https://t0.example.com/api.php/provide/vod", result.sources[0].url)
        assertEquals("https://t1.example.com/vod", result.sources[1].url)
        assertEquals("https://t4.example.com/api.php/provide/vod?ac=test", result.sources[3].url)
        assertEquals("https://q.example.com/api.php/provide/vod?ac=list", result.sources[4].url)
        assertEquals("https://subs.example.com/tvbox.json", result.sources.first().subscriptionUrl)
        assertEquals(setOf(SourceOrigin.DIRECT), result.sources.first().origins)
        assertTrue(result.sources.all { it.enabled && it.sortOrder == 0 && it.key == it.id })

        assertEquals(2, result.invalid)
        assertEquals(
            mapOf(
                DirectSkipReason.SPIDER to 8,
                DirectSkipReason.UNSEARCHABLE to 2,
                DirectSkipReason.XML to 2,
            ),
            result.skippedByReason,
        )
        // 样本去重保序最多 3 个（不含 invalid 的缺 api / ftp）
        assertEquals(listOf("type3", "csp", "jar"), result.skippedSamples)
        assertEquals(0, result.duplicates)
        assertEquals(0, result.truncated)
    }

    @Test
    fun parseTvbox_type3SpiderEvenWhenApiIsCms() {
        val result = runCatching {
            DirectSourceListParser.parse(
                """{"sites":[{"name":"t3","type":3,"api":"https://a.example.com/api.php/provide/vod"}]}""",
            )
        }.exceptionOrNull()
        assertEquals(
            "配置中没有可直接导入的源：已跳过 1 个条目（Spider 引擎 1），如「t3」",
            result!!.message,
        )
    }

    @Test
    fun parseTvbox_type3WithoutApi_countsAsInvalidUrl() {
        // 服务端 collectVodSources 先判 api 缺失（invalid），再判 type==3（SPIDER）
        val result = DirectSourceListParser.parse(
            """{"sites":[{"name":"缺 api 的 type3","type":3},{"name":"正常","type":1,"api":"https://ok.example.com/vod"}]}""",
        )
        assertEquals(listOf("正常"), result.sources.map { it.name })
        assertEquals(1, result.invalid)
        assertTrue(result.skippedByReason.isEmpty())

        val error = runCatching {
            DirectSourceListParser.parse("""{"sites":[{"name":"缺 api 的 type3","type":3}]}""")
        }.exceptionOrNull()
        assertEquals(
            "配置中没有可直接导入的源：已跳过 1 个条目（地址不可用 1），如「缺 api 的 type3」",
            error!!.message,
        )

        // type=3 且有 api：仍按 Spider 跳过
        val spider = runCatching {
            DirectSourceListParser.parse(
                """{"sites":[{"name":"t3","type":3,"api":"https://a.example.com/api.php/provide/vod"}]}""",
            )
        }.exceptionOrNull()
        assertEquals(
            "配置中没有可直接导入的源：已跳过 1 个条目（Spider 引擎 1），如「t3」",
            spider!!.message,
        )
    }

    @Test
    fun parseTvbox_lives_invalidUrlCheckedBeforeType() {
        // 服务端 collectLiveSources 先归一化/校验 url（invalid），再判 type != 0（NON_M3U_LIVE）
        val json = """
            {"lives":[
              {"name":"坏地址 type1","type":1,"url":"ftp://l.example.com/a.m3u"},
              {"name":"有效","url":"https://l.example.com/ok.m3u"}
            ]}
        """.trimIndent()
        val result = DirectSourceListParser.parse(json)
        assertEquals(listOf("https://l.example.com/ok.m3u"), result.liveSources.map { it.url })
        assertEquals(1, result.invalid)
        assertTrue(result.skippedByReason.isEmpty())

        val error = runCatching {
            DirectSourceListParser.parse(
                """{"lives":[{"name":"坏地址 type1","type":1,"url":"ftp://l.example.com/a.m3u"}]}""",
            )
        }.exceptionOrNull()
        assertEquals(
            "配置中没有可直接导入的源：已跳过 1 个条目（地址不可用 1），如「坏地址 type1」",
            error!!.message,
        )

        // url 有效但 type 非 0：仍按 NON_M3U_LIVE 跳过
        val nonM3u = runCatching {
            DirectSourceListParser.parse(
                """{"lives":[{"name":"txt 直播","type":1,"url":"https://l.example.com/a.m3u"}]}""",
            )
        }.exceptionOrNull()
        assertEquals(
            "配置中没有可直接导入的源：已跳过 1 个条目（非 M3U 直播 1），如「txt 直播」",
            nonM3u!!.message,
        )
    }

    @Test
    fun parseTvbox_lives_only_keepsSubscriptionUrl() {
        val result = DirectSourceListParser.parse(
            """{"lives":[{"name":"只有直播","url":"https://live.example.com/a.m3u"}]}""",
            "https://subs.example.com/tvbox-live.json",
        )
        assertEquals(
            "https://subs.example.com/tvbox-live.json",
            result.liveSources.single().subscriptionUrl,
        )
        assertEquals(setOf(SourceOrigin.DIRECT), result.liveSources.single().origins)
    }

    @Test
    fun parseTvbox_spiderFeatureCheckedBeforeCmsAndTypeIrrelevant() {
        // api 命中 Spider 特征时直接 SPIDER，即使 type=1
        val json = """{"sites":[{"name":"csp 按特征","type":1,"api":"csp_Demo"},{"name":"正常","type":1,"api":"https://a.example.com/vod"}]}"""
        val result = DirectSourceListParser.parse(json)
        assertEquals(listOf("正常"), result.sources.map { it.name })
        assertEquals(mapOf(DirectSkipReason.SPIDER to 1), result.skippedByReason)
    }

    @Test
    fun parseTvbox_sites_nameDefaultsToHostnameAndIsAdultStrict() {
        val json = """
            {"sites":[
              {"api":"https://no-name.example.com/api.php/provide/vod","isAdult":"true"},
              {"name":"布尔成人","api":"https://adult.example.com/api.php/provide/vod","isAdult":true}
            ]}
        """.trimIndent()
        val result = DirectSourceListParser.parse(json)
        assertEquals("no-name.example.com", result.sources[0].name)
        assertFalse(result.sources[0].isAdult)
        assertTrue(result.sources[1].isAdult)
    }

    @Test
    fun parseTvbox_sites_dedupBeforeCap() {
        val entries = buildList {
            for (i in 1..100) add("""{"name":"源 $i","key":"k$i","api":"https://s$i.example.com/api.php/provide/vod"}""")
            add("""{"name":"源 1 重复","key":"dup","api":"https://S1.example.com/api.php/provide/vod/"}""")
            add("""{"name":"第 101","key":"k101","api":"https://s101.example.com/api.php/provide/vod"}""")
        }.joinToString(",")
        val result = DirectSourceListParser.parse("""{"sites":[$entries]}""")
        assertEquals(100, result.sources.size)
        assertEquals(1, result.duplicates)
        assertEquals(1, result.truncated)
    }

    @Test
    fun parseTvbox_lives_normalizesAndFilters() {
        val json = """
            {"lives":[
              {"name":"M3U","url":"https://l1.example.com/list.m3u8","epg":"https://epg.example.com/e.xml"},
              {"name":"M3U 斜杠","url":"https://l2.example.com/list.m3u/"},
              {"name":"未知扩展","url":"https://l3.example.com/list.php"},
              {"name":"type 非零","type":1,"url":"https://l4.example.com/a.m3u"},
              {"name":"type 字符串","type":"0","url":"https://l5.example.com/a.m3u"},
              {"name":"type 字符串非零","type":"2","url":"https://l6.example.com/a.m3u"},
              {"name":"txt 直播","url":"https://l7.example.com/list.txt"},
              {"name":"坏 epg","url":"https://l8.example.com/a.m3u","epg":"ftp://e.example.com/x"},
              {"name":"非法地址","url":"ftp://l9.example.com/a.m3u"},
              {"name":"重复","url":"https://l2.example.com/list.m3u"}
            ]}
        """.trimIndent()
        val result = DirectSourceListParser.parse(json)
        assertEquals(
            listOf(
                "https://l1.example.com/list.m3u8",
                "https://l2.example.com/list.m3u/",
                "https://l3.example.com/list.php",
                "https://l5.example.com/a.m3u",
                "https://l8.example.com/a.m3u",
            ),
            result.liveSources.map { it.url },
        )
        assertEquals("https://epg.example.com/e.xml", result.liveSources[0].epg)
        assertNull(result.liveSources[3].epg)
        assertNull(result.liveSources[4].epg)
        assertEquals(1, result.duplicates)
        assertEquals(1, result.invalid)
        assertEquals(mapOf(DirectSkipReason.NON_M3U_LIVE to 3), result.skippedByReason)
        assertEquals(listOf("type 非零", "type 字符串非零", "txt 直播"), result.skippedSamples)
        assertEquals(DirectImportFormat.TVBOX, result.format)
    }

    @Test
    fun parseTvbox_lives_dedupAndCapAtFifty() {
        val entries = (1..51).joinToString(",") { i ->
            """{"name":"L$i","url":"https://l$i.example.com/list.m3u"}"""
        }
        val result = DirectSourceListParser.parse(
            """{"lives":[$entries,{"name":"重复","url":"https://l1.example.com/list.m3u/"}]}""",
        )
        assertEquals(50, result.liveSources.size)
        assertEquals(1, result.duplicates)
        assertEquals(1, result.truncated)
    }

    @Test
    fun parseTvbox_livesOnly_importsLiveSources() {
        val result = DirectSourceListParser.parse(
            """{"lives":[{"name":"只有直播","url":"https://live.example.com/a.m3u"}]}""",
        )
        assertTrue(result.sources.isEmpty())
        assertEquals(1, result.liveSources.size)
        assertEquals("只有直播", result.liveSources.single().name)
        assertEquals(DirectImportFormat.TVBOX, result.format)
    }

    @Test
    fun parseTvbox_noUsableEntries_throwsWithSamples() {
        val error = runCatching {
            DirectSourceListParser.parse(
                """{"sites":[
                    {"name":"被跳过 A","type":3,"api":"https://a.example.com/vod"},
                    {"name":"被跳过 B","type":2,"api":"https://b.example.com/vod"},
                    {"name":"缺地址"},
                    {"name":"被跳过 C","type":3,"api":"https://c.example.com/vod"},
                    {"name":"被跳过 D","type":3,"api":"https://d.example.com/vod"}
                ]}""",
            )
        }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertEquals(
            "配置中没有可直接导入的源：已跳过 5 个条目（Spider 引擎 3、XML 接口 1、地址不可用 1），如「被跳过 A」「被跳过 B」「缺地址」",
            error!!.message,
        )
    }

    @Test
    fun parseTvbox_noUsableEntriesWithoutSkips_throwsEmptySitesMessage() {
        val error = runCatching {
            DirectSourceListParser.parse("""{"sites":[],"lives":[]}""")
        }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertEquals("配置中没有可用的站点（sites / lives 均为空）", error!!.message)

        val other = runCatching { DirectSourceListParser.parse("""{"sites":[]}""") }.exceptionOrNull()
        assertEquals("配置中没有可用的站点（sites / lives 均为空）", other!!.message)
    }

    // ---------------------------------------------------------------- 接口目录

    @Test
    fun parseSourceCatalog_normalizesAndDefaultsName() {
        val json = """
            [
              {"name":"目录 A","baseUrl":"https://cat-a.example.com/api.php/provide/vod/"},
              {"baseUrl":"https://cat-b.example.com/api.php/provide/vod?#"},
              {"name":"目录 A 重复","baseUrl":"https://CAT-A.example.com/api.php/provide/vod"}
            ]
        """.trimIndent()
        val result = DirectSourceListParser.parse(json, "https://subs.example.com/catalog.json")

        assertEquals(DirectImportFormat.SOURCE_CATALOG, result.format)
        assertEquals(2, result.sources.size)
        assertEquals("目录 A", result.sources[0].name)
        assertEquals("https://cat-a.example.com/api.php/provide/vod", result.sources[0].url)
        assertEquals("https://cat-a.example.com/api.php/provide/vod", result.sources[0].url.trimEnd('/'))
        assertEquals("cat-b.example.com", result.sources[1].name)
        assertEquals("https://cat-b.example.com/api.php/provide/vod", result.sources[1].url)
        assertEquals("https://subs.example.com/catalog.json", result.sources[0].subscriptionUrl)
        assertEquals(1, result.duplicates)
        assertNull(result.name)
    }

    @Test
    fun parseSourceCatalog_enabledFalseAndInvalidEntriesSkipped() {
        val json = """
            [
              {"name":"停用源","baseUrl":"https://disabled.example.com/api.php/provide/vod","enabled":false},
              {"name":"非 http","baseUrl":"ftp://bad.example.com/api.php/provide/vod"},
              {"name":"坏 baseUrl","baseUrl":"not a url"},
              {"name":"启用源","baseUrl":"https://ok.example.com/api.php/provide/vod","enabled":true}
            ]
        """.trimIndent()
        val result = DirectSourceListParser.parse(json)

        assertEquals(listOf("启用源"), result.sources.map { it.name })
        assertEquals(2, result.invalid)
        assertEquals(mapOf(DirectSkipReason.DISABLED to 1), result.skippedByReason)
        assertEquals(listOf("停用源", "非 http", "坏 baseUrl"), result.skippedSamples)
        assertEquals(DirectImportFormat.SOURCE_CATALOG, result.format)
    }

    @Test
    fun parseSourceCatalog_capsAtHundred() {
        val entries = (1..101).joinToString(",") { i ->
            """{"name":"目录 $i","baseUrl":"https://c$i.example.com/api.php/provide/vod"}"""
        }
        val result = DirectSourceListParser.parse("[$entries]")
        assertEquals(DirectSourceListParser.MAX_VOD_SOURCES, result.sources.size)
        assertEquals(1, result.truncated)
    }

    @Test
    fun parseSourceCatalog_noUsableEntries_throwsWithSamples() {
        val error = runCatching {
            DirectSourceListParser.parse(
                """[
                  {"name":"停用 A","baseUrl":"https://a.example.com/x","enabled":false},
                  {"name":"坏地址","baseUrl":"ftp://b.example.com/x"}
                ]""",
            )
        }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertEquals(
            "配置中没有可导入的接口源：已跳过 2 个条目（已停用 1、地址不可用 1），如「停用 A」「坏地址」",
            error!!.message,
        )
    }

    @Test
    fun parseSourceCatalog_emptyArray_throwsLibreTvEmptyMessage() {
        val error = runCatching { DirectSourceListParser.parse("[]") }.exceptionOrNull()
        assertEquals("订阅内容为空（没有点播源或直播源）", error!!.message)
    }

    @Test
    fun parseMixedBaseUrlAndUrlEntries_throwsMixingMessage() {
        val error = runCatching {
            DirectSourceListParser.parse(
                """[
                  {"name":"A","baseUrl":"https://a.example.com","enabled":false},
                  {"name":"B","url":"https://b.example.com"}
                ]""",
            )
        }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertEquals(
            "订阅内容混用了 baseUrl 与 url 两种条目，请统一为一种格式（接口目录用 baseUrl，LibreTV 源列表用 url）",
            error!!.message,
        )
    }

    @Test
    fun parse_categoryMixedWithNonObjectEntry_throwsMixingMessage() {
        val json = """[{"name":"A","baseUrl":"https://a.example.com"}, "noise"]"""
        val error = runCatching { DirectSourceListParser.parse(json) }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertEquals(
            "订阅内容混用了 baseUrl 与 url 两种条目，请统一为一种格式（接口目录用 baseUrl，LibreTV 源列表用 url）",
            error!!.message,
        )
    }

    // ---------------------------------------------------------------- 摘要文案

    @Test
    fun directImportSummary_summaryText_combinations() {
        assertEquals("已导入 1 个点播源。", DirectImportSummary(imported = 1).summaryText())
        assertEquals("已导入 2 个点播源、已导入 1 个直播源。", DirectImportSummary(imported = 2, importedLive = 1).summaryText())
        assertEquals(
            "已导入 2 个点播源、已导入 1 个直播源，跳过 1 个重复源，跳过 2 个不可用条目（Spider 引擎 1、XML 接口 1）。",
            DirectImportSummary(
                imported = 2,
                importedLive = 1,
                duplicates = 1,
                skippedByReason = mapOf(DirectSkipReason.SPIDER to 1, DirectSkipReason.XML to 1),
            ).summaryText(),
        )
        assertEquals(
            "已导入 1 个点播源，跳过 1 个无效地址，跳过 1 个不可用条目（不支持搜索 1），超出上限截断 2 条。",
            DirectImportSummary(
                imported = 1,
                invalid = 1,
                skippedByReason = mapOf(DirectSkipReason.UNSEARCHABLE to 1),
                truncated = 2,
            ).summaryText(),
        )
        assertEquals(
            "已导入 3 个直播源，跳过 1 个重复源。",
            DirectImportSummary(importedLive = 3, duplicates = 1).summaryText(),
        )
        assertEquals("已导入 5 个点播源。", DirectImportSummary(imported = 5, skippedByReason = emptyMap()).summaryText())
    }

    // ---------------------------------------------------------------- 目录解析出的 JSON 对象兼容

    @Test
    fun parse_tvboxObjectPayload_isNotMistakenForLibreTv() {
        val payload = JSONObject()
            .put("sites", JSONArray().put(JSONObject().put("name", "s").put("api", "https://s.example.com/api.php/provide/vod")))
        val result = DirectSourceListParser.parse(payload.toString())
        assertEquals(DirectImportFormat.TVBOX, result.format)
        assertEquals(1, result.sources.size)
    }
}
