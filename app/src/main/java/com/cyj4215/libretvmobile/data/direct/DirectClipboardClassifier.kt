package com.cyj4215.libretvmobile.data.direct

sealed interface DirectClipboardContent {
    data class SubscriptionUrl(val url: String) : DirectClipboardContent
    data class ConfigJson(val json: String) : DirectClipboardContent
}

/** 剪贴板文本识别：只做归类与填入，不校验 JSON 合法性，不读取历史、不保存。 */
object DirectClipboardClassifier {
    private val SUBSCRIPTION_URL = Regex("^https?://\\S+$", RegexOption.IGNORE_CASE)

    fun classify(raw: String?): DirectClipboardContent? {
        if (raw == null) return null
        val cleaned = clean(raw)
        if (cleaned.isEmpty()) return null
        return when {
            cleaned.startsWith('{') || cleaned.startsWith('[') -> DirectClipboardContent.ConfigJson(cleaned)
            SUBSCRIPTION_URL.matches(cleaned) -> DirectClipboardContent.SubscriptionUrl(cleaned)
            else -> null
        }
    }

    /** 反复去除首尾空白与开头 BOM，直到稳定（BOM 与空白可能交替出现）。 */
    private fun clean(raw: String): String {
        var text = raw
        while (true) {
            val next = text.trim().trimStart('\uFEFF')
            if (next == text) return text
            text = next
        }
    }
}
