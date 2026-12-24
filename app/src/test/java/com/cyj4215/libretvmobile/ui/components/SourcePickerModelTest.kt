package com.cyj4215.libretvmobile.ui.components

import com.cyj4215.libretvmobile.data.api.SearchItem
import org.junit.Assert.assertEquals
import org.junit.Test

class SourcePickerModelTest {
    @Test
    fun sourceMetaLine_joinsNonBlankMetadataWithoutDuplicates() {
        assertEquals("2026 · 高清", sourceMetaLine(item(year = "2026", remarks = " 高清 ")))
        assertEquals("高清", sourceMetaLine(item(year = "", remarks = "高清")))
        assertEquals("", sourceMetaLine(item(year = " ", remarks = "")))
        assertEquals("2026", sourceMetaLine(item(year = "2026", remarks = "2026")))
    }

    @Test
    fun pickerAlternatives_dropsCurrentSourceAndDuplicates() {
        val current = item(sourceKey = "a", vodId = "1")
        val b = item(sourceKey = "b", vodId = "2")
        val c = item(sourceKey = "c", vodId = "3")

        val result = pickerAlternatives(
            currentSourceKey = current.sourceKey,
            currentVodId = current.vodId,
            alternatives = listOf(current, b, b.copy(sourceName = "重复源"), c),
        )

        assertEquals(listOf(b, c), result)
    }

    @Test
    fun pickerAlternatives_keepsSameSourceForDifferentVodId() {
        val current = item(sourceKey = "a", vodId = "1")
        val otherEntry = item(sourceKey = "a", vodId = "2")

        val result = pickerAlternatives(
            currentSourceKey = current.sourceKey,
            currentVodId = current.vodId,
            alternatives = listOf(current, otherEntry),
        )

        assertEquals(listOf(otherEntry), result)
    }

    private fun item(
        sourceKey: String = "a",
        vodId: String = "1",
        year: String = "2026",
        remarks: String = "更新中",
    ): SearchItem = SearchItem(
        sourceKey = sourceKey,
        sourceName = "源 A",
        sourceUrl = "https://a.example.com/api.php/provide/vod",
        vodId = vodId,
        name = "测试剧集",
        pic = "",
        typeName = "剧情",
        year = year,
        area = "中国大陆",
        remarks = remarks,
    )
}
