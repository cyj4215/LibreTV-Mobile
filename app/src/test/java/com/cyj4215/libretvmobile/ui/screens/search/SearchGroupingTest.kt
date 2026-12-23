package com.cyj4215.libretvmobile.ui.screens.search

import com.cyj4215.libretvmobile.data.api.SearchItem
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchGroupingTest {
    @Test
    fun groupSearchResults_mergesSameNormalizedTitleAcrossSources() {
        val groups = SearchGrouping.group(
            listOf(
                item("流浪地球", "源 A", "a", "1", year = "2019"),
                item("流浪 地球", "源 B", "b", "2", year = "2019"),
            ),
        )

        assertEquals(1, groups.size)
        assertEquals(2, groups.single().sources.size)
        assertEquals("流浪地球", groups.single().title)
    }

    @Test
    fun groupSearchResults_keepsDifferentYearsAsSeparateGroups() {
        val groups = SearchGrouping.group(
            listOf(
                item("同名影片", "源 A", "a", "1", year = "2019"),
                item("同名影片", "源 B", "b", "2", year = "2023"),
            ),
        )

        assertEquals(2, groups.size)
        assertEquals(listOf("2019", "2023"), groups.map { it.preferredItem.year })
    }

    @Test
    fun groupSearchResults_ordersGroupsByOriginalResultOrder() {
        val groups = SearchGrouping.group(
            listOf(
                item("第二部", "源 A", "a", "1"),
                item("第一部", "源 B", "b", "2"),
                item("第二部", "源 C", "c", "3"),
            ),
        )

        assertEquals(listOf("第二部", "第一部"), groups.map { it.title })
    }

    @Test
    fun groupSearchResults_deduplicatesSameSourceAndVodId() {
        val groups = SearchGrouping.group(
            listOf(
                item("重复影片", "源 A", "a", "1"),
                item("重复影片", "源 A", "a", "1"),
                item("重复影片", "源 B", "b", "2"),
            ),
        )

        assertEquals(2, groups.single().sources.size)
    }

    @Test
    fun groupSearchResults_sourceWithoutYearMergesIntoKnownYearGroup() {
        val groups = SearchGrouping.group(
            listOf(
                item("繁花", "源 A", "a", "1", year = "2023"),
                item("繁花", "源 B", "b", "2"),
            ),
        )

        assertEquals(1, groups.size)
        assertEquals(2, groups.single().sources.size)
        assertEquals("2023", groups.single().preferredItem.year)
    }

    @Test
    fun groupSearchResults_blankYearFirst_isCompletedByLaterKnownYear() {
        val groups = SearchGrouping.group(
            listOf(
                item("繁花", "源 A", "a", "1"),
                item("繁花", "源 B", "b", "2", year = "2023"),
            ),
        )

        assertEquals(1, groups.size)
        assertEquals(2, groups.single().sources.size)
        assertEquals("繁花", groups.single().title)
    }

    @Test
    fun groupSearchResults_missingYearDoesNotMergeDistinctKnownYears() {
        val groups = SearchGrouping.group(
            listOf(
                item("同名影片", "源 A", "a", "1", year = "2020"),
                item("同名影片", "源 B", "b", "2", year = "2022"),
                item("同名影片", "源 C", "c", "3"),
            ),
        )

        assertEquals(2, groups.size)
        assertEquals(listOf("2020", "2022"), groups.map { it.preferredItem.year })
        assertEquals(listOf(2, 1), groups.map { it.sources.size })
    }

    private fun item(
        title: String,
        sourceName: String,
        sourceKey: String,
        vodId: String,
        year: String = "",
    ): SearchItem = SearchItem(
        sourceKey = sourceKey,
        sourceName = sourceName,
        sourceUrl = "https://$sourceKey.example.com/api.php/provide/vod",
        vodId = vodId,
        name = title,
        pic = "",
        typeName = "",
        year = year,
        area = "",
        remarks = "",
    )
}
