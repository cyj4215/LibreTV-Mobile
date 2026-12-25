package com.cyj4215.libretvmobile.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest

@Composable
fun FallbackAsyncImage(
    candidates: List<String>,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    fallbackText: String = contentDescription?.take(1).orEmpty(),
    requestSizePx: Int? = null,
) {
    var index by remember(candidates) { mutableIntStateOf(0) }
    var exhausted by remember(candidates) { mutableStateOf(false) }
    val model = if (exhausted) null else candidates.getOrNull(index)
    if (model == null) {
        Box(
            modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = fallbackText,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.titleLarge,
            )
        }
        return
    }
    val platformContext = LocalPlatformContext.current
    val request = remember(model, platformContext, requestSizePx) {
        ImageRequest.Builder(platformContext)
            .data(model)
            .apply { requestSizePx?.let { size(it) } }
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = contentScale,
        onError = {
            if (hasMoreFallbackCandidates(index, candidates.size)) {
                index = nextFallbackIndex(index, candidates.size)
            } else {
                exhausted = true
            }
        },
    )
}

fun nextFallbackIndex(current: Int, size: Int): Int =
    if (hasMoreFallbackCandidates(current, size)) current + 1 else current

fun hasMoreFallbackCandidates(current: Int, size: Int): Boolean =
    current >= 0 && current < size - 1
