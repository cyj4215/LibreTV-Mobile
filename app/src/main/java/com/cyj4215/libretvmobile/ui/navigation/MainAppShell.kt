package com.cyj4215.libretvmobile.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

enum class AppDestination(val route: String) {
    DISCOVER("discover"),
    SEARCH("search"),
    LIVE("live"),
    PROFILE("settings"),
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

@Composable
fun MainAppShell(
    currentRoute: String?,
    onNavigate: (AppDestination) -> Unit,
    content: @Composable () -> Unit,
) {
    val selected = AppDestination.fromRoute(currentRoute)
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (selected != null) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    AppDestination.entries.forEach { destination ->
                        NavigationBarItem(
                            selected = selected == destination,
                            onClick = { onNavigate(destination) },
                            icon = {
                                Icon(
                                    imageVector = destination.icon(),
                                    contentDescription = null,
                                )
                            },
                            label = { Text(destination.label()) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            content()
        }
    }
}

private fun AppDestination.label(): String = when (this) {
    AppDestination.DISCOVER -> "发现"
    AppDestination.SEARCH -> "搜索"
    AppDestination.LIVE -> "直播"
    AppDestination.PROFILE -> "我的"
}

private fun AppDestination.icon() = when (this) {
    AppDestination.DISCOVER -> Icons.Outlined.Home
    AppDestination.SEARCH -> Icons.Outlined.Search
    AppDestination.LIVE -> Icons.Outlined.LiveTv
    AppDestination.PROFILE -> Icons.Outlined.Person
}
