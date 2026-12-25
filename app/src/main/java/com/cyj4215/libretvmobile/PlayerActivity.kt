package com.cyj4215.libretvmobile

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.media.AudioManager
import android.graphics.Rect
import android.util.Rational
import android.widget.Toast
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.cyj4215.libretvmobile.ui.CinemaPalette
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.util.UnstableApi
import kotlin.math.roundToInt
import com.cyj4215.libretvmobile.data.api.ApiResult
import com.cyj4215.libretvmobile.data.api.SearchItem
import com.cyj4215.libretvmobile.data.api.SourceConfig
import com.cyj4215.libretvmobile.data.api.SourceOrigin
import com.cyj4215.libretvmobile.data.api.UrlNormalizer
import com.cyj4215.libretvmobile.player.HttpMediaProbe
import com.cyj4215.libretvmobile.player.LivePlayerController
import com.cyj4215.libretvmobile.player.PlaybackContract
import com.cyj4215.libretvmobile.player.PlaybackHttp
import com.cyj4215.libretvmobile.player.PlaybackRequest
import com.cyj4215.libretvmobile.player.PlaybackSession
import com.cyj4215.libretvmobile.player.PlayerLifecyclePolicy
import com.cyj4215.libretvmobile.player.PlayerScreen
import com.cyj4215.libretvmobile.player.StableSystemBarInsets
import com.cyj4215.libretvmobile.player.VodPlayerController
import com.cyj4215.libretvmobile.player.WebFallbackActivity
import com.cyj4215.libretvmobile.player.WebFallbackContract
import com.cyj4215.libretvmobile.player.findSourceAlternatives
import com.cyj4215.libretvmobile.player.sourceAlternativesAfterSwitch
import com.cyj4215.libretvmobile.player.sourceSwitchEpisodeIndex
import com.cyj4215.libretvmobile.data.local.ThemeMode
import com.cyj4215.libretvmobile.ui.LibreTvMobileTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@UnstableApi
class PlayerActivity : ComponentActivity() {
    private var controller: PlaybackSession? = null
    private var serverBaseUrl: String? = null
    private var activeRequest: PlaybackRequest? = null
    private var errorText by mutableStateOf<String?>(null)
    private var pausedByLifecycle = false
    private var stableInsets by mutableStateOf(StableSystemBarInsets())
    private var inPictureInPicture by mutableStateOf(false)
    private var systemBarsHidden = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        ViewCompat.setOnApplyWindowInsetsListener(window.decorView) { _, insets ->
            stableInsets = stableInsets.mergeWith(stableSystemBarInsets(insets))
            if (!systemBarsHidden) {
                // Capture the visible-bar insets first; hiding them would erase the values on
                // pre-R devices, which are exactly the guard areas the gestures rely on.
                systemBarsHidden = true
                hideSystemBars()
            }
            insets
        }
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE

        val request = runCatching {
            PlaybackContract.decode(intent.extras ?: Bundle())
        }.getOrNull()
        if (request == null) {
            finish()
            return
        }
        activeRequest = request

