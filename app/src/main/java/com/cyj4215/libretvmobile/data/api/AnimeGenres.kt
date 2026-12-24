package com.cyj4215.libretvmobile.data.api

/**
 * 番剧类型（Bangumi 标签）词表。
 *
 * 筛选标签必须是 Bangumi 实际存在的标签（服务端按标签 AND 过滤）；展示用词表更宽，
 * 仅用于卡片/详情上展示已知的题材标签，过滤掉制作人员、年份等噪声。
 */
object AnimeGenres {
    const val ALL = "全部"

    /** 分类浏览的筛选项；第一个为“全部”。顺序按中文用户常见题材排列。 */
    val filters: List<String> = listOf(
        ALL,
        "热血",
        "奇幻",
        "恋爱",
        "科幻",
        "治愈",
        "日常",
        "搞笑",
        "校园",
        "悬疑",
        "机战",
        "运动",
        "音乐",
        "历史",
        "冒险",
        "异世界",
        "推理",
        "百合",
        "催泪",
        "后宫",
        "偶像",
        "竞技",
        "穿越",
        "战斗",
    )

    private val displayVocabulary: Set<String> = (filters - ALL + listOf(
        "喜剧",
        "爱情",
        "美食",
        "青春",
        "惊悚",
        "机甲",
        "魔法",
        "致郁",
        "群像",
        "武侠",
        "仙侠",
        "温馨",
        "萌",
        "恋爱喜剧",
        "校园恋爱",
    )).toSet()

    val knownDisplayGenres: List<String> = displayVocabulary.toList()

    fun normalizeFilter(genre: String?): String {
        val trimmed = genre?.trim().orEmpty()
        return trimmed.takeIf { it in filters } ?: ALL
    }

    /** 传给 Bangumi 的标签；“全部”返回 null。 */
    fun tagFor(genre: String?): String? = normalizeFilter(genre).takeIf { it != ALL }

    /** 从开放标签中筛出已知题材标签并去重，最多保留 [limit] 个。 */
    fun displayGenres(tags: List<String>, limit: Int = 3): List<String> {
        if (limit <= 0) return emptyList()
        return tags.asSequence()
            .map { it.trim() }
            .filter { it in displayVocabulary }
            .distinct()
            .take(limit)
            .toList()
    }
}
