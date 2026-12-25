package com.cyj4215.libretvmobile.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

enum class AppDestination(val route: String) {
    DISCOVER("discover"),
    ANIME("anime"),
    SEARCH("search"),
    LIVE("live"),
    PROFILE("profile"),
    ;

    companion object {
        fun fromRoute(route: String?): AppDestination? {
            val path = route?.substringBefore('?') ?: return null
            return entries.firstOrNull { it.route == path }
        }
    }
}

fun AppDestination.isTopLevelRoute(route: String?): Boolean =
    AppDestination.fromRoute(route) == this

private val ExpandedMinWidth = 600.dp
private val ExpandedContentMaxWidth = 840.dp

/**
 * @param showLiveTab 是否把“直播”作为底边栏一级入口；默认关闭，由“设置”页开关控制。
 */
@Composable
fun MainAppShell(
    currentRoute: String?,
    onNavigate: (AppDestination) -> Unit,
    showLiveTab: Boolean = false,
    content: @Composable () -> Unit,
) {
    val visibleDestinations = AppDestination.entries.filter { destination ->
        destination != AppDestination.LIVE || showLiveTab
    }
    val selected = AppDestination.fromRoute(currentRoute)
        ?.takeIf { destination -> destination in visibleDestinations }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val expanded = maxWidth >= ExpandedMinWidth
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (!expanded && selected != null) {
                    Column(modifier = Modifier.testTag("shell-bottom-bar")) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            tonalElevation = 0.dp,
                            // Keep the primary destinations reachable while the search IME is open.
                            windowInsets = WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                            ),
                        ) {
                            visibleDestinations.forEach { destination ->
                                val isSelected = selected == destination
                                NavigationBarItem(
                                    selected = isSelected,
                                    onClick = { onNavigate(destination) },
                                    icon = {
                                        Icon(
                                            imageVector = destination.icon(isSelected),
                                            contentDescription = null,
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = destination.label(),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                        indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                )
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            if (expanded && selected != null) {
                Row(modifier = Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.testTag("shell-rail")) {
                        NavigationRail(
                            modifier = Modifier.fillMaxHeight(),
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            windowInsets = WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Vertical + WindowInsetsSides.Start,
                            ),
                        ) {
                            visibleDestinations.forEach { destination ->
                                val isSelected = selected == destination
                                NavigationRailItem(
                                    selected = isSelected,
                                    onClick = { onNavigate(destination) },
                                    icon = {
                                        Icon(
                                            imageVector = destination.icon(isSelected),
                                            contentDescription = null,
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = destination.label(),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        )
                                    },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                        indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                )
                            }
                        }
                        VerticalDivider(color = MaterialTheme.colorScheme.outline)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(innerPadding)
                            .consumeWindowInsets(innerPadding),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Box(
                            modifier = Modifier
                                .widthIn(max = ExpandedContentMaxWidth)
                                .fillMaxHeight(),
                        ) {
                            content()
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding),
                ) {
                    content()
                }
            }
        }
    }
}

private fun AppDestination.label(): String = when (this) {
    AppDestination.DISCOVER -> "影视"
    AppDestination.ANIME -> "番剧"
    AppDestination.SEARCH -> "搜索"
    AppDestination.LIVE -> "直播"
    AppDestination.PROFILE -> "我的"
}

private fun AppDestination.icon(selected: Boolean) = when (this) {
    AppDestination.DISCOVER -> if (selected) Icons.Filled.Home else Icons.Outlined.Home
    AppDestination.ANIME -> if (selected) Icons.Filled.Tv else Icons.Outlined.Tv
    AppDestination.SEARCH -> if (selected) Icons.Filled.Search else Icons.Outlined.Search
    AppDestination.LIVE -> if (selected) Icons.Filled.LiveTv else Icons.Outlined.LiveTv
    AppDestination.PROFILE -> if (selected) Icons.Filled.Person else Icons.Outlined.Person
}
