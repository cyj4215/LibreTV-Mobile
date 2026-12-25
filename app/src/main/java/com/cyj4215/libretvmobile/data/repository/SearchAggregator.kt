package com.cyj4215.libretvmobile.data.repository

import com.cyj4215.libretvmobile.data.api.SearchFailure
import com.cyj4215.libretvmobile.data.api.SearchItem
import com.cyj4215.libretvmobile.data.api.SearchResult
import com.cyj4215.libretvmobile.data.direct.CmsParser
import java.text.Collator
import java.util.Locale

object SearchAggregator {
    fun merge(
        server: SearchResult,
        direct: SearchResult,
        keyword: String,
        extraServerFailure: SearchFailure? = null,
    ): SearchResult {
        val seen = HashSet<String>()
        val items = (server.items + direct.items).filter { item ->
            seen.add("${item.sourceKey}_${item.vodId}")
        }
        val failures = server.failures + direct.failures + listOfNotNull(extraServerFailure)
        return SearchResult(
            items = sortItems(items, keyword),
            failedSources = failures.size,
            failures = failures,
        )
    }

    fun sortItems(items: List<SearchItem>, keyword: String): List<SearchItem> {
        val exact = CmsParser.normalizeTitle(keyword)
        val collator = Collator.getInstance(Locale.SIMPLIFIED_CHINESE)
        return items.sortedWith(
            Comparator { first, second ->
                val firstExact = if (CmsParser.normalizeTitle(first.name) == exact) 0 else 1
                val secondExact = if (CmsParser.normalizeTitle(second.name) == exact) 0 else 1
                val exactCompare = firstExact.compareTo(secondExact)
                if (exactCompare != 0) return@Comparator exactCompare
                val nameCompare = collator.compare(first.name, second.name)
                if (nameCompare != 0) return@Comparator nameCompare
                collator.compare(first.sourceName, second.sourceName)
            },
        )
    }
}
