package com.cyj4215.libretvmobile.player

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.cyj4215.libretvmobile.ui.CinemaPalette
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import com.cyj4215.libretvmobile.LibreTvApplication
import com.cyj4215.libretvmobile.data.local.ThemeMode
import com.cyj4215.libretvmobile.ui.LibreTvMobileTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class WebFallbackActivity : ComponentActivity() {
    private var targetUrl by mutableStateOf<String?>(null)
    private var serverOrigin by mutableStateOf<String?>(null)
    private var sessionCookie by mutableStateOf<String?>(null)
    private var errorMessage by mutableStateOf<String?>(null)
    private var loading by mutableStateOf(true)
    private var webView: WebView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val target = intent.getStringExtra(WebFallbackContract.EXTRA_URL)
        val origin = intent.getStringExtra(WebFallbackContract.EXTRA_ORIGIN)
        targetUrl = target
        serverOrigin = origin

        setContent {
            LibreTvMobileTheme(themeMode = ThemeMode.PAPER) {
                WebFallbackScreen(
                    targetUrl = targetUrl,
                    serverOrigin = serverOrigin,
                    sessionCookie = sessionCookie,
                    errorMessage = errorMessage,
                    loading = loading,
                    onWebViewCreated = { webView = it },
                    onLoadingChanged = { loading = it },
                    onError = {
                        loading = false
                        errorMessage = it
                    },
                    onRetry = {
                        errorMessage = null
                        loading = true
                        if (webView == null) {
                            recreate()
                        } else {
                            webView?.reload()
                        }
                    },
                    onBack = ::finish,
                )
            }
        }

        if (target.isNullOrBlank() || origin.isNullOrBlank()) {
            loading = false
            errorMessage = "网页兼容播放地址无效"
            return
        }

        lifecycleScope.launch {
            val container = (application as LibreTvApplication).container
            val baseUrl = container.preferences.serverUrl.first()
            if (baseUrl.isBlank()) {
                loading = false
                errorMessage = "服务器配置已丢失，请返回重新连接"
                return@launch
            }
            val configuredOrigin = WebFallbackContract.serverOrigin(baseUrl)
            if (
                configuredOrigin != origin ||
                !WebFallbackContract.isSupportedTarget(baseUrl, target)
            ) {
                loading = false
                errorMessage = "网页兼容播放仅允许打开当前 LibreTV 服务器的 /watch 或 /live 页面"
                return@launch
            }
            val cookie = container.sessionStore.readCookie()
            if (cookie.isNullOrBlank()) {
                loading = false
                errorMessage = "登录会话已失效，请返回原生播放器重试"
                return@launch
            }
            sessionCookie = cookie
        }
    }

    override fun onDestroy() {
        webView?.destroy()
        webView = null
        super.onDestroy()
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WebFallbackScreen(
    targetUrl: String?,
    serverOrigin: String?,
    sessionCookie: String?,
    errorMessage: String?,
    loading: Boolean,
    onWebViewCreated: (WebView) -> Unit,
    onLoadingChanged: (Boolean) -> Unit,
    onError: (String) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler {
        onBack()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CinemaPalette.Scrim),
    ) {
        if (targetUrl != null && serverOrigin != null && sessionCookie != null) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    WebView(context).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            mediaPlaybackRequiresUserGesture = false
                            allowFileAccess = false
                            allowContentAccess = false
                            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            setSupportZoom(false)
                            builtInZoomControls = false
                            displayZoomControls = false
                        }
                        webChromeClient = WebChromeClient()
                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(
                                view: WebView?,
                                url: String?,
                                favicon: Bitmap?,
                            ) {
                                onLoadingChanged(true)
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                onLoadingChanged(false)
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?,
                            ): Boolean {
                                val target = request?.url?.toString() ?: return true
                                return !WebFallbackContract.isAllowedTarget(serverOrigin, target)
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?,
                            ) {
                                if (request?.isForMainFrame == true) {
                                    onError(error?.description?.toString() ?: "网页加载失败")
                                }
                            }

                            override fun onReceivedHttpError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                errorResponse: WebResourceResponse?,
                            ) {
                                if (request?.isForMainFrame == true) {
                                    onError(
                                        "网页请求失败：HTTP ${errorResponse?.statusCode ?: "未知"}",
                                    )
                                }
                            }
                        }
                        val cookies = CookieManager.getInstance()
                        cookies.setAcceptCookie(true)
                        cookies.setAcceptThirdPartyCookies(this, false)
                        cookies.setCookie(serverOrigin, sessionCookie)
                        cookies.flush()
                        onWebViewCreated(this)
                        loadUrl(targetUrl)
                    }
                },
            )
        }

        if (loading && errorMessage == null) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = MaterialTheme.colorScheme.primary,
            )
        }

        errorMessage?.let { message ->
            Card(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "网页兼容播放不可用",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        TextButton(onClick = onRetry) { Text("重试") }
                        TextButton(onClick = onBack) { Text("返回原生播放器") }
                    }
                }
            }
        }
    }
}
