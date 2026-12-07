package com.cyj4215.libretvmobile.player

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl

object LiveLoadControlPolicy {
    @OptIn(UnstableApi::class)
    fun create(): DefaultLoadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(
            1_500,
            5_000,
            500,
            1_000,
        )
        .setPrioritizeTimeOverSizeThresholds(true)
        .build()
}
