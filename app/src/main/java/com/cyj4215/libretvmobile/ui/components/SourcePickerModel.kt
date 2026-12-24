package com.cyj4215.libretvmobile.ui.components

import com.cyj4215.libretvmobile.data.api.SearchItem

/**
 * Display metadata shared by the source picker and its callers.
 * Keeps rows informative without repeating blank separators.
 */
internal fun sourceMetaLine(item: SearchItem): String =
    listOf(item.year, item.remarks)
        .map(String::trim)
        .filter(String::isNotEmpty)
        .distinct()
        .joinToString(" · ")

/**
 * Normalises the alternative list for the picker: the current source is shown in its own
 * block and must not appear again as a switch target; duplicate source/vod pairs collapse.
 */
internal fun pickerAlternatives(
    currentSourceKey: String,
    currentVodId: String,
    alternatives: List<SearchItem>,
): List<SearchItem> = alternatives
    .filterNot { it.sourceKey == currentSourceKey && it.vodId == currentVodId }
    .distinctBy { it.sourceKey to it.vodId }
