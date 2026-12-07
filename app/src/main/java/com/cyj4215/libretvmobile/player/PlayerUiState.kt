package com.cyj4215.libretvmobile.player

enum class AspectMode {
    FIT,
    CROP,
    STRETCH,
}

enum class PlaybackErrorKind {
    NETWORK,
    HTTP,
    MANIFEST,
    CONTAINER,
    CODEC,
    LIVE_OFFLINE,
    SESSION,
}

data class PlayerUiState(
    val title: String,
    val episodeIndex: Int,
    val episodeCount: Int,
    val isPlaying: Boolean,
    val isBuffering: Boolean,
    val positionMs: Long,
    val durationMs: Long,
    val bufferedMs: Long,
    val speed: Float,
    val aspectMode: AspectMode,
    val controlsVisible: Boolean,
    val errorMessage: String?,
    val errorKind: PlaybackErrorKind? = null,
    val message: String? = null,
    val webFallbackAvailable: Boolean = false,
    val qualityLabel: String? = null,
    val currentProgram: String? = null,
    val nextProgram: String? = null,
) {
    val progressFraction: Float
        get() {
            if (durationMs <= 0 || positionMs <= 0) return 0f
            return (positionMs.toDouble() / durationMs.toDouble()).toFloat().coerceIn(0f, 1f)
        }

    val nextEpisodeDisabled: Boolean
        get() = episodeCount <= 0 || episodeIndex >= episodeCount - 1

    val bufferedFraction: Float
        get() {
            if (durationMs <= 0 || bufferedMs <= 0) return 0f
            return (bufferedMs.toDouble() / durationMs.toDouble()).toFloat().coerceIn(0f, 1f)
        }
}

fun formatClock(positionMs: Long): String {
    val totalSeconds = (positionMs.coerceAtLeast(0) / 1_000)
    val hours = totalSeconds / 3_600
    val minutes = (totalSeconds % 3_600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
}
