package com.cyj4215.libretvmobile.data.api

import java.util.Locale

/**
 * 把番剧标题变成有限个用于搜片源的查询词：主标题（中文名，缺则原名）→ 原名 → 一个别名。
 *
 * 别名优先选含中文字符的（中文片源更可能命中），最多 3 个词，避免把服务端与片源打爆。
 */
object AnimeSearchVariants {
    const val MAX_VARIANTS = 3
    const val ROLE_CHINESE = "中文名"
    const val ROLE_ORIGINAL = "原名"
    const val ROLE_ALIAS = "别名"

    fun fromSummary(summary: AnimeSummary): List<AnimeSearchVariant> =
        build(summary.nameCn, summary.name, emptyList())

    fun fromDetail(detail: AnimeDetail): List<AnimeSearchVariant> =
        build(detail.nameCn, detail.name, detail.aliases)

    internal fun build(
        nameCn: String,
        name: String,
        aliases: List<String>,
    ): List<AnimeSearchVariant> {
        val chinese = nameCn.trim()
        val original = name.trim()
        val primary = chinese.ifBlank { original }
        if (primary.isBlank()) return emptyList()

        val variants = mutableListOf<AnimeSearchVariant>()
        val seen = mutableSetOf<String>()
        fun add(role: String, raw: String) {
            val query = raw.trim()
            if (query.isEmpty() || variants.size >= MAX_VARIANTS) return
            if (!query.any { it.isLetterOrDigit() }) return
            if (!seen.add(query.lowercase(Locale.ROOT))) return
            variants += AnimeSearchVariant(role = role, query = query)
        }

        add(if (chinese.isNotBlank()) ROLE_CHINESE else ROLE_ORIGINAL, primary)
        if (original.isNotBlank()) add(ROLE_ORIGINAL, original)

        val cleanedAliases = aliases
            .map { it.trim() }
            .filter {
                it.isNotEmpty() &&
                    it.length <= MAX_ALIAS_LENGTH &&
                    !it.startsWith("http://", ignoreCase = true) &&
                    !it.startsWith("https://", ignoreCase = true)
            }
        val chineseAliases = cleanedAliases.filter(::containsCjk)
        val otherAliases = cleanedAliases.filterNot(::containsCjk)
        (chineseAliases + otherAliases).forEach { add(ROLE_ALIAS, it) }
        return variants
    }

    private fun containsCjk(value: String): Boolean =
        value.any { char ->
            char in '\u3400'..'\u4DBF' || char in '\u4E00'..'\u9FFF' || char in '\uF900'..'\uFAFF'
        }

    private const val MAX_ALIAS_LENGTH = 40
}
