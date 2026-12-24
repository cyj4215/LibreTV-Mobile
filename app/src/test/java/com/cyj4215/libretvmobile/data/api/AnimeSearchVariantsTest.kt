package com.cyj4215.libretvmobile.data.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimeSearchVariantsTest {
    @Test
    fun fromDetail_ordersChineseOriginalThenChineseAlias() {
        val variants = AnimeSearchVariants.fromDetail(
            AnimeDetail(
                id = "418229",
                nameCn = "魔法少女育成计划 restart",
                name = "魔法少女育成計画 restart",
                aliases = listOf(
                    "Magical Girl Raising Project Restart",
                    "Mahou Shoujo Ikusei Keikaku: restart",
                    "魔法少女育成计划 第二季",
                ),
            ),
        )

        assertEquals(
            listOf(
                AnimeSearchVariant("中文名", "魔法少女育成计划 restart"),
                AnimeSearchVariant("原名", "魔法少女育成計画 restart"),
                AnimeSearchVariant("别名", "魔法少女育成计划 第二季"),
            ),
            variants,
        )
    }

    @Test
    fun fromSummary_withoutChineseName_usesOriginalAsPrimary() {
        val variants = AnimeSearchVariants.fromSummary(
            AnimeSummary(id = "1", nameCn = "", name = "ロメリア戦記"),
        )

        assertEquals(listOf(AnimeSearchVariant("原名", "ロメリア戦記")), variants)
    }

    @Test
    fun fromDetail_skipsOriginalAndAliasesDuplicatingTitles() {
        val variants = AnimeSearchVariants.fromDetail(
            AnimeDetail(
                id = "1",
                nameCn = "作品",
                name = "作品",
                aliases = listOf("  作品  ", "别名 A", "别名 a", "别名B"),
            ),
        )

        assertEquals(
            listOf(
                AnimeSearchVariant("中文名", "作品"),
                AnimeSearchVariant("别名", "别名 A"),
                AnimeSearchVariant("别名", "别名B"),
            ),
            variants,
        )
    }

    @Test
    fun fromDetail_fallsBackToNonChineseAliasWhenNoChineseAliasExists() {
        val variants = AnimeSearchVariants.fromDetail(
            AnimeDetail(
                id = "1",
                nameCn = "中文名",
                name = "原名",
                aliases = listOf("English Title"),
            ),
        )

        assertEquals(
            listOf(
                AnimeSearchVariant("中文名", "中文名"),
                AnimeSearchVariant("原名", "原名"),
                AnimeSearchVariant("别名", "English Title"),
            ),
            variants,
        )
    }

    @Test
    fun fromDetail_filtersNoiseAliasesAndKeepsMaximumThree() {
        val variants = AnimeSearchVariants.fromDetail(
            AnimeDetail(
                id = "1",
                nameCn = "中文名",
                name = "原名",
                aliases = listOf(
                    "",
                    "   ",
                    "http://example.com/a",
                    "https://example.com/b",
                    "x".repeat(41),
                    "有效别名",
                    "第二别名",
                ),
            ),
        )

        assertEquals(3, variants.size)
        assertEquals(AnimeSearchVariant("别名", "有效别名"), variants[2])
    }

    @Test
    fun fromDetail_aliasEqualToTitleIsSkippedInFavorOfNextAlias() {
        val variants = AnimeSearchVariants.fromDetail(
            AnimeDetail(
                id = "1",
                nameCn = "中文名",
                name = "原名",
                aliases = listOf("中文名", "真正的别名"),
            ),
        )

        assertEquals(
            listOf(
                AnimeSearchVariant("中文名", "中文名"),
                AnimeSearchVariant("原名", "原名"),
                AnimeSearchVariant("别名", "真正的别名"),
            ),
            variants,
        )
    }

    @Test
    fun fromDetail_blankTitles_producesNoVariants() {
        val variants = AnimeSearchVariants.fromDetail(
            AnimeDetail(id = "1", nameCn = "  ", name = "", aliases = listOf("别名")),
        )

        assertTrue(variants.isEmpty())
    }

    @Test
    fun fromDetail_trimsWhitespaceInQueries() {
        val variants = AnimeSearchVariants.fromDetail(
            AnimeDetail(id = "1", nameCn = "  中文名  ", name = " 原名 "),
        )

        assertEquals(
            listOf(AnimeSearchVariant("中文名", "中文名"), AnimeSearchVariant("原名", "原名")),
            variants,
        )
    }
}