        val container = (application as LibreTvApplication).container
        lifecycleScope.launch {
            val baseUrl = container.preferences.serverUrl.first()
            if (baseUrl.isBlank()) {
                errorText = "服务器配置已丢失，请返回重新连接"
                showError()
                return@launch
            }
            serverBaseUrl = baseUrl
            val cookie = container.sessionStore.readCookie()
            val isLive = request is PlaybackRequest.Live
            val client = if (isLive) {
                PlaybackHttp.createLiveClient(baseUrl) { cookie }
            } else {
                PlaybackHttp.createClient(baseUrl) { cookie }
            }
            val mediaProbe = HttpMediaProbe(client)
            val created: PlaybackSession = when (request) {
                is PlaybackRequest.Vod -> VodPlayerController(
                    context = this@PlayerActivity,
                    request = request,
                    playbackRepository = container.playbackRepository,
                    dataSourceFactory = PlaybackHttp.dataSourceFactory(client),
                    proxyUrlBuilder = { original -> PlaybackHttp.proxyUrl(baseUrl, original) },
                    mediaProbe = mediaProbe,
                )

                is PlaybackRequest.Live -> LivePlayerController(
                    context = this@PlayerActivity,
                    request = request,
                    dataSourceFactory = PlaybackHttp.liveDataSourceFactory(client),
                    proxyUrlBuilder = { original -> PlaybackHttp.liveProxyUrl(baseUrl, original) },
                    mediaProbe = mediaProbe,
                    onChannelSelected = { channel ->
                        lifecycleScope.launch {
                            container.liveRepository.rememberChannel(channel)
                        }
                    },
                )
            }
            if (PlayerLifecyclePolicy.shouldPauseOnCreation(lifecycle.currentState)) {
                pausedByLifecycle = true
                created.pause()
            } else {
                pausedByLifecycle = false
            }
            controller = created
            setContent {
                LibreTvMobileTheme(themeMode = ThemeMode.INK) {
                    PlayerScreen(
                        session = created,
                        request = request,
                        stableInsets = if (inPictureInPicture) {
                            // Full-screen insets would swallow most of a small PiP surface.
                            StableSystemBarInsets()
                        } else {
                            stableInsets
                        },
                        onBack = ::finish,
                        onRotate = ::toggleOrientation,
                        onPip = ::enterPipMode,
                        onBrightnessDelta = ::adjustBrightness,
                        onVolumeDelta = ::adjustVolume,
                        onWebFallback = {
                            openWebFallback(
                                request = request,
                                index = created.state.value.episodeIndex,
                            )
                        },
                        onSwitchSource = ::switchSource,
                        onLoadSourceAlternatives = ::loadSourceAlternatives,
                        onSwitchEpisode = created::playIndex,
                        onRelogin = { relogin() },
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (controller != null && PlayerLifecyclePolicy.shouldResumeOnStart(pausedByLifecycle)) {
            pausedByLifecycle = false
            controller?.resume()
        }
    }

    override fun onPause() {
        super.onPause()
        saveProgress()
    }

    override fun onStop() {
        super.onStop()
        saveProgress()
        if (!isInPictureInPictureMode) {
            // Only a player that was actually going to play (including buffering) should
            // resume on return; a user-paused player must stay paused.
            pausedByLifecycle = PlayerLifecyclePolicy.shouldPauseOnStop(
                playWhenReady = controller?.player?.playWhenReady == true,
            )
            controller?.pause()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPictureInPicture = isInPictureInPictureMode
        controller?.setControlsVisible(!isInPictureInPictureMode)
        if (!isInPictureInPictureMode) hideSystemBars()
    }

    override fun onDestroy() {
        saveProgress()
        controller?.release()
        controller = null
        WindowInsetsControllerCompat(window, window.decorView)
            .show(WindowInsetsCompat.Type.systemBars())
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        super.onDestroy()
    }

    private fun saveProgress() {
        val current = controller ?: return
        if (current.isLive) return
        val state = current.state.value
        if (state.durationMs <= 0) return
        lifecycleScope.launch {
            withContext(NonCancellable + Dispatchers.IO) {
                (application as LibreTvApplication).container.playbackRepository.savePosition(
                    url = current.currentUrl,
                    positionMs = state.positionMs,
                    durationMs = state.durationMs,
                )
            }
        }
    }

    private fun toggleOrientation() {
        requestedOrientation = if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    private fun enterPipMode() {
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
            Toast.makeText(this, "当前设备不支持画中画", Toast.LENGTH_SHORT).show()
            return
        }
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val sourceRect = Rect()
            window.decorView.getGlobalVisibleRect(sourceRect)
            builder.setAutoEnterEnabled(true)
                .setSourceRectHint(sourceRect)
        }
        val params = builder.build()
        val entered = runCatching { enterPictureInPictureMode(params) }.getOrDefault(false)
        if (!entered) Toast.makeText(this, "无法进入画中画", Toast.LENGTH_SHORT).show()
    }

    private fun openWebFallback(request: PlaybackRequest, index: Int) {
        val baseUrl = serverBaseUrl
        if (baseUrl.isNullOrBlank()) {
            Toast.makeText(this, "服务器配置已丢失", Toast.LENGTH_SHORT).show()
            return
        }
        runCatching {
            val target = WebFallbackContract.fallbackUrl(baseUrl, request, index)
            require(WebFallbackContract.isSupportedTarget(baseUrl, target)) { "网页兜底地址不是受支持的播放页面" }
            startActivity(
                Intent(this, WebFallbackActivity::class.java)
                    .putExtra(WebFallbackContract.EXTRA_URL, target)
                    .putExtra(WebFallbackContract.EXTRA_ORIGIN, WebFallbackContract.serverOrigin(baseUrl)),
            )
        }.onFailure {
            Toast.makeText(this, "无法打开网页兼容播放", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Switches the playback source and returns an inline error for the picker, or null when
     * the next player activity was launched (or the session recovery path was started).
     */
    private suspend fun switchSource(
        item: SearchItem,
        currentAlternatives: List<SearchItem>,
    ): String? {
        val currentRequest = activeRequest as? PlaybackRequest.Vod
            ?: return "当前无法切换来源，请关闭播放器后重试。"
        val currentIndex = controller?.state?.value?.episodeIndex ?: currentRequest.initialIndex
        val container = (application as LibreTvApplication).container
        return when (val result = container.repository.detail(item)) {
            is ApiResult.Success -> {
                val episodes = result.value.episodes
                if (episodes.isEmpty()) {
                    return "该来源没有可播放剧集，请重试或选择其他来源。"
                }
                val nextIndex = sourceSwitchEpisodeIndex(currentIndex, episodes.size)
                if (nextIndex != currentIndex) {
                    Toast.makeText(
                        this@PlayerActivity,
                        "新来源剧集较少，已从第 1 集开始播放",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
                val source = container.repository.resolveSource(item) ?: SourceConfig(
                    id = UrlNormalizer.sourceId(item.sourceUrl),
                    key = item.sourceKey,
                    name = item.sourceName,
                    url = item.sourceUrl,
                    origins = setOf(SourceOrigin.MANUAL),
                )
                val nextRequest = PlaybackRequest.Vod(
                    title = result.value.info.title.ifBlank { item.name },
                    cover = result.value.info.cover.ifBlank { item.pic },
                    source = source,
                    vodId = item.vodId,
                    episodes = episodes,
                    initialIndex = nextIndex,
                    alternatives = sourceAlternativesAfterSwitch(
                        currentRequest.copy(alternatives = currentAlternatives),
                        item,
                    ),
                    currentItem = item,
                )
                startActivity(PlaybackContract.toIntent(this@PlayerActivity, nextRequest))
                finish()
                null
            }
            is ApiResult.HttpFailure -> {
                if (isSessionExpiredFailure(result)) {
                    relogin(notifySessionExpired = false)
                    null
                } else {
                    "该来源暂不可用，请重试或选择其他来源。"
                }
            }
            is ApiResult.NetworkFailure -> "网络不可用，请重试或选择其他来源。"
            is ApiResult.ParseFailure -> "该来源返回的内容无法解析，请选择其他来源。"
        }
    }

    /**
     * Looks up other sources for the current VOD title on demand. Used when a player was
     * opened without pre-loaded alternatives (history resume or a raced detail load).
     */
    private suspend fun loadSourceAlternatives(): ApiResult<List<SearchItem>> {
        val request = activeRequest as? PlaybackRequest.Vod
            ?: return ApiResult.Success(emptyList())
        val title = request.title.ifBlank { request.currentItem?.name.orEmpty() }.trim()
        if (title.isBlank()) return ApiResult.Success(emptyList())
        val container = (application as LibreTvApplication).container
        return when (val result = container.repository.search(title)) {
            is ApiResult.Success -> ApiResult.Success(
                findSourceAlternatives(request, result.value.items),
            )
            is ApiResult.HttpFailure -> result
            is ApiResult.NetworkFailure -> result
            is ApiResult.ParseFailure -> result
        }
    }

    private fun relogin(notifySessionExpired: Boolean = true) {
        val request = activeRequest ?: return
        val currentIndex = controller?.state?.value?.episodeIndex ?: request.initialIndex
        val recoveryRequest = request.withCurrentPlaybackIndex(currentIndex)
        val container = (application as LibreTvApplication).container
        container.playbackRecoveryStore.set(recoveryRequest)
        if (notifySessionExpired) container.notifySessionExpired()
        finish()
    }

    private fun adjustBrightness(delta: Float) {
        val attributes = window.attributes
        val current = if (attributes.screenBrightness < 0f) 0.5f else attributes.screenBrightness
        attributes.screenBrightness = (current + delta).coerceIn(0.05f, 1f)
        window.attributes = attributes
    }

    private fun adjustVolume(delta: Float) {
        val audioManager = getSystemService(AudioManager::class.java)
        val maximum = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        var next = (current + delta * maximum).roundToInt().coerceIn(0, maximum)
        if (next == current && delta != 0f) {
            next = (current + if (delta > 0) 1 else -1).coerceIn(0, maximum)
        }
        if (next != current) {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, next, AudioManager.FLAG_SHOW_UI)
        }
    }

    private fun hideSystemBars() {
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun showError() {
        setContent {
            LibreTvMobileTheme(themeMode = ThemeMode.INK) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(CinemaPalette.Scrim)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = errorText.orEmpty(),
                            color = CinemaPalette.OnScrim,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        TextButton(onClick = ::finish) { Text("返回") }
                    }
                }
            }
        }
    }
}
