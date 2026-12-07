package com.cyj4215.libretvmobile.player

import androidx.media3.exoplayer.DefaultLoadControl

object LiveLoadControlPolicy {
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
