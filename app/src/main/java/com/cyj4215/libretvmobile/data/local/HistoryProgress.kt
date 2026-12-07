package com.cyj4215.libretvmobile.data.local

fun HistoryEntry.progressFraction(): Float {
    if (durationMs <= 0) return 0f
    return (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
}

fun HistoryEntry.remainingLabel(): String {
    if (durationMs <= 0) return "剩余时间未知"
    val remaining = durationMs - positionMs
    if (remaining <= 0) return "已看完"
    if (remaining < 60_000) return "剩余不足 1 分钟"
    val minutes = (remaining + 59_999) / 60_000
    return "剩余 $minutes 分钟"
}
