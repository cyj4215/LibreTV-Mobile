package com.cyj4215.libretvmobile.data.api

data class DoubanTagGroup(
    val label: String,
    val tags: List<String>,
)

data class DoubanHotList(
    val id: String,
    val label: String,
)

object DiscoverCatalog {
    const val DEFAULT_DOUBAN_TYPE = "movie"
    const val DEFAULT_DOUBAN_TAG = "热门"
    const val DEFAULT_HOT_LIST_ID = "douban_movie_weekly"
    const val DOUBAN_PAGE_SIZE = 50

    val movieTagGroups = listOf(
        DoubanTagGroup(
            label = "主题",
            tags = listOf("热门", "最新", "经典", "豆瓣高分", "冷门佳片"),
        ),
        DoubanTagGroup(
            label = "地区 / 类型",
            tags = listOf("华语", "欧美", "韩国", "日本", "动画"),
        ),
    )

    val tvTagGroups = listOf(
        DoubanTagGroup(
            label = "主题",
            tags = listOf("热门", "最新", "经典", "豆瓣高分"),
        ),
        DoubanTagGroup(
            label = "地区 / 类型",
            tags = listOf("国产剧", "日剧", "韩剧", "美剧", "英剧", "港剧", "日本动画", "综艺", "纪录片"),
        ),
    )

    val hotLists = listOf(
        DoubanHotList("douban_movie_weekly", "电影周榜"),
        DoubanHotList("douban_tv_chinese", "国产剧周榜"),
        DoubanHotList("douban_tv_global", "海外剧周榜"),
        DoubanHotList("douban_show_chinese", "国内综艺"),
        DoubanHotList("douban_show_global", "海外综艺"),
    )

    fun normalizeDoubanType(type: String): String =
        if (type == "tv") "tv" else DEFAULT_DOUBAN_TYPE

    fun tagGroupsFor(type: String): List<DoubanTagGroup> =
        if (normalizeDoubanType(type) == "tv") tvTagGroups else movieTagGroups

    fun tagsFor(type: String): List<String> =
        tagGroupsFor(type).flatMap(DoubanTagGroup::tags)

    fun normalizeDoubanTag(type: String, tag: String): String {
        val aliasedTag = if (tag == "高分") "豆瓣高分" else tag
        return aliasedTag.takeIf { it in tagsFor(type) } ?: DEFAULT_DOUBAN_TAG
    }

    fun normalizeHotListId(id: String): String =
        hotLists.firstOrNull { it.id == id }?.id ?: DEFAULT_HOT_LIST_ID

    fun normalize(preference: RecommendPreference): RecommendPreference {
        val type = normalizeDoubanType(preference.doubanType)
        return preference.copy(
            doubanType = type,
            doubanTag = normalizeDoubanTag(type, preference.doubanTag),
            hotListId = normalizeHotListId(preference.hotListId),
        )
    }
}
