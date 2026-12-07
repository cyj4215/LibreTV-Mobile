package com.cyj4215.libretvmobile.data.local

import com.cyj4215.libretvmobile.player.PlaybackRequest
import java.util.concurrent.atomic.AtomicReference

class PlaybackRecoveryStore {
    private val pending = AtomicReference<PlaybackRequest?>(null)

    fun set(request: PlaybackRequest) {
        pending.set(request)
    }

    fun consume(): PlaybackRequest? = pending.getAndSet(null)

    fun clear() {
        pending.set(null)
    }

    fun clearOnActivityDestroy(isFinishing: Boolean) {
        if (isFinishing) clear()
    }
}
