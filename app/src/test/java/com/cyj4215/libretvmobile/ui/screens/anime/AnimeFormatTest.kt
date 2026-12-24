package com.cyj4215.libretvmobile.ui.screens.anime

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class AnimeFormatTest {
    @Test
    fun weekdayLabel_mapsOneToSevenAndRejectsInvalid() {
        assertEquals("周一", AnimeFormat.weekdayLabel(1))
        assertEquals("周四", AnimeFormat.weekdayLabel(4))
        assertEquals("周日", AnimeFormat.weekdayLabel(7))
        assertEquals("", AnimeFormat.weekdayLabel(null))
        assertEquals("", AnimeFormat.weekdayLabel(0))
        assertEquals("", AnimeFormat.weekdayLabel(8))
    }

    @Test
    fun todayWeekday_matchesCalendarWeekday() {
        assertEquals(4, AnimeFormat.todayWeekday(LocalDate.of(2026, 12, 24)))
        assertEquals(1, AnimeFormat.todayWeekday(LocalDate.of(2026, 12, 21)))
        assertEquals(7, AnimeFormat.todayWeekday(LocalDate.of(2026, 12, 27)))
    }

    @Test
    fun seasonLabel_usesQuarterBoundaries() {
        assertEquals("2026 冬", AnimeFormat.seasonLabel(LocalDate.of(2026, 1, 1)))
        assertEquals("2026 冬", AnimeFormat.seasonLabel(LocalDate.of(2026, 3, 31)))
        assertEquals("2026 春", AnimeFormat.seasonLabel(LocalDate.of(2026, 4, 1)))
        assertEquals("2026 夏", AnimeFormat.seasonLabel(LocalDate.of(2026, 7, 1)))
        assertEquals("2026 秋", AnimeFormat.seasonLabel(LocalDate.of(2026, 10, 1)))
        assertEquals("2026 秋", AnimeFormat.seasonLabel(LocalDate.of(2026, 12, 24)))
        assertEquals("2027 冬", AnimeFormat.seasonLabel(LocalDate.of(2027, 1, 1)))
    }

    @Test
    fun cardMeta_showsWeekdayForSeasonAndGenresForCatalog() {
        assertEquals(
            "周四 · 2026-10-01",
            AnimeFormat.cardMeta(animeSummary(weekday = 4, airDate = "2026-10-01")),
        )
        assertEquals("周四", AnimeFormat.cardMeta(animeSummary(weekday = 4)))
        assertEquals(
            "治愈 · 日常 · 2023-09-29",
            AnimeFormat.cardMeta(animeSummary(airDate = "2023-09-29", genres = listOf("治愈", "日常", "奇幻"))),
        )
        assertEquals("奇幻", AnimeFormat.cardMeta(animeSummary(genres = listOf("奇幻"))))
        assertEquals("2026-10-01", AnimeFormat.cardMeta(animeSummary(airDate = "2026-10-01")))
        assertEquals("", AnimeFormat.cardMeta(animeSummary()))
    }

    @Test
    fun episodesLabel_formatsNumbersAndOtherText() {
        assertEquals("全 12 话", AnimeFormat.episodesLabel("12"))
        assertEquals("话数 12.5", AnimeFormat.episodesLabel("12.5"))
        assertEquals("", AnimeFormat.episodesLabel(" "))
    }

    @Test
    fun rankLabel_hidesZeroAndNull() {
        assertEquals("排名 #12", AnimeFormat.rankLabel(12))
        assertEquals("", AnimeFormat.rankLabel(0))
        assertEquals("", AnimeFormat.rankLabel(null))
    }

    @Test
    fun calendarTabs_coverTodayWeekdaysAndAll() {
        assertEquals(listOf("今天", "周一", "周二", "周三", "周四", "周五", "周六", "周日", "全部"), AnimeFormat.calendarTabs)
    }
}
