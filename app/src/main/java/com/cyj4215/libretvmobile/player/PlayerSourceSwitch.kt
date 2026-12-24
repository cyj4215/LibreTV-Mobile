package com.cyj4215.libretvmobile.player

import com.cyj4215.libretvmobile.data.api.SearchItem
import java.text.Normalizer
import java.util.Locale

/**
 * Finds the other sources for the same title when the player has no pre-loaded alternatives
 * (for example after resuming from history, or when detail was opened while its lookup was
 * still running). Matching mirrors the detail/search grouping: normalised title first, then
 * the known year when available.
 */
internal fun findSourceAlternatives(
    request: PlaybackRequest.Vod,
    items: List<SearchItem>,
): List<SearchItem> {
    val title = request.title.ifBlank { request.currentItem?.name.orEmpty() }
    val titleKey = normalizeSourceTitle(title)
    if (titleKey.isEmpty()) return emptyList()
    val current = request.currentItem
    val currentKey = current?.sourceKey?.takeIf { it.isNotBlank() }
        ?: request.source.key.ifBlank { request.source.id }
    val currentName = request.source.name.takeIf { it.isNotBlank() }
        ?: current?.sourceName.orEmpty()
    val year = current?.year?.trim().orEmpty()
    val sameTitle = items.filter { normalizeSourceTitle(it.name) == titleKey }
    val sameYear = if (year.isBlank()) {
        sameTitle
    } else {
        sameTitle.filter { it.year.isBlank() || it.year.trim() == year }.ifEmpty { sameTitle }
    }
    return sameYear
        .filterNot { item ->
            (item.sourceKey == currentKey && item.vodId == request.vodId) ||
                (current != null && item.sourceKey == current.sourceKey && item.vodId == current.vodId) ||
                (currentName.isNotBlank() && item.sourceName == currentName && item.vodId == request.vodId)
        }
        .distinctBy { it.sourceKey to it.vodId }
}

private fun normalizeSourceTitle(value: String): String =
    Normalizer.normalize(value.trim(), Normalizer.Form.NFKC)
        .lowercase(Locale.ROOT)
        .filter { Character.isLetterOrDigit(it) }

internal fun sourceAlternativesAfterSwitch(
    currentRequest: PlaybackRequest.Vod,
    selected: SearchItem,
): List<SearchItem> {
    val previousItem = currentRequest.currentItem
    val previousSource = SearchItem(
        sourceKey = currentRequest.currentItem?.sourceKey?.takeIf { it.isNotBlank() }
            ?: currentRequest.source.key.ifBlank { currentRequest.source.id },
        sourceName = currentRequest.source.name.ifBlank { previousItem?.sourceName.orEmpty() },
        sourceUrl = currentRequest.source.url,
        vodId = currentRequest.vodId,
        name = currentRequest.title.ifBlank { previousItem?.name.orEmpty() },
        pic = currentRequest.cover.ifBlank { previousItem?.pic.orEmpty() },
        typeName = previousItem?.typeName.orEmpty(),
        year = previousItem?.year.orEmpty(),
        area = previousItem?.area.orEmpty(),
        remarks = previousItem?.remarks.orEmpty(),
    )
    return (listOf(previousSource) + currentRequest.alternatives)
        .filterNot { it.sourceKey == selected.sourceKey && it.vodId == selected.vodId }
        .distinctBy { it.sourceKey to it.vodId }
}

internal fun sourceSwitchEpisodeIndex(currentIndex: Int, episodeCount: Int): Int =
    if (currentIndex in 0 until episodeCount) currentIndex else 0
