package com.cyj4215.libretvmobile.ui.navigation

import android.app.Activity
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.compose.currentBackStackEntryAsState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.collectLatest
import androidx.navigation.navArgument
import com.cyj4215.libretvmobile.data.api.SearchItem
import com.cyj4215.libretvmobile.data.api.ImageMode
import com.cyj4215.libretvmobile.data.api.AnimeSummary
import com.cyj4215.libretvmobile.data.repository.ConnectionRepository
import com.cyj4215.libretvmobile.di.AppContainer
import com.cyj4215.libretvmobile.player.PlaybackContract
import com.cyj4215.libretvmobile.player.PlaybackRequest
import com.cyj4215.libretvmobile.ui.components.CoverImageConfig
import com.cyj4215.libretvmobile.ui.components.LocalCoverImageConfig
import com.cyj4215.libretvmobile.ui.components.StartupScreen
import com.cyj4215.libretvmobile.ui.screens.detail.DetailRoute
import com.cyj4215.libretvmobile.ui.screens.anime.AnimeDetailRoute
import com.cyj4215.libretvmobile.ui.screens.anime.AnimeFindRoute
import com.cyj4215.libretvmobile.ui.screens.anime.AnimeZoneRoute
import com.cyj4215.libretvmobile.ui.screens.settings.SettingsRoute
import com.cyj4215.libretvmobile.ui.screens.sources.SourcesRoute
import com.cyj4215.libretvmobile.ui.screens.home.HomeRoute
import com.cyj4215.libretvmobile.ui.screens.live.LiveRoute
import com.cyj4215.libretvmobile.ui.screens.live.LiveSourcesRoute
import com.cyj4215.libretvmobile.ui.screens.profile.ProfileRoute
import com.cyj4215.libretvmobile.ui.screens.search.SearchRoute
import com.cyj4215.libretvmobile.ui.screens.setup.SetupRoute

private object Routes {
    const val SETUP = "setup"
    const val DISCOVER = "discover"
    const val ANIME = "anime"
    const val ANIME_DETAIL = "anime_detail/{anime}"
    const val ANIME_FIND = "anime_find/{anime}"
    const val SEARCH = "search?query={query}"
    const val LIVE = "live"
    const val PROFILE = "profile"
    const val DETAIL = "detail/{item}"
    const val SOURCES = "sources"
    const val LIVE_SOURCES = "live_sources"
    const val SETTINGS = "settings"

    fun search(query: String): String = "search?query=${Uri.encode(query)}"
    fun detail(item: SearchItem): String = "detail/${SearchItemRouteCodec.encode(item)}"
    fun animeDetail(summary: AnimeSummary): String =
        "anime_detail/${AnimeSummaryRouteCodec.encode(summary)}"
    fun animeFind(summary: AnimeSummary): String =
        "anime_find/${AnimeSummaryRouteCodec.encode(summary)}"
}

@Composable
fun AppNavHost(container: AppContainer) {
    val context = LocalContext.current
    AppNavHost(
        container = container,
        setupRepository = container.repository,
        launchPlayback = { request ->
            context.startActivity(PlaybackContract.toIntent(context, request))
        },
    )
}

