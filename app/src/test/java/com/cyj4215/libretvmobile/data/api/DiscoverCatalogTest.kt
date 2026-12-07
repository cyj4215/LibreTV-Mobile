package com.cyj4215.libretvmobile.data.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscoverCatalogTest {
    @Test
    fun movieTags_keepThemeRegionAndGenreGroups() {
        val tags = DiscoverCatalog.movieTagGroups.flatMap { it.tags }

        assertTrue(
            tags.containsAll(
                listOf("热门", "最新", "经典", "豆瓣高分", "冷门佳片", "华语", "欧美", "韩国", "日本", "动画"),
            ),
        )
    }

    @Test
    fun tvTags_includeRegionalHotDramaGroups() {
        val tags = DiscoverCatalog.tvTagGroups.flatMap { it.tags }

        assertTrue(
            tags.containsAll(
                listOf("热门", "国产剧", "日剧", "韩剧", "美剧", "英剧", "港剧", "日本动画", "综艺", "纪录片"),
            ),
        )
        assertFalse(tags.contains("最新"))
        assertFalse(tags.contains("经典"))
        assertFalse(tags.contains("豆瓣高分"))
        assertFalse(tags.contains("欧美"))
        assertFalse(tags.contains("日本"))
    }

    @Test
    fun normalizeDoubanTag_usesDefaultWhenTagDoesNotBelongToType() {
        assertEquals("热门", DiscoverCatalog.normalizeDoubanTag("tv", "欧美"))
        assertEquals("日剧", DiscoverCatalog.normalizeDoubanTag("tv", "日剧"))
        assertEquals("热门", DiscoverCatalog.normalizeDoubanTag("movie", "不存在"))
    }

    @Test
    fun normalizeDoubanTag_mapsLegacyHighScoreAliasForMoviesOnly() {
        assertEquals("豆瓣高分", DiscoverCatalog.normalizeDoubanTag("movie", "高分"))
        assertEquals("热门", DiscoverCatalog.normalizeDoubanTag("tv", "高分"))
    }

    @Test
    fun normalizeHotListId_fallsBackFromBaiduToMovieWeekly() {
        assertEquals("douban_movie_weekly", DiscoverCatalog.normalizeHotListId("baidu_teleplay"))
        assertEquals("douban_tv_chinese", DiscoverCatalog.normalizeHotListId("douban_tv_chinese"))
        assertEquals(5, DiscoverCatalog.hotLists.size)
        assertFalse(DiscoverCatalog.hotLists.any { it.id == "baidu_teleplay" })
    }

    @Test
    fun hotLists_areExactlyTheFiveDoubanWeeklyCharts() {
        assertEquals(
            listOf(
                "douban_movie_weekly",
                "douban_tv_chinese",
                "douban_tv_global",
                "douban_show_chinese",
                "douban_show_global",
            ),
            DiscoverCatalog.hotLists.map { it.id },
        )
    }
}
