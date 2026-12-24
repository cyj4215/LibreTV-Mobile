package com.cyj4215.libretvmobile.data.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimeGenresTest {
    @Test
    fun filters_startWithAllAndHaveNoDuplicates() {
        assertEquals("全部", AnimeGenres.filters.first())
        assertEquals(AnimeGenres.filters.size, AnimeGenres.filters.distinct().size)
        assertTrue(AnimeGenres.filters.containsAll(listOf("热血", "奇幻", "恋爱", "科幻", "治愈", "日常", "搞笑", "校园", "悬疑", "机战", "运动", "音乐", "历史", "冒险", "异世界", "推理", "百合", "催泪")))
    }

    @Test
    fun normalizeFilter_acceptsKnownAndFallsBackToAll() {
        assertEquals("热血", AnimeGenres.normalizeFilter(" 热血 "))
        assertEquals("全部", AnimeGenres.normalizeFilter("不存在的类型"))
        assertEquals("全部", AnimeGenres.normalizeFilter(null))
        assertEquals("全部", AnimeGenres.normalizeFilter(""))
    }

    @Test
    fun tagFor_returnsNullForAllAndTagNameOtherwise() {
        assertNull(AnimeGenres.tagFor("全部"))
        assertNull(AnimeGenres.tagFor(null))
        assertEquals("治愈", AnimeGenres.tagFor("治愈"))
    }

    @Test
    fun displayGenres_filtersProductionNoiseAndDeduplicates() {
        val genres = AnimeGenres.displayGenres(
            listOf("治愈", "漫画改", "日常", "2026年1月", "TV", "治愈", "日本", "牛尾憲輔", "青春"),
        )

        assertEquals(listOf("治愈", "日常", "青春"), genres)
    }

    @Test
    fun displayGenres_respectsLimitAndEmptyInput() {
        assertTrue(AnimeGenres.displayGenres(emptyList()).isEmpty())
        assertTrue(AnimeGenres.displayGenres(listOf("治愈", "日常"), limit = 0).isEmpty())
        assertEquals(listOf("治愈", "日常"), AnimeGenres.displayGenres(listOf("治愈", "日常", "奇幻"), limit = 2))
    }
}
