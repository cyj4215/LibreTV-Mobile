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
        val groups = LinkedHashMap<String, MutableList<SearchItem>>()
        items.forEach { item ->
            val key = "${normalizeTitle(item.name)}|${item.year.trim()}"
            val group = groups.getOrPut(key) { mutableListOf() }
            val sourceKey = "${item.sourceKey.ifBlank { item.sourceName }}|${item.vodId}"
            if (group.none { "${it.sourceKey.ifBlank { it.sourceName }}|${it.vodId}" == sourceKey }) {
                group += item
            }
        }
        return groups.values.map { group ->
            val preferred = group.first()
            SearchGroup(
                title = preferred.name.trim().ifEmpty { "未命名影片" },
                preferredItem = preferred,
                sources = group,
            )
        }
    }

    private fun normalizeTitle(value: String): String {
        val normalized = Normalizer.normalize(value, Normalizer.Form.NFKC)
            .lowercase(Locale.ROOT)
        return normalized.filter { Character.isLetterOrDigit(it) }
    }
}
