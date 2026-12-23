package com.cyj4215.libretvmobile.ui.screens.search

import com.cyj4215.libretvmobile.data.api.SearchItem
import java.text.Normalizer
import java.util.Locale

data class SearchGroup(
    val title: String,
    val preferredItem: SearchItem,
    val sources: List<SearchItem>,
)

object SearchGrouping {
    fun group(items: List<SearchItem>): List<SearchGroup> {
        val groupsByTitle = LinkedHashMap<String, MutableList<TitleGroup>>()
        items.forEach { item ->
            val titleKey = normalizeTitle(item.name)
            val year = item.year.trim()
            val titleGroups = groupsByTitle.getOrPut(titleKey) { mutableListOf() }
            val target = findGroup(titleGroups, year) ?: TitleGroup(year).also { titleGroups += it }
            if (target.year.isEmpty() && year.isNotEmpty()) {
                target.year = year
            }
            target.add(item)
        }
        return groupsByTitle.values.flatten().map { group ->
            val preferred = group.items.first()
            SearchGroup(
                title = preferred.name.trim().ifEmpty { "未命名影片" },
                preferredItem = preferred,
                sources = group.items,
            )
        }
    }

    private fun findGroup(groups: List<TitleGroup>, year: String): TitleGroup? {
        if (groups.isEmpty()) return null
        if (year.isEmpty()) return groups.first()
        return groups.firstOrNull { it.year == year }
            ?: groups.firstOrNull { it.year.isEmpty() }
    }

    private class TitleGroup(var year: String) {
        val items = mutableListOf<SearchItem>()

        fun add(item: SearchItem) {
            val sourceKey = "${item.sourceKey.ifBlank { item.sourceName }}|${item.vodId}"
            if (items.none { "${it.sourceKey.ifBlank { it.sourceName }}|${it.vodId}" == sourceKey }) {
                items += item
            }
        }
    }

    private fun normalizeTitle(value: String): String {
        val normalized = Normalizer.normalize(value, Normalizer.Form.NFKC)
            .lowercase(Locale.ROOT)
        return normalized.filter { Character.isLetterOrDigit(it) }
    }
}
