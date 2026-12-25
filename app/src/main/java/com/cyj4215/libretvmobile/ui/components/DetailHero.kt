package com.cyj4215.libretvmobile.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Image-led detail header: a faint cover wash behind the poster, title and metadata so detail
 * pages open like a film programme page while staying on the paper surface.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailHero(
    title: String,
    posterUrl: String,
    posterFallbackText: String,
    modifier: Modifier = Modifier,
    originalTitle: String? = null,
    metaLine: String? = null,
    badges: List<String> = emptyList(),
) {
    val background = MaterialTheme.colorScheme.background
    val posterShape = RoundedCornerShape(10.dp)
    Box(modifier = modifier.fillMaxWidth()) {
        CoverImage(
            rawUrl = posterUrl,
            contentDescription = "",
            modifier = Modifier
                .matchParentSize()
                .alpha(0.28f)
                .blur(22.dp),
            contentScale = ContentScale.Crop,
            fallbackText = "",
            // The wash is blurred and 28% opaque, so a small bitmap keeps decode and blur cheap.
            requestSizePx = 256,
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to background.copy(alpha = 0.5f),
                        0.55f to background.copy(alpha = 0.78f),
                        1.0f to background,
                    ),
                ),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(width = 112.dp, height = 168.dp)
                    .clip(posterShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, posterShape),
            ) {
                CoverImage(
                    rawUrl = posterUrl,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    fallbackText = posterFallbackText,
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .align(Alignment.CenterVertically),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = title,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                if (!originalTitle.isNullOrBlank()) {
                    Text(
                        text = originalTitle,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!metaLine.isNullOrBlank()) {
                    Text(
                        text = metaLine,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (badges.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        badges.forEach { badge ->
                            PaperBadge(text = badge)
                        }
                    }
                }
            }
        }
    }
}
