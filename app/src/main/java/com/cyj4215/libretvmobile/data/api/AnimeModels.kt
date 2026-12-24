package com.cyj4215.libretvmobile.data.api

/** 番剧资料来源：Bangumi 番组计划（公开只读接口，经用户服务端 /api/proxy 读取）。 */
object BangumiEndpoints {
    const val CALENDAR_URL = "https://api.bgm.tv/calendar"

    fun subjectUrl(id: String): String = "https://api.bgm.tv/v0/subjects/$id"

    fun isSubjectId(id: String): Boolean = id.isNotEmpty() && id.all(Char::isDigit)
}

data class AnimeSummary(
    val id: String,
    val nameCn: String = "",
    val name: String = "",
    val cover: String = "",
    val summary: String = "",
    val airDate: String = "",
    val weekday: Int? = null,
    val score: String? = null,
    val genres: List<String> = emptyList(),
) {
    val displayTitle: String
        get() = nameCn.trim().ifBlank { name.trim() }

    val showOriginalTitle: Boolean
        get() = name.trim().isNotBlank() && name.trim() != displayTitle
}

data class AnimeCalendarDay(
    val weekday: Int,
    val items: List<AnimeSummary>,
)

/** 分类浏览的一页结果；[total] 为 Bangumi 返回的匹配总数。 */
data class AnimeBrowsePage(
    val items: List<AnimeSummary>,
    val total: Int,
)

data class AnimeDetail(
    val id: String,
    val nameCn: String = "",
    val name: String = "",
    val cover: String = "",
    val summary: String = "",
    val airDate: String = "",
    val weekday: Int? = null,
    val weekdayText: String = "",
    val score: String? = null,
    val rank: Int? = null,
    val episodes: String = "",
    val aliases: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
) {
    val displayTitle: String
        get() = nameCn.trim().ifBlank { name.trim() }

    val showOriginalTitle: Boolean
        get() = name.trim().isNotBlank() && name.trim() != displayTitle
}

/** 一次找片源搜索使用的标题变体；role 为“中文名 / 原名 / 别名”。 */
data class AnimeSearchVariant(
    val role: String,
    val query: String,
)
