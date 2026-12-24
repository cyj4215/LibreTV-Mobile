package com.cyj4215.libretvmobile.data.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LibreTvJsonTest {
    @Test
    fun parseStatus_acceptsStringAndObjectSubscriptions() {
        val status = LibreTvJson.parseStatus(
            """
            {
              "passwordRequired": true,
              "verified": false,
              "version": "2.24.3",
              "defaultSources": [
                {
                  "key": "custom_0",
                  "name": "示例源",
                  "url": "https://source.example.com/api.php/provide/vod/",
                  "detail": "https://source.example.com",
                  "isAdult": false
                }
              ],
              "defaultSubscriptions": [
                "https://subs.example.com/a.json",
                {"url": "https://subs.example.com/b.json", "name": "备用订阅"}
              ]
            }
            """.trimIndent(),
        )

        assertEquals("2.24.3", status.version)
        assertEquals(1, status.defaultSources.size)
        assertEquals("custom_0", status.defaultSources.single().key)
        assertEquals(SourceOrigin.SERVER_DEFAULT, status.defaultSources.single().origins.single())
        assertEquals(2, status.defaultSubscriptions.size)
        assertEquals("备用订阅", status.defaultSubscriptions[1].name)
    }

    @Test
    fun parseStatus_ignoresUnknownOptionalFields() {
        val status = LibreTvJson.parseStatus(
            """
            {
              "passwordRequired": false,
              "verified": true,
              "version": "2.24.3",
              "futureField": {"nested": true},
              "defaultSources": [],
              "defaultSubscriptions": []
            }
            """.trimIndent(),
        )

        assertTrue(status.verified)
        assertTrue(status.defaultSources.isEmpty())
    }

    @Test
    fun parseStatus_readsRecommendAndLiveDefaults() {
        val status = LibreTvJson.parseStatus(
            """
            {
              "passwordRequired": true,
              "verified": true,
              "version": "2.24.3",
              "defaultSources": [],
              "defaultSubscriptions": [],
              "defaultLiveSources": [{"key":"live_0","name":"央视组","url":"https://live.example/list.m3u","epg":"https://live.example/epg.xml"}],
              "defaultRecommendSource": "hot-list",
              "defaultImageMode": "proxy"
            }
            """.trimIndent(),
        )

        assertEquals(RecommendSource.HOT_LIST, status.defaultRecommendSource)
        assertEquals(ImageMode.PROXY, status.defaultImageMode)
        assertEquals("央视组", status.defaultLiveSources.single().name)
        assertEquals("https://live.example/epg.xml", status.defaultLiveSources.single().epg)
    }

    @Test
    fun parseStatus_legacyBangumiRecommendSource_fallsBackToNull() {
        val status = LibreTvJson.parseStatus(
            """{"passwordRequired":true,"verified":true,"version":"2.24.3","defaultRecommendSource":"bangumi"}""",
        )

        assertNull(status.defaultRecommendSource)
    }

    @Test
    fun parseSourceListPayload_readsBothSourceKinds() {
        val payload = LibreTvJson.parseSourceListPayload(
            """{"sources":[{"name":"点播","url":"https://vod.example/api.php/provide/vod"}],"liveSources":[{"name":"直播","url":"https://live.example/list.m3u","epg":"https://live.example/epg.xml"}]}""",
        )

        assertEquals("点播", payload.sources.single().name)
        assertEquals("直播", payload.liveSources.single().name)
        assertEquals("https://live.example/epg.xml", payload.liveSources.single().epg)
    }

    @Test
    fun parseSearch_returnsItemsAndFailureCount() {
        val result = LibreTvJson.parseSearch(
            """
            {
              "list": [
                {
                  "sourceKey": "custom_0",
                  "sourceName": "示例源",
                  "sourceUrl": "https://source.example.com/api.php/provide/vod",
                  "vodId": "12345",
                  "name": "流浪地球",
                  "pic": "https://img.example.com/a.jpg",
                  "typeName": "科幻",
                  "year": "2019",
                  "area": "中国大陆",
                  "remarks": "HD"
                }
              ],
              "failures": [
                {"sourceKey": "broken", "error": "timeout"}
              ]
            }
            """.trimIndent(),
        )

        assertEquals(1, result.items.size)
        assertEquals(1, result.failedSources)
        assertEquals("12345", result.items.single().vodId)
        assertEquals("科幻", result.items.single().typeName)
    }

    @Test
    fun parseSearch_readsFailureDetails() {
        val result = LibreTvJson.parseSearch(
            """
            {
              "list": [],
              "failures": [
                {"sourceKey": "broken", "sourceName": "坏源", "error": "timeout"}
              ]
            }
            """.trimIndent(),
        )

        assertEquals("坏源", result.failures.single().sourceName)
        assertEquals("broken", result.failures.single().sourceKey)
        assertEquals("timeout", result.failures.single().message)
        assertEquals(1, result.failedSources)
    }

    @Test
    fun parseSearch_failureWithoutName_usesSourceKeyFallback() {
        val result = LibreTvJson.parseSearch(
            """
            {
              "list": [],
              "failures": [
                {"sourceKey": "custom_2", "message": "500"}
              ]
            }
            """.trimIndent(),
        )

        assertEquals("custom_2", result.failures.single().sourceName)
        assertEquals("500", result.failures.single().message)
    }

    @Test
    fun parseSearch_failureWithoutDetails_keepsCountOnly() {
        val result = LibreTvJson.parseSearch(
            """
            {
              "list": [],
              "failures": [
                {"sourceKey": "broken"}
              ]
            }
            """.trimIndent(),
        )

        assertEquals(1, result.failures.size)
        assertEquals("broken", result.failures.single().sourceName)
        assertEquals("", result.failures.single().message)
        assertEquals(result.failures.size, result.failedSources)
    }

    @Test
    fun parseSearch_missingSourceUrlUsesEmptyString() {
        val result = LibreTvJson.parseSearch(
            """
            {
              "list": [
                {
                  "sourceKey": "custom_1",
                  "sourceName": "另一源",
                  "vodId": "9",
                  "name": "测试影片"
                }
              ],
              "failures": []
            }
            """.trimIndent(),
        )

        assertEquals("", result.items.single().sourceUrl)
        assertEquals("", result.items.single().pic)
    }

    @Test
    fun parseSourceList_preservesKeyAndOrigin() {
        val sources = LibreTvJson.parseSourceList(
            """
            {
              "sources": [
                {
                  "key": "json_source",
                  "name": "JSON 源",
                  "url": "https://json.example.com/api.php/provide/vod",
                  "detail": "https://json.example.com"
                }
              ]
            }
            """.trimIndent(),
            SourceOrigin.SERVER_SUBSCRIPTION,
        )

        assertEquals("json_source", sources.single().key)
        assertEquals(SourceOrigin.SERVER_SUBSCRIPTION, sources.single().origins.single())
        assertEquals("JSON 源", sources.single().name)
    }

    @Test
    fun parseDetail_returnsEpisodeUrlsAndInfo() {
        val detail = LibreTvJson.parseDetail(
            """
            {
              "episodes": [
                "https://cdn.example.com/01/index.m3u8",
                "https://cdn.example.com/02/index.m3u8"
              ],
              "videoInfo": {
                "title": "测试剧集",
                "cover": "https://img.example.com/tv.jpg",
                "desc": "剧情简介",
                "remarks": "更新至2集",
                "year": "2026",
                "area": "中国大陆",
                "actor": "演员甲,演员乙"
              }
            }
            """.trimIndent(),
        )

        assertEquals(2, detail.episodes.size)
        assertEquals("测试剧集", detail.info.title)
        assertEquals("剧情简介", detail.info.description)
        assertEquals("演员甲,演员乙", detail.info.actor)
    }

    @Test
    fun parseDetail_rejectsEmptyEpisodeList() {
        assertThrows(LibreTvParseException::class.java) {
            LibreTvJson.parseDetail(
                """
                {
                  "episodes": [],
                  "videoInfo": {"title": "空资源"}
                }
                """.trimIndent(),
            )
        }
    }

    @Test
    fun parseSourceList_acceptsLibreTvAndTvBoxShapes() {
        val tvBox = LibreTvJson.parseSourceList(
            """
            {
              "sites": [
                {"key": "cms", "name": "CMS 源", "type": "1", "api": "https://cms.example.com/api.php/provide/vod"},
                {"key": "spider", "name": "网页源", "type": "3", "api": "https://spider.example.com"}
              ]
            }
            """.trimIndent(),
            SourceOrigin.MANUAL,
        )

        assertEquals(1, tvBox.size)
        assertEquals("CMS 源", tvBox.single().name)
        assertEquals("https://cms.example.com/api.php/provide/vod", tvBox.single().url)
    }
}
