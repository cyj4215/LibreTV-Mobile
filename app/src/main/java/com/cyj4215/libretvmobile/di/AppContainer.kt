package com.cyj4215.libretvmobile.di

import android.content.Context
import com.cyj4215.libretvmobile.data.api.BangumiApi
import com.cyj4215.libretvmobile.data.api.LibreTvApi
import com.cyj4215.libretvmobile.data.api.LibreTvApiClient
import com.cyj4215.libretvmobile.data.direct.DirectCmsClient
import com.cyj4215.libretvmobile.data.local.AppPreferences
import com.cyj4215.libretvmobile.data.local.HistoryStore
import com.cyj4215.libretvmobile.data.local.PlaybackRecoveryStore
import com.cyj4215.libretvmobile.data.local.RecentSearchStore
import com.cyj4215.libretvmobile.data.local.SecureSessionStore
import com.cyj4215.libretvmobile.data.local.SourceHealthStore
import com.cyj4215.libretvmobile.data.local.WatchlistStore
import com.cyj4215.libretvmobile.data.repository.DiscoverRepository
import com.cyj4215.libretvmobile.data.repository.AnimeRepository
import com.cyj4215.libretvmobile.data.repository.AnimeRepositoryImpl
import com.cyj4215.libretvmobile.data.repository.LibreTvRepository
import com.cyj4215.libretvmobile.data.repository.LiveRepository
import com.cyj4215.libretvmobile.data.repository.LiveRepositoryImpl
import com.cyj4215.libretvmobile.data.repository.PlaybackRepository
import com.cyj4215.libretvmobile.data.transfer.DefaultLocalDataTransfer
import com.cyj4215.libretvmobile.data.transfer.LocalDataTransfer
import com.cyj4215.libretvmobile.data.update.GitHubUpdateChecker
import com.cyj4215.libretvmobile.data.update.UpdateChecker
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {
    private val applicationContext = context.applicationContext

    val preferences = AppPreferences(applicationContext)
    val sessionStore = SecureSessionStore(applicationContext)
    val historyStore = HistoryStore(applicationContext)
    val sourceHealthStore = SourceHealthStore(applicationContext)
    val recentSearchStore = RecentSearchStore(applicationContext)
    val watchlistStore = WatchlistStore(applicationContext)
    val playbackRecoveryStore = PlaybackRecoveryStore()
    private val _sessionExpired = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val sessionExpired = _sessionExpired.asSharedFlow()

    fun notifySessionExpired() {
        _sessionExpired.tryEmit(Unit)
    }

    private val _dataChanged = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val dataChanged = _dataChanged.asSharedFlow()

    fun notifyDataChanged() {
        _dataChanged.tryEmit(Unit)
    }

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    val playbackRepository = PlaybackRepository(historyStore, preferences)

    val updateChecker: UpdateChecker = GitHubUpdateChecker(httpClient)
    val animeRepository: AnimeRepository = AnimeRepositoryImpl(BangumiApi(httpClient))
    val localDataTransfer: LocalDataTransfer = DefaultLocalDataTransfer(
        preferences = preferences,
        history = historyStore,
        watchlist = watchlistStore,
    )

    val discoverRepository: DiscoverRepository
        get() = repository

    val repository = LibreTvRepository(
        apiFactory = { baseUrl, cookieProvider, cookieWriter ->
            LibreTvApi(
                baseUrl = baseUrl,
                client = httpClient,
                sessionCookieProvider = cookieProvider,
                sessionCookieWriter = cookieWriter,
            )
        },
        preferences = preferences,
        sessionStore = sessionStore,
        sourceHealthStore = sourceHealthStore,
        onSessionExpired = ::notifySessionExpired,
        directCms = DirectCmsClient(httpClient),
    )

    val liveRepository: LiveRepository = LiveRepositoryImpl(
        apiFactory = { baseUrl, cookieProvider, cookieWriter ->
            LibreTvApi(
                baseUrl = baseUrl,
                client = httpClient,
                sessionCookieProvider = cookieProvider,
                sessionCookieWriter = cookieWriter,
            )
        },
        preferences = preferences,
        sessionStore = sessionStore,
        onSessionExpired = ::notifySessionExpired,
    )

    fun createApi(
        baseUrl: String,
        cookieProvider: () -> String?,
        cookieWriter: (String?) -> Unit,
    ): LibreTvApiClient = LibreTvApi(baseUrl, httpClient, cookieProvider, cookieWriter)
}
