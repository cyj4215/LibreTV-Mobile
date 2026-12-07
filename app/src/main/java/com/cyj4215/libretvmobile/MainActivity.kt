package com.cyj4215.libretvmobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cyj4215.libretvmobile.data.local.ThemeMode
import com.cyj4215.libretvmobile.ui.LibreTvMobileTheme
import com.cyj4215.libretvmobile.ui.navigation.AppNavHost

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as LibreTvApplication).container
        setContent {
            val themeMode by container.preferences.themeMode.collectAsStateWithLifecycle(
                initialValue = ThemeMode.PAPER,
            )
            LibreTvMobileTheme(themeMode = themeMode) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavHost(container = container)
                }
            }
        }
    }

    override fun onDestroy() {
        val container = (application as LibreTvApplication).container
        container.playbackRecoveryStore.clearOnActivityDestroy(isFinishing)
        super.onDestroy()
    }
}