@Composable
internal fun AppNavHost(
    container: AppContainer,
    setupRepository: ConnectionRepository,
    launchPlayback: (PlaybackRequest) -> Unit,
    discoverContent: (@Composable () -> Unit)? = null,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val showLiveTab by container.preferences.showLiveTab.collectAsStateWithLifecycle(
        initialValue = false,
    )
    var sessionExpiredNotice by rememberSaveable { mutableStateOf(false) }
    var startupResolved by rememberSaveable { mutableStateOf(false) }
    var startupStartsMain by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(container, setupRepository, startupResolved) {
        if (startupResolved) return@LaunchedEffect
        val serverUrl = container.preferences.serverUrl.first()
        val hasSession = if (serverUrl.isBlank()) {
            false
        } else {
            runCatching { container.sessionStore.readCookie() }.getOrNull()?.isNotBlank() == true
        }
        val resolution = try {
            resolveStartup(
                serverUrl = serverUrl,
                hasSession = hasSession,
                probe = { setupRepository.loadSavedSession() },
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (serverUrl.isNotBlank() && hasSession) {
                StartupResolution.Main
            } else {
                StartupResolution.Setup()
            }
        }
        if (resolution is StartupResolution.Setup) {
            sessionExpiredNotice = resolution.sessionExpired
        }
        if (resolution is StartupResolution.Main) {
            container.playbackRecoveryStore.consume()?.let(launchPlayback)
        }
        startupStartsMain = resolution is StartupResolution.Main
        startupResolved = true
    }
    if (!startupResolved) {
        StartupScreen()
        return
    }
    val startDestination = if (startupStartsMain) Routes.DISCOVER else Routes.SETUP
    val currentTopLevel = AppDestination.fromRoute(backStackEntry?.destination?.route)
    BackHandler(enabled = currentTopLevel != null && currentTopLevel != AppDestination.DISCOVER) {
        navController.navigate(Routes.DISCOVER) {
            popUpTo(Routes.DISCOVER)
            launchSingleTop = true
        }
    }
    LaunchedEffect(container) {
        container.sessionExpired.collectLatest {
            sessionExpiredNotice = true
            navController.navigate(Routes.SETUP) {
                popUpTo(navController.graph.id) { inclusive = true }
                launchSingleTop = true
            }
        }
    }
    val coverBaseUrl by container.preferences.serverUrl.collectAsStateWithLifecycle(initialValue = "")
    val coverDefaults by container.preferences.serverDiscoveryDefaults.collectAsStateWithLifecycle(
        initialValue = null,
    )
    val coverConfig = CoverImageConfig(
        baseUrl = coverBaseUrl,
        imageMode = coverDefaults?.imageMode ?: ImageMode.DIRECT,
    )
    CompositionLocalProvider(LocalCoverImageConfig provides coverConfig) {
    MainAppShell(
        currentRoute = backStackEntry?.destination?.route,
        showLiveTab = showLiveTab,
        onNavigate = { destination ->
            val route = when (destination) {
                AppDestination.SEARCH -> Routes.search("")
                else -> destination.route
            }
            navController.navigate(route) {
                popUpTo(Routes.DISCOVER) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        },
    ) {
        NavHost(
            navController = navController,
            startDestination = startDestination,
            enterTransition = { fadeIn(animationSpec = tween(220)) },
            exitTransition = { fadeOut(animationSpec = tween(160)) },
            popEnterTransition = { fadeIn(animationSpec = tween(220)) },
            popExitTransition = { fadeOut(animationSpec = tween(160)) },
        ) {
        composable(Routes.SETUP) {
            val context = LocalContext.current
            val activity = context as? Activity
            BackHandler {
                container.playbackRecoveryStore.clear()
                activity?.finish()
            }
            SetupRoute(
                repository = setupRepository,
                sessionExpired = sessionExpiredNotice,
                onConnected = {
                    sessionExpiredNotice = false
                    container.playbackRecoveryStore.consume()?.let(launchPlayback)
                    navController.navigate(Routes.DISCOVER) {
                        popUpTo(Routes.SETUP) { inclusive = true }
                    }
                },
            )
        }

        composable(Routes.DISCOVER) {
            if (discoverContent != null) {
                discoverContent()
            } else {
                HomeRoute(
                    discoverRepository = container.discoverRepository,
                    preferences = container.preferences,
                    onSearch = { query -> navController.navigate(Routes.search(query)) },
                    dataChanged = container.dataChanged,
                )
            }
        }

        composable(Routes.ANIME) {
            AnimeZoneRoute(
                animeRepository = container.animeRepository,
                onOpenAnime = { summary ->
                    navController.navigate(Routes.animeDetail(summary))
                },
            )
        }

        composable(
            route = Routes.ANIME_DETAIL,
            arguments = listOf(navArgument("anime") { type = NavType.StringType }),
        ) { entry ->
            val encoded = entry.arguments?.getString("anime").orEmpty()
            val summary = AnimeSummaryRouteCodec.decode(encoded)
            if (summary == null) {
                PlaceholderPage(
                    title = "番剧详情",
                    message = "无法读取番剧信息，请返回重新选择",
                    onBack = { navController.popBackStack() },
                )
            } else {
                AnimeDetailRoute(
                    initial = summary,
                    animeRepository = container.animeRepository,
                    onBack = { navController.popBackStack() },
                    onFindSources = { target ->
                        navController.navigate(Routes.animeFind(target))
                    },
                    onOpenSearch = { query -> navController.navigate(Routes.search(query)) },
                )
            }
        }

        composable(
            route = Routes.ANIME_FIND,
            arguments = listOf(navArgument("anime") { type = NavType.StringType }),
        ) { entry ->
            val encoded = entry.arguments?.getString("anime").orEmpty()
            val summary = AnimeSummaryRouteCodec.decode(encoded)
            if (summary == null) {
                PlaceholderPage(
                    title = "找片源",
                    message = "无法读取番剧信息，请返回重新选择",
                    onBack = { navController.popBackStack() },
                )
            } else {
                AnimeFindRoute(
                    initial = summary,
                    animeRepository = container.animeRepository,
                    searchRepository = container.repository,
                    onBack = { navController.popBackStack() },
                    onOpenItem = { item -> navController.navigate(Routes.detail(item)) },
                    onOpenSearch = { query -> navController.navigate(Routes.search(query)) },
                    onConfigureSources = { navController.navigate(Routes.SOURCES) },
                )
            }
        }

        composable(
            route = Routes.SEARCH,
            arguments = listOf(navArgument("query") { type = NavType.StringType; defaultValue = "" }),
        ) { entry ->
            val query = entry.arguments?.getString("query").orEmpty()
            SearchRoute(
                repository = container.repository,
                recentSearchStore = container.recentSearchStore,
                initialQuery = query,
                onOpenItem = { item -> navController.navigate(Routes.detail(item)) },
                onConfigureSources = { navController.navigate(Routes.SOURCES) },
            )
        }

        composable(
            route = Routes.DETAIL,
            arguments = listOf(navArgument("item") { type = NavType.StringType }),
        ) { entry ->
            val encoded = entry.arguments?.getString("item").orEmpty()
            val item = SearchItemRouteCodec.decode(encoded)
            if (item == null) {
                PlaceholderPage(
                    title = "资源详情",
                    message = "无法读取影片信息，请返回重新搜索",
                    onBack = { navController.popBackStack() },
                )
            } else {
                val context = LocalContext.current
                DetailRoute(
                    initialItem = item,
                    repository = container.repository,
                    watchlistStore = container.watchlistStore,
                    onBack = { navController.popBackStack() },
                    onPlay = { request ->
                        context.startActivity(PlaybackContract.toIntent(context, request))
                    },
                )
            }
        }

        composable(Routes.SOURCES) {
            SourcesRoute(
                repository = container.repository,
                liveRepository = container.liveRepository,
                onBack = { navController.popBackStack() },
            )
        }

        composable(Routes.LIVE) {
            val context = LocalContext.current
            LiveRoute(
                repository = container.liveRepository,
                onOpenChannel = { request ->
                    context.startActivity(PlaybackContract.toIntent(context, request))
                },
                dataChanged = container.dataChanged,
            )
        }

        composable(Routes.PROFILE) {
            val context = LocalContext.current
            ProfileRoute(
                historyStore = container.historyStore,
                watchlistStore = container.watchlistStore,
                onResume = { entry ->
                    if (entry.episodes.isNotEmpty()) {
                        val request = PlaybackRequest.Vod(
                            title = entry.title,
                            cover = entry.cover,
                            source = entry.source,
                            vodId = entry.vodId,
                            episodes = entry.episodes,
                            initialIndex = entry.episodeIndex.coerceIn(0, entry.episodes.lastIndex),
                        )
                        context.startActivity(PlaybackContract.toIntent(context, request))
                    }
                },
                onSearch = { query -> navController.navigate(Routes.search(query)) },
                onSettings = { navController.navigate(Routes.SETTINGS) },
            )
        }

        composable(Routes.SETTINGS) {
            SettingsRoute(
                repository = container.repository,
                historyStore = container.historyStore,
                updateChecker = container.updateChecker,
                transfer = container.localDataTransfer,
                onBack = { navController.popBackStack() },
                onOpenSources = { navController.navigate(Routes.SOURCES) },
                onOpenLiveSources = { navController.navigate(Routes.LIVE_SOURCES) },
                onLoggedOut = {
                    sessionExpiredNotice = false
                    navController.navigate(Routes.SETUP) {
                        popUpTo(0) { inclusive = true }
                    }
                },
                onImported = container::notifyDataChanged,
            )
        }

        composable(Routes.LIVE_SOURCES) {
            LiveSourcesRoute(
                repository = container.liveRepository,
                onBack = { navController.popBackStack() },
            )
        }
    }
    }
    }
}

@Composable
private fun PlaceholderPage(
    title: String,
    message: String,
    onBack: () -> Unit,
) {
    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(text = title, style = MaterialTheme.typography.headlineMedium)
            Text(
                text = message,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge,
            )
            TextButton(onClick = onBack) { Text("返回") }
        }
    }
}
