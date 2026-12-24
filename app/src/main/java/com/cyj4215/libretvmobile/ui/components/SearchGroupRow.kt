package com.cyj4215.libretvmobile.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cyj4215.libretvmobile.data.api.SearchFailure
import com.cyj4215.libretvmobile.ui.screens.search.SearchGroup

/** 搜索结果分组行：搜索页与番剧找片源页共用。 */
@Composable
fun SearchGroupRow(
    group: SearchGroup,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    matchLabel: String? = null,
) {
    PaperCard(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) {},
        contentPadding = PaddingValues(12.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val posterModifier = Modifier
                .size(width = 76.dp, height = 108.dp)
                .clip(RoundedCornerShape(8.dp))
            CoverImage(
                rawUrl = group.preferredItem.pic,
                contentDescription = group.title,
                modifier = posterModifier,
                contentScale = ContentScale.Crop,
                fallbackText = group.title.take(1),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = group.title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium,
                )
                val meta = listOf(group.preferredItem.year, group.preferredItem.typeName)
                    .filter(String::isNotBlank)
                    .joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val sourceLine = buildString {
                    append("${group.sources.size} 个来源")
                    if (!matchLabel.isNullOrBlank()) append(" · 命中：$matchLabel")
                }
                Text(
                    text = sourceLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (group.preferredItem.remarks.isNotBlank()) {
                    Text(
                        text = group.preferredItem.remarks,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** 源级失败明细行：搜索页与番剧找片源页共用。 */
@Composable
fun FailureRow(failure: SearchFailure) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = failure.sourceName,
            style = MaterialTheme.typography.bodyMedium,
        )
        if (failure.message.isNotBlank()) {
            Text(
                text = failure.message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
