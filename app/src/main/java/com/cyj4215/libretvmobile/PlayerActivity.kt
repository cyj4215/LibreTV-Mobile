package com.cyj4215.libretvmobile

import android.content.pm.ActivityInfo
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
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.cyj4215.libretvmobile.player.PlaybackContract
import com.cyj4215.libretvmobile.player.PlaybackHttp
import com.cyj4215.libretvmobile.player.PlayerController
import com.cyj4215.libretvmobile.player.PlayerScreen
import com.cyj4215.libretvmobile.ui.LibreTvMobileTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PlayerActivity : ComponentActivity() {
    private var controller: PlayerController? = null
    private var errorText by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE

        val request = runCatching {
            PlaybackContract.decode(intent.extras ?: Bundle())
        }.getOrNull()
        if (request == null) {
            finish()
            return
        }

        val container = (application as LibreTvApplication).container
        lifecycleScope.launch {
            val baseUrl = container.preferences.serverUrl.first()
            if (baseUrl.isBlank()) {
                errorText = "服务器配置已丢失，请返回重新连接"
                showError()
                return@launch
            }
            val cookie = container.sessionStore.readCookie()
            val client = PlaybackHttp.createClient(baseUrl) { cookie }
            val dataSourceFactory = PlaybackHttp.dataSourceFactory(client)
            val created = PlayerController(
                context = this@PlayerActivity,
                request = request,
                playbackRepository = container.playbackRepository,
                dataSourceFactory = dataSourceFactory,
            )
            controller = created
            setContent {
                LibreTvMobileTheme(darkTheme = true) {
                    PlayerScreen(controller = created, onBack = ::finish)
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        saveProgress()
    }

    override fun onStop() {
        super.onStop()
        if (!isInPictureInPictureMode) controller?.pause()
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

    private fun showError() {
        setContent {
            LibreTvMobileTheme(darkTheme = true) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = errorText.orEmpty(),
                            color = Color.White,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        TextButton(onClick = ::finish) { Text("返回") }
                    }
                }
            }
        }
    }
}
