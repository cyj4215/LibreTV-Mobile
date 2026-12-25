package com.cyj4215.libretvmobile.data.repository

import com.cyj4215.libretvmobile.data.api.SearchFailure
import com.cyj4215.libretvmobile.data.api.SearchItem
import com.cyj4215.libretvmobile.data.api.SearchResult
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchAggregatorTest {
    private fun item(sourceKey: String, sourceName: String, vodId: String, name: String) = SearchItem(
        sourceKey = sourceKey,
        sourceName = sourceName,
        sourceUrl = "https://$sourceKey.example.com/api.php/provide/vod",
        vodId = vodId,
        name = name,
        pic = "",
        typeName = "",
        year = "",
        area = "",
        remarks = "",
    )

    @Test
    fun merge_deduplicatesBySourceKeyAndVodIdAndSortsExactMatchFirst() {
        val server = SearchResult(
            items = listOf(item("s1", "源1", "1", "服务端同名"), item("s1", "源1", "2", "测试影片")),
            failedSources = 0,
        )
        val direct = SearchResult(
            items = listOf(
                item("d1", "直连源", "2", "测试影片"),
                item("s1", "源1", "1", "直连改名"),
                item("d1", "直连源", "3", "其他测试影片"),
            ),
            failedSources = 0,
        )

        val merged = SearchAggregator.merge(server, direct, "测试影片")

        assertEquals("测试影片", merged.items.first().name)
        assertEquals(4, merged.items.size)
        assertEquals(
            setOf("s1_1", "s1_2", "d1_2", "d1_3"),
            merged.items.map { "${it.sourceKey}_${it.vodId}" }.toSet(),
        )
        assertEquals(listOf("测试影片", "测试影片"), merged.items.take(2).map { it.name })
        assertEquals(listOf("d1_2"), merged.items.take(2).filter { it.sourceKey == "d1" }.map { "${it.sourceKey}_${it.vodId}" })
        val sameKey = merged.items.filter { it.sourceKey == "s1" && it.vodId == "1" }
        assertEquals(1, sameKey.size)
        assertEquals("服务端同名", sameKey.single().name)
        assertEquals(0, merged.items.count { it.name == "直连改名" })
    }

    @Test
    fun merge_exactTitleMatchOutranksShorterNonExactTitle() {
        val server = SearchResult(
            items = listOf(item("s1", "源1", "1", "测试")),
            failedSources = 0,
        )
        val direct = SearchResult(
            items = listOf(item("d1", "直连源", "2", "测试影片")),
            failedSources = 0,
        )

        val merged = SearchAggregator.merge(server, direct, "测试影片")

        assertEquals(listOf("测试影片", "测试"), merged.items.map { it.name })
        assertEquals("测试影片", merged.items.first().name)
    }

    @Test
    fun sortItems_ordersExactMatchesThenChineseNameThenSourceName() {
        val items = listOf(
            item("s2", "源2", "1", "其他测试影片"),
            item("s1", "源1", "2", "测试影片"),
            item("d1", "直连源", "3", "测试影片"),
            item("s1", "源1", "4", "测试影片 2"),
        )

        val sorted = SearchAggregator.sortItems(items, "测试影片")

        assertEquals(listOf("源1", "直连源"), sorted.take(2).map { it.sourceName })
        assertEquals(listOf("测试影片 2", "其他测试影片"), sorted.drop(2).map { it.name })
    }

    @Test
    fun sortItems_breaksSameNameTieBySourceNameWhenInputOrderReversed() {
        val items = listOf(
            item("d1", "直连源", "1", "同名影片"),
            item("s1", "源1", "2", "同名影片"),
        )

        val sorted = SearchAggregator.sortItems(items, "同名影片")

        assertEquals(listOf("源1", "直连源"), sorted.map { it.sourceName })
    }

    @Test
    fun merge_keepsFailuresAndAddsServerFailure() {
        val merged = SearchAggregator.merge(
            server = SearchResult(
                items = emptyList(),
                failedSources = 0,
                failures = listOf(SearchFailure("s1", "服务端源", "HTTP 503")),
            ),
            direct = SearchResult(
                items = listOf(item("d1", "直连源", "1", "直连片")),
                failedSources = 999,
                failures = listOf(SearchFailure("d2", "直连源 2", "HTTP 500")),
            ),
            keyword = "直连片",
            extraServerFailure = SearchFailure("", "服务端", "网络请求失败"),
        )

        assertEquals(3, merged.failedSources)
        assertEquals(listOf("服务端源", "直连源 2", "服务端"), merged.failures.map { it.sourceName })
        assertEquals(
            listOf(
                SearchFailure("s1", "服务端源", "HTTP 503"),
                SearchFailure("d2", "直连源 2", "HTTP 500"),
                SearchFailure("", "服务端", "网络请求失败"),
            ),
            merged.failures,
        )
    }
}
