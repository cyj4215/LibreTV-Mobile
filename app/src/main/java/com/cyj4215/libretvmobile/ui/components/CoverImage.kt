package com.cyj4215.libretvmobile.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import com.cyj4215.libretvmobile.data.api.ImageMode
import com.cyj4215.libretvmobile.data.api.ImageUrlBuilder

/** Image candidates for covers across the app, provided once at the navigation root. */
data class CoverImageConfig(
    val baseUrl: String = "",
    val imageMode: ImageMode = ImageMode.DIRECT,
)

val LocalCoverImageConfig = compositionLocalOf { CoverImageConfig() }

/**
 * Unified cover image: direct/proxy candidates from [ImageUrlBuilder], trying the fallback
 * candidate when loading fails, and finally showing the title initial instead of a blank box.
 */
@Composable
fun CoverImage(
    rawUrl: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    fallbackText: String = contentDescription?.trim()?.take(1).orEmpty(),
    requestSizePx: Int? = null,
) {
    val config = LocalCoverImageConfig.current
    val candidates = remember(config, rawUrl) {
        ImageUrlBuilder.candidates(
            baseUrl = config.baseUrl,
            rawUrl = rawUrl,
            mode = config.imageMode,
        )
    }
    FallbackAsyncImage(
        candidates = candidates,
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = contentScale,
        fallbackText = fallbackText,
        requestSizePx = requestSizePx,
    )
}
