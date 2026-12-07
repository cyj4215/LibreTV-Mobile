package com.cyj4215.libretvmobile.data.api

enum class RecommendSource {
    DOUBAN,
    BANGUMI,
    HOT_LIST,
}

enum class ImageMode {
    DIRECT,
    PROXY,
}

data class RecommendItem(
    val id: String,
    val title: String,
    val cover: String = "",
    val rating: String? = null,
    val isTv: Boolean = false,
)

data class RecommendPreference(
    val source: RecommendSource,
    val doubanType: String = "movie",
    val doubanTag: String = "热门",
    val bangumiWeekday: Int? = null,
    val hotListId: String = "douban_movie_weekly",
)

data class BangumiCalendarDay(
    val weekday: Int,
    val items: List<RecommendItem>,
)
