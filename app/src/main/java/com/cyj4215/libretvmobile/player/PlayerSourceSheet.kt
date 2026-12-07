package com.cyj4215.libretvmobile.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.cyj4215.libretvmobile.data.api.SearchItem

@Composable
fun PlayerSourceSheet(
    alternatives: List<SearchItem>,
    currentSourceName: String,
    currentSourceKey: String,
    currentVodId: String,
    onSelect: (SearchItem) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Card {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(text = "选择片源", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "当前来源：$currentSourceName",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (alternatives.isEmpty()) {
                    Text(text = "暂无其他来源")
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(alternatives, key = { "${it.sourceKey}|${it.vodId}" }) { item ->
                            val isCurrent = item.sourceKey == currentSourceKey && item.vodId == currentVodId
                            val description = if (isCurrent) {
                                "来源 ${item.sourceName}，当前来源"
                            } else {
                                "来源 ${item.sourceName}"
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelect(item) }
                                    .semantics { contentDescription = description }
                                    .padding(horizontal = 8.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = item.sourceName,
                                        style = MaterialTheme.typography.bodyLarge,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (item.year.isNotBlank()) {
                                            Text(
                                                text = item.year,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        if (item.remarks.isNotBlank()) {
                                            Text(
                                                text = item.remarks,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                                if (isCurrent) {
                                    Text(
                                        text = "当前来源",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }
                TextButton(onClick = onDismiss) { Text("关闭") }
            }
        }
    }
}

internal fun sourceAlternativesAfterSwitch(
    currentRequest: PlaybackRequest.Vod,
    selected: SearchItem,
): List<SearchItem> {
    val previousItem = currentRequest.currentItem
    val previousSource = SearchItem(
        sourceKey = currentRequest.source.key.ifBlank { currentRequest.source.id },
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
