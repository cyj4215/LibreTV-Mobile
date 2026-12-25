package com.cyj4215.libretvmobile.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cyj4215.libretvmobile.data.api.RecommendItem
import com.cyj4215.libretvmobile.ui.CinemaPalette
import kotlinx.coroutines.delay

private val BannerMaxHeight = 260.dp

@Composable
fun DiscoverBanner(
    items: List<RecommendItem>,
    imageCandidates: (RecommendItem) -> List<String>,
    onSearch: (String) -> Unit,
    modifier: Modifier = Modifier,
    autoAdvanceMillis: Long = 5_000L,
) {
    if (items.isEmpty()) return
    val pagerState = rememberPagerState(pageCount = { items.size })
    LaunchedEffect(items.size) {
        if (pagerState.currentPage > items.lastIndex) {
            pagerState.scrollToPage(items.lastIndex)
        }
    }
    LaunchedEffect(pagerState, items.size, autoAdvanceMillis) {
        if (items.size < 2 || autoAdvanceMillis <= 0L) return@LaunchedEffect
        while (true) {
            delay(autoAdvanceMillis)
            if (!pagerState.isScrollInProgress) {
                pagerState.animateScrollToPage((pagerState.currentPage + 1) % items.size)
            }
        }
    }
    val windowInfo = LocalWindowInfo.current
    val density = LocalDensity.current
    val containerHeightDp = with(density) { windowInfo.containerSize.height.toDp() }
    val bannerMaxHeight = minOf(
        BannerMaxHeight,
        if (containerHeightDp > 0.dp) containerHeightDp * 0.42f else BannerMaxHeight,
    )
    Column(modifier = modifier.fillMaxWidth()) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val bannerHeight = minOf(maxWidth * 9f / 16f, bannerMaxHeight)
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(bannerHeight)
                    .clip(RoundedCornerShape(12.dp)),
            ) { page ->
                val item = items[page]
                BannerPage(
                    item = item,
                    imageCandidates = imageCandidates(item),
                    onSearch = onSearch,
                )
            }
        }
        if (items.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items.indices.forEach { index ->
                    val active = index == pagerState.currentPage
                    Box(
                        modifier = Modifier
                            .width(if (active) 16.dp else 6.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(
                                if (active) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
                                },
                            ),
                    )
                }
            }
        }
    }
}

@Composable
private fun BannerPage(
    item: RecommendItem,
    imageCandidates: List<String>,
    onSearch: (String) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                onClickLabel = "搜索片源",
                role = Role.Button,
                onClick = { onSearch(item.title) },
            )
            .semantics(mergeDescendants = true) {},
    ) {
        FallbackAsyncImage(
            candidates = imageCandidates,
            contentDescription = "",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        // Bottom-weighted scrim keeps the artwork readable while carrying the title and CTA.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to CinemaPalette.BannerScrimTop,
                        0.42f to CinemaPalette.BannerScrimMid,
                        0.72f to CinemaPalette.BannerScrimLow,
                        1.0f to CinemaPalette.ScrimBottom,
                    ),
                ),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = bannerMeta(item),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = CinemaPalette.OnScrimMuted,
                style = MaterialTheme.typography.labelMedium,
            )
            Text(
                text = item.title,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = CinemaPalette.OnScrim,
                style = MaterialTheme.typography.titleLarge,
            )
            Box(
                modifier = Modifier
                    .padding(top = 6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(CinemaPalette.CtaSurface)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text(
                    text = "搜索片源 ›",
                    color = CinemaPalette.CtaContent,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

private fun bannerMeta(item: RecommendItem): String = buildString {
    append(if (item.isTv) "剧集" else "电影")
    item.rating?.let { append(" · 豆瓣 ").append(it) }
}
