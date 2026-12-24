package com.cyj4215.libretvmobile.ui.screens.anime

import com.cyj4215.libretvmobile.data.api.AnimeSummary
import java.time.LocalDate

object AnimeFormat {
    val weekdayLabels: List<String> = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
    val calendarTabs: List<String> = listOf("今天") + weekdayLabels + listOf("全部")

    fun weekdayLabel(weekday: Int?): String =
        weekday?.takeIf { it in 1..7 }?.let { weekdayLabels[it - 1] }.orEmpty()

    fun todayWeekday(date: LocalDate = LocalDate.now()): Int = date.dayOfWeek.value

    fun seasonLabel(date: LocalDate = LocalDate.now()): String {
        val season = when (date.monthValue) {
            1, 2, 3 -> "冬"
            4, 5, 6 -> "春"
            7, 8, 9 -> "夏"
            else -> "秋"
        }
        return "${date.year} $season"
    }

    /** 当季放送卡：周X · 开播日期；分类浏览卡：类型 · 开播日期。 */
    fun cardMeta(item: AnimeSummary): String {
        val weekday = weekdayLabel(item.weekday).takeIf { it.isNotEmpty() }
        val date = item.airDate.trim().takeIf { it.isNotEmpty() }
        if (weekday != null) return listOfNotNull(weekday, date).joinToString(" · ")
        val genres = item.genres.take(2).joinToString(" · ")
        return listOfNotNull(genres.takeIf { it.isNotEmpty() }, date).joinToString(" · ")
    }

    fun episodesLabel(episodes: String): String {
        val trimmed = episodes.trim()
        if (trimmed.isEmpty()) return ""
        return if (trimmed.all(Char::isDigit)) "全 $trimmed 话" else "话数 $trimmed"
    }

    fun rankLabel(rank: Int?): String = rank?.takeIf { it > 0 }?.let { "排名 #$it" }.orEmpty()
}
